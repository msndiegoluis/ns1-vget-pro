package com.ns1.vget

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.URL

object VideoAudioMerger {

    suspend fun mergeVideoAndAudio(
        context: Context,
        videoUrl: String,
        audioUrl: String,
        outputFileName: String
    ): File = withContext(Dispatchers.IO) {

        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val vgetDir = File(downloads, "VGet")
        vgetDir.mkdirs()

        val videoTemp = File(context.cacheDir, "temp_video_${System.currentTimeMillis()}.mp4")
        val audioTemp = File(context.cacheDir, "temp_audio_${System.currentTimeMillis()}.m4a")
        val output = File(vgetDir, outputFileName)

        // -------------------------------
        // 1. DOWNLOAD DOS ARQUIVOS
        // -------------------------------
        downloadFile(videoUrl, videoTemp)
        downloadFile(audioUrl, audioTemp)

        // -------------------------------
        // 2. PREPARAR EXTRACTORS
        // -------------------------------
        val videoExtractor = MediaExtractor()
        videoExtractor.setDataSource(videoTemp.absolutePath)

        val audioExtractor = MediaExtractor()
        audioExtractor.setDataSource(audioTemp.absolutePath)

        // -------------------------------
        // 3. CRIAR MUXER
        // -------------------------------
        val muxer = MediaMuxer(
            output.absolutePath,
            MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
        )

        var videoTrackIndex = -1
        var audioTrackIndex = -1

        // -------------------------------
        // 4. ADICIONAR TRILHA DE VÍDEO
        // -------------------------------
        for (i in 0 until videoExtractor.trackCount) {
            val format = videoExtractor.getTrackFormat(i)
            if (format.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                videoExtractor.selectTrack(i)
                videoTrackIndex = muxer.addTrack(format)
                break
            }
        }

        // -------------------------------
        // 5. ADICIONAR TRILHA DE ÁUDIO
        // -------------------------------
        for (i in 0 until audioExtractor.trackCount) {
            val format = audioExtractor.getTrackFormat(i)
            if (format.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                audioExtractor.selectTrack(i)
                audioTrackIndex = muxer.addTrack(format)
                break
            }
        }

        // Se nenhuma faixa de áudio ou vídeo foi encontrada, lançar uma exceção
        if (videoTrackIndex == -1) throw Exception("Não foi encontrada faixa de vídeo.")
        if (audioTrackIndex == -1) throw Exception("Não foi encontrada faixa de áudio.")

        // -------------------------------
        // 6. INICIAR MUXER
        // -------------------------------
        muxer.start()

        // -------------------------------
        // 7. COPIAR VÍDEO PARA MUXER
        // -------------------------------
        val bufferSize = 1024 * 1024
        val buffer = java.nio.ByteBuffer.allocate(bufferSize)
        val bufferInfo = android.media.MediaCodec.BufferInfo()

        fun writeTrack(extractor: MediaExtractor, trackIndex: Int, isVideo: Boolean) {
            extractor.selectTrack(if (isVideo) videoTrackIndex else audioTrackIndex)
            buffer.clear()
            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break

                bufferInfo.size = sampleSize
                bufferInfo.presentationTimeUs = extractor.sampleTime
                bufferInfo.flags = extractor.sampleFlags

                muxer.writeSampleData(trackIndex, buffer, bufferInfo)
                extractor.advance()
            }
        }

        writeTrack(videoExtractor, videoTrackIndex, true)
        writeTrack(audioExtractor, audioTrackIndex, false)

        // -------------------------------
        // 8. FINALIZAR MUXER
        // -------------------------------
        muxer.stop()
        muxer.release()

        videoExtractor.release()
        audioExtractor.release()

        // -------------------------------
        // 9. DELETAR TEMPORÁRIOS
        // -------------------------------
        videoTemp.delete()
        audioTemp.delete()

        return@withContext output
    }

    private fun downloadFile(url: String, output: File) {
        URL(url).openStream().use { input ->
            FileOutputStream(output).use { fileOut ->
                input.copyTo(fileOut)
            }
        }
    }
}