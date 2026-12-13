package com.rrstamira.app.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import com.rrstamira.app.model.PairedBtDevice
import com.rrstamira.app.model.VehicleProfile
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
                    val rec = lower.contains("vlinker") || lower.contains("vgate") ||
                        lower.contains("obd") || lower.contains("elm") || lower.contains("stn")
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
                sendCommandInternal("ATZ", 1800)
                delay(250)
                sendCommandInternal("ATE0", 800)
                sendCommandInternal("ATL0", 800)
                sendCommandInternal("ATS0", 800)
                sendCommandInternal("ATH0", 800)
                sendCommandInternal("ATAT1", 800)
                sendCommandInternal("ATSP0", 1200)
                // Прогреваем связь с CAN
                val proto = sendCommandInternal("0100", 2500)
                val info = sendCommandInternal("ATI", 800).replace("\\s+".toRegex(), " ").trim()

                val label = if (proto.uppercase().contains("4100")) {
                    "Подключено ($info) — CAN активна"
                } else {
                    "Подключено ($info) — включите зажигание"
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

    suspend fun sendCommand(command: String, timeoutMs: Long = 1200): String = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            if (!isConnected) return@withLock ""
            sendCommandInternal(command, timeoutMs)
        }
    }

    private fun sendCommandInternal(command: String, timeoutMs: Long): String {
        val out = output ?: return ""
        val inp = input ?: return ""
        return try {
            // Очищаем остатки во входном буфере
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
                    Thread.sleep(15)
                }
            }
            sb.toString().replace(">", "").trim()
        } catch (_: Exception) {
            ""
        }
    }

    /**
     * Полная разведка блоков Range Rover L322 (2006MY, 4.2 SC) через vLinker MC.
     * Сохраняет детальный текстовый отчёт для точной подгонки расширенных PID/DID под конкретную прошивку.
     */
    suspend fun runL322Recon(onProgress: (String) -> Unit): String = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val sb = StringBuilder()
            val dateStr = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault()).format(Date())
            sb.appendLine("=== RR_Stamira: ОТЧЁТ РАЗВЕДКИ БЛОКОВ ===")
            sb.appendLine("Дата: $dateStr")
            sb.appendLine("Авто: ${VehicleProfile.MODEL_NAME} ${VehicleProfile.YEAR_LABEL} (${VehicleProfile.ENGINE_NAME})")
            sb.appendLine("VIN: ${VehicleProfile.VIN}")
            sb.appendLine("-----------------------------------------")

            if (!isConnected) {
                sb.appendLine("ОШИБКА: Адаптер vLinker MC не подключён.")
                return@withContext sb.toString()
            }

            fun probe(label: String, cmd: String, timeout: Long = 1400) {
                onProgress(label)
                val resp = sendCommandInternal(cmd, timeout).replace("\r", " ").replace("\n", " | ").trim()
                sb.appendLine("[$cmd] ($label) -> $resp")
            }

            // 1. Информация об адаптере
            probe("Идентификация адаптера", "ATI")
            probe("Чип STN", "STDI")
            probe("Напряжение на разъёме", "ATRV")
            probe("Текущий протокол", "ATDP")
            probe("Номер протокола", "ATDPN")

            // 2. Карта поддерживаемых OBD-II PID
            sb.appendLine()
            sb.appendLine("--- Стандартные PID (Mode 01) ---")
            sendCommandInternal("ATSH7DF", 600)
            sendCommandInternal("ATCRA", 600)
            probe("Поддержка PID 01-20", "0100", 2000)
            probe("Поддержка PID 21-40", "0120", 1500)
            probe("Поддержка PID 41-60", "0140", 1500)
            probe("Поддержка PID 61-80", "0160", 1500)
            probe("VIN из ЭБУ (0902)", "0902", 2000)

            // 3. Проверка адресов блоков на HS-CAN (500 kbps)
            sb.appendLine()
            sb.appendLine("--- Разведка узлов HS-CAN (Двигатель, ZF 6HP26, ABS, Пневма EAS) ---")
            sendCommandInternal("ATH1", 600)

            val hsNodes = listOf(
                Triple("ECM (Двигатель 4.2 SC)", "7E0", listOf("22F190", "22F187", "220300", "22093A", "221621", "2211BD")),
                Triple("TCM (АКПП ZF 6HP26)", "7E1", listOf("22F190", "221E1C", "221940", "2211BD", "221E1F", "2101")),
                Triple("ABS / DSC", "760", listOf("22F190", "22F187")),
                Triple("RLM / EAS (Пневмоподвеска)", "764", listOf("22F190", "223B01", "223B02", "221E20")),
                Triple("RLM Alt / ATCM", "726", listOf("22F190", "22F187")),
                Triple("Приборная панель (IPC)", "720", listOf("22F190", "22F187"))
            )

            for ((title, header, cmds) in hsNodes) {
                onProgress("HS-CAN: $title ($header)")
                sendCommandInternal("ATSH$header", 600)
                sb.appendLine(">> Узел $title (Header $header):")
                for (c in cmds) {
                    val r = sendCommandInternal(c, 1200).replace("\r", " ").replace("\n", " | ").trim()
                    sb.appendLine("   $c -> $r")
                }
            }

            // 4. Безопасная проверка MS-CAN через STN-команду STP 53 (ISO 15765 11-bit 125 kbps)
            sb.appendLine()
            sb.appendLine("--- Разведка MS-CAN (125 kbps, Кузов и Комфорт) ---")
            onProgress("Переключение на MS-CAN (125 кбит/с)...")
            val msSwitch = sendCommandInternal("STP 53", 1200)
            sb.appendLine("[STP 53] -> $msSwitch")
            if (!msSwitch.uppercase().contains("?")) {
                val msNodes = listOf(
                    "Кузовной модуль (BCM/CJB)" to "726",
                    "Климат-контроль (HVAC)" to "733",
                    "Пневма / Подвеска MS" to "764",
                    "Парктроник (PAM)" to "736"
                )
                for ((title, header) in msNodes) {
                    onProgress("MS-CAN: $title ($header)")
                    sendCommandInternal("ATSH$header", 600)
                    val r = sendCommandInternal("22F187", 1100).replace("\r", " ").replace("\n", " | ").trim()
                    sb.appendLine("   $title ($header) 22F187 -> $r")
                }
            }

            // 5. Возврат адаптера в штатный режим HS-CAN / Автопротокол
            onProgress("Возврат в штатный режим мониторинга...")
            sendCommandInternal("ATH0", 600)
            sendCommandInternal("ATSP0", 1000)
            sendCommandInternal("ATSH7DF", 600)
            sendCommandInternal("ATCRA", 600)

            sb.appendLine()
            sb.appendLine("=== КОНЕЦ ОТЧЁТА ===")
            sb.toString()
        }
    }
}
