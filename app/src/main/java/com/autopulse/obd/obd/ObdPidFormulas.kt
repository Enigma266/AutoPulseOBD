package com.autopulse.obd.obd

import kotlin.math.roundToInt

object ObdPidFormulas {
    fun decode(pid: String, bytes: List<Int>): Double? {
        val a = bytes.getOrNull(0) ?: return null
        val b = bytes.getOrNull(1) ?: 0
        return when (pid.uppercase()) {
            "04" -> a * 100.0 / 255.0 // Calculated engine load %
            "05" -> a - 40.0 // Coolant temp C
            "06" -> (a - 128) * 100.0 / 128.0 // STFT bank 1 %
            "07" -> (a - 128) * 100.0 / 128.0 // LTFT bank 1 %
            "0B" -> a.toDouble() // Intake manifold absolute pressure kPa
            "0C" -> ((a * 256) + b) / 4.0 // RPM
            "0D" -> a.toDouble() // Speed km/h
            "0F" -> a - 40.0 // Intake air temp C
            "10" -> ((a * 256) + b) / 100.0 // MAF g/s
            "11" -> a * 100.0 / 255.0 // Throttle %
            "2F" -> a * 100.0 / 255.0 // Fuel level %
            "31" -> ((a * 256) + b).toDouble() // Distance since codes cleared km
            "42" -> ((a * 256) + b) / 1000.0 // Control module voltage V
            "51" -> a.toDouble() // Fuel type (enum/index)
            else -> null
        }
    }

    fun unit(pid: String): String? = when (pid.uppercase()) {
        "04", "06", "07", "11", "2F" -> "%"
        "05", "0F" -> "°C"
        "0B" -> "kPa"
        "0C" -> "rpm"
        "0D" -> "km/h"
        "10" -> "g/s"
        "31" -> "km"
        "42" -> "V"
        else -> null
    }

    fun label(pid: String): String = when (pid.uppercase()) {
        "04" -> "Engine Load"
        "05" -> "Coolant Temp"
        "06" -> "STFT B1"
        "07" -> "LTFT B1"
        "0B" -> "MAP"
        "0C" -> "RPM"
        "0D" -> "Speed"
        "0F" -> "IAT"
        "10" -> "MAF"
        "11" -> "Throttle"
        "2F" -> "Fuel Level"
        "31" -> "Distance Since Clear"
        "42" -> "Battery Voltage"
        "51" -> "Fuel Type"
        else -> "PID $pid"
    }

    fun format(value: Double?): String {
        if (value == null) return "-"
        val rounded = (value * 100.0).roundToInt() / 100.0
        return if (rounded % 1.0 == 0.0) rounded.toInt().toString() else rounded.toString()
    }
}
