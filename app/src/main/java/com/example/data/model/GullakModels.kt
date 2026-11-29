package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class TransactionType(val label: String) {
    DEPOSIT("Deposit"),
    WITHDRAWAL("Withdrawal");

    companion object {
        fun fromRaw(raw: String?): TransactionType =
            entries.firstOrNull { it.name == raw } ?: DEPOSIT
    }
}

enum class TransactionStatus(val label: String) {
    SUCCESS("Verified"),
    FAILED("Failed");

    companion object {
        fun fromRaw(raw: String?): TransactionStatus =
            entries.firstOrNull { it.name == raw } ?: SUCCESS
    }
}

enum class GoalCadence(val label: String, val motivationalTip: String) {
    DAILY("Daily", "Small daily drops fill the deepest Gullak."),
    WEEKLY("Weekly", "Weekly consistency builds lasting financial peace."),
    MONTHLY("Monthly", "Monthly discipline turns dreams into milestones.");

    companion object {
        fun fromRaw(raw: String?): GoalCadence =
            entries.firstOrNull { it.name == raw } ?: DAILY
    }
}

enum class GoalStatus {
    ACTIVE,
    COMPLETED;

    companion object {
        fun fromRaw(raw: String?): GoalStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class NotificationType {
    DEPOSIT_SUCCESS,
    WITHDRAWAL_SUCCESS,
    PAYMENT_FAILED,
    GOAL_REMINDER,
    MONTHLY_SUMMARY;

    companion object {
        fun fromRaw(raw: String?): NotificationType =
            entries.firstOrNull { it.name == raw } ?: GOAL_REMINDER
    }
}

enum class DepositMethod(val label: String, val subtitle: String) {
    UPI_GPAY("Google Pay (UPI)", "Instant Demo UPI Verification"),
    UPI_PHONEPE("PhonePe (UPI)", "Instant Demo UPI Verification"),
    UPI_PAYTM("Paytm (UPI)", "Instant Demo UPI Verification"),
    UPI_OTHER("Other UPI ID", "Enter any virtual UPI handle"),
    DEMO_WALLET("Demo Virtual Wallet", "Sandbox top-up balance")
}

enum class WithdrawalMethod(
    val label: String,
    val processingTime: String,
    val feeDescription: String
) {
    UPI_INSTANT(
        label = "Verified UPI ID",
        processingTime = "Instant (Demo ~2 sec)",
        feeDescription = "₹0 Demo Fee"
    ),
    BANK_IMPS(
        label = "Verified Bank Account (IMPS)",
        processingTime = "2–5 mins (Demo Instant)",
        feeDescription = "₹0 up to ₹500 • ₹5 flat fee above ₹500"
    )
}

@Keep
@IgnoreExtraProperties
data class UserAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val phoneNumber: String = "",
    val upiId: String = "",
    val bankAccountMasked: String = "",
    val balancePaise: Long = 0L,
    val totalDepositedPaise: Long = 0L,
    val totalWithdrawnPaise: Long = 0L,
    val depositCount: Long = 0L,
    val goalRemindersEnabled: Boolean = true,
    val monthlySummaryEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GullakTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val referenceCode: String = "",
    val clientRequestId: String = "",
    val type: String = TransactionType.DEPOSIT.name,
    val status: String = TransactionStatus.SUCCESS.name,
    val mode: String = "DEMO_VIRTUAL",
    val amountPaise: Long = 0L,
    val feePaise: Long = 0L,
    val netAmountPaise: Long = 0L,
    val paymentMethod: String = "",
    val destinationOrSource: String = "",
    val note: String = "",
    val failureReason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavingsGoal(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val cadence: String = GoalCadence.DAILY.name,
    val targetAmountPaise: Long = 0L,
    val savedAmountPaise: Long = 0L,
    val status: String = GoalStatus.ACTIVE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GullakNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = NotificationType.GOAL_REMINDER.name,
    val title: String = "",
    val message: String = "",
    val readFlag: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
