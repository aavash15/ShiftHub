package uk.ac.londonmet.shifthub

import java.util.Locale

data class Person(
    val id: String = "",
    val name: String = "",
    val email: String = "",
    val role: String = "employee",          // "manager" or "employee"
    val jobCode: String = "TM",             // TM, M, KM, C, PC, KP
    val department: String = "1. Front of House",
    val isInternationalStudent: Boolean = false // Enforces 20.0h/week hard lock
)

data class Slot(
    val id: String = "",
    val employeeId: String = "",
    val date: String = "",                  // YYYY-MM-DD
    val start: Int = 0,                     // Minutes from midnight (0..1440)
    val end: Int = 0,
    val roleCode: String = "TM",
    val status: String = "DRAFT",           // "DRAFT" or "PUBLISHED"
    val type: String = "SHIFT",             // "SHIFT", "AVAILABLE", "UNAVAILABLE", "HOLIDAY"
    val note: String = ""
)

data class ShiftSwapRequest(
    val id: String = "",
    val shiftId: String = "",
    val shiftDate: String = "",
    val shiftStart: Int = 0,
    val shiftEnd: Int = 0,
    val fromEmployeeId: String = "",
    val toEmployeeId: String = "",
    val status: String = "PENDING_MANAGER"  // "PENDING_MANAGER", "APPROVED", "REJECTED"
)

data class ExtraShiftRequest(
    val id: String = "",
    val employeeId: String = "",
    val date: String = "",
    val preferredStart: Int = 720,
    val preferredEnd: Int = 1200,
    val note: String = "",
    val status: String = "OPEN"             // "OPEN", "FULFILLED", "DECLINED"
)

fun clock(mins: Int): String {
    val h = (mins / 60) % 24
    val m = mins % 60
    return "%02d:%02d".format(Locale.ROOT, h, m)
}

fun minutes(text: String): Int? {
    val clean = text.trim()
    if (clean == "24:00" || clean == "0:00" || clean == "00:00") return 1440
    val parts = clean.split(":")
    if (parts.size != 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    if (h !in 0..23 || m !in 0..59) return null
    return h * 60 + m
}
