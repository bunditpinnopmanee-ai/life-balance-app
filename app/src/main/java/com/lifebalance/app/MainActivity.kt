package com.lifebalance.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lifebalance.app.alarm.AlarmCategory
import com.lifebalance.app.alarm.ExactAlarmScheduler
import com.lifebalance.app.alarm.NotificationHelper
import com.lifebalance.app.data.PlanRepository
import com.lifebalance.app.model.LifePlanData
import com.lifebalance.app.model.ScheduleClock
import com.lifebalance.app.model.ScheduleItem
import com.lifebalance.app.ui.DiscoverScreen
import com.lifebalance.app.ui.EditScheduleScreen
import com.lifebalance.app.ui.LifeBalanceTheme
import com.lifebalance.app.ui.resolveIsDarkTheme
import com.lifebalance.app.ui.scheduleTagColor
import com.lifebalance.app.widget.LifeBalanceWidgetUpdater
import com.lifebalance.app.worker.ReminderScheduler
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

class MainActivity : ComponentActivity() {

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (!isGranted) {
            Toast.makeText(
                this,
                "กรุณาอนุญาตการแจ้งเตือนในตั้งค่าเพื่อรับเตือนรอบอีเมล เข้านอน และสลับอิริยาบถ",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationHelper.ensureChannels(applicationContext)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val repo = PlanRepository(applicationContext)
        setContent {
            var themeMode by remember { mutableStateOf(repo.getThemeMode()) }

            LifeBalanceTheme(themeMode = themeMode) {
                LifeBalanceRoot(
                    repo = repo,
                    themeMode = themeMode,
                    onChangeThemeMode = { nextMode ->
                        themeMode = nextMode
                        repo.saveThemeMode(nextMode)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LifeBalanceRoot(
    repo: PlanRepository,
    themeMode: String,
    onChangeThemeMode: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = resolveIsDarkTheme(themeMode)

    var plan by remember { mutableStateOf(repo.loadPlan()) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var showEditScreen by remember { mutableStateOf(false) }
    var hasCustomEdits by remember { mutableStateOf(repo.hasCustomSchedule()) }

    var eveningMode by remember { mutableStateOf(repo.getEveningMode()) }
    var completedIds by remember { mutableStateOf(repo.getCompletedToday()) }

    var reminderOn by remember { mutableStateOf(repo.isReminderEnabled()) }
    var postureTargetEpoch by remember { mutableLongStateOf(repo.getPostureTargetEpochMillis()) }

    var exactAlarmsOn by remember { mutableStateOf(repo.isExactAlarmsEnabled()) }
    var emailAlarmsOn by remember { mutableStateOf(repo.isEmailAlarmsEnabled()) }
    var cutoffAlarmOn by remember { mutableStateOf(repo.isCutoffAlarmEnabled()) }
    var windDownAlarmOn by remember { mutableStateOf(repo.isWindDownAlarmEnabled()) }
    var canScheduleExact by remember { mutableStateOf(ExactAlarmScheduler.canScheduleExactAlarms(context)) }

    var showSyncDialog by remember { mutableStateOf(false) }
    var syncUrlInput by remember { mutableStateOf(repo.getRemoteUrl()) }
    var autoSyncEnabled by remember { mutableStateOf(repo.isAutoSyncEnabled()) }
    var keepCustomOnSync by remember { mutableStateOf(repo.isKeepCustomScheduleOnSync()) }
    var lastSyncDisplay by remember { mutableStateOf(repo.getLastSyncDisplay()) }
    var isSyncing by remember { mutableStateOf(false) }

    var currentTime by remember { mutableStateOf(LocalTime.now()) }
    var nowEpochMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Live 1-second ticker for in-app 50-minute countdown, active schedule block, and permission state
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            currentTime = LocalTime.now()
            nowEpochMillis = System.currentTimeMillis()
            postureTargetEpoch = repo.getPostureTargetEpochMillis()
            val latestExactAllowed = ExactAlarmScheduler.canScheduleExactAlarms(context)
            if (latestExactAllowed != canScheduleExact) {
                canScheduleExact = latestExactAllowed
                if (latestExactAllowed && repo.isExactAlarmsEnabled()) {
                    ExactAlarmScheduler.syncAllDailyAlarms(context)
                }
            }
        }
    }

    // Automatic weekly/startup remote JSON sync when configured
    LaunchedEffect(Unit) {
        val savedUrl = repo.getRemoteUrl()
        if (repo.isAutoSyncEnabled() && savedUrl.isNotBlank()) {
            ReminderScheduler.scheduleWeeklyAutoSync(context)
            val sixHoursMillis = 6 * 60 * 60 * 1000L
            if (System.currentTimeMillis() - repo.getLastSyncEpochMillis() > sixHoursMillis) {
                repo.syncFromRemoteUrl(savedUrl).onSuccess { updated ->
                    plan = updated
                    lastSyncDisplay = repo.getLastSyncDisplay()
                    if (repo.isExactAlarmsEnabled()) {
                        ExactAlarmScheduler.syncAllDailyAlarms(context)
                    }
                    LifeBalanceWidgetUpdater.enqueueUpdate(context)
                }
            }
        }
        LifeBalanceWidgetUpdater.enqueueUpdate(context)
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)
                    ?.bufferedWriter(Charsets.UTF_8)
                    ?.use { writer -> writer.write(repo.exportPlanJson()) }
                    ?: error("ไม่สามารถเขียนไฟล์ปลายทางได้")
            }.onSuccess {
                Toast.makeText(context, "Export ไฟล์ JSON สำเร็จแล้ว", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, "Export ไม่สำเร็จ: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.use { reader -> reader.readText() }
                    ?: error("ไม่สามารถอ่านไฟล์ที่เลือกได้")
                repo.importPlanJson(raw).getOrThrow()
            }.onSuccess { imported ->
                plan = imported
                hasCustomEdits = repo.hasCustomSchedule()
                if (exactAlarmsOn) ExactAlarmScheduler.syncAllDailyAlarms(context)
                if (reminderOn) ReminderScheduler.enable(context, imported.rules.postureBreakMinutes.toLong())
                LifeBalanceWidgetUpdater.enqueueUpdate(context)
                Toast.makeText(
                    context,
                    "Import ข้อมูลสำเร็จ (${imported.dailySchedule.size} รายการตาราง)",
                    Toast.LENGTH_SHORT
                ).show()
            }.onFailure { err ->
                Toast.makeText(context, "Import ไม่สำเร็จ: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    if (showEditScreen) {
        EditScheduleScreen(
            plan = plan,
            hasCustomEdits = hasCustomEdits,
            onBack = { showEditScreen = false },
            onSaveItem = { item ->
                plan = repo.upsertScheduleItem(item)
                hasCustomEdits = repo.hasCustomSchedule()
                LifeBalanceWidgetUpdater.enqueueUpdate(context)
                Toast.makeText(context, "บันทึกตารางลง Local Storage แล้ว", Toast.LENGTH_SHORT).show()
            },
            onDeleteItem = { item ->
                plan = repo.deleteScheduleItem(item.id)
                hasCustomEdits = repo.hasCustomSchedule()
                LifeBalanceWidgetUpdater.enqueueUpdate(context)
                Toast.makeText(context, "ลบรายการแล้ว", Toast.LENGTH_SHORT).show()
            },
            onSaveRules = { updatedRules ->
                val updatedPlan = plan.copy(rules = updatedRules)
                repo.savePlan(updatedPlan, markCustomSchedule = true)
                plan = updatedPlan
                hasCustomEdits = true
                if (exactAlarmsOn) ExactAlarmScheduler.syncAllDailyAlarms(context)
                if (reminderOn) {
                    ReminderScheduler.enable(context, updatedRules.postureBreakMinutes.toLong())
                    postureTargetEpoch = repo.getPostureTargetEpochMillis()
                }
                LifeBalanceWidgetUpdater.enqueueUpdate(context)
                Toast.makeText(context, "อัปเดตเวลากฎประจำวันและตั้งเวลาเตือนใหม่แล้ว", Toast.LENGTH_SHORT).show()
            },
            onExportJson = {
                exportJsonLauncher.launch("life_plan_data_${LocalDate.now()}.json")
            },
            onImportJson = {
                importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            },
            onShareJson = {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"
                    putExtra(Intent.EXTRA_SUBJECT, "life_plan_data.json")
                    putExtra(Intent.EXTRA_TEXT, repo.exportPlanJson())
                }
                context.startActivity(Intent.createChooser(sendIntent, "แชร์ข้อมูลตาราง JSON"))
            },
            onResetDefault = {
                plan = repo.resetToDefaultPlan()
                hasCustomEdits = false
                if (exactAlarmsOn) ExactAlarmScheduler.syncAllDailyAlarms(context)
                if (reminderOn) ReminderScheduler.enable(context, plan.rules.postureBreakMinutes.toLong())
                LifeBalanceWidgetUpdater.enqueueUpdate(context)
                Toast.makeText(context, "รีเซ็ตกลับเป็นตารางค่าเริ่มต้นแล้ว", Toast.LENGTH_SHORT).show()
            }
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(plan.meta.appName, fontWeight = FontWeight.Bold)
                        Text(
                            text = "สัปดาห์: ${plan.meta.updatedWeek}",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val (nextMode, label) = when (themeMode) {
                                PlanRepository.THEME_SYSTEM -> PlanRepository.THEME_DARK to "โหมดมืด (Dark Mode)"
                                PlanRepository.THEME_DARK -> PlanRepository.THEME_LIGHT to "โหมดสว่าง (Light Mode)"
                                else -> PlanRepository.THEME_SYSTEM to "โหมดตามระบบเครื่อง"
                            }
                            onChangeThemeMode(nextMode)
                            Toast.makeText(context, "ธีม: $label", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Icon(
                            painter = painterResource(
                                id = if (isDark) R.drawable.ic_light_mode else R.drawable.ic_dark_mode
                            ),
                            contentDescription = "สลับโหมดมืด/สว่าง"
                        )
                    }
                    IconButton(onClick = { showEditScreen = true }) {
                        Icon(Icons.Default.Edit, contentDescription = "แก้ไขตารางและ JSON")
                    }
                    IconButton(
                        onClick = {
                            syncUrlInput = repo.getRemoteUrl()
                            lastSyncDisplay = repo.getLastSyncDisplay()
                            showSyncDialog = true
                        }
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "อัปเดตข้อมูลรายสัปดาห์")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Home, contentDescription = null) },
                    label = { Text("ตารางวันนี้") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.DateRange, contentDescription = null) },
                    label = { Text("รายสัปดาห์") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Place, contentDescription = null) },
                    label = { Text("เที่ยว & อีเวนต์") }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> TodayTab(
                    plan = plan,
                    isDark = isDark,
                    currentTime = currentTime,
                    nowEpochMillis = nowEpochMillis,
                    postureTargetEpoch = postureTargetEpoch,
                    eveningMode = eveningMode,
                    completedIds = completedIds,
                    reminderOn = reminderOn,
                    exactAlarmsOn = exactAlarmsOn,
                    emailAlarmsOn = emailAlarmsOn,
                    cutoffAlarmOn = cutoffAlarmOn,
                    windDownAlarmOn = windDownAlarmOn,
                    canScheduleExact = canScheduleExact,
                    onModeChange = { newMode ->
                        eveningMode = newMode
                        repo.saveEveningMode(newMode)
                        LifeBalanceWidgetUpdater.enqueueUpdate(context)
                    },
                    onToggleDone = { id ->
                        completedIds = repo.toggleCompletedToday(id)
                    },
                    onOpenEditSchedule = { showEditScreen = true },
                    onResetPostureCountdown = {
                        ReminderScheduler.resetPostureCountdownNow(context)
                        postureTargetEpoch = repo.getPostureTargetEpochMillis()
                        Toast.makeText(
                            context,
                            "เริ่มนับถอยหลัง ${plan.rules.postureBreakMinutes} นาทีใหม่แล้ว (ซิงก์กับวิดเจ็ตหน้าจอโฮม)",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onToggleReminder = { enabled ->
                        reminderOn = enabled
                        repo.setReminderEnabled(enabled)
                        if (enabled) {
                            ReminderScheduler.enable(context, plan.rules.postureBreakMinutes.toLong())
                            postureTargetEpoch = repo.getPostureTargetEpochMillis()
                            Toast.makeText(
                                context,
                                "เปิดแจ้งเตือนสลับอิริยาบถทุก ${plan.rules.postureBreakMinutes} นาทีแล้ว",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            ReminderScheduler.disable(context)
                            postureTargetEpoch = 0L
                            Toast.makeText(context, "ปิดแจ้งเตือนสลับอิริยาบถแล้ว", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onTestPostureReminder = {
                        ReminderScheduler.triggerTestNow(context)
                    },
                    onToggleExactAlarms = { enabled ->
                        exactAlarmsOn = enabled
                        repo.setExactAlarmsEnabled(enabled)
                        ExactAlarmScheduler.syncAllDailyAlarms(context)
                        val msg = if (enabled) {
                            "ตั้งเวลาแจ้งเตือนรอบอีเมล หยุดงาน และเข้านอนแล้ว"
                        } else {
                            "ปิดการแจ้งเตือนตารางเวลาประจำวันแล้ว"
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    },
                    onToggleEmailCategory = { enabled ->
                        emailAlarmsOn = enabled
                        repo.setEmailAlarmsEnabled(enabled)
                        ExactAlarmScheduler.syncAllDailyAlarms(context)
                    },
                    onToggleCutoffCategory = { enabled ->
                        cutoffAlarmOn = enabled
                        repo.setCutoffAlarmEnabled(enabled)
                        ExactAlarmScheduler.syncAllDailyAlarms(context)
                    },
                    onToggleWindDownCategory = { enabled ->
                        windDownAlarmOn = enabled
                        repo.setWindDownAlarmEnabled(enabled)
                        ExactAlarmScheduler.syncAllDailyAlarms(context)
                    },
                    onRequestExactPermission = {
                        ExactAlarmScheduler.createExactAlarmPermissionIntent(context)?.let { intent ->
                            runCatching { context.startActivity(intent) }
                        }
                    },
                    onTestCategoryAlarm = { category ->
                        ExactAlarmScheduler.triggerSampleNotification(context, category)
                    }
                )

                1 -> WeeklyTab(plan = plan)

                2 -> DiscoverScreen(
                    places = plan.discoverPlaces,
                    updatedWeek = plan.meta.updatedWeek,
                    lastSyncDisplay = lastSyncDisplay,
                    isDark = isDark,
                    onOpenSyncDialog = {
                        syncUrlInput = repo.getRemoteUrl()
                        lastSyncDisplay = repo.getLastSyncDisplay()
                        showSyncDialog = true
                    },
                    onOpenMap = { query ->
                        val gmapsUri = Uri.parse("geo:0,0?q=" + Uri.encode(query))
                        val mapIntent = Intent(Intent.ACTION_VIEW, gmapsUri).apply {
                            setPackage("com.google.android.apps.maps")
                        }
                        runCatching { context.startActivity(mapIntent) }.onFailure {
                            val genericIntent = Intent(Intent.ACTION_VIEW, gmapsUri)
                            runCatching { context.startActivity(genericIntent) }.onFailure {
                                val webUri = Uri.parse(
                                    "https://www.google.com/maps/search/?api=1&query=" + Uri.encode(query)
                                )
                                context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
                            }
                        }
                    }
                )
            }
        }
    }

    if (showSyncDialog) {
        AlertDialog(
            onDismissRequest = { if (!isSyncing) showSyncDialog = false },
            title = { Text("ซิงก์ข้อมูลร้าน & อีเวนต์รายสัปดาห์") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "ดึงไฟล์ life_plan_data.json ล่าสุดจาก GitHub Raw (อัปเดตอัตโนมัติทุกวันศุกร์ผ่าน GitHub Actions) หรือ Google Apps Script",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = syncUrlInput,
                        onValueChange = { syncUrlInput = it },
                        label = { Text("https://.../life_plan_data.json") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("ซิงก์ข้อมูลใหม่อัตโนมัติ", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("เช็กอัปเดตเบื้องหลังทุก 12 ชม. และตอนเปิดแอป", style = MaterialTheme.typography.labelSmall)
                        }
                        Switch(
                            checked = autoSyncEnabled,
                            onCheckedChange = { checked ->
                                autoSyncEnabled = checked
                                repo.setAutoSyncEnabled(checked)
                                if (checked && syncUrlInput.isNotBlank()) {
                                    repo.saveRemoteUrl(syncUrlInput)
                                    ReminderScheduler.scheduleWeeklyAutoSync(context)
                                } else if (!checked) {
                                    ReminderScheduler.cancelWeeklyAutoSync(context)
                                }
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("คงตารางเวลาที่แก้ไขเองไว้", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("อัปเดตเฉพาะร้าน/อีเวนต์โดยไม่ทับตารางส่วนตัว", style = MaterialTheme.typography.labelSmall)
                        }
                        Switch(
                            checked = keepCustomOnSync,
                            onCheckedChange = { checked ->
                                keepCustomOnSync = checked
                                repo.setKeepCustomScheduleOnSync(checked)
                            }
                        )
                    }
                    Text(
                        text = "ซิงก์ล่าสุด: $lastSyncDisplay",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isSyncing && syncUrlInput.isNotBlank(),
                    onClick = {
                        isSyncing = true
                        scope.launch {
                            val preserve = keepCustomOnSync && repo.hasCustomSchedule()
                            val result = repo.syncFromRemoteUrl(syncUrlInput, preserveLocalSchedule = preserve)
                            isSyncing = false
                            result.onSuccess { updated ->
                                plan = updated
                                lastSyncDisplay = repo.getLastSyncDisplay()
                                if (autoSyncEnabled) {
                                    ReminderScheduler.scheduleWeeklyAutoSync(context)
                                }
                                if (exactAlarmsOn) {
                                    ExactAlarmScheduler.syncAllDailyAlarms(context)
                                }
                                LifeBalanceWidgetUpdater.enqueueUpdate(context)
                                showSyncDialog = false
                                Toast.makeText(context, "อัปเดตข้อมูลสัปดาห์ล่าสุดเรียบร้อยแล้ว", Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                Toast.makeText(context, "โหลดไม่สำเร็จ: ${err.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                ) {
                    Text(if (isSyncing) "กำลังโหลด..." else "ซิงก์ตอนนี้")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSyncing,
                    onClick = {
                        if (syncUrlInput.isNotBlank()) {
                            repo.saveRemoteUrl(syncUrlInput)
                            if (autoSyncEnabled) ReminderScheduler.scheduleWeeklyAutoSync(context)
                        }
                        showSyncDialog = false
                    }
                ) {
                    Text("บันทึก & ปิด")
                }
            }
        )
    }
}

@Composable
fun TodayTab(
    plan: LifePlanData,
    isDark: Boolean,
    currentTime: LocalTime,
    nowEpochMillis: Long,
    postureTargetEpoch: Long,
    eveningMode: String,
    completedIds: Set<String>,
    reminderOn: Boolean,
    exactAlarmsOn: Boolean,
    emailAlarmsOn: Boolean,
    cutoffAlarmOn: Boolean,
    windDownAlarmOn: Boolean,
    canScheduleExact: Boolean,
    onModeChange: (String) -> Unit,
    onToggleDone: (String) -> Unit,
    onOpenEditSchedule: () -> Unit,
    onResetPostureCountdown: () -> Unit,
    onToggleReminder: (Boolean) -> Unit,
    onTestPostureReminder: () -> Unit,
    onToggleExactAlarms: (Boolean) -> Unit,
    onToggleEmailCategory: (Boolean) -> Unit,
    onToggleCutoffCategory: (Boolean) -> Unit,
    onToggleWindDownCategory: (Boolean) -> Unit,
    onRequestExactPermission: () -> Unit,
    onTestCategoryAlarm: (AlarmCategory) -> Unit
) {
    val visibleItems = remember(plan, eveningMode) {
        plan.dailySchedule.filter { it.mode == "all" || it.mode == eveningMode }
    }
    val activeStatus = remember(plan, eveningMode, currentTime.hour, currentTime.minute) {
        ScheduleClock.resolveActiveBlock(plan, eveningMode, currentTime)
    }
    val remainingSeconds = ((postureTargetEpoch - nowEpochMillis) / 1000L).coerceAtLeast(0L)
    val countdownLabel = if (remainingSeconds > 0L) {
        "%02d:%02d".format(remainingSeconds / 60L, remainingSeconds % 60L)
    } else if (postureTargetEpoch > 0L) {
        "00:00 (ครบเวลาพักยืดเส้น)"
    } else {
        "พร้อมเริ่ม ${plan.rules.postureBreakMinutes}:00"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Card 1: Current Block + 50-Minute Countdown (mirrors Glance Home Screen Widget)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val cur = activeStatus.currentBlock
                    val nxt = activeStatus.nextBlock
                    Text(
                        text = when {
                            cur != null -> "บล็อกปัจจุบัน (${cur.start} - ${cur.end} น.)"
                            nxt != null -> "ช่วงพัก • ถัดไปเวลา ${nxt.start} น."
                            else -> "ตารางชีวิตประจำวัน"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = cur?.title ?: nxt?.title ?: "ยังไม่มีรายการตาราง",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (cur != null && nxt != null) {
                        Text(
                            text = "ถัดไป (${nxt.start} น.): ${nxt.title}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "นับถอยหลังสลับอิริยาบถ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = countdownLabel,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Button(onClick = onResetPostureCountdown) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (remainingSeconds > 0L) "รีเซ็ต ${plan.rules.postureBreakMinutes}น." else "เริ่ม ${plan.rules.postureBreakMinutes}น.")
                        }
                    }
                }
            }
        }

        // Card 2: Evening Mode + Edit Schedule shortcut + Separated Reminders & Exact Alarms
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = eveningMode == "workout",
                            onClick = { onModeChange("workout") },
                            label = { Text("โหมดออกกำลังกาย") }
                        )
                        FilterChip(
                            selected = eveningMode == "social",
                            onClick = { onModeChange("social") },
                            label = { Text("โหมดนัดสังคม/เดต") }
                        )
                        OutlinedButton(onClick = onOpenEditSchedule) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("แก้ตาราง / JSON")
                        }
                    }

                    HorizontalDivider()

                    // Posture 50-minute toggle (separate from Exact Daily Alarms)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Notifications, contentDescription = null)
                            Column {
                                Text(
                                    "เตือนสลับอิริยาบถทุก ${plan.rules.postureBreakMinutes} นาที",
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "เฉพาะช่วงเวลางาน ${plan.rules.workHours}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                        TextButton(onClick = onTestPostureReminder) {
                            Text("ทดสอบ")
                        }
                        Switch(checked = reminderOn, onCheckedChange = onToggleReminder)
                    }

                    HorizontalDivider()

                    // Exact Alarms toggle (Email 10:00/14:30/18:30 + Cutoff 20:30 + Sleep Wind-down 23:30)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Exact Alarm เตือนตรงเวลาประจำวัน",
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "อีเมล (${plan.rules.emailRounds.joinToString(", ")}) • หยุดงาน (${plan.rules.emailCutoff}) • เข้านอน (${plan.rules.windDownTime})",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        Switch(checked = exactAlarmsOn, onCheckedChange = onToggleExactAlarms)
                    }

                    if (exactAlarmsOn) {
                        if (!canScheduleExact) {
                            FilledTonalButton(
                                onClick = onRequestExactPermission,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("อนุญาตสิทธิ์ Exact Alarm เพื่อให้เตือนตรงเวลาเป๊ะ")
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = emailAlarmsOn,
                                onClick = { onToggleEmailCategory(!emailAlarmsOn) },
                                label = { Text("รอบอีเมล (${plan.rules.emailRounds.size} รอบ)") }
                            )
                            FilterChip(
                                selected = cutoffAlarmOn,
                                onClick = { onToggleCutoffCategory(!cutoffAlarmOn) },
                                label = { Text("หยุดงาน ${plan.rules.emailCutoff}") }
                            )
                            FilterChip(
                                selected = windDownAlarmOn,
                                onClick = { onToggleWindDownCategory(!windDownAlarmOn) },
                                label = { Text("หรี่ไฟนอน ${plan.rules.windDownTime}") }
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TextButton(onClick = { onTestCategoryAlarm(AlarmCategory.EMAIL) }) {
                                Text("ทดสอบเตือนอีเมล")
                            }
                            TextButton(onClick = { onTestCategoryAlarm(AlarmCategory.WORK_CUTOFF) }) {
                                Text("ทดสอบหยุดงาน")
                            }
                            TextButton(onClick = { onTestCategoryAlarm(AlarmCategory.WIND_DOWN) }) {
                                Text("ทดสอบเข้านอน")
                            }
                        }
                    }
                }
            }
        }

        items(visibleItems, key = { it.id }) { item ->
            ScheduleCard(
                item = item,
                isDark = isDark,
                isCurrent = activeStatus.currentBlock?.id == item.id,
                isDone = completedIds.contains(item.id),
                onToggle = { onToggleDone(item.id) }
            )
        }
    }
}

@Composable
fun ScheduleCard(
    item: ScheduleItem,
    isDark: Boolean,
    isCurrent: Boolean,
    isDone: Boolean,
    onToggle: () -> Unit
) {
    val badgeColor = scheduleTagColor(item.tag, isDark)
    val checkTint = when {
        isDone -> MaterialTheme.colorScheme.primary
        isDark -> Color(0xFF475569)
        else -> Color(0xFFCBD5E1)
    }

    OutlinedCard(
        onClick = onToggle,
        border = if (isCurrent) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            CardDefaults.outlinedCardBorder()
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${item.start} - ${item.end} น.",
                        style = MaterialTheme.typography.labelMedium,
                        color = badgeColor,
                        fontWeight = FontWeight.Bold
                    )
                    if (isCurrent) {
                        Text(
                            text = "• กำลังทำตอนนี้",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = item.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "ทำแล้ว",
                tint = checkTint
            )
        }
    }
}

@Composable
fun WeeklyTab(plan: LifePlanData) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("กฎเหล็กประจำวัน", fontWeight = FontWeight.Bold)
                    Text(
                        "• อีเมล ${plan.rules.emailRounds.size} รอบ: ${plan.rules.emailRounds.joinToString(" / ")} น. (หยุดเช็กหลัง ${plan.rules.emailCutoff} น.)",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "• สลับอิริยาบถทุก ${plan.rules.postureBreakMinutes} นาที: ${plan.rules.postureBreakDuration}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "• หรี่ไฟเข้านอน: ${plan.rules.windDownTime} น. (เวลานอนเป้าหมาย ${plan.rules.sleepWindow})",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        items(plan.weeklyRhythm) { day ->
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = day.day,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = day.plan, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
