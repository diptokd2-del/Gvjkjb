package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.EarnTask
import com.example.data.KajPayRepository
import com.example.data.PayoutMethod
import com.example.data.PlatformConfig
import com.example.data.RevenueEvent
import com.example.data.TaskCompletion
import com.example.data.TaskType
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.WithdrawalRequest
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class KajPayViewModel(
    private val repository: KajPayRepository,
    private val currentUserId: String,
    private val currentUser: FirebaseUser,
    isBootstrappedAdmin: Boolean
) : ViewModel() {

    private val _isAdmin = MutableStateFlow(isBootstrappedAdmin)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId).toUiState("profile")

    val platformConfigState: StateFlow<UiState<PlatformConfig>> =
        repository.observePlatformConfig().toUiState("config")

    val activeTasksState: StateFlow<UiState<List<EarnTask>>> =
        repository.observeActiveTasks().toUiState("tasks")

    val completionsState: StateFlow<UiState<List<TaskCompletion>>> =
        repository.observeUserCompletions(currentUserId).toUiState("completions")

    val userWithdrawalsState: StateFlow<UiState<List<WithdrawalRequest>>> =
        repository.observeUserWithdrawals(currentUserId).toUiState("withdrawals")

    // Admin streams (observed only when admin tab is active or admin is verified)
    val adminTasksState: StateFlow<UiState<List<EarnTask>>> =
        if (isBootstrappedAdmin) {
            repository.observeAllTasksAdmin().toUiState("admin_tasks")
        } else {
            MutableStateFlow(UiState.Success(emptyList()))
        }

    val adminWithdrawalsState: StateFlow<UiState<List<WithdrawalRequest>>> =
        if (isBootstrappedAdmin) {
            repository.observeAllWithdrawalsAdmin().toUiState("admin_withdrawals")
        } else {
            MutableStateFlow(UiState.Success(emptyList()))
        }

    val adminRevenueEventsState: StateFlow<UiState<List<RevenueEvent>>> =
        if (isBootstrappedAdmin) {
            repository.observeRevenueEventsAdmin().toUiState("admin_revenue")
        } else {
            MutableStateFlow(UiState.Success(emptyList()))
        }

    val adminUsersState: StateFlow<UiState<List<UserProfile>>> =
        if (isBootstrappedAdmin) {
            repository.observeAllUsersAdmin().toUiState("admin_users")
        } else {
            MutableStateFlow(UiState.Success(emptyList()))
        }

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUser).onFailure { error ->
                _messages.tryEmit(error.localizedMessage ?: "প্রোফাইল লোড করতে সমস্যা হয়েছে")
            }
            if (!isBootstrappedAdmin) {
                val hasAdminDoc = repository.checkIsAdminDoc(currentUserId)
                if (hasAdminDoc) {
                    _isAdmin.value = true
                }
            }
        }
    }

    fun todayDateKey(): String = repository.todayDateKey()

    fun claimDailyBonus(config: PlatformConfig) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.claimTaskReward(
                taskId = "daily_checkin_${repository.todayDateKey()}",
                taskTitle = "দৈনিক চেক-ইন বোনাস",
                taskType = TaskType.DAILY_BONUS,
                pointsToAward = 30L,
                estimatedRevenueBdt = 0.0,
                pointsPerBdt = config.pointsPerBdt,
                isFirestoreTask = false,
                isDailyCheckIn = true
            )
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("+30 পয়েন্ট দৈনিক বোনাস যুক্ত হয়েছে!")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "দৈনিক বোনাস নেওয়া যায়নি")
            }
        }
    }

    fun recordRewardedAdWatched(config: PlatformConfig) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.claimTaskReward(
                taskId = "admob_rewarded_video",
                taskTitle = "AdMob রিওয়ার্ডেড ভিডিও",
                taskType = TaskType.REWARDED_AD,
                pointsToAward = config.rewardedAdPoints.coerceIn(1L, 5000L),
                estimatedRevenueBdt = config.rewardedAdRevenueBdt.coerceIn(0.0, 500.0),
                pointsPerBdt = config.pointsPerBdt,
                isFirestoreTask = false
            )
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("অভিনন্দন! +${config.rewardedAdPoints} পয়েন্ট যোগ হয়েছে।")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "পয়েন্ট যোগ করতে ব্যর্থ হয়েছে")
            }
        }
    }

    fun completeTask(
        task: EarnTask,
        config: PlatformConfig,
        surveyAnswer: String? = null
    ) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.claimTaskReward(
                taskId = task.id,
                taskTitle = task.title,
                taskType = task.resolvedType(),
                pointsToAward = task.rewardPoints.coerceIn(1L, 5000L),
                estimatedRevenueBdt = task.estimatedPlatformRevenueBdt.coerceIn(0.0, 500.0),
                pointsPerBdt = config.pointsPerBdt,
                surveyAnswer = surveyAnswer,
                isFirestoreTask = !task.isBuiltin()
            )
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("কাজ সম্পন্ন! +${task.rewardPoints} পয়েন্ট যোগ হয়েছে।")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "টাস্ক ক্লেইম করা যায়নি")
            }
        }
    }

    fun submitWithdrawal(
        method: PayoutMethod,
        accountNumber: String,
        amountBdt: Long,
        config: PlatformConfig,
        onSuccess: () -> Unit
    ) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.submitWithdrawal(
                method = method,
                accountNumber = accountNumber,
                amountBdt = amountBdt,
                pointsPerBdt = config.pointsPerBdt,
                minWithdrawBdt = config.minWithdrawBdt
            )
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("${method.displayBn} উইথড্র অনুরোধ (৳$amountBdt) সফলভাবে জমা হয়েছে!")
                onSuccess()
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "উইথড্র অনুরোধ পাঠানো যায়নি")
            }
        }
    }

    // --- Admin Actions ---

    fun createAdminTask(
        title: String,
        description: String,
        taskType: TaskType,
        rewardPoints: Long,
        estimatedRevenueBdt: Double,
        actionUrl: String,
        surveyQuestion: String,
        surveyOptions: List<String>,
        waitSeconds: Long,
        onSuccess: () -> Unit
    ) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.createTask(
                title = title,
                description = description,
                taskType = taskType,
                rewardPoints = rewardPoints,
                estimatedPlatformRevenueBdt = estimatedRevenueBdt,
                actionUrl = actionUrl,
                surveyQuestion = surveyQuestion,
                surveyOptions = surveyOptions,
                waitSeconds = waitSeconds
            )
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("নতুন টাস্ক সফলভাবে প্রকাশিত হয়েছে!")
                onSuccess()
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "টাস্ক তৈরি করা যায়নি")
            }
        }
    }

    fun seedStarterTasks() {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.seedStarterTasks()
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("৪টি স্টার্টার টাস্ক ডাটাবেজে যোগ করা হয়েছে!")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "টাস্ক যোগ করা যায়নি")
            }
        }
    }

    fun toggleTaskActive(taskId: String, active: Boolean) {
        viewModelScope.launch {
            repository.toggleTaskActive(taskId, active)
                .onSuccess {
                    _messages.tryEmit(if (active) "টাস্ক চালু করা হয়েছে" else "টাস্ক পজ করা হয়েছে")
                }
                .onFailure { err ->
                    _messages.tryEmit(err.localizedMessage ?: "আপডেট ব্যর্থ হয়েছে")
                }
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            repository.deleteTask(taskId)
                .onSuccess { _messages.tryEmit("টাস্ক ডিলিট করা হয়েছে") }
                .onFailure { err -> _messages.tryEmit(err.localizedMessage ?: "ডিলিট ব্যর্থ হয়েছে") }
        }
    }

    fun processWithdrawal(
        withdrawalId: String,
        approve: Boolean,
        transactionId: String,
        adminNote: String,
        onSuccess: () -> Unit
    ) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.processWithdrawal(
                withdrawalId = withdrawalId,
                approve = approve,
                transactionId = transactionId,
                adminNote = adminNote
            )
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit(
                    if (approve) "পেমেন্ট Paid হিসেবে আপডেট হয়েছে!"
                    else "অনুরোধ বাতিল করে পয়েন্ট ফেরত দেওয়া হয়েছে।"
                )
                onSuccess()
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "পেমেন্ট আপডেট ব্যর্থ হয়েছে")
            }
        }
    }

    fun savePlatformConfig(config: PlatformConfig) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.savePlatformConfig(config)
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("AdMob ও রেট সেটিংস সংরক্ষিত হয়েছে!")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "সেটিংস সংরক্ষণ করা যায়নি")
            }
        }
    }

    private fun <T> Flow<T>.toUiState(label: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    private companion object {
        const val TAG = "KajPayVM"
    }
}
