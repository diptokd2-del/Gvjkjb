package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.PayoutMethod
import com.example.data.PlatformConfig
import com.example.data.UiState
import com.example.data.WithdrawalRequest
import com.example.data.WithdrawalStatus
import com.example.ui.theme.KajPayBrandColors
import com.example.ui.theme.MonoFontFamily
import java.text.SimpleDateFormat
import java.util.Locale

private val BD_MOBILE_REGEX = Regex("^01[3-9][0-9]{8}$")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WithdrawScreen(
    viewModel: KajPayViewModel,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val configState by viewModel.platformConfigState.collectAsStateWithLifecycle()
    val withdrawalsState by viewModel.userWithdrawalsState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val config = (configState as? UiState.Success)?.data ?: PlatformConfig()
    val pointsBalance = profile?.pointsBalance ?: 0L
    val bdtBalance = pointsBalance.toDouble() / config.pointsPerBdt.coerceAtLeast(10L).toDouble()

    var selectedMethod by remember { mutableStateOf(PayoutMethod.BKASH) }
    var accountNumber by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf(config.minWithdrawBdt.toString()) }

    val parsedAmount = amountText.toLongOrNull() ?: 0L
    val pointsRequired = parsedAmount * config.pointsPerBdt
    val phoneValid = BD_MOBILE_REGEX.matches(accountNumber.trim())
    val canSubmit = !isBusy &&
        phoneValid &&
        parsedAmount >= config.minWithdrawBdt &&
        pointsBalance >= pointsRequired &&
        pointsRequired >= 1000L

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "balance_summary") {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "উইথড্রযোগ্য ব্যালেন্স",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                                Text(
                                    text = String.format(Locale.US, "৳%.2f", bdtBalance),
                                    style = MaterialTheme.typography.headlineLarge.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.primary,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = "$pointsBalance Pts",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }

                        val progress = (bdtBalance / config.minWithdrawBdt.coerceAtLeast(1L).toDouble())
                            .toFloat()
                            .coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                        Text(
                            text = if (bdtBalance >= config.minWithdrawBdt) {
                                "আপনি উইথড্র করার জন্য প্রস্তুত! (${config.pointsPerBdt} পয়েন্ট = ৳১)"
                            } else {
                                "সর্বনিম্ন ৳${config.minWithdrawBdt} (${config.minWithdrawBdt * config.pointsPerBdt} পয়েন্ট) হলে উইথড্র করতে পারবেন।"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            item(key = "withdraw_form") {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "পেমেন্ট মাধ্যম বেছে নিন",
                            style = MaterialTheme.typography.titleMedium
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            PayoutMethodCard(
                                method = PayoutMethod.BKASH,
                                accentColor = KajPayBrandColors.BkashPink,
                                softColor = KajPayBrandColors.BkashPinkSoft,
                                selected = selectedMethod == PayoutMethod.BKASH,
                                onClick = { selectedMethod = PayoutMethod.BKASH },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("select_bkash")
                            )
                            PayoutMethodCard(
                                method = PayoutMethod.NAGAD,
                                accentColor = KajPayBrandColors.NagadOrange,
                                softColor = KajPayBrandColors.NagadOrangeSoft,
                                selected = selectedMethod == PayoutMethod.NAGAD,
                                onClick = { selectedMethod = PayoutMethod.NAGAD },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("select_nagad")
                            )
                        }

                        OutlinedTextField(
                            value = accountNumber,
                            onValueChange = { input ->
                                if (input.length <= 11 && input.all { it.isDigit() }) {
                                    accountNumber = input
                                }
                            },
                            label = { Text("${selectedMethod.displayBn} (${selectedMethod.displayName}) পার্সোনাল নম্বর") },
                            placeholder = { Text("017XXXXXXXX") },
                            leadingIcon = {
                                Icon(Icons.Filled.PhoneAndroid, contentDescription = null)
                            },
                            supportingText = {
                                if (accountNumber.isNotEmpty() && !phoneValid) {
                                    Text(
                                        text = "সঠিক ১১ ডিজিটের বাংলাদেশি নম্বর দিন (013-019 দিয়ে শুরু)",
                                        color = MaterialTheme.colorScheme.error
                                    )
                                } else {
                                    Text("সঠিক পার্সোনাল ${selectedMethod.displayBn} নম্বর যাচাই করে দিন")
                                }
                            },
                            isError = accountNumber.isNotEmpty() && !phoneValid,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("withdraw_phone_input")
                        )

                        Text(
                            text = "টাকার পরিমাণ (BDT)",
                            style = MaterialTheme.typography.labelLarge
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(50L, 100L, 200L, 500L).forEach { preset ->
                                FilterChip(
                                    selected = parsedAmount == preset,
                                    onClick = { amountText = preset.toString() },
                                    label = { Text("৳$preset") },
                                    modifier = Modifier.testTag("preset_amount_$preset")
                                )
                            }
                        }

                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { input ->
                                if (input.length <= 6 && input.all { it.isDigit() }) {
                                    amountText = input
                                }
                            },
                            label = { Text("কত টাকা উইথড্র করবেন (৳)") },
                            leadingIcon = {
                                Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null)
                            },
                            supportingText = {
                                Text("প্রয়োজনীয় পয়েন্ট: $pointsRequired Pts • সর্বনিম্ন ৳${config.minWithdrawBdt}")
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("withdraw_amount_input")
                        )

                        Button(
                            onClick = {
                                if (!phoneValid) {
                                    onShowMessage("সঠিক ১১ ডিজিটের মোবাইল নম্বর দিন")
                                    return@Button
                                }
                                viewModel.submitWithdrawal(
                                    method = selectedMethod,
                                    accountNumber = accountNumber,
                                    amountBdt = parsedAmount,
                                    config = config,
                                    onSuccess = { accountNumber = "" }
                                )
                            },
                            enabled = canSubmit,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("submit_withdraw_button")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text("${selectedMethod.displayBn}-এ ৳$parsedAmount উইথড্র করুন")
                            }
                        }
                    }
                }
            }

            item(key = "history_header") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "উইথড্র হিস্ট্রি (Payout History)",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            }

            when (withdrawalsState) {
                is UiState.Loading -> {
                    item(key = "wd_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is UiState.Error -> {
                    item(key = "wd_error") {
                        Text(
                            text = (withdrawalsState as UiState.Error).message,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                is UiState.Success -> {
                    val items = (withdrawalsState as UiState.Success<List<WithdrawalRequest>>).data
                    if (items.isEmpty()) {
                        item(key = "wd_empty") {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "এখনো কোনো উইথড্র অনুরোধ পাঠানো হয়নি।",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        }
                    } else {
                        items(items, key = { it.id }) { req ->
                            WithdrawalHistoryCard(req)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PayoutMethodCard(
    method: PayoutMethod,
    accentColor: Color,
    softColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) softColor else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        ),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        ),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(accentColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = method.displayName.take(1),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = method.displayBn,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color(0xFF1F1F1F)
                    )
                    Text(
                        text = method.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF555555)
                    )
                }
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun WithdrawalHistoryCard(request: WithdrawalRequest) {
    val method = request.resolvedMethod()
    val status = request.resolvedStatus()
    val statusColor = when (status) {
        WithdrawalStatus.PENDING -> KajPayBrandColors.WarningAmber
        WithdrawalStatus.PAID -> KajPayBrandColors.SuccessGreen
        WithdrawalStatus.REJECTED -> KajPayBrandColors.DangerRed
    }
    val dateStr = remember(request.createdAt) {
        request.createdAt?.toDate()?.let {
            SimpleDateFormat("dd MMM, hh:mm a", Locale.US).format(it)
        } ?: "Just now"
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${method.displayBn} • ${request.accountNumber}",
                    style = MaterialTheme.typography.titleMedium
                )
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
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "৳${request.amountBdt} (${request.pointsDeducted} Pts)",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = dateStr,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (request.transactionId.isNotBlank()) {
                Text(
                    text = "TrxID: ${request.transactionId}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                    color = KajPayBrandColors.SuccessGreen
                )
            }
            if (request.adminNote.isNotBlank()) {
                Text(
                    text = "Note: ${request.adminNote}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
