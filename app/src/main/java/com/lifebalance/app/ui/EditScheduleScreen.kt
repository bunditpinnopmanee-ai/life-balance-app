package com.lifebalance.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lifebalance.app.model.LifePlanData
import com.lifebalance.app.model.PlanRules
import com.lifebalance.app.model.ScheduleClock
import com.lifebalance.app.model.ScheduleItem

private val TAG_OPTIONS = listOf(
    "routine" to "กิจวัตร",
    "email" to "อีเมล",
    "work" to "โฟกัสงาน",
    "meal" to "มื้ออาหาร",
    "workout" to "ออกกำลังกาย",
    "social" to "สังคม/เดต",
    "hobby" to "งานอดิเรก",
    "sleep" to "การนอน"
)

private val MODE_OPTIONS = listOf(
    "all" to "ทุกโหมด",
    "workout" to "โหมดออกกำลังกาย",
    "social" to "โหมดนัดสังคม/เดต"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditScheduleScreen(
    plan: LifePlanData,
    hasCustomEdits: Boolean,
    onBack: () -> Unit,
    onSaveItem: (ScheduleItem) -> Unit,
    onDeleteItem: (ScheduleItem) -> Unit,
    onSaveRules: (PlanRules) -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
    onShareJson: () -> Unit,
    onResetDefault: () -> Unit
) {
    var filterMode by remember { mutableStateOf("any") }
    var editingItem by remember { mutableStateOf<ScheduleItem?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }
    var itemPendingDelete by remember { mutableStateOf<ScheduleItem?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showRulesDialog by remember { mutableStateOf(false) }

    val filteredItems = remember(plan.dailySchedule, filterMode) {
        if (filterMode == "any") {
            plan.dailySchedule
        } else {
            plan.dailySchedule.filter { it.mode == filterMode }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("แก้ไขตาราง & จัดการ JSON", fontWeight = FontWeight.Bold)
                        Text(
                            text = if (hasCustomEdits) {
                                "บันทึกใน Local Storage แล้ว (${plan.dailySchedule.size} รายการ)"
                            } else {
                                "ตารางค่าเริ่มต้น (${plan.dailySchedule.size} รายการ)"
                            },
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.Close, contentDescription = "กลับหน้าหลัก")
                    }
                },
                actions = {
                    IconButton(onClick = { showRulesDialog = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "ตั้งค่าเวลากฎประจำวัน")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingItem = null
                    isCreatingNew = true
                },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("เพิ่มรายการ") }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "สำรองและย้ายข้อมูลตารางชีวิต (Local Storage & JSON)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "ทุกการแก้ไขจะถูกบันทึกทับใน Local Storage ของเครื่องทันที และสามารถส่งออกหรือนำเข้าไฟล์ life_plan_data.json ได้",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(onClick = onExportJson) {
                                Text("Export JSON")
                            }
                            FilledTonalButton(onClick = onImportJson) {
                                Text("Import JSON")
                            }
                            OutlinedButton(onClick = onShareJson) {
                                Icon(
                                    Icons.Default.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("แชร์")
                            }
                            OutlinedButton(onClick = { showRulesDialog = true }) {
                                Text("แก้เวลากฎ/เตือน")
                            }
                            TextButton(onClick = { showResetConfirm = true }) {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("รีเซ็ตค่าเริ่มต้น")
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val filters = listOf(
                        "any" to "ทั้งหมด (${plan.dailySchedule.size})",
                        "all" to "ทุกโหมด",
                        "workout" to "ออกกำลังกาย",
                        "social" to "สังคม/เดต"
                    )
                    filters.forEach { (key, label) ->
                        FilterChip(
                            selected = filterMode == key,
                            onClick = { filterMode = key },
                            label = { Text(label) }
                        )
                    }
                }
            }

            items(filteredItems, key = { it.id }) { item ->
                EditableScheduleCard(
                    item = item,
                    onEdit = {
                        editingItem = item
                        isCreatingNew = false
                    },
                    onDelete = { itemPendingDelete = item }
                )
            }
        }
    }

    if (isCreatingNew || editingItem != null) {
        ScheduleItemFormDialog(
            initial = editingItem,
            onDismiss = {
                isCreatingNew = false
                editingItem = null
            },
            onConfirm = { saved ->
                onSaveItem(saved)
                isCreatingNew = false
                editingItem = null
            }
        )
    }

    itemPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { itemPendingDelete = null },
            title = { Text("ลบรายการตารางเวลา?") },
            text = {
                Text("ต้องการลบ \"${target.title}\" (${target.start} - ${target.end} น.) ออกจากตารางในเครื่องหรือไม่?")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        onDeleteItem(target)
                        itemPendingDelete = null
                    }
                ) {
                    Text("ลบรายการ")
                }
            },
            dismissButton = {
                TextButton(onClick = { itemPendingDelete = null }) {
                    Text("ยกเลิก")
                }
            }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("รีเซ็ตกลับเป็นค่าเริ่มต้น?") },
            text = {
                Text("ข้อมูลตารางเวลาที่แก้ไขไว้ใน Local Storage จะถูกรีเซ็ตกลับเป็นข้อมูลต้นฉบับจากแอป แนะนำให้กด Export JSON เก็บไว้ก่อนหากต้องการสำรองข้อมูล")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        onResetDefault()
                        showResetConfirm = false
                    }
                ) {
                    Text("ยืนยันรีเซ็ต")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("ยกเลิก")
                }
            }
        )
    }

    if (showRulesDialog) {
        RulesFormDialog(
            initial = plan.rules,
            onDismiss = { showRulesDialog = false },
            onConfirm = { updatedRules ->
                onSaveRules(updatedRules)
                showRulesDialog = false
            }
        )
    }
}

@Composable
private fun EditableScheduleCard(
    item: ScheduleItem,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val modeLabel = MODE_OPTIONS.firstOrNull { it.first == item.mode }?.second ?: item.mode
    val tagLabel = TAG_OPTIONS.firstOrNull { it.first == item.tag }?.second ?: item.tag

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${item.start} - ${item.end} น.",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SuggestionChip(
                        onClick = onEdit,
                        label = { Text(tagLabel, style = MaterialTheme.typography.labelSmall) }
                    )
                    SuggestionChip(
                        onClick = onEdit,
                        label = { Text(modeLabel, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            if (item.detail.isNotBlank()) {
                Text(
                    text = item.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("แก้ไข")
                }
                TextButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("ลบ")
                }
            }
        }
    }
}

@Composable
private fun ScheduleItemFormDialog(
    initial: ScheduleItem?,
    onDismiss: () -> Unit,
    onConfirm: (ScheduleItem) -> Unit
) {
    var start by remember(initial) { mutableStateOf(initial?.start ?: "09:00") }
    var end by remember(initial) { mutableStateOf(initial?.end ?: "10:00") }
    var title by remember(initial) { mutableStateOf(initial?.title ?: "") }
    var detail by remember(initial) { mutableStateOf(initial?.detail ?: "") }
    var tag by remember(initial) { mutableStateOf(initial?.tag ?: "work") }
    var mode by remember(initial) { mutableStateOf(initial?.mode ?: "all") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (initial == null) "เพิ่มรายการตารางเวลา" else "แก้ไขรายการตารางเวลา")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = start,
                        onValueChange = {
                            start = it
                            errorText = null
                        },
                        label = { Text("เริ่ม (HH:mm)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = end,
                        onValueChange = {
                            end = it
                            errorText = null
                        },
                        label = { Text("จบ (HH:mm)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        errorText = null
                    },
                    label = { Text("หัวข้อกิจกรรม") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = detail,
                    onValueChange = { detail = it },
                    label = { Text("รายละเอียด") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("หมวดกิจกรรม", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TAG_OPTIONS.forEach { (key, label) ->
                        FilterChip(
                            selected = tag == key,
                            onClick = { tag = key },
                            label = { Text(label) }
                        )
                    }
                }

                Text("แสดงในโหมด", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MODE_OPTIONS.forEach { (key, label) ->
                        FilterChip(
                            selected = mode == key,
                            onClick = { mode = key },
                            label = { Text(label) }
                        )
                    }
                }

                errorText?.let { msg ->
                    Text(
                        text = msg,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        !ScheduleClock.isValidTime(start) -> {
                            errorText = "กรุณากรอกเวลาเริ่มในรูปแบบ HH:mm เช่น 08:30"
                        }
                        !ScheduleClock.isValidTime(end) -> {
                            errorText = "กรุณากรอกเวลาจบในรูปแบบ HH:mm เช่น 10:00"
                        }
                        title.isBlank() -> {
                            errorText = "กรุณาระบุหัวข้อกิจกรรม"
                        }
                        else -> {
                            val item = ScheduleItem(
                                id = initial?.id ?: "item_${System.currentTimeMillis()}",
                                start = ScheduleClock.normalizeTime(start),
                                end = ScheduleClock.normalizeTime(end),
                                title = title.trim(),
                                detail = detail.trim(),
                                tag = tag,
                                mode = mode
                            )
                            onConfirm(item)
                        }
                    }
                }
            ) {
                Text("บันทึก")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("ยกเลิก")
            }
        }
    )
}

@Composable
private fun RulesFormDialog(
    initial: PlanRules,
    onDismiss: () -> Unit,
    onConfirm: (PlanRules) -> Unit
) {
    var workHours by remember(initial) { mutableStateOf(initial.workHours) }
    var emailRoundsText by remember(initial) { mutableStateOf(initial.emailRounds.joinToString(", ")) }
    var emailCutoff by remember(initial) { mutableStateOf(initial.emailCutoff) }
    var windDownTime by remember(initial) { mutableStateOf(initial.windDownTime) }
    var breakMinutesText by remember(initial) { mutableStateOf(initial.postureBreakMinutes.toString()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ตั้งค่าเวลากฎประจำวัน & รอบเตือน") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = emailRoundsText,
                    onValueChange = {
                        emailRoundsText = it
                        errorText = null
                    },
                    label = { Text("รอบเช็กอีเมล (คั่นด้วย , เช่น 10:00, 14:30, 18:30)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = emailCutoff,
                        onValueChange = {
                            emailCutoff = it
                            errorText = null
                        },
                        label = { Text("หยุดเช็กงาน (HH:mm)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = windDownTime,
                        onValueChange = {
                            windDownTime = it
                            errorText = null
                        },
                        label = { Text("หรี่ไฟนอน (HH:mm)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = breakMinutesText,
                        onValueChange = {
                            breakMinutesText = it
                            errorText = null
                        },
                        label = { Text("พักยืดเส้นทุก (นาที)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = workHours,
                        onValueChange = { workHours = it },
                        label = { Text("ช่วงเวลางาน") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                errorText?.let { msg ->
                    Text(
                        text = msg,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val rounds = emailRoundsText.split(",")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                    val minutes = breakMinutesText.trim().toIntOrNull()
                    when {
                        rounds.isEmpty() || rounds.any { !ScheduleClock.isValidTime(it) } -> {
                            errorText = "กรุณาระบุเวลารอบอีเมลเป็น HH:mm เช่น 10:00, 14:30, 18:30"
                        }
                        !ScheduleClock.isValidTime(emailCutoff) -> {
                            errorText = "เวลาหยุดเช็กงานต้องเป็น HH:mm เช่น 20:30"
                        }
                        !ScheduleClock.isValidTime(windDownTime) -> {
                            errorText = "เวลาหรี่ไฟเข้านอนต้องเป็น HH:mm เช่น 23:30"
                        }
                        minutes == null || minutes !in 15..180 -> {
                            errorText = "รอบสลับอิริยาบถต้องอยู่ระหว่าง 15 - 180 นาที"
                        }
                        else -> {
                            onConfirm(
                                initial.copy(
                                    workHours = workHours.trim().ifBlank { initial.workHours },
                                    emailRounds = rounds.map { ScheduleClock.normalizeTime(it) },
                                    emailCutoff = ScheduleClock.normalizeTime(emailCutoff),
                                    windDownTime = ScheduleClock.normalizeTime(windDownTime),
                                    postureBreakMinutes = minutes
                                )
                            )
                        }
                    }
                }
            ) {
                Text("บันทึกกฎ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("ยกเลิก")
            }
        }
    )
}
