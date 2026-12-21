package com.rrstamira.app

import android.Manifest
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rrstamira.app.model.ConnectionState
import com.rrstamira.app.ui.screens.MainScreen
import com.rrstamira.app.ui.theme.RRStamiraTheme
import com.rrstamira.app.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val vm: MainViewModel = viewModel()
            val uiState by vm.uiState.collectAsState()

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

            LaunchedEffect(uiState.savedDeviceAddress, uiState.pairedDevices) {
                val savedMac = uiState.savedDeviceAddress
                if (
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
                    onRunRecon = { vm.runBlockRecon() }
                )
            }
        }
    }
}
