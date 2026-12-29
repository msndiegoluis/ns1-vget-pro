package com.ns1.vget

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import com.arthenica.ffmpegkit.Session
import com.chaquo.python.PyObject
import com.chaquo.python.Python
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicInteger

class DownloadManager private constructor(private val context: Context) {

    private val coroutineScope = CoroutineScope(Dispatchers.IO)
    private val activeJobs = mutableMapOf<String, Job>()
    private val notificationHelper = NotificationHelper(context)
    private val notificationIdCounter = AtomicInteger(0)

    private var logCallback: ((String) -> Unit)? = null

    init {
        // Pré-carrega o módulo downloader para evitar atraso na primeira execução (Cold Start)
        coroutineScope.launch {
            try {
                val python = Python.getInstance()
                python.getModule("downloader")
                Log.d("DownloadManager", "Motor Python pré-aquecido.")
            } catch (e: Exception) {
                Log.e("DownloadManager", "Erro ao pré-aquecer motor: ${e.message}")
            }
        }
    }

    companion object {
        @Volatile
        private var instance: DownloadManager? = null

        fun getInstance(context: Context): DownloadManager = instance ?: synchronized(this) {
            instance ?: DownloadManager(context.applicationContext).also { instance = it }
        }
    }

    fun setLogListener(listener: (String) -> Unit) {
        this.logCallback = listener
    }

    fun startDownload(url: String, formatId: String = "best", optimize: Boolean = false, durationSeconds: Double = 0.0, title: String = "", onStateChanged: (DownloadState) -> Unit) {
        activeJobs[url]?.cancel()

        val job = coroutineScope.launch {
            val notificationId = notificationIdCounter.incrementAndGet()
            val notificationBuilder = notificationHelper.getNotificationBuilder("Iniciando download...")
            
            val isCombined = formatId.contains("+") || formatId == "best"
            val downloadWeight = if (optimize) 0.7 else (if (isCombined) 0.85 else 1.0)
            
            withContext(Dispatchers.Main) {
                onStateChanged(DownloadState.InProgress(0, "Iniciando..."))
                if (ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
                    NotificationManagerCompat.from(context).notify(notificationId, notificationBuilder.build())
                }
            }

            var finalTitle = "Download"
            val downloadDir = MainActivity.getDownloadsDirectory(context)
            val cacheDir = context.cacheDir

            try {
                val python = Python.getInstance()
                val downloader = python.getModule("downloader")
                
                withContext(Dispatchers.Main) {
                    logCallback?.invoke("--- Iniciando Novo Download ---")
                    logCallback?.invoke("Link: $url")
                    logCallback?.invoke("Buscando informações e preparando motor...")
                }

                var lastPythonProgress = 0
                val progressListener = ProgressListener { progress ->
                    coroutineScope.launch(Dispatchers.Main) {
                        // Evita que o progresso volte (comum em downloads DASH de vídeo + áudio)
                        if (progress > lastPythonProgress) {
                            lastPythonProgress = progress
                        }
                        
                        val scaledProgress = (lastPythonProgress * downloadWeight).toInt()
                        val statusText = if (lastPythonProgress < 100) "Baixando..." else "Finalizando download..."
                        
                        val state = DownloadState.InProgress(scaledProgress, statusText)
                        onStateChanged(state)
                        notificationHelper.updateProgress(notificationBuilder, notificationId, state.progress)
                    }
                }

                val logListener = LogListener { msg ->
                    coroutineScope.launch(Dispatchers.Main) {
                        logCallback?.invoke(msg)
                    }
                }

                var resultJson: JSONObject? = null
                var lastErrorMsg = "Erro no download"

                // Tenta até 2 vezes para evitar erros de "cold start" ou instabilidade inicial
                for (attempt in 1..2) {
                    try {
                        if (attempt > 1) {
                            withContext(Dispatchers.Main) {
                                logCallback?.invoke("Ajustando motor e tentando novamente (tentativa $attempt)...")
                            }
                            delay(1000) // Pequena pausa antes de tentar novamente
                        }

                        val result = downloader.callAttr(
                            "download_with_format", 
                            url, 
                            cacheDir.absolutePath,
                            formatId, 
                            PyObject.fromJava(progressListener),
                            PyObject.fromJava(logListener)
                        ).toString()
                        
                        val json = JSONObject(result)
                        if (json.getString("status") != "error") {
                            resultJson = json
                            break
                        } else {
                            lastErrorMsg = json.optString("error", "Erro no download")
                        }
                    } catch (e: Exception) {
                        lastErrorMsg = e.message ?: "Erro inesperado"
                        if (attempt == 2) break
                    }
                }

                if (resultJson == null) {
                    withContext(Dispatchers.Main) { onStateChanged(DownloadState.Error(lastErrorMsg)) }
                    notificationHelper.showError(finalTitle, notificationId)
                    return@launch
                }

                val status = resultJson.getString("status")
                // Usa o título real do vídeo (extraído na busca de formatos) quando o
                // downloader devolver genérico "Media"/"TikTok_Media".
                // O título pode conter hashtags (#...) — preservamos, só sanitizamos
                // o que é proibido em nome de arquivo.
                val jsonTitle = resultJson.optString("title", "").trim()
                val isGeneric = jsonTitle.isBlank() ||
                        jsonTitle.equals("media", ignoreCase = true) ||
                        jsonTitle.equals("tiktok_media", ignoreCase = true)
                finalTitle = if (isGeneric) {
                    title.ifBlank { "Download" }
                } else {
                    jsonTitle
                }.let { sanitizeFileName(it) }
                val isImage = resultJson.optBoolean("is_image", false)

                if (status == "finished") {
                    val tempFilePath = resultJson.getString("file_path")
                    val file = File(tempFilePath)
                    
                    if (isImage) {
                        logCallback?.invoke("Salvando imagem: $finalTitle.jpg")
                        val finalFile = File(downloadDir, "$finalTitle.jpg")
                        moveFile(file, finalFile)
                        scanDirectory(downloadDir)
                        withContext(Dispatchers.Main) { onStateChanged(DownloadState.Finished(finalTitle)) }
                        notificationHelper.showCompleted(finalTitle, notificationId, finalFile)
                    } else {
                        val extension = file.extension.ifEmpty { "mp4" }
                        val finalFile = File(downloadDir, "$finalTitle.$extension")

                        if (optimize) {
                            logCallback?.invoke("Iniciando otimização com FFmpeg (Alta Qualidade)...")
                            val optimizedFile = File(downloadDir, "$finalTitle.mp4")
                            val startProgress = (100 * downloadWeight).toInt()
                            updateProgressUI(startProgress, context.getString(R.string.status_optimizing), onStateChanged, notificationBuilder, notificationId)
                            val outputTempFile = File(cacheDir, "vget_out_${System.currentTimeMillis()}.mp4")

                            val ffmpegCommand = "-i \"$tempFilePath\" -c:v h264_mediacodec -b:v 8M -vf \"scale=trunc(iw/2)*2:trunc(ih/2)*2\" -c:a aac -b:a 128k -pix_fmt yuv420p -movflags +faststart -y \"${outputTempFile.absolutePath}\""
                            
                            val session = runFFmpegWithProgress(ffmpegCommand, durationSeconds, startProgress, (100 - startProgress), onStateChanged, notificationBuilder, notificationId)

                            if (ReturnCode.isSuccess(session.returnCode)) {
                                logCallback?.invoke("Otimização concluída com sucesso.")
                                file.delete()
                                moveFile(outputTempFile, optimizedFile)
                                notificationHelper.showCompleted(finalTitle, notificationId, optimizedFile)
                            } else {
                                logCallback?.invoke("Aviso: Otimização falhou, mantendo arquivo original.")
                                moveFile(file, finalFile)
                                notificationHelper.showCompleted(finalTitle, notificationId, finalFile)
                            }
                        } else {
                            logCallback?.invoke("Finalizando e salvando arquivo: $finalTitle.$extension")
                            moveFile(file, finalFile)
                            notificationHelper.showCompleted(finalTitle, notificationId, finalFile)
                        }
                        
                        scanDirectory(downloadDir)
                        withContext(Dispatchers.Main) { onStateChanged(DownloadState.Finished(finalTitle)) }
                        logCallback?.invoke("Download finalizado com sucesso!")
                    }
                    
                } else if (status == "needs_merge") {
                    val videoPath = resultJson.getString("video_path")
                    val audioPath = resultJson.getString("audio_path")
                    val finalFile = File(downloadDir, "$finalTitle.mp4")

                    if (File(videoPath).exists() && File(audioPath).exists()) {
                        val outputTempFile = File(cacheDir, "vget_out_${System.currentTimeMillis()}.mp4")
                        val startProgress = (100 * downloadWeight).toInt()
                        
                        val ffmpegCommand = if (optimize) {
                            logCallback?.invoke("Unindo e otimizando vídeo/áudio...")
                            updateProgressUI(startProgress, context.getString(R.string.status_optimizing), onStateChanged, notificationBuilder, notificationId)
                            "-i \"$videoPath\" -i \"$audioPath\" -c:v h264_mediacodec -b:v 8M -vf \"scale=trunc(iw/2)*2:trunc(ih/2)*2\" -c:a aac -b:a 128k -map 0:v:0 -map 1:a:0 -shortest -pix_fmt yuv420p -movflags +faststart -y \"${outputTempFile.absolutePath}\""
                        } else {
                            logCallback?.invoke("Unindo vídeo e áudio (Sem perda de qualidade)...")
                            updateProgressUI(startProgress, context.getString(R.string.status_merging), onStateChanged, notificationBuilder, notificationId)
                            "-i \"$videoPath\" -i \"$audioPath\" -c copy -map 0:v:0 -map 1:a:0 -shortest -y \"${outputTempFile.absolutePath}\""
                        }
                        
                        val session = runFFmpegWithProgress(ffmpegCommand, durationSeconds, startProgress, (100 - startProgress), onStateChanged, notificationBuilder, notificationId)

                        if (ReturnCode.isSuccess(session.returnCode)) {
                            File(videoPath).delete()
                            File(audioPath).delete()
                            moveFile(outputTempFile, finalFile)
                            scanDirectory(downloadDir)
                            withContext(Dispatchers.Main) { onStateChanged(DownloadState.Finished(finalTitle)) }
                            notificationHelper.showCompleted(finalTitle, notificationId, finalFile)
                        } else {
                            Log.e("FFMPEG", "Erro: ${session.failStackTrace}")
                            withContext(Dispatchers.Main) { onStateChanged(DownloadState.Error("Falha na conversão")) }
                            notificationHelper.showError(finalTitle, notificationId)
                        }
                    }
                }

            } catch (e: Exception) {
                if (e !is CancellationException) {
                    withContext(Dispatchers.Main) { onStateChanged(DownloadState.Error(e.message ?: "Erro desconhecido")) }
                    notificationHelper.showError(finalTitle, notificationId)
                }
            } finally {
                activeJobs.remove(url)
            }
        }
        activeJobs[url] = job
    }

    private suspend fun runFFmpegWithProgress(
        command: String, 
        duration: Double, 
        startProgress: Int, 
        scale: Int,
        onStateChanged: (DownloadState) -> Unit,
        builder: androidx.core.app.NotificationCompat.Builder,
        notificationId: Int
    ): Session = suspendCancellableCoroutine { continuation ->
        
        val session = FFmpegKit.executeAsync(command, { completeSession ->
            continuation.resume(completeSession) { }
        }, { log ->
            logCallback?.invoke(log.message)
        }, { statistics ->
            if (duration > 0) {
                val timeInMilliseconds = statistics.time
                val progress = (timeInMilliseconds.toDouble() / (duration * 1000.0) * scale.toDouble()).toInt()
                val finalProgress = startProgress + progress
                
                coroutineScope.launch(Dispatchers.Main) {
                    val statusText = if (finalProgress > 80) "Processando vídeo..." else "Finalizando..."
                    onStateChanged(DownloadState.InProgress(finalProgress.coerceAtMost(startProgress + scale), statusText))
                    notificationHelper.updateProgress(builder, notificationId, finalProgress)
                }
            }
        })

        continuation.invokeOnCancellation {
            FFmpegKit.cancel(session.sessionId)
        }
    }

    private suspend fun updateProgressUI(progress: Int, status: String, onStateChanged: (DownloadState) -> Unit, builder: androidx.core.app.NotificationCompat.Builder, id: Int) {
        withContext(Dispatchers.Main) {
            onStateChanged(DownloadState.InProgress(progress, status))
            builder.setContentText(status)
            NotificationManagerCompat.from(context).notify(id, builder.build())
        }
    }

    private fun moveFile(source: File, destination: File) {
        try {
            FileInputStream(source).use { input ->
                FileOutputStream(destination).use { output ->
                    input.copyTo(output)
                }
            }
            source.delete()
        } catch (e: Exception) {
            Log.e("DownloadManager", "Erro ao publicar arquivo: ${e.message}")
        }
    }

    private fun sanitizeFileName(name: String): String {
        // Remove apenas caracteres proibidos em nome de arquivo Android.
        // Hashtags (#) e espaços são PRESERVADOS de propósito (título com hashtags).
        val cleaned = name.replace(Regex("[\\\\/*?:\"<>|]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.ifBlank { "Download" }.take(80)
    }

    private fun scanDirectory(directory: File) {
        val files = directory.listFiles()?.map { it.absolutePath }?.toTypedArray()
        if (!files.isNullOrEmpty()) {
            MediaScannerConnection.scanFile(context, files, null) { _, _ -> }
        }
    }

    fun cancelDownload(url: String) {
        activeJobs[url]?.cancel()
        activeJobs.remove(url)
    }

    fun cancelAllDownloads() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
    }
}
