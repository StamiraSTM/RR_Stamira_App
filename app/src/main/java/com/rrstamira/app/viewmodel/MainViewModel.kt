package com.rrstamira.app.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rrstamira.app.alerts.AlertManager
import com.rrstamira.app.data.DtcDictionary
import com.rrstamira.app.engine.HealthCheckEngine
import com.rrstamira.app.model.AlertEvent
import com.rrstamira.app.model.AlertSeverity
import com.rrstamira.app.model.AppUiState
import com.rrstamira.app.model.ConnectionState
import com.rrstamira.app.model.TelemetrySnapshot
import com.rrstamira.app.model.fmt
import com.rrstamira.app.obd.BluetoothObdClient
import com.rrstamira.app.obd.ObdProtocol
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("rr_stamira_prefs", Context.MODE_PRIVATE)
    private val btClient = BluetoothObdClient(application)
    private val alertManager = AlertManager(application)

    private val _uiState = MutableStateFlow(
        AppUiState(
            savedDeviceAddress = prefs.getString("last_bt_mac", null),
            voiceAlertsEnabled = prefs.getBoolean("voice_alerts", true),
            keepScreenOn = prefs.getBoolean("keep_screen_on", true)
        )
    )
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private var pollingJob: Job? = null
    private var demoJob: Job? = null
    private var demoScenarioMode: Int = 0
    private var demoTick: Int = 0
    private var hasLiveFuelPressure: Boolean = false
    private var lastFuelPidSource: String = "none"
    private var fuelMissStreak: Int = 0

    init {
        alertManager.enabled = _uiState.value.voiceAlertsEnabled
        refreshPairedDevices()
    }

    fun refreshPairedDevices() {
        val list = btClient.getPairedDevices()
        _uiState.update { it.copy(pairedDevices = list) }
    }

    fun toggleVoiceAlerts() {
        val next = !_uiState.value.voiceAlertsEnabled
        alertManager.enabled = next
        prefs.edit().putBoolean("voice_alerts", next).apply()
        _uiState.update { it.copy(voiceAlertsEnabled = next) }
    }

    fun toggleKeepScreenOn() {
        val next = !_uiState.value.keepScreenOn
        prefs.edit().putBoolean("keep_screen_on", next).apply()
        _uiState.update { it.copy(keepScreenOn = next) }
    }

    fun testVoiceAlert() {
        alertManager.speakTest()
        pushAlert(
            key = "manual_test_${System.currentTimeMillis()}",
            title = "Тест оповещения",
            message = "Звуковые и голосовые уведомления RR_Stamira работают исправно.",
            spokenText = "",
            severity = AlertSeverity.WARNING,
            speakAlreadyDone = true
        )
    }

    fun dismissBanner() {
        _uiState.update { it.copy(activeBanner = null) }
    }

    fun connectToDevice(address: String, name: String) {
        stopDemoMode()
        pollingJob?.cancel()
        hasLiveFuelPressure = false
        lastFuelPidSource = "none"
        fuelMissStreak = 0
        _uiState.update {
            it.copy(
                connectionState = ConnectionState.CONNECTING,
                statusMessage = "Подключаюсь к $name...",
                connectedDeviceName = name
            )
        }

        viewModelScope.launch {
            val result = btClient.connect(address)
            result.onSuccess { msg ->
                prefs.edit().putString("last_bt_mac", address).apply()
                _uiState.update {
                    it.copy(
                        connectionState = ConnectionState.CONNECTED,
                        statusMessage = msg,
                        savedDeviceAddress = address,
                        connectedDeviceName = name
                    )
                }
                readDtcCodes()
                startLivePolling()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        connectionState = ConnectionState.ERROR,
                        statusMessage = "Ошибка: ${err.message ?: "нет ответа от адаптера"}"
                    )
                }
            }
        }
    }

    fun disconnect() {
        stopDemoMode()
        pollingJob?.cancel()
        hasLiveFuelPressure = false
        fuelMissStreak = 0
        viewModelScope.launch {
            btClient.disconnect()
            _uiState.update {
                it.copy(
                    connectionState = ConnectionState.DISCONNECTED,
                    statusMessage = "Соединение закрыто",
                    connectedDeviceName = null
                )
            }
        }
    }

    private fun sanitizeFuelBar(value: Double?): Double? {
        if (value == null || value.isNaN() || value.isInfinite()) return null
        return if (value in 0.2..18.0) value else null
    }

    private fun startLivePolling() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            var cycle = 0
            while (isActive && btClient.isConnected) {
                if (_uiState.value.isReconRunning || _uiState.value.isReadingDtc) {
                    delay(400)
                    continue
                }

                try {
                    val prev = _uiState.value.snapshot
                    val ect = ObdProtocol.parseCoolantTemp(btClient.sendCommand("0105", 700)) ?: prev.coolantTempC
                    val iat = ObdProtocol.parseIntakeAirTemp(btClient.sendCommand("010F", 700)) ?: prev.intakeAirTempC
                    val rpm = ObdProtocol.parseRpm(btClient.sendCommand("010C", 700)) ?: prev.rpm
                    val load = ObdProtocol.parseEngineLoad(btClient.sendCommand("0104", 700)) ?: prev.engineLoadPct
                    val maf = ObdProtocol.parseMaf(btClient.sendCommand("0110", 700)) ?: prev.mafGramsSec
                    val batV = ObdProtocol.parseVoltageAtRv(btClient.sendCommand("ATRV", 600)) ?: prev.batteryVoltageV

                    var parsedFrp: Double? = sanitizeFuelBar(
                        ObdProtocol.parseFuelRailBarPid22(btClient.sendCommand("0122", 700))
                    )
                    if (parsedFrp != null) {
                        lastFuelPidSource = "0122"
                    } else {
                        parsedFrp = sanitizeFuelBar(
                            ObdProtocol.parseFuelRailBarPid23(btClient.sendCommand("0123", 700))
                        )
                        if (parsedFrp != null) {
                            lastFuelPidSource = "0123"
                        } else if (cycle % 4 == 0) {
                            parsedFrp = sanitizeFuelBar(
                                ObdProtocol.parseFuelPressureBarPid0A(btClient.sendCommand("010A", 700))
                            )
                            if (parsedFrp != null) lastFuelPidSource = "010A"
                        }
                    }

                    val finalFrp = if (parsedFrp != null) {
                        fuelMissStreak = 0
                        hasLiveFuelPressure = true
                        parsedFrp
                    } else {
                        fuelMissStreak++
                        if (fuelMissStreak >= 5) {
                            hasLiveFuelPressure = false
                            null
                        } else {
                            prev.fuelRailPressureBar
                        }
                    }

                    var st1 = prev.stftBank1Pct
                    var lt1 = prev.ltftBank1Pct
                    var st2 = prev.stftBank2Pct
                    var lt2 = prev.ltftBank2Pct
                    var ecuV = prev.ecuVoltageV
                    var speed = prev.speedKmh
                    var mapKpa = prev.manifoldPressureKpa
                    var timing = prev.timingAdvanceDeg
                    var throttle = prev.throttlePosPct

                    if (cycle % 2 == 0) {
                        st1 = ObdProtocol.parseFuelTrim(btClient.sendCommand("0106", 700), "06") ?: st1
                        lt1 = ObdProtocol.parseFuelTrim(btClient.sendCommand("0107", 700), "07") ?: lt1
                        st2 = ObdProtocol.parseFuelTrim(btClient.sendCommand("0108", 700), "08") ?: st2
                        lt2 = ObdProtocol.parseFuelTrim(btClient.sendCommand("0109", 700), "09") ?: lt2
                        ecuV = ObdProtocol.parseControlModuleVoltage(btClient.sendCommand("0142", 700)) ?: ecuV
                        speed = ObdProtocol.parseSpeed(btClient.sendCommand("010D", 650)) ?: speed
                        mapKpa = ObdProtocol.parseMapKpa(btClient.sendCommand("010B", 650)) ?: mapKpa
                        timing = ObdProtocol.parseTimingAdvance(btClient.sendCommand("010E", 650)) ?: timing
                        throttle = ObdProtocol.parsePercentPid(btClient.sendCommand("0111", 650), "11") ?: throttle
                    }

                    var o2b1s1 = prev.o2Bank1Sensor1V
                    var o2b1s2 = prev.o2Bank1Sensor2V
                    var o2b2s1 = prev.o2Bank2Sensor1V
                    var o2b2s2 = prev.o2Bank2Sensor2V
                    var pedD = prev.pedalChannelDPct
                    var pedE = prev.pedalChannelEPct
                    var amb = prev.ambientTempC
                    var oil = prev.oilTempC
                    var atf = prev.atfTempC

                    if (cycle % 4 == 0) {
                        o2b1s1 = ObdProtocol.parseWidebandO2Voltage(btClient.sendCommand("0124", 700), "24")
                            ?: ObdProtocol.parseNarrowO2Voltage(btClient.sendCommand("0114", 700), "14")
                            ?: o2b1s1
                        o2b2s1 = ObdProtocol.parseWidebandO2Voltage(btClient.sendCommand("0128", 700), "28")
    private fun startLivePolling() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            var cycle = 0
            var rpmMissStreak = 0

            // Гарантируем, что опрос начинается с чистого адреса двигателя/общий OBD
            btClient.sendCommand("ATCAF1", 500)
            btClient.sendCommand("ATSH7DF", 500)

            while (isActive && btClient.isConnected) {
                if (_uiState.value.isReconRunning || _uiState.value.isReadingDtc) {
                    delay(300)
                    continue
                }

                try {
                    val prev = _uiState.value.snapshot

                    // БЫСТРЫЙ ЦИКЛ (каждый проход): только рабочие параметры для мгновенной реакции на газ
                    val rawRpm = btClient.sendCommand("010C", 400)
                    val parsedRpm = ObdProtocol.parseRpm(rawRpm)
                    val rpm = if (parsedRpm != null) {
                        rpmMissStreak = 0
                        parsedRpm
                    } else {
                        rpmMissStreak++
                        if (rpmMissStreak >= 4) null else prev.rpm
                    }

                    val maf = ObdProtocol.parseMaf(btClient.sendCommand("0110", 400)) ?: prev.mafGramsSec
                    val throttle = ObdProtocol.parsePercentPid(btClient.sendCommand("0111", 400), "11") ?: prev.throttlePosPct
                    val load = ObdProtocol.parseEngineLoad(btClient.sendCommand("0104", 400)) ?: prev.engineLoadPct

                    // СРЕДНИЙ ЦИКЛ (раз в 3 прохода): температуры и бортсеть
                    var ect = prev.coolantTempC
                    var iat = prev.intakeAirTempC
                    var batV = prev.batteryVoltageV
                    var mapKpa = prev.manifoldPressureKpa
                    var timing = prev.timingAdvanceDeg
                    var speed = prev.speedKmh

                    if (cycle % 3 == 0) {
                        ect = ObdProtocol.parseCoolantTemp(btClient.sendCommand("0105", 450)) ?: ect
                        iat = ObdProtocol.parseIntakeAirTemp(btClient.sendCommand("010F", 450)) ?: iat
                        batV = ObdProtocol.parseVoltageAtRv(btClient.sendCommand("ATRV", 400)) ?: batV
                        mapKpa = ObdProtocol.parseMapKpa(btClient.sendCommand("010B", 450)) ?: mapKpa
                        timing = ObdProtocol.parseTimingAdvance(btClient.sendCommand("010E", 450)) ?: timing
                        speed = ObdProtocol.parseSpeed(btClient.sendCommand("010D", 450)) ?: speed
                    }

                    // МЕДЛЕННЫЙ ЦИКЛ (раз в 8 проходов): коррекции и напряжение ЭБУ
                    var st1 = prev.stftBank1Pct
                    var lt1 = prev.ltftBank1Pct
                    var st2 = prev.stftBank2Pct
                    var lt2 = prev.ltftBank2Pct
                    var ecuV = prev.ecuVoltageV
                    var amb = prev.ambientTempC

                    if (cycle % 8 == 0) {
                        st1 = ObdProtocol.parseFuelTrim(btClient.sendCommand("0106", 500), "06") ?: st1
                        lt1 = ObdProtocol.parseFuelTrim(btClient.sendCommand("0107", 500), "07") ?: lt1
                        st2 = ObdProtocol.parseFuelTrim(btClient.sendCommand("0108", 500), "08") ?: st2
                        lt2 = ObdProtocol.parseFuelTrim(btClient.sendCommand("0109", 500), "09") ?: lt2
                        ecuV = ObdProtocol.parseControlModuleVoltage(btClient.sendCommand("0142", 500)) ?: ecuV
                        amb = ObdProtocol.parseAmbientTemp(btClient.sendCommand("0146", 500)) ?: amb
                    }

                    val snap = TelemetrySnapshot(
                        timestampMs = System.currentTimeMillis(),
                        coolantTempC = ect,
                        intakeAirTempC = iat,
                        oilTempC = prev.oilTempC,
                        ambientTempC = amb,
                        rpm = rpm,
                        speedKmh = speed,
                        engineLoadPct = load,
                        mafGramsSec = maf,
                        manifoldPressureKpa = mapKpa,
                        fuelRailPressureBar = null, // Отключено до нахождения рабочего PID
                        stftBank1Pct = st1,
                        ltftBank1Pct = lt1,
                        stftBank2Pct = st2,
                        ltftBank2Pct = lt2,
                        timingAdvanceDeg = timing,
                        throttlePosPct = throttle,
                        atfTempC = null, // Отключено (ATSH7E1 вешал шину)
                        batteryVoltageV = batV,
                        ecuVoltageV = ecuV,
                        o2Bank1Sensor1V = prev.o2Bank1Sensor1V,
                        o2Bank1Sensor2V = prev.o2Bank1Sensor2V,
                        o2Bank2Sensor1V = prev.o2Bank2Sensor1V,
                        o2Bank2Sensor2V = prev.o2Bank2Sensor2V,
                        pedalChannelDPct = prev.pedalChannelDPct,
                        pedalChannelEPct = prev.pedalChannelEPct
                    )

                    applySnapshot(snap)
                    cycle++
                } catch (_: Exception) {
                    delay(500)
                }
                delay(150)
            }
        }
    }

    fun startDemoMode() {
        pollingJob?.cancel()
        hasLiveFuelPressure = true
        lastFuelPidSource = "demo"
        fuelMissStreak = 0
        viewModelScope.launch { btClient.disconnect() }
        demoJob?.cancel()
        demoScenarioMode = 0
        demoTick = 0
        alertManager.resetCooldowns()

        _uiState.update {
            it.copy(
                connectionState = ConnectionState.DEMO_MODE,
                statusMessage = "Демо-режим: имитация L322 4.2 Supercharged",
                connectedDeviceName = "Симулятор L322",
                demoFaultScenario = "Штатная работа",
                dtcList = emptyList()
            )
        }

        demoJob = viewModelScope.launch {
            while (isActive) {
                demoTick++
                val wave = sin(demoTick * 0.35)
                val baseEct = (89.0 + wave * 1.5)
                val baseIat = (34.0 + wave * 2.5)
                val baseAtf = (76.0 + wave * 1.2)
                val baseBat = (14.15 + wave * 0.06)
                val baseLt1 = (1.6 + wave * 0.4)
                val baseLt2 = (2.1 + wave * 0.4)
                val baseFrp = (3.85 + wave * 0.08)

                val snap = when (demoScenarioMode) {
                    1 -> TelemetrySnapshot(
                        coolantTempC = 107.0 + wave * 1.2,
                        intakeAirTempC = 76.0 + wave * 2.0,
                        oilTempC = 112.0,
                        ambientTempC = 22.0,
                        rpm = 820.0 + wave * 25.0,
                        speedKmh = 45.0,
                        engineLoadPct = 36.0,
                        mafGramsSec = 14.2,
                        manifoldPressureKpa = 102.0,
                        fuelRailPressureBar = baseFrp,
                        stftBank1Pct = 1.5,
                        ltftBank1Pct = baseLt1,
                        stftBank2Pct = 1.2,
                        ltftBank2Pct = baseLt2,
                        timingAdvanceDeg = 12.0,
                        throttlePosPct = 18.0,
                        atfTempC = 104.0 + wave,
                        currentGear = 3,
                        batteryVoltageV = baseBat,
                        ecuVoltageV = baseBat - 0.14,
                        o2Bank1Sensor1V = 0.48 + wave * 0.32,
                        o2Bank1Sensor2V = 0.65,
                        o2Bank2Sensor1V = 0.45 - wave * 0.30,
                        o2Bank2Sensor2V = 0.62,
                        pedalChannelDPct = 20.0,
                        pedalChannelEPct = 10.0
                    )
                    2 -> TelemetrySnapshot(
                        coolantTempC = baseEct,
                        intakeAirTempC = baseIat,
                        oilTempC = 94.0,
                        ambientTempC = 18.0,
                        rpm = 680.0 + wave * 15.0,
                        speedKmh = 0.0,
                        engineLoadPct = 24.0,
                        mafGramsSec = 5.4,
                        manifoldPressureKpa = 38.0,
                        fuelRailPressureBar = baseFrp,
                        stftBank1Pct = 2.4,
                        ltftBank1Pct = baseLt1,
                        stftBank2Pct = 2.0,
                        ltftBank2Pct = baseLt2,
                        timingAdvanceDeg = 11.5,
                        throttlePosPct = 5.2,
                        atfTempC = baseAtf,
                        currentGear = 0,
                        batteryVoltageV = 12.65 + wave * 0.05,
                        ecuVoltageV = 11.75 + wave * 0.04,
                        o2Bank1Sensor1V = 0.01,
                        o2Bank1Sensor2V = 0.61,
                        o2Bank2Sensor1V = 0.47 + wave * 0.31,
                        o2Bank2Sensor2V = 0.59,
                        pedalChannelDPct = 16.0,
                        pedalChannelEPct = 15.8
                    )
                    3 -> TelemetrySnapshot(
                        coolantTempC = baseEct,
                        intakeAirTempC = baseIat,
                        oilTempC = 93.0,
                        ambientTempC = 18.0,
                        rpm = 740.0 + wave * 40.0,
                        speedKmh = 60.0,
                        engineLoadPct = 31.0,
                        mafGramsSec = 3.0,
                        manifoldPressureKpa = 46.0,
                        fuelRailPressureBar = 2.85,
                        stftBank1Pct = 11.2,
                        ltftBank1Pct = 15.6,
                        stftBank2Pct = 10.8,
                        ltftBank2Pct = 14.9,
                        timingAdvanceDeg = 14.0,
                        throttlePosPct = 19.5,
                        atfTempC = baseAtf,
                        currentGear = 4,
                        batteryVoltageV = baseBat,
                        ecuVoltageV = baseBat - 0.12,
                        o2Bank1Sensor1V = 0.12,
                        o2Bank1Sensor2V = 0.35,
                        o2Bank2Sensor1V = 0.14,
                        o2Bank2Sensor2V = 0.38,
                        pedalChannelDPct = 34.0,
                        pedalChannelEPct = 24.0
                    )
                    else -> TelemetrySnapshot(
                        coolantTempC = baseEct,
                        intakeAirTempC = baseIat,
                        oilTempC = 94.0 + wave,
                        ambientTempC = 16.0,
                        rpm = 720.0 + wave * 20.0,
                        speedKmh = 72.0 + wave * 4.0,
                        engineLoadPct = 28.0 + wave * 3.0,
                        mafGramsSec = 5.6 + wave * 0.3,
                        manifoldPressureKpa = 42.0 + wave * 3.0,
                        fuelRailPressureBar = baseFrp,
                        stftBank1Pct = 0.8 + wave * 1.1,
                        ltftBank1Pct = baseLt1,
                        stftBank2Pct = 0.6 - wave * 1.0,
                        ltftBank2Pct = baseLt2,
                        timingAdvanceDeg = 14.5 + wave,
                        throttlePosPct = 12.4 + wave,
                        atfTempC = baseAtf,
                        currentGear = 5,
                        batteryVoltageV = baseBat,
                        ecuVoltageV = baseBat - 0.15,
                        o2Bank1Sensor1V = 0.48 + wave * 0.32,
                        o2Bank1Sensor2V = 0.64 + wave * 0.03,
                        o2Bank2Sensor1V = 0.46 - wave * 0.31,
                        o2Bank2Sensor2V = 0.62 + wave * 0.03,
                        pedalChannelDPct = 22.0,
                        pedalChannelEPct = 11.0
                    )
                }

                applySnapshot(snap)
                delay(1000)
            }
        }
    }

    fun setDemoScenario(mode: Int) {
        demoScenarioMode = mode
        alertManager.resetCooldowns()
        val label = when (mode) {
            1 -> "Тест: Перегрев ОЖ и компрессора"
            2 -> "Тест: Просадка АКБ и отказ лямбды"
            3 -> "Тест: Подсос воздуха и давление топлива"
            else -> "Штатная работа"
        }
        val demoDtcs = when (mode) {
            1 -> listOf(DtcDictionary.decode("P2601", "Подтверждённая"))
            2 -> listOf(DtcDictionary.decode("P0562", "Подтверждённая"), DtcDictionary.decode("P0130", "Ожидающая"))
            3 -> listOf(DtcDictionary.decode("P0171", "Подтверждённая"), DtcDictionary.decode("P0174", "Подтверждённая"))
            else -> emptyList()
        }
        _uiState.update { it.copy(demoFaultScenario = label, dtcList = demoDtcs) }
    }

    fun stopDemoMode() {
        demoJob?.cancel()
        demoJob = null
    }

    private fun applySnapshot(snap: TelemetrySnapshot) {
        val currentDtcs = _uiState.value.dtcList
        val voltageCards = HealthCheckEngine.buildVoltageSensors(snap)
        val health = HealthCheckEngine.evaluateHealth(snap, currentDtcs)

        checkAlerts(snap)

        _uiState.update { state ->
            state.copy(
                snapshot = snap,
                coolantHistory = appendHistory(state.coolantHistory, snap.coolantTempC),
                iatHistory = appendHistory(state.iatHistory, snap.intakeAirTempC),
                atfHistory = appendHistory(state.atfHistory, snap.atfTempC),
                voltageHistory = appendHistory(state.voltageHistory, snap.batteryVoltageV),
                fuelPressureHistory = appendHistory(state.fuelPressureHistory, snap.fuelRailPressureBar),
                voltageSensors = voltageCards,
                healthReport = health
            )
        }
    }

    private fun appendHistory(old: List<Float>, value: Double?): List<Float> {
        if (value == null || value.isNaN()) return old
        val next = old + value.toFloat()
        return if (next.size > 30) next.takeLast(30) else next
    }

    private fun checkAlerts(s: TelemetrySnapshot) {
        val isRunning = (s.rpm ?: 0.0) > 450.0

        s.coolantTempC?.let { ect ->
            if (ect >= 105.0) {
                pushAlert(
                    "ect_crit",
                    "ПЕРЕГРЕВ ДВИГАТЕЛЯ (${ect.fmt(0)} °C)",
                    "Температура ОЖ превысила 105 °C. Остановитесь и проверьте систему охлаждения!",
                    "Внимание! Перегрев двигателя! Температура антифриза ${ect.fmt(0)} градусов.",
                    AlertSeverity.CRITICAL
                )
            } else if (ect >= 101.0) {
                pushAlert(
                    "ect_warn",
                    "Повышенная температура ОЖ (${ect.fmt(0)} °C)",
                    "Температура приближается к порогу перегрева.",
                    "Температура охлаждающей жидкости повышена: ${ect.fmt(0)} градусов.",
                    AlertSeverity.WARNING
                )
            }
        }

        s.intakeAirTempC?.let { iat ->
            if (iat >= 72.0) {
                pushAlert(
                    "iat_crit",
                    "Перегрев наддува (${iat.fmt(0)} °C)",
                    "Высокая температура воздуха на впуске — проверьте электропомпу интеркулера!",
                    "Внимание! Перегрев воздуха на впуске ${iat.fmt(0)} градусов. Проверьте помпу компрессора.",
                    AlertSeverity.CRITICAL
                )
            }
        }

        s.atfTempC?.let { atf ->
            if (atf >= 108.0) {
                pushAlert(
                    "atf_crit",
                    "ПЕРЕГРЕВ АКПП ZF 6HP26 (${atf.fmt(0)} °C)",
                    "Снизьте нагрузку и дайте коробке остыть.",
                    "Внимание! Перегрев коробки передач, ${atf.fmt(0)} градусов.",
                    AlertSeverity.CRITICAL
                )
            }
        }

        val v = s.batteryVoltageV ?: s.ecuVoltageV
        if (v != null && isRunning) {
            if (v < 13.0) {
                pushAlert(
                    "volt_low",
                    "Падение напряжения сети (${v.fmt(2)} В)",
                    "Нет зарядки от генератора — на L322 возможны ошибки пневмы и CAN.",
                    "Внимание! Падение напряжения бортовой сети до ${v.fmt(1)} вольт.",
                    AlertSeverity.CRITICAL
                )
            } else if (v > 15.1) {
                pushAlert(
                    "volt_high",
                    "Перезаряд бортсети (${v.fmt(2)} В)",
                    "Напряжение выше 15.1 В — проверьте регулятор генератора!",
                    "Тревога! Перезаряд бортовой сети, ${v.fmt(1)} вольт.",
                    AlertSeverity.CRITICAL
                )
            }
        }

        val lt1 = s.ltftBank1Pct
        val lt2 = s.ltftBank2Pct
        if ((lt1 != null && abs(lt1) >= 14.0) || (lt2 != null && abs(lt2) >= 14.0)) {
            pushAlert(
                "trim_warn",
                "Уход топливных коррекций (${lt1.fmt(1)}% / ${lt2.fmt(1)}%)",
                "Смесь вышла за норму — проверьте герметичность впуска и давление топлива.",
                "Внимание! Топливные коррекции вышли за норму. Возможен подсос воздуха.",
                AlertSeverity.WARNING
            )
        }

        val trimsLookNormal = (lt1 == null || abs(lt1) < 12.0) && (lt2 == null || abs(lt2) < 12.0)
        s.fuelRailPressureBar?.let { frp ->
            if (hasLiveFuelPressure && isRunning && frp < 2.4 && !trimsLookNormal) {
                pushAlert(
                    "frp_low",
                    "Низкое давление топлива (${frp.fmt(2)} бар, PID $lastFuelPidSource)",
                    "Проверьте бензонасос и датчик давления в рампе.",
                    "Внимание! Низкое давление топлива в рампе.",
                    AlertSeverity.CRITICAL
                )
            }
        }
    }

    private fun pushAlert(
        key: String,
        title: String,
        message: String,
        spokenText: String,
        severity: AlertSeverity,
        speakAlreadyDone: Boolean = false
    ) {
        val allowed = if (speakAlreadyDone) true else alertManager.triggerIfAllowed(key, spokenText, severity)
        if (!allowed) return
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        val ev = AlertEvent(timeText = time, title = title, message = message, severity = severity)
        _uiState.update { state ->
            state.copy(
                activeBanner = ev,
                alertLog = (listOf(ev) + state.alertLog).take(40)
            )
        }
    }

    fun readDtcCodes() {
        if (_uiState.value.connectionState == ConnectionState.DEMO_MODE) return
        if (!btClient.isConnected) return
        viewModelScope.launch {
            _uiState.update { it.copy(isReadingDtc = true) }
            val confirmed = ObdProtocol.parseDtcResponse(btClient.sendCommand("03", 1500), "43", "Подтверждённая")
            val pending = ObdProtocol.parseDtcResponse(btClient.sendCommand("07", 1500), "47", "Ожидающая")
            val permanent = ObdProtocol.parseDtcResponse(btClient.sendCommand("0A", 1500), "4A", "Постоянная")
            val merged = (confirmed + pending + permanent).distinctBy { it.code }
            _uiState.update { state ->
                val health = HealthCheckEngine.evaluateHealth(state.snapshot, merged)
                state.copy(dtcList = merged, isReadingDtc = false, healthReport = health)
            }
        }
    }

    fun clearDtcCodes() {
        if (_uiState.value.connectionState == ConnectionState.DEMO_MODE) {
            _uiState.update { it.copy(dtcList = emptyList()) }
            return
        }
        if (!btClient.isConnected) return
        viewModelScope.launch {
            _uiState.update { it.copy(isReadingDtc = true) }
            btClient.sendCommand("04", 2000)
            delay(500)
            val confirmed = ObdProtocol.parseDtcResponse(btClient.sendCommand("03", 1500), "43", "Подтверждённая")
            _uiState.update { state ->
                val health = HealthCheckEngine.evaluateHealth(state.snapshot, confirmed)
                state.copy(dtcList = confirmed, isReadingDtc = false, healthReport = health)
            }
        }
    }

    fun runBlockRecon() {
        if (_uiState.value.isReconRunning) return
        if (_uiState.value.connectionState == ConnectionState.DEMO_MODE) {
            _uiState.update {
                it.copy(
                    reconReportText = "Разведка блоков работает только при реальном подключении к Vgate vLinker MC в автомобиле Range Rover L322.\n\nПодключите адаптер в разъём OBD-II, заведите двигатель, подключитесь по Bluetooth и нажмите «Разведка блоков L322» — здесь появится полный дамп ответов HS-CAN и MS-CAN."
                )
            }
            return
        }
        if (!btClient.isConnected) return

        viewModelScope.launch {
            _uiState.update { it.copy(isReconRunning = true, reconProgressText = "Запуск разведки (v3)...", reconReportText = "") }
            val report = btClient.runL322Recon { progress ->
                _uiState.update { it.copy(reconProgressText = progress) }
            }
            _uiState.update {
                it.copy(
                    isReconRunning = false,
                    reconProgressText = "Разведка (v3) завершена! Нажмите «Поделиться отчётом».",
                    reconReportText = report
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        pollingJob?.cancel()
        demoJob?.cancel()
        alertManager.shutdown()
    }
}
