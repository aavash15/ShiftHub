package uk.ac.londonmet.shifthub

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

class RotaModel : ViewModel() {
    private val repo = RotaRepository()
    private val regs = mutableListOf<ListenerRegistration>()

    var person by mutableStateOf<Person?>(null)
    var staff by mutableStateOf<List<Person>>(emptyList())
    var allShifts by mutableStateOf<List<Slot>>(emptyList())
    var availability by mutableStateOf<List<Slot>>(emptyList())
    var swaps by mutableStateOf<List<ShiftSwapRequest>>(emptyList())
    var extraRequests by mutableStateOf<List<ExtraShiftRequest>>(emptyList())

    var busy by mutableStateOf(false)
    var pending by mutableStateOf(false)
    var cached by mutableStateOf(false)
    var availabilityCached by mutableStateOf(false)
    var notice by mutableStateOf("")

    val visibleShifts: List<Slot>
        get() {
            val u = person ?: return emptyList()
            if (u.role == "manager") return allShifts
            val thisMonday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val twoWeekEnd = thisMonday.plusDays(13)
            return allShifts.filter {
                it.status == "PUBLISHED" && it.date in thisMonday.toString()..twoWeekEnd.toString()
            }
        }

    fun login(email: String, pass: String) {
        if (email.isBlank() || pass.isBlank()) {
            notice = "Enter both email and password."
            return
        }
        viewModelScope.launch {
            busy = true; notice = ""
            runCatching { repo.signIn(email, pass) }
                .onSuccess { person = it; startListeners() }
                .onFailure { notice = it.localizedMessage ?: "Sign-in failed." }
            busy = false
        }
    }

    fun logout() {
        regs.forEach { it.remove() }; regs.clear()
        repo.signOut()
        person = null; notice = ""
    }

    private fun startListeners() {
        regs.forEach { it.remove() }; regs.clear()
        regs += repo.listenUsers { staff = it }
        regs += repo.listenShifts { list, fromCache -> allShifts = list; cached = fromCache }
        regs += repo.listenAvailability { list, fromCache -> availability = list; availabilityCached = fromCache }
        regs += repo.listenSwaps { swaps = it }
        regs += repo.listenExtraRequests { extraRequests = it }
    }

    fun weeklyMinutesFor(employeeId: String, dateStr: String, excludeShiftId: String? = null): Int {
        val d = runCatching { LocalDate.parse(dateStr) }.getOrNull() ?: return 0
        val mon = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString()
        val sun = d.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)).toString()
        return allShifts
            .filter { it.employeeId == employeeId && it.date in mon..sun && it.id != excludeShiftId }
            .sumOf { (it.end - it.start).coerceAtLeast(0) }
    }

    fun saveSlot(
        isShift: Boolean,
        existingId: String?,
        employeeId: String,
        date: String,
        startText: String,
        endText: String,
        type: String = if (isShift) "SHIFT" else "AVAILABLE",
        note: String = ""
    ): Boolean {
        val s = if (type == "HOLIDAY" || type == "UNAVAILABLE") (minutes(startText) ?: 0) else minutes(startText)
        val e = if (type == "HOLIDAY" || type == "UNAVAILABLE") (minutes(endText) ?: 1440) else minutes(endText)

        if (employeeId.isBlank() || date.isBlank() || s == null || e == null || e <= s) {
            notice = "Please enter valid employee, date, and start/end times."
            return false
        }

        if (isShift) {
            val emp = staff.find { it.id == employeeId }
            if (emp?.isInternationalStudent == true) {
                val newTotal = weeklyMinutesFor(employeeId, date, existingId) + (e - s)
                if (newTotal > 1200) {
                    notice = "20h Student Visa Lock: ${emp.name} would reach ${"%.1f".format(newTotal / 60.0)}h (max 20.0h/week)."
                    return false
                }
            }
        }

        viewModelScope.launch {
            pending = true; notice = ""
            val slot = Slot(
                id = existingId.orEmpty(),
                employeeId = employeeId,
                date = date,
                start = s,
                end = e,
                roleCode = staff.find { it.id == employeeId }?.jobCode ?: "TM",
                status = if (isShift) "DRAFT" else "PUBLISHED",
                type = type,
                note = note
            )
            runCatching { if (isShift) repo.saveShift(slot) else repo.saveAvailability(slot) }
                .onSuccess { notice = if (isShift) "Shift saved (Draft — tap Publish Week to release)." else "Availability / Holiday saved." }
                .onFailure { notice = it.localizedMessage ?: "Failed to save." }
            pending = false
        }
        return true
    }

    fun publishWeek(monday: LocalDate, sunday: LocalDate) {
        viewModelScope.launch {
            pending = true
            runCatching { repo.publishWeek(monday, sunday) }
                .onSuccess { notice = "Rota published for $monday to $sunday!" }
                .onFailure { notice = it.localizedMessage ?: "Publish failed." }
            pending = false
        }
    }

    fun submitSwapRequest(shift: Slot, targetEmployeeId: String) {
        val current = person ?: return
        if (targetEmployeeId.isBlank() || targetEmployeeId == current.id) {
            notice = "Select a valid teammate to swap with."
            return
        }
        viewModelScope.launch {
            pending = true
            runCatching {
                repo.requestShiftSwap(
                    ShiftSwapRequest(
                        shiftId = shift.id,
                        shiftDate = shift.date,
                        shiftStart = shift.start,
                        shiftEnd = shift.end,
                        fromEmployeeId = current.id,
                        toEmployeeId = targetEmployeeId
                    )
                )
            }.onSuccess { notice = "Swap request sent to manager for approval." }
                .onFailure { notice = it.localizedMessage ?: "Swap request failed." }
            pending = false
        }
    }

    fun approveOrRejectSwap(swap: ShiftSwapRequest, approve: Boolean) {
        if (approve) {
            val target = staff.find { it.id == swap.toEmployeeId }
            if (target?.isInternationalStudent == true) {
                val newTotal = weeklyMinutesFor(target.id, swap.shiftDate) + (swap.shiftEnd - swap.shiftStart)
                if (newTotal > 1200) {
                    notice = "Cannot approve swap: ${target.name} would exceed the 20.0h student visa cap."
                    return
                }
            }
        }
        viewModelScope.launch {
            pending = true
            runCatching { repo.resolveShiftSwap(swap, approve) }
                .onSuccess { notice = if (approve) "Swap approved & rota updated!" else "Swap rejected." }
                .onFailure { notice = it.localizedMessage ?: "Action failed." }
            pending = false
        }
    }

    fun submitExtraShiftRequest(date: String, startText: String, endText: String, note: String) {
        val current = person ?: return
        val s = minutes(startText) ?: 720
        val e = minutes(endText) ?: 1200
        viewModelScope.launch {
            pending = true
            runCatching {
                repo.requestExtraShift(ExtraShiftRequest(employeeId = current.id, date = date, preferredStart = s, preferredEnd = e, note = note))
            }.onSuccess { notice = "Extra shift request sent to manager." }
                .onFailure { notice = it.localizedMessage ?: "Request failed." }
            pending = false
        }
    }

    fun approveExtraShiftRequest(req: ExtraShiftRequest) {
        val emp = staff.find { it.id == req.employeeId }
        if (emp?.isInternationalStudent == true) {
            val newTotal = weeklyMinutesFor(emp.id, req.date) + (req.preferredEnd - req.preferredStart)
            if (newTotal > 1200) {
                notice = "20h Student Lock: Cannot add extra shift for ${emp.name} (${"%.1f".format(newTotal / 60.0)}h)."
                return
            }
        }
        viewModelScope.launch {
            pending = true
            runCatching { repo.fulfillExtraShift(req, req.preferredStart, req.preferredEnd) }
                .onSuccess { notice = "Extra shift added & published for ${emp?.name ?: "staff"}!" }
                .onFailure { notice = it.localizedMessage ?: "Could not assign shift." }
            pending = false
        }
    }

    fun bootstrapEmulator(context: Context) {
        viewModelScope.launch {
            busy = true
            notice = "Creating manager & 15 staff accounts in emulator..."
            runCatching {
                repo.bootstrapEmulator(context)
            }.onSuccess {
                notice = "Ready! Tap Alex (Mgr) chip below and click Sign in."
            }.onFailure {
                notice = "Emulator error: ${it.localizedMessage}"
            }
            busy = false
        }
    }

    fun floodDatabase(context: Context) {
        val u = person
        viewModelScope.launch {
            pending = true; notice = "Flooding 2 months of Covent Garden rota & creating staff logins..."
            runCatching { repo.floodTwoMonthsDatabase(context, if (u?.role == "manager") u.id else null) }
                .onSuccess { notice = "Success! 8 weeks flooded & all 15 staff logins active (password: FridayRota26!)." }
                .onFailure { notice = it.localizedMessage ?: "Flood failed." }
            pending = false
        }
    }
}
