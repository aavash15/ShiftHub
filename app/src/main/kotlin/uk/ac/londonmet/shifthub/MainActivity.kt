package uk.ac.londonmet.shifthub

import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private val CyanPrimary = Color(0xFF0099CC)
private val CyanDark = Color(0xFF0077A3)
private val BgSurface = Color(0xFFF4F6F8)
private val GreenDot = Color(0xFF65A30D)
private val GreenShiftAccent = Color(0xFF16A34A)
private val RedUnavailBg = Color(0xFFFEF2F2)
private val RedUnavailBorder = Color(0xFFDC2626)
private val AmberBg = Color(0xFFFFFBEB)
private val AmberBorder = Color(0xFFD97706)
private val SlateText = Color(0xFF1E293B)
private val MutedText = Color(0xFF64748B)

class MainActivity : ComponentActivity() {
    private val model by viewModels<RotaModel>()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = CyanPrimary,
                    onPrimary = Color.White,
                    secondary = CyanDark,
                    background = BgSurface,
                    surface = Color.White,
                    onSurface = SlateText
                )
            ) {
                Surface(Modifier.fillMaxSize(), color = BgSurface) {
                    key(model.person?.id) { RotaApp(model) { finish() } }
                }
            }
        }
    }
}

@Composable
private fun rememberTextToSpeech(): TextToSpeech? {
    val context = LocalContext.current
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(context) {
        val engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.UK
            }
        }
        tts = engine
        onDispose { engine.stop(); engine.shutdown() }
    }
    return tts
}

@Composable
private fun RotaApp(vm: RotaModel, close: () -> Unit) {
    val user = vm.person
    var offset by rememberSaveable { mutableIntStateOf(0) }
    var exit by rememberSaveable { mutableStateOf(false) }

    BackHandler { if (exit) exit = false else exit = true }

    if (exit) {
        AlertDialog(
            onDismissRequest = { exit = false },
            title = { Text("Close ShiftHub?") },
            text = { Text("All published shifts and requests are safely stored in Firestore.") },
            confirmButton = { TextButton(onClick = close) { Text("Close") } },
            dismissButton = { TextButton(onClick = { exit = false }) { Text("Stay") } }
        )
    }

    if (user == null) {
        LoginScreen(vm)
    } else if (user.role == "manager") {
        ManagerDashboard(vm, user, offset) { offset = it }
    } else {
        val clampedOffset = offset.coerceIn(0, 1)
        EmployeeDashboard(vm, user, clampedOffset) { offset = it.coerceIn(0, 1) }
    }
}

@Composable
private fun LoginScreen(vm: RotaModel) {
    val context = LocalContext.current
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    Column(
        Modifier
            .fillMaxSize()
            .background(BgSurface)
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .imePadding()
    ) {
        Box(Modifier.fillMaxWidth().background(CyanPrimary).statusBarsPadding().padding(24.dp)) {
            Column {
                Text("SHIFTHUB", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text("237 - Covent Garden • Staff & Manager Portal", color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp)
            }
        }
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), label = { Text("Email") }, singleLine = true)
            OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Password") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
            Button(
                onClick = { vm.login(email.trim(), password) },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                enabled = !vm.busy,
                colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary)
            ) { Text(if (vm.busy) "Signing in…" else "Sign in") }
            if (vm.notice.isNotEmpty()) {
                val isReady = vm.notice.startsWith("Ready!") || vm.notice.startsWith("Creating")
                Text(vm.notice, color = if (isReady) CyanDark else RedUnavailBorder, fontSize = 13.sp)
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("Quick Logins (All accounts use FridayRota26!):", fontSize = 12.sp, color = MutedText)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = { email = "manager@example.test"; password = "FridayRota26!" }, label = { Text("Alex (Mgr)") })
                AssistChip(onClick = { email = "employee.a@example.test"; password = "FridayRota26!" }, label = { Text("Sam (20h)") })
                AssistChip(onClick = { email = "bhabuk.g@example.test"; password = "FridayRota26!" }, label = { Text("Bhabuk") })
            }
            OutlinedButton(
                onClick = { vm.bootstrapEmulator(context) },
                modifier = Modifier.fillMaxWidth(),
                enabled = !vm.busy
            ) {
                Text("1. Initialize Emulator Accounts (First Run)")
            }
        }
    }
}

@Composable
private fun ManagerDashboard(vm: RotaModel, user: Person, offset: Int, onOffset: (Int) -> Unit) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showAssignDialog by remember { mutableStateOf(false) }
    var editingSlot by remember { mutableStateOf<Slot?>(null) }
    var prefillEmpId by remember { mutableStateOf("") }

    val today = LocalDate.now()
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(offset.toLong())
    val sunday = monday.plusDays(6)

    val weekShifts = vm.visibleShifts.filter { it.date in monday.toString()..sunday.toString() }
    val weekAvail = vm.availability.filter { it.date in monday.toString()..sunday.toString() }
    val pendingSwaps = vm.swaps.filter { it.status == "PENDING_MANAGER" }
    val openExtraReqs = vm.extraRequests.filter { it.status == "OPEN" }
    val internationalStudents = vm.staff.filter { it.isInternationalStudent }

    Scaffold(
        containerColor = BgSurface,
        topBar = {
            Column(Modifier.background(CyanPrimary).statusBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("MANAGER ROTA • 237 COVENT GARDEN", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("Signed in: ${user.name} (All Months View)", color = Color.White.copy(alpha = 0.9f), fontSize = 11.sp)
                    }
                    Row {
                        IconButton(onClick = { vm.floodDatabase(context) }, enabled = !vm.pending) {
                            Icon(Icons.Default.CloudUpload, contentDescription = "Flood 2 Months Data", tint = Color.White)
                        }
                        IconButton(onClick = { vm.logout() }) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign out", tint = Color.White)
                        }
                    }
                }
                TabRow(
                    selectedTabIndex = tab,
                    containerColor = Color.White,
                    contentColor = CyanPrimary,
                    indicator = { TabRowDefaults.SecondaryIndicator(Modifier.tabIndicatorOffset(it[tab]), color = CyanPrimary) }
                ) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Rota (${weekShifts.size})") })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Leave/Avail (${weekAvail.size})") })
                    Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Requests (${pendingSwaps.size + openExtraReqs.size})") })
                }
            }
        },
        floatingActionButton = {
            if (tab == 0) {
                ExtendedFloatingActionButton(
                    onClick = { editingSlot = null; prefillEmpId = ""; showAssignDialog = true },
                    containerColor = CyanPrimary,
                    contentColor = Color.White,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Assign Shift") }
                )
            }
        }
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (vm.cached || vm.availabilityCached) {
                Surface(color = AmberBg, border = BorderStroke(1.dp, AmberBorder), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Text("Offline Mode: Displaying cached Firestore data. Changes sync automatically on reconnect.", modifier = Modifier.padding(10.dp), color = Color(0xFF92400E), fontSize = 12.sp)
                }
            }
            if (vm.notice.isNotEmpty()) {
                Surface(color = Color(0xFFE0F2FE), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(vm.notice, modifier = Modifier.padding(10.dp), color = CyanDark, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            // ALWAYS DISPLAYED: 20-Hour International Student Lock Monitor
            Card(colors = CardDefaults.cardColors(containerColor = AmberBg), border = BorderStroke(1.dp, AmberBorder), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = AmberBorder, modifier = Modifier.size(16.dp))
                        Text("20H INTERNATIONAL STUDENT VISA LOCK (WEEKLY)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF92400E))
                    }
                    if (internationalStudents.isEmpty()) {
                        Text("Tap 'Flood 2 Months' below to populate 8 weeks of roster & student lock limits.", fontSize = 12.sp, color = SlateText)
                    } else {
                        internationalStudents.forEach { stu ->
                            val hrs = vm.weeklyMinutesFor(stu.id, monday.toString()) / 60.0
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("• ${stu.name} (Student Visa)", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = SlateText)
                                Text("${"%.1f".format(hrs)}h / 20.0h MAX", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (hrs >= 20.0) RedUnavailBorder else GreenShiftAccent)
                            }
                        }
                    }
                }
            }

            WeekBar(monday = monday, onPrev = { onOffset(offset - 1) }, onNext = { onOffset(offset + 1) })

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val draftCount = weekShifts.count { it.status == "DRAFT" }
                Button(
                    onClick = { vm.publishWeek(monday, sunday) },
                    modifier = Modifier.weight(1f),
                    enabled = !vm.pending && weekShifts.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = GreenShiftAccent)
                ) {
                    Icon(Icons.Default.Publish, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (draftCount > 0) "Publish Week ($draftCount Drafts)" else "Week Published ✓", fontSize = 12.sp)
                }
                OutlinedButton(onClick = { vm.floodDatabase(context) }, enabled = !vm.pending) {
                    Text("Flood 2 Months", fontSize = 12.sp)
                }
            }

            when (tab) {
                0 -> {
                    vm.staff.forEach { emp ->
                        val empShifts = weekShifts.filter { it.employeeId == emp.id }.sortedWith(compareBy({ it.date }, { it.start }))
                        val empLeave = weekAvail.filter { it.employeeId == emp.id }
                        val totalHrs = empShifts.sumOf { (it.end - it.start) } / 60.0

                        Card(colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(emp.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                            if (emp.isInternationalStudent) {
                                                Surface(color = AmberBg, border = BorderStroke(1.dp, AmberBorder), shape = RoundedCornerShape(4.dp)) {
                                                    Text("20H LOCK", modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp), fontSize = 9.sp, fontWeight = FontWeight.Bold, color = AmberBorder)
                                                }
                                            }
                                        }
                                        Text("${emp.jobCode} • ${emp.department} • Scheduled: ${"%.1f".format(totalHrs)}h", fontSize = 12.sp, color = MutedText)
                                    }
                                    TextButton(onClick = { editingSlot = null; prefillEmpId = emp.id; showAssignDialog = true }) {
                                        Text("+ Shift", color = CyanPrimary, fontWeight = FontWeight.Bold)
                                    }
                                }
                                empLeave.forEach { av ->
                                    val isRed = av.type == "UNAVAILABLE" || av.type == "HOLIDAY"
                                    Surface(
                                        color = if (isRed) RedUnavailBg else Color(0xFFF0FDF4),
                                        border = BorderStroke(1.dp, if (isRed) RedUnavailBorder else GreenShiftAccent),
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("${av.date}: ${av.type} (${clock(av.start)}–${clock(av.end)}) ${av.note}", modifier = Modifier.padding(8.dp), fontSize = 11.sp, color = if (isRed) RedUnavailBorder else Color(0xFF166534))
                                    }
                                }
                                empShifts.forEach { s ->
                                    Surface(
                                        modifier = Modifier.fillMaxWidth().clickable { editingSlot = s; prefillEmpId = emp.id; showAssignDialog = true },
                                        color = Color(0xFFF8FAFC),
                                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text("${s.date}  |  ${s.roleCode} ${clock(s.start)} – ${clock(s.end)}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                            Text(s.status, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (s.status == "PUBLISHED") GreenShiftAccent else AmberBorder)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    weekAvail.forEach { av ->
                        val name = vm.staff.find { it.id == av.employeeId }?.name ?: "Staff"
                        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                            Column(Modifier.padding(12.dp)) {
                                Text("$name • ${av.type}", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("${av.date} (${clock(av.start)} – ${clock(av.end)})", fontSize = 13.sp, color = MutedText)
                                if (av.note.isNotBlank()) Text(av.note, fontSize = 12.sp, color = SlateText)
                            }
                        }
                    }
                }
                2 -> {
                    Text("Shift Swap Requests", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    if (pendingSwaps.isEmpty()) Text("No pending swap requests.", fontSize = 13.sp, color = MutedText)
                    pendingSwaps.forEach { swap ->
                        val fromName = vm.staff.find { it.id == swap.fromEmployeeId }?.name ?: "Staff A"
                        val toName = vm.staff.find { it.id == swap.toEmployeeId }?.name ?: "Staff B"
                        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Swap: $fromName ⇄ $toName", fontWeight = FontWeight.Bold)
                                Text("${swap.shiftDate} • ${clock(swap.shiftStart)} – ${clock(swap.shiftEnd)}", fontSize = 13.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { vm.approveOrRejectSwap(swap, true) }, colors = ButtonDefaults.buttonColors(containerColor = GreenShiftAccent)) { Text("Approve Swap") }
                                    OutlinedButton(onClick = { vm.approveOrRejectSwap(swap, false) }) { Text("Decline") }
                                }
                            }
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    Text("Extra Shift Requests from Team", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    if (openExtraReqs.isEmpty()) Text("No extra shift requests right now.", fontSize = 13.sp, color = MutedText)
                    openExtraReqs.forEach { req ->
                        val name = vm.staff.find { it.id == req.employeeId }?.name ?: "Team Member"
                        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("$name wants an extra shift", fontWeight = FontWeight.Bold)
                                Text("Date: ${req.date} (${clock(req.preferredStart)} – ${clock(req.preferredEnd)})", fontSize = 13.sp)
                                if (req.note.isNotBlank()) Text("Note: ${req.note}", fontSize = 12.sp, color = MutedText)
                                Button(onClick = { vm.approveExtraShiftRequest(req) }, colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary)) { Text("Add & Publish Shift") }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(64.dp))
        }
    }

    if (showAssignDialog) {
        ShiftEditorDialog(vm = vm, existing = editingSlot, defaultEmpId = prefillEmpId, defaultDate = monday.toString(), onDismiss = { showAssignDialog = false })
    }
}

@Composable
private fun EmployeeDashboard(vm: RotaModel, user: Person, offset: Int, onOffset: (Int) -> Unit) {
    val tts = rememberTextToSpeech()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var swapTargetShift by remember { mutableStateOf<Slot?>(null) }
    var showExtraShiftDialog by remember { mutableStateOf(false) }
    var showLeaveDialog by remember { mutableStateOf(false) }

    val today = LocalDate.now()
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(offset.toLong())
    val sunday = monday.plusDays(6)

    val myShifts = vm.visibleShifts
        .filter { it.employeeId == user.id && it.date in monday.toString()..sunday.toString() }
        .sortedWith(compareBy({ it.date }, { it.start }))

    val myLeave = vm.availability.filter { it.employeeId == user.id }.sortedBy { it.date }

    Scaffold(
        containerColor = BgSurface,
        topBar = {
            Column(Modifier.background(CyanPrimary).statusBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("MY SCHEDULE (2-WEEK PUBLISHED ROTA)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("${user.name} • ${if (user.isInternationalStudent) "20h/wk Student Limit" else "237 Covent Garden"}", color = Color.White.copy(alpha = 0.9f), fontSize = 11.sp)
                    }
                    Row {
                        IconButton(onClick = {
                            val speech = if (myShifts.isEmpty()) {
                                "Hello ${user.name}, you have no published shifts scheduled for this week."
                            } else {
                                val listText = myShifts.joinToString(". ") { "${it.date} from ${clock(it.start)} to ${clock(it.end)}" }
                                "Hello ${user.name}, you have ${myShifts.size} shifts this week. $listText"
                            }
                            tts?.speak(speech, TextToSpeech.QUEUE_FLUSH, null, "rota_tts")
                        }) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Read Schedule Aloud", tint = Color.White)
                        }
                        IconButton(onClick = { vm.logout() }) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign out", tint = Color.White)
                        }
                    }
                }
                TabRow(
                    selectedTabIndex = tab,
                    containerColor = Color.White,
                    contentColor = CyanPrimary,
                    indicator = { TabRowDefaults.SecondaryIndicator(Modifier.tabIndicatorOffset(it[tab]), color = CyanPrimary) }
                ) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Published Shifts (${myShifts.size})") })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Availability & Holiday") })
                }
            }
        }
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (vm.cached || vm.availabilityCached) {
                Surface(color = AmberBg, border = BorderStroke(1.dp, AmberBorder), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Text("Offline Mode: Showing cached published schedule.", modifier = Modifier.padding(10.dp), color = Color(0xFF92400E), fontSize = 12.sp)
                }
            }
            if (vm.notice.isNotEmpty()) {
                Surface(color = Color(0xFFE0F2FE), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(vm.notice, modifier = Modifier.padding(10.dp), color = CyanDark, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = offset == 0, onClick = { onOffset(0) }, label = { Text("This Week") })
                FilterChip(selected = offset == 1, onClick = { onOffset(1) }, label = { Text("Next Week") })
                Spacer(Modifier.weight(1f))
                OutlinedButton(onClick = { showExtraShiftDialog = true }) { Text("+ Ask for Extra Shift", fontSize = 12.sp) }
            }

            if (tab == 0) {
                if (myShifts.isEmpty()) {
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("No published shifts for this week.", fontWeight = FontWeight.SemiBold)
                            Text("Only manager-published shifts up to 2 weeks ahead appear here.", fontSize = 12.sp, color = MutedText)
                        }
                    }
                } else {
                    myShifts.forEachIndexed { idx, s ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, if (idx == 0 && offset == 0) CyanPrimary else Color(0xFFE2E8F0))
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("• ${s.roleCode}  |  ${s.date}", color = GreenDot, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text("${"%.1f".format((s.end - s.start) / 60.0)}h", color = MutedText, fontSize = 12.sp)
                                }
                                Text("${clock(s.start)}  →  ${clock(s.end)}", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = SlateText)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("📍 237 - Covent Garden", fontSize = 12.sp, color = MutedText)
                                    TextButton(onClick = { swapTargetShift = s }) { Text("Swap Shift", color = CyanPrimary, fontWeight = FontWeight.Bold) }
                                }
                            }
                        }
                    }
                }
            } else {
                Button(onClick = { showLeaveDialog = true }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary)) {
                    Text("+ Set Availability / Unavailable / Holiday")
                }
                myLeave.forEach { av ->
                    val isRed = av.type == "UNAVAILABLE" || av.type == "HOLIDAY"
                    Card(
                        colors = CardDefaults.cardColors(containerColor = if (isRed) RedUnavailBg else Color.White),
                        border = BorderStroke(1.dp, if (isRed) RedUnavailBorder else Color(0xFFE2E8F0))
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text("${av.date} • ${av.type}", fontWeight = FontWeight.Bold, color = if (isRed) RedUnavailBorder else SlateText)
                            Text("${clock(av.start)} – ${clock(av.end)} ${av.note}", fontSize = 12.sp, color = MutedText)
                        }
                    }
                }
            }
        }
    }

    swapTargetShift?.let { shift ->
        var selectedPeer by remember { mutableStateOf("") }
        var dropdownOpen by remember { mutableStateOf(false) }
        val peers = vm.staff.filter { it.role == "employee" && it.id != user.id }

        AlertDialog(
            onDismissRequest = { swapTargetShift = null },
            title = { Text("Request Shift Swap") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Shift: ${shift.date} (${clock(shift.start)} – ${clock(shift.end)})")
                    Text("Requires manager approval before taking effect.", fontSize = 12.sp, color = MutedText)
                    Box {
                        OutlinedButton(onClick = { dropdownOpen = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(peers.find { it.id == selectedPeer }?.name ?: "Select Teammate")
                        }
                        DropdownMenu(dropdownOpen, { dropdownOpen = false }) {
                            peers.forEach { peer ->
                                DropdownMenuItem(text = { Text(peer.name) }, onClick = { selectedPeer = peer.id; dropdownOpen = false })
                            }
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { vm.submitSwapRequest(shift, selectedPeer); swapTargetShift = null }) { Text("Send to Manager") } },
            dismissButton = { TextButton(onClick = { swapTargetShift = null }) { Text("Cancel") } }
        )
    }

    if (showExtraShiftDialog) {
        var reqDate by remember { mutableStateOf(monday.plusDays(2).toString()) }
        var reqStart by remember { mutableStateOf("12:00") }
        var reqEnd by remember { mutableStateOf("20:00") }
        var reqNote by remember { mutableStateOf("Available to cover extra FOH shift") }

        AlertDialog(
            onDismissRequest = { showExtraShiftDialog = false },
            title = { Text("Ask Manager for Extra Shift") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(reqDate, { reqDate = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(reqStart, { reqStart = it }, Modifier.weight(1f), label = { Text("Start") }, singleLine = true)
                        OutlinedTextField(reqEnd, { reqEnd = it }, Modifier.weight(1f), label = { Text("End") }, singleLine = true)
                    }
                    OutlinedTextField(reqNote, { reqNote = it }, label = { Text("Note to manager") })
                }
            },
            confirmButton = { Button(onClick = { vm.submitExtraShiftRequest(reqDate, reqStart, reqEnd, reqNote); showExtraShiftDialog = false }) { Text("Submit Request") } },
            dismissButton = { TextButton(onClick = { showExtraShiftDialog = false }) { Text("Cancel") } }
        )
    }

    if (showLeaveDialog) {
        var date by remember { mutableStateOf(monday.plusDays(4).toString()) }
        var start by remember { mutableStateOf("16:00") }
        var end by remember { mutableStateOf("22:00") }
        var type by remember { mutableStateOf("AVAILABLE") }
        var note by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            title = { Text("Set Availability / Holiday") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("AVAILABLE", "UNAVAILABLE", "HOLIDAY").forEach { t ->
                            FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t, fontSize = 11.sp) })
                        }
                    }
                    OutlinedTextField(date, { date = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
                    if (type == "AVAILABLE") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(start, { start = it }, Modifier.weight(1f), label = { Text("Start") })
                            OutlinedTextField(end, { end = it }, Modifier.weight(1f), label = { Text("End") })
                        }
                    }
                    OutlinedTextField(note, { note = it }, label = { Text("Comment to manager...") })
                }
            },
            confirmButton = { Button(onClick = { if (vm.saveSlot(false, null, user.id, date, start, end, type, note)) showLeaveDialog = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { showLeaveDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ShiftEditorDialog(vm: RotaModel, existing: Slot?, defaultEmpId: String, defaultDate: String, onDismiss: () -> Unit) {
    var empId by remember { mutableStateOf(existing?.employeeId ?: defaultEmpId) }
    var date by remember { mutableStateOf(existing?.date ?: defaultDate) }
    var start by remember { mutableStateOf(existing?.let { clock(it.start) } ?: "12:00") }
    var end by remember { mutableStateOf(existing?.let { clock(it.end) } ?: "20:00") }
    var open by remember { mutableStateOf(false) }

    val selectedEmp = vm.staff.find { it.id == empId }
    val currentMins = if (empId.isNotBlank()) vm.weeklyMinutesFor(empId, date, existing?.id) else 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Assign Shift" else "Edit Shift") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text(selectedEmp?.name ?: "Select Team Member") }
                    DropdownMenu(open, { open = false }) {
                        vm.staff.forEach { p ->
                            DropdownMenuItem(
                                text = { Text("${p.name} ${if (p.isInternationalStudent) "[20h Student]" else ""}") },
                                onClick = { empId = p.id; open = false }
                            )
                        }
                    }
                }
                if (selectedEmp?.isInternationalStudent == true) {
                    Text("Student Lock Active: ${"%.1f".format(currentMins / 60.0)}h / 20.0h used this week.", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AmberBorder)
                }
                OutlinedTextField(date, { date = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(start, { start = it }, Modifier.weight(1f), label = { Text("Start") })
                    OutlinedTextField(end, { end = it }, Modifier.weight(1f), label = { Text("End") })
                }
            }
        },
        confirmButton = { Button(onClick = { if (vm.saveSlot(true, existing?.id, empId, date, start, end)) onDismiss() }) { Text("Save Shift") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun WeekBar(monday: LocalDate, onPrev: () -> Unit, onNext: () -> Unit) {
    val fmt = DateTimeFormatter.ofPattern("d MMM yyyy")
    Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrev) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous") }
            Text("${monday.format(fmt)} – ${monday.plusDays(6).format(fmt)}", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            IconButton(onClick = onNext) { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next") }
        }
    }
}
