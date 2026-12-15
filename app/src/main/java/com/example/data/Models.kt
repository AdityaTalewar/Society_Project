package com.example.data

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

enum class PaymentStatus(val label: String) {
    PAID("Paid"),
    DUE("Due"),
    OVERDUE("Overdue"),
    SUBMITTED("Pending Approval");

    companion object {
        fun fromRaw(raw: String?): PaymentStatus =
            entries.firstOrNull { it.name == raw } ?: DUE
    }
}

enum class CycleType(val label: String) {
    MONTHLY("Monthly"),
    QUARTERLY("Quarterly"),
    YEARLY("Yearly");

    companion object {
        fun fromRaw(raw: String?): CycleType =
            entries.firstOrNull { it.name == raw } ?: MONTHLY
    }
}

enum class SubscriptionCategory(val label: String) {
    COLLECTION("Member Collection"),
    UTILITY("Utility"),
    MAINTENANCE("Maintenance"),
    SUBSCRIPTION("Subscription"),
    SECURITY("Security");

    companion object {
        fun fromRaw(raw: String?): SubscriptionCategory =
            entries.firstOrNull { it.name == raw } ?: SUBSCRIPTION
    }
}

enum class CashFlowDirection(val label: String) {
    INFLOW("Inflow"),
    OUTFLOW("Outflow");

    companion object {
        fun fromRaw(raw: String?): CashFlowDirection =
            entries.firstOrNull { it.name == raw } ?: OUTFLOW
    }
}

enum class SubscriptionStatus(val label: String) {
    ACTIVE("Active"),
    PAUSED("Paused"),
    DUE("Due"),
    PAID("Paid");

    companion object {
        fun fromRaw(raw: String?): SubscriptionStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class TransactionType(val label: String) {
    COLLECTION("Collection"),
    EXPENSE("Expense"),
    SUBSCRIPTION("Subscription");

    companion object {
        fun fromRaw(raw: String?): TransactionType =
            entries.firstOrNull { it.name == raw } ?: COLLECTION
    }
}

enum class TxStatus(val label: String) {
    PAID("Paid"),
    PENDING("Pending"),
    OVERDUE("Overdue"),
    SUBMITTED("Submitted");

    companion object {
        fun fromRaw(raw: String?): TxStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class PaymentMethod(val label: String) {
    UPI("UPI"),
    BANK_TRANSFER("Bank Transfer"),
    CARD("Card"),
    CASH("Cash"),
    AUTO_DEBIT("Auto Debit");

    companion object {
        fun fromRaw(raw: String?): PaymentMethod =
            entries.firstOrNull { it.name == raw } ?: UPI
    }
}

enum class NotificationCategory(val label: String) {
    REMINDER("Reminder"),
    RECEIPT("Receipt"),
    ANNOUNCEMENT("Announcement"),
    OVERDUE("Overdue Alert");

    companion object {
        fun fromRaw(raw: String?): NotificationCategory =
            entries.firstOrNull { it.name == raw } ?: REMINDER
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val activeSocietyId: String? = null,
    val activeRole: String = "member",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserMembership(
    @DocumentId val id: String = "",
    val userId: String = "",
    val societyId: String = "",
    val societyName: String = "",
    val role: String = "member",
    val unitNumber: String = "",
    val customerId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Society(
    @DocumentId val id: String = "",
    val name: String = "",
    val joinCode: String = "",
    val adminUid: String = "",
    val adminEmail: String = "",
    val accountBalance: Double = 0.0,
    val monthlyTarget: Double = 0.0,
    val collectedThisMonth: Double = 0.0,
    val totalExpenses: Double = 0.0,
    val subscriptionOutflowMonthly: Double = 0.0,
    val currencySymbol: String = "₹",
    val memberCount: Long = 0L,
    val upiId: String? = null,
    val gatewayPaymentUrl: String? = null,
    val bankDetails: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SocietyCustomer(
    @DocumentId val id: String = "",
    val societyId: String = "",
    val adminUid: String = "",
    val memberUid: String? = null,
    val fullName: String = "",
    val unitNumber: String = "",
    val email: String = "",
    val phone: String? = null,
    val planTitle: String = "",
    val monthlyAmount: Double = 0.0,
    val billingDay: Long = 5L,
    val cycleType: String = CycleType.MONTHLY.name,
    val paymentStatus: String = PaymentStatus.DUE.name,
    val currentMonthKey: String = "",
    val lastPaidAt: Timestamp? = null,
    val reminderEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: PaymentStatus get() = PaymentStatus.fromRaw(paymentStatus)
    val parsedCycle: CycleType get() = CycleType.fromRaw(cycleType)
}

@Keep
@IgnoreExtraProperties
data class SubscriptionItem(
    @DocumentId val id: String = "",
    val societyId: String = "",
    val adminUid: String = "",
    val title: String = "",
    val category: String = SubscriptionCategory.SUBSCRIPTION.name,
    val direction: String = CashFlowDirection.OUTFLOW.name,
    val amount: Double = 0.0,
    val billingDay: Long = 5L,
    val frequency: String = CycleType.MONTHLY.name,
    val status: String = SubscriptionStatus.ACTIVE.name,
    val reminderDaysBefore: Long = 3L,
    val autoRemind: Boolean = true,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedCategory: SubscriptionCategory get() = SubscriptionCategory.fromRaw(category)
    val parsedDirection: CashFlowDirection get() = CashFlowDirection.fromRaw(direction)
    val parsedStatus: SubscriptionStatus get() = SubscriptionStatus.fromRaw(status)
    val parsedFrequency: CycleType get() = CycleType.fromRaw(frequency)
}

@Keep
@IgnoreExtraProperties
data class LedgerTransaction(
    @DocumentId val id: String = "",
    val societyId: String = "",
    val adminUid: String = "",
    val customerId: String? = null,
    val memberUid: String? = null,
    val customerName: String = "",
    val customerEmail: String = "",
    val unitNumber: String = "",
    val monthKey: String = "",
    val title: String = "",
    val txType: String = TransactionType.COLLECTION.name,
    val amount: Double = 0.0,
    val status: String = TxStatus.PAID.name,
    val paymentMethod: String = PaymentMethod.UPI.name,
    val referenceNote: String? = null,
    val paidAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedType: TransactionType get() = TransactionType.fromRaw(txType)
    val parsedStatus: TxStatus get() = TxStatus.fromRaw(status)
    val parsedMethod: PaymentMethod get() = PaymentMethod.fromRaw(paymentMethod)
}

@Keep
@IgnoreExtraProperties
data class SocietyNotification(
    @DocumentId val id: String = "",
    val societyId: String = "",
    val adminUid: String = "",
    val customerId: String? = null,
    val recipientUid: String? = null,
    val recipientEmail: String = "",
    val recipientName: String = "",
    val title: String = "",
    val message: String = "",
    val category: String = NotificationCategory.REMINDER.name,
    val amountDue: Double = 0.0,
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedCategory: NotificationCategory get() = NotificationCategory.fromRaw(category)
}

@Keep
@IgnoreExtraProperties
data class SocietyInvite(
    @DocumentId val id: String = "",
    val societyId: String = "",
    val societyName: String = "",
    val adminUid: String = "",
    val customerId: String = "",
    val email: String = "",
    val unitNumber: String = "",
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
