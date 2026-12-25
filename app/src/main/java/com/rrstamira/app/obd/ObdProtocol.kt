package com.rrstamira.app.obd

import com.rrstamira.app.data.DtcDictionary
import com.rrstamira.app.model.DtcItem
import java.util.Locale

object ObdProtocol {

    /**
     * Извлекает полезные байты ответа для Mode 01 (например, "0105" -> ищем "4105").
     */
    fun extractMode01Bytes(raw: String, pidHex: String): List<Int>? {
        val target = "41" + pidHex.uppercase(Locale.ROOT)
        return extractPayloadAfterMarker(raw, target)
    }

    /**
     * Извлекает полезные байты ответа для UDS Mode 22 (например, "221E1C" -> ищем "621E1C").
     */
    fun extractMode22Bytes(raw: String, didHex: String): List<Int>? {
        val target = "62" + didHex.uppercase(Locale.ROOT)
        return extractPayloadAfterMarker(raw, target)
    }

    private fun extractPayloadAfterMarker(raw: String, marker: String): List<Int>? {
        val cleaned = cleanHexResponse(raw)
        if (cleaned.isEmpty()) return null
        val idx = cleaned.indexOf(marker)
        if (idx < 0) return null
        val payloadHex = cleaned.substring(idx + marker.length)
        val bytes = hexToBytes(payloadHex)
        return if (bytes.isEmpty()) null else bytes
    }

    fun parseVoltageAtRv(raw: String): Double? {
        val match = Regex("(\\d+\\.\\d+)").find(raw)
        return match?.groupValues?.get(1)?.toDoubleOrNull()
    }

    fun parseCoolantTemp(raw: String): Double? {
        val b = extractMode01Bytes(raw, "05") ?: return null
        return if (b.isNotEmpty()) b[0] - 40.0 else null
    }

    fun parseIntakeAirTemp(raw: String): Double? {
        val b = extractMode01Bytes(raw, "0F") ?: return null
        return if (b.isNotEmpty()) b[0] - 40.0 else null
    }

    fun parseAmbientTemp(raw: String): Double? {
        val b = extractMode01Bytes(raw, "46") ?: return null
        return if (b.isNotEmpty()) b[0] - 40.0 else null
    }

    fun parseOilTemp(raw: String): Double? {
        val b = extractMode01Bytes(raw, "5C") ?: return null
        return if (b.isNotEmpty()) b[0] - 40.0 else null
    }

    fun parseRpm(raw: String): Double? {
        val b = extractMode01Bytes(raw, "0C") ?: return null
        return if (b.size >= 2) ((b[0] * 256) + b[1]) / 4.0 else null
    }

    fun parseSpeed(raw: String): Double? {
        val b = extractMode01Bytes(raw, "0D") ?: return null
        return if (b.isNotEmpty()) b[0].toDouble() else null
    }

    fun parseEngineLoad(raw: String): Double? {
        val b = extractMode01Bytes(raw, "04") ?: return null
        return if (b.isNotEmpty()) b[0] * 100.0 / 255.0 else null
    }

    fun parseMaf(raw: String): Double? {
        val b = extractMode01Bytes(raw, "10") ?: return null
        return if (b.size >= 2) ((b[0] * 256) + b[1]) / 100.0 else null
    }

    fun parseMapKpa(raw: String): Double? {
        val b = extractMode01Bytes(raw, "0B") ?: return null
        return if (b.isNotEmpty()) b[0].toDouble() else null
    }

    fun parseFuelTrim(raw: String, pidHex: String): Double? {
        val b = extractMode01Bytes(raw, pidHex) ?: return null
        return if (b.isNotEmpty()) (b[0] - 128) * 100.0 / 128.0 else null
    }

    fun parseTimingAdvance(raw: String): Double? {
        val b = extractMode01Bytes(raw, "0E") ?: return null
        return if (b.isNotEmpty()) (b[0] / 2.0) - 64.0 else null
    }

    fun parsePercentPid(raw: String, pidHex: String): Double? {
        val b = extractMode01Bytes(raw, pidHex) ?: return null
        return if (b.isNotEmpty()) b[0] * 100.0 / 255.0 else null
    }

    fun parseFuelRailBarPid22(raw: String): Double? {
        val b = extractMode22Bytes(raw, "1442") ?: extractMode01Bytes(raw, "22") ?: return null
        if (b.size < 2) return null
        val kpa = ((b[0] * 256) + b[1]) * 0.079
        return kpa / 100.0
    }

    fun parseFuelRailBarPid23(raw: String): Double? {
        val b = extractMode01Bytes(raw, "23") ?: return null
        if (b.size < 2) return null
        val kpa = ((b[0] * 256) + b[1]) * 10.0
        return kpa / 100.0
    }

    fun parseFuelPressureBarPid0A(raw: String): Double? {
        val b = extractMode01Bytes(raw, "0A") ?: return null
        if (b.isEmpty()) return null
        return (b[0] * 3.0) / 100.0
    }

    fun parseControlModuleVoltage(raw: String): Double? {
        val b = extractMode01Bytes(raw, "42") ?: return null
        return if (b.size >= 2) ((b[0] * 256) + b[1]) / 1000.0 else null
    }

    fun parseNarrowO2Voltage(raw: String, pidHex: String): Double? {
        val b = extractMode01Bytes(raw, pidHex) ?: return null
        return if (b.isNotEmpty()) b[0] / 200.0 else null
    }

    fun parseWidebandO2Voltage(raw: String, pidHex: String): Double? {
        val b = extractMode01Bytes(raw, pidHex) ?: return null
        return if (b.size >= 4) (((b[2] * 256) + b[3]) * 8.0) / 65536.0 else null
    }

    fun parseAtfTempDid(raw: String, didHex: String): Double? {
        val b = extractMode22Bytes(raw, didHex) ?: return null
        if (b.isEmpty()) return null
        val temp = b[0] - 40.0
        return if (temp in -35.0..165.0) temp else null
    }

    fun parseDtcResponse(raw: String, expectedPrefix: String, categoryRu: String): List<DtcItem> {
        val cleaned = cleanHexResponse(raw)
        if (cleaned.isEmpty()) return emptyList()
        val prefix = expectedPrefix.uppercase(Locale.ROOT)
        val idx = cleaned.indexOf(prefix)
        if (idx < 0) return emptyList()

        var payload = cleaned.substring(idx + prefix.length)
        if (payload.length % 4 == 2 && payload.length >= 6) {
            payload = payload.substring(2)
        }

        val result = mutableListOf<DtcItem>()
        var pos = 0
        while (pos + 4 <= payload.length) {
            val chunk = payload.substring(pos, pos + 4)
            pos += 4
            if (chunk == "0000") continue
            val firstNibble = chunk[0].digitToIntOrNull(16) ?: continue
            val letter = when ((firstNibble shr 2) and 0x03) {
                0 -> 'P'
                1 -> 'C'
                2 -> 'B'
                else -> 'U'
            }
            val secondDigit = (firstNibble and 0x03).toString()
            val code = "$letter$secondDigit${chunk.substring(1)}"
            if (result.none { it.code == code }) {
                result.add(DtcDictionary.decode(code, categoryRu))
            }
        }
        return result
    }

    fun cleanHexResponse(raw: String): String {
        val upper = raw.uppercase(Locale.ROOT)
        val validLines = upper.lines()
            .map { it.trim() }
            .filter { line ->
                line.isNotEmpty() &&
                    !line.contains("SEARCHING") &&
                    !line.contains("NO DATA") &&
                    !line.contains("STOPPED") &&
                    !line.contains("BUS INIT") &&
                    !line.contains("BUS BUSY") &&
                    !line.contains("CAN ERROR") &&
                    !line.contains("DATA ERROR") &&
                    !line.contains("FB ERROR") &&
                    !line.contains("BUFFER FULL") &&
                    !line.contains("LV RESET") &&
                    !line.contains("ACT ALERT") &&
                    !line.contains("LP ALERT") &&
                    !line.contains("UNABLE TO CONNECT") &&
                    !line.contains("ERR") &&
                    !line.contains("?")
            }
        if (validLines.isEmpty()) return ""

        return validLines.joinToString("") { line ->
            val noFramePrefix = stripCanFramePrefix(line)
            val tokens = noFramePrefix.split(Regex("\\s+")).filter { it.isNotEmpty() }
            val normalizedTokens = if (tokens.size >= 2 && tokens[0].matches(Regex("[0-9A-F]{3}"))) {
                tokens.drop(1)
            } else {
                tokens
            }
            normalizedTokens.joinToString("")
        }.replace(Regex("[^0-9A-F]"), "")
    }

    private fun stripCanFramePrefix(line: String): String {
        return line.replace(Regex("^[0-9A-F]:\\s*"), "")
    }

    private fun hexToBytes(hex: String): List<Int> {
        val list = mutableListOf<Int>()
        var i = 0
        while (i + 2 <= hex.length) {
            val byteVal = hex.substring(i, i + 2).toIntOrNull(16) ?: break
            list.add(byteVal)
            i += 2
        }
        return list
    }
}
