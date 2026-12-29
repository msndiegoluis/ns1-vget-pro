package com.ns1.vget.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chaquo.python.Python
import com.ns1.vget.DownloadItem
import com.ns1.vget.DownloadManager
import com.ns1.vget.DownloadState
import com.ns1.vget.UpdateManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow<VGetUiState>(VGetUiState.Idle)
    val uiState: StateFlow<VGetUiState> = _uiState.asStateFlow()

    private val _history = MutableStateFlow<List<DownloadItem>>(emptyList())
    val history: StateFlow<List<DownloadItem>> = _history.asStateFlow()

    private val _downloadUrl = MutableStateFlow("")
    val downloadUrl: StateFlow<String> = _downloadUrl.asStateFlow()

    // URL válida (começa com http/https): controla se o botão principal fica ativo
    private val _isValidUrl = MutableStateFlow(false)
    val isValidUrl: StateFlow<Boolean> = _isValidUrl.asStateFlow()

    private val downloadManager = DownloadManager.getInstance(application)

    init {
        loadHistory()
        downloadManager.setLogListener { log ->
            // Se necessário, expor logs para a UI
        }
    }

    fun setUrl(url: String) {
        // Corrige o "HTTPS://" maiúsculo que alguns teclados geram ao digitar/colar
        val normalized = url.trim().replace(Regex("^https?(?=://)", RegexOption.IGNORE_CASE), "https")
        _downloadUrl.value = normalized
        _isValidUrl.value = Regex("^https?://.+", RegexOption.IGNORE_CASE).matches(normalized)
    }

    fun fetchFormats() {
        val url = _downloadUrl.value.trim()
        if (url.isEmpty()) return

        _uiState.value = VGetUiState.Loading
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val python = Python.getInstance()
                val module = python.getModule("downloader")
                val result = module.callAttr("get_available_formats", url).toString()
                
                withContext(Dispatchers.Main) {
                    val resultJson = JSONObject(result)
                    if (resultJson.has("error")) {
                        _uiState.value = VGetUiState.Error(resultJson.getString("error"))
                    } else {
                        val formats = resultJson.getJSONArray("formats")
                        val title = resultJson.optString("title", "Video")
                        val thumbnail = resultJson.optString("thumbnail", "")
                        val duration = resultJson.optDouble("duration", 0.0)
                        val hashtags = runCatching {
                            val arr = resultJson.optJSONArray("hashtags")
                            (0 until (arr?.length() ?: 0)).map { arr!!.getString(it) }
                        }.getOrDefault(emptyList())

                        _uiState.value = VGetUiState.FormatSelection(
                            url = url,
                            title = title,
                            thumbnail = thumbnail,
                            duration = duration,
                            hashtags = hashtags,
                            formats = (0 until formats.length()).map { i ->
                                val obj = formats.getJSONObject(i)
                                val rawLabel = obj.getString("label")
                                val translatedLabel = when (rawLabel) {
                                    "KEY_LABEL_BEST_QUALITY" -> getApplication<Application>().getString(com.ns1.vget.R.string.label_best_quality)
                                    "KEY_LABEL_MANUAL_VIDEO" -> getApplication<Application>().getString(com.ns1.vget.R.string.label_manual_video)
                                    "KEY_LABEL_MANUAL_PHOTO" -> getApplication<Application>().getString(com.ns1.vget.R.string.label_manual_photo)
                                    else -> rawLabel
                                }
                                FormatInfo(obj.getString("id"), translatedLabel)
                            }
                        )
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _uiState.value = VGetUiState.Error(e.message ?: "Erro ao buscar formatos")
                }
            }
        }
    }

    fun startDownload(formatId: String, optimize: Boolean, duration: Double) {
        val state = _uiState.value
        if (state is VGetUiState.FormatSelection) {
            downloadManager.startDownload(state.url, formatId, optimize, duration, state.title) { downloadState ->
                viewModelScope.launch(Dispatchers.Main) {
                    _uiState.value = VGetUiState.Downloading(downloadState)
                    if (downloadState is DownloadState.Finished) {
                        _downloadUrl.value = "" // Limpa o link ao finalizar
                        loadHistory()
                    }
                }
            }
        }
    }

    fun resetState() {
        _uiState.value = VGetUiState.Idle
    }

    fun loadHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            val list = mutableListOf<DownloadItem>()
            loadMedia(list, isImages = false)
            loadMedia(list, isImages = true)
            list.sortByDescending { it.dateAdded }
            _history.value = list
        }
    }

    private fun loadMedia(list: MutableList<DownloadItem>, isImages: Boolean) {
        val context = getApplication<Application>().applicationContext
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (isImages) MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            else MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            if (isImages) MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = mutableListOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_ADDED
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) projection.add(MediaStore.MediaColumns.RELATIVE_PATH)
        else projection.add(MediaStore.MediaColumns.DATA)

        context.contentResolver.query(collection, projection.toTypedArray(), null, null, null)?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
            val pathIndex = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
            else cursor.getColumnIndex(MediaStore.MediaColumns.DATA)

            while (cursor.moveToNext()) {
                val name = cursor.getString(nameColumn)
                val path = if (pathIndex != -1) cursor.getString(pathIndex) ?: "" else ""
                if (name.contains("VGet", ignoreCase = true) || path.contains("VGet", ignoreCase = true)) {
                    val id = cursor.getLong(idColumn)
                    val date = cursor.getLong(dateColumn)
                    val contentUri = Uri.withAppendedPath(collection, id.toString())
                    list.add(DownloadItem(name, contentUri.toString(), "Completo", 100, contentUri.toString(), false, null, date))
                }
            }
        }
    }

    fun deleteItem(item: DownloadItem) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val uri = Uri.parse(item.filePath)
                val deleted = getApplication<Application>().contentResolver.delete(uri, null, null)
                
                withContext(Dispatchers.Main) {
                    if (deleted > 0) {
                        Toast.makeText(getApplication(), "Arquivo deletado!", Toast.LENGTH_SHORT).show()
                        loadHistory()
                    } else {
                        Toast.makeText(getApplication(), "Não foi possível deletar o arquivo.", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(getApplication(), "Erro ao deletar: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    fun copyToClipboard(text: String) {
        val clipboard = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("VGet Title", text)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(getApplication(), "Título copiado!", Toast.LENGTH_SHORT).show()
    }

    fun checkForUpdates(activity: android.app.Activity) {
        val updateManager = com.ns1.vget.UpdateManager(activity)
        updateManager.checkForUpdates()
    }
}

sealed class VGetUiState {
    object Idle : VGetUiState()
    object Loading : VGetUiState()
    data class Error(val message: String) : VGetUiState()
    data class FormatSelection(
        val url: String,
        val title: String,
        val thumbnail: String,
        val duration: Double,
        val formats: List<FormatInfo>,
        val hashtags: List<String> = emptyList()
    ) : VGetUiState()
    data class Downloading(val state: DownloadState) : VGetUiState()
}

data class FormatInfo(val id: String, val label: String)
