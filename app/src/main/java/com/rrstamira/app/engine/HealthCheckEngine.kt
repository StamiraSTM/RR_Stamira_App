package com.rrstamira.app.engine

import com.rrstamira.app.model.DtcItem
import com.rrstamira.app.model.HealthCheckItem
import com.rrstamira.app.model.HealthReport
import com.rrstamira.app.model.HealthStatus
import com.rrstamira.app.model.ParamStatus
import com.rrstamira.app.model.TelemetrySnapshot
import com.rrstamira.app.model.VoltageSensorCard
import com.rrstamira.app.model.fmt
import kotlin.math.abs

object HealthCheckEngine {

    fun buildVoltageSensors(s: TelemetrySnapshot): List<VoltageSensorCard> {
        val list = mutableListOf<VoltageSensorCard>()
        val isRunning = (s.rpm ?: 0.0) > 350.0

        // 1. Бортсеть на разъёме OBD (ATRV)
        val batV = s.batteryVoltageV
        val batStatus = when {
            batV == null -> ParamStatus.NO_DATA
            isRunning && (batV < 13.1 || batV > 15.1) -> ParamStatus.CRITICAL
            isRunning && (batV < 13.5 || batV > 14.8) -> ParamStatus.WARNING
            !isRunning && batV < 11.8 -> ParamStatus.CRITICAL
            !isRunning && batV < 12.2 -> ParamStatus.WARNING
            else -> ParamStatus.OK
        }
        list.add(
            VoltageSensorCard(
                id = "bat_v",
                nameRu = "Бортсеть / Генератор (OBD)",
                subtitleRu = "Питание шины и зарядка АКБ (ATRV)",
                valueText = if (batV != null) "${batV.fmt(2)} В" else "—",
                normRangeText = if (isRunning) "Норма ДВС: 13.6 – 14.7 В" else "Норма покой: 12.3 – 12.8 В",
                normalizedFraction = ((batV ?: 12.0) - 10.5).toFloat().div(5.5f).coerceIn(0f, 1f),
                status = batStatus,
                healthHintRu = when (batStatus) {
                    ParamStatus.OK -> "Зарядка стабильна, риска ошибок пневмы и CAN нет."
                    ParamStatus.WARNING -> "Напряжение на границе нормы — проверьте нагрузку и состояние АКБ."
                    ParamStatus.CRITICAL -> if ((batV ?: 0.0) > 15.0) "Перезаряд! Опасно для электроники L322." else "Просадка напряжения! Риск сбоя блоков и пневмоподвески."
                    ParamStatus.NO_DATA -> "Ожидание данных адаптера"
                }
            )
        )

        // 2. Опорное питание блока управления двигателем (PID 42)
        val ecuV = s.ecuVoltageV
        val drop = if (batV != null && ecuV != null) abs(batV - ecuV) else 0.0
        val ecuStatus = when {
            ecuV == null -> ParamStatus.NO_DATA
            drop > 0.8 || ecuV < 12.5 && isRunning || ecuV > 15.1 -> ParamStatus.CRITICAL
            drop > 0.45 || (isRunning && ecuV < 13.3) -> ParamStatus.WARNING
            else -> ParamStatus.OK
        }
        list.add(
            VoltageSensorCard(
                id = "ecu_v",
                nameRu = "Питание ЭБУ двигателя (PID 42)",
                subtitleRu = "Сравнение с АКБ выявляет окисление масс и реле",
                valueText = if (ecuV != null) "${ecuV.fmt(2)} В" else "—",
                normRangeText = "Падение от АКБ: ${drop.fmt(2)} В (норма < 0.4 В)",
                normalizedFraction = ((ecuV ?: 12.0) - 10.5).toFloat().div(5.5f).coerceIn(0f, 1f),
                status = ecuStatus,
                healthHintRu = when (ecuStatus) {
                    ParamStatus.OK -> "Питание блока Denso чистое, потерь на контактах нет."
                    ParamStatus.WARNING -> "Есть падение напряжения между АКБ и ЭБУ — проверьте массу."
                    ParamStatus.CRITICAL -> "Сильная просадка питания ЭБУ — возможны ложные ошибки датчиков."
                    ParamStatus.NO_DATA -> "Блок пока не ответил по PID 42"
                }
            )
        )

        // 3. Лямбда-зонды (4 канала по вольтажу)
        fun addO2(id: String, name: String, sub: String, v: Double?, isFront: Boolean) {
            val st = when {
                v == null -> ParamStatus.NO_DATA
                v < 0.03 || v > 1.25 && !isFront || v > 4.9 -> ParamStatus.CRITICAL
                isFront && (v < 0.08 || v > 4.2) -> ParamStatus.WARNING
                !isFront && (v < 0.10 || v > 0.92) -> ParamStatus.WARNING
                else -> ParamStatus.OK
            }
            val maxScale = if (isFront && (v ?: 0.0) > 1.2) 5.0 else 1.1
            list.add(
                VoltageSensorCard(
                    id = id,
                    nameRu = name,
                    subtitleRu = sub,
                    valueText = if (v != null) "${v.fmt(3)} В" else "—",
                    normRangeText = if (isFront) "Рабочий коридор: 0.10 – 0.90 В (или 1.5–3.8 В ШДК)" else "Контрольный коридор: 0.20 – 0.85 В",
                    normalizedFraction = ((v ?: 0.0) / maxScale).toFloat().coerceIn(0f, 1f),
                    status = st,
                    healthHintRu = when (st) {
                        ParamStatus.OK -> "Сигнал живой, в рабочем диапазоне."
                        ParamStatus.WARNING -> "Сигнал у границы коридора — наблюдайте за деградацией зонда."
                        ParamStatus.CRITICAL -> "Подозрение на обрыв, замыкание или «залипание» датчика кислорода."
                        ParamStatus.NO_DATA -> "Датчик не активен или не поддерживается этим PID"
                    }
                )
            )
        }

        addO2("o2_b1s1", "Лямбда-зонд Банк 1, Датчик 1", "Передний (правый ряд V8 — смесеобразование)", s.o2Bank1Sensor1V, true)
        addO2("o2_b2s1", "Лямбда-зонд Банк 2, Датчик 1", "Передний (левый ряд V8 — смесеобразование)", s.o2Bank2Sensor1V, true)
        addO2("o2_b1s2", "Лямбда-зонд Банк 1, Датчик 2", "Задний (контроль катализатора справа)", s.o2Bank1Sensor2V, false)
        addO2("o2_b2s2", "Лямбда-зонд Банк 2, Датчик 2", "Задний (контроль катализатора слева)", s.o2Bank2Sensor2V, false)

        // 4. Синхронность двух дорожек педали газа (D и E)
        val pD = s.pedalChannelDPct
        val pE = s.pedalChannelEPct
        val pedalRatioOk = if (pD != null && pE != null) {
            val diffDirect = abs(pD - pE)
            val diffHalf = abs(pD - (pE * 2.0))
            minOf(diffDirect, diffHalf)
        } else null

        val pedalStatus = when {
            pD == null && pE == null -> ParamStatus.NO_DATA
            pedalRatioOk != null && pedalRatioOk > 9.0 -> ParamStatus.CRITICAL
            pedalRatioOk != null && pedalRatioOk > 5.0 -> ParamStatus.WARNING
            else -> ParamStatus.OK
        }
        list.add(
            VoltageSensorCard(
                id = "pedal_dual",
                nameRu = "Педаль газа (Дорожки D / E)",
                subtitleRu = "Контроль рассогласования потенциометров",
                valueText = if (pD != null || pE != null) "D: ${pD.fmt(1)}%  |  E: ${pE.fmt(1)}%" else "—",
                normRangeText = "Расхождение дорожек: ${pedalRatioOk?.fmt(1) ?: "—"}% (норма < 5%)",
                normalizedFraction = ((pD ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f),
                status = pedalStatus,
                healthHintRu = when (pedalStatus) {
                    ParamStatus.OK -> "Обе дорожки педали работают синхронно."
                    ParamStatus.WARNING -> "Заметно лёгкое расхождение дорожек — возможен износ."
                    ParamStatus.CRITICAL -> "Рассогласование дорожек! Риск аварийного режима дросселя (P2138)."
                    ParamStatus.NO_DATA -> "Ожидание данных по PID 49 / 4A"
                }
            )
        )

        // 5. ДМРВ (MAF) — контроль деградации по расходу на ХХ
        val maf = s.mafGramsSec
        val rpm = s.rpm ?: 0.0
        val mafStatus = when {
            maf == null -> ParamStatus.NO_DATA
            isRunning && maf < 1.0 -> ParamStatus.CRITICAL
            rpm in 550.0..800.0 && (maf < 3.2 || maf > 8.5) -> ParamStatus.WARNING
            else -> ParamStatus.OK
        }
        list.add(
            VoltageSensorCard(
                id = "maf_health",
                nameRu = "ДМРВ — Расходомер воздуха (MAF)",
                subtitleRu = "Контроль загрязнения и просадки сигнала",
                valueText = if (maf != null) "${maf.fmt(2)} г/с" else "—",
                normRangeText = "Ориентир ХХ 4.2 V8: 4.0 – 6.8 г/с",
                normalizedFraction = ((maf ?: 0.0) / 120.0).toFloat().coerceIn(0f, 1f),
                status = mafStatus,
                healthHintRu = when (mafStatus) {
                    ParamStatus.OK -> "Показания расхода воздуха адекватны оборотам."
                    ParamStatus.WARNING -> "Расход на холостых отличается от эталона 4.2 V8 — проверьте чистоту ДМРВ и подсос."
                    ParamStatus.CRITICAL -> "Критически низкий сигнал ДМРВ при работающем двигателе!"
                    ParamStatus.NO_DATA -> "Ожидание данных по PID 10"
                }
            )
        )

        return list
    }

    fun evaluateHealth(s: TelemetrySnapshot, dtcs: List<DtcItem>): HealthReport {
        val items = mutableListOf<HealthCheckItem>()
        val isRunning = (s.rpm ?: 0.0) > 350.0

        // 1. Охлаждение двигателя
        val ect = s.coolantTempC
        items.add(
            when {
                ect == null -> HealthCheckItem("ect", "Охлаждение двигателя 4.2 V8", HealthStatus.PENDING, "—", "Нет данных по температуре ОЖ.")
                ect >= 105.0 -> HealthCheckItem("ect", "Охлаждение двигателя 4.2 V8", HealthStatus.FAIL, "${ect.fmt(0)} °C", "ПЕРЕГРЕВ! Остановите двигатель и проверьте уровень ОЖ и вентилятор.")
                ect >= 100.0 -> HealthCheckItem("ect", "Охлаждение двигателя 4.2 V8", HealthStatus.WARN, "${ect.fmt(0)} °C", "Повышенная температура ОЖ. Следите за ростом и работой муфты/вентилятора.")
                ect < 78.0 -> HealthCheckItem("ect", "Охлаждение двигателя 4.2 V8", HealthStatus.PASS, "${ect.fmt(0)} °C", "Идёт прогрев двигателя. Если не растёт выше 75°C на трассе — проверьте термостат.")
                else -> HealthCheckItem("ect", "Охлаждение двигателя 4.2 V8", HealthStatus.PASS, "${ect.fmt(0)} °C", "Рабочая температура идеальна (82–98 °C).")
            }
        )

        // 2. Охлаждение наддува (Компрессор Supercharged)
        val iat = s.chargeAirTempC ?: s.intakeAirTempC
        items.add(
            when {
                iat == null -> HealthCheckItem("iat", "Охлаждение компрессора (SC)", HealthStatus.PENDING, "—", "Нет данных по температуре впуска.")
                iat >= 72.0 -> HealthCheckItem("iat", "Охлаждение компрессора (SC)", HealthStatus.FAIL, "${iat.fmt(0)} °C", "Перегрев воздуха на впуске! Вероятен отказ электропомпы интеркулера.")
                iat >= 58.0 -> HealthCheckItem("iat", "Охлаждение компрессора (SC)", HealthStatus.WARN, "${iat.fmt(0)} °C", "Высокая температура впуска. Проверьте циркуляцию в контуре интеркулера.")
                else -> HealthCheckItem("iat", "Охлаждение компрессора (SC)", HealthStatus.PASS, "${iat.fmt(0)} °C", "Температура воздуха на впуске в норме.")
            }
        )

        // 3. АКПП ZF 6HP26
        val atf = s.atfTempC
        items.add(
            when {
                atf == null -> HealthCheckItem("atf", "Температура АКПП ZF 6HP26", HealthStatus.PENDING, "Нет DID", "Нажмите «Разведка блоков» для автоподбора адреса вашей прошивки ZF.")
                atf >= 110.0 -> HealthCheckItem("atf", "Температура АКПП ZF 6HP26", HealthStatus.FAIL, "${atf.fmt(0)} °C", "ПЕРЕГРЕВ АКПП! Снизьте нагрузку, дайте коробке остыть на холостых.")
                atf >= 98.0 -> HealthCheckItem("atf", "Температура АКПП ZF 6HP26", HealthStatus.WARN, "${atf.fmt(0)} °C", "Масло в АКПП горячее — проверьте радиатор охлаждения коробки.")
                else -> HealthCheckItem("atf", "Температура АКПП ZF 6HP26", HealthStatus.PASS, "${atf.fmt(0)} °C", "Тепловой режим АКПП штатный.")
            }
        )

        // 4. Бортсеть и генератор
        val v = s.batteryVoltageV ?: s.ecuVoltageV
        items.add(
            when {
                v == null -> HealthCheckItem("volt", "Питание и генератор", HealthStatus.PENDING, "—", "Ожидание данных напряжения.")
                isRunning && (v < 13.1 || v > 15.1) -> HealthCheckItem("volt", "Питание и генератор", HealthStatus.FAIL, "${v.fmt(2)} В", "Аварийное напряжение сети! Риск отказа электроники и пневмоподвески.")
                isRunning && (v < 13.5 || v > 14.8) -> HealthCheckItem("volt", "Питание и генератор", HealthStatus.WARN, "${v.fmt(2)} В", "Напряжение отклонилось от идеала 13.6–14.7 В.")
                !isRunning && v < 11.9 -> HealthCheckItem("volt", "Питание и генератор", HealthStatus.FAIL, "${v.fmt(2)} В", "Сильный разряд АКБ! Возможны ошибки блоков при запуске.")
                else -> HealthCheckItem("volt", "Питание и генератор", HealthStatus.PASS, "${v.fmt(2)} В", "Зарядка и питание стабильны.")
            }
        )

        // 5. Топливные коррекции (баланс рядов V8 и поиск подсоса)
        val lt1 = s.ltftBank1Pct
        val lt2 = s.ltftBank2Pct
        items.add(
            when {
                lt1 == null && lt2 == null -> HealthCheckItem("trim", "Топливный баланс V8 (LTFT Б1/Б2)", HealthStatus.PENDING, "—", "Ожидание топливных коррекций.")
                abs(lt1 ?: 0.0) >= 14.0 || abs(lt2 ?: 0.0) >= 14.0 -> HealthCheckItem(
                    "trim", "Топливный баланс V8 (LTFT Б1/Б2)", HealthStatus.FAIL,
                    "${lt1.fmt(1)}% / ${lt2.fmt(1)}%",
                    "Сильный уход смеси! Ищите подсос воздуха во впуске или падение давления топлива."
                )
                abs(lt1 ?: 0.0) >= 9.0 || abs(lt2 ?: 0.0) >= 9.0 || abs((lt1 ?: 0.0) - (lt2 ?: 0.0)) >= 6.0 -> HealthCheckItem(
                    "trim", "Топливный баланс V8 (LTFT Б1/Б2)", HealthStatus.WARN,
                    "${lt1.fmt(1)}% / ${lt2.fmt(1)}%",
                    "Коррекции начинают уплывать — ранний сигнал подсоса воздуха или износа ДМРВ/форсунок."
                )
                else -> HealthCheckItem(
                    "trim", "Топливный баланс V8 (LTFT Б1/Б2)", HealthStatus.PASS,
                    "${lt1.fmt(1)}% / ${lt2.fmt(1)}%",
                    "Оба ряда цилиндров работают симметрично, подсоса воздуха нет."
                )
            }
        )

        // 6. Давление топлива в рампе (PID 010A с компенсацией разрежения MAP)
        val frp = s.fuelRailPressureBar
        val mapKpa = s.mapKpa
        val hasMap = frp != null && mapKpa != null && mapKpa in 10.0..250.0
        val effectiveFrp = if (hasMap) {
            frp!! + (1.013 - mapKpa!! / 100.0)
        } else {
            frp
        }
        val frpValueLabel = when {
            frp == null -> "—"
            hasMap -> "${frp.fmt(2)} бар (перепад ~${effectiveFrp!!.fmt(2)})"
            else -> "${frp.fmt(2)} бар"
        }
        items.add(
            when {
                frp == null -> HealthCheckItem("frp", "Давление в топливной рампе", HealthStatus.PENDING, "—", "Нет данных по давлению топлива.")
                hasMap && isRunning && (effectiveFrp!! < 2.2 || effectiveFrp > 5.5) -> HealthCheckItem("frp", "Давление в топливной рампе", HealthStatus.FAIL, frpValueLabel, "Критическое отклонение перепада давления топлива! Проверьте насос и датчик FRP.")
                hasMap && isRunning && (effectiveFrp!! < 2.6 || effectiveFrp > 4.8) -> HealthCheckItem("frp", "Давление в топливной рампе", HealthStatus.WARN, frpValueLabel, "Перепад давления на границе нормы (ориентир 2.8–4.5 бар).")
                !hasMap && isRunning && (frp < 1.8 || frp > 5.5) -> HealthCheckItem("frp", "Давление в топливной рампе", HealthStatus.FAIL, frpValueLabel, "Критическое отклонение давления топлива (PID 010A)!")
                !hasMap && isRunning && (frp < 2.1 || frp > 4.8) -> HealthCheckItem("frp", "Давление в топливной рампе", HealthStatus.WARN, frpValueLabel, "Давление 010A на границе нормы (ХХ обычно 2.2–2.6 бар).")
                else -> HealthCheckItem("frp", "Давление в топливной рампе", HealthStatus.PASS, frpValueLabel, "Давление топлива стабильно (норма 010A с учётом разрежения во впуске).")
            }
        )

        // 7. Ошибки ЭБУ
        items.add(
            when {
                dtcs.any { it.isCritical } -> HealthCheckItem("dtc", "Ошибки блоков управления", HealthStatus.FAIL, "${dtcs.size} шт.", "Обнаружены критичные коды неисправностей — откройте вкладку «Ошибки».")
                dtcs.isNotEmpty() -> HealthCheckItem("dtc", "Ошибки блоков управления", HealthStatus.WARN, "${dtcs.size} шт.", "Есть сохранённые или ожидающие ошибки.")
                else -> HealthCheckItem("dtc", "Ошибки блоков управления", HealthStatus.PASS, "0 ошибок", "Активных и скрытых неисправностей не найдено.")
            }
        )

        val evaluated = items.filter { it.status != HealthStatus.PENDING }
        if (evaluated.isEmpty()) {
            return HealthReport(
                scorePercent = 0,
                verdictTitle = "Ожидание данных",
                verdictSubtitle = "Подключите адаптер vLinker MC или включите Демо-режим",
                overallStatus = HealthStatus.PENDING,
                items = items
            )
        }

        val failCount = evaluated.count { it.status == HealthStatus.FAIL }
        val warnCount = evaluated.count { it.status == HealthStatus.WARN }
        val score = (100 - failCount * 28 - warnCount * 12).coerceIn(10, 100)

        val overall = when {
            failCount > 0 -> HealthStatus.FAIL
            warnCount > 0 -> HealthStatus.WARN
            else -> HealthStatus.PASS
        }
        val title = when (overall) {
            HealthStatus.PASS -> "Системы автомобиля в норме"
            HealthStatus.WARN -> "Есть ранние предупреждения ($warnCount)"
            HealthStatus.FAIL -> "Требуется внимание! ($failCount критич.)"
            HealthStatus.PENDING -> "Ожидание данных"
        }
        val sub = when (overall) {
            HealthStatus.PASS -> "Самоконтроль подтвердил стабильную работу Range Rover 4.2 SC."
            HealthStatus.WARN -> "Один или несколько параметров приближаются к границе нормы."
            HealthStatus.FAIL -> "Зафиксирован выход жизненно важных параметров за допустимые пределы."
            HealthStatus.PENDING -> "Нет активного потока данных"
        }

        return HealthReport(
            scorePercent = score,
            verdictTitle = title,
            verdictSubtitle = sub,
            overallStatus = overall,
            items = items
        )
    }
}
