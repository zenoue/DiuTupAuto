package com.diutup.auto

import java.util.Locale

/** Vietnamese YouTube-style labels: "1,2 Tr lượt xem", "3:45". */
object Formatting {

    fun views(count: Long, suffix: String): String? {
        if (count < 0) return null
        val short = when {
            count >= 1_000_000_000 -> compact(count / 1e9) + " Tỷ"
            count >= 1_000_000 -> compact(count / 1e6) + " Tr"
            count >= 1_000 -> compact(count / 1e3) + " N"
            else -> count.toString()
        }
        return "$short $suffix"
    }

    fun duration(seconds: Long): String? {
        if (seconds <= 0) return null
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%d:%02d", m, s)
    }

    private fun compact(v: Double): String =
        if (v >= 100 || v % 1.0 < 0.05) v.toLong().toString()
        else String.format(Locale.US, "%.1f", v).replace('.', ',')
}
