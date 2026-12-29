package com.ns1.vget

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import java.io.File

class NotificationHelper(private val context: Context) {

    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    companion object {
        private const val CHANNEL_ID = "download_channel"
        private const val CHANNEL_NAME = "Downloads"
    }

    init {
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_LOW)
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun getNotificationBuilder(title: String): NotificationCompat.Builder {
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(title)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, 0, true)
    }

    fun updateProgress(builder: NotificationCompat.Builder, notificationId: Int, progress: Int) {
        builder.setContentText("Baixando... $progress%")
            .setProgress(100, progress, false)
        notificationManager.notify(notificationId, builder.build())
    }

    fun showCompleted(title: String, notificationId: Int, file: File?) {
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText("Download concluído com sucesso!")
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)

        file?.let {
            val fileUri = FileProvider.getUriForFile(context, "${context.packageName}.provider", it)
            
            // Ação de Abrir
            val openIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(fileUri, "video/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val openPendingIntent = PendingIntent.getActivity(context, notificationId, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            builder.addAction(android.R.drawable.ic_menu_view, "ABRIR", openPendingIntent)
            builder.setContentIntent(openPendingIntent)

            // Ação de Compartilhar
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "video/*"
                putExtra(Intent.EXTRA_STREAM, fileUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val sharePendingIntent = PendingIntent.getActivity(context, notificationId + 100, Intent.createChooser(shareIntent, "Compartilhar via"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            builder.addAction(android.R.drawable.ic_menu_share, "COMPARTILHAR", sharePendingIntent)
        }

        notificationManager.notify(notificationId, builder.build())
    }

    fun showError(title: String, notificationId: Int) {
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText("Erro ao realizar o download")
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setAutoCancel(true)
        notificationManager.notify(notificationId, builder.build())
    }
}
