package com.example.util

import com.google.firebase.Timestamp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val indianLocale = Locale("en", "IN")

fun formatRupees(paise: Long, includeDecimals: Boolean = true): String {
    val formatter = NumberFormat.getCurrencyInstance(indianLocale).apply {
        if (!includeDecimals && paise % 100L == 0L) {
            maximumFractionDigits = 0
            minimumFractionDigits = 0
        } else {
            maximumFractionDigits = 2
            minimumFractionDigits = 2
        }
    }
    return formatter.format(paise / 100.0)
}

fun formatTimestamp(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: Date()
    return SimpleDateFormat("dd MMM yyyy, hh:mm a", indianLocale).format(date)
}

fun formatShortDate(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: Date()
    return SimpleDateFormat("dd MMM, hh:mm a", indianLocale).format(date)
}

fun parseRupeesToPaise(input: String): Long? {
    val sanitized = input.trim().replace(",", "")
    if (sanitized.isEmpty()) return null
    val parsed = sanitized.toDoubleOrNull() ?: return null
    if (parsed <= 0.0) return null
    return Math.round(parsed * 100.0)
}

fun isValidUpiId(upi: String): Boolean {
    return Regex("^[a-zA-Z0-9._\\-]{2,60}@[a-zA-Z]{2,25}$").matches(upi.trim())
}
