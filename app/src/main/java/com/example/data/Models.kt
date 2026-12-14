package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class TaskType(val labelBn: String, val labelEn: String) {
    REWARDED_AD("ভিডিও অ্যাড", "Rewarded Ad"),
    SURVEY("সার্ভে", "Survey"),
    WEBSITE_VISIT("ওয়েবসাইট ভিজিট", "Website Visit"),
    DAILY_BONUS("দৈনিক বোনাস", "Daily Bonus");

    companion object {
        fun fromRaw(raw: String?): TaskType =
            entries.firstOrNull { it.name == raw } ?: SURVEY
    }
}

enum class PayoutMethod(val displayName: String, val displayBn: String) {
    BKASH("bKash", "বিকাশ"),
    NAGAD("Nagad", "নগদ");

    companion object {
        fun fromRaw(raw: String?): PayoutMethod =
            entries.firstOrNull { it.name == raw } ?: BKASH
    }
}

enum class WithdrawalStatus(val label: String) {
    PENDING("Pending"),
    PAID("Paid"),
    REJECTED("Rejected");

    companion object {
        fun fromRaw(raw: String?): WithdrawalStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val pointsBalance: Long = 0L,
    val totalPointsEarned: Long = 0L,
    val totalWithdrawnBdt: Long = 0L,
    val tasksCompletedCount: Long = 0L,
    val adsWatchedCount: Long = 0L,
    val dailyStreak: Long = 0L,
    val lastCheckInDate: String = "",
    val referralCode: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EarnTask(
    @DocumentId val id: String = "",
    val title: String = "",
    val description: String = "",
    val taskType: String = TaskType.SURVEY.name,
    val rewardPoints: Long = 50L,
    val estimatedPlatformRevenueBdt: Double = 1.0,
    val actionUrl: String = "",
    val surveyQuestion: String = "",
    val surveyOptions: List<String> = emptyList(),
    val waitSeconds: Long = 10L,
    val active: Boolean = true,
    val completionCount: Long = 0L,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedType(): TaskType = TaskType.fromRaw(taskType)
    fun isBuiltin(): Boolean = id.startsWith("builtin_")
}

@Keep
@IgnoreExtraProperties
data class TaskCompletion(
    @DocumentId val id: String = "",
    val userId: String = "",
    val taskId: String = "",
    val taskTitle: String = "",
    val taskType: String = TaskType.SURVEY.name,
    val pointsEarned: Long = 0L,
    val estimatedRevenueBdt: Double = 0.0,
    val surveyAnswer: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun resolvedType(): TaskType = TaskType.fromRaw(taskType)
}

@Keep
@IgnoreExtraProperties
data class WithdrawalRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userName: String = "",
    val userEmail: String = "",
    val method: String = PayoutMethod.BKASH.name,
    val accountNumber: String = "",
    val pointsDeducted: Long = 0L,
    val amountBdt: Long = 0L,
    val status: String = WithdrawalStatus.PENDING.name,
    val transactionId: String = "",
    val adminNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedMethod(): PayoutMethod = PayoutMethod.fromRaw(method)
    fun resolvedStatus(): WithdrawalStatus = WithdrawalStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class RevenueEvent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sourceType: String = TaskType.REWARDED_AD.name,
    val taskId: String = "",
    val userPointsAwarded: Long = 0L,
    val userRewardBdt: Double = 0.0,
    val platformGrossRevenueBdt: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PlatformConfig(
    @DocumentId val id: String = "monetization",
    val pointsPerBdt: Long = 100L,
    val minWithdrawBdt: Long = 50L,
    val rewardedAdUnitId: String = DEFAULT_TEST_REWARDED_AD_UNIT,
    val bannerAdUnitId: String = DEFAULT_TEST_BANNER_AD_UNIT,
    val rewardedAdPoints: Long = 50L,
    val rewardedAdRevenueBdt: Double = 0.85,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        const val DEFAULT_TEST_REWARDED_AD_UNIT = "ca-app-pub-3940256099942544/5224354917"
        const val DEFAULT_TEST_BANNER_AD_UNIT = "ca-app-pub-3940256099942544/6300978111"
    }
}

object BuiltinTasks {
    val starterCatalog: List<EarnTask> = listOf(
        EarnTask(
            id = "builtin_survey_shopping",
            title = "অনলাইন শপিং সার্ভে (Quick Poll)",
            description = "মাত্র ১টি প্রশ্নের উত্তর দিয়ে তাৎক্ষণিক পয়েন্ট আয় করুন।",
            taskType = TaskType.SURVEY.name,
            rewardPoints = 80L,
            estimatedPlatformRevenueBdt = 1.60,
            surveyQuestion = "অনলাইনে কেনাকাটার সময় আপনি কোন পেমেন্ট মাধ্যম বেশি পছন্দ করেন?",
            surveyOptions = listOf("বিকাশ (bKash)", "নগদ (Nagad)", "ক্যাশ অন ডেলিভারি", "কার্ড / ব্যাংক"),
            waitSeconds = 0L,
            active = true
        ),
        EarnTask(
            id = "builtin_survey_app_habits",
            title = "ডিজিটাল রিওয়ার্ডস ফিডব্যাক",
            description = "আপনার পছন্দের টাস্ক সম্পর্কে মতামত দিন ও রিওয়ার্ড জিতুন।",
            taskType = TaskType.SURVEY.name,
            rewardPoints = 100L,
            estimatedPlatformRevenueBdt = 2.00,
            surveyQuestion = "দিনে কোন ধরনের কাজ করে আয় করতে আপনার সবচেয়ে ভালো লাগে?",
            surveyOptions = listOf("ভিডিও অ্যাড দেখা", "ছোট সার্ভে পূরণ", "ওয়েবসাইট ভিজিট", "রেফারেল শেয়ার"),
            waitSeconds = 0L,
            active = true
        ),
        EarnTask(
            id = "builtin_visit_tech_portal",
            title = "পার্টনার টেক নিউজ ভিজিট",
            description = "লিঙ্কে গিয়ে অন্তত ১০ সেকেন্ড থাকুন এবং ফিরে এসে ক্লেইম করুন।",
            taskType = TaskType.WEBSITE_VISIT.name,
            rewardPoints = 70L,
            estimatedPlatformRevenueBdt = 1.40,
            actionUrl = "https://developer.android.com",
            waitSeconds = 10L,
            active = true
        ),
        EarnTask(
            id = "builtin_visit_knowledge_hub",
            title = "স্পনসরড ব্লগ এক্সপ্লোর করুন",
            description = "ওয়েব পেজটি ১২ সেকেন্ড ভিজিট করে আপনার পয়েন্ট সংগ্রহ করুন।",
            taskType = TaskType.WEBSITE_VISIT.name,
            rewardPoints = 90L,
            estimatedPlatformRevenueBdt = 1.75,
            actionUrl = "https://www.wikipedia.org",
            waitSeconds = 12L,
            active = true
        )
    )
}
