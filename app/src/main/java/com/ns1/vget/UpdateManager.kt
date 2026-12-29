package com.ns1.vget

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.appcompat.app.AlertDialog
import com.chaquo.python.Python
import com.google.firebase.ktx.Firebase
import com.google.firebase.remoteconfig.ktx.remoteConfig
import com.google.firebase.remoteconfig.ktx.remoteConfigSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject

class UpdateManager(private val activity: Activity) {

    private val remoteConfig = Firebase.remoteConfig

    init {
        val configSettings = remoteConfigSettings {
            minimumFetchIntervalInSeconds = 3600 // Verifica a cada 1 hora
        }
        remoteConfig.setConfigSettingsAsync(configSettings)
        remoteConfig.setDefaultsAsync(mapOf(
            "latest_version_code" to 13L,
            "update_url" to "https://vgetpro.github.io/"
        ))
    }

    fun checkForUpdates() {
        // Abre o site oficial para conferir novidades e baixar a última versão
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://vgetpro.github.io/"))
            activity.startActivity(intent)
        } catch (e: Exception) {
            Log.e("UpdateManager", "Erro ao abrir link de atualização: ${e.message}")
        }
        
        // Mantém a verificação em background do motor yt-dlp
        updatePythonEngine()
    }

    private fun checkAppUpdate() {
        remoteConfig.fetchAndActivate().addOnCompleteListener { task ->
            if (task.isSuccessful) {
                val latestVersionCode = remoteConfig.getLong("latest_version_code")
                val currentVersionCode = try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        activity.packageManager.getPackageInfo(activity.packageName, 0).longVersionCode
                    } else {
                        @Suppress("DEPRECATION")
                        activity.packageManager.getPackageInfo(activity.packageName, 0).versionCode.toLong()
                    }
                } catch (e: Exception) {
                    0L
                }

                if (latestVersionCode > currentVersionCode) {
                    showUpdateDialog(remoteConfig.getString("update_url"))
                }
            }
        }
    }

    private fun updatePythonEngine() {
        // Rodamos em IO para não travar a UI durante o download do pip
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val py = Python.getInstance()
                val module = py.getModule("downloader")
                Log.d("VGet", "Iniciando verificação de atualização do yt-dlp...")
                
                val result = module.callAttr("update_ydl").toString()
                val json = JSONObject(result)
                
                val status = json.getString("status")
                if (status == "success") {
                    val version = json.getString("version")
                    Log.d("VGet", "yt-dlp atualizado com sucesso! Versão atual: $version")
                    activity.runOnUiThread {
                        android.widget.Toast.makeText(activity, "Motor yt-dlp atualizado para $version", android.widget.Toast.LENGTH_SHORT).show()
                    }
                } else if (status == "info") {
                    Log.i("VGet", "Info yt-dlp: ${json.getString("message")}")
                } else {
                    Log.e("VGet", "Erro ao atualizar yt-dlp: ${json.getString("message")}")
                }
            } catch (e: Exception) {
                Log.e("VGet", "Falha na execução do UpdateManager Python: ${e.message}")
            }
        }
    }

    private fun showUpdateDialog(updateUrl: String) {
        AlertDialog.Builder(activity)
            .setTitle("Atualização Disponível")
            .setMessage("Uma nova versão do VGet Pro está disponível no site oficial.")
            .setPositiveButton("Ir para o Site") { _, _ ->
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://vgetpro.github.io/"))
                activity.startActivity(intent)
            }
            .setNegativeButton("Depois", null)
            .setCancelable(false)
            .show()
    }
}
