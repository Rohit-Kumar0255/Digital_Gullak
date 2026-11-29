package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.DepositMethod
import com.example.data.model.GoalCadence
import com.example.data.model.GoalStatus
import com.example.data.model.GullakNotification
import com.example.data.model.GullakTransaction
import com.example.data.model.NotificationType
import com.example.data.model.SavingsGoal
import com.example.data.model.TransactionStatus
import com.example.data.model.TransactionType
import com.example.data.model.UserAccount
import com.example.data.model.WithdrawalMethod
import com.example.util.formatRupees
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class GullakRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Digital Gullak.")
    }

    private fun generateReferenceCode(prefix: String = "GUL"): String {
        val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        val suffix = UUID.randomUUID().toString().replace("-", "").take(6).uppercase(Locale.US)
        return "$prefix-$stamp-$suffix"
    }

    suspend fun ensureUserAccountInitialized(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val path = "users/$uid"
        return try {
            require(uid.isNotBlank()) { "Authenticated user ID is blank." }
            val userRef = db.collection("users").document(uid)
            val snapshot = userRef.get().await()
            if (!snapshot.exists()) {
                val safeName = (user.displayName?.trim()?.takeIf { it.isNotEmpty() }
                    ?: user.email?.substringBefore("@")
                    ?: "Gullak Saver").take(80)
                val safeEmail = (user.email ?: "").take(120)
                val safePhone = (user.phoneNumber ?: "").take(20)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "phoneNumber" to safePhone,
                    "upiId" to "",
                    "bankAccountMasked" to "HDFC Bank •••• 4821 (Demo)",
                    "balancePaise" to 0L,
                    "totalDepositedPaise" to 0L,
                    "totalWithdrawnPaise" to 0L,
                    "depositCount" to 0L,
                    "goalRemindersEnabled" to true,
                    "monthlySummaryEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeAccount(userId: String): Flow<UserAccount?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserAccount::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeTransactions(userId: String): Flow<List<GullakTransaction>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/transactions"
        emitAll(
            db.collection("users").document(uid).collection("transactions")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        GullakTransaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeGoals(userId: String): Flow<List<SavingsGoal>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/goals"
        emitAll(
            db.collection("users").document(uid).collection("goals")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavingsGoal::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeNotifications(userId: String): Flow<List<GullakNotification>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/notifications"
        emitAll(
            db.collection("users").document(uid).collection("notifications")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        GullakNotification::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun performVerifiedDeposit(
        clientRequestId: String,
        amountPaise: Long,
        method: DepositMethod,
        sourceLabel: String,
        note: String,
        goalId: String?,
        simulateFailure: Boolean
    ): Result<GullakTransaction> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transactions/$clientRequestId"
        return try {
            val uid = requireUserId()
            require(clientRequestId.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) { "Invalid request ID." }
            require(amountPaise in 100L..10_000_000L) {
                "Deposit amount must be between ₹1 and ₹1,00,000."
            }
            val cleanSource = sourceLabel.trim().ifBlank { method.label }.take(100)
            val cleanNote = note.trim().take(140)
            val referenceCode = generateReferenceCode("DEP")

            val userRef = db.collection("users").document(uid)
            val txRef = userRef.collection("transactions").document(clientRequestId)
            val notifRef = userRef.collection("notifications").document("notif_$clientRequestId")
            path = txRef.path

            if (simulateFailure) {
                // Failed payment verification: NEVER credit balance! Record audit log only.
                val failureReason = "Demo gateway declined verification (simulated failure)"
                val failedPayload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "referenceCode" to referenceCode,
                    "clientRequestId" to clientRequestId,
                    "type" to TransactionType.DEPOSIT.name,
                    "status" to TransactionStatus.FAILED.name,
                    "mode" to "DEMO_VIRTUAL",
                    "amountPaise" to amountPaise,
                    "feePaise" to 0L,
                    "netAmountPaise" to amountPaise,
                    "paymentMethod" to method.label,
                    "destinationOrSource" to cleanSource,
                    "failureReason" to failureReason,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanNote.isNotEmpty()) {
                    failedPayload["note"] = cleanNote
                }

                db.runTransaction { transaction ->
                    if (transaction.get(txRef).exists()) {
                        throw IllegalStateException("Duplicate deposit request ignored.")
                    }
                    transaction.set(txRef, failedPayload)
                    transaction.set(
                        notifRef,
                        mapOf(
                            "userId" to uid,
                            "type" to NotificationType.PAYMENT_FAILED.name,
                            "title" to "Deposit of ${formatRupees(amountPaise)} failed",
                            "message" to "Verification declined via ${method.label}. Your Gullak balance was not changed.",
                            "readFlag" to false,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }.await()

                return Result.success(
                    GullakTransaction(
                        id = clientRequestId,
                        userId = uid,
                        referenceCode = referenceCode,
                        clientRequestId = clientRequestId,
                        type = TransactionType.DEPOSIT.name,
                        status = TransactionStatus.FAILED.name,
                        mode = "DEMO_VIRTUAL",
                        amountPaise = amountPaise,
                        feePaise = 0L,
                        netAmountPaise = amountPaise,
                        paymentMethod = method.label,
                        destinationOrSource = cleanSource,
                        note = cleanNote,
                        failureReason = failureReason
                    )
                )
            }

            // Verified Deposit: Atomic Firestore Transaction
            val goalRef = goalId?.takeIf { it.isNotBlank() }?.let {
                userRef.collection("goals").document(it)
            }

            val txPayload = mutableMapOf<String, Any>(
                "userId" to uid,
                "referenceCode" to referenceCode,
                "clientRequestId" to clientRequestId,
                "type" to TransactionType.DEPOSIT.name,
                "status" to TransactionStatus.SUCCESS.name,
                "mode" to "DEMO_VIRTUAL",
                "amountPaise" to amountPaise,
                "feePaise" to 0L,
                "netAmountPaise" to amountPaise,
                "paymentMethod" to method.label,
                "destinationOrSource" to cleanSource,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanNote.isNotEmpty()) {
                txPayload["note"] = cleanNote
            }

            db.runTransaction { transaction ->
                val existingTx = transaction.get(txRef)
                if (existingTx.exists()) {
                    throw IllegalStateException("Duplicate deposit request prevented.")
                }

                val userSnap = transaction.get(userRef)
                if (!userSnap.exists()) {
                    throw IllegalStateException("Account ledger not initialized yet.")
                }

                val goalSnap = goalRef?.let { transaction.get(it) }

                val currentBalance = userSnap.getLong("balancePaise") ?: 0L
                val currentDeposited = userSnap.getLong("totalDepositedPaise") ?: 0L
                val currentCount = userSnap.getLong("depositCount") ?: 0L

                val newBalance = currentBalance + amountPaise
                val newDeposited = currentDeposited + amountPaise
                val newCount = currentCount + 1L

                transaction.update(
                    userRef,
                    mapOf(
                        "balancePaise" to newBalance,
                        "totalDepositedPaise" to newDeposited,
                        "depositCount" to newCount,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                transaction.set(txRef, txPayload)
                transaction.set(
                    notifRef,
                    mapOf(
                        "userId" to uid,
                        "type" to NotificationType.DEPOSIT_SUCCESS.name,
                        "title" to "${formatRupees(amountPaise)} added to Gullak",
                        "message" to "Verified via ${method.label}. Ref: $referenceCode",
                        "readFlag" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (goalRef != null && goalSnap != null && goalSnap.exists()) {
                    val status = goalSnap.getString("status") ?: GoalStatus.ACTIVE.name
                    if (status != GoalStatus.COMPLETED.name) {
                        val target = goalSnap.getLong("targetAmountPaise") ?: 0L
                        val currentSaved = goalSnap.getLong("savedAmountPaise") ?: 0L
                        val updatedSaved = (currentSaved + amountPaise).coerceAtMost(100_000_000L)
                        val updatedStatus = if (target > 0 && updatedSaved >= target) {
                            GoalStatus.COMPLETED.name
                        } else {
                            GoalStatus.ACTIVE.name
                        }
                        transaction.update(
                            goalRef,
                            mapOf(
                                "savedAmountPaise" to updatedSaved,
                                "status" to updatedStatus,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }.await()

            Result.success(
                GullakTransaction(
                    id = clientRequestId,
                    userId = uid,
                    referenceCode = referenceCode,
                    clientRequestId = clientRequestId,
                    type = TransactionType.DEPOSIT.name,
                    status = TransactionStatus.SUCCESS.name,
                    mode = "DEMO_VIRTUAL",
                    amountPaise = amountPaise,
                    feePaise = 0L,
                    netAmountPaise = amountPaise,
                    paymentMethod = method.label,
                    destinationOrSource = cleanSource,
                    note = cleanNote
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun performWithdrawal(
        clientRequestId: String,
        amountPaise: Long,
        method: WithdrawalMethod,
        destinationLabel: String,
        note: String
    ): Result<GullakTransaction> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transactions/$clientRequestId"
        return try {
            val uid = requireUserId()
            require(clientRequestId.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) { "Invalid request ID." }
            require(amountPaise in 100L..10_000_000L) {
                "Withdrawal amount must be between ₹1 and ₹1,00,000."
            }
            val cleanDest = destinationLabel.trim().take(100)
            require(cleanDest.length >= 3) { "Please provide a valid withdrawal destination." }
            val cleanNote = note.trim().take(140)

            val feePaise = when (method) {
                WithdrawalMethod.UPI_INSTANT -> 0L
                WithdrawalMethod.BANK_IMPS -> if (amountPaise > 50_000L) 500L else 0L
            }
            val netAmountPaise = amountPaise - feePaise
            require(netAmountPaise > 0L) { "Withdrawal amount must exceed applicable processing fee." }

            val referenceCode = generateReferenceCode("WDR")
            val userRef = db.collection("users").document(uid)
            val txRef = userRef.collection("transactions").document(clientRequestId)
            val notifRef = userRef.collection("notifications").document("notif_$clientRequestId")
            path = txRef.path

            val txPayload = mutableMapOf<String, Any>(
                "userId" to uid,
                "referenceCode" to referenceCode,
                "clientRequestId" to clientRequestId,
                "type" to TransactionType.WITHDRAWAL.name,
                "status" to TransactionStatus.SUCCESS.name,
                "mode" to "DEMO_VIRTUAL",
                "amountPaise" to amountPaise,
                "feePaise" to feePaise,
                "netAmountPaise" to netAmountPaise,
                "paymentMethod" to method.label,
                "destinationOrSource" to cleanDest,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanNote.isNotEmpty()) {
                txPayload["note"] = cleanNote
            }

            db.runTransaction { transaction ->
                if (transaction.get(txRef).exists()) {
                    throw IllegalStateException("Duplicate withdrawal prevented.")
                }
                val userSnap = transaction.get(userRef)
                if (!userSnap.exists()) {
                    throw IllegalStateException("Account ledger not found.")
                }
                val currentBalance = userSnap.getLong("balancePaise") ?: 0L
                val currentWithdrawn = userSnap.getLong("totalWithdrawnPaise") ?: 0L

                if (currentBalance < amountPaise) {
                    throw IllegalStateException("Insufficient Gullak balance for this withdrawal.")
                }

                val newBalance = currentBalance - amountPaise
                val newWithdrawn = currentWithdrawn + amountPaise

                transaction.update(
                    userRef,
                    mapOf(
                        "balancePaise" to newBalance,
                        "totalWithdrawnPaise" to newWithdrawn,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                transaction.set(txRef, txPayload)
                transaction.set(
                    notifRef,
                    mapOf(
                        "userId" to uid,
                        "type" to NotificationType.WITHDRAWAL_SUCCESS.name,
                        "title" to "${formatRupees(netAmountPaise)} withdrawn from Gullak",
                        "message" to "Sent to $cleanDest (${method.processingTime}). Ref: $referenceCode",
                        "readFlag" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            Result.success(
                GullakTransaction(
                    id = clientRequestId,
                    userId = uid,
                    referenceCode = referenceCode,
                    clientRequestId = clientRequestId,
                    type = TransactionType.WITHDRAWAL.name,
                    status = TransactionStatus.SUCCESS.name,
                    mode = "DEMO_VIRTUAL",
                    amountPaise = amountPaise,
                    feePaise = feePaise,
                    netAmountPaise = netAmountPaise,
                    paymentMethod = method.label,
                    destinationOrSource = cleanDest,
                    note = cleanNote
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createGoal(
        title: String,
        cadence: GoalCadence,
        targetAmountPaise: Long
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/goals"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= 60) {
                "Goal title must be 1–60 characters."
            }
            require(targetAmountPaise in 1000L..100_000_000L) {
                "Target amount must be between ₹10 and ₹10,00,000."
            }
            val goalId = "goal_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val docRef = db.collection("users").document(uid).collection("goals").document(goalId)
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "cadence" to cadence.name,
                    "targetAmountPaise" to targetAmountPaise,
                    "savedAmountPaise" to 0L,
                    "status" to GoalStatus.ACTIVE.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteGoal(goalId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/goals/$goalId"
        return try {
            val uid = requireUserId()
            require(goalId.isNotBlank())
            val docRef = db.collection("users").document(uid).collection("goals").document(goalId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfileAndPreferences(
        displayName: String,
        phoneNumber: String,
        upiId: String,
        bankAccountMasked: String,
        goalRemindersEnabled: Boolean,
        monthlySummaryEnabled: Boolean
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim()
            require(cleanName.isNotEmpty() && cleanName.length <= 80) {
                "Name must be between 1 and 80 characters."
            }
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            docRef.update(
                mapOf(
                    "displayName" to cleanName,
                    "phoneNumber" to phoneNumber.trim().take(20),
                    "upiId" to upiId.trim().take(80),
                    "bankAccountMasked" to bankAccountMasked.trim().take(80),
                    "goalRemindersEnabled" to goalRemindersEnabled,
                    "monthlySummaryEnabled" to monthlySummaryEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createNotification(
        type: NotificationType,
        title: String,
        message: String
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/notifications"
        return try {
            val uid = requireUserId()
            val notifId = "notif_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val docRef = db.collection("users").document(uid).collection("notifications").document(notifId)
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "type" to type.name,
                    "title" to title.trim().take(80),
                    "message" to message.trim().take(240),
                    "readFlag" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/notifications/$notificationId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("notifications").document(notificationId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "readFlag" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun handleFlowError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        uid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }
}
