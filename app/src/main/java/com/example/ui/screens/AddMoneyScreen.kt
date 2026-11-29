package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.example.data.model.DepositMethod
import com.example.data.model.GoalStatus
import com.example.data.model.SavingsGoal
import com.example.data.model.TransactionStatus
import com.example.data.model.UserAccount
import com.example.ui.components.DemoModeBanner
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.ErrorCrimsonBg
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenBg
import com.example.ui.viewmodel.ActionResultState
import com.example.util.formatRupees
import com.example.util.isValidUpiId
import com.example.util.parseRupeesToPaise

private val QUICK_AMOUNTS_RUPEES = listOf(10, 20, 50, 100, 500, 1000)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddMoneyScreen(
    account: UserAccount?,
    goals: List<SavingsGoal>,
    preselectedGoalId: String?,
    actionState: ActionResultState,
    onSubmitDeposit: (
        amountPaise: Long,
        method: DepositMethod,
        sourceLabel: String,
        note: String,
        goalId: String?,
        simulateFailure: Boolean
    ) -> Unit,
    onResetAction: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    DisposableEffect(Unit) {
        onDispose { onResetAction() }
    }

    var amountText by remember { mutableStateOf("100") }
    var selectedMethod by remember { mutableStateOf(DepositMethod.UPI_GPAY) }
    var upiHandle by remember(account?.upiId) {
        mutableStateOf(account?.upiId?.takeIf { it.isNotBlank() } ?: "saver@okicici")
    }
    var noteText by remember { mutableStateOf("") }
    val activeGoals = remember(goals) { goals.filter { it.status == GoalStatus.ACTIVE.name } }
    var selectedGoalId by remember(preselectedGoalId) { mutableStateOf(preselectedGoalId) }
    var simulateFailure by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val parsedPaise = parseRupeesToPaise(amountText)
    val isProcessing = actionState is ActionResultState.Processing

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Add Money to Gullak") },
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
                    val success = tx.status == TransactionStatus.SUCCESS.name
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (success) SuccessGreenBg else ErrorCrimsonBg
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (success) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (success) SuccessGreen else ErrorCrimson,
                                    modifier = Modifier.size(30.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = if (success) "Payment Verified & Added!" else "Payment Verification Failed",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = if (success) SuccessGreen else ErrorCrimson
                                )
                            }
                            Text(
                                text = if (success) {
                                    "${formatRupees(tx.amountPaise)} has been credited to your Digital Gullak via ${tx.paymentMethod}."
                                } else {
                                    "Your ${formatRupees(tx.amountPaise)} attempt was declined (${tx.failureReason}). Your Gullak balance was NOT credited."
                                },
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
                                    Text("Add Another")
                                }
                                OutlinedButton(onClick = onBack) {
                                    Text("Go to Dashboard")
                                }
                            }
                        }
                    }
                }

                // Amount Input & Quick Presets
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "Enter Deposit Amount",
                            style = MaterialTheme.typography.titleMedium
                        )
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = {
                                amountText = it.filter { ch -> ch.isDigit() || ch == '.' }
                                validationError = null
                            },
                            label = { Text("Amount (₹)") },
                            prefix = { Text("₹ ", fontWeight = FontWeight.Bold) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.headlineSmall.copy(fontFamily = MonoFontFamily),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("deposit_amount_input")
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            QUICK_AMOUNTS_RUPEES.forEach { preset ->
                                val selected = amountText == preset.toString()
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        amountText = preset.toString()
                                        validationError = null
                                    },
                                    label = { Text("₹$preset", fontFamily = MonoFontFamily) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.testTag("preset_amount_$preset")
                                )
                            }
                        }
                    }
                }

                // Payment Methods
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Choose Demo Payment Method",
                            style = MaterialTheme.typography.titleMedium
                        )
                        DepositMethod.entries.forEach { method ->
                            val isSelected = selectedMethod == method
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedMethod = method },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                else Color.Transparent,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) EmeraldPrimary
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = { selectedMethod = method }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(method.label, style = MaterialTheme.typography.labelLarge)
                                        Text(
                                            method.subtitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.AccountBalanceWallet,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        if (selectedMethod != DepositMethod.DEMO_WALLET) {
                            Spacer(Modifier.height(4.dp))
                            OutlinedTextField(
                                value = upiHandle,
                                onValueChange = {
                                    upiHandle = it
                                    validationError = null
                                },
                                label = { Text("UPI ID (e.g. name@okicici)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Optional Goal Allocation & Note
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
                        if (activeGoals.isNotEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Flag,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Allocate to Savings Goal (Optional)", style = MaterialTheme.typography.titleMedium)
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = selectedGoalId == null,
                                    onClick = { selectedGoalId = null },
                                    label = { Text("General Gullak") }
                                )
                                activeGoals.forEach { goal ->
                                    FilterChip(
                                        selected = selectedGoalId == goal.id,
                                        onClick = { selectedGoalId = goal.id },
                                        label = { Text(goal.title) }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = noteText,
                            onValueChange = { if (it.length <= 140) noteText = it },
                            label = { Text("Add a Note (Optional)") },
                            placeholder = { Text("e.g., Chai & snack savings") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Demo Gateway Verification Test Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Simulate Failed Payment (Demo)", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    "Test how unverified/failed payments never credit your balance.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = simulateFailure,
                                onCheckedChange = { simulateFailure = it }
                            )
                        }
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
                        if (paise == null || paise < 100L || paise > 10_000_000L) {
                            validationError = "Please enter a valid deposit amount between ₹1 and ₹1,00,000."
                            return@Button
                        }
                        if (selectedMethod != DepositMethod.DEMO_WALLET && !isValidUpiId(upiHandle)) {
                            validationError = "Please enter a valid UPI ID (e.g., name@okicici)."
                            return@Button
                        }
                        val source = if (selectedMethod == DepositMethod.DEMO_WALLET) {
                            "Demo Virtual Wallet"
                        } else {
                            upiHandle.trim()
                        }
                        onSubmitDeposit(
                            paise,
                            selectedMethod,
                            source,
                            noteText,
                            selectedGoalId,
                            simulateFailure
                        )
                    },
                    enabled = !isProcessing,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("confirm_deposit_button")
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
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (parsedPaise != null) {
                                "Verify & Add ${formatRupees(parsedPaise)}"
                            } else {
                                "Verify & Add Money"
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
