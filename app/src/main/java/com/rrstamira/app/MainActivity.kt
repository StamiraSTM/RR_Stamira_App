package com.rrstamira.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rrstamira.app.model.ConnectionState
import com.rrstamira.app.ui.screens.MainScreen
import com.rrstamira.app.ui.theme.RRStamiraTheme
import com.rrstamira.app.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : ComponentActivity() {

    private val repoApi = "https://api.github.com/repos/StamiraSTM/RR_Stamira_App/releases/latest"
    private val repoReleasesPage = "https://github.com/StamiraSTM/RR_Stamira_App/releases"

    private fun getInstalledVersionLabel(): String {
        return try {
            val pInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0)
            }
            val versionName = pInfo.versionName ?: "unknown"
            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode.toLong()
            }
            "v$versionName (code $versionCode)"
        } catch (_: Exception) {
            "v?"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val installedVersion = getInstalledVersionLabel()

        setContent {
            val vm: MainViewModel = viewModel()
            val uiState by vm.uiState.collectAsState()
            val sessionLogs by vm.sessionLogs.collectAsState()

            val prefs = remember {
                getSharedPreferences("rr_stamira_prefs", Context.MODE_PRIVATE)
            }
            var autoStartOnBt by remember {
                mutableStateOf(prefs.getBoolean("auto_start_bt", true))
            }
            var updateStatusText by remember {
                mutableStateOf("Установлено: $installedVersion · Готово к проверке релиза на GitHub")
            }
            val scope = rememberCoroutineScope()

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) {
                vm.refreshPairedDevices()
            }

            fun requestBtPermissions() {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.BLUETOOTH_CONNECT,
                            Manifest.permission.BLUETOOTH_SCAN
                        )
                    )
                }
            }

            LaunchedEffect(Unit) {
                requestBtPermissions()
            }

            LaunchedEffect(autoStartOnBt, uiState.savedDeviceAddress, uiState.pairedDevices) {
                val savedMac = uiState.savedDeviceAddress
                if (
                    autoStartOnBt &&
                    savedMac != null &&
                    uiState.connectionState == ConnectionState.DISCONNECTED
                ) {
                    val device = uiState.pairedDevices.firstOrNull { it.address == savedMac }
                    if (device != null) {
                        vm.connectToDevice(device.address, device.name)
                    }
                }
            }

            LaunchedEffect(uiState.keepScreenOn) {
                if (uiState.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            RRStamiraTheme {
                MainScreen(
                    uiState = uiState,
                    onRequestBtPermissions = { requestBtPermissions() },
                    onRefreshDevices = { vm.refreshPairedDevices() },
                    onConnectDevice = { mac, name -> vm.connectToDevice(mac, name) },
                    onDisconnect = { vm.disconnect() },
                    onStartDemo = { vm.startDemoMode() },
                    onSetDemoScenario = { vm.setDemoScenario(it) },
                    onToggleVoice = { vm.toggleVoiceAlerts() },
                    onToggleKeepScreenOn = { vm.toggleKeepScreenOn() },
                    onTestAlert = { vm.testVoiceAlert() },
                    onDismissBanner = { vm.dismissBanner() },
                    onReadDtc = { vm.readDtcCodes() },
                    onClearDtc = { vm.clearDtcCodes() },
                    onRunRecon = { vm.runBlockRecon() },
                    autoStartOnBt = autoStartOnBt,
                    onToggleAutoStartBt = { enabled ->
                        autoStartOnBt = enabled
                        prefs.edit().putBoolean("auto_start_bt", enabled).apply()
                    },
                    onCheckUpdates = {
                        updateStatusText = "Установлено: $installedVersion · Проверка GitHub Releases..."
                        scope.launch {
                            val result = checkLatestRelease()
                            result.onSuccess { (tag, url) ->
                                updateStatusText = "Установлено: $installedVersion · Найден релиз $tag"
                                openUrl(url)
                            }.onFailure { err ->
                                updateStatusText = "Установлено: $installedVersion · Ошибка: ${err.message ?: "нет связи"}"
                                openUrl(repoReleasesPage)
                            }
                        }
                    },
                    updateStatusText = updateStatusText,
                    sessionLogs = sessionLogs,
                    onClearSessionLogs = { vm.clearSessionLogs() }
                )
            }
        }
    }

    private suspend fun checkLatestRelease(): Result<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            try {
                val conn = (URL(repoApi).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "RR_Stamira_App")
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    conn.disconnect()
                    return@withContext Result.failure(Exception("HTTP $code"))
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()

                val json = JSONObject(body)
                val tag = json.optString("tag_name", "latest")
                val htmlUrl = json.optString("html_url", repoReleasesPage)
                val assets = json.optJSONArray("assets")
                var apkUrl: String? = null

                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url", null)
                            break
                        }
                    }
                }

                Result.success(tag to (apkUrl ?: htmlUrl))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun openUrl(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }
}
