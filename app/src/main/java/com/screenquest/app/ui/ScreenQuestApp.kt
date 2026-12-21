package com.screenquest.app.ui

import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.compose.ui.platform.LocalContext
import com.screenquest.app.data.ScreenQuestPersistence
import com.screenquest.app.device.InstalledApp
import com.screenquest.app.device.ScreenQuestAccessibilityService
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.screenquest.app.ui.theme.*

private enum class Mode { CHILD, PARENT }
private enum class ChildTab(val title: String) { HOME("Home"), MISSIONS("Missions"), WALLET("Wallet"), BADGES("Badges") }
private enum class ParentTab(val title: String) { OVERVIEW("Overview"), TASKS("Tasks"), APPROVALS("Approvals"), DEVICES("Devices") }
private data class Mission(
    val title: String, val detail: String, val minutes: Int, val category: String,
    val needsApproval: Boolean, val done: Boolean = false, val pending: Boolean = false
)

@Composable
fun ScreenQuestApp() {
    val context = LocalContext.current
    val savedState = remember { ScreenQuestPersistence.load(context) }
    var mode by remember { mutableStateOf(Mode.CHILD) }
    var childTab by remember { mutableStateOf(ChildTab.HOME) }
    var parentTab by remember { mutableStateOf(ParentTab.OVERVIEW) }
    var balance by remember { mutableIntStateOf(savedState.balance) }
    var spent by remember { mutableIntStateOf(savedState.spent) }
    val missions = remember {
        fun restored(index: Int, firstRunDefault: Int): Int =
            if (savedState.isNewDay) 0 else savedState.missionStates.getOrNull(index) ?: firstRunDefault
        val defaults = listOf(
            Mission("Make your bed", "Morning routine", 10, "Routine", false, restored(0, 1) == 1, restored(0, 1) == 2),
            Mission("Brush your teeth", "Morning routine", 5, "Routine", false, restored(1, 1) == 1, restored(1, 1) == 2),
            Mission("Finish homework", "School", 30, "School", true, restored(2, 0) == 1, restored(2, 0) == 2),
            Mission("Tidy your room", "Household", 20, "Household", true, restored(3, 0) == 1, restored(3, 0) == 2),
            Mission("Help with the dishes", "Household", 15, "Household", false, restored(4, 1) == 1, restored(4, 1) == 2)
        )
        mutableStateListOf<Mission>().apply {
            addAll(defaults)
            ScreenQuestPersistence.loadCustomMissions(context).forEachIndexed { customIndex, custom ->
                val state = restored(5 + customIndex, 0)
                add(
                    Mission(
                        custom.title, custom.detail, custom.minutes, custom.category, custom.needsApproval,
                        done = state == 1, pending = state == 2
                    )
                )
            }
        }
    }
    val lifecycleOwner = context.findLifecycleOwner()
    DisposableEffect(lifecycleOwner) {
        if (lifecycleOwner == null) return@DisposableEffect onDispose { }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val latest = ScreenQuestPersistence.load(context)
                balance = latest.balance
                spent = latest.spent
                if (latest.isNewDay || latest.missionStates.isNotEmpty()) {
                    missions.indices.forEach { index ->
                        val code = if (latest.isNewDay) 0 else latest.missionStates.getOrNull(index) ?: 0
                        missions[index] = missions[index].copy(done = code == 1, pending = code == 2)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val missionStateCodes = missions.map { if (it.done) 1 else if (it.pending) 2 else 0 }
    LaunchedEffect(balance, spent, missionStateCodes) {
        ScreenQuestPersistence.save(context, balance, spent, missionStateCodes)
    }

    Column(Modifier.fillMaxSize().background(Midnight)) {
        Header(mode) { mode = it }
        if (mode == Mode.CHILD) {
            Column(Modifier.weight(1f)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                    when (childTab) {
                        ChildTab.HOME -> ChildHome(missions, balance, spent, { index ->
                            val task = missions[index]
                            if (!task.done && !task.pending) {
                                if (task.needsApproval) missions[index] = task.copy(pending = true)
                                else { missions[index] = task.copy(done = true); balance += task.minutes }
                            }
                        }, { childTab = it })
                        ChildTab.MISSIONS -> MissionList(missions) { index ->
                            val task = missions[index]
                            if (!task.done && !task.pending) {
                                if (task.needsApproval) missions[index] = task.copy(pending = true)
                                else { missions[index] = task.copy(done = true); balance += task.minutes }
                            }
                        }
                        ChildTab.WALLET -> WalletPage(balance, spent, missions)
                        ChildTab.BADGES -> BadgesPage()
                    }
                    Spacer(Modifier.height(20.dp))
                }
                ChildNav(childTab) { childTab = it }
            }
        } else {
            Column(Modifier.weight(1f)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                    when (parentTab) {
                        ParentTab.OVERVIEW -> ParentOverview(missions, balance, { parentTab = ParentTab.APPROVALS }, { balance += 15 })
                        ParentTab.TASKS -> ParentTasks(missions) { title, minutes, needsApproval ->
                            missions.add(Mission(title, "Custom task", minutes, "Custom", needsApproval))
                            ScreenQuestPersistence.saveCustomMissions(
                                context,
                                missions.drop(5).map { task ->
                                    com.screenquest.app.data.SavedMissionTemplate(
                                        task.title, task.detail, task.minutes, task.category, task.needsApproval
                                    )
                                }
                            )
                        }
                        ParentTab.APPROVALS -> ApprovalPage(missions) { index ->
                            val task = missions[index]
                            if (task.pending) { missions[index] = task.copy(pending = false, done = true); balance += task.minutes }
                        }
                        ParentTab.DEVICES -> DevicePage(balance, spent)
                    }
                    Spacer(Modifier.height(20.dp))
                }
                ParentNav(parentTab) { parentTab = it }
            }
        }
    }
}

@Composable
private fun Header(mode: Mode, onMode: (Mode) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 21.dp, end = 16.dp, top = 17.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(Violet, Color(0xFF5E65D9)))), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.TaskAlt, null, tint = Color.White, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("ScreenQuest", color = MainText, fontSize = 19.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.4).sp)
            Text(if (mode == Mode.CHILD) "YOUR DAILY ADVENTURE" else "FAMILY CONTROL CENTRE", color = Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.15.sp)
        }
        Row(Modifier.clip(CircleShape).background(Panel).padding(3.dp)) {
            Mode.values().forEach { item ->
                Box(
                    Modifier.clip(CircleShape)
                        .background(if (item == mode) PanelRaised else Color.Transparent)
                        .clickable { onMode(item) }
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Text(if (item == Mode.CHILD) "Kid" else "Parent", color = if (item == mode) MainText else Muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ChildHome(
    missions: List<Mission>, balance: Int, spent: Int,
    onComplete: (Int) -> Unit, onSeeAll: (ChildTab) -> Unit
) {
    Spacer(Modifier.height(5.dp))
    Text("Hey, Alex 👋", color = MainText, fontSize = 25.sp, fontWeight = FontWeight.Bold)
    Text("A little progress goes a long way.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
    Spacer(Modifier.height(18.dp))
    WalletHero(balance, spent)
    Spacer(Modifier.height(18.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Today's missions", color = MainText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("Complete a task, earn more time", color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 3.dp))
        }
        TextButton(onClick = { onSeeAll(ChildTab.MISSIONS) }) {
            Text("See all", color = Violet, fontSize = 11.sp)
            Icon(Icons.Default.ChevronRight, null, tint = Violet, modifier = Modifier.size(15.dp))
        }
    }
    Spacer(Modifier.height(7.dp))
    missions.take(4).forEachIndexed { index, task ->
        MissionTile(task) { onComplete(index) }
        Spacer(Modifier.height(8.dp))
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF18283A)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Lock, null, tint = Mint, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(9.dp))
        Text("Your minutes reset at midnight. Make today count!", color = Color(0xFFB8DAD5), fontSize = 10.sp)
    }
}

@Composable
private fun WalletHero(balance: Int, spent: Int) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF24264B))
    ) {
        Column(
            Modifier.background(Brush.linearGradient(listOf(Color(0xFF34336C), Color(0xFF202B4C), Color(0xFF173B4A)))).padding(19.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(29.dp).clip(CircleShape).background(Color.White.copy(alpha = .12f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Timelapse, null, tint = Mint, modifier = Modifier.size(17.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text("YOUR SCREEN-TIME WALLET", color = Color.White.copy(alpha = .8f), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.weight(1f))
                Icon(Icons.Default.MoreHoriz, null, tint = Color.White.copy(alpha = .8f))
            }
            Spacer(Modifier.height(15.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$balance", color = Color.White, fontSize = 43.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.5).sp)
                Text(" min available", color = Color.White.copy(alpha = .8f), fontSize = 11.sp, modifier = Modifier.padding(start = 7.dp, bottom = 8.dp))
            }
            Spacer(Modifier.height(11.dp))
            LinearProgressIndicator(
                progress = { (balance / 120f).coerceIn(0f, 1f) },
                Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
                color = Mint, trackColor = Color.White.copy(alpha = .15f)
            )
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("$spent min used today", color = Color.White.copy(alpha = .72f), fontSize = 9.sp)
                Text("Daily goal 120 min", color = Color.White.copy(alpha = .72f), fontSize = 9.sp)
            }
        }
    }
}

@Composable
private fun MissionTile(task: Mission, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel)
            .clickable(enabled = !task.done && !task.pending, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(if (task.done) Mint.copy(alpha = .13f) else PanelRaised), contentAlignment = Alignment.Center) {
            Icon(if (task.done) Icons.Default.Check else iconFor(task.category), null, tint = if (task.done) Mint else Violet, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(task.title, color = MainText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (task.done) "Completed" else if (task.pending) "Waiting for parent" else if (task.needsApproval) task.detail + " · Approval" else task.detail,
                color = if (task.pending) Amber else Muted, fontSize = 9.sp, modifier = Modifier.padding(top = 3.dp)
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("+" + task.minutes, color = if (task.done) Mint else MainText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text("MIN", color = Muted, fontSize = 7.sp, letterSpacing = 1.sp)
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(24.dp).clip(CircleShape).background(if (task.done) Mint else if (task.pending) Amber.copy(alpha = .15f) else PanelRaised), contentAlignment = Alignment.Center) {
            Icon(
                if (task.done) Icons.Default.Check else if (task.pending) Icons.Default.Schedule else Icons.Default.Add,
                null, tint = if (task.done) Color(0xFF09221D) else if (task.pending) Amber else Muted,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun MissionList(missions: List<Mission>, onComplete: (Int) -> Unit) {
    PageTitle("Your missions", "Every little win earns you more time.")
    Spacer(Modifier.height(14.dp))
    missions.forEachIndexed { index, task ->
        MissionTile(task) { onComplete(index) }
        Spacer(Modifier.height(9.dp))
    }
}

@Composable
private fun WalletPage(balance: Int, spent: Int, missions: List<Mission>) {
    PageTitle("Your wallet", "Your minutes, earned by you.")
    Spacer(Modifier.height(14.dp))
    WalletHero(balance, spent)
    Spacer(Modifier.height(13.dp))
    PanelCard {
        Text("Today's activity", color = MainText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        WalletLine("Tasks completed", "+${missions.filter { it.done }.sumOf { it.minutes }} min", Mint)
        WalletLine("Screen time used", "-$spent min", Rose)
        WalletLine("Available balance", "$balance min", MainText)
        Spacer(Modifier.height(7.dp))
        Text("Unused minutes reset at midnight.", color = Muted, fontSize = 10.sp)
    }
}

@Composable
private fun BadgesPage() {
    PageTitle("Achievements", "Small wins add up.")
    Spacer(Modifier.height(14.dp))
    listOf("☀️" to ("Early bird" to "Completed your morning routine"), "🙌" to ("Helpful hands" to "Helped around the house"), "📚" to ("Book explorer" to "Made time for reading")).forEachIndexed { index, item ->
        PanelCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.first, fontSize = 25.sp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.second.first, color = MainText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(item.second.second, color = Muted, fontSize = 9.sp)
                }
                if (index == 0) Icon(Icons.Default.EmojiEvents, null, tint = Amber)
                else Text("LOCKED", color = Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(9.dp))
    }
}

@Composable
private fun ParentOverview(missions: List<Mission>, balance: Int, onApprovals: () -> Unit, onGrant: () -> Unit) {
    PageTitle("Family overview", "Here's how things are going today.")
    Spacer(Modifier.height(15.dp))
    PanelCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar("A")
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Alex", color = MainText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("Child profile · Android device", color = Muted, fontSize = 9.sp)
            }
            Text("$balance min", color = Mint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(14.dp))
        LinearProgressIndicator(progress = { (balance / 120f).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(6.dp).clip(CircleShape), color = Mint, trackColor = PanelRaised)
        Spacer(Modifier.height(7.dp))
        Text("Daily screen-time allowance", color = Muted, fontSize = 9.sp)
    }
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatCard("Pending", missions.count { it.pending }.toString(), "Need review", Amber, Modifier.weight(1f))
        StatCard("Completed", missions.count { it.done }.toString(), "Today's tasks", Mint, Modifier.weight(1f))
    }
    Spacer(Modifier.height(13.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Needs your attention", color = MainText, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        TextButton(onClick = onApprovals) { Text("Review all", color = Violet, fontSize = 10.sp) }
    }
    val pending = missions.withIndex().filter { it.value.pending }
    if (pending.isEmpty()) {
        PanelCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CheckCircle, null, tint = Mint)
                Spacer(Modifier.width(8.dp))
                Text("You're all caught up. No pending approvals.", color = Muted, fontSize = 10.sp)
            }
        }
    } else pending.forEach { (_, task) ->
        PanelCard {
            Text(task.title, color = MainText, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            Text("Alex · +" + task.minutes + " minutes", color = Muted, fontSize = 9.sp)
        }
        Spacer(Modifier.height(7.dp))
    }
    Spacer(Modifier.height(5.dp))
    Button(onClick = onGrant, Modifier.fillMaxWidth().height(47.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = Violet)) {
        Icon(Icons.Default.Add, null, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(7.dp))
        Text("Give 15 bonus minutes", fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ParentTasks(
    missions: List<Mission>,
    onCreate: (title: String, minutes: Int, needsApproval: Boolean) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var taskTitle by remember { mutableStateOf("") }
    var rewardMinutes by remember { mutableStateOf("10") }
    var needsApproval by remember { mutableStateOf(true) }
    PageTitle("Task library", "Manage the missions in your family.")
    Spacer(Modifier.height(14.dp))
    missions.forEach { task ->
        PanelCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(35.dp).clip(RoundedCornerShape(11.dp)).background(PanelRaised), contentAlignment = Alignment.Center) {
                    Icon(iconFor(task.category), null, tint = Violet, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(task.title, color = MainText, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                    Text(task.category + " · " + if (task.needsApproval) "Parent approval" else "Automatic", color = Muted, fontSize = 9.sp)
                }
                Text(task.minutes.toString() + " min", color = Mint, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    OutlinedButton(onClick = { showCreateDialog = true }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp), border = BorderStroke(1.dp, Line)) {
        Icon(Icons.Default.Add, null, tint = Violet)
        Spacer(Modifier.width(6.dp))
        Text("Create a task", color = MainText)
    }
    if (showCreateDialog) {
        val parsedMinutes = rewardMinutes.toIntOrNull()
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create a mission") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    OutlinedTextField(
                        value = taskTitle,
                        onValueChange = { taskTitle = it },
                        label = { Text("Task name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = rewardMinutes,
                        onValueChange = { value -> if (value.all { it.isDigit() }) rewardMinutes = value },
                        label = { Text("Reward minutes") },
                        singleLine = true
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = needsApproval, onCheckedChange = { needsApproval = it })
                        Text("Requires parent approval", color = MainText, fontSize = 12.sp)
                    }
                    Text("The task will be available in the child's mission list.", color = Muted, fontSize = 10.sp)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = taskTitle.isNotBlank() && parsedMinutes != null && parsedMinutes in 1..180,
                    onClick = {
                        onCreate(taskTitle.trim(), parsedMinutes!!, needsApproval)
                        taskTitle = ""
                        rewardMinutes = "10"
                        needsApproval = true
                        showCreateDialog = false
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ApprovalPage(missions: List<Mission>, onApprove: (Int) -> Unit) {
    PageTitle("Task approvals", "Check off the wins that need your OK.")
    Spacer(Modifier.height(14.dp))
    val pending = missions.withIndex().filter { it.value.pending }
    if (pending.isEmpty()) {
        PanelCard {
            Icon(Icons.Default.CheckCircle, null, tint = Mint, modifier = Modifier.size(27.dp))
            Spacer(Modifier.height(8.dp))
            Text("Nothing waiting right now", color = MainText, fontWeight = FontWeight.Bold)
            Text("New tasks that need your approval will show up here.", color = Muted, fontSize = 10.sp)
        }
    } else pending.forEach { (index, task) ->
        PanelCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(task.title, color = MainText, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text("Alex · " + task.category, color = Muted, fontSize = 9.sp)
                }
                Text("+" + task.minutes + " min", color = Mint, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
            Spacer(Modifier.height(11.dp))
            Button(onClick = { onApprove(index) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Color(0xFF09221D))) {
                Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Approve and award minutes", fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(9.dp))
    }
}

@Composable
private fun DevicePage(balance: Int, spent: Int) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(ScreenQuestAccessibilityService.STATE_PREFS, Context.MODE_PRIVATE) }
    val selectedPackages = remember {
        mutableStateListOf<String>().apply {
            addAll(prefs.getStringSet(ScreenQuestAccessibilityService.KEY_RESTRICTED_PACKAGES, emptySet()) ?: emptySet())
        }
    }
    val installedApps = remember {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        context.packageManager.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
            .mapNotNull { resolve ->
                val info = resolve.activityInfo ?: return@mapNotNull null
                if (info.packageName == context.packageName) return@mapNotNull null
                InstalledApp(info.packageName, info.loadLabel(context.packageManager).toString())
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }
    var serviceEnabled by remember { mutableStateOf(isScreenQuestServiceEnabled(context)) }
    val lifecycleOwner = context.findLifecycleOwner()
    DisposableEffect(lifecycleOwner) {
        if (lifecycleOwner == null) return@DisposableEffect onDispose { }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                serviceEnabled = isScreenQuestServiceEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    PageTitle("App restrictions", "Choose which apps use the screen-time wallet.")
    Spacer(Modifier.height(13.dp))
    PanelCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(PanelRaised), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Security, null, tint = Violet)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("ScreenQuest blocking service", color = MainText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(if (serviceEnabled) "Enabled on this device" else "Needs your permission", color = if (serviceEnabled) Mint else Amber, fontSize = 9.sp)
            }
            Icon(if (serviceEnabled) Icons.Default.CheckCircle else Icons.Default.Warning, null, tint = if (serviceEnabled) Mint else Amber)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "When enabled, ScreenQuest watches app switches only. It does not read screen contents, messages or typed text. Selected apps are blocked when the wallet reaches zero.",
            color = Muted, fontSize = 9.sp
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            },
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Violet)
        ) {
            Icon(Icons.Default.Settings, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(7.dp))
            Text(if (serviceEnabled) "Open Accessibility settings" else "Enable ScreenQuest service")
        }
        OutlinedButton(
            onClick = { serviceEnabled = isScreenQuestServiceEnabled(context) },
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Line)
        ) { Text("Refresh permission status", color = MainText) }
    }
    Spacer(Modifier.height(10.dp))
    PanelCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Screen-time wallet", color = MainText, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("Available time is shared by selected apps", color = Muted, fontSize = 9.sp)
            }
            Text("$balance min", color = Mint, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(5.dp))
        Text("$spent minutes used today", color = Muted, fontSize = 9.sp)
    }
    Spacer(Modifier.height(10.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Choose restricted apps", color = MainText, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Text("${selectedPackages.size} selected", color = Violet, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
    Text("Only apps selected here consume earned minutes.", color = Muted, fontSize = 9.sp, modifier = Modifier.padding(top = 3.dp, bottom = 8.dp))
    if (installedApps.isEmpty()) {
        PanelCard { Text("No launchable apps were found.", color = Muted, fontSize = 10.sp) }
    } else {
        installedApps.forEach { app ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(Panel)
                    .clickable {
                        val next = selectedPackages.toMutableSet()
                        if (!next.add(app.packageName)) next.remove(app.packageName)
                        selectedPackages.clear()
                        selectedPackages.addAll(next)
                        prefs.edit().putStringSet(ScreenQuestAccessibilityService.KEY_RESTRICTED_PACKAGES, HashSet(next)).apply()
                    }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(31.dp).clip(RoundedCornerShape(9.dp)).background(PanelRaised), contentAlignment = Alignment.Center) {
                    Text(app.label.take(1).uppercase(), color = Violet, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(app.label, color = MainText, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(app.packageName, color = Muted, fontSize = 7.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Checkbox(
                    checked = app.packageName in selectedPackages,
                    onCheckedChange = { checked ->
                        val next = selectedPackages.toMutableSet()
                        if (checked) next.add(app.packageName) else next.remove(app.packageName)
                        selectedPackages.clear()
                        selectedPackages.addAll(next)
                        prefs.edit().putStringSet(ScreenQuestAccessibilityService.KEY_RESTRICTED_PACKAGES, HashSet(next)).apply()
                    },
                    colors = CheckboxDefaults.colors(checkedColor = Violet, uncheckedColor = Muted)
                )
            }
            Spacer(Modifier.height(5.dp))
        }
    }
    Spacer(Modifier.height(8.dp))
    Text("The parent must enable the Accessibility service in Android settings. Android may show a system warning for this powerful permission.", color = Muted, fontSize = 9.sp)
}

private tailrec fun Context.findLifecycleOwner(): LifecycleOwner? = when (this) {
    is LifecycleOwner -> this
    is ContextWrapper -> baseContext.findLifecycleOwner()
    else -> null
}

private fun isScreenQuestServiceEnabled(context: Context): Boolean {
    val enabledServices = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    ) ?: return false
    val expected = ComponentName(context, ScreenQuestAccessibilityService::class.java).flattenToString()
    return enabledServices.split(':').any { it.equals(expected, ignoreCase = true) }
}

@Composable
private fun AppRule(name: String, allowed: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (allowed) Icons.Default.CheckCircle else Icons.Default.Lock, null, tint = if (allowed) Mint else Amber, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(8.dp))
        Text(name, color = Muted, fontSize = 10.sp)
    }
}

@Composable
private fun ChildNav(selected: ChildTab, onSelect: (ChildTab) -> Unit) {
    NavigationBar(containerColor = Panel, tonalElevation = 0.dp) {
        ChildTab.values().forEach { tab ->
            NavigationBarItem(
                selected = selected == tab, onClick = { onSelect(tab) },
                icon = { Icon(when (tab) {
                    ChildTab.HOME -> Icons.Default.Home
                    ChildTab.MISSIONS -> Icons.Default.Assignment
                    ChildTab.WALLET -> Icons.Default.Timelapse
                    ChildTab.BADGES -> Icons.Default.EmojiEvents
                }, null, modifier = Modifier.size(19.dp)) },
                label = { Text(tab.title, fontSize = 9.sp) },
                colors = NavigationBarItemDefaults.colors(selectedIconColor = Violet, selectedTextColor = Violet, unselectedIconColor = Muted, unselectedTextColor = Muted, indicatorColor = PanelRaised)
            )
        }
    }
}

@Composable
private fun ParentNav(selected: ParentTab, onSelect: (ParentTab) -> Unit) {
    NavigationBar(containerColor = Panel, tonalElevation = 0.dp) {
        ParentTab.values().forEach { tab ->
            NavigationBarItem(
                selected = selected == tab, onClick = { onSelect(tab) },
                icon = { Icon(when (tab) {
                    ParentTab.OVERVIEW -> Icons.Default.Home
                    ParentTab.TASKS -> Icons.Default.Assignment
                    ParentTab.APPROVALS -> Icons.Default.CheckCircle
                    ParentTab.DEVICES -> Icons.Default.Apps
                }, null, modifier = Modifier.size(19.dp)) },
                label = { Text(tab.title, fontSize = 8.sp, maxLines = 1) },
                colors = NavigationBarItemDefaults.colors(selectedIconColor = Violet, selectedTextColor = Violet, unselectedIconColor = Muted, unselectedTextColor = Muted, indicatorColor = PanelRaised)
            )
        }
    }
}

@Composable
private fun PageTitle(title: String, subtitle: String) {
    Spacer(Modifier.height(6.dp))
    Text(title, color = MainText, fontSize = 23.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.5).sp)
    Text(subtitle, color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun PanelCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(17.dp),
        colors = CardDefaults.cardColors(containerColor = Panel),
        border = BorderStroke(1.dp, Line.copy(alpha = .55f))
    ) { Column(Modifier.padding(14.dp), content = content) }
}

@Composable
private fun StatCard(title: String, value: String, caption: String, tint: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Panel).padding(13.dp)) {
        Text(title, color = Muted, fontSize = 9.sp)
        Text(value, color = tint, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 3.dp))
        Text(caption, color = Muted, fontSize = 8.sp)
    }
}

@Composable
private fun Avatar(initial: String) {
    Box(Modifier.size(39.dp).clip(CircleShape).background(Violet.copy(alpha = .2f)), contentAlignment = Alignment.Center) {
        Text(initial, color = Violet, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun WalletLine(label: String, value: String, tint: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Muted, fontSize = 10.sp)
        Text(value, color = tint, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun iconFor(category: String) = when (category) {
    "School" -> Icons.Default.MenuBook
    "Household" -> Icons.Default.Home
    else -> Icons.Default.CheckCircle
}
