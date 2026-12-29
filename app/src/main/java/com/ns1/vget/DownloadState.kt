package com.ns1.vget

sealed class DownloadState {
    object Idle : DownloadState()
    data class InProgress(val progress: Int, val status: String = "") : DownloadState()
    data class Finished(val title: String) : DownloadState()
    data class Error(val message: String) : DownloadState()
}
