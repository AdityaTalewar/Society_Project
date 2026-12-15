package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.CashFlowDirection
import com.example.data.CycleType
import com.example.data.LedgerTransaction
import com.example.data.NotificationCategory
import com.example.data.PaymentMethod
import com.example.data.PaymentStatus
import com.example.data.Society
import com.example.data.SocietyCustomer
import com.example.data.SubscriptionCategory
import com.example.data.SubscriptionItem
import com.example.data.SubscriptionStatus
import com.example.data.TransactionType
import com.example.data.TxStatus
import com.example.ui.components.CollectionAnalyticsCard
import com.example.ui.components.EmptyLedgerState
import com.example.ui.components.SocietyAccountHeroCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatCurrency
import com.example.ui.theme.RobotoMonoFontFamily
import com.example.ui.theme.StatusOverdue
import com.example.ui.theme.StatusPaid
import com.example.viewmodel.DashboardBundle
import com.example.viewmodel.SocietyViewModel

private enum class AdminTab(val label: String, val icon: ImageVector) {
    OVERVIEW("Analytics", Icons.Filled.Analytics),
    MEMBERS("Members", Icons.Filled.People),
    RECURRING("Plans", Icons.Filled.Autorenew),
    NOTIFY("Notify & CSV", Icons.Filled.Notifications)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    bundle: DashboardBundle,
    society: Society,
    viewModel: SocietyViewModel,
    isBusy: Boolean,
    statusMessage: String?,
    onOpenWorkspaceSwitcher: () -> Unit,
    onSignOut: () -> Unit
) {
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

    var showAddCustomer by remember { mutableStateOf(false) }
    var showAddSubscription by remember { mutableStateOf(false) }
    var showRecordExpense by remember { mutableStateOf(false) }
    var showGatewaySetup by remember { mutableStateOf(false) }
    var payCustomerTarget by remember { mutableStateOf<SocietyCustomer?>(null) }
    var notifyCustomerTarget by remember { mutableStateOf<SocietyCustomer?>(null) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 680.dp

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(society.name, style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "Admin • ${viewModel.currentUserEmail}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = onOpenWorkspaceSwitcher,
                            modifier = Modifier.testTag("switch_society_button")
                        ) {
                            Icon(Icons.Filled.SwapHoriz, contentDescription = "Switch society")
                        }
                        IconButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("admin_sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Sign out")
                        }
                    }
                )
            },
            bottomBar = {
                if (!isWide) {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        AdminTab.entries.forEachIndexed { index, tab ->
                            NavigationBarItem(
                                selected = selectedTab == index,
                                onClick = { selectedTab = index },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("admin_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                when (AdminTab.entries[selectedTab]) {
                    AdminTab.MEMBERS -> FloatingActionButton(
                        onClick = { showAddCustomer = true },
                        modifier = Modifier.testTag("fab_add_customer")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Add society member")
                    }
                    AdminTab.RECURRING -> FloatingActionButton(
                        onClick = { showAddSubscription = true },
                        modifier = Modifier.testTag("fab_add_subscription")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Add recurring plan")
                    }
                    else -> Unit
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
                        AdminTab.entries.forEachIndexed { index, tab ->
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
                        targetState = AdminTab.entries[selectedTab],
                        label = "admin_tab_transition"
                    ) { tab ->
                        when (tab) {
                            AdminTab.OVERVIEW -> AdminOverviewTab(
                                society = society,
                                bundle = bundle,
                                isBusy = isBusy,
                                onCodeCopied = { viewModel.showMessage("Join code ${society.joinCode} copied") },
                                onAddMember = { showAddCustomer = true },
                                onRecordExpense = { showRecordExpense = true },
                                onOpenGatewaySetup = { showGatewaySetup = true },
                                onOpenNotifyTab = { selectedTab = 3 },
                                onApproveTransaction = { tx ->
                                    val cust = bundle.customers.firstOrNull { it.id == tx.customerId }
                                    viewModel.approveSubmittedTransaction(society, tx, cust)
                                },
                                onNewMonthlyCycle = {
                                    viewModel.resetMonthlyCycle(society, bundle.customers)
                                }
                            )

                            AdminTab.MEMBERS -> AdminMembersTab(
                                society = society,
                                customers = bundle.customers,
                                onMarkPaid = { payCustomerTarget = it },
                                onMarkOverdue = {
                                    viewModel.markCustomerStatus(society.id, it.id, PaymentStatus.OVERDUE)
                                },
                                onNotify = { notifyCustomerTarget = it }
                            )

                            AdminTab.RECURRING -> AdminRecurringTab(
                                society = society,
                                subscriptions = bundle.subscriptions,
                                transactions = bundle.transactions,
                                onToggleSubscription = { viewModel.toggleSubscriptionStatus(society, it) },
                                onAddSubscription = { showAddSubscription = true },
                                onRecordExpense = { showRecordExpense = true }
                            )

                            AdminTab.NOTIFY -> AdminNotifyExportTab(
                                society = society,
                                customers = bundle.customers,
                                subscriptions = bundle.subscriptions,
                                transactions = bundle.transactions,
                                notifications = bundle.notifications,
                                isBusy = isBusy,
                                onSendBulkReminders = { targets, title, msg ->
                                    viewModel.sendBulkReminders(society, targets, title, msg)
                                },
                                onFeedback = { viewModel.showMessage(it) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddCustomer) {
        AddCustomerDialog(
            currencySymbol = society.currencySymbol,
            onDismiss = { showAddCustomer = false },
            onConfirm = { name, unit, email, phone, plan, amount, day, cycle ->
                showAddCustomer = false
                viewModel.addCustomer(society, name, unit, email, phone, plan, amount, day, cycle)
            }
        )
    }

    if (showAddSubscription) {
        AddSubscriptionDialog(
            currencySymbol = society.currencySymbol,
            onDismiss = { showAddSubscription = false },
            onConfirm = { title, cat, dir, amt, day, freq, remDays, autoRem, notes ->
                showAddSubscription = false
                viewModel.addSubscription(society, title, cat, dir, amt, day, freq, remDays, autoRem, notes)
            }
        )
    }

    if (showRecordExpense) {
        RecordExpenseDialog(
            currencySymbol = society.currencySymbol,
            onDismiss = { showRecordExpense = false },
            onConfirm = { title, amt, type, method, note ->
                showRecordExpense = false
                viewModel.recordExpense(society, title, amt, type, method, note)
            }
        )
    }

    payCustomerTarget?.let { target ->
        MarkPaidDialog(
            customer = target,
            currencySymbol = society.currencySymbol,
            onDismiss = { payCustomerTarget = null },
            onConfirm = { method, note ->
                payCustomerTarget = null
                viewModel.recordCustomerPayment(society, target, method, note)
            }
        )
    }

    notifyCustomerTarget?.let { target ->
        SendNotificationDialog(
            customer = target,
            currencySymbol = society.currencySymbol,
            onDismiss = { notifyCustomerTarget = null },
            onConfirm = { title, msg, cat ->
                notifyCustomerTarget = null
                viewModel.sendNotification(society, target, title, msg, cat)
            }
        )
    }

    if (showGatewaySetup) {
        PaymentGatewaySetupDialog(
            society = society,
            onDismiss = { showGatewaySetup = false },
            onConfirm = { upi, url, bank ->
                showGatewaySetup = false
                viewModel.updatePaymentGateway(society, upi, url, bank)
            }
        )
    }
}

@Composable
private fun AdminOverviewTab(
    society: Society,
    bundle: DashboardBundle,
    isBusy: Boolean,
    onCodeCopied: () -> Unit,
    onAddMember: () -> Unit,
    onRecordExpense: () -> Unit,
    onOpenGatewaySetup: () -> Unit,
    onOpenNotifyTab: () -> Unit,
    onApproveTransaction: (LedgerTransaction) -> Unit,
    onNewMonthlyCycle: () -> Unit
) {
    val submittedTxs = remember(bundle.transactions) {
        bundle.transactions.filter { it.parsedStatus == TxStatus.SUBMITTED }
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
                SocietyAccountHeroCard(
                    society = society,
                    isAdmin = true,
                    onCodeCopied = onCodeCopied
                )

                // Quick action row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(onClick = onAddMember) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Member")
                    }
                    OutlinedButton(onClick = onRecordExpense) {
                        Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Log Expense")
                    }
                    OutlinedButton(
                        onClick = onOpenGatewaySetup,
                        modifier = Modifier.testTag("setup_gateway_button")
                    ) {
                        Icon(Icons.Filled.CreditCard, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Gateway Setup")
                    }
                    OutlinedButton(onClick = onOpenNotifyTab) {
                        Icon(Icons.Filled.Notifications, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Remind & CSV")
                    }
                    OutlinedButton(
                        onClick = onNewMonthlyCycle,
                        enabled = !isBusy && bundle.customers.isNotEmpty()
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Cycle")
                    }
                }

                // Pending approvals from society customers
                if (submittedTxs.isNotEmpty()) {
                    Text(
                        text = "Pending Member Approvals (${submittedTxs.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    submittedTxs.forEach { tx ->
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${tx.customerName} (${tx.unitNumber})",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "${formatCurrency(society.currencySymbol, tx.amount)} via ${tx.paymentMethod} • ${tx.referenceNote ?: "No ref"}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Button(
                                    onClick = { onApproveTransaction(tx) },
                                    enabled = !isBusy
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Approve")
                                }
                            }
                        }
                    }
                }

                CollectionAnalyticsCard(
                    society = society,
                    customers = bundle.customers,
                    transactions = bundle.transactions
                )
            }
        }
    }
}

@Composable
private fun AdminMembersTab(
    society: Society,
    customers: List<SocietyCustomer>,
    onMarkPaid: (SocietyCustomer) -> Unit,
    onMarkOverdue: (SocietyCustomer) -> Unit,
    onNotify: (SocietyCustomer) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var filterStatus by remember { mutableStateOf<PaymentStatus?>(null) }

    val filtered = remember(customers, search, filterStatus) {
        customers.filter { c ->
            val matchesQuery = search.isBlank() ||
                c.fullName.contains(search, ignoreCase = true) ||
                c.unitNumber.contains(search, ignoreCase = true) ||
                c.email.contains(search, ignoreCase = true)
            val matchesFilter = filterStatus == null || c.parsedStatus == filterStatus
            matchesQuery && matchesFilter
        }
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
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Search unit, member name, or Gmail") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = filterStatus == null,
                        onClick = { filterStatus = null },
                        label = { Text("All (${customers.size})") }
                    )
                    PaymentStatus.entries.forEach { st ->
                        FilterChip(
                            selected = filterStatus == st,
                            onClick = { filterStatus = st },
                            label = { Text("${st.label} (${customers.count { it.parsedStatus == st }})") }
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    EmptyLedgerState(
                        title = "No society customers found",
                        subtitle = "Tap + to add flat/unit members with their Gmail so they can check society balance and pay monthly dues."
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { customer ->
                Column(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), MaterialTheme.shapes.medium)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${customer.unitNumber} • ${customer.fullName}",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = customer.email,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(status = customer.parsedStatus)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${customer.planTitle} • Due day ${customer.billingDay}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatCurrency(society.currencySymbol, customer.monthlyAmount),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontFamily = RobotoMonoFontFamily,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (customer.parsedStatus != PaymentStatus.PAID) {
                                    Button(
                                        onClick = { onMarkPaid(customer) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Mark Paid")
                                    }
                                    if (customer.parsedStatus != PaymentStatus.OVERDUE) {
                                        OutlinedButton(onClick = { onMarkOverdue(customer) }) {
                                            Text("Overdue")
                                        }
                                    }
                                }
                                OutlinedButton(
                                    onClick = { onNotify(customer) },
                                    modifier = if (customer.parsedStatus == PaymentStatus.PAID) Modifier.weight(1f) else Modifier
                                ) {
                                    Text("Notify")
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(80.dp)) }
    }
}

@Composable
private fun AdminRecurringTab(
    society: Society,
    subscriptions: List<SubscriptionItem>,
    transactions: List<LedgerTransaction>,
    onToggleSubscription: (SubscriptionItem) -> Unit,
    onAddSubscription: () -> Unit,
    onRecordExpense: () -> Unit
) {
    var showLedger by remember { mutableStateOf(false) }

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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !showLedger,
                        onClick = { showLedger = false },
                        label = { Text("Recurring Plans (${subscriptions.size})") }
                    )
                    FilterChip(
                        selected = showLedger,
                        onClick = { showLedger = true },
                        label = { Text("Transactions (${transactions.size})") }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onAddSubscription, modifier = Modifier.weight(1f)) {
                        Text("Add Recurring Plan")
                    }
                    OutlinedButton(onClick = onRecordExpense, modifier = Modifier.weight(1f)) {
                        Text("Record Expense")
                    }
                }
            }
        }

        if (!showLedger) {
            if (subscriptions.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        EmptyLedgerState(
                            title = "No recurring plans yet",
                            subtitle = "Track society maintenance fees, lift AMC, water supply, security contracts, and utility subscriptions with automatic reminders."
                        )
                    }
                }
            } else {
                items(subscriptions, key = { it.id }) { sub ->
                    Column(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), MaterialTheme.shapes.medium)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sub.title, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "${sub.parsedCategory.label} • ${sub.parsedFrequency.label} on day ${sub.billingDay}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (sub.autoRemind) {
                                        Text(
                                            text = "Reminder ${sub.reminderDaysBefore}d before due",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "${if (sub.parsedDirection == CashFlowDirection.INFLOW) "+" else "-"}${formatCurrency(society.currencySymbol, sub.amount)}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontFamily = RobotoMonoFontFamily,
                                        color = if (sub.parsedDirection == CashFlowDirection.INFLOW) StatusPaid else StatusOverdue
                                    )
                                    TextButton(onClick = { onToggleSubscription(sub) }) {
                                        Text(
                                            text = if (sub.parsedStatus == SubscriptionStatus.ACTIVE) "Pause" else "Resume",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (transactions.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        EmptyLedgerState(
                            title = "No ledger transactions yet",
                            subtitle = "Confirmed member payments and society expenses appear here and can be exported to CSV."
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
                                        text = "${tx.customerName} (${tx.unitNumber}) • ${tx.parsedMethod.label} • ${tx.parsedStatus.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "${if (tx.parsedType == TransactionType.COLLECTION) "+" else "-"}${formatCurrency(society.currencySymbol, tx.amount)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontFamily = RobotoMonoFontFamily,
                                    color = if (tx.parsedType == TransactionType.COLLECTION) StatusPaid else StatusOverdue
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(80.dp)) }
    }
}
