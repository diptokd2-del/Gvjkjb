package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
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

class KajPayRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        const val OWNER_ADMIN_EMAIL = "diptok647@gmail.com"
        private val BD_PHONE_REGEX = Regex("^01[3-9][0-9]{8}$")
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    fun todayDateKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    suspend fun checkIsAdminDoc(userId: String): Boolean {
        return try {
            val snap = db.collection("admins").document(userId).get().await()
            snap.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            val safeName = (user.displayName?.takeIf { it.isNotBlank() }
                ?: user.email?.substringBefore("@")
                ?: "KajPay User").take(80)
            val safeEmail = user.email?.take(120)

            if (!snap.exists()) {
                val referralCode = "KP" + uid.take(6).uppercase(Locale.US)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "pointsBalance" to 0L,
                    "totalPointsEarned" to 0L,
                    "totalWithdrawnBdt" to 0L,
                    "tasksCompletedCount" to 0L,
                    "adsWatchedCount" to 0L,
                    "dailyStreak" to 0L,
                    "referralCode" to referralCode,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updates = mapOf(
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch while observing profile" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observePlatformConfig(): Flow<PlatformConfig> = flow {
        val uid = requireUserId()
        val path = "platform_config/monetization"
        emitAll(
            db.collection("platform_config").document("monetization")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            PlatformConfig::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: PlatformConfig()
                    } else {
                        PlatformConfig()
                    }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeActiveTasks(): Flow<List<EarnTask>> = flow {
        val uid = requireUserId()
        val path = "tasks"
        emitAll(
            db.collection("tasks")
                .whereEqualTo("active", true)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        EarnTask::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeUserCompletions(userId: String): Flow<List<TaskCompletion>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch while observing completions" }
        val path = "users/$userId/completions"
        emitAll(
            db.collection("users").document(userId).collection("completions")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TaskCompletion::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeUserWithdrawals(userId: String): Flow<List<WithdrawalRequest>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch while observing withdrawals" }
        val path = "withdrawals"
        emitAll(
            db.collection("withdrawals")
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WithdrawalRequest::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    // --- Admin Streams ---

    fun observeAllTasksAdmin(): Flow<List<EarnTask>> = flow {
        val uid = requireUserId()
        val path = "tasks"
        emitAll(
            db.collection("tasks")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        EarnTask::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAllWithdrawalsAdmin(): Flow<List<WithdrawalRequest>> = flow {
        val uid = requireUserId()
        val path = "withdrawals"
        emitAll(
            db.collection("withdrawals")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WithdrawalRequest::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeRevenueEventsAdmin(): Flow<List<RevenueEvent>> = flow {
        val uid = requireUserId()
        val path = "revenue_events"
        emitAll(
            db.collection("revenue_events")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        RevenueEvent::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAllUsersAdmin(): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        val path = "users"
        emitAll(
            db.collection("users")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.totalPointsEarned }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    // --- User Mutations ---

    suspend fun claimTaskReward(
        taskId: String,
        taskTitle: String,
        taskType: TaskType,
        pointsToAward: Long,
        estimatedRevenueBdt: Double,
        pointsPerBdt: Long,
        surveyAnswer: String? = null,
        isFirestoreTask: Boolean = false,
        isDailyCheckIn: Boolean = false
    ): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            require(pointsToAward in 1L..5000L) { "Points reward out of valid range (1..5000)" }
            require(estimatedRevenueBdt in 0.0..500.0) { "Estimated revenue out of valid range" }

            val userRef = db.collection("users").document(uid)
            val completionRef = userRef.collection("completions").document()
            val revenueRef = db.collection("revenue_events").document()
            val taskRef = if (isFirestoreTask) db.collection("tasks").document(taskId) else null
            val today = todayDateKey()

            db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                if (!userSnap.exists()) {
                    throw IllegalStateException("User profile not initialized yet.")
                }

                val currentBalance = userSnap.getLong("pointsBalance") ?: 0L
                val currentEarned = userSnap.getLong("totalPointsEarned") ?: 0L
                val currentTasks = userSnap.getLong("tasksCompletedCount") ?: 0L
                val currentAds = userSnap.getLong("adsWatchedCount") ?: 0L
                val currentStreak = userSnap.getLong("dailyStreak") ?: 0L
                val lastDate = userSnap.getString("lastCheckInDate") ?: ""

                if (isDailyCheckIn && lastDate == today) {
                    throw IllegalStateException("আজকের দৈনিক বোনাস ইতিমধ্যেই নেওয়া হয়েছে!")
                }

                val taskSnap = if (taskRef != null) tx.get(taskRef) else null

                val userUpdateMap = mutableMapOf<String, Any>(
                    "pointsBalance" to (currentBalance + pointsToAward),
                    "totalPointsEarned" to (currentEarned + pointsToAward),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (taskType == TaskType.REWARDED_AD) {
                    userUpdateMap["adsWatchedCount"] = currentAds + 1L
                } else {
                    userUpdateMap["tasksCompletedCount"] = currentTasks + 1L
                }
                if (isDailyCheckIn) {
                    userUpdateMap["dailyStreak"] = currentStreak + 1L
                    userUpdateMap["lastCheckInDate"] = today
                }
                tx.update(userRef, userUpdateMap)

                val completionPayload = mapOf(
                    "userId" to uid,
                    "taskId" to taskId.take(128),
                    "taskTitle" to taskTitle.take(120),
                    "taskType" to taskType.name,
                    "pointsEarned" to pointsToAward,
                    "estimatedRevenueBdt" to estimatedRevenueBdt,
                    "surveyAnswer" to surveyAnswer?.takeIf { it.isNotBlank() }?.take(200),
                    "createdAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                tx.set(completionRef, completionPayload)

                val userRewardBdt = pointsToAward.toDouble() / pointsPerBdt.coerceAtLeast(10L).toDouble()
                val revenuePayload = mapOf(
                    "userId" to uid,
                    "sourceType" to taskType.name,
                    "taskId" to taskId.take(128),
                    "userPointsAwarded" to pointsToAward,
                    "userRewardBdt" to userRewardBdt,
                    "platformGrossRevenueBdt" to estimatedRevenueBdt,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                tx.set(revenueRef, revenuePayload)

                if (taskRef != null && taskSnap != null && taskSnap.exists()) {
                    val prevCount = taskSnap.getLong("completionCount") ?: 0L
                    tx.update(
                        taskRef,
                        mapOf(
                            "completionCount" to (prevCount + 1L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                null
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun submitWithdrawal(
        method: PayoutMethod,
        accountNumber: String,
        amountBdt: Long,
        pointsPerBdt: Long,
        minWithdrawBdt: Long
    ): Result<Unit> {
        val cleanPhone = accountNumber.trim()
        val wdRef = db.collection("withdrawals").document()
        return try {
            val uid = requireUserId()
            val user = auth.currentUser
            require(BD_PHONE_REGEX.matches(cleanPhone)) {
                "সঠিক ১১ ডিজিটের বিকাশ/নগদ নম্বর দিন (যেমন: 017XXXXXXXX)"
            }
            require(amountBdt >= minWithdrawBdt) {
                "সর্বনিম্ন উইথড্র ৳$minWithdrawBdt"
            }
            require(amountBdt <= 100000L) {
                "একবারে সর্বোচ্চ ৳100,000 উইথড্র করা যাবে"
            }

            val pointsNeeded = amountBdt * pointsPerBdt
            require(pointsNeeded >= 1000L) {
                "পয়েন্ট সংখ্যা কমপক্ষে ১০০০ হতে হবে"
            }

            val userRef = db.collection("users").document(uid)

            db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                if (!userSnap.exists()) {
                    throw IllegalStateException("ব্যবহারকারীর প্রোফাইল পাওয়া যায়নি।")
                }
                val currentBalance = userSnap.getLong("pointsBalance") ?: 0L
                val currentWithdrawn = userSnap.getLong("totalWithdrawnBdt") ?: 0L
                val userName = (userSnap.getString("displayName") ?: user?.displayName ?: "KajPay User").take(80)
                val userEmail = (userSnap.getString("email") ?: user?.email)?.takeIf { it.isNotBlank() }?.take(120)

                if (currentBalance < pointsNeeded) {
                    throw IllegalStateException("পর্যাপ্ত পয়েন্ট নেই! প্রয়োজন $pointsNeeded পয়েন্ট।")
                }

                tx.update(
                    userRef,
                    mapOf(
                        "pointsBalance" to (currentBalance - pointsNeeded),
                        "totalWithdrawnBdt" to (currentWithdrawn + amountBdt),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val wdPayload = mapOf(
                    "userId" to uid,
                    "userName" to userName,
                    "userEmail" to userEmail,
                    "method" to method.name,
                    "accountNumber" to cleanPhone,
                    "pointsDeducted" to pointsNeeded,
                    "amountBdt" to amountBdt,
                    "status" to WithdrawalStatus.PENDING.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                tx.set(wdRef, wdPayload)
                null
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, wdRef.path)
            Result.failure(e)
        }
    }

    // --- Admin Mutations ---

    suspend fun createTask(
        title: String,
        description: String,
        taskType: TaskType,
        rewardPoints: Long,
        estimatedPlatformRevenueBdt: Double,
        actionUrl: String,
        surveyQuestion: String,
        surveyOptions: List<String>,
        waitSeconds: Long
    ): Result<Unit> {
        val docRef = db.collection("tasks").document()
        return try {
            val uid = requireUserId()
            require(title.trim().length in 1..100) { "Task title must be 1..100 characters" }
            require(description.trim().length in 1..300) { "Description must be 1..300 characters" }
            require(rewardPoints in 1L..5000L) { "Reward points must be 1..5000" }
            require(estimatedPlatformRevenueBdt in 0.0..500.0) { "Revenue must be 0..500 BDT" }
            require(waitSeconds in 0L..120L) { "Wait seconds must be 0..120" }

            val cleanOptions = surveyOptions.map { it.trim() }.filter { it.isNotEmpty() }.take(6)

            val payload = mapOf(
                "title" to title.trim(),
                "description" to description.trim(),
                "taskType" to taskType.name,
                "rewardPoints" to rewardPoints,
                "estimatedPlatformRevenueBdt" to estimatedPlatformRevenueBdt,
                "actionUrl" to actionUrl.trim().takeIf { it.isNotBlank() }?.take(500),
                "surveyQuestion" to surveyQuestion.trim().takeIf { it.isNotBlank() }?.take(200),
                "surveyOptions" to cleanOptions.takeIf { it.isNotEmpty() },
                "waitSeconds" to waitSeconds,
                "active" to true,
                "completionCount" to 0L,
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun seedStarterTasks(): Result<Unit> {
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            BuiltinTasks.starterCatalog.forEachIndexed { idx, starter ->
                val ref = db.collection("tasks").document("starter_task_${idx + 1}")
                val payload = mapOf(
                    "title" to starter.title,
                    "description" to starter.description,
                    "taskType" to starter.taskType,
                    "rewardPoints" to starter.rewardPoints,
                    "estimatedPlatformRevenueBdt" to starter.estimatedPlatformRevenueBdt,
                    "actionUrl" to starter.actionUrl.takeIf { it.isNotBlank() },
                    "surveyQuestion" to starter.surveyQuestion.takeIf { it.isNotBlank() },
                    "surveyOptions" to starter.surveyOptions.takeIf { it.isNotEmpty() },
                    "waitSeconds" to starter.waitSeconds,
                    "active" to true,
                    "completionCount" to 0L,
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(ref, payload)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "tasks")
            Result.failure(e)
        }
    }

    suspend fun toggleTaskActive(taskId: String, active: Boolean): Result<Unit> {
        val path = "tasks/$taskId"
        return try {
            requireUserId()
            require(taskId.isNotBlank())
            db.collection("tasks").document(taskId)
                .update(
                    mapOf(
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(taskId: String): Result<Unit> {
        val path = "tasks/$taskId"
        return try {
            requireUserId()
            require(taskId.isNotBlank())
            db.collection("tasks").document(taskId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun processWithdrawal(
        withdrawalId: String,
        approve: Boolean,
        transactionId: String,
        adminNote: String
    ): Result<Unit> {
        val wdRef = db.collection("withdrawals").document(withdrawalId)
        return try {
            requireUserId()
            require(withdrawalId.isNotBlank())
            if (approve) {
                require(transactionId.trim().isNotEmpty()) {
                    "পেমেন্ট সম্পন্ন করতে bKash/Nagad TrxID লিখুন"
                }
            }

            db.runTransaction { tx ->
                val wdSnap = tx.get(wdRef)
                if (!wdSnap.exists()) {
                    throw IllegalStateException("Withdrawal request not found.")
                }
                val currentStatus = wdSnap.getString("status") ?: WithdrawalStatus.PENDING.name
                if (currentStatus != WithdrawalStatus.PENDING.name) {
                    throw IllegalStateException("Request already processed ($currentStatus).")
                }

                val targetUserId = wdSnap.getString("userId")
                    ?: throw IllegalStateException("Missing userId on withdrawal")
                val pointsDeducted = wdSnap.getLong("pointsDeducted") ?: 0L
                val amountBdt = wdSnap.getLong("amountBdt") ?: 0L

                val userRef = db.collection("users").document(targetUserId)
                val userSnap = if (!approve) tx.get(userRef) else null

                val updatePayload = mutableMapOf<String, Any>(
                    "status" to if (approve) WithdrawalStatus.PAID.name else WithdrawalStatus.REJECTED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                transactionId.trim().takeIf { it.isNotBlank() }?.let {
                    updatePayload["transactionId"] = it.take(64)
                }
                adminNote.trim().takeIf { it.isNotBlank() }?.let {
                    updatePayload["adminNote"] = it.take(200)
                }
                tx.update(wdRef, updatePayload)

                if (!approve && userSnap != null && userSnap.exists()) {
                    val curBalance = userSnap.getLong("pointsBalance") ?: 0L
                    val curWithdrawn = userSnap.getLong("totalWithdrawnBdt") ?: 0L
                    tx.update(
                        userRef,
                        mapOf(
                            "pointsBalance" to (curBalance + pointsDeducted),
                            "totalWithdrawnBdt" to (curWithdrawn - amountBdt).coerceAtLeast(0L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                null
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, wdRef.path)
            Result.failure(e)
        }
    }

    suspend fun savePlatformConfig(config: PlatformConfig): Result<Unit> {
        val docRef = db.collection("platform_config").document("monetization")
        return try {
            requireUserId()
            require(config.pointsPerBdt in 10L..10000L) { "Points per BDT must be 10..10000" }
            require(config.minWithdrawBdt in 10L..10000L) { "Min withdraw BDT must be 10..10000" }
            require(config.rewardedAdUnitId.trim().length in 10..100) { "Invalid Rewarded Ad Unit ID" }
            require(config.bannerAdUnitId.trim().length in 10..100) { "Invalid Banner Ad Unit ID" }
            require(config.rewardedAdPoints in 1L..1000L) { "Rewarded ad points must be 1..1000" }
            require(config.rewardedAdRevenueBdt in 0.0..100.0) { "Rewarded ad revenue must be 0..100" }

            val payload = mapOf(
                "pointsPerBdt" to config.pointsPerBdt,
                "minWithdrawBdt" to config.minWithdrawBdt,
                "rewardedAdUnitId" to config.rewardedAdUnitId.trim(),
                "bannerAdUnitId" to config.bannerAdUnitId.trim(),
                "rewardedAdPoints" to config.rewardedAdPoints,
                "rewardedAdRevenueBdt" to config.rewardedAdRevenueBdt,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    private fun logStreamErrorIfActive(
        error: Throwable,
        op: OperationType,
        path: String,
        uid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
