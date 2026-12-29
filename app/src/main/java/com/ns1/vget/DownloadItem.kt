package com.ns1.vget

data class DownloadItem(
    var title: String,
    val url: String,
    var status: String = "Iniciando...",
    var progress: Int = 0,
    var filePath: String? = null,
    var isActive: Boolean = true,
    var thumbnailUrl: String? = null,
    var dateAdded: Long = 0
)
