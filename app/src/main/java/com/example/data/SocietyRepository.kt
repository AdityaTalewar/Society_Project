package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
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

class SocietyRepository(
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
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun currentMonthKey(): String {
        return SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
    }

    private fun generateJoinCode(name: String): String {
        val prefix = name.uppercase(Locale.US).filter { it.isLetterOrDigit() }.take(3).padEnd(3, 'S')
        val digits = ((100..999).random()).toString()
        return "$prefix$digits"
    }

    private fun <T> Flow<T>.logFirestoreErrors(
        uid: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    // --- PROFILE & ONBOARDING ---

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            val email = (user.email ?: "member@gmail.com").trim().lowercase(Locale.US)
            val displayName = (user.displayName?.takeIf { it.isNotBlank() }
                ?: email.substringBefore("@")).take(80)
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName,
                    "email" to email,
                    "activeRole" to "member",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "displayName" to displayName,
                        "email" to email,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        require(uid.isNotBlank()) { "UID required" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap -> snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    fun observeMemberships(uid: String): Flow<List<UserMembership>> = flow {
        require(uid.isNotBlank()) { "UID required" }
        val path = "users/$uid/memberships"
        emitAll(
            db.collection("users").document(uid).collection("memberships")
                .snapshots()
                .map { snap -> snap.toObjects(UserMembership::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeInvitesByEmail(uid: String, email: String): Flow<List<SocietyInvite>> = flow {
        val cleanEmail = email.trim().lowercase(Locale.US)
        val path = "invites"
        emitAll(
            db.collection("invites")
                .whereEqualTo("email", cleanEmail)
                .snapshots()
                .map { snap -> snap.toObjects(SocietyInvite::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun setActiveSociety(societyId: String, role: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            require(role == "admin" || role == "member") { "Invalid role" }
            path = "users/$uid"
            db.collection("users").document(uid)
                .update(
                    mapOf(
                        "activeSocietyId" to societyId,
                        "activeRole" to role,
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

    suspend fun createSociety(
        name: String,
        currencySymbol: String,
        initialBalance: Double,
        monthlyTarget: Double,
        adminUnit: String
    ): Result<String> {
        var path = "societies"
        return try {
            val user = auth.currentUser ?: error("Sign in required")
            val uid = user.uid
            val cleanName = name.trim()
            require(cleanName.length in 2..80) { "Society name must be 2 to 80 characters" }
            require(initialBalance >= 0.0) { "Initial balance cannot be negative" }
            require(monthlyTarget >= 0.0) { "Monthly target cannot be negative" }
            val cleanCurrency = currencySymbol.trim().ifEmpty { "₹" }.take(4)
            val cleanUnit = adminUnit.trim().ifEmpty { "OFFICE" }.take(24)
            val email = (user.email ?: "admin@gmail.com").trim().lowercase(Locale.US)
            val displayName = (user.displayName?.takeIf { it.isNotBlank() } ?: email.substringBefore("@")).take(80)

            val societyRef = db.collection("societies").document()
            val societyId = societyRef.id
            val joinCode = generateJoinCode(cleanName)
            path = societyRef.path

            val societyPayload = mapOf(
                "name" to cleanName,
                "joinCode" to joinCode,
                "adminUid" to uid,
                "adminEmail" to email,
                "accountBalance" to initialBalance,
                "monthlyTarget" to monthlyTarget,
                "collectedThisMonth" to 0.0,
                "totalExpenses" to 0.0,
                "subscriptionOutflowMonthly" to 0.0,
                "currencySymbol" to cleanCurrency,
                "memberCount" to 1L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            societyRef.set(societyPayload).await()

            val joinCodePayload = mapOf(
                "societyId" to societyId,
                "societyName" to cleanName,
                "adminUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("joinCodes").document(joinCode).set(joinCodePayload).await()

            val memberPayload = mapOf(
                "userId" to uid,
                "societyId" to societyId,
                "adminUid" to uid,
                "displayName" to displayName,
                "email" to email,
                "unitNumber" to cleanUnit,
                "role" to "admin",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            societyRef.collection("members").document(uid).set(memberPayload).await()

            val membershipPayload = mapOf(
                "userId" to uid,
                "societyId" to societyId,
                "societyName" to cleanName,
                "role" to "admin",
                "unitNumber" to cleanUnit,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid).collection("memberships").document(societyId)
                .set(membershipPayload).await()

            db.collection("users").document(uid).update(
                mapOf(
                    "activeSocietyId" to societyId,
                    "activeRole" to "admin",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(societyId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinSocietyByCode(joinCodeInput: String, unitNumberInput: String): Result<String> {
        var path = "joinCodes"
        return try {
            val user = auth.currentUser ?: error("Sign in required")
            val uid = user.uid
            val code = joinCodeInput.trim().uppercase(Locale.US)
            require(code.length in 4..16 && code.all { it.isLetterOrDigit() }) {
                "Enter a valid alphanumeric society code (4-16 characters)"
            }
            val unitNumber = unitNumberInput.trim().ifEmpty { "UNIT-1" }.take(24)
            val email = (user.email ?: "member@gmail.com").trim().lowercase(Locale.US)
            val displayName = (user.displayName?.takeIf { it.isNotBlank() } ?: email.substringBefore("@")).take(80)

            path = "joinCodes/$code"
            val codeDoc = db.collection("joinCodes").document(code).get().await()
            if (!codeDoc.exists()) {
                return Result.failure(IllegalArgumentException("No society found for code \"$code\""))
            }
            val societyId = codeDoc.getString("societyId") ?: error("Invalid join code record")
            val societyName = codeDoc.getString("societyName") ?: "Society"
            val adminUid = codeDoc.getString("adminUid") ?: error("Missing society admin")

            // Check if this user already has a matching customer profile by email
            val matchedCustomers = db.collection("societies").document(societyId)
                .collection("customers")
                .whereEqualTo("email", email)
                .get().await()
            val matchedCustomerId = matchedCustomers.documents.firstOrNull()?.id

            val memberPayload = mapOf(
                "userId" to uid,
                "societyId" to societyId,
                "adminUid" to adminUid,
                "displayName" to displayName,
                "email" to email,
                "unitNumber" to unitNumber,
                "role" to "member",
                "customerId" to matchedCustomerId,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            db.collection("societies").document(societyId)
                .collection("members").document(uid)
                .set(memberPayload).await()

            val membershipPayload = mapOf(
                "userId" to uid,
                "societyId" to societyId,
                "societyName" to societyName,
                "role" to "member",
                "unitNumber" to unitNumber,
                "customerId" to matchedCustomerId,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            db.collection("users").document(uid).collection("memberships").document(societyId)
                .set(membershipPayload).await()

            if (matchedCustomerId != null) {
                db.collection("societies").document(societyId)
                    .collection("customers").document(matchedCustomerId)
                    .update(
                        mapOf(
                            "memberUid" to uid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }

            db.collection("users").document(uid).update(
                mapOf(
                    "activeSocietyId" to societyId,
                    "activeRole" to "member",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(societyId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun acceptInvite(invite: SocietyInvite): Result<String> {
        var path = "invites/${invite.id}"
        return try {
            val user = auth.currentUser ?: error("Sign in required")
            val uid = user.uid
            val email = (user.email ?: invite.email).trim().lowercase(Locale.US)
            val displayName = (user.displayName?.takeIf { it.isNotBlank() } ?: email.substringBefore("@")).take(80)

            val memberPayload = mapOf(
                "userId" to uid,
                "societyId" to invite.societyId,
                "adminUid" to invite.adminUid,
                "displayName" to displayName,
                "email" to email,
                "unitNumber" to invite.unitNumber,
                "role" to "member",
                "customerId" to invite.customerId,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("societies").document(invite.societyId)
                .collection("members").document(uid)
                .set(memberPayload).await()

            val membershipPayload = mapOf(
                "userId" to uid,
                "societyId" to invite.societyId,
                "societyName" to invite.societyName,
                "role" to "member",
                "unitNumber" to invite.unitNumber,
                "customerId" to invite.customerId,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid).collection("memberships").document(invite.societyId)
                .set(membershipPayload).await()

            db.collection("societies").document(invite.societyId)
                .collection("customers").document(invite.customerId)
                .update(
                    mapOf(
                        "memberUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            db.collection("invites").document(invite.id)
                .update(
                    mapOf(
                        "status" to "ACCEPTED",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            db.collection("users").document(uid).update(
                mapOf(
                    "activeSocietyId" to invite.societyId,
                    "activeRole" to "member",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(invite.societyId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- LIVE OBSERVATION STREAMS ---

    fun observeSociety(uid: String, societyId: String): Flow<Society?> = flow {
        require(societyId.isNotBlank())
        val path = "societies/$societyId"
        emitAll(
            db.collection("societies").document(societyId)
                .snapshots()
                .map { it.toObject(Society::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    fun observeAdminCustomers(uid: String, societyId: String, adminUid: String): Flow<List<SocietyCustomer>> = flow {
        val path = "societies/$societyId/customers"
        emitAll(
            db.collection("societies").document(societyId).collection("customers")
                .whereEqualTo("adminUid", adminUid)
                .snapshots()
                .map { snap -> snap.toObjects(SocietyCustomer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeMyCustomerProfiles(uid: String, societyId: String, email: String): Flow<List<SocietyCustomer>> = flow {
        val path = "societies/$societyId/customers"
        emitAll(
            db.collection("societies").document(societyId).collection("customers")
                .whereEqualTo("email", email.trim().lowercase(Locale.US))
                .snapshots()
                .map { snap -> snap.toObjects(SocietyCustomer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeSubscriptions(uid: String, societyId: String, adminUid: String): Flow<List<SubscriptionItem>> = flow {
        val path = "societies/$societyId/subscriptions"
        emitAll(
            db.collection("societies").document(societyId).collection("subscriptions")
                .whereEqualTo("adminUid", adminUid)
                .snapshots()
                .map { snap -> snap.toObjects(SubscriptionItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeAdminTransactions(uid: String, societyId: String, adminUid: String): Flow<List<LedgerTransaction>> = flow {
        val path = "societies/$societyId/transactions"
        emitAll(
            db.collection("societies").document(societyId).collection("transactions")
                .whereEqualTo("adminUid", adminUid)
                .snapshots()
                .map { snap -> snap.toObjects(LedgerTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeMyTransactions(uid: String, societyId: String, email: String): Flow<List<LedgerTransaction>> = flow {
        val path = "societies/$societyId/transactions"
        emitAll(
            db.collection("societies").document(societyId).collection("transactions")
                .whereEqualTo("customerEmail", email.trim().lowercase(Locale.US))
                .snapshots()
                .map { snap -> snap.toObjects(LedgerTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeAdminNotifications(uid: String, societyId: String, adminUid: String): Flow<List<SocietyNotification>> = flow {
        val path = "societies/$societyId/notifications"
        emitAll(
            db.collection("societies").document(societyId).collection("notifications")
                .whereEqualTo("adminUid", adminUid)
                .snapshots()
                .map { snap -> snap.toObjects(SocietyNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeMyNotifications(uid: String, societyId: String, email: String): Flow<List<SocietyNotification>> = flow {
        val path = "societies/$societyId/notifications"
        emitAll(
            db.collection("societies").document(societyId).collection("notifications")
                .whereEqualTo("recipientEmail", email.trim().lowercase(Locale.US))
                .snapshots()
                .map { snap -> snap.toObjects(SocietyNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    // --- ADMIN MUTATIONS ---

    suspend fun addCustomer(
        society: Society,
        fullName: String,
        unitNumber: String,
        email: String,
        phone: String?,
        planTitle: String,
        monthlyAmount: Double,
        billingDay: Long,
        cycleType: CycleType
    ): Result<Unit> {
        var path = "societies/${society.id}/customers"
        return try {
            val uid = requireUserId()
            check(society.adminUid == uid) { "Only society admin can add members" }
            val cleanName = fullName.trim()
            val cleanUnit = unitNumber.trim()
            val cleanEmail = email.trim().lowercase(Locale.US)
            val cleanPlan = planTitle.trim()
            require(cleanName.length in 1..80) { "Name must be 1-80 characters" }
            require(cleanUnit.length in 1..24) { "Unit number must be 1-24 characters" }
            require(cleanEmail.contains("@") && cleanEmail.length in 3..120) { "Enter a valid Gmail address" }
            require(cleanPlan.length in 1..80) { "Plan title is required" }
            require(monthlyAmount >= 0.0) { "Amount cannot be negative" }
            val safeBillingDay = billingDay.coerceIn(1L, 28L)

            val custRef = db.collection("societies").document(society.id).collection("customers").document()
            path = custRef.path
            val cleanPhone = phone?.trim()?.takeIf { it.isNotBlank() }?.take(24)

            val payload = mapOf(
                "societyId" to society.id,
                "adminUid" to uid,
                "fullName" to cleanName,
                "unitNumber" to cleanUnit,
                "email" to cleanEmail,
                "phone" to cleanPhone,
                "planTitle" to cleanPlan,
                "monthlyAmount" to monthlyAmount,
                "billingDay" to safeBillingDay,
                "cycleType" to cycleType.name,
                "paymentStatus" to PaymentStatus.DUE.name,
                "currentMonthKey" to currentMonthKey(),
                "reminderEnabled" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            custRef.set(payload).await()

            // Create Gmail invite so member auto-connects on login
            val inviteRef = db.collection("invites").document()
            val invitePayload = mapOf(
                "societyId" to society.id,
                "societyName" to society.name,
                "adminUid" to uid,
                "customerId" to custRef.id,
                "email" to cleanEmail,
                "unitNumber" to cleanUnit,
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            inviteRef.set(invitePayload).await()

            db.collection("societies").document(society.id).update(
                mapOf(
                    "memberCount" to FieldValue.increment(1L),
                    "monthlyTarget" to (society.monthlyTarget + monthlyAmount),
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

    suspend fun recordCustomerPayment(
        society: Society,
        customer: SocietyCustomer,
        method: PaymentMethod,
        referenceNote: String?
    ): Result<Unit> {
        var path = "societies/${society.id}/customers/${customer.id}"
        return try {
            val uid = requireUserId()
            check(society.adminUid == uid) { "Only admin can confirm payments" }

            val custRef = db.collection("societies").document(society.id)
                .collection("customers").document(customer.id)
            custRef.update(
                mapOf(
                    "paymentStatus" to PaymentStatus.PAID.name,
                    "currentMonthKey" to currentMonthKey(),
                    "lastPaidAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val txRef = db.collection("societies").document(society.id)
                .collection("transactions").document()
            path = txRef.path
            val txPayload = mapOf(
                "societyId" to society.id,
                "adminUid" to uid,
                "customerId" to customer.id,
                "memberUid" to customer.memberUid,
                "customerName" to customer.fullName,
                "customerEmail" to customer.email,
                "unitNumber" to customer.unitNumber,
                "monthKey" to currentMonthKey(),
                "title" to "${customer.planTitle} (${customer.unitNumber})",
                "txType" to TransactionType.COLLECTION.name,
                "amount" to customer.monthlyAmount,
                "status" to TxStatus.PAID.name,
                "paymentMethod" to method.name,
                "referenceNote" to referenceNote?.trim()?.takeIf { it.isNotBlank() }?.take(200),
                "paidAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            txRef.set(txPayload).await()

            db.collection("societies").document(society.id).update(
                mapOf(
                    "accountBalance" to (society.accountBalance + customer.monthlyAmount),
                    "collectedThisMonth" to (society.collectedThisMonth + customer.monthlyAmount),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Send receipt notification to customer
            sendNotificationInternal(
                society = society,
                customer = customer,
                title = "Payment Received • ${customer.unitNumber}",
                message = "Thank you! ${society.currencySymbol}${String.format(Locale.US, "%.0f", customer.monthlyAmount)} for ${customer.planTitle} has been credited to ${society.name} account.",
                category = NotificationCategory.RECEIPT,
                amountDue = 0.0
            )

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun approveSubmittedTransaction(
        society: Society,
        tx: LedgerTransaction,
        customer: SocietyCustomer?
    ): Result<Unit> {
        var path = "societies/${society.id}/transactions/${tx.id}"
        return try {
            val uid = requireUserId()
            check(society.adminUid == uid) { "Only admin can approve payments" }

            db.collection("societies").document(society.id)
                .collection("transactions").document(tx.id)
                .update(
                    mapOf(
                        "status" to TxStatus.PAID.name,
                        "paidAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            if (!tx.customerId.isNullOrBlank()) {
                db.collection("societies").document(society.id)
                    .collection("customers").document(tx.customerId)
                    .update(
                        mapOf(
                            "paymentStatus" to PaymentStatus.PAID.name,
                            "currentMonthKey" to currentMonthKey(),
                            "lastPaidAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }

            db.collection("societies").document(society.id).update(
                mapOf(
                    "accountBalance" to (society.accountBalance + tx.amount),
                    "collectedThisMonth" to (society.collectedThisMonth + tx.amount),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (customer != null) {
                sendNotificationInternal(
                    society = society,
                    customer = customer,
                    title = "Payment Approved • ${customer.unitNumber}",
                    message = "Your ${tx.paymentMethod} submission of ${society.currencySymbol}${String.format(Locale.US, "%.0f", tx.amount)} is verified and added to the society account.",
                    category = NotificationCategory.RECEIPT,
                    amountDue = 0.0
                )
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCustomerStatus(
        societyId: String,
        customerId: String,
        newStatus: PaymentStatus
    ): Result<Unit> {
        val path = "societies/$societyId/customers/$customerId"
        return try {
            requireUserId()
            db.collection("societies").document(societyId)
                .collection("customers").document(customerId)
                .update(
                    mapOf(
                        "paymentStatus" to newStatus.name,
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

    suspend fun resetMonthlyBillingCycle(
        society: Society,
        customers: List<SocietyCustomer>
    ): Result<Unit> {
        val path = "societies/${society.id}"
        return try {
            val uid = requireUserId()
            check(society.adminUid == uid) { "Only admin can start new billing cycle" }
            val monthKey = currentMonthKey()
            val batch = db.batch()
            for (c in customers) {
                val ref = db.collection("societies").document(society.id)
                    .collection("customers").document(c.id)
                batch.update(
                    ref,
                    mapOf(
                        "paymentStatus" to PaymentStatus.DUE.name,
                        "currentMonthKey" to monthKey,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val socRef = db.collection("societies").document(society.id)
            batch.update(
                socRef,
                mapOf(
                    "collectedThisMonth" to 0.0,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addSubscription(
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
    ): Result<Unit> {
        var path = "societies/${society.id}/subscriptions"
        return try {
            val uid = requireUserId()
            check(society.adminUid == uid)
            val cleanTitle = title.trim()
            require(cleanTitle.length in 1..80) { "Title must be 1-80 characters" }
            require(amount >= 0.0) { "Amount cannot be negative" }
            val subRef = db.collection("societies").document(society.id)
                .collection("subscriptions").document()
            path = subRef.path
            val payload = mapOf(
                "societyId" to society.id,
                "adminUid" to uid,
                "title" to cleanTitle,
                "category" to category.name,
                "direction" to direction.name,
                "amount" to amount,
                "billingDay" to billingDay.coerceIn(1L, 28L),
                "frequency" to frequency.name,
                "status" to SubscriptionStatus.ACTIVE.name,
                "reminderDaysBefore" to reminderDaysBefore.coerceIn(0L, 15L),
                "autoRemind" to autoRemind,
                "notes" to notes?.trim()?.takeIf { it.isNotBlank() }?.take(300),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            subRef.set(payload).await()

            if (direction == CashFlowDirection.OUTFLOW) {
                db.collection("societies").document(society.id).update(
                    mapOf(
                        "subscriptionOutflowMonthly" to (society.subscriptionOutflowMonthly + amount),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleSubscriptionStatus(
        society: Society,
        item: SubscriptionItem
    ): Result<Unit> {
        val path = "societies/${society.id}/subscriptions/${item.id}"
        return try {
            val uid = requireUserId()
            check(society.adminUid == uid)
            val nextStatus = if (item.parsedStatus == SubscriptionStatus.ACTIVE) {
                SubscriptionStatus.PAUSED
            } else {
                SubscriptionStatus.ACTIVE
            }
            db.collection("societies").document(society.id)
                .collection("subscriptions").document(item.id)
                .update(
                    mapOf(
                        "status" to nextStatus.name,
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

    suspend fun recordSocietyExpense(
        society: Society,
        title: String,
        amount: Double,
        txType: TransactionType,
        method: PaymentMethod,
        referenceNote: String?
    ): Result<Unit> {
        var path = "societies/${society.id}/transactions"
        return try {
            val uid = requireUserId()
            check(society.adminUid == uid)
            val cleanTitle = title.trim()
            require(cleanTitle.length in 1..100) { "Title is required" }
            require(amount > 0.0) { "Amount must be greater than zero" }

            val txRef = db.collection("societies").document(society.id)
                .collection("transactions").document()
            path = txRef.path
            val payload = mapOf(
                "societyId" to society.id,
                "adminUid" to uid,
                "customerName" to society.name,
                "customerEmail" to society.adminEmail,
                "unitNumber" to "SOCIETY",
                "monthKey" to currentMonthKey(),
                "title" to cleanTitle,
                "txType" to txType.name,
                "amount" to amount,
                "status" to TxStatus.PAID.name,
                "paymentMethod" to method.name,
                "referenceNote" to referenceNote?.trim()?.takeIf { it.isNotBlank() }?.take(200),
                "paidAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            txRef.set(payload).await()

            val nextBalance = (society.accountBalance - amount).coerceAtLeast(0.0)
            db.collection("societies").document(society.id).update(
                mapOf(
                    "accountBalance" to nextBalance,
                    "totalExpenses" to (society.totalExpenses + amount),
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

    private suspend fun sendNotificationInternal(
        society: Society,
        customer: SocietyCustomer,
        title: String,
        message: String,
        category: NotificationCategory,
        amountDue: Double
    ) {
        val notifRef = db.collection("societies").document(society.id)
            .collection("notifications").document()
        val payload = mapOf(
            "societyId" to society.id,
            "adminUid" to society.adminUid,
            "customerId" to customer.id,
            "recipientUid" to customer.memberUid,
            "recipientEmail" to customer.email.trim().lowercase(Locale.US),
            "recipientName" to customer.fullName,
            "title" to title.take(100),
            "message" to message.take(400),
            "category" to category.name,
            "amountDue" to amountDue.coerceAtLeast(0.0),
            "read" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>
        notifRef.set(payload).await()
    }

    suspend fun sendNotificationToCustomer(
        society: Society,
        customer: SocietyCustomer,
        title: String,
        message: String,
        category: NotificationCategory
    ): Result<Unit> {
        val path = "societies/${society.id}/notifications"
        return try {
            val uid = requireUserId()
            check(society.adminUid == uid)
            require(title.trim().isNotEmpty()) { "Notification title is required" }
            require(message.trim().isNotEmpty()) { "Notification message is required" }
            val due = if (customer.parsedStatus == PaymentStatus.PAID) 0.0 else customer.monthlyAmount
            sendNotificationInternal(society, customer, title.trim(), message.trim(), category, due)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendBulkReminders(
        society: Society,
        targets: List<SocietyCustomer>,
        title: String,
        messageTemplate: String
    ): Result<Int> {
        val path = "societies/${society.id}/notifications"
        return try {
            val uid = requireUserId()
            check(society.adminUid == uid)
            require(targets.isNotEmpty()) { "No target customers selected" }
            val batch = db.batch()
            for (c in targets) {
                val notifRef = db.collection("societies").document(society.id)
                    .collection("notifications").document()
                val due = if (c.parsedStatus == PaymentStatus.PAID) 0.0 else c.monthlyAmount
                val personalizedMsg = messageTemplate
                    .replace("{name}", c.fullName)
                    .replace("{unit}", c.unitNumber)
                    .replace("{amount}", "${society.currencySymbol}${String.format(Locale.US, "%.0f", c.monthlyAmount)}")
                val payload = mapOf(
                    "societyId" to society.id,
                    "adminUid" to uid,
                    "customerId" to c.id,
                    "recipientUid" to c.memberUid,
                    "recipientEmail" to c.email.trim().lowercase(Locale.US),
                    "recipientName" to c.fullName,
                    "title" to title.trim().take(100),
                    "message" to personalizedMsg.trim().take(400),
                    "category" to NotificationCategory.REMINDER.name,
                    "amountDue" to due,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                batch.set(notifRef, payload)
            }
            batch.commit().await()
            Result.success(targets.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- CUSTOMER (SUB-USER) MUTATIONS ---

    suspend fun submitCustomerPayment(
        society: Society,
        customer: SocietyCustomer,
        method: PaymentMethod,
        referenceNote: String
    ): Result<Unit> {
        var path = "societies/${society.id}/customers/${customer.id}"
        return try {
            val uid = requireUserId()
            db.collection("societies").document(society.id)
                .collection("customers").document(customer.id)
                .update(
                    mapOf(
                        "memberUid" to uid,
                        "paymentStatus" to PaymentStatus.SUBMITTED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            val txRef = db.collection("societies").document(society.id)
                .collection("transactions").document()
            path = txRef.path
            val payload = mapOf(
                "societyId" to society.id,
                "adminUid" to society.adminUid,
                "customerId" to customer.id,
                "memberUid" to uid,
                "customerName" to customer.fullName,
                "customerEmail" to customer.email.trim().lowercase(Locale.US),
                "unitNumber" to customer.unitNumber,
                "monthKey" to currentMonthKey(),
                "title" to "${customer.planTitle} (${customer.unitNumber})",
                "txType" to TransactionType.COLLECTION.name,
                "amount" to customer.monthlyAmount,
                "status" to TxStatus.SUBMITTED.name,
                "paymentMethod" to method.name,
                "referenceNote" to referenceNote.trim().takeIf { it.isNotBlank() }?.take(200),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            txRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSocietyPaymentGateway(
        society: Society,
        upiId: String,
        gatewayPaymentUrl: String,
        bankDetails: String
    ): Result<Unit> {
        val path = "societies/${society.id}"
        return try {
            val uid = requireUserId()
            check(society.adminUid == uid) { "Only admin can update payment gateway settings" }

            val cleanUpi = upiId.trim().take(80)
            val cleanUrl = gatewayPaymentUrl.trim()
            if (cleanUrl.isNotEmpty()) {
                require(cleanUrl.startsWith("https://") && cleanUrl.length <= 300) {
                    "Checkout URL must start with https:// (max 300 chars)"
                }
            }
            val cleanBank = bankDetails.trim().take(200)

            db.collection("societies").document(society.id).update(
                mapOf(
                    "upiId" to cleanUpi,
                    "gatewayPaymentUrl" to cleanUrl,
                    "bankDetails" to cleanBank,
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

    suspend fun markNotificationRead(societyId: String, notificationId: String): Result<Unit> {
        val path = "societies/$societyId/notifications/$notificationId"
        return try {
            val uid = requireUserId()
            db.collection("societies").document(societyId)
                .collection("notifications").document(notificationId)
                .update(
                    mapOf(
                        "read" to true,
                        "recipientUid" to uid,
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
}
