package com.rrstamira.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rrstamira.app.model.AlertEvent
import com.rrstamira.app.model.AlertSeverity
import com.rrstamira.app.model.AppUiState
import com.rrstamira.app.model.ConnectionState
import com.rrstamira.app.model.DtcItem
import com.rrstamira.app.model.HealthCheckItem
import com.rrstamira.app.model.HealthStatus
import com.rrstamira.app.model.ParamStatus
import com.rrstamira.app.model.VehicleProfile
import com.rrstamira.app.model.VoltageSensorCard
import com.rrstamira.app.model.fmt
import com.rrstamira.app.ui.theme.AmberWarn
import com.rrstamira.app.ui.theme.BgDark
import com.rrstamira.app.ui.theme.BorderSubtle
import com.rrstamira.app.ui.theme.BritishGreen
import com.rrstamira.app.ui.theme.CardDark
import com.rrstamira.app.ui.theme.CardDarkElevated
import com.rrstamira.app.ui.theme.ChampagneGold
import com.rrstamira.app.ui.theme.CyanAccent
import com.rrstamira.app.ui.theme.EmeraldOk
import com.rrstamira.app.ui.theme.RedCrit
import com.rrstamira.app.ui.theme.TextPrimary
import com.rrstamira.app.ui.theme.TextSecondary
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    uiState: AppUiState,
    onRequestBtPermissions: () -> Unit,
    onRefreshDevices: () -> Unit,
    onConnectDevice: (String, String) -> Unit,
    onDisconnect: () -> Unit,
    onStartDemo: () -> Unit,
    onSetDemoScenario: (Int) -> Unit,
    onToggleVoice: () -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    onTestAlert: () -> Unit,
    onDismissBanner: () -> Unit,
    onReadDtc: () -> Unit,
    onClearDtc: () -> Unit,
    onRunRecon: () -> Unit,
    autoStartOnBt: Boolean = true,
    onToggleAutoStartBt: (Boolean) -> Unit = {},
    onCheckUpdates: () -> Unit = {},
    updateStatusText: String = "Готово к проверке релиза на GitHub",
    sessionLogs: List<String> = emptyList(),
    onClearSessionLogs: () -> Unit = {}
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showBtDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showLogsDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = BgDark,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BgDark,
                    titleContentColor = TextPrimary
                ),
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = VehicleProfile.APP_TITLE,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 19.sp,
                                color = ChampagneGold
                            )
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = CardDarkElevated,
                                border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = "L322 4.2 SC",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CyanAccent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "VIN: ${VehicleProfile.VIN}",
                            fontSize = 11.sp,
                            color = TextSecondary,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showLogsDialog = true }) {
                        Icon(
                            imageVector = Icons.Filled.Description,
                            contentDescription = "Логи сессии",
                            tint = CyanAccent
                        )
                    }
                    IconButton(onClick = onToggleKeepScreenOn) {
                        Icon(
                            imageVector = Icons.Filled.Visibility,
                            contentDescription = "Не гасить экран",
                            tint = if (uiState.keepScreenOn) ChampagneGold else TextSecondary
                        )
                    }
                    IconButton(onClick = onToggleVoice) {
                        Icon(
                            imageVector = if (uiState.voiceAlertsEnabled) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                            contentDescription = "Оповещения",
                            tint = if (uiState.voiceAlertsEnabled) EmeraldOk else TextSecondary
                        )
                    }
                    IconButton(onClick = { showSettingsDialog = true }) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "Настройки и обновления",
                            tint = ChampagneGold
                        )
                    }
                    IconButton(
                        onClick = {
                            onRequestBtPermissions()
                            onRefreshDevices()
                            showBtDialog = true
                        }
                    ) {
                        val btColor = when (uiState.connectionState) {
                            ConnectionState.CONNECTED -> EmeraldOk
                            ConnectionState.DEMO_MODE -> ChampagneGold
                            ConnectionState.CONNECTING -> AmberWarn
                            ConnectionState.ERROR -> RedCrit
                            ConnectionState.DISCONNECTED -> TextSecondary
                        }
                        Icon(
                            imageVector = when (uiState.connectionState) {
                                ConnectionState.CONNECTED -> Icons.Filled.BluetoothConnected
                                ConnectionState.DISCONNECTED -> Icons.Filled.BluetoothDisabled
                                else -> Icons.Filled.Bluetooth
                            },
                            contentDescription = "Подключение",
                            tint = btColor
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = CardDark) {
                val tabs = listOf(
                    Triple(0, "Монитор", Icons.Filled.Speed),
                    Triple(1, "Датчики (В)", Icons.Filled.ElectricBolt),
                    Triple(2, "Контроль", Icons.Filled.HealthAndSafety),
                    Triple(3, "Ошибки", Icons.Filled.Build)
                )
                tabs.forEach { (idx, label, icon) ->
                    NavigationBarItem(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label, fontSize = 11.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = ChampagneGold,
                            selectedTextColor = ChampagneGold,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary,
                            indicatorColor = CardDarkElevated
                        )
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            ConnectionBar(
                uiState = uiState,
                onClick = {
                    onRequestBtPermissions()
                    onRefreshDevices()
                    showBtDialog = true
                }
            )

            uiState.activeBanner?.let { banner ->
                AlertBannerCard(banner = banner, onDismiss = onDismissBanner)
            }

            Box(modifier = Modifier.weight(1f)) {
                when (selectedTab) {
                    0 -> DashboardTab(
                        uiState = uiState,
                        onOpenConnect = {
                            onRequestBtPermissions()
                            onRefreshDevices()
                            showBtDialog = true
                        },
                        onStartDemo = onStartDemo
                    )
                    1 -> VoltageSensorsTab(uiState = uiState)
                    2 -> HealthCheckTab(
                        uiState = uiState,
                        onTestAlert = onTestAlert,
                        onSetDemoScenario = onSetDemoScenario
                    )
                    3 -> DtcAndReconTab(
                        uiState = uiState,
                        onReadDtc = onReadDtc,
                        onClearDtc = onClearDtc,
                        onRunRecon = onRunRecon,
                        onOpenLogs = { showLogsDialog = true }
                    )
                }
            }
        }
    }

    if (showBtDialog) {
        BluetoothConnectDialog(
            uiState = uiState,
            onDismiss = { showBtDialog = false },
            onRefresh = onRefreshDevices,
            onConnect = { mac, name ->
                showBtDialog = false
                onConnectDevice(mac, name)
            },
            onDisconnect = {
                showBtDialog = false
                onDisconnect()
            },
            onStartDemo = {
                showBtDialog = false
                onStartDemo()
            }
        )
    }

    if (showSettingsDialog) {
        SettingsAndUpdateDialog(
            uiState = uiState,
            autoStartOnBt = autoStartOnBt,
            updateStatusText = updateStatusText,
            onToggleAutoStartBt = onToggleAutoStartBt,
            onToggleKeepScreenOn = onToggleKeepScreenOn,
            onToggleVoice = onToggleVoice,
            onCheckUpdates = onCheckUpdates,
            onOpenLogs = {
                showSettingsDialog = false
                showLogsDialog = true
            },
            onDismiss = { showSettingsDialog = false }
        )
    }

    if (showLogsDialog) {
        SessionLogsDialog(
            uiState = uiState,
            sessionLogs = sessionLogs,
            onClearLogs = onClearSessionLogs,
            onDismiss = { showLogsDialog = false }
        )
    }
}

@Composable
private fun SettingsAndUpdateDialog(
    uiState: AppUiState,
    autoStartOnBt: Boolean,
    updateStatusText: String,
    onToggleAutoStartBt: (Boolean) -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    onToggleVoice: () -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenLogs: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardDarkElevated,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Settings, null, tint = ChampagneGold)
                Spacer(Modifier.width(8.dp))
                Text("Настройки и обновления", color = ChampagneGold, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CardDark,
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Автостарт по Bluetooth", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text("Открывать RR_Stamira при подключении vLinker MC", color = TextSecondary, fontSize = 11.sp)
                            }
                            Switch(
                                checked = autoStartOnBt,
                                onCheckedChange = onToggleAutoStartBt,
                                colors = SwitchDefaults.colors(checkedThumbColor = BgDark, checkedTrackColor = EmeraldOk)
                            )
                        }
                        HorizontalDivider(color = BorderSubtle)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Не гасить экран", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text("Держать панель телеметрии активной в поездке", color = TextSecondary, fontSize = 11.sp)
                            }
                            Switch(
                                checked = uiState.keepScreenOn,
                                onCheckedChange = { onToggleKeepScreenOn() },
                                colors = SwitchDefaults.colors(checkedThumbColor = BgDark, checkedTrackColor = ChampagneGold)
                            )
                        }
                        HorizontalDivider(color = BorderSubtle)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Голосовые тревоги", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text("Озвучка перегрева, просадки АКБ и ошибок", color = TextSecondary, fontSize = 11.sp)
                            }
                            Switch(
                                checked = uiState.voiceAlertsEnabled,
                                onCheckedChange = { onToggleVoice() },
                                colors = SwitchDefaults.colors(checkedThumbColor = BgDark, checkedTrackColor = CyanAccent)
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CardDark,
                    border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.55f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.SystemUpdate, null, tint = ChampagneGold, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Обновление APK без удаления", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Text(
                            "Установка нового APK поверх текущей версии с тем же ключом подписи сохраняет настройки и MAC-адрес адаптера.",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                        Text(updateStatusText, color = CyanAccent, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        Button(
                            onClick = onCheckUpdates,
                            colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = BgDark),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Проверить релиз на GitHub", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                OutlinedButton(
                    onClick = onOpenLogs,
                    border = BorderStroke(1.dp, CyanAccent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Description, null, tint = CyanAccent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Открыть экран логов сессии", color = CyanAccent)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть", color = ChampagneGold, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun SessionLogsDialog(
    uiState: AppUiState,
    sessionLogs: List<String>,
    onClearLogs: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var logMode by remember { mutableIntStateOf(0) }

    val textToShow = when (logMode) {
        0 -> {
            val base = buildList {
                add("Связь: ${uiState.connectionState.labelRu} | ${uiState.statusMessage}")
                if (uiState.reconReportText.isNotBlank()) add(uiState.reconReportText)
                addAll(sessionLogs)
            }
            if (base.size <= 1 && sessionLogs.isEmpty()) {
                "Логов сессии пока нет. Подключите vLinker MC или запустите разведку блоков."
            } else {
                base.joinToString("\n")
            }
        }
        1 -> {
            if (uiState.dtcList.isEmpty()) "Кодов DTC в памяти нет."
            else uiState.dtcList.joinToString("\n") { "${it.code} [${it.categoryRu}] — ${it.titleRu}" }
        }
        else -> {
            if (uiState.alertLog.isEmpty()) "Тревожных событий за поездку не было."
            else uiState.alertLog.joinToString("\n") { "[${it.timeText}] ${it.title}: ${it.message}" }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardDarkElevated,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Description, null, tint = CyanAccent)
                Spacer(Modifier.width(8.dp))
                Text("Логи сессии и ошибок", color = TextPrimary, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Сессия", 1 to "DTC", 2 to "Алерты").forEach { (idx, title) ->
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { logMode = idx },
                            shape = RoundedCornerShape(8.dp),
                            color = if (logMode == idx) ChampagneGold.copy(alpha = 0.22f) else CardDark,
                            border = BorderStroke(1.dp, if (logMode == idx) ChampagneGold else BorderSubtle)
                        ) {
                            Text(
                                text = title,
                                color = if (logMode == idx) ChampagneGold else TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(vertical = 6.dp),
                                maxLines = 1
                            )
                        }
                    }
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 200.dp, max = 360.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = BgDark,
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Text(
                        text = textToShow,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = TextPrimary,
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { clipboard.setText(AnnotatedString(textToShow)) },
                        border = BorderStroke(1.dp, CyanAccent),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.ContentCopy, null, tint = CyanAccent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Копировать", color = CyanAccent, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "RR_Stamira Логи сессии")
                                putExtra(Intent.EXTRA_TEXT, textToShow)
                            }
                            context.startActivity(Intent.createChooser(intent, "Отправить логи"))
                        },
                        border = BorderStroke(1.dp, EmeraldOk),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Share, null, tint = EmeraldOk, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Экспорт", color = EmeraldOk, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onClearLogs) {
                Text("Очистить", color = AmberWarn)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun ConnectionBar(uiState: AppUiState, onClick: () -> Unit) {
    val dotColor = when (uiState.connectionState) {
        ConnectionState.CONNECTED -> EmeraldOk
        ConnectionState.DEMO_MODE -> ChampagneGold
        ConnectionState.CONNECTING -> AmberWarn
        ConnectionState.ERROR -> RedCrit
        ConnectionState.DISCONNECTED -> TextSecondary
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(10.dp),
        color = CardDark,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = uiState.connectionState.labelRu,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )
                Text(
                    text = uiState.statusMessage,
                    fontSize = 11.sp,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "Выбрать",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = ChampagneGold
            )
        }
    }
}

@Composable
private fun AlertBannerCard(banner: AlertEvent, onDismiss: () -> Unit) {
    val bg = if (banner.severity == AlertSeverity.CRITICAL) Color(0xFF4B0C18) else Color(0xFF452700)
    val border = if (banner.severity == AlertSeverity.CRITICAL) RedCrit else AmberWarn
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.5.dp, border)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (banner.severity == AlertSeverity.CRITICAL) Icons.Filled.Error else Icons.Filled.Warning,
                contentDescription = null,
                tint = border,
                modifier = Modifier.size(26.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(banner.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(banner.message, color = Color(0xFFF3F6F8), fontSize = 12.sp)
            }
            TextButton(onClick = onDismiss) {
                Text("ОК", color = ChampagneGold, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun DashboardTab(
    uiState: AppUiState,
    onOpenConnect: () -> Unit,
    onStartDemo: () -> Unit
) {
    val s = uiState.snapshot

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (uiState.connectionState == ConnectionState.DISCONNECTED) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardDarkElevated),
                    border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Range Rover L322 • 4.2 V8 Supercharged",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = ChampagneGold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Подключите адаптер Vgate vLinker MC по Bluetooth или запустите Демо-режим, чтобы проверить интерфейс и голосовые оповещения прямо сейчас.",
                            fontSize = 13.sp,
                            color = TextSecondary
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onOpenConnect,
                                colors = ButtonDefaults.buttonColors(containerColor = BritishGreen, contentColor = Color.White),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Bluetooth, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("vLinker MC")
                            }
                            OutlinedButton(
                                onClick = onStartDemo,
                                border = BorderStroke(1.dp, ChampagneGold),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.PlayArrow, null, Modifier.size(18.dp), tint = ChampagneGold)
                                Spacer(Modifier.width(6.dp))
                                Text("Демо-режим", color = ChampagneGold)
                            }
                        }
                    }
                }
            }
        }

        item {
            val hr = uiState.healthReport
            val color = healthColor(hr.overallStatus)
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                border = BorderStroke(1.2.dp, color.copy(alpha = 0.75f)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(color.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (hr.overallStatus == HealthStatus.PENDING) "—" else "${hr.scorePercent}%",
                            color = color,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(hr.verdictTitle, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
                        Text(hr.verdictSubtitle, fontSize = 12.sp, color = TextSecondary)
                    }
                }
            }
        }

        item { SectionHeader("ТЕМПЕРАТУРЫ ЖИДКОСТЕЙ И АГРЕГАТОВ") }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    modifier = Modifier.weight(1f),
                    title = "Охлажд. жидкость",
                    value = s.coolantTempC.fmt(0),
                    unit = "°C",
                    norm = "Норма 82–98°C",
                    status = evalRange(s.coolantTempC, warnHigh = 100.0, critHigh = 105.0),
                    history = uiState.coolantHistory
                )
                MetricTile(
                    modifier = Modifier.weight(1f),
                    title = "Впуск / Компрессор",
                    value = s.intakeAirTempC.fmt(0),
                    unit = "°C",
                    norm = "Помпа SC < 58°C",
                    status = evalRange(s.intakeAirTempC, warnHigh = 58.0, critHigh = 72.0),
                    history = uiState.iatHistory
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    modifier = Modifier.weight(1f),
                    title = "Масло АКПП ZF 6HP26",
                    value = s.atfTempC.fmt(0),
                    unit = "°C",
                    norm = "Норма до 95°C",
                    status = evalRange(s.atfTempC, warnHigh = 98.0, critHigh = 110.0),
                    history = uiState.atfHistory
                )
                MetricTile(
                    modifier = Modifier.weight(1f),
                    title = "Бортсеть (АКБ)",
                    value = s.batteryVoltageV.fmt(2),
                    unit = "В",
                    norm = "13.6–14.7 В",
                    status = evalVoltage(s.batteryVoltageV, (s.rpm ?: 0.0) > 350.0),
                    history = uiState.voltageHistory
                )
            }
        }

        item { SectionHeader("ТОПЛИВНАЯ СИСТЕМА, ВОЗДУХ И ДВИГАТЕЛЬ V8") }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    modifier = Modifier.weight(1f),
                    title = "Давление в рампе",
                    value = s.fuelRailPressureBar.fmt(2),
                    unit = "бар",
                    norm = "Норма 3.5–4.5 бар",
                    status = evalFuelPressure(s.fuelRailPressureBar, (s.rpm ?: 0.0) > 350.0),
                    history = uiState.fuelPressureHistory
                )
                MetricTile(
                    modifier = Modifier.weight(1f),
                    title = "Расход воздуха (MAF)",
                    value = s.mafGramsSec.fmt(1),
                    unit = "г/с",
                    norm = "ХХ 4.0–6.8 г/с",
                    status = if (s.mafGramsSec == null) ParamStatus.NO_DATA else ParamStatus.OK,
                    history = emptyList()
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    modifier = Modifier.weight(1f),
                    title = "Коррекция Б1 (LTFT)",
                    value = s.ltftBank1Pct.fmt(1),
                    unit = "%",
                    norm = "Норма ±8%",
                    status = evalTrim(s.ltftBank1Pct),
                    history = emptyList()
                )
                MetricTile(
                    modifier = Modifier.weight(1f),
                    title = "Коррекция Б2 (LTFT)",
                    value = s.ltftBank2Pct.fmt(1),
                    unit = "%",
                    norm = "Норма ±8%",
                    status = evalTrim(s.ltftBank2Pct),
                    history = emptyList()
                )
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                border = BorderStroke(1.dp, BorderSubtle),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoRow("Обороты двигателя", "${s.rpm.fmt(0)} об/мин")
                    HorizontalDivider(color = BorderSubtle)
                    InfoRow("Нагрузка на двигатель", "${s.engineLoadPct.fmt(1)} %")
                    HorizontalDivider(color = BorderSubtle)
                    InfoRow("Давление во впуске (MAP)", "${s.manifoldPressureKpa.fmt(0)} кПа")
                    HorizontalDivider(color = BorderSubtle)
                    InfoRow("Угол опережения зажигания", "${s.timingAdvanceDeg.fmt(1)} °")
                    HorizontalDivider(color = BorderSubtle)
                    InfoRow("Положение дросселя", "${s.throttlePosPct.fmt(1)} %")
                    HorizontalDivider(color = BorderSubtle)
                    InfoRow("Краткоср. коррекции Б1 / Б2", "${s.stftBank1Pct.fmt(1)}%  /  ${s.stftBank2Pct.fmt(1)}%")
                    HorizontalDivider(color = BorderSubtle)
                    InfoRow("Температура масла ДВС / Улица", "${s.oilTempC.fmt(0)} °C  /  ${s.ambientTempC.fmt(0)} °C")
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    unit: String,
    norm: String,
    status: ParamStatus,
    history: List<Float>
) {
    val accent = paramColor(status)
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(1.2.dp, if (status == ParamStatus.OK || status == ParamStatus.NO_DATA) BorderSubtle else accent),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, fontSize = 12.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = value,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (status == ParamStatus.NO_DATA) TextSecondary else accent
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = unit,
                    fontSize = 13.sp,
                    color = TextSecondary,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            if (history.size >= 3) {
                Spacer(Modifier.height(6.dp))
                Sparkline(data = history, color = accent, modifier = Modifier.fillMaxWidth().height(26.dp))
            } else {
                Spacer(Modifier.height(6.dp))
            }
            Text(norm, fontSize = 10.sp, color = TextSecondary)
        }
    }
}

@Composable
private fun Sparkline(data: List<Float>, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        if (data.size < 2) return@Canvas
        val minVal = data.minOrNull() ?: 0f
        val maxVal = data.maxOrNull() ?: 1f
        val range = (maxVal - minVal).takeIf { it > 0.01f } ?: 1f
        val stepX = size.width / (data.size - 1)
        val path = Path()
        data.forEachIndexed { idx, v ->
            val x = idx * stepX
            val y = size.height - ((v - minVal) / range) * (size.height * 0.85f) - size.height * 0.07f
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path = path, color = color, style = Stroke(width = 4f, cap = StrokeCap.Round))
    }
}

@Composable
private fun VoltageSensorsTab(uiState: AppUiState) {
    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDarkElevated),
                border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        "Раннее выявление деградации датчиков",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = ChampagneGold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Здесь отслеживаются реальные напряжения питания, лямбда-зондов, рассогласование дорожек педали газа и дрейф ДМРВ — чтобы увидеть проблему до появления Check Engine.",
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                }
            }
        }

        if (uiState.voltageSensors.isEmpty()) {
            item {
                Text(
                    "Нет активных данных. Подключите vLinker MC или включите Демо-режим на вкладке «Монитор».",
                    color = TextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            items(uiState.voltageSensors, key = { it.id }) { card ->
                VoltageCardView(card)
            }
        }
    }
}

@Composable
private fun VoltageCardView(card: VoltageSensorCard) {
    val accent = paramColor(card.status)
    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(1.2.dp, if (card.status == ParamStatus.OK || card.status == ParamStatus.NO_DATA) BorderSubtle else accent),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(card.nameRu, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                    Text(card.subtitleRu, fontSize = 11.sp, color = TextSecondary)
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.2f)
                ) {
                    Text(
                        text = card.status.labelRu,
                        color = accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = card.valueText,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    fontFamily = FontFamily.Monospace
                )
                Text(card.normRangeText, fontSize = 11.sp, color = TextSecondary)
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { card.normalizedFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = accent,
                trackColor = CardDarkElevated
            )
            Spacer(Modifier.height(8.dp))
            Text(card.healthHintRu, fontSize = 12.sp, color = TextSecondary)
        }
    }
}

@Composable
private fun HealthCheckTab(
    uiState: AppUiState,
    onTestAlert: () -> Unit,
    onSetDemoScenario: (Int) -> Unit
) {
    val hr = uiState.healthReport
    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDarkElevated),
                border = BorderStroke(1.2.dp, healthColor(hr.overallStatus)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Индекс стабильности:",
                            color = TextSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (hr.overallStatus == HealthStatus.PENDING) "—" else "${hr.scorePercent} / 100",
                            color = healthColor(hr.overallStatus),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 20.sp
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(hr.verdictTitle, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                    Text(hr.verdictSubtitle, fontSize = 12.sp, color = TextSecondary)
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onTestAlert,
                        border = BorderStroke(1.dp, ChampagneGold),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.VolumeUp, null, tint = ChampagneGold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Проверить голосовое оповещение", color = ChampagneGold)
                    }
                }
            }
        }

        if (uiState.connectionState == ConnectionState.DEMO_MODE) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardDark),
                    border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Сценарии проверки (Демо-режим)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = ChampagneGold)
                        Text("Текущий: ${uiState.demoFaultScenario}", fontSize = 12.sp, color = TextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onSetDemoScenario(0) }, modifier = Modifier.weight(1f)) {
                                Text("Норма", fontSize = 12.sp, color = EmeraldOk)
                            }
                            OutlinedButton(onClick = { onSetDemoScenario(1) }, modifier = Modifier.weight(1f)) {
                                Text("Перегрев", fontSize = 12.sp, color = RedCrit)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onSetDemoScenario(2) }, modifier = Modifier.weight(1f)) {
                                Text("АКБ / Лямбда", fontSize = 12.sp, color = AmberWarn)
                            }
                            OutlinedButton(onClick = { onSetDemoScenario(3) }, modifier = Modifier.weight(1f)) {
                                Text("Подсос / Педаль", fontSize = 12.sp, color = AmberWarn)
                            }
                        }
                    }
                }
            }
        }

        item { SectionHeader("АВТОМАТИЧЕСКИЕ ПРОВЕРКИ СИСТЕМ") }

        items(hr.items, key = { it.id }) { item ->
            HealthItemRow(item)
        }

        item { SectionHeader("ЖУРНАЛ ОПОВЕЩЕНИЙ ПОЕЗДКИ") }

        if (uiState.alertLog.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardDark),
                    border = BorderStroke(1.dp, BorderSubtle),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        "Событий тревоги пока не зафиксировано — всё спокойно.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(uiState.alertLog, key = { it.id }) { ev ->
                val c = if (ev.severity == AlertSeverity.CRITICAL) RedCrit else AmberWarn
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardDark),
                    border = BorderStroke(1.dp, c.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(ev.timeText, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = TextSecondary)
                            Spacer(Modifier.width(8.dp))
                            Text(ev.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = c)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(ev.message, fontSize = 12.sp, color = TextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthItemRow(item: HealthCheckItem) {
    val c = healthColor(item.status)
    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(1.dp, if (item.status == HealthStatus.PASS || item.status == HealthStatus.PENDING) BorderSubtle else c),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            Icon(
                imageVector = when (item.status) {
                    HealthStatus.PASS -> Icons.Filled.CheckCircle
                    HealthStatus.WARN -> Icons.Filled.Warning
                    HealthStatus.FAIL -> Icons.Filled.Error
                    HealthStatus.PENDING -> Icons.Filled.Refresh
                },
                contentDescription = null,
                tint = c,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.titleRu, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = TextPrimary, modifier = Modifier.weight(1f))
                    Text(item.valueSummary, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = c)
                }
                Spacer(Modifier.height(3.dp))
                Text(item.detailRu, fontSize = 12.sp, color = TextSecondary)
            }
        }
    }
}

@Composable
private fun DtcAndReconTab(
    uiState: AppUiState,
    onReadDtc: () -> Unit,
    onClearDtc: () -> Unit,
    onRunRecon: () -> Unit,
    onOpenLogs: () -> Unit
) {
    val context = LocalContext.current
    var showClearConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { SectionHeader("КОДЫ НЕИСПРАВНОСТЕЙ (DTC)") }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onReadDtc,
                    enabled = !uiState.isReadingDtc && !uiState.isReconRunning,
                    colors = ButtonDefaults.buttonColors(containerColor = BritishGreen, contentColor = Color.White),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Refresh, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (uiState.isReadingDtc) "Чтение..." else "Прочитать")
                }
                OutlinedButton(
                    onClick = { showClearConfirm = true },
                    enabled = !uiState.isReadingDtc && !uiState.isReconRunning,
                    border = BorderStroke(1.dp, RedCrit),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Delete, null, Modifier.size(18.dp), tint = RedCrit)
                    Spacer(Modifier.width(6.dp))
                    Text("Сбросить", color = RedCrit)
                }
            }
        }

        if (uiState.dtcList.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardDark),
                    border = BorderStroke(1.dp, EmeraldOk.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CheckCircle, null, tint = EmeraldOk)
                        Spacer(Modifier.width(10.dp))
                        Text("Ошибок в памяти ЭБУ не обнаружено.", color = TextPrimary, fontSize = 13.sp)
                    }
                }
            }
        } else {
            items(uiState.dtcList, key = { it.code }) { dtc ->
                DtcCard(dtc)
            }
        }

        item { SectionHeader("РАЗВЕДКА БЛОКОВ RANGE ROVER L322") }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDarkElevated),
                border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.BugReport, null, tint = ChampagneGold)
                        Spacer(Modifier.width(8.dp))
                        Text("Автоподбор заводских адресов HS-CAN / MS-CAN", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                    }
                    Text(
                        "Нажмите эту кнопку на заведённой машине после получения vLinker MC. Приложение безопасно опросит двигатель, АКПП ZF 6HP26, пневмоподвеску и кузовные блоки и соберёт отчёт.",
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                    Button(
                        onClick = onRunRecon,
                        enabled = !uiState.isReconRunning,
                        colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = BgDark),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Search, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (uiState.isReconRunning) "Сканирование..." else "Запустить разведку блоков L322",
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = onOpenLogs,
                        border = BorderStroke(1.dp, CyanAccent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Description, null, tint = CyanAccent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Открыть отдельное окно логов", color = CyanAccent)
                    }

                    if (uiState.reconProgressText.isNotEmpty()) {
                        Text(uiState.reconProgressText, fontSize = 12.sp, color = ChampagneGold)
                    }

                    if (uiState.reconReportText.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = BgDark,
                            border = BorderStroke(1.dp, BorderSubtle)
                        ) {
                            Text(
                                text = uiState.reconReportText,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = TextPrimary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "RR_Stamira Отчёт разведки L322")
                                    putExtra(Intent.EXTRA_TEXT, uiState.reconReportText)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Отправить отчёт разведки"))
                            },
                            border = BorderStroke(1.dp, EmeraldOk),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Share, null, tint = EmeraldOk, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Поделиться / Скопировать отчёт", color = EmeraldOk)
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = CardDarkElevated,
            title = { Text("Сбросить ошибки ЭБУ?", color = TextPrimary) },
            text = {
                Text(
                    "Команда Mode 04 сотрёт коды неисправностей и погасит Check Engine (если причина устранена).",
                    color = TextSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    onClearDtc()
                }) {
                    Text("Сбросить", color = RedCrit, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Отмена", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun DtcCard(dtc: DtcItem) {
    val c = if (dtc.isCritical) RedCrit else AmberWarn
    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(1.dp, c),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(6.dp), color = c.copy(alpha = 0.22f)) {
                    Text(
                        text = dtc.code,
                        color = c,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(dtc.categoryRu, fontSize = 11.sp, color = TextSecondary)
            }
            Spacer(Modifier.height(6.dp))
            Text(dtc.titleRu, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
            Spacer(Modifier.height(4.dp))
            Text(dtc.adviceRu, fontSize = 12.sp, color = TextSecondary)
        }
    }
}

@Composable
private fun BluetoothConnectDialog(
    uiState: AppUiState,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onConnect: (String, String) -> Unit,
    onDisconnect: () -> Unit,
    onStartDemo: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardDarkElevated,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Подключение к авто", color = ChampagneGold, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Обновить", tint = TextSecondary)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Сначала выполните сопряжение Vgate vLinker MC в настройках Bluetooth телефона (обычно PIN 1234), затем выберите его здесь:",
                    fontSize = 12.sp,
                    color = TextSecondary
                )

                if (uiState.pairedDevices.isEmpty()) {
                    Text(
                        "Сопряжённые Bluetooth-устройства не найдены (проверьте, что Bluetooth включён и выдано разрешение).",
                        fontSize = 12.sp,
                        color = AmberWarn
                    )
                } else {
                    uiState.pairedDevices.take(8).forEach { dev ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onConnect(dev.address, dev.name) },
                            shape = RoundedCornerShape(10.dp),
                            color = CardDark,
                            border = BorderStroke(1.dp, if (dev.isRecommended) EmeraldOk else BorderSubtle)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.Bluetooth,
                                    null,
                                    tint = if (dev.isRecommended) EmeraldOk else TextSecondary
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(dev.name, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Text(dev.address, color = TextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                }
                                if (dev.isRecommended) {
                                    Text("OBD", color = EmeraldOk, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = BorderSubtle, modifier = Modifier.padding(vertical = 4.dp))

                OutlinedButton(
                    onClick = onStartDemo,
                    border = BorderStroke(1.dp, ChampagneGold),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.PlayArrow, null, tint = ChampagneGold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Запустить Демо-режим", color = ChampagneGold)
                }

                if (uiState.connectionState == ConnectionState.CONNECTED || uiState.connectionState == ConnectionState.DEMO_MODE) {
                    TextButton(onClick = onDisconnect, modifier = Modifier.fillMaxWidth()) {
                        Text("Отключиться", color = RedCrit)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        color = ChampagneGold,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 2.dp)
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 13.sp, color = TextSecondary)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
    }
}

private fun paramColor(status: ParamStatus): Color = when (status) {
    ParamStatus.OK -> EmeraldOk
    ParamStatus.WARNING -> AmberWarn
    ParamStatus.CRITICAL -> RedCrit
    ParamStatus.NO_DATA -> TextSecondary
}

private fun healthColor(status: HealthStatus): Color = when (status) {
    HealthStatus.PASS -> EmeraldOk
    HealthStatus.WARN -> AmberWarn
    HealthStatus.FAIL -> RedCrit
    HealthStatus.PENDING -> TextSecondary
}

private fun evalRange(v: Double?, warnHigh: Double, critHigh: Double): ParamStatus = when {
    v == null -> ParamStatus.NO_DATA
    v >= critHigh -> ParamStatus.CRITICAL
    v >= warnHigh -> ParamStatus.WARNING
    else -> ParamStatus.OK
}

private fun evalVoltage(v: Double?, running: Boolean): ParamStatus = when {
    v == null -> ParamStatus.NO_DATA
    running && (v < 13.1 || v > 15.1) -> ParamStatus.CRITICAL
    running && (v < 13.5 || v > 14.8) -> ParamStatus.WARNING
    !running && v < 11.8 -> ParamStatus.CRITICAL
    else -> ParamStatus.OK
}

private fun evalFuelPressure(v: Double?, running: Boolean): ParamStatus = when {
    v == null -> ParamStatus.NO_DATA
    running && (v < 2.6 || v > 5.5) -> ParamStatus.CRITICAL
    running && (v < 3.1 || v > 4.9) -> ParamStatus.WARNING
    else -> ParamStatus.OK
}

private fun evalTrim(v: Double?): ParamStatus = when {
    v == null -> ParamStatus.NO_DATA
    abs(v) >= 14.0 -> ParamStatus.CRITICAL
    abs(v) >= 9.0 -> ParamStatus.WARNING
    else -> ParamStatus.OK
}
