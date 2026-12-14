package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.EarnTask
import com.example.data.PlatformConfig
import com.example.data.RevenueEvent
import com.example.data.TaskType
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.WithdrawalRequest
import com.example.data.WithdrawalStatus
import com.example.ui.theme.KajPayBrandColors
import com.example.ui.theme.MonoFontFamily
import java.util.Locale

@Composable
fun AdminDashboardScreen(
    viewModel: KajPayViewModel,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val usersState by viewModel.adminUsersState.collectAsStateWithLifecycle()
    val revenueState by viewModel.adminRevenueEventsState.collectAsStateWithLifecycle()
    val withdrawalsState by viewModel.adminWithdrawalsState.collectAsStateWithLifecycle()
    val tasksState by viewModel.adminTasksState.collectAsStateWithLifecycle()
    val configState by viewModel.platformConfigState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val users = (usersState as? UiState.Success)?.data.orEmpty()
    val revenueEvents = (revenueState as? UiState.Success)?.data.orEmpty()
    val withdrawals = (withdrawalsState as? UiState.Success)?.data.orEmpty()
    val tasks = (tasksState as? UiState.Success)?.data.orEmpty()
    val config = (configState as? UiState.Success)?.data ?: PlatformConfig()

    val grossRevenueBdt = remember(revenueEvents) {
        revenueEvents.sumOf { it.platformGrossRevenueBdt }
    }
    val userRewardsBdt = remember(revenueEvents) {
        revenueEvents.sumOf { it.userRewardBdt }
    }
    val netProfitBdt = grossRevenueBdt - userRewardsBdt
    val adImpressions = remember(revenueEvents) {
        revenueEvents.count { it.sourceType == TaskType.REWARDED_AD.name }
    }
    val pendingWithdrawals = remember(withdrawals) {
        withdrawals.filter { it.resolvedStatus() == WithdrawalStatus.PENDING }
    }
    val pendingBdtTotal = remember(pendingWithdrawals) {
        pendingWithdrawals.sumOf { it.amountBdt }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreateTaskDialog by remember { mutableStateOf(false) }
    var activePayoutToProcess by remember { mutableStateOf<WithdrawalRequest?>(null) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "admin_analytics_hero") {
                AdminAnalyticsSection(
                    grossRevenueBdt = grossRevenueBdt,
                    userRewardsBdt = userRewardsBdt,
                    netProfitBdt = netProfitBdt,
                    totalUsers = users.size,
                    adImpressions = adImpressions,
                    pendingCount = pendingWithdrawals.size,
                    pendingBdtTotal = pendingBdtTotal
                )
            }

            item(key = "admin_subtabs") {
                val tabTitles = listOf(
                    "উইথড্র (${pendingWithdrawals.size})",
                    "টাস্ক (${tasks.size})",
                    "AdMob ও রেট"
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    tabTitles.forEachIndexed { idx, title ->
                        SegmentedButton(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = idx,
                                count = tabTitles.size
                            ),
                            modifier = Modifier.testTag("admin_tab_$idx")
                        ) {
                            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    if (withdrawals.isEmpty()) {
                        item(key = "admin_wd_empty") {
                            AdminEmptyCard("কোনো উইথড্র অনুরোধ এখনো আসেনি।")
                        }
                    } else {
                        items(withdrawals, key = { it.id }) { wd ->
                            AdminWithdrawalCard(
                                request = wd,
                                onProcessClick = { activePayoutToProcess = wd },
                                onCopyNumber = { msg -> onShowMessage(msg) }
                            )
                        }
                    }
                }
                1 -> {
                    item(key = "admin_task_actions") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { showCreateTaskDialog = true },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("admin_create_task_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("নতুন টাস্ক")
                            }
                            if (tasks.isEmpty()) {
                                OutlinedButton(
                                    onClick = { viewModel.seedStarterTasks() },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("admin_seed_tasks_button")
                                ) {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("স্টার্টার টাস্ক")
                                }
                            }
                        }
                    }

                    if (tasks.isEmpty()) {
                        item(key = "admin_tasks_empty") {
                            AdminEmptyCard("ডাটাবেজে কোনো কাস্টম টাস্ক নেই। স্টার্টার টাস্ক যোগ করুন বা নতুন তৈরি করুন।")
                        }
                    } else {
                        items(tasks, key = { it.id }) { task ->
                            AdminTaskCard(
                                task = task,
                                onToggleActive = { active ->
                                    viewModel.toggleTaskActive(task.id, active)
                                },
                                onDelete = { viewModel.deleteTask(task.id) }
                            )
                        }
                    }
                }
                2 -> {
                    item(key = "admin_admob_config") {
                        AdminMonetizationConfigCard(
                            config = config,
                            isBusy = isBusy,
                            onSave = { updated -> viewModel.savePlatformConfig(updated) }
                        )
                    }
                }
            }
        }
    }

    if (showCreateTaskDialog) {
        CreateTaskDialog(
            isBusy = isBusy,
            onDismiss = { showCreateTaskDialog = false },
            onCreate = { title, desc, type, pts, rev, url, question, options, waitSec ->
                viewModel.createAdminTask(
                    title = title,
                    description = desc,
                    taskType = type,
                    rewardPoints = pts,
                    estimatedRevenueBdt = rev,
                    actionUrl = url,
                    surveyQuestion = question,
                    surveyOptions = options,
                    waitSeconds = waitSec,
                    onSuccess = { showCreateTaskDialog = false }
                )
            }
        )
    }

    activePayoutToProcess?.let { req ->
        ProcessWithdrawalDialog(
            request = req,
            isBusy = isBusy,
            onDismiss = { activePayoutToProcess = null },
            onApprove = { trxId, note ->
                viewModel.processWithdrawal(
                    withdrawalId = req.id,
                    approve = true,
                    transactionId = trxId,
                    adminNote = note,
                    onSuccess = { activePayoutToProcess = null }
                )
            },
            onReject = { note ->
                viewModel.processWithdrawal(
                    withdrawalId = req.id,
                    approve = false,
                    transactionId = "",
                    adminNote = note,
                    onSuccess = { activePayoutToProcess = null }
                )
            }
        )
    }
}

@Composable
private fun AdminAnalyticsSection(
    grossRevenueBdt: Double,
    userRewardsBdt: Double,
    netProfitBdt: Double,
    totalUsers: Int,
    adImpressions: Int,
    pendingCount: Int,
    pendingBdtTotal: Long
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = KajPayBrandColors.DeepForest),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.TrendingUp,
                        contentDescription = null,
                        tint = KajPayBrandColors.TakaGold
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "প্ল্যাটফর্ম আয় ও প্রফিট (Owner Dashboard)",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "মোট গ্রস আয়",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                        Text(
                            text = String.format(Locale.US, "৳%.2f", grossRevenueBdt),
                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = MonoFontFamily),
                            color = Color.White
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "আনুমানিক নেট লাভ",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                        Text(
                            text = String.format(Locale.US, "৳%.2f", netProfitBdt),
                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = MonoFontFamily),
                            color = KajPayBrandColors.TakaGold
                        )
                    }
                }

                Text(
                    text = String.format(
                        Locale.US,
                        "ইউজার রিওয়ার্ড খরচ: ৳%.2f • AdMob ভিউ: %dটি",
                        userRewardsBdt,
                        adImpressions
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            KpiMiniCard(
                label = "মোট ইউজার",
                value = "$totalUsers",
                modifier = Modifier.weight(1f)
            )
            KpiMiniCard(
                label = "পেন্ডিং পেমেন্ট",
                value = "$pendingCount (৳$pendingBdtTotal)",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun KpiMiniCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun AdminWithdrawalCard(
    request: WithdrawalRequest,
    onProcessClick: () -> Unit,
    onCopyNumber: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val status = request.resolvedStatus()
    val statusColor = when (status) {
        WithdrawalStatus.PENDING -> KajPayBrandColors.WarningAmber
        WithdrawalStatus.PAID -> KajPayBrandColors.SuccessGreen
        WithdrawalStatus.REJECTED -> KajPayBrandColors.DangerRed
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = request.userName.ifBlank { "KajPay User" },
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (request.userEmail.isNotBlank()) {
                        Text(
                            text = request.userEmail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    color = statusColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = status.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${request.resolvedMethod().displayBn}: ${request.accountNumber}",
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily)
                    )
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(request.accountNumber))
                            onCopyNumber("নম্বর কপি করা হয়েছে: ${request.accountNumber}")
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "Copy number",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Text(
                    text = "৳${request.amountBdt}",
                    style = MaterialTheme.typography.headlineMedium.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (request.transactionId.isNotBlank()) {
                Text(
                    text = "TrxID: ${request.transactionId}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                    color = KajPayBrandColors.SuccessGreen
                )
            }

            if (status == WithdrawalStatus.PENDING) {
                Button(
                    onClick = onProcessClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("process_wd_${request.id}")
                ) {
                    Icon(Icons.Filled.Payments, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("পেমেন্ট সম্পন্ন / বাতিল করুন")
                }
            }
        }
    }
}

@Composable
private fun AdminTaskCard(
    task: EarnTask,
    onToggleActive: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${task.resolvedType().labelBn} • +${task.rewardPoints} Pts • আয় ৳${task.estimatedPlatformRevenueBdt} • ${task.completionCount}x",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = task.active,
                onCheckedChange = onToggleActive
            )
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Delete task",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun AdminMonetizationConfigCard(
    config: PlatformConfig,
    isBusy: Boolean,
    onSave: (PlatformConfig) -> Unit
) {
    var pointsPerBdt by remember(config.pointsPerBdt) { mutableStateOf(config.pointsPerBdt.toString()) }
    var minWithdraw by remember(config.minWithdrawBdt) { mutableStateOf(config.minWithdrawBdt.toString()) }
    var rewardedPoints by remember(config.rewardedAdPoints) { mutableStateOf(config.rewardedAdPoints.toString()) }
    var rewardedRev by remember(config.rewardedAdRevenueBdt) { mutableStateOf(config.rewardedAdRevenueBdt.toString()) }
    var rewardedAdUnit by remember(config.rewardedAdUnitId) { mutableStateOf(config.rewardedAdUnitId) }
    var bannerAdUnit by remember(config.bannerAdUnitId) { mutableStateOf(config.bannerAdUnitId) }

    LaunchedEffect(config) {
        pointsPerBdt = config.pointsPerBdt.toString()
        minWithdraw = config.minWithdrawBdt.toString()
        rewardedPoints = config.rewardedAdPoints.toString()
        rewardedRev = config.rewardedAdRevenueBdt.toString()
        rewardedAdUnit = config.rewardedAdUnitId
        bannerAdUnit = config.bannerAdUnitId
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.MonetizationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "AdMob ও পেমেন্ট রেট সেটিংস",
                    style = MaterialTheme.typography.titleLarge
                )
            }

            Text(
                text = "রিয়েল টাকা আয়ের জন্য আপনার Google AdMob অ্যাকাউন্ট থেকে তৈরি করা Rewarded ও Banner Ad Unit ID এখানে বসান।",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pointsPerBdt,
                    onValueChange = { if (it.all(Char::isDigit)) pointsPerBdt = it },
                    label = { Text("পয়েন্ট = ৳১") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = minWithdraw,
                    onValueChange = { if (it.all(Char::isDigit)) minWithdraw = it },
                    label = { Text("মিনিমাম উইথড্র (৳)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = rewardedPoints,
                    onValueChange = { if (it.all(Char::isDigit)) rewardedPoints = it },
                    label = { Text("অ্যাড রিওয়ার্ড (Pts)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = rewardedRev,
                    onValueChange = { rewardedRev = it },
                    label = { Text("প্রতি অ্যাড আয় (৳)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = rewardedAdUnit,
                onValueChange = { rewardedAdUnit = it },
                label = { Text("AdMob Rewarded Ad Unit ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = bannerAdUnit,
                onValueChange = { bannerAdUnit = it },
                label = { Text("AdMob Banner Ad Unit ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    val updated = PlatformConfig(
                        pointsPerBdt = pointsPerBdt.toLongOrNull() ?: 100L,
                        minWithdrawBdt = minWithdraw.toLongOrNull() ?: 50L,
                        rewardedAdPoints = rewardedPoints.toLongOrNull() ?: 50L,
                        rewardedAdRevenueBdt = rewardedRev.toDoubleOrNull() ?: 0.85,
                        rewardedAdUnitId = rewardedAdUnit.trim(),
                        bannerAdUnitId = bannerAdUnit.trim()
                    )
                    onSave(updated)
                },
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_admob_config_button")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("সেটিংস সেভ করুন")
            }
        }
    }
}

@Composable
private fun AdminEmptyCard(message: String) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp)
        )
    }
}

@Composable
private fun CreateTaskDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onCreate: (
        title: String,
        desc: String,
        type: TaskType,
        pts: Long,
        rev: Double,
        url: String,
        question: String,
        options: List<String>,
        waitSec: Long
    ) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(TaskType.SURVEY) }
    var pointsText by remember { mutableStateOf("80") }
    var revenueText by remember { mutableStateOf("1.50") }
    var urlText by remember { mutableStateOf("https://") }
    var questionText by remember { mutableStateOf("") }
    var optionsText by remember { mutableStateOf("হ্যাঁ, না, মাঝে মাঝে") }
    var waitSecText by remember { mutableStateOf("10") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("নতুন টাস্ক তৈরি করুন") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(TaskType.SURVEY, TaskType.WEBSITE_VISIT, TaskType.REWARDED_AD).forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = { selectedType = t },
                            label = { Text(t.labelBn) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("টাস্ক শিরোনাম") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("সংক্ষিপ্ত বিবরণ") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pointsText,
                        onValueChange = { if (it.all(Char::isDigit)) pointsText = it },
                        label = { Text("পয়েন্ট") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = revenueText,
                        onValueChange = { revenueText = it },
                        label = { Text("আয় (৳)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                if (selectedType == TaskType.WEBSITE_VISIT) {
                    OutlinedTextField(
                        value = urlText,
                        onValueChange = { urlText = it },
                        label = { Text("ওয়েবসাইট URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = waitSecText,
                        onValueChange = { if (it.all(Char::isDigit)) waitSecText = it },
                        label = { Text("অপেক্ষার সময় (সেকেন্ড)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (selectedType == TaskType.SURVEY) {
                    OutlinedTextField(
                        value = questionText,
                        onValueChange = { questionText = it },
                        label = { Text("সার্ভে প্রশ্ন") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = optionsText,
                        onValueChange = { optionsText = it },
                        label = { Text("অপশনসমূহ (কমা দিয়ে লিখুন)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onCreate(
                        title,
                        desc,
                        selectedType,
                        pointsText.toLongOrNull() ?: 50L,
                        revenueText.toDoubleOrNull() ?: 1.0,
                        if (selectedType == TaskType.WEBSITE_VISIT) urlText else "",
                        if (selectedType == TaskType.SURVEY) questionText else "",
                        if (selectedType == TaskType.SURVEY) optionsText.split(",") else emptyList(),
                        if (selectedType == TaskType.WEBSITE_VISIT) waitSecText.toLongOrNull() ?: 10L else 0L
                    )
                },
                enabled = !isBusy && title.isNotBlank() && desc.isNotBlank()
            ) {
                Text("প্রকাশ করুন")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("বাতিল")
            }
        }
    )
}

@Composable
private fun ProcessWithdrawalDialog(
    request: WithdrawalRequest,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onApprove: (String, String) -> Unit,
    onReject: (String) -> Unit
) {
    var trxId by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("${request.resolvedMethod().displayBn} পেমেন্ট: ৳${request.amountBdt}")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "নম্বর: ${request.accountNumber}\nইউজার: ${request.userName}",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = trxId,
                    onValueChange = { trxId = it },
                    label = { Text("bKash/Nagad TrxID (পেমেন্ট করলে লিখুন)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("অ্যাডমিন নোট (ঐচ্ছিক)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onApprove(trxId, note) },
                enabled = !isBusy && trxId.isNotBlank()
            ) {
                Text("Paid চিহ্নিত করুন")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = { onReject(note.ifBlank { "অবৈধ বা যাচাইয়ে ব্যর্থ" }) },
                    enabled = !isBusy,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Reject ও Refund")
                }
                TextButton(onClick = onDismiss) {
                    Text("বন্ধ")
                }
            }
        }
    )
}
