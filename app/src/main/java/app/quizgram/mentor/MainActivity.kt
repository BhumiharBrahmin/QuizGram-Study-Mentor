package app.quizgram.mentor

import android.app.DatePickerDialog
import android.content.ContentValues
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val bundle = StudyRepository.loadBundle(this)
        setContent {
            StudyMentorApp(bundle)
        }
    }
}

private enum class MentorTab(val label: String, val icon: ImageVector) {
    HOME("आज", Icons.Rounded.Home),
    PLAN("113 दिन", Icons.Rounded.CalendarMonth),
    BOOKS("किताबें", Icons.Rounded.MenuBook),
    MOCKS("मॉक/गलती", Icons.Rounded.TrackChanges),
    FOCUS("टाइमर", Icons.Rounded.Timer)
}

private fun monthLabel(key: String): String = when (key) {
    "jan" -> "जनवरी 2027"
    "feb" -> "फ़रवरी 2027"
    "mar" -> "मार्च 2027"
    "apr" -> "अप्रैल 2027"
    else -> key
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyMentorApp(bundle: PlanBundle) {
    val context = LocalContext.current
    val initialJson = remember { StudyRepository.loadState(context) }

    var darkTheme by remember { mutableStateOf(initialJson.optBoolean("darkTheme", false)) }
    var studentName by remember { mutableStateOf(initialJson.optString("studentName", "केशव")) }
    var examDateIso by remember { mutableStateOf(initialJson.optString("examDateIso", "2027-04-24")) }
    var activeTab by remember { mutableStateOf(MentorTab.HOME) }

    var doneTasks by remember { mutableStateOf(StudyRepository.parseStringSet(initialJson.optJSONArray("doneTasks"))) }
    var doneSlots by remember { mutableStateOf(StudyRepository.parseStringSet(initialJson.optJSONArray("doneSlots"))) }
    var dayNotes by remember { mutableStateOf(StudyRepository.parseStringMap(initialJson.optJSONObject("dayNotes"))) }
    var shiftedDates by remember { mutableStateOf(StudyRepository.parseStringMap(initialJson.optJSONObject("shiftedDates"))) }
    var customSchedules by remember { mutableStateOf(StudyRepository.parseCustomSchedules(initialJson.optJSONObject("customSchedules"))) }
    var mocks by remember { mutableStateOf(StudyRepository.parseMocks(initialJson.optJSONArray("mocks"))) }
    var mistakes by remember { mutableStateOf(StudyRepository.parseMistakes(initialJson.optJSONArray("mistakes"))) }
    var studyMinutes by remember { mutableStateOf(StudyRepository.parseIntMap(initialJson.optJSONObject("studyMinutes"))) }
    var streakDays by remember { mutableIntStateOf(initialJson.optInt("streakDays", 0)) }
    var lastStudyDate by remember { mutableStateOf(initialJson.optString("lastStudyDate", "")) }

    var selectedDate by remember {
        val saved = initialJson.optString("selectedDate", "")
        val fallback = bundle.plan.firstOrNull { it.date == StudyRepository.todayIso() }?.date
            ?: bundle.plan.first().date
        mutableStateOf(if (bundle.plan.any { it.date == saved }) saved else fallback)
    }

    // Pomodoro Timer State
    var timerTotalSec by remember { mutableIntStateOf(25 * 60) }
    var timerRemainingSec by remember { mutableIntStateOf(25 * 60) }
    var timerRunning by remember { mutableStateOf(false) }

    // Live Exam Countdown ticker
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            nowMs = System.currentTimeMillis()
        }
    }

    fun buildStateJson(): JSONObject = JSONObject().apply {
        put("darkTheme", darkTheme)
        put("studentName", studentName)
        put("examDateIso", examDateIso)
        put("selectedDate", selectedDate)
        put("streakDays", streakDays)
        put("lastStudyDate", lastStudyDate)
        put("doneTasks", JSONArray(doneTasks.toList()))
        put("doneSlots", JSONArray(doneSlots.toList()))
        put("dayNotes", JSONObject(dayNotes))
        put("shiftedDates", JSONObject(shiftedDates))
        put("studyMinutes", JSONObject(studyMinutes))
        put("mocks", JSONArray().apply {
            mocks.forEach { m ->
                put(JSONObject().apply {
                    put("id", m.id); put("date", m.date); put("name", m.name)
                    put("type", m.type); put("score", m.score); put("max", m.max)
                })
            }
        })
        put("mistakes", JSONArray().apply {
            mistakes.forEach { x ->
                put(JSONObject().apply {
                    put("id", x.id); put("subject", x.subject)
                    put("question", x.question); put("answer", x.answer); put("revised", x.revised)
                })
            }
        })
        put("customSchedules", JSONObject().apply {
            customSchedules.forEach { (m, list) ->
                put(m, JSONArray().apply {
                    list.forEach { sl ->
                        put(JSONObject().apply {
                            put("id", sl.id); put("time", sl.time)
                            put("title", sl.title); put("detail", sl.detail); put("mins", sl.mins)
                        })
                    }
                })
            }
        })
    }

    fun persist() {
        StudyRepository.saveState(context, buildStateJson())
    }

    fun markActivity() {
        val today = StudyRepository.todayIso()
        if (lastStudyDate != today) {
            val yest = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                .format(Date(System.currentTimeMillis() - 86_400_000L))
            streakDays = if (lastStudyDate == yest) streakDays + 1 else 1
            lastStudyDate = today
        }
    }

    LaunchedEffect(timerRunning) {
        while (timerRunning && timerRemainingSec > 0) {
            delay(1000L)
            timerRemainingSec -= 1
            if (timerRemainingSec <= 0) {
                timerRunning = false
                val added = (timerTotalSec / 60).coerceAtLeast(1)
                val today = StudyRepository.todayIso()
                studyMinutes = studyMinutes.toMutableMap().apply {
                    put(today, (get(today) ?: 0) + added)
                }
                markActivity()
                persist()
                try {
                    ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
                        .startTone(ToneGenerator.TONE_PROP_ACK, 300)
                } catch (_: Throwable) {
                }
                Toast.makeText(context, "शाबाश $studentName! $added मिनट का फ़ोकस पूरा!", Toast.LENGTH_LONG).show()
            }
        }
    }

    val countdownText = remember(nowMs, examDateIso) {
        try {
            val target = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(examDateIso)?.time ?: 0L
            val diff = (target + 9L * 3600L * 1000L) - nowMs
            if (diff <= 0L) "परीक्षा का दिन"
            else {
                val s = diff / 1000L
                val d = s / 86400L
                val h = (s % 86400L) / 3600L
                val m = (s % 3600L) / 60L
                val sec = s % 60L
                String.format(Locale.US, "%dd %02d:%02d:%02d", d, h, m, sec)
            }
        } catch (_: Throwable) {
            "24 अप्रैल 2027"
        }
    }

    fun isDone(date: String, part: String) = doneTasks.contains("$date:$part")
    fun dayDoneCount(date: String) =
        (if (isDone(date, "h")) 1 else 0) +
            (if (isDone(date, "p")) 1 else 0) +
            (if (isDone(date, "g")) 1 else 0)

    fun toggleTask(date: String, part: String) {
        val key = "$date:$part"
        doneTasks = doneTasks.toMutableSet().apply {
            if (contains(key)) remove(key)
            else {
                add(key)
                markActivity()
            }
        }
        if (dayDoneCount(date) == 3) {
            val label = bundle.plan.firstOrNull { it.date == date }?.label ?: date
            Toast.makeText(context, "शाबाश $studentName! $label पूरा!", Toast.LENGTH_SHORT).show()
        }
        persist()
    }

    fun toggleSlot(date: String, slotId: String) {
        val key = "$date:$slotId"
        doneSlots = doneSlots.toMutableSet().apply {
            if (contains(key)) remove(key)
            else {
                add(key)
                markActivity()
            }
        }
        persist()
    }

    fun scheduleFor(month: String): List<ScheduleSlot> =
        customSchedules[month] ?: bundle.defaultSchedules[month] ?: emptyList()

    val isTablet = LocalConfiguration.current.screenWidthDp >= 600

    StudyMentorTheme(darkTheme = darkTheme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Brush.linearGradient(listOf(DeepNavy, RoyalBlue, SkyTeal))),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Q", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    "Study Mentor",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "BPSC TRE 4.0 · $countdownText",
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    },
                    actions = {
                        if (timerRunning) {
                            val mm = timerRemainingSec / 60
                            val ss = timerRemainingSec % 60
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Emerald.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .clickable { activeTab = MentorTab.FOCUS }
                            ) {
                                Text(
                                    String.format(Locale.US, "%02d:%02d", mm, ss),
                                    color = Emerald,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                        IconButton(onClick = { darkTheme = !darkTheme; persist() }) {
                            Icon(
                                if (darkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = "Theme"
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!isTablet) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        MentorTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label, fontSize = 10.5.sp, maxLines = 1) }
                            )
                        }
                    }
                }
            }
        ) { padding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(MaterialTheme.colorScheme.background)
            ) {
                if (isTablet) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        Spacer(Modifier.height(10.dp))
                        MentorTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label, fontSize = 11.sp) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (activeTab) {
                        MentorTab.HOME -> HomeScreen(
                            bundle = bundle,
                            studentName = studentName,
                            selectedDate = selectedDate,
                            doneTasks = doneTasks,
                            doneSlots = doneSlots,
                            dayNotes = dayNotes,
                            shiftedDates = shiftedDates,
                            studyMinutes = studyMinutes,
                            streakDays = streakDays,
                            mocksCount = bundle.plan.count { it.isMock },
                            mocksDone = bundle.plan.count { it.isMock && isDone(it.date, "g") },
                            mistakesCount = mistakes.size,
                            schedule = scheduleFor(bundle.plan.first { it.date == selectedDate }.month),
                            isTablet = isTablet,
                            onSelectDate = { selectedDate = it; persist() },
                            onToggleTask = ::toggleTask,
                            onToggleSlot = ::toggleSlot,
                            onSaveNote = { dt, note ->
                                dayNotes = dayNotes.toMutableMap().apply { put(dt, note) }
                                persist()
                            },
                            onShiftDay = { dt, reason ->
                                shiftedDates = shiftedDates.toMutableMap().apply { put(dt, reason) }
                                val idx = bundle.plan.indexOfFirst { it.date == dt }
                                if (idx >= 0 && idx + 1 < bundle.plan.size) selectedDate = bundle.plan[idx + 1].date
                                persist()
                                Toast.makeText(context, "शिफ्ट हो गया — कल मिलकर कवर करेंगे", Toast.LENGTH_SHORT).show()
                            },
                            onClearShift = { dt ->
                                shiftedDates = shiftedDates.toMutableMap().apply { remove(dt) }
                                persist()
                            },
                            onOpenFocus = { activeTab = MentorTab.FOCUS }
                        )

                        MentorTab.PLAN -> PlanScreen(
                            plan = bundle.plan,
                            selectedDate = selectedDate,
                            doneTasks = doneTasks,
                            shiftedDates = shiftedDates,
                            onToggleTask = ::toggleTask,
                            onOpenDay = { dt -> selectedDate = dt; activeTab = MentorTab.HOME; persist() }
                        )

                        MentorTab.BOOKS -> BooksScreen()

                        MentorTab.MOCKS -> MocksScreen(
                            mocks = mocks,
                            mistakes = mistakes,
                            onAddMock = { mocks = mocks + it; persist() },
                            onDeleteMock = { id -> mocks = mocks.filterNot { it.id == id }; persist() },
                            onAddMistake = { mistakes = mistakes + it; persist() },
                            onToggleMistake = { id ->
                                mistakes = mistakes.map { if (it.id == id) it.copy(revised = !it.revised) else it }
                                persist()
                            },
                            onDeleteMistake = { id -> mistakes = mistakes.filterNot { it.id == id }; persist() }
                        )

                        MentorTab.FOCUS -> FocusSettingsScreen(
                            studentName = studentName,
                            examDateIso = examDateIso,
                            currentMonth = bundle.plan.first { it.date == selectedDate }.month,
                            schedule = scheduleFor(bundle.plan.first { it.date == selectedDate }.month),
                            timerTotalSec = timerTotalSec,
                            timerRemainingSec = timerRemainingSec,
                            timerRunning = timerRunning,
                            onSetTimer = { mins -> timerRunning = false; timerTotalSec = mins * 60; timerRemainingSec = mins * 60 },
                            onToggleTimer = { timerRunning = !timerRunning },
                            onResetTimer = { timerRunning = false; timerRemainingSec = timerTotalSec },
                            onSaveName = { studentName = it.ifBlank { "केशव" }; persist() },
                            onPickExamDate = {
                                val cal = Calendar.getInstance()
                                try {
                                    SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(examDateIso)?.let { cal.time = it }
                                } catch (_: Throwable) {
                                }
                                DatePickerDialog(
                                    context,
                                    { _, y, m, d ->
                                        examDateIso = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
                                        persist()
                                    },
                                    cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)
                                ).show()
                            },
                            onUpdateSchedule = { m, list ->
                                customSchedules = customSchedules.toMutableMap().apply { put(m, list) }
                                persist()
                            },
                            onResetSchedule = { m ->
                                customSchedules = customSchedules.toMutableMap().apply { remove(m) }
                                persist()
                            },
                            onExportBackup = {
                                try {
                                    val json = buildStateJson().toString(2)
                                    val name = "StudyMentor_Backup_${StudyRepository.todayIso()}.json"
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                        val cv = ContentValues().apply {
                                            put(MediaStore.Downloads.DISPLAY_NAME, name)
                                            put(MediaStore.Downloads.MIME_TYPE, "application/json")
                                            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                                        }
                                        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)
                                        if (uri != null) {
                                            context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                                            Toast.makeText(context, "Saved: Downloads/$name", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                } catch (t: Throwable) {
                                    Toast.makeText(context, "Backup error: ${t.message}", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onResetAll = {
                                StudyRepository.clearAll(context)
                                doneTasks = emptySet(); doneSlots = emptySet()
                                dayNotes = emptyMap(); shiftedDates = emptyMap()
                                customSchedules = emptyMap(); mocks = emptyList()
                                mistakes = emptyList(); studyMinutes = emptyMap()
                                streakDays = 0; lastStudyDate = ""
                                Toast.makeText(context, "सारा डेटा रीसेट हो गया", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(
    bundle: PlanBundle,
    studentName: String,
    selectedDate: String,
    doneTasks: Set<String>,
    doneSlots: Set<String>,
    dayNotes: Map<String, String>,
    shiftedDates: Map<String, String>,
    studyMinutes: Map<String, Int>,
    streakDays: Int,
    mocksCount: Int,
    mocksDone: Int,
    mistakesCount: Int,
    schedule: List<ScheduleSlot>,
    isTablet: Boolean,
    onSelectDate: (String) -> Unit,
    onToggleTask: (String, String) -> Unit,
    onToggleSlot: (String, String) -> Unit,
    onSaveNote: (String, String) -> Unit,
    onShiftDay: (String, String) -> Unit,
    onClearShift: (String) -> Unit,
    onOpenFocus: () -> Unit
) {
    val dayIndex = bundle.plan.indexOfFirst { it.date == selectedDate }.coerceAtLeast(0)
    val day = bundle.plan[dayIndex]
    val hDoneTotal = bundle.plan.count { doneTasks.contains("${it.date}:h") }
    val pDoneTotal = bundle.plan.count { doneTasks.contains("${it.date}:p") }
    val gDoneTotal = bundle.plan.count { doneTasks.contains("${it.date}:g") }
    val totalDays = bundle.plan.size
    val overallPct = (((hDoneTotal + pDoneTotal + gDoneTotal) * 100f) / (totalDays * 3)).toInt()
    val daysCompleted = bundle.plan.count {
        doneTasks.contains("${it.date}:h") && doneTasks.contains("${it.date}:p") && doneTasks.contains("${it.date}:g")
    }
    val todayDayDone = (if (doneTasks.contains("${day.date}:h")) 1 else 0) +
        (if (doneTasks.contains("${day.date}:p")) 1 else 0) +
        (if (doneTasks.contains("${day.date}:g")) 1 else 0)
    val quote = bundle.quotes[Calendar.getInstance().get(Calendar.DAY_OF_YEAR) % bundle.quotes.size]
    val todayFocus = studyMinutes[StudyRepository.todayIso()] ?: 0

    var showShiftDialog by remember { mutableStateOf(false) }
    var noteDraft by remember(selectedDate) { mutableStateOf(dayNotes[selectedDate] ?: "") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Mentor Hero Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(DeepNavy, Color(0xFF1D4ED8), Color(0xFF0D9488))))
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "अभिभावक संदेश · ${monthLabel(day.month)}",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        when (todayDayDone) {
                            3 -> "शाबाश $studentName! आज के सभी लक्ष्य पूरे"
                            1, 2 -> "बढ़िया रफ़्तार $studentName ($todayDayDone/3 पूरा)"
                            else -> "नमस्ते $studentName, आज का कदम तैयार है"
                        },
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        when (todayDayDone) {
                            3 -> "आज आपने पूरा लक्ष्य निभाया। अब हल्का रिकॉल कीजिए और समय पर आराम कीजिए।"
                            else -> quote
                        },
                        color = Color.White.copy(alpha = 0.94f),
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HeroChip("स्ट्रीक: $streakDays दिन")
                        HeroChip("प्रगति: $overallPct% ($daysCompleted/$totalDays)")
                        HeroChip("आज फ़ोकस: ${todayFocus}m")
                        HeroChip("मॉक: $mocksDone/$mocksCount")
                    }
                }
            }
        }

        // Compact stats grid
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCard("इतिहास", "$hDoneTotal/$totalDays", AmberAccent, Modifier.weight(1f))
                StatCard("पॉलिटी", "$pDoneTotal/$totalDays", VioletAccent, Modifier.weight(1f))
                StatCard("GS/टेस्ट", "$gDoneTotal/$totalDays", RoyalBlue, Modifier.weight(1f))
                StatCard("गलतियाँ", "$mistakesCount", Emerald, Modifier.weight(1f))
            }
        }

        // Today's Chapters Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${day.label} · ${day.phase}", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            Text(
                                day.sources.joinToString("  ·  "),
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row {
                            IconButton(
                                onClick = { if (dayIndex > 0) onSelectDate(bundle.plan[dayIndex - 1].date) },
                                enabled = dayIndex > 0
                            ) { Icon(Icons.Rounded.ChevronLeft, null) }
                            IconButton(
                                onClick = { if (dayIndex + 1 < bundle.plan.size) onSelectDate(bundle.plan[dayIndex + 1].date) },
                                enabled = dayIndex + 1 < bundle.plan.size
                            ) { Icon(Icons.Rounded.ChevronRight, null) }
                        }
                    }

                    TaskCheckRow("इतिहास (40 अंक)", day.history, AmberAccent, doneTasks.contains("${day.date}:h")) {
                        onToggleTask(day.date, "h")
                    }
                    TaskCheckRow("राजनीति विज्ञान (40 अंक)", day.polity, VioletAccent, doneTasks.contains("${day.date}:p")) {
                        onToggleTask(day.date, "p")
                    }
                    TaskCheckRow(
                        if (day.isMock) "मॉक / टेस्ट टारगेट" else "GS / बिहार / भाषा (40 अंक)",
                        day.gs,
                        if (day.isMock) RoseDanger else RoyalBlue,
                        doneTasks.contains("${day.date}:g")
                    ) { onToggleTask(day.date, "g") }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { showShiftDialog = true }) {
                            Icon(Icons.Rounded.EventRepeat, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("व्यस्त हूँ / शिफ्ट", fontSize = 12.sp)
                        }
                        Button(onClick = onOpenFocus) {
                            Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("फ़ोकस टाइमर", fontSize = 12.sp)
                        }
                    }

                    OutlinedTextField(
                        value = noteDraft,
                        onValueChange = { noteDraft = it },
                        label = { Text("इस दिन का व्यक्तिगत नोट") },
                        placeholder = { Text("कठिन तथ्य या रिविज़न पॉइंट लिखें...") },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 3
                    )
                    TextButton(
                        onClick = { onSaveNote(day.date, noteDraft) },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("नोट सेव करें")
                    }
                }
            }
        }

        // Daily Timetable Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("दैनिक समय-सारणी (${monthLabel(day.month)})", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                        TextButton(onClick = onOpenFocus) { Text("बदलें") }
                    }
                    schedule.forEach { slot ->
                        val checked = doneSlots.contains("${day.date}:${slot.id}")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (checked) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                )
                                .clickable { onToggleSlot(day.date, slot.id) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = checked, onCheckedChange = { onToggleSlot(day.date, slot.id) })
                            Column(modifier = Modifier.weight(1f)) {
                                Text(slot.time, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text(slot.title, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                if (slot.detail.isNotBlank()) {
                                    Text(slot.detail, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (shiftedDates.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = AmberAccent.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("शिफ्ट किए गए दिन (${shiftedDates.size})", fontWeight = FontWeight.Bold, color = AmberAccent)
                        shiftedDates.forEach { (dt, reason) ->
                            val lbl = bundle.plan.firstOrNull { it.date == dt }?.label ?: dt
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("$lbl — $reason", fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                                TextButton(onClick = { onSelectDate(dt) }) { Text("खोलें") }
                                TextButton(onClick = { onClearShift(dt) }) { Text("हटाएँ") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showShiftDialog) {
        var reason by remember { mutableStateOf(shiftedDates[day.date] ?: "") }
        AlertDialog(
            onDismissRequest = { showShiftDialog = false },
            title = { Text("व्यस्त हैं? प्लान एडजस्ट करें") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("कोई चिंता नहीं! ${day.label} को शिफ्ट चिह्नित कर दें — हम आगे इसे आराम से कवर कर लेंगे।", fontSize = 13.sp)
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("कारण (वैकल्पिक)") },
                        placeholder = { Text("परिवार का काम / यात्रा / तबियत") }
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onShiftDay(day.date, reason.ifBlank { "व्यस्त दिन — बाद में कवर करें" })
                    showShiftDialog = false
                }) { Text("शिफ्ट करें") }
            },
            dismissButton = {
                TextButton(onClick = { showShiftDialog = false }) { Text("रद्द") }
            }
        )
    }
}

@Composable
private fun HeroChip(text: String) {
    Surface(shape = RoundedCornerShape(999.dp), color = Color.White.copy(alpha = 0.18f)) {
        Text(
            text,
            color = Color.White,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun StatCard(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = accent)
            Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun TaskCheckRow(
    tag: String,
    text: String,
    color: Color,
    checked: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (checked) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            )
            .clickable { onClick() }
            .padding(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Checkbox(checked = checked, onCheckedChange = { onClick() })
        Column(modifier = Modifier.weight(1f).padding(top = 6.dp)) {
            Surface(shape = RoundedCornerShape(6.dp), color = color.copy(alpha = 0.14f)) {
                Text(
                    tag,
                    color = color,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text,
                fontSize = 13.sp,
                textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None,
                color = if (checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun PlanScreen(
    plan: List<StudyDay>,
    selectedDate: String,
    doneTasks: Set<String>,
    shiftedDates: Map<String, String>,
    onToggleTask: (String, String) -> Unit,
    onOpenDay: (String) -> Unit
) {
    var monthFilter by remember { mutableStateOf("all") }
    var search by remember { mutableStateOf("") }
    var onlyMocks by remember { mutableStateOf(false) }

    val filtered = remember(plan, monthFilter, search, onlyMocks) {
        val q = search.trim().lowercase()
        plan.filter { d ->
            (monthFilter == "all" || d.month == monthFilter) &&
                (!onlyMocks || d.isMock) &&
                (q.isEmpty() || "${d.label} ${d.phase} ${d.history} ${d.polity} ${d.gs} ${d.sources.joinToString(" ")}".lowercase().contains(q))
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("अध्याय या किताब खोजें (जैसे 1857, मौलिक अधिकार)") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("all" to "सभी (113)", "jan" to "जनवरी", "feb" to "फ़रवरी", "mar" to "मार्च", "apr" to "अप्रैल").forEach { (k, lbl) ->
                FilterChip(selected = monthFilter == k, onClick = { monthFilter = k }, label = { Text(lbl) })
            }
            FilterChip(selected = onlyMocks, onClick = { onlyMocks = !onlyMocks }, label = { Text("मॉक टेस्ट") })
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
            items(filtered, key = { it.date }) { d ->
                val cnt = (if (doneTasks.contains("${d.date}:h")) 1 else 0) +
                    (if (doneTasks.contains("${d.date}:p")) 1 else 0) +
                    (if (doneTasks.contains("${d.date}:g")) 1 else 0)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            if (d.date == selectedDate) 2.dp else 1.dp,
                            if (d.date == selectedDate) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            RoundedCornerShape(16.dp)
                        )
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    d.label + (if (d.isMock) "  ·  मॉक" else "") + (if (shiftedDates.containsKey(d.date)) "  ·  शिफ्ट" else ""),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.5.sp
                                )
                                Text(d.phase, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { onOpenDay(d.date) }) { Text("$cnt/3  खोलें") }
                        }
                        TaskCheckRow("इतिहास", d.history, AmberAccent, doneTasks.contains("${d.date}:h")) { onToggleTask(d.date, "h") }
                        TaskCheckRow("पॉलिटी", d.polity, VioletAccent, doneTasks.contains("${d.date}:p")) { onToggleTask(d.date, "p") }
                        TaskCheckRow("GS/अभ्यास", d.gs, if (d.isMock) RoseDanger else RoyalBlue, doneTasks.contains("${d.date}:g")) { onToggleTask(d.date, "g") }
                    }
                }
            }
        }
    }
}

@Composable
private fun BooksScreen() {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        InfoSectionCard(
            title = "सीमित व प्रमाणित पुस्तक सूची (लक्ष्य: 100+ / 120)",
            items = listOf(
                "Part I: भाषा (30 अंक · लक्ष्य 15+)" to "सामान्य हिंदी व्याकरण + बेसिक इंग्लिश कॉम्प्रिहेंशन (सप्ताह में 1 दिन)",
                "Part II: सामान्य अध्ययन (40 अंक · लक्ष्य 30–32)" to "बिहार SCERT विज्ञान (9–10), क्राउन / इम्तियाज़ अहमद बिहार स्पेशल, बेसिक मैथ्स/रीजनिंग",
                "Part III: इतिहास (40 अंक · लक्ष्य 35+)" to "बिहार SCERT व NCERT 9–10 (एवं 11–12 सार) + स्पेक्ट्रम आधुनिक भारत + घटना चक्र",
                "Part III: राजनीति विज्ञान (40 अंक · लक्ष्य 35+)" to "बिहार SCERT व NCERT 9–10 (एवं 11–12) + एम. लक्ष्मीकांत"
            ),
            accent = RoyalBlue
        )
        InfoSectionCard(
            title = "BPSC 5-ऑप्शन (D) व (E) से बचने के अचूक नियम",
            items = listOf(
                "1. स्टेटमेंट तोड़कर पढ़ें" to "'नहीं है', 'केवल', 'अधिकांश' पर गोला बनाएं — एक शब्द उत्तर को (E) में बदल देता है।",
                "2. चारों कथन अलग जांचें" to "अक्सर 2 सही कथन देकर (D) 'उपर्युक्त में से एक से अधिक' बनाया जाता है।",
                "3. नेगेटिव मार्किंग अनुशासन" to "जब दो ऑप्शन कट चुके हों तभी रिस्क लें; अंधेरे में तुक्का मत मारें।"
            ),
            accent = AmberAccent
        )
        InfoSectionCard(
            title = "परीक्षा हॉल (24 अप्रैल) की 3-राउंड रणनीति",
            items = listOf(
                "राउंड 1 (पहले 45 मिनट)" to "जो 100% पक्के आते हैं उन्हें तुरंत हल और OMR में गोला करें।",
                "राउंड 2 (अगले 45 मिनट)" to "जहाँ 2 ऑप्शन कट चुके हैं — दो बार पढ़कर (D/E जांचकर) निर्णय लें।",
                "राउंड 3 (अंतिम 30 मिनट)" to "छूटे प्रश्नों की जांच और अनावश्यक तुक्कों से बचाव।"
            ),
            accent = Emerald
        )
        InfoSectionCard(
            title = "3-रंग हाईलाइटिंग व अप्रैल गोल्डन रूल",
            items = listOf(
                "पीला रंग" to "मुख्य कॉन्सेप्ट और समझ।",
                "हरा रंग" to "तिथियां, अनुच्छेद, संशोधन और संधियां।",
                "गुलाबी / लाल रंग" to "वे तथ्य जिन्हें आप बार-बार भूलते हैं।",
                "अप्रैल गोल्डन रूल" to "1 अप्रैल के बाद कोई नई किताब, नया वीडियो या नया PDF नहीं — केवल अपने नोट्स व मिस्टेक नोटबुक।"
            ),
            accent = VioletAccent
        )
    }
}

@Composable
private fun InfoSectionCard(title: String, items: List<Pair<String, String>>, accent: Color) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = accent)
            items.forEach { (head, body) ->
                Column {
                    Text(head, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                    Text(body, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            }
        }
    }
}

@Composable
private fun MocksScreen(
    mocks: List<MockEntry>,
    mistakes: List<MistakeEntry>,
    onAddMock: (MockEntry) -> Unit,
    onDeleteMock: (String) -> Unit,
    onAddMistake: (MistakeEntry) -> Unit,
    onToggleMistake: (String) -> Unit,
    onDeleteMistake: (String) -> Unit
) {
    var showMockDlg by remember { mutableStateOf(false) }
    var showMistakeDlg by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("मॉक स्कोर ग्राफ", fontWeight = FontWeight.ExtraBold, fontSize = 15.5.sp)
                            Text("लक्ष्य: 95–102+ (मार्च) → 105+ (अप्रैल)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(onClick = { showMockDlg = true }) { Text("+ स्कोर") }
                    }
                    if (mocks.isEmpty()) {
                        Text("अभी कोई मॉक स्कोर दर्ज नहीं है। पहला स्कोर जोड़ते ही ग्राफ बन जाएगा।", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        val lineColor = MaterialTheme.colorScheme.primary
                        Canvas(modifier = Modifier.fillMaxWidth().height(150.dp)) {
                            val pad = 28f
                            val w = size.width
                            val h = size.height
                            val targetY = h - pad - (100f / 120f) * (h - pad * 2)
                            drawLine(
                                color = Emerald,
                                start = Offset(pad, targetY),
                                end = Offset(w - pad, targetY),
                                strokeWidth = 3f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                            )
                            val pts = mocks.takeLast(13)
                            val path = Path()
                            pts.forEachIndexed { idx, m ->
                                val x = if (pts.size == 1) w / 2f else pad + (idx.toFloat() / (pts.size - 1)) * (w - pad * 2)
                                val y = h - pad - ((m.score.toFloat() / 120f).coerceIn(0f, 1f)) * (h - pad * 2)
                                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                drawCircle(lineColor, radius = 9f, center = Offset(x, y))
                            }
                            if (pts.size > 1) {
                                drawPath(path, color = lineColor, style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                            }
                        }
                        mocks.reversed().forEach { m ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("${m.score}/${m.max.toInt()}", fontWeight = FontWeight.ExtraBold, color = Emerald, modifier = Modifier.width(74.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(m.name, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                    Text("${m.date} · ${m.type}", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { onDeleteMock(m.id) }) { Icon(Icons.Rounded.DeleteOutline, null) }
                            }
                        }
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("वन-लाइनर मिस्टेक नोटबुक (${mistakes.size})", fontWeight = FontWeight.ExtraBold, fontSize = 15.5.sp)
                            Text("अप्रैल में यही आपको +10–12 अंक दिलाएगी", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(onClick = { showMistakeDlg = true }) { Text("+ गलती") }
                    }
                    if (mistakes.isEmpty()) {
                        Text("गलत हुए प्रश्नों का केवल सही तथ्य एक लाइन में यहाँ जोड़ें।", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    mistakes.reversed().forEach { x ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (x.revised) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                )
                                .clickable { onToggleMistake(x.id) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Checkbox(checked = x.revised, onCheckedChange = { onToggleMistake(x.id) })
                            Column(Modifier.weight(1f).padding(top = 6.dp)) {
                                Text(x.subject, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = VioletAccent)
                                Text(x.question, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text("सही तथ्य: ${x.answer}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onDeleteMistake(x.id) }) { Icon(Icons.Rounded.Close, null) }
                        }
                    }
                }
            }
        }
    }

    if (showMockDlg) {
        var name by remember { mutableStateOf("") }
        var score by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showMockDlg = false },
            title = { Text("मॉक स्कोर जोड़ें") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("टेस्ट नाम") }, placeholder = { Text("फुल लेंथ मॉक #1") })
                    OutlinedTextField(value = score, onValueChange = { score = it }, label = { Text("अंक (120 में से)") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val v = score.toDoubleOrNull() ?: return@Button
                    onAddMock(MockEntry(System.currentTimeMillis().toString(), StudyRepository.todayIso(), name.ifBlank { "मॉक #${mocks.size + 1}" }, "Full-Length", v, 120.0))
                    showMockDlg = false
                }) { Text("सेव") }
            },
            dismissButton = { TextButton(onClick = { showMockDlg = false }) { Text("रद्द") } }
        )
    }

    if (showMistakeDlg) {
        var subj by remember { mutableStateOf("इतिहास") }
        var q by remember { mutableStateOf("") }
        var a by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showMistakeDlg = false },
            title = { Text("मिस्टेक नोटबुक में जोड़ें") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("इतिहास", "पॉलिटी", "GS/विज्ञान", "बिहार स्पेशल", "करंट", "भाषा").forEach { s ->
                            FilterChip(selected = subj == s, onClick = { subj = s }, label = { Text(s, fontSize = 11.sp) })
                        }
                    }
                    OutlinedTextField(value = q, onValueChange = { q = it }, label = { Text("प्रश्न / कीवर्ड") })
                    OutlinedTextField(value = a, onValueChange = { a = it }, label = { Text("सही तथ्य (वन-लाइनर)") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (q.isNotBlank() && a.isNotBlank()) {
                        onAddMistake(MistakeEntry(System.currentTimeMillis().toString(), subj, q.trim(), a.trim(), false))
                        showMistakeDlg = false
                    }
                }) { Text("सेव") }
            },
            dismissButton = { TextButton(onClick = { showMistakeDlg = false }) { Text("रद्द") } }
        )
    }
}

@Composable
private fun FocusSettingsScreen(
    studentName: String,
    examDateIso: String,
    currentMonth: String,
    schedule: List<ScheduleSlot>,
    timerTotalSec: Int,
    timerRemainingSec: Int,
    timerRunning: Boolean,
    onSetTimer: (Int) -> Unit,
    onToggleTimer: () -> Unit,
    onResetTimer: () -> Unit,
    onSaveName: (String) -> Unit,
    onPickExamDate: () -> Unit,
    onUpdateSchedule: (String, List<ScheduleSlot>) -> Unit,
    onResetSchedule: (String) -> Unit,
    onExportBackup: () -> Unit,
    onResetAll: () -> Unit
) {
    var nameDraft by remember(studentName) { mutableStateOf(studentName) }
    var editingSlot by remember { mutableStateOf<Pair<Int, ScheduleSlot>?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Native Animated Pomodoro Ring
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("डीप फ़ोकस टाइमर", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                    val sweep = if (timerTotalSec > 0) (timerRemainingSec.toFloat() / timerTotalSec) * 360f else 0f
                    val ringColor = if (timerRunning) Emerald else MaterialTheme.colorScheme.primary
                    val trackColor = MaterialTheme.colorScheme.surfaceVariant
                    Box(modifier = Modifier.size(180.dp), contentAlignment = Alignment.Center) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawArc(trackColor, 0f, 360f, false, style = Stroke(18f))
                            drawArc(ringColor, -90f, sweep, false, style = Stroke(18f, cap = StrokeCap.Round), size = Size(size.width, size.height))
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                String.format(Locale.US, "%02d:%02d", timerRemainingSec / 60, timerRemainingSec % 60),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 36.sp
                            )
                            Text(if (timerRunning) "फ़ोकस चालू" else "तैयार", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(25, 45, 50, 90).forEach { m ->
                            OutlinedButton(onClick = { onSetTimer(m) }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                                Text("${m}m", fontSize = 12.sp)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onToggleTimer) { Text(if (timerRunning) "रोकें" else "शुरू करें") }
                        OutlinedButton(onClick = onResetTimer) { Text("रीसेट") }
                    }
                }
            }
        }

        // Timetable Customizer
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("टाइम-टेबल कस्टमाइज़ (${monthLabel(currentMonth)})", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            Text("व्यस्त दिन या रात में पढ़ने के लिए समय बदलें", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = {
                            editingSlot = -1 to ScheduleSlot("c${System.currentTimeMillis()}", "रात 8:00 – 9:00", "कस्टम स्लॉट", "")
                        }) { Text("+ जोड़ें") }
                    }
                    schedule.forEachIndexed { idx, slot ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(slot.time, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text(slot.title, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            IconButton(onClick = { editingSlot = idx to slot }) { Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(18.dp)) }
                            IconButton(onClick = {
                                onUpdateSchedule(currentMonth, schedule.toMutableList().apply { removeAt(idx) })
                            }) { Icon(Icons.Rounded.DeleteOutline, null, modifier = Modifier.size(18.dp)) }
                        }
                    }
                    TextButton(onClick = { onResetSchedule(currentMonth) }, modifier = Modifier.align(Alignment.End)) {
                        Text("डिफ़ॉल्ट PDF टाइम-टेबल वापस करें")
                    }
                }
            }
        }

        // Personal Settings & Backup
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("व्यक्तिगत सेटिंग्स व बैकअप", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    OutlinedTextField(value = nameDraft, onValueChange = { nameDraft = it }, label = { Text("आपका नाम") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onSaveName(nameDraft) }) { Text("नाम सेव करें") }
                        OutlinedButton(onClick = onPickExamDate) { Text("परीक्षा: $examDateIso") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = onExportBackup) { Text("बैकअप Downloads/") }
                        TextButton(onClick = onResetAll) { Text("सारा डेटा रीसेट", color = RoseDanger) }
                    }
                    Text("Study Mentor · Created for Keshav Singh", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    editingSlot?.let { (idx, slot) ->
        var t by remember { mutableStateOf(slot.time) }
        var ti by remember { mutableStateOf(slot.title) }
        var dt by remember { mutableStateOf(slot.detail) }
        AlertDialog(
            onDismissRequest = { editingSlot = null },
            title = { Text(if (idx >= 0) "स्लॉट बदलें" else "नया स्लॉट जोड़ें") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = t, onValueChange = { t = it }, label = { Text("समय") })
                    OutlinedTextField(value = ti, onValueChange = { ti = it }, label = { Text("गतिविधि") })
                    OutlinedTextField(value = dt, onValueChange = { dt = it }, label = { Text("निर्देश") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val updated = slot.copy(time = t.trim(), title = ti.trim(), detail = dt.trim())
                    val list = schedule.toMutableList()
                    if (idx >= 0) list[idx] = updated else list.add(updated)
                    onUpdateSchedule(currentMonth, list)
                    editingSlot = null
                }) { Text("सेव") }
            },
            dismissButton = { TextButton(onClick = { editingSlot = null }) { Text("रद्द") } }
        )
    }
}
