package com.rrstamira.app.model

import java.util.Locale

object VehicleProfile {
    const val APP_TITLE = "RR_Stamira"
    const val MODEL_NAME = "Range Rover III (L322)"
    const val YEAR_LABEL = "2006 MY"
    const val ENGINE_NAME = "4.2 V8 Supercharged (AJ33S)"
    const val GEARBOX_NAME = "ZF 6HP26 (6-АКПП)"
    const val VIN = "SALLMAM346A238102"
    const val VIN_SHORT = "...A238102"
}

enum class ConnectionState(val labelRu: String) {
    DISCONNECTED("Не подключено"),
    CONNECTING("Подключение..."),
    CONNECTED("vLinker MC на связи"),
    DEMO_MODE("Демо-режим (симуляция)"),
    ERROR("Ошибка связи")
}

enum class ParamStatus(val labelRu: String) {
    OK("Норма"),
    WARNING("Внимание"),
    CRITICAL("Критично"),
    NO_DATA("Нет данных")
}

enum class HealthStatus(val labelRu: String) {
    PASS("Штатно"),
    WARN("Отклонение"),
    FAIL("Неисправность"),
    PENDING("Ожидание данных")
}

enum class AlertSeverity(val labelRu: String) {
    WARNING("ВНИМАНИЕ"),
    CRITICAL("ТРЕВОГА")
}

data class TelemetrySnapshot(
    val timestampMs: Long = System.currentTimeMillis(),
    // Двигатель 4.2 SC
    val coolantTempC: Double? = null,
    val intakeAirTempC: Double? = null,
    val chargeAirTempC: Double? = null,
    val oilTempC: Double? = null,
    val ambientTempC: Double? = null,
    val rpm: Double? = null,
    val speedKmh: Double? = null,
    val engineLoadPct: Double? = null,
    val mafGramsSec: Double? = null,
    val manifoldPressureKpa: Double? = null,
    val fuelRailPressureBar: Double? = null,
    val stftBank1Pct: Double? = null,
    val ltftBank1Pct: Double? = null,
    val stftBank2Pct: Double? = null,
    val ltftBank2Pct: Double? = null,
    val timingAdvanceDeg: Double? = null,
    val throttlePosPct: Double? = null,
    // АКПП ZF 6HP26
    val atfTempC: Double? = null,
    val currentGear: Int? = null,
    // Питание и датчики по вольтажу
    val batteryVoltageV: Double? = null,
    val ecuVoltageV: Double? = null,
    val o2Bank1Sensor1V: Double? = null,
    val o2Bank1Sensor2V: Double? = null,
    val o2Bank2Sensor1V: Double? = null,
    val o2Bank2Sensor2V: Double? = null,
    val pedalChannelDPct: Double? = null,
    val pedalChannelEPct: Double? = null,
    val easCompressorTempC: Double? = null
)

data class VoltageSensorCard(
    val id: String,
    val nameRu: String,
    val subtitleRu: String,
    val valueText: String,
    val normRangeText: String,
    val normalizedFraction: Float,
    val status: ParamStatus,
    val healthHintRu: String
)

data class HealthCheckItem(
    val id: String,
    val titleRu: String,
    val status: HealthStatus,
    val valueSummary: String,
    val detailRu: String
)

data class HealthReport(
    val scorePercent: Int = 100,
    val verdictTitle: String = "Ожидание подключения",
    val verdictSubtitle: String = "Подключите vLinker MC или запустите демо-режим",
    val overallStatus: HealthStatus = HealthStatus.PENDING,
    val items: List<HealthCheckItem> = emptyList()
)

data class DtcItem(
    val code: String,
    val categoryRu: String,
    val titleRu: String,
    val adviceRu: String,
    val isCritical: Boolean = false
)

data class AlertEvent(
    val id: Long = System.nanoTime(),
    val timeText: String,
    val title: String,
    val message: String,
    val severity: AlertSeverity
)

data class PairedBtDevice(
    val name: String,
    val address: String,
    val isRecommended: Boolean
)

data class AppUiState(
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val statusMessage: String = "Готово к подключению Vgate vLinker MC",
    val connectedDeviceName: String? = null,
    val savedDeviceAddress: String? = null,
    val pairedDevices: List<PairedBtDevice> = emptyList(),
    val snapshot: TelemetrySnapshot = TelemetrySnapshot(),
    val coolantHistory: List<Float> = emptyList(),
    val iatHistory: List<Float> = emptyList(),
    val atfHistory: List<Float> = emptyList(),
    val voltageHistory: List<Float> = emptyList(),
    val fuelPressureHistory: List<Float> = emptyList(),
    val voltageSensors: List<VoltageSensorCard> = emptyList(),
    val healthReport: HealthReport = HealthReport(),
    val dtcList: List<DtcItem> = emptyList(),
    val isReadingDtc: Boolean = false,
    val alertLog: List<AlertEvent> = emptyList(),
    val activeBanner: AlertEvent? = null,
    val voiceAlertsEnabled: Boolean = true,
    val keepScreenOn: Boolean = true,
    val isReconRunning: Boolean = false,
    val reconProgressText: String = "",
    val reconReportText: String = "",
    val demoFaultScenario: String = "Штатная работа"
)

fun Double?.fmt(decimals: Int = 1, fallback: String = "—"): String {
    if (this == null || this.isNaN() || this.isInfinite()) return fallback
    return String.format(Locale.US, "%.${decimals}f", this)
}
