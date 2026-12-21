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

                // Инициализация Vgate vLinker MC (STN чип)
                sendCommandInternal("ATZ", 2000L)
                delay(400L)
                sendCommandInternal("ATE0", 800L)
                sendCommandInternal("ATL0", 800L)
                sendCommandInternal("ATS0", 800L)
                sendCommandInternal("ATH0", 800L)
                sendCommandInternal("ATAT1", 800L)
                sendCommandInternal("ATAR", 800L)
                sendCommandInternal("ATSP0", 1200L)
                sendCommandInternal("ATCAF1", 800L)
                sendCommandInternal("ATST64", 800L)

                val info = sendCommandInternal("ATI", 900L)
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .ifBlank { "vLinker MC" }

                val voltsRaw = sendCommandInternal("ATRV", 800L)
                val hasBattery = voltsRaw.contains("V", ignoreCase = true)

                // Прогрев CAN: сначала авто (7DF / 29-bit broadcast при необходимости)
                var proto = ""
                for (attempt in 1..3) {
                    proto = sendCommandInternal("0100", 2800L)
                    val upper = proto.uppercase(Locale.ROOT)
                    if (upper.contains("4100") || upper.contains("41 00") || upper.contains("7E8")) {
                        break
                    }
                    if (attempt == 2) {
                        val dpn = sendCommandInternal("ATDPN", 700L).uppercase(Locale.ROOT)
                        if (dpn.contains("7") || dpn.contains("A7")) {
                            sendCommandInternal("ATSH18DB33F1", 700L)
                        } else {
                            sendCommandInternal("ATSH7DF", 700L)
                        }
                    }
                    delay(450L)
                }

                val upperProto = proto.uppercase(Locale.ROOT)
                val label = when {
                    upperProto.contains("4100") || upperProto.contains("41 00") || upperProto.contains("7E8") ->
                        "Подключено ($info) — CAN активна"
                    hasBattery ->
                        "Подключено ($info) — шина прогревается"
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

    suspend fun sendCommand(command: String, timeoutMs: Long = 1200L): String = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            if (!isConnected) return@withLock ""
            sendCommandInternal(command, timeoutMs)
        }
    }

    private fun sendCommandInternal(command: String, timeoutMs: Long): String {
        val out = output ?: return ""
        val inp = input ?: return ""
        return try {
            while (inp.available() > 0) {
                inp.read()
            }
            out.write((command.trim() + "\r").toByteArray(Charsets.US_ASCII))
            out.flush()

            val sb = StringBuilder()
            val deadline = System.currentTimeMillis() + timeoutMs
            val buf = ByteArray(256)

            while (System.currentTimeMillis() < deadline) {
                val avail = inp.available()
                if (avail > 0) {
                    val readCount = inp.read(buf, 0, minOf(avail, buf.size))
                    if (readCount > 0) {
                        val chunk = String(buf, 0, readCount, Charsets.US_ASCII)
                        sb.append(chunk)
                        if (sb.contains(">")) break
                    }
                } else {
                    Thread.sleep(15L)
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

    private suspend fun restoreDefaultBusState(sb: StringBuilder?) {
        // Без полного ATZ — сбрасываем фильтры/заголовки и возвращаем автопротокол
        sendCommandInternal("ATD", 700L)
        delay(200L)
        sendCommandInternal("ATE0", 700L)
        sendCommandInternal("ATL0", 700L)
        sendCommandInternal("ATS0", 700L)
        sendCommandInternal("ATH0", 700L)
        sendCommandInternal("ATAT1", 700L)
        sendCommandInternal("ATAR", 700L)
        sendCommandInternal("ATSP0", 1200L)
        sendCommandInternal("ATCAF1", 700L)
        sendCommandInternal("ATSH7DF", 700L)
        sendCommandInternal("ATST64", 700L)
        val volts = sendCommandInternal("ATRV", 700L).replace(Regex("\\s+"), " ").trim()
        val dp = sendCommandInternal("ATDP", 700L).replace(Regex("\\s+"), " ").trim()
        sb?.appendLine("[RESTORE] -> ATD + ATAR + ATSP0 + ATCAF1 + ATSH7DF + ATST64 (ATDP=$dp, ATRV=$volts)")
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

            suspend fun logCmd(cmd: String, timeoutMs: Long = 800L, label: String = cmd): String {
                val raw = sendCommandInternal(cmd, timeoutMs)
                val clean = raw.replace("\r", " ").replace("\n", " | ").trim()
                sb.appendLine("[$label] -> $clean")
                return clean
            }

            try {
                logCmd("ATST64", 600L, "ATST64")
                val initDp = logCmd("ATDP", 600L, "ATDP_INIT")
                val initDpn = logCmd("ATDPN", 600L, "ATDPN_INIT")
                logCmd("0122", 1200L, "0122_AUTO")
                logCmd("0123", 1200L, "0123_AUTO")
                logCmd("010A", 1200L, "010A_AUTO")
                sendCommandInternal("ATSH7E1", 600L)
                logCmd("221E1C", 1200L, "TCM_7E1_221E1C")

                if (initDpn.contains("7") || initDp.contains("29/500")) {
                    sb.appendLine()
                    sb.appendLine("--- Проверка 29-bit CAN (ATSP 7) ---")
                    onProgress("Проверка 29-bit CAN...")
                    logCmd("ATSP 7", 800L, "ATSP 7")
                    logCmd("ATCAF1", 600L, "ATCAF1")
                    logCmd("ATAR", 600L, "ATAR")
                    sendCommandInternal("ATSH18DB33F1", 600L)
                    logCmd("0100", 1500L, "0100 @ 18DB33F1")
                    sendCommandInternal("ATSH18DA10F1", 600L)
                    logCmd("0100", 1500L, "0100 @ 18DA10F1")
                    logCmd("03", 1500L, "03 @ 18DA10F1")
                }

                val protocols = listOf(
                    "3" to "ISO 9141-2 (5 baud)",
                    "4" to "ISO 14230-4 KWP (5 baud)",
                    "5" to "ISO 14230-4 KWP (fast)",
                    "6" to "CAN 11-bit 500k",
                    "7" to "CAN 29-bit 500k",
                    "8" to "CAN 11-bit 250k",
                    "9" to "CAN 29-bit 250k"
                )

                sb.appendLine()
                sb.appendLine("--- Перебор протоколов ATSP 3..9 ---")
                for ((code, name) in protocols) {
                    onProgress("Протокол ATSP $code ($name)...")
                    sb.appendLine()
                    sb.appendLine(">> ATSP $code ($name)")
                    logCmd("ATSP $code", 800L, "ATSP $code")
                    logCmd("ATDP", 600L, "ATDP")
                    logCmd("ATDPN", 600L, "ATDPN")

                    if (code in setOf("6", "7", "8", "9")) {
                        logCmd("ATCAF1", 600L, "ATCAF1")
                        logCmd("ATAR", 600L, "ATAR")
                        if (code == "7" || code == "9") {
                            sendCommandInternal("ATSH18DB33F1", 600L)
                        } else {
                            logCmd("ATSH 7E0", 600L, "ATSH 7E0")
                        }
                    }

                    val r0100 = logCmd("0100", 1400L, "0100")
                    if (
                        r0100.contains("41 00") ||
                        r0100.contains("4100") ||
                        r0100.contains("7E8") ||
                        r0100.contains("7F")
                    ) {
                        sb.appendLine("   * ОТВЕТ НА ATSP $code! *")
                        logCmd("010C", 1200L, "010C")
                        logCmd("0105", 1200L, "0105")
                        logCmd("0902", 1400L, "0902")
                    }
                    logCmd("03", 1400L, "03")

                    if (code == "6") {
                        logCmd("ATSH 7DF", 600L, "ATSH 7DF")
                        logCmd("0100", 1400L, "0100 @ 7DF")
                        logCmd("03", 1400L, "03 @ 7DF")
                    }
                }

                sb.appendLine()
                sb.appendLine("--- Проверка заголовков на ATSP 6 (CAN 11/500) ---")
                onProgress("Проверка заголовков ATSP 6...")
                logCmd("ATSP 6", 800L, "ATSP 6")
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
                    sendCommandInternal("ATSH$hdr", 600L)
                    logCmd("0100", 1200L, "$title ($hdr) 0100")
                    logCmd("03", 1200L, "$title ($hdr) 03")
                    logCmd("22F190", 1200L, "$title ($hdr) 22F190")
                }

                sb.appendLine()
                sb.appendLine("--- MS-CAN (STP 53) ---")
                onProgress("Проверка MS-CAN...")
                val msSwitch = sendCommandInternal("STP 53", 1200L)
                    .replace("\r", " ")
                    .replace("\n", " | ")
                    .trim()
                sb.appendLine("[STP 53] -> $msSwitch")
                if (!msSwitch.uppercase(Locale.ROOT).contains("?")) {
                    val msNodes = listOf("726" to "BCM", "733" to "HVAC", "764" to "EAS MS", "736" to "PAM")
                    for ((hdr, title) in msNodes) {
                        sendCommandInternal("ATSH$hdr", 600L)
                        logCmd("22F187", 1100L, "$title ($hdr) 22F187")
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
