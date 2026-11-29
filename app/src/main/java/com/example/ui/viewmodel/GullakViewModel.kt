package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.GullakRepository
import com.example.data.model.DepositMethod
import com.example.data.model.GoalCadence
import com.example.data.model.GullakNotification
import com.example.data.model.GullakTransaction
import com.example.data.model.NotificationType
import com.example.data.model.SavingsGoal
import com.example.data.model.TransactionStatus
import com.example.data.model.TransactionType
import com.example.data.model.UiState
import com.example.data.model.UserAccount
import com.example.data.model.WithdrawalMethod
import com.example.util.formatRupees
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface ActionResultState {
    data object Idle : ActionResultState
    data class Processing(val message: String) : ActionResultState
    data class TransactionDone(val transaction: GullakTransaction) : ActionResultState
    data class MessageSuccess(val message: String) : ActionResultState
    data class Failure(val message: String) : ActionResultState
}

class GullakViewModel(
    private val repository: GullakRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _actionState = MutableStateFlow<ActionResultState>(ActionResultState.Idle)
    val actionState: StateFlow<ActionResultState> = _actionState.asStateFlow()

    init {
        viewModelScope.launch {
            val currentUser = Firebase.auth.currentUser
            if (currentUser != null && currentUser.uid == currentUserId) {
                repository.ensureUserAccountInitialized(currentUser)
            }
        }
    }

    val accountState: StateFlow<UiState<UserAccount?>> = repository.observeAccount(currentUserId)
        .map<UserAccount?, UiState<UserAccount?>> { UiState.Success(it) }
        .catch { error ->
            emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load Gullak account")))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val transactionsState: StateFlow<UiState<List<GullakTransaction>>> =
        repository.observeTransactions(currentUserId)
            .map<List<GullakTransaction>, UiState<List<GullakTransaction>>> { UiState.Success(it) }
            .catch { error ->
                emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load transactions")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val goalsState: StateFlow<UiState<List<SavingsGoal>>> =
        repository.observeGoals(currentUserId)
            .map<List<SavingsGoal>, UiState<List<SavingsGoal>>> { UiState.Success(it) }
            .catch { error ->
                emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load savings goals")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val notificationsState: StateFlow<UiState<List<GullakNotification>>> =
        repository.observeNotifications(currentUserId)
            .map<List<GullakNotification>, UiState<List<GullakNotification>>> { UiState.Success(it) }
            .catch { error ->
                emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load notifications")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    fun resetActionState() {
        _actionState.value = ActionResultState.Idle
    }

    fun submitDeposit(
        amountPaise: Long,
        method: DepositMethod,
        sourceLabel: String,
        note: String,
        goalId: String?,
        simulateFailure: Boolean,
        onSystemAlert: (String, String) -> Unit
    ) {
        if (_actionState.value is ActionResultState.Processing) return
        val clientRequestId = "dep_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        viewModelScope.launch {
            _actionState.value = ActionResultState.Processing(
                "Verifying demo payment with ${method.label}..."
            )
            delay(850L)
            val result = repository.performVerifiedDeposit(
                clientRequestId = clientRequestId,
                amountPaise = amountPaise,
                method = method,
                sourceLabel = sourceLabel,
                note = note,
                goalId = goalId,
                simulateFailure = simulateFailure
            )
            result.fold(
                onSuccess = { tx ->
                    _actionState.value = ActionResultState.TransactionDone(tx)
                    if (tx.status == TransactionStatus.SUCCESS.name) {
                        onSystemAlert(
                            "Deposit Verified!",
                            "${formatRupees(tx.amountPaise)} added to your Digital Gullak."
                        )
                    } else {
                        onSystemAlert(
                            "Payment Failed",
                            "${formatRupees(tx.amountPaise)} could not be verified. Balance unchanged."
                        )
                    }
                },
                onFailure = { error ->
                    _actionState.value = ActionResultState.Failure(
                        error.localizedMessage ?: "Unable to process deposit."
                    )
                }
            )
        }
    }

    fun submitWithdrawal(
        amountPaise: Long,
        method: WithdrawalMethod,
        destinationLabel: String,
        note: String,
        onSystemAlert: (String, String) -> Unit
    ) {
        if (_actionState.value is ActionResultState.Processing) return
        val clientRequestId = "wdr_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        viewModelScope.launch {
            _actionState.value = ActionResultState.Processing(
                "Processing demo withdrawal via ${method.label}..."
            )
            delay(850L)
            val result = repository.performWithdrawal(
                clientRequestId = clientRequestId,
                amountPaise = amountPaise,
                method = method,
                destinationLabel = destinationLabel,
                note = note
            )
            result.fold(
                onSuccess = { tx ->
                    _actionState.value = ActionResultState.TransactionDone(tx)
                    onSystemAlert(
                        "Withdrawal Successful",
                        "${formatRupees(tx.netAmountPaise)} sent to ${tx.destinationOrSource}."
                    )
                },
                onFailure = { error ->
                    _actionState.value = ActionResultState.Failure(
                        error.localizedMessage ?: "Unable to process withdrawal."
                    )
                }
            )
        }
    }

    fun createGoal(title: String, cadence: GoalCadence, targetAmountPaise: Long) {
        viewModelScope.launch {
            _actionState.value = ActionResultState.Processing("Creating savings goal...")
            val result = repository.createGoal(title, cadence, targetAmountPaise)
            _actionState.value = result.fold(
                onSuccess = { ActionResultState.MessageSuccess("Savings goal \"$title\" created!") },
                onFailure = { ActionResultState.Failure(it.localizedMessage ?: "Failed to create goal.") }
            )
        }
    }

    fun deleteGoal(goalId: String) {
        viewModelScope.launch {
            repository.deleteGoal(goalId)
        }
    }

    fun updateProfile(
        displayName: String,
        phoneNumber: String,
        upiId: String,
        bankAccountMasked: String,
        goalRemindersEnabled: Boolean,
        monthlySummaryEnabled: Boolean
    ) {
        viewModelScope.launch {
            _actionState.value = ActionResultState.Processing("Saving profile...")
            val result = repository.updateProfileAndPreferences(
                displayName = displayName,
                phoneNumber = phoneNumber,
                upiId = upiId,
                bankAccountMasked = bankAccountMasked,
                goalRemindersEnabled = goalRemindersEnabled,
                monthlySummaryEnabled = monthlySummaryEnabled
            )
            _actionState.value = result.fold(
                onSuccess = { ActionResultState.MessageSuccess("Profile & notification preferences updated.") },
                onFailure = { ActionResultState.Failure(it.localizedMessage ?: "Failed to save profile.") }
            )
        }
    }

    fun triggerGoalReminder(onSystemAlert: (String, String) -> Unit) {
        viewModelScope.launch {
            val title = "Daily Gullak Reminder"
            val msg = "Drop even ₹20 into your Gullak today to stay on track with your savings streak!"
            repository.createNotification(NotificationType.GOAL_REMINDER, title, msg)
            onSystemAlert(title, msg)
        }
    }

    fun generateMonthlySummaryNotification(
        account: UserAccount?,
        transactions: List<GullakTransaction>,
        onSystemAlert: (String, String) -> Unit
    ) {
        viewModelScope.launch {
            val deposited = transactions
                .filter { it.type == TransactionType.DEPOSIT.name && it.status == TransactionStatus.SUCCESS.name }
                .sumOf { it.amountPaise }
            val withdrawn = transactions
                .filter { it.type == TransactionType.WITHDRAWAL.name && it.status == TransactionStatus.SUCCESS.name }
                .sumOf { it.amountPaise }
            val title = "Monthly Savings Summary"
            val msg = "Total Saved: ${formatRupees(account?.balancePaise ?: 0L)} • Deposits: ${formatRupees(deposited)} • Withdrawals: ${formatRupees(withdrawn)}"
            repository.createNotification(NotificationType.MONTHLY_SUMMARY, title, msg)
            onSystemAlert(title, msg)
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            repository.markNotificationRead(notificationId)
        }
    }

    private fun unwrapFirestoreMessage(error: Throwable, fallback: String): String {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, fallback, rootError)
        return rootError.localizedMessage ?: fallback
    }

    private companion object {
        const val TAG = "GullakVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
