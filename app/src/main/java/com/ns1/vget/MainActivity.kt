package com.ns1.vget

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import com.ns1.vget.ui.MainViewModel
import com.ns1.vget.ui.VGetApp
import androidx.appcompat.app.AppCompatActivity
import java.io.File

class MainActivity : AppCompatActivity() {

    private val viewModel: MainViewModel by viewModels()

    companion object {
        fun getDownloadsDirectory(context: Context): File {
            val downloadsDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "VGet")
            if (!downloadsDir.exists()) {
                downloadsDir.mkdirs()
            }
            return downloadsDir
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Se já existe uma instância desta activity, fecha esta duplicada
        // (evita múltiplas abas ao reabrir o app pelo launcher)
        if (!isTaskRoot) {
            finish()
            return
        }

        FFmpegKitConfig.enableRedirection()

        if (!Python.isStarted()) {
            Python.start(AndroidPlatform(this))
        }

        setContent {
            VGetApp()
        }

        handleIntent(intent)
        checkPermissions()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun checkPermissions() {
        val permissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
            permissions.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            permissions.add(Manifest.permission.READ_MEDIA_VIDEO)
        }

        val toRequest = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (toRequest.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, toRequest.toTypedArray(), 100)
        }
    }

    private fun handleIntent(intent: Intent) {
        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            sharedText?.let { text ->
                val url = extractUrl(text)
                viewModel.setUrl(url)
                viewModel.fetchFormats() // Dispara a busca automática
            }
        }
    }

    private fun extractUrl(text: String): String {
        val urlRegex = "(https?://[\\s\\S]+)".toRegex()
        return urlRegex.find(text)?.value?.split(" ")?.firstOrNull() ?: text
    }
}
