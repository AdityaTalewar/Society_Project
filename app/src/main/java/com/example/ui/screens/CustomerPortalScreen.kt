package com.example.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.data.LedgerTransaction
import com.example.data.PaymentMethod
import com.example.data.PaymentStatus
import com.example.data.Society
import com.example.data.SocietyCustomer
import com.example.data.SocietyNotification
import com.example.export.CsvExporter
import com.example.notifications.NotificationHelper
import com.example.payments.PaymentGatewayHelper
import com.example.ui.components.EmptyLedgerState
import com.example.ui.components.SocietyAccountHeroCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatCurrency
import com.example.ui.theme.RobotoMonoFontFamily
import com.example.ui.theme.StatusPaid
import com.example.viewmodel.DashboardBundle
import com.example.viewmodel.SocietyViewModel
import java.text.SimpleDateFormat
import java.util.Locale

private enum class CustomerTab(val label: String, val icon: ImageVector) {
    STATUS("Society & Dues", Icons.Filled.AccountBalanceWallet),
    LEDGER("My Ledger", Icons.AutoMirrored.Filled.ReceiptLong),
    ALERTS("Notifications", Icons.Filled.Notifications)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CustomerPortalScreen(
    bundle: DashboardBundle,
    society: Society,
    viewModel: SocietyViewModel,
    isBusy: Boolean,
    statusMessage: String?,
    onOpenWorkspaceSwitcher: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    if (selectedTab != 0) {
        BackHandler { selectedTab = 0 }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMessage) {
        if (!statusMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(statusMessage)
            viewModel.clearStatusMessage()
        }
    }

    val unreadCount = remember(bundle.notifications) {
        bundle.notifications.count { !it.read }
    }

    // Surface new unread notifications from Admin as real Android system notifications
    var seenNotificationIds by remember { mutableStateOf(setOf<String>()) }
    LaunchedEffect(bundle.notifications) {
        val newestUnread = bundle.notifications.firstOrNull { !it.read && it.id !in seenNotificationIds }
        if (newestUnread != null) {
            seenNotificationIds = seenNotificationIds + bundle.notifications.map { it.id }
            NotificationHelper.showPaymentNotification(
                context = context,
                notificationId = newestUnread.id.hashCode(),
                title = newestUnread.title,
                message = newestUnread.message
            )
        } else {
            seenNotificationIds = seenNotificationIds + bundle.notifications.map { it.id }
        }
    }

    var submitTarget by remember { mutableStateOf<SocietyCustomer?>(null) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 680.dp

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(society.name, style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "Member Portal • ${viewModel.currentUserEmail}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = onOpenWorkspaceSwitcher) {
                            Icon(Icons.Filled.SwapHoriz, contentDescription = "Switch society")
                        }
                        IconButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("customer_sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Sign out")
                        }
                    }
                )
            },
            bottomBar = {
                if (!isWide) {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        CustomerTab.entries.forEachIndexed { index, tab ->
                            NavigationBarItem(
                                selected = selectedTab == index,
                                onClick = { selectedTab = index },
                                icon = {
                                    if (tab == CustomerTab.ALERTS && unreadCount > 0) {
                                        BadgedBox(badge = { Badge { Text(unreadCount.toString()) } }) {
                                            Icon(tab.icon, contentDescription = tab.label)
                                        }
                                    } else {
                                        Icon(tab.icon, contentDescription = tab.label)
                                    }
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("customer_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWide) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        CustomerTab.entries.forEachIndexed { index, tab ->
                            NavigationRailItem(
                                selected = selectedTab == index,
                                onClick = { selectedTab = index },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    if (isBusy) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    AnimatedContent(
                        targetState = CustomerTab.entries[selectedTab],
                        label = "customer_tab_transition"
                    ) { tab ->
                        when (tab) {
                            CustomerTab.STATUS -> CustomerStatusTab(
                                society = society,
                                myProfiles = bundle.customers,
                                onCodeCopied = { viewModel.showMessage("Society code ${society.joinCode} copied") },
                                onSubmitPayment = { submitTarget = it },
                                onFeedback = { viewModel.showMessage(it) }
                            )

                            CustomerTab.LEDGER -> CustomerLedgerTab(
                                society = society,
                                transactions = bundle.transactions,
                                onFeedback = { viewModel.showMessage(it) }
                            )

                            CustomerTab.ALERTS -> CustomerNotificationsTab(
                                society = society,
                                notifications = bundle.notifications,
                                onMarkRead = { notif ->
                                    if (!notif.read) {
                                        viewModel.markNotificationRead(society.id, notif.id)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    submitTarget?.let { customer ->
        MemberGatewayDialog(
            society = society,
            customer = customer,
            onDismiss = { submitTarget = null },
            onFeedback = { viewModel.showMessage(it) },
            onSubmit = { method, refNote ->
                submitTarget = null
                viewModel.submitMyPayment(society, customer, method, refNote)
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemberGatewayDialog(
    society: Society,
    customer: SocietyCustomer,
    onDismiss: () -> Unit,
    onFeedback: (String) -> Unit,
    onSubmit: (PaymentMethod, String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var method by remember { mutableStateOf(PaymentMethod.UPI) }
    var refNote by remember { mutableStateOf("") }
    var gatewayBanner by remember { mutableStateOf<String?>(null) }

    val hasUpi = !society.upiId.isNullOrBlank()
    val safeWebCheckoutIntent = remember(society.gatewayPaymentUrl) {
        val url = society.gatewayPaymentUrl.orEmpty()
        if (url.isNotBlank()) PaymentGatewayHelper.buildSafeCheckoutIntent(url).getOrNull() else null
    }
    val hasBankDetails = !society.bankDetails.isNullOrBlank()

    val upiLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val parsed = PaymentGatewayHelper.parseUpiResponse(result.data)
        method = PaymentMethod.UPI
        if (!parsed.referenceId.isNullOrBlank()) {
            refNote = parsed.referenceId
        }
        gatewayBanner = when {
            parsed.succeeded -> "UPI payment confirmed (${parsed.referenceId ?: "Ref received"}). Tap Submit below to record it."
            parsed.submitted -> "UPI payment submitted (${parsed.referenceId ?: "Pending bank"}). Tap Submit below."
            parsed.rawStatus == "CANCELLED" -> "UPI app closed without completion. You can retry or enter your reference ID."
            else -> "UPI response: ${parsed.rawStatus}. Enter your reference ID if debited."
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pay Dues • Unit ${customer.unitNumber}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(society.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = customer.planTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = formatCurrency(society.currencySymbol, customer.monthlyAmount),
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = RobotoMonoFontFamily,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (hasUpi) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Society UPI ID", style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        text = society.upiId.orEmpty(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontFamily = RobotoMonoFontFamily
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(society.upiId.orEmpty()))
                                        onFeedback("UPI ID copied")
                                    },
                                    modifier = Modifier.testTag("copy_upi_button")
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy UPI ID")
                                }
                            }
                            Button(
                                onClick = {
                                    val upiIntent = PaymentGatewayHelper.buildUpiPaymentIntent(
                                        upiId = society.upiId.orEmpty(),
                                        payeeName = society.name,
                                        transactionNote = "${customer.planTitle} (${customer.unitNumber})",
                                        amount = customer.monthlyAmount,
                                        currencySymbol = society.currencySymbol
                                    )
                                    try {
                                        upiLauncher.launch(upiIntent)
                                    } catch (_: ActivityNotFoundException) {
                                        gatewayBanner = "No UPI app installed on this device. Copy the UPI ID or pay via bank transfer, then submit your reference ID."
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("launch_upi_gateway_button")
                            ) {
                                Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Pay with UPI App")
                            }
                        }
                    }
                }

                if (safeWebCheckoutIntent != null) {
                    FilledTonalButton(
                        onClick = {
                            method = PaymentMethod.CARD
                            try {
                                context.startActivity(safeWebCheckoutIntent)
                                gatewayBanner = "Complete payment in your browser, then paste the transaction ID below."
                            } catch (_: ActivityNotFoundException) {
                                gatewayBanner = "No browser app available to open checkout link."
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("launch_web_gateway_button")
                    ) {
                        Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Online Payment Gateway")
                    }
                }

                if (hasBankDetails) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), MaterialTheme.shapes.medium)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Direct Bank Transfer", style = MaterialTheme.typography.labelSmall)
                            Text(
                                text = society.bankDetails.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = RobotoMonoFontFamily
                            )
                        }
                    }
                }

                if (!hasUpi && safeWebCheckoutIntent == null && !hasBankDetails) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Your admin hasn't linked a UPI ID or checkout URL yet. You can still submit your payment reference for verification.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (!gatewayBanner.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = gatewayBanner.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                HorizontalDivider()

                Text("Confirm & Submit Reference", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaymentMethod.entries.forEach { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = { method = m },
                            label = { Text(m.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = refNote,
                    onValueChange = { refNote = it },
                    label = { Text("UPI / Gateway / Bank Reference ID") },
                    placeholder = { Text("e.g. 421988120491") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gateway_ref_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(method, refNote) },
                modifier = Modifier.testTag("confirm_gateway_submit_button")
            ) {
                Text("Submit for Verification")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun CustomerStatusTab(
    society: Society,
    myProfiles: List<SocietyCustomer>,
    onCodeCopied: () -> Unit,
    onSubmitPayment: (SocietyCustomer) -> Unit,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    var localReminderEnabled by remember {
        mutableStateOf(NotificationHelper.isLocalReminderEnabled(context))
    }
    var pendingEnable by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && pendingEnable) {
            val profile = myProfiles.firstOrNull()
            val day = (profile?.billingDay ?: 5L).toInt()
            val amt = profile?.let { formatCurrency(society.currencySymbol, it.monthlyAmount) }
                ?: formatCurrency(society.currencySymbol, society.monthlyTarget)
            NotificationHelper.scheduleMonthlyReminder(context, day, society.name, amt)
            localReminderEnabled = true
            onFeedback("Monthly due reminder scheduled for day $day")
        } else if (!granted) {
            onFeedback("Notification permission denied")
        }
        pendingEnable = false
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Live Society Account Balance card visible to Society Customer sub-user
                SocietyAccountHeroCard(
                    society = society,
                    isAdmin = false,
                    onCodeCopied = onCodeCopied
                )

                // Personal Reminder Toggle
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), MaterialTheme.shapes.large)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Alarm,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text("My Monthly Due Reminder", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Get an Android notification before your society due date",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = localReminderEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !NotificationHelper.hasNotificationPermission(context)
                                    ) {
                                        pendingEnable = true
                                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        val profile = myProfiles.firstOrNull()
                                        val day = (profile?.billingDay ?: 5L).toInt()
                                        val amt = profile?.let { formatCurrency(society.currencySymbol, it.monthlyAmount) }
                                            ?: formatCurrency(society.currencySymbol, society.monthlyTarget)
                                        NotificationHelper.scheduleMonthlyReminder(context, day, society.name, amt)
                                        localReminderEnabled = true
                                        onFeedback("Monthly due reminder scheduled")
                                    }
                                } else {
                                    NotificationHelper.cancelMonthlyReminder(context)
                                    localReminderEnabled = false
                                    onFeedback("Monthly reminder turned off")
                                }
                            }
                        )
                    }
                }

                Text("My Unit Dues & Subscription", style = MaterialTheme.typography.titleMedium)

                if (myProfiles.isEmpty()) {
                    EmptyLedgerState(
                        title = "No unit billing profile linked yet",
                        subtitle = "Ask your society admin to add your Gmail (${society.name}) to assign your flat/unit monthly collection plan. You can still view the live society account balance above."
                    )
                } else {
                    myProfiles.forEach { profile ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), MaterialTheme.shapes.large)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "Unit ${profile.unitNumber}",
                                            style = MaterialTheme.typography.titleLarge
                                        )
                                        Text(
                                            text = profile.planTitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusPill(status = profile.parsedStatus)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${profile.parsedCycle.label} • Due Day ${profile.billingDay}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = formatCurrency(society.currencySymbol, profile.monthlyAmount),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontFamily = RobotoMonoFontFamily,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                if (profile.parsedStatus == PaymentStatus.DUE || profile.parsedStatus == PaymentStatus.OVERDUE) {
                                    Button(
                                        onClick = { onSubmitPayment(profile) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("pay_gateway_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CreditCard,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Pay via Gateway")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomerLedgerTab(
    society: Society,
    transactions: List<LedgerTransaction>,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    var pendingCsv by remember { mutableStateOf<String?>(null) }
    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val csv = pendingCsv
        if (uri != null && csv != null) {
            CsvExporter.writeCsvToUri(context, uri, csv).fold(
                onSuccess = { onFeedback("Personal CSV saved") },
                onFailure = { err -> onFeedback(err.localizedMessage ?: "Export failed") }
            )
        }
        pendingCsv = null
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            val csv = CsvExporter.buildTransactionsCsv(society, transactions)
                            pendingCsv = csv
                            saveLauncher.launch("my_society_payments_${CsvExporter.todayStamp()}.csv")
                        },
                        enabled = transactions.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save CSV")
                    }
                    FilledTonalButton(
                        onClick = {
                            val csv = CsvExporter.buildTransactionsCsv(society, transactions)
                            CsvExporter.createShareIntent(
                                context,
                                "my_society_payments_${CsvExporter.todayStamp()}.csv",
                                csv
                            ).fold(
                                onSuccess = { context.startActivity(it) },
                                onFailure = { err -> onFeedback(err.localizedMessage ?: "Share failed") }
                            )
                        },
                        enabled = transactions.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share CSV")
                    }
                }
            }
        }

        if (transactions.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    EmptyLedgerState(
                        title = "No payment receipts yet",
                        subtitle = "Your submitted and verified society collection payments will appear here."
                    )
                }
            }
        } else {
            items(transactions, key = { it.id }) { tx ->
                Column(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 5.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), MaterialTheme.shapes.medium)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tx.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${tx.monthKey} • ${tx.parsedMethod.label} • ${tx.parsedStatus.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = formatCurrency(society.currencySymbol, tx.amount),
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = RobotoMonoFontFamily,
                                color = StatusPaid
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
private fun CustomerNotificationsTab(
    society: Society,
    notifications: List<SocietyNotification>,
    onMarkRead: (SocietyNotification) -> Unit
) {
    val formatter = remember { SimpleDateFormat("MMM dd, hh:mm a", Locale.US) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (notifications.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    EmptyLedgerState(
                        title = "No reminders or alerts yet",
                        subtitle = "Payment reminders, receipts, and announcements from your society admin will arrive here."
                    )
                }
            }
        } else {
            items(notifications, key = { it.id }) { notif ->
                Column(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Card(
                        onClick = { onMarkRead(notif) },
                        colors = CardDefaults.cardColors(
                            containerColor = if (notif.read) {
                                MaterialTheme.colorScheme.surface
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                            }
                        ),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), MaterialTheme.shapes.medium)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(notif.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (notif.read) "Read" else "New",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (notif.read) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(notif.message, style = MaterialTheme.typography.bodyMedium)
                            val ts = notif.createdAt?.toDate()?.let { formatter.format(it) } ?: "Just now"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(ts, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (notif.amountDue > 0.0) {
                                    Text(
                                        text = "Due ${formatCurrency(society.currencySymbol, notif.amountDue)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = RobotoMonoFontFamily,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
