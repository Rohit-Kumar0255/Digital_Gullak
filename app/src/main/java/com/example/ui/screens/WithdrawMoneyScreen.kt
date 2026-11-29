package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.UserAccount
import com.example.data.model.WithdrawalMethod
import com.example.ui.components.DemoModeBanner
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.ErrorCrimsonBg
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnGoldContainer
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenBg
import com.example.ui.viewmodel.ActionResultState
import com.example.util.formatRupees
import com.example.util.isValidUpiId
import com.example.util.parseRupeesToPaise

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WithdrawMoneyScreen(
    account: UserAccount?,
    actionState: ActionResultState,
    onSubmitWithdrawal: (
        amountPaise: Long,
        method: WithdrawalMethod,
        destinationLabel: String,
        note: String
    ) -> Unit,
    onResetAction: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    DisposableEffect(Unit) {
        onDispose { onResetAction() }
    }

    val availableBalancePaise = account?.balancePaise ?: 0L
    var amountText by remember { mutableStateOf("") }
    var selectedMethod by remember { mutableStateOf(WithdrawalMethod.UPI_INSTANT) }
    var upiDestination by remember(account?.upiId) {
        mutableStateOf(account?.upiId?.takeIf { it.isNotBlank() } ?: "saver@okicici")
    }
    var bankDestination by remember(account?.bankAccountMasked) {
        mutableStateOf(account?.bankAccountMasked?.takeIf { it.isNotBlank() } ?: "HDFC Bank •••• 4821 (Demo)")
    }
    var noteText by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val parsedPaise = parseRupeesToPaise(amountText)
    val feePaise = remember(parsedPaise, selectedMethod) {
        val amt = parsedPaise ?: 0L
        when (selectedMethod) {
            WithdrawalMethod.UPI_INSTANT -> 0L
            WithdrawalMethod.BANK_IMPS -> if (amt > 50_000L) 500L else 0L
        }
    }
    val netCreditedPaise = ((parsedPaise ?: 0L) - feePaise).coerceAtLeast(0L)
    val isProcessing = actionState is ActionResultState.Processing

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Withdraw Money") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                DemoModeBanner()

                if (actionState is ActionResultState.TransactionDone) {
                    val tx = actionState.transaction
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = SuccessGreenBg)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = SuccessGreen,
                                    modifier = Modifier.size(30.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "Withdrawal Completed!",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = SuccessGreen
                                )
                            }
                            Text(
                                text = "${formatRupees(tx.netAmountPaise)} sent to ${tx.destinationOrSource}. Fee: ${formatRupees(tx.feePaise)}.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "Transaction ID: ${tx.referenceCode}",
                                style = MaterialTheme.typography.labelSmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = onResetAction,
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                                ) {
                                    Text("New Withdrawal")
                                }
                                OutlinedButton(onClick = onBack) {
                                    Text("Dashboard")
                                }
                            }
                        }
                    }
                }

                // Available Balance Pill
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Available Gullak Balance",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = formatRupees(availableBalancePaise),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                // Amount Input & Quick % Pills
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Withdrawal Amount", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = {
                                amountText = it.filter { ch -> ch.isDigit() || ch == '.' }
                                validationError = null
                            },
                            label = { Text("Enter Amount (₹)") },
                            prefix = { Text("₹ ", fontWeight = FontWeight.Bold) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.headlineSmall.copy(fontFamily = MonoFontFamily),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("withdraw_amount_input")
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("25%" to 0.25, "50%" to 0.50, "Max" to 1.0).forEach { (label, ratio) ->
                                FilterChip(
                                    selected = false,
                                    enabled = availableBalancePaise >= 100L,
                                    onClick = {
                                        val paise = (availableBalancePaise * ratio).toLong()
                                        amountText = if (paise % 100L == 0L) {
                                            (paise / 100L).toString()
                                        } else {
                                            String.format(java.util.Locale.US, "%.2f", paise / 100.0)
                                        }
                                        validationError = null
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }

                // Destination Selector
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Select Payout Destination", style = MaterialTheme.typography.titleMedium)
                        WithdrawalMethod.entries.forEach { method ->
                            val isSelected = selectedMethod == method
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedMethod = method },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                else Color.Transparent,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = { selectedMethod = method }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(method.label, style = MaterialTheme.typography.labelLarge)
                                        Text(
                                            text = "${method.feeDescription} • ${method.processingTime}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.AccountBalance,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        if (selectedMethod == WithdrawalMethod.UPI_INSTANT) {
                            OutlinedTextField(
                                value = upiDestination,
                                onValueChange = {
                                    upiDestination = it
                                    validationError = null
                                },
                                label = { Text("Verified UPI ID") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            OutlinedTextField(
                                value = bankDestination,
                                onValueChange = {
                                    bankDestination = it
                                    validationError = null
                                },
                                label = { Text("Verified Bank Account") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        OutlinedTextField(
                            value = noteText,
                            onValueChange = { if (it.length <= 140) noteText = it },
                            label = { Text("Note (Optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Fee & Processing Transparency Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = GoldContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = OnGoldContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Fee & Processing Summary",
                                style = MaterialTheme.typography.titleMedium,
                                color = OnGoldContainer
                            )
                        }
                        SummaryLine("Requested Withdrawal", formatRupees(parsedPaise ?: 0L))
                        SummaryLine("Applicable Processing Fee", formatRupees(feePaise))
                        SummaryLine("Net Amount Credited", formatRupees(netCreditedPaise))
                        SummaryLine("Estimated Processing Time", selectedMethod.processingTime)
                    }
                }

                if (validationError != null || actionState is ActionResultState.Failure) {
                    val msg = validationError ?: (actionState as ActionResultState.Failure).message
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ErrorCrimsonBg
                    ) {
                        Text(
                            text = msg,
                            color = ErrorCrimson,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                Button(
                    onClick = {
                        val paise = parsedPaise
                        if (paise == null || paise < 100L) {
                            validationError = "Minimum withdrawal is ₹1.00."
                            return@Button
                        }
                        if (paise > availableBalancePaise) {
                            validationError = "Insufficient balance. Negative balances are not permitted."
                            return@Button
                        }
                        val dest = if (selectedMethod == WithdrawalMethod.UPI_INSTANT) {
                            if (!isValidUpiId(upiDestination)) {
                                validationError = "Enter a valid UPI ID (e.g., name@okicici)."
                                return@Button
                            }
                            upiDestination.trim()
                        } else {
                            if (bankDestination.trim().length < 4) {
                                validationError = "Enter a valid bank account label."
                                return@Button
                            }
                            bankDestination.trim()
                        }
                        onSubmitWithdrawal(paise, selectedMethod, dest, noteText)
                    },
                    enabled = !isProcessing && availableBalancePaise >= 100L,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("confirm_withdraw_button")
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text((actionState as ActionResultState.Processing).message)
                    } else {
                        Text(
                            text = if (parsedPaise != null && parsedPaise > 0L) {
                                "Withdraw ${formatRupees(parsedPaise)}"
                            } else {
                                "Confirm Withdrawal"
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = OnGoldContainer.copy(alpha = 0.85f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = OnGoldContainer
        )
    }
}
