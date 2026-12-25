package com.rrstamira.app.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import com.rrstamira.app.model.PairedBtDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class BluetoothObdClient(private val context: Context) {

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }

    private val ioMutex = Mutex()
    private var socket: BluetoothSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null
    private var lastActiveProtocol: String = "6"

    val isConnected: Boolean
        get() = socket?.isConnected == true

    private fun getAdapter(): BluetoothAdapter? {
        val mgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return mgr?.adapter
    }

    @SuppressLint("MissingPermission")
    fun getPairedDevices(): List<PairedBtDevice> {
        val adapter = getAdapter() ?: return emptyList()
        if (!adapter.isEnabled) return emptyList()
        return try {
            adapter.bondedDevices
                .map { dev ->
                    val name = dev.name ?: "Без имени"
                    val lower = name.lowercase(Locale.ROOT)
                    val rec = lower.contains("vlinker") ||
                        lower.contains("vgate") ||
                        lower.contains("obd") ||
                        lower.contains("elm") ||
                        lower.contains("stn")
                    PairedBtDevice(name = name, address = dev.address, isRecommended = rec)
                }
                .sortedWith(compareByDescending<PairedBtDevice> { it.isRecommended }.thenBy { it.name })
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun connect(macAddress: String): Result<String> = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            try {
                disconnectInternal()
                val adapter = getAdapter()
                    ?: return@withContext Result.failure(IllegalStateException("Bluetooth недоступен на устройстве"))
                if (!adapter.isEnabled) {
                    return@withContext Result.failure(IllegalStateException("Включите Bluetooth на телефоне"))
                }

                adapter.cancelDiscovery()
                val device: BluetoothDevice = adapter.getRemoteDevice(macAddress)
                val btSocket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                btSocket.connect()

                socket = btSocket
                input = btSocket.inputStream
                output = btSocket.outputStream

                // Инициализация Vgate vLinker MC (STN2120)
                sendCommandInternal("ATZ", 2200L)
                delay(450L)
                applyBaseAdapterSettings()

                val info = sendCommandInternal("ATI", 900L)
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .ifBlank { "vLinker MC" }

                val voltsRaw = sendCommandInternal("ATRV", 800L)
                val hasBattery = voltsRaw.contains("V", ignoreCase = true)

                // Для Range Rover L322 (2006, AJ33S) сначала пробуем штатный CAN 11-bit 500k (ATSP6)
                sendCommandInternal("ATSP6", 900L)
                sendCommandInternal("ATSH7DF", 700L)
                var proto = sendCommandInternal("0100", 2500L)
                var canOk = isValid0100Response(proto)

                if (canOk) {
                    lastActiveProtocol = "6"
                } else {
                    // Резервный вариант: автопоиск протокола (если блок отвечает по 29-bit или K-Line)
                    sendCommandInternal("ATSP0", 1200L)
                    delay(200L)
                    proto = sendCommandInternal("0100", 3800L)
                    canOk = isValid0100Response(proto)

                    val dpn = sendCommandInternal("ATDPN", 700L).uppercase(Locale.ROOT)
                    if (!canOk && (dpn.contains("7") || dpn.contains("A7"))) {
                        sendCommandInternal("ATSH18DB33F1", 700L)
                        proto = sendCommandInternal("0100", 2800L)
                        canOk = isValid0100Response(proto)
                        if (canOk) {
                            lastActiveProtocol = "7"
                        }
                    } else if (canOk) {
                        lastActiveProtocol = dpn.removePrefix("A").trim().ifBlank { "0" }
                    } else {
                        // Возвращаем 11-bit CAN по умолчанию, чтобы не оставлять кривой заголовок
                        sendCommandInternal("ATSP6", 900L)
                        sendCommandInternal("ATSH7DF", 700L)
                        lastActiveProtocol = "6"
                    }
                }

                val label = when {
                    canOk ->
                        "Подключено ($info) — CAN активна"
                    hasBattery ->
                        "Подключено ($info) — шина не ответила на 0100"
                    else ->
                        "Подключено ($info) — проверьте зажигание"
                }
                Result.success(label)
            } catch (e: Exception) {
                disconnectInternal()
                Result.failure(e)
            }
        }
    }

    suspend fun disconnect() = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            disconnectInternal()
        }
    }

    private fun disconnectInternal() {
        try {
            input?.close()
        } catch (_: Exception) {
        }
        try {
            output?.close()
        } catch (_: Exception) {
        }
        try {
            socket?.close()
        } catch (_: Exception) {
        }
        input = null
        output = null
        socket = null
    }

    suspend fun sendCommand(command: String, timeoutMs: Long = 1500L): String = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            if (!isConnected) return@withLock ""
            sendCommandInternal(command, timeoutMs)
        }
    }

    private fun applyBaseAdapterSettings() {
        sendCommandInternal("ATE0", 800L)
        sendCommandInternal("ATL0", 800L)
        sendCommandInternal("ATS0", 800L)
        sendCommandInternal("ATH0", 800L)
        sendCommandInternal("ATAT1", 800L)
        sendCommandInternal("ATAR", 800L)
        sendCommandInternal("ATCAF1", 800L)
        sendCommandInternal("ATST64", 800L)
    }

    private fun isValid0100Response(raw: String): Boolean {
        val upper = raw.uppercase(Locale.ROOT)
        return upper.contains("4100") || upper.contains("41 00") || upper.contains("7E8")
    }

    private fun sendCommandInternal(command: String, timeoutMs: Long): String {
        val out = output ?: return ""
        val inp = input ?: return ""
        return try {
            // Сливаем остатки предыдущего ответа перед отправкой новой команды
            drainInput(inp)

            out.write((command.trim() + "\r").toByteArray(Charsets.US_ASCII))
            out.flush()

            val sb = StringBuilder()
            val deadline = System.currentTimeMillis() + timeoutMs
            val buf = ByteArray(256)
            var gotPrompt = false

            while (System.currentTimeMillis() < deadline) {
                val avail = inp.available()
                if (avail > 0) {
                    val readCount = inp.read(buf, 0, minOf(avail, buf.size))
                    if (readCount > 0) {
                        val chunk = String(buf, 0, readCount, Charsets.US_ASCII)
                        sb.append(chunk)
                        if (sb.contains(">")) {
                            gotPrompt = true
                            break
                        }
                    }
                } else {
                    Thread.sleep(15L)
                }
            }

            // Если не дождались приглашения '>', аккуратно прерываем зависший поиск,
            // чтобы следующая команда не столкнулась с предыдущей и не получила STOPPED
            if (!gotPrompt) {
                try {
                    out.write("\r".toByteArray(Charsets.US_ASCII))
                    out.flush()
                    Thread.sleep(180L)
                    drainInput(inp)
                } catch (_: Exception) {
                }
            }

            sb.toString()
                .replace(">", "")
                .replace("SEARCHING...", "")
                .trim()
        } catch (_: Exception) {
            ""
        }
    }

    private fun drainInput(inp: InputStream) {
        val buf = ByteArray(256)
        while (inp.available() > 0) {
            val read = inp.read(buf, 0, minOf(inp.available(), buf.size))
            if (read <= 0) break
        }
    }

    private suspend fun restoreDefaultBusState(sb: StringBuilder?) {
        // Возвращаем адаптер с MS-CAN обратно на HS-CAN (для STN2120)
        sendCommandInternal("STP 33", 700L)
        delay(100L)
        // Без жёсткого ATZ/ATD: аккуратно восстанавливаем базовые флаги и рабочий протокол
        applyBaseAdapterSettings()
        val protoToRestore = lastActiveProtocol.ifBlank { "6" }
        sendCommandInternal("ATSP$protoToRestore", 900L)
        if (protoToRestore == "7" || protoToRestore == "9") {
            sendCommandInternal("ATSH18DB33F1", 700L)
        } else {
            sendCommandInternal("ATSH7DF", 700L)
        }
        val volts = sendCommandInternal("ATRV", 700L).replace(Regex("\\s+"), " ").trim()
        val dp = sendCommandInternal("ATDP", 700L).replace(Regex("\\s+"), " ").trim()
        sb?.appendLine("[RESTORE] -> STP 33 + ATSP$protoToRestore + ATCAF1 + ATST64 (ATDP=$dp, ATRV=$volts)")
    }

    suspend fun runL322Recon(onProgress: (String) -> Unit): String = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val sb = StringBuilder()
            val now = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault()).format(Date())

            sb.appendLine("=== RR_Stamira: ОТЧЁТ РАЗВЕДКИ БЛОКОВ (v3) ===")
            sb.appendLine("Дата: $now")
            sb.appendLine("Авто: Range Rover III (L322) 2006 MY (4.2 V8 Supercharged (AJ33S))")
            sb.appendLine("VIN: SALLMAM346A238102")
            sb.appendLine("-----------------------------------------")

            suspend fun logCmd(cmd: String, timeoutMs: Long = 1000L, label: String = cmd): String {
                val raw = sendCommandInternal(cmd, timeoutMs)
                val clean = raw.replace("\r", " ").replace("\n", " | ").trim()
                sb.appendLine("[$label] -> $clean")
                return clean
            }

            try {
                logCmd("ATST64", 600L, "ATST64")
                val initDp = logCmd("ATDP", 600L, "ATDP_INIT")
                val initDpn = logCmd("ATDPN", 600L, "ATDPN_INIT")

                logCmd("0100", 1800L, "0100_INIT")
                logCmd("0122", 1400L, "0122_INIT")
                logCmd("0123", 1400L, "0123_INIT")
                logCmd("010A", 1400L, "010A_INIT")

                if (initDpn.contains("7") || initDp.contains("29/500")) {
                    sb.appendLine()
                    sb.appendLine("--- Проверка 29-bit CAN (ATSP7) ---")
                    onProgress("Проверка 29-bit CAN...")
                    logCmd("ATSP7", 800L, "ATSP7")
                    logCmd("ATCAF1", 600L, "ATCAF1")
                    logCmd("ATAR", 600L, "ATAR")
                    logCmd("ATSH18DB33F1", 600L, "ATSH18DB33F1")
                    logCmd("0100", 1800L, "0100 @ 18DB33F1")
                    logCmd("ATSH18DA10F1", 600L, "ATSH18DA10F1")
                    logCmd("0100", 1800L, "0100 @ 18DA10F1")
                    logCmd("03", 1600L, "03 @ 18DA10F1")
                }

                val protocols = listOf(
                    "6" to "CAN 11-bit 500k",
                    "7" to "CAN 29-bit 500k",
                    "3" to "ISO 9141-2 (5 baud)",
                    "4" to "ISO 14230-4 KWP (5 baud)",
                    "5" to "ISO 14230-4 KWP (fast)",
                    "8" to "CAN 11-bit 250k",
                    "9" to "CAN 29-bit 250k"
                )

                sb.appendLine()
                sb.appendLine("--- Перебор протоколов ATSP ---")
                for ((code, name) in protocols) {
                    onProgress("Протокол ATSP$code ($name)...")
                    sb.appendLine()
                    sb.appendLine(">> ATSP$code ($name)")
                    logCmd("ATSP$code", 800L, "ATSP$code")
                    logCmd("ATDP", 600L, "ATDP")
                    logCmd("ATDPN", 600L, "ATDPN")

                    if (code in setOf("6", "7", "8", "9")) {
                        logCmd("ATCAF1", 600L, "ATCAF1")
                        logCmd("ATAR", 600L, "ATAR")
                        if (code == "7" || code == "9") {
                            logCmd("ATSH18DB33F1", 600L, "ATSH18DB33F1")
                        } else {
                            logCmd("ATSH7E0", 600L, "ATSH7E0")
                        }
                    }

                    val r0100 = logCmd("0100", 1800L, "0100")
                    if (
                        r0100.contains("41 00") ||
                        r0100.contains("4100") ||
                        r0100.contains("7E8") ||
                        r0100.contains("7F")
                    ) {
                        sb.appendLine("   * ОТВЕТ НА ATSP$code! *")
                        logCmd("010C", 1200L, "010C")
                        logCmd("0105", 1200L, "0105")
                        logCmd("0902", 1600L, "0902")
                    }
                    logCmd("03", 1400L, "03")

                    if (code == "6") {
                        logCmd("ATSH7DF", 600L, "ATSH7DF")
                        logCmd("0100", 1800L, "0100 @ 7DF")
                        logCmd("03", 1400L, "03 @ 7DF")
                    }
                }

                sb.appendLine()
                sb.appendLine("--- Проверка заголовков на ATSP6 (CAN 11/500) ---")
                onProgress("Проверка заголовков ATSP6...")
                logCmd("ATSP6", 800L, "ATSP6")
                logCmd("ATH1", 600L, "ATH1")
                logCmd("ATCAF1", 600L, "ATCAF1")
                logCmd("ATAR", 600L, "ATAR")

                val headers = listOf(
                    "7E0" to "ECM",
                    "7E1" to "TCM (ZF 6HP26)",
                    "760" to "ABS/DSC",
                    "764" to "RLM/EAS",
                    "720" to "IPC"
                )
                for ((hdr, title) in headers) {
                    logCmd("ATSH$hdr", 600L, "ATSH$hdr")
                    logCmd("0100", 1400L, "$title ($hdr) 0100")
                    logCmd("03", 1400L, "$title ($hdr) 03")
                    logCmd("22F190", 1400L, "$title ($hdr) 22F190")
                    if (hdr == "7E1") {
                        logCmd("221E1C", 1400L, "$title ($hdr) 221E1C")
                    }
                }

                sb.appendLine()
                sb.appendLine("--- MS-CAN (STP 53) ---")
                onProgress("Проверка MS-CAN...")
                val msSwitch = logCmd("STP 53", 1200L, "STP 53")
                if (!msSwitch.uppercase(Locale.ROOT).contains("?")) {
                    val msNodes = listOf("726" to "BCM", "733" to "HVAC", "764" to "EAS MS", "736" to "PAM")
                    for ((hdr, title) in msNodes) {
                        logCmd("ATSH$hdr", 600L, "ATSH$hdr")
                        logCmd("22F187", 1200L, "$title ($hdr) 22F187")
                    }
                }
            } finally {
                onProgress("Возврат в штатный режим...")
                restoreDefaultBusState(sb)
            }

            sb.appendLine()
            sb.appendLine("=== КОНЕЦ ОТЧЁТА ===")
            return@withLock sb.toString()
        }
    }
}
