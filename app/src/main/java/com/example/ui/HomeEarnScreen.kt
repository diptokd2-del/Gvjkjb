package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ads.AdMobBannerCard
import com.example.ads.AdMobManager
import com.example.ads.RewardedAdState
import com.example.data.BuiltinTasks
import com.example.data.EarnTask
import com.example.data.PlatformConfig
import com.example.data.TaskCompletion
import com.example.data.TaskType
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.ui.theme.KajPayBrandColors
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun HomeEarnScreen(
    viewModel: KajPayViewModel,
    adMobManager: AdMobManager,
    onShowMessage: (String) -> Unit,
    onNavigateWithdraw: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val configState by viewModel.platformConfigState.collectAsStateWithLifecycle()
    val tasksState by viewModel.activeTasksState.collectAsStateWithLifecycle()
    val completionsState by viewModel.completionsState.collectAsStateWithLifecycle()
    val adState by adMobManager.adState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val config = (configState as? UiState.Success)?.data ?: PlatformConfig()
    val profile = (profileState as? UiState.Success)?.data

    LaunchedEffect(config.rewardedAdUnitId) {
        adMobManager.loadRewardedAd(context, config.rewardedAdUnitId)
    }

    var selectedFilter by remember { mutableStateOf<TaskType?>(null) }
    var activeSurveyTask by remember { mutableStateOf<EarnTask?>(null) }
    var activeVisitTask by remember { mutableStateOf<EarnTask?>(null) }

    val firestoreTasks = (tasksState as? UiState.Success)?.data.orEmpty()
    val combinedTasks = remember(firestoreTasks) {
        if (firestoreTasks.isNotEmpty()) firestoreTasks else BuiltinTasks.starterCatalog
    }
    val filteredTasks = remember(combinedTasks, selectedFilter) {
        if (selectedFilter == null) combinedTasks
        else combinedTasks.filter { it.resolvedType() == selectedFilter }
    }

    val recentCompletions = (completionsState as? UiState.Success)?.data.orEmpty().take(5)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "wallet_hero") {
                WalletHeroCard(
                    profile = profile,
                    config = config,
                    todayKey = viewModel.todayDateKey(),
                    isBusy = isBusy,
                    onClaimDaily = { viewModel.claimDailyBonus(config) },
                    onNavigateWithdraw = onNavigateWithdraw
                )
            }

            item(key = "rewarded_ad_card") {
                RewardedAdHeroCard(
                    config = config,
                    adState = adState,
                    isBusy = isBusy,
                    onWatchAd = {
                        adMobManager.showRewardedAd(
                            context = context,
                            adUnitId = config.rewardedAdUnitId,
                            onUserEarnedReward = {
                                viewModel.recordRewardedAdWatched(config)
                            },
                            onAdNotReady = { msg ->
                                onShowMessage(msg)
                            }
                        )
                    },
                    onReloadAd = {
                        adMobManager.loadRewardedAd(context, config.rewardedAdUnitId)
                    }
                )
            }

            item(key = "task_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "আয়ের কাজসমূহ (Tasks)",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "${filteredTasks.size}টি কাজ",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = selectedFilter == null,
                                onClick = { selectedFilter = null },
                                label = { Text("সব কাজ") },
                                modifier = Modifier.testTag("filter_all_tasks")
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedFilter == TaskType.SURVEY,
                                onClick = { selectedFilter = TaskType.SURVEY },
                                label = { Text("সার্ভে") },
                                modifier = Modifier.testTag("filter_surveys")
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedFilter == TaskType.WEBSITE_VISIT,
                                onClick = { selectedFilter = TaskType.WEBSITE_VISIT },
                                label = { Text("ওয়েবসাইট ভিজিট") },
                                modifier = Modifier.testTag("filter_websites")
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedFilter == TaskType.REWARDED_AD,
                                onClick = { selectedFilter = TaskType.REWARDED_AD },
                                label = { Text("অ্যাড টাস্ক") },
                                modifier = Modifier.testTag("filter_ads")
                            )
                        }
                    }
                }
            }

            when (tasksState) {
                is UiState.Loading -> {
                    item(key = "tasks_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is UiState.Error -> {
                    item(key = "tasks_error") {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            )
                        ) {
                            Text(
                                text = (tasksState as UiState.Error).message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    if (filteredTasks.isEmpty()) {
                        item(key = "tasks_empty") {
                            EmptyTaskCard()
                        }
                    } else {
                        items(filteredTasks, key = { it.id }) { task ->
                            EarnTaskCard(
                                task = task,
                                enabled = !isBusy,
                                onStartTask = {
                                    when (task.resolvedType()) {
                                        TaskType.SURVEY -> activeSurveyTask = task
                                        TaskType.WEBSITE_VISIT -> activeVisitTask = task
                                        TaskType.REWARDED_AD -> {
                                            adMobManager.showRewardedAd(
                                                context = context,
                                                adUnitId = config.rewardedAdUnitId,
                                                onUserEarnedReward = {
                                                    viewModel.completeTask(task, config)
                                                },
                                                onAdNotReady = { msg -> onShowMessage(msg) }
                                            )
                                        }
                                        TaskType.DAILY_BONUS -> viewModel.claimDailyBonus(config)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            if (recentCompletions.isNotEmpty()) {
                item(key = "recent_header") {
                    Text(
                        text = "সাম্প্রতিক আয় (Recent Activity)",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(recentCompletions, key = { it.id }) { comp ->
                    CompletionRow(comp)
                }
            }

            item(key = "banner_ad") {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Sponsored Ad (AdMob)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        AdMobBannerCard(bannerAdUnitId = config.bannerAdUnitId)
                    }
                }
            }
        }
    }

    activeSurveyTask?.let { surveyTask ->
        SurveyDialog(
            task = surveyTask,
            isBusy = isBusy,
            onDismiss = { activeSurveyTask = null },
            onSubmit = { answer ->
                viewModel.completeTask(surveyTask, config, surveyAnswer = answer)
                activeSurveyTask = null
            }
        )
    }

    activeVisitTask?.let { visitTask ->
        WebsiteVisitDialog(
            task = visitTask,
            isBusy = isBusy,
            onOpenUrl = { url ->
                val cleanUrl = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
                try {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl))
                    context.startActivity(intent)
                } catch (_: Exception) {
                    onShowMessage("ব্রাউজার ওপেন করা যায়নি: $cleanUrl")
                }
            },
            onDismiss = { activeVisitTask = null },
            onClaim = {
                viewModel.completeTask(visitTask, config)
                activeVisitTask = null
            }
        )
    }
}

@Composable
private fun WalletHeroCard(
    profile: UserProfile?,
    config: PlatformConfig,
    todayKey: String,
    isBusy: Boolean,
    onClaimDaily: () -> Unit,
    onNavigateWithdraw: () -> Unit
) {
    val points = profile?.pointsBalance ?: 0L
    val bdtValue = points.toDouble() / config.pointsPerBdt.coerceAtLeast(10L).toDouble()
    val claimedToday = profile?.lastCheckInDate == todayKey

    Card(
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_tasks_banner),
                contentDescription = stringResource(R.string.cd_tasks_banner),
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                KajPayBrandColors.DeepForest.copy(alpha = 0.94f),
                                KajPayBrandColors.DeepForest.copy(alpha = 0.72f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "মোট ব্যালেন্স (Balance)",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = String.format(Locale.US, "৳%.2f", bdtValue),
                                style = MaterialTheme.typography.headlineLarge.copy(
                                    fontFamily = MonoFontFamily
                                ),
                                color = Color.White
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "($points Pts)",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = MonoFontFamily
                                ),
                                color = KajPayBrandColors.TakaGold,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                    }

                    Surface(
                        color = Color.White.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocalFireDepartment,
                                contentDescription = null,
                                tint = KajPayBrandColors.TakaGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "${profile?.dailyStreak ?: 0}d",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                        }
                    }
                }

                Text(
                    text = "${config.pointsPerBdt} পয়েন্ট = ৳১ • সর্বনিম্ন উইথড্র ৳${config.minWithdrawBdt}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onClaimDaily,
                        enabled = !claimedToday && !isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = KajPayBrandColors.TakaGold,
                            contentColor = Color(0xFF1F1300),
                            disabledContainerColor = Color.White.copy(alpha = 0.18f),
                            disabledContentColor = Color.White.copy(alpha = 0.7f)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("daily_bonus_button")
                    ) {
                        Icon(
                            imageVector = if (claimedToday) Icons.Filled.CheckCircle else Icons.Filled.CalendarToday,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (claimedToday) "আজ নেওয়া হয়েছে" else "দৈনিক +30 Pts",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = onNavigateWithdraw,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("hero_withdraw_button")
                    ) {
                        Text("উইথড্র")
                    }
                }
            }
        }
    }
}

@Composable
private fun RewardedAdHeroCard(
    config: PlatformConfig,
    adState: RewardedAdState,
    isBusy: Boolean,
    onWatchAd: () -> Unit,
    onReloadAd: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.secondary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayCircleFilled,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "ভিডিও অ্যাড দেখে আয় করুন",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Spacer(Modifier.height(2.dp))
                val statusLabel = when (adState) {
                    is RewardedAdState.Ready -> "AdMob ভিডিও প্রস্তুত • +${config.rewardedAdPoints} পয়েন্ট"
                    is RewardedAdState.Loading, RewardedAdState.Idle -> "AdMob ভিডিও লোড হচ্ছে..."
                    is RewardedAdState.Unavailable -> "অ্যাড পাওয়া যায়নি — রিফ্রেশ করুন"
                }
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                )
            }
            Spacer(Modifier.width(8.dp))
            if (adState is RewardedAdState.Unavailable) {
                IconButton(
                    onClick = onReloadAd,
                    modifier = Modifier.testTag("reload_rewarded_ad_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.cd_refresh)
                    )
                }
            }
            Button(
                onClick = onWatchAd,
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("watch_rewarded_ad_button")
            ) {
                Text("+${config.rewardedAdPoints} Pts")
            }
        }
    }
}

@Composable
private fun EarnTaskCard(
    task: EarnTask,
    enabled: Boolean,
    onStartTask: () -> Unit
) {
    val taskType = task.resolvedType()
    val (icon, tint, containerTint) = when (taskType) {
        TaskType.REWARDED_AD -> Triple(
            Icons.Filled.PlayCircleFilled,
            KajPayBrandColors.WarningAmber,
            MaterialTheme.colorScheme.secondaryContainer
        )
        TaskType.SURVEY -> Triple(
            Icons.Filled.Poll,
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primaryContainer
        )
        TaskType.WEBSITE_VISIT -> Triple(
            Icons.Filled.Language,
            MaterialTheme.colorScheme.tertiary,
            MaterialTheme.colorScheme.tertiaryContainer
        )
        TaskType.DAILY_BONUS -> Triple(
            Icons.Filled.Stars,
            KajPayBrandColors.TakaGold,
            MaterialTheme.colorScheme.secondaryContainer
        )
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onStartTask)
            .testTag("task_card_${task.id}")
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(containerTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = task.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = taskType.labelBn,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (taskType == TaskType.WEBSITE_VISIT && task.waitSeconds > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Timer,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "${task.waitSeconds}s",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Surface(
                color = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = "+${task.rewardPoints}",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun CompletionRow(comp: TaskCompletion) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = comp.taskTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = comp.resolvedType().labelBn,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "+${comp.pointsEarned} Pts",
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                color = KajPayBrandColors.SuccessGreen
            )
        }
    }
}

@Composable
private fun EmptyTaskCard() {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Filled.Poll,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(38.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "এই ক্যাটাগরিতে কোনো কাজ নেই",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "অন্য ফিল্টার বা ভিডিও অ্যাড দেখুন।",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SurveyDialog(
    task: EarnTask,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    val options = remember(task) {
        task.surveyOptions.ifEmpty { listOf("খুব ভালো", "মোটামুটি", "উন্নতি প্রয়োজন") }
    }
    var selected by remember { mutableStateOf(options.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(task.title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = task.surveyQuestion.ifBlank { task.description },
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(Modifier.height(4.dp))
                options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { selected = option }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected == option,
                            onClick = { selected = option }
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(option, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(selected) },
                enabled = !isBusy,
                modifier = Modifier.testTag("submit_survey_button")
            ) {
                Text("সাবমিট (+${task.rewardPoints} Pts)")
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
private fun WebsiteVisitDialog(
    task: EarnTask,
    isBusy: Boolean,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit,
    onClaim: () -> Unit
) {
    val requiredSeconds = task.waitSeconds.coerceAtLeast(5L).toInt()
    var hasOpened by remember { mutableStateOf(false) }
    var remainingSeconds by remember { mutableIntStateOf(requiredSeconds) }

    LaunchedEffect(hasOpened) {
        if (hasOpened) {
            while (remainingSeconds > 0) {
                delay(1000L)
                remainingSeconds -= 1
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(task.title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = task.description,
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedButton(
                    onClick = {
                        hasOpened = true
                        onOpenUrl(task.actionUrl.ifBlank { "https://developer.android.com" })
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("open_website_button")
                ) {
                    Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (hasOpened) "আবার ভিজিট করুন" else "ওয়েবসাইট ওপেন করুন")
                }

                if (hasOpened) {
                    val progress = (requiredSeconds - remainingSeconds).toFloat() / requiredSeconds.toFloat()
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = if (remainingSeconds > 0) {
                            "যাচাই চলছে: আর $remainingSeconds সেকেন্ড অপেক্ষা করুন..."
                        } else {
                            "ভিজিট সম্পন্ন! এখন পয়েন্ট ক্লেইম করুন।"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = if (remainingSeconds == 0) KajPayBrandColors.SuccessGreen
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onClaim,
                enabled = hasOpened && remainingSeconds == 0 && !isBusy,
                modifier = Modifier.testTag("claim_website_reward_button")
            ) {
                Text("ক্লেইম (+${task.rewardPoints} Pts)")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("বন্ধ করুন")
            }
        }
    )
}
