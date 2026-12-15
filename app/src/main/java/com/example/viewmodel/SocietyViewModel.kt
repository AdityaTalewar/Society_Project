package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CashFlowDirection
import com.example.data.CycleType
import com.example.data.LedgerTransaction
import com.example.data.NotificationCategory
import com.example.data.PaymentMethod
import com.example.data.PaymentStatus
import com.example.data.Society
import com.example.data.SocietyCustomer
import com.example.data.SocietyInvite
import com.example.data.SocietyNotification
import com.example.data.SocietyRepository
import com.example.data.SubscriptionCategory
import com.example.data.SubscriptionItem
import com.example.data.TransactionType
import com.example.data.UiState
import com.example.data.UserMembership
import com.example.data.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardBundle(
    val profile: UserProfile?,
    val memberships: List<UserMembership>,
    val pendingInvites: List<SocietyInvite>,
    val activeSociety: Society?,
    val isAdmin: Boolean,
    val customers: List<SocietyCustomer>,
    val subscriptions: List<SubscriptionItem>,
    val transactions: List<LedgerTransaction>,
    val notifications: List<SocietyNotification>
)

@OptIn(ExperimentalCoroutinesApi::class)
class SocietyViewModel(
    private val repository: SocietyRepository,
    val currentUserId: String,
    val currentUserEmail: String,
    val currentDisplayName: String
) : ViewModel() {

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    init {
        viewModelScope.launch {
            val user = Firebase.auth.currentUser
            if (user != null && user.uid == currentUserId) {
                repository.ensureUserProfile(user)
            }
        }
    }

    private val profileAndMembershipsFlow: Flow<Triple<UserProfile?, List<UserMembership>, List<SocietyInvite>>> =
        combine(
            repository.observeUserProfile(currentUserId),
            repository.observeMemberships(currentUserId),
            repository.observeInvitesByEmail(currentUserId, currentUserEmail)
        ) { profile, memberships, invites ->
            Triple(profile, memberships, invites.filter { it.status == "PENDING" })
        }

    val dashboardState: StateFlow<UiState<DashboardBundle>> = profileAndMembershipsFlow
        .flatMapLatest { (profile, memberships, pendingInvites) ->
            val selectedId = profile?.activeSocietyId?.takeIf { id ->
                memberships.any { it.societyId == id }
            } ?: memberships.firstOrNull()?.societyId

            if (selectedId.isNullOrBlank()) {
                flowOf(
                    UiState.Success(
                        DashboardBundle(
                            profile = profile,
                            memberships = memberships,
                            pendingInvites = pendingInvites,
                            activeSociety = null,
                            isAdmin = false,
                            customers = emptyList(),
                            subscriptions = emptyList(),
                            transactions = emptyList(),
                            notifications = emptyList()
                        )
                    )
                )
            } else {
                repository.observeSociety(currentUserId, selectedId)
                    .flatMapLatest { society ->
                        if (society == null) {
                            flowOf(
                                UiState.Success(
                                    DashboardBundle(
                                        profile = profile,
                                        memberships = memberships,
                                        pendingInvites = pendingInvites,
                                        activeSociety = null,
                                        isAdmin = false,
                                        customers = emptyList(),
                                        subscriptions = emptyList(),
                                        transactions = emptyList(),
                                        notifications = emptyList()
                                    )
                                )
                            )
                        } else {
                            val isAdmin = society.adminUid == currentUserId
                            if (isAdmin) {
                                combine(
                                    repository.observeAdminCustomers(currentUserId, society.id, society.adminUid),
                                    repository.observeSubscriptions(currentUserId, society.id, society.adminUid),
                                    repository.observeAdminTransactions(currentUserId, society.id, society.adminUid),
                                    repository.observeAdminNotifications(currentUserId, society.id, society.adminUid)
                                ) { customers, subs, txs, notifs ->
                                    UiState.Success(
                                        DashboardBundle(
                                            profile = profile,
                                            memberships = memberships,
                                            pendingInvites = pendingInvites,
                                            activeSociety = society,
                                            isAdmin = true,
                                            customers = customers.sortedBy { it.unitNumber },
                                            subscriptions = subs.sortedBy { it.billingDay },
                                            transactions = txs.sortedByDescending { it.createdAt?.seconds ?: 0L },
                                            notifications = notifs.sortedByDescending { it.createdAt?.seconds ?: 0L }
                                        )
                                    ) as UiState<DashboardBundle>
                                }
                            } else {
                                combine(
                                    repository.observeMyCustomerProfiles(currentUserId, society.id, currentUserEmail),
                                    repository.observeMyTransactions(currentUserId, society.id, currentUserEmail),
                                    repository.observeMyNotifications(currentUserId, society.id, currentUserEmail)
                                ) { myCusts, myTxs, myNotifs ->
                                    UiState.Success(
                                        DashboardBundle(
                                            profile = profile,
                                            memberships = memberships,
                                            pendingInvites = pendingInvites,
                                            activeSociety = society,
                                            isAdmin = false,
                                            customers = myCusts,
                                            subscriptions = emptyList(),
                                            transactions = myTxs.sortedByDescending { it.createdAt?.seconds ?: 0L },
                                            notifications = myNotifs.sortedByDescending { it.createdAt?.seconds ?: 0L }
                                        )
                                    ) as UiState<DashboardBundle>
                                }
                            }
                        }
                    }
            }
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to sync society ledger"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun showMessage(msg: String) {
        _statusMessage.value = msg
    }

    private fun runAction(
        successMsg: String? = null,
        block: suspend () -> Result<Any>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = block()
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    if (successMsg != null) _statusMessage.value = successMsg
                },
                onFailure = { err ->
                    _statusMessage.value = err.localizedMessage ?: "Action failed"
                }
            )
        }
    }

    fun createSociety(
        name: String,
        currencySymbol: String,
        initialBalance: Double,
        monthlyTarget: Double,
        adminUnit: String
    ) = runAction("Society created! Share the join code with residents.") {
        repository.createSociety(name, currencySymbol, initialBalance, monthlyTarget, adminUnit)
    }

    fun joinSocietyByCode(joinCode: String, unitNumber: String) =
        runAction("Joined society successfully!") {
            repository.joinSocietyByCode(joinCode, unitNumber)
        }

    fun acceptInvite(invite: SocietyInvite) =
        runAction("Joined ${invite.societyName}!") {
            repository.acceptInvite(invite)
        }

    fun switchSociety(membership: UserMembership) =
        runAction("Switched to ${membership.societyName}") {
            repository.setActiveSociety(membership.societyId, membership.role)
        }

    fun addCustomer(
        society: Society,
        fullName: String,
        unitNumber: String,
        email: String,
        phone: String?,
        planTitle: String,
        monthlyAmount: Double,
        billingDay: Long,
        cycleType: CycleType
    ) = runAction("Member $unitNumber added and Gmail invite created") {
        repository.addCustomer(
            society, fullName, unitNumber, email, phone, planTitle, monthlyAmount, billingDay, cycleType
        )
    }

    fun recordCustomerPayment(
        society: Society,
        customer: SocietyCustomer,
        method: PaymentMethod,
        note: String?
    ) = runAction("Marked ${customer.unitNumber} paid & sent receipt") {
        repository.recordCustomerPayment(society, customer, method, note)
    }

    fun approveSubmittedTransaction(
        society: Society,
        tx: LedgerTransaction,
        customer: SocietyCustomer?
    ) = runAction("Payment approved & society balance updated") {
        repository.approveSubmittedTransaction(society, tx, customer)
    }

    fun markCustomerStatus(societyId: String, customerId: String, status: PaymentStatus) =
        runAction("Updated status to ${status.label}") {
            repository.updateCustomerStatus(societyId, customerId, status)
        }

    fun resetMonthlyCycle(society: Society, customers: List<SocietyCustomer>) =
        runAction("Started new monthly collection cycle") {
            repository.resetMonthlyBillingCycle(society, customers)
        }

    fun addSubscription(
        society: Society,
        title: String,
        category: SubscriptionCategory,
        direction: CashFlowDirection,
        amount: Double,
        billingDay: Long,
        frequency: CycleType,
        reminderDaysBefore: Long,
        autoRemind: Boolean,
        notes: String?
    ) = runAction("Recurring plan \"$title\" added") {
        repository.addSubscription(
            society, title, category, direction, amount, billingDay, frequency, reminderDaysBefore, autoRemind, notes
        )
    }

    fun toggleSubscriptionStatus(society: Society, item: SubscriptionItem) =
        runAction("Updated subscription status") {
            repository.toggleSubscriptionStatus(society, item)
        }

    fun recordExpense(
        society: Society,
        title: String,
        amount: Double,
        txType: TransactionType,
        method: PaymentMethod,
        note: String?
    ) = runAction("Expense recorded & society balance updated") {
        repository.recordSocietyExpense(society, title, amount, txType, method, note)
    }

    fun sendNotification(
        society: Society,
        customer: SocietyCustomer,
        title: String,
        message: String,
        category: NotificationCategory
    ) = runAction("Notification sent to ${customer.fullName}") {
        repository.sendNotificationToCustomer(society, customer, title, message, category)
    }

    fun sendBulkReminders(
        society: Society,
        targets: List<SocietyCustomer>,
        title: String,
        messageTemplate: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.sendBulkReminders(society, targets, title, messageTemplate)
            _isBusy.value = false
            result.fold(
                onSuccess = { count ->
                    _statusMessage.value = "Sent $count payment reminder(s)"
                },
                onFailure = { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to send reminders"
                }
            )
        }
    }

    fun submitMyPayment(
        society: Society,
        customer: SocietyCustomer,
        method: PaymentMethod,
        referenceNote: String
    ) = runAction("Payment submitted for admin approval") {
        repository.submitCustomerPayment(society, customer, method, referenceNote)
    }

    fun updatePaymentGateway(
        society: Society,
        upiId: String,
        gatewayPaymentUrl: String,
        bankDetails: String
    ) = runAction("Payment gateway settings updated") {
        repository.updateSocietyPaymentGateway(society, upiId, gatewayPaymentUrl, bankDetails)
    }

    fun markNotificationRead(societyId: String, notificationId: String) {
        viewModelScope.launch {
            repository.markNotificationRead(societyId, notificationId)
        }
    }
}
