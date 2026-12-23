package uk.ac.londonmet.shifthub

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import java.time.LocalDate

class RotaRepository {
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    suspend fun signIn(email: String, pass: String): Person {
        val res = auth.signInWithEmailAndPassword(email, pass).await()
        val uid = res.user?.uid ?: error("Authentication failed")
        val snap = db.collection("users").document(uid).get().await()
        return snap.toObject(Person::class.java)?.copy(id = uid, email = email)
            ?: Person(
                id = uid,
                name = email.substringBefore("@"),
                email = email,
                role = if (email.contains("manager")) "manager" else "employee"
            )
    }

    fun signOut() = auth.signOut()

    fun listenUsers(onUpdate: (List<Person>) -> Unit): ListenerRegistration =
        db.collection("users").addSnapshotListener { snap, _ ->
            if (snap != null) {
                onUpdate(snap.documents.mapNotNull { it.toObject(Person::class.java)?.copy(id = it.id) })
            }
        }

    fun listenShifts(onUpdate: (List<Slot>, Boolean) -> Unit): ListenerRegistration =
        db.collection("shifts").addSnapshotListener { snap, _ ->
            if (snap != null) {
                val items = snap.documents.mapNotNull { it.toObject(Slot::class.java)?.copy(id = it.id) }
                onUpdate(items, snap.metadata.isFromCache)
            }
        }

    fun listenAvailability(onUpdate: (List<Slot>, Boolean) -> Unit): ListenerRegistration =
        db.collection("availability").addSnapshotListener { snap, _ ->
            if (snap != null) {
                val items = snap.documents.mapNotNull { it.toObject(Slot::class.java)?.copy(id = it.id) }
                onUpdate(items, snap.metadata.isFromCache)
            }
        }

    fun listenSwaps(onUpdate: (List<ShiftSwapRequest>) -> Unit): ListenerRegistration =
        db.collection("shift_swaps").addSnapshotListener { snap, _ ->
            if (snap != null) {
                onUpdate(snap.documents.mapNotNull { it.toObject(ShiftSwapRequest::class.java)?.copy(id = it.id) })
            }
        }

    fun listenExtraRequests(onUpdate: (List<ExtraShiftRequest>) -> Unit): ListenerRegistration =
        db.collection("extra_shift_requests").addSnapshotListener { snap, _ ->
            if (snap != null) {
                onUpdate(snap.documents.mapNotNull { it.toObject(ExtraShiftRequest::class.java)?.copy(id = it.id) })
            }
        }

    suspend fun saveShift(slot: Slot) {
        val docId = slot.id.ifBlank { "${slot.employeeId}_${slot.date}_${slot.start}" }
        db.collection("shifts").document(docId).set(slot.copy(id = docId), SetOptions.merge()).await()
    }

    suspend fun saveAvailability(slot: Slot) {
        val docId = "${slot.employeeId}_${slot.date}"
        db.collection("availability").document(docId).set(slot.copy(id = docId), SetOptions.merge()).await()
    }

    suspend fun publishWeek(monday: LocalDate, sunday: LocalDate) {
        val snap = db.collection("shifts")
            .whereGreaterThanOrEqualTo("date", monday.toString())
            .whereLessThanOrEqualTo("date", sunday.toString())
            .get().await()
        val batch = db.batch()
        snap.documents.forEach { doc -> batch.update(doc.reference, "status", "PUBLISHED") }
        batch.commit().await()
    }

    suspend fun requestShiftSwap(req: ShiftSwapRequest) {
        val doc = db.collection("shift_swaps").document()
        doc.set(req.copy(id = doc.id, status = "PENDING_MANAGER")).await()
    }

    suspend fun resolveShiftSwap(swap: ShiftSwapRequest, approve: Boolean) {
        val batch = db.batch()
        batch.update(db.collection("shift_swaps").document(swap.id), "status", if (approve) "APPROVED" else "REJECTED")
        if (approve) {
            batch.update(db.collection("shifts").document(swap.shiftId), "employeeId", swap.toEmployeeId)
        }
        batch.commit().await()
    }

    suspend fun requestExtraShift(req: ExtraShiftRequest) {
        val doc = db.collection("extra_shift_requests").document()
        doc.set(req.copy(id = doc.id, status = "OPEN")).await()
    }

    suspend fun fulfillExtraShift(req: ExtraShiftRequest, start: Int, end: Int) {
        val batch = db.batch()
        batch.update(db.collection("extra_shift_requests").document(req.id), "status", "FULFILLED")
        val shiftId = "${req.employeeId}_${req.date}_$start"
        batch.set(
            db.collection("shifts").document(shiftId),
            Slot(
                id = shiftId,
                employeeId = req.employeeId,
                date = req.date,
                start = start,
                end = end,
                roleCode = "TM",
                status = "PUBLISHED",
                type = "SHIFT",
                note = "Added from extra shift request"
            )
        )
        batch.commit().await()
    }

    private suspend fun ensureAuthUid(context: Context, email: String, pass: String = "FridayRota26!"): String? {
        val existingApp = FirebaseApp.getApps(context).find { it.name == "SeederApp" }
        val secondaryApp = existingApp
            ?: FirebaseApp.initializeApp(context, FirebaseApp.getInstance().options, "SeederApp")
        val secondaryAuth = FirebaseAuth.getInstance(secondaryApp)
        if (existingApp == null && context.getString(R.string.firebase_project) == "demo-shifthub") {
            runCatching { secondaryAuth.useEmulator("10.0.2.2", 9099) }
        }
        return try {
            secondaryAuth.createUserWithEmailAndPassword(email, pass).await().user?.uid
        } catch (_: Exception) {
            runCatching { secondaryAuth.signInWithEmailAndPassword(email, pass).await().user?.uid }.getOrNull()
        } finally {
            secondaryAuth.signOut()
        }
    }

    suspend fun bootstrapEmulator(context: Context) {
        val managerEmail = "manager@example.test"
        val pass = "FridayRota26!"
        val res = try {
            auth.createUserWithEmailAndPassword(managerEmail, pass).await()
        } catch (_: Exception) {
            auth.signInWithEmailAndPassword(managerEmail, pass).await()
        }
        val uid = res.user?.uid ?: error("Could not create manager account")
        val managerProfile = Person(uid, "Alex Morgan", managerEmail, "manager", "M", "Management", false)
        db.collection("users").document(uid).set(managerProfile, SetOptions.merge()).await()
        try {
            floodTwoMonthsDatabase(context, uid)
        } finally {
            auth.signOut()
        }
    }

    suspend fun floodTwoMonthsDatabase(context: Context, currentManagerUid: String?) {
        val templates = listOf(
            Person("mgr_alex", "Alex Morgan", "manager@example.test", "manager", "M", "Management", false),
            Person("emp_sam", "Sam Taylor", "employee.a@example.test", "employee", "TM", "1. Front of House", true),
            Person("emp_riley", "Riley Chen", "employee.b@example.test", "employee", "TM", "1. Front of House", true),
            Person("mgr_fernanda", "Fernanda Silva", "fernanda.m@example.test", "manager", "M", "Management", false),
            Person("mgr_anis", "Anis R.", "anis.k@example.test", "manager", "M", "Management", false),
            Person("tm_bhabuk", "Bhabuk G.", "bhabuk.g@example.test", "employee", "TM", "1. Front of House", false),
            Person("tm_bikalpa", "Bikalpa Khatri", "bikalpa.k@example.test", "employee", "TM", "1. Front of House", true),
            Person("tm_becky", "Becky H.", "becky.h@example.test", "employee", "TM", "1. Front of House", false),
            Person("tm_candy", "Candy Baelo", "candy.b@example.test", "employee", "TM", "1. Front of House", true),
            Person("tm_maya", "Maya S.", "maya.s@example.test", "employee", "TM", "1. Front of House", false),
            Person("km_adeola", "Adeola Gisanrin", "adeola.g@example.test", "employee", "KM", "2. Kitchen", false),
            Person("km_sabin", "Sabin Hyangol", "sabin.h@example.test", "employee", "KM", "2. Kitchen", false),
            Person("chef_geta", "Geta Zamfir", "geta.z@example.test", "employee", "C", "2. Kitchen", false),
            Person("pc_bijay", "Bijay P.", "bijay.p@example.test", "employee", "PC", "2. Kitchen", false),
            Person("kp_suthakaran", "Suthakaran U.", "suthakaran.u@example.test", "employee", "KP", "2. Kitchen", false)
        )

        val uidMap = mutableMapOf<String, String>()
        val resolvedRoster = templates.map { p ->
            val realUid = if (p.email == "manager@example.test" && currentManagerUid != null) {
                currentManagerUid
            } else {
                ensureAuthUid(context, p.email) ?: p.id
            }
            uidMap[p.id] = realUid
            p.copy(id = realUid)
        }

        var batch = db.batch()
        var opCount = 0
        suspend fun commitIfNeeded(force: Boolean = false) {
            if (opCount >= 400 || (force && opCount > 0)) {
                batch.commit().await()
                batch = db.batch()
                opCount = 0
            }
        }

        for (p in resolvedRoster) {
            batch.set(db.collection("users").document(p.id), p, SetOptions.merge())
            opCount++; commitIfNeeded()
        }

        val baseMonday = LocalDate.of(2026, 12, 14)
        for (weekIdx in 0 until 8) {
            val weekMon = baseMonday.plusWeeks(weekIdx.toLong())
            val status = if (weekIdx < 2) "PUBLISHED" else "DRAFT"

            fun addShift(key: String, dayOffset: Long, start: Int, end: Int, code: String) {
                val empId = uidMap[key] ?: key
                val d = weekMon.plusDays(dayOffset).toString()
                val id = "${empId}_${d}_$start"
                batch.set(db.collection("shifts").document(id), Slot(id, empId, d, start, end, code, status, "SHIFT"))
                opCount++
            }

            fun addAvail(key: String, dayOffset: Long, start: Int, end: Int, type: String, note: String = "") {
                val empId = uidMap[key] ?: key
                val d = weekMon.plusDays(dayOffset).toString()
                val id = "${empId}_$d"
                batch.set(db.collection("availability").document(id), Slot(id, empId, d, start, end, "TM", "PUBLISHED", type, note))
                opCount++
            }

            // International Students (<= 20.0h / 1200 mins per week)
            addShift("emp_sam", 3, 960, 1320, "TM")     // Thu 16:00-22:00 (6h)
            addShift("emp_sam", 4, 960, 1320, "TM")     // Fri 16:00-22:00 (6h)
            addShift("emp_sam", 6, 720, 1080, "TM")     // Sun 12:00-18:00 (6h) -> 18h total

            addShift("emp_riley", 1, 720, 1200, "TM")   // Tue 12:00-20:00 (8h)
            addShift("emp_riley", 5, 840, 1320, "TM")   // Sat 14:00-22:00 (8h) -> 16h total

            addShift("tm_bikalpa", 3, 600, 900, "TM")   // Thu 10:00-15:00 (5h)
            addShift("tm_bikalpa", 3, 1020, 1320, "TM") // Thu 17:00-22:00 (5h)
            addShift("tm_bikalpa", 5, 900, 1440, "TM")  // Sat 15:00-24:00 (9h) -> 19h total

            addShift("tm_candy", 0, 720, 900, "TM")     // Mon 12:00-15:00 (3h)
            addShift("tm_candy", 0, 1020, 1380, "TM")   // Mon 17:00-23:00 (6h)
            addShift("tm_candy", 2, 600, 960, "TM")     // Wed 10:00-16:00 (6h) -> 15h total

            // Full-Time FOH & Kitchen Staff (from 237 Covent Garden PDF)
            listOf(1L, 2L, 4L, 5L, 6L).forEach { addShift("tm_bhabuk", it, 660, 1320, "TM") }
            listOf(0L, 1L, 3L).forEach { addShift("km_adeola", it, 420, 996, "KM") }
            listOf(4L, 5L).forEach { addShift("km_adeola", it, 720, 1296, "KM") }
            addShift("chef_geta", 0, 480, 900, "C")
            addShift("chef_geta", 1, 480, 960, "C")
            addShift("chef_geta", 4, 420, 960, "C")
            addShift("pc_bijay", 0, 960, 1380, "PC")
            addShift("kp_suthakaran", 0, 960, 1380, "KP")

            // Availability, Unavailability & Holidays
            addAvail("emp_sam", 3, 900, 1380, "AVAILABLE", "Available evenings")
            addAvail("emp_sam", 4, 900, 1440, "AVAILABLE", "Available Friday night")
            addAvail("km_adeola", 2, 0, 1440, "UNAVAILABLE", "Unavailable, All day")
            addAvail("tm_becky", 0, 0, 1440, "UNAVAILABLE", "Unavailable, All day")
            addAvail("tm_becky", 2, 0, 1440, "UNAVAILABLE", "Unavailable, All day")
            addAvail("tm_maya", 1, 0, 1440, "HOLIDAY", "Approved Annual Leave")
            addAvail("tm_maya", 2, 0, 1440, "HOLIDAY", "Approved Annual Leave")

            commitIfNeeded()
        }
        commitIfNeeded(force = true)
    }
}
