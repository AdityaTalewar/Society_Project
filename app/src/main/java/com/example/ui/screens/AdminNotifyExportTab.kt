package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.LedgerTransaction
import com.example.data.PaymentStatus
import com.example.data.Society
import com.example.data.SocietyCustomer
import com.example.data.SocietyNotification
import com.example.data.SubscriptionItem
import com.example.export.CsvExporter
import com.example.notifications.NotificationHelper
import com.example.ui.components.EmptyLedgerState
import com.example.ui.components.formatCurrency
import com.example.ui.theme.RobotoMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun AdminNotifyExportTab(
    society: Society,
    customers: List<SocietyCustomer>,
    subscriptions: List<SubscriptionItem>,
    transactions: List<LedgerTransaction>,
    notifications: List<SocietyNotification>,
    isBusy: Boolean,
    onSendBulkReminders: (List<SocietyCustomer>, String, String) -> Unit,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    val dueCustomers = remember(customers) {
        customers.filter { it.parsedStatus == PaymentStatus.DUE || it.parsedStatus == PaymentStatus.OVERDUE }
    }

    var reminderTitle by remember { mutableStateOf("Monthly Collection Reminder") }
    var reminderMessage by remember {
        mutableStateOf("Hi {name}, your monthly dues of {amount} for unit {unit} are due. Please pay and submit your reference in SocietyPay.")
    }

    var pendingCsvContent by remember { mutableStateOf<String?>(null) }
    val saveCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val csv = pendingCsvContent
        if (uri != null && csv != null) {
            CsvExporter.writeCsvToUri(context, uri, csv).fold(
                onSuccess = { onFeedback("CSV report saved successfully") },
                onFailure = { err -> onFeedback(err.localizedMessage ?: "Failed to save CSV") }
            )
        }
        pendingCsvContent = null
    }

    var localReminderEnabled by remember {
        mutableStateOf(NotificationHelper.isLocalReminderEnabled(context))
    }
    var pendingEnableReminder by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && pendingEnableReminder) {
            NotificationHelper.scheduleMonthlyReminder(
                context = context,
                dayOfMonth = 5,
                societyName = society.name,
                amountLabel = formatCurrency(society.currencySymbol, society.monthlyTarget)
            )
            localReminderEnabled = true
            onFeedback("Monthly admin reminder scheduled for the 5th at 9:30 AM")
        } else if (!granted) {
            onFeedback("Enable notification permission to receive reminder alerts")
        }
        pendingEnableReminder = false
    }

    val timeFormatter = remember { SimpleDateFormat("MMM dd, hh:mm a", Locale.US) }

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
                // CSV Export Center
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), MaterialTheme.shapes.large)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Export Reports to CSV", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Save or share complete society ledgers, member statuses, and recurring subscription schedules.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    val csv = CsvExporter.buildTransactionsCsv(society, transactions)
                                    pendingCsvContent = csv
                                    saveCsvLauncher.launch("societypay_ledger_${CsvExporter.todayStamp()}.csv")
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("export_transactions_csv_button")
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save Ledger")
                            }
                            FilledTonalButton(
                                onClick = {
                                    val csv = CsvExporter.buildTransactionsCsv(society, transactions)
                                    CsvExporter.createShareIntent(
                                        context,
                                        "societypay_ledger_${CsvExporter.todayStamp()}.csv",
                                        csv
                                    ).fold(
                                        onSuccess = { intent -> context.startActivity(intent) },
                                        onFailure = { err -> onFeedback(err.localizedMessage ?: "Share failed") }
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("share_transactions_csv_button")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Share CSV")
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val csv = CsvExporter.buildCustomersCsv(society, customers)
                                    pendingCsvContent = csv
                                    saveCsvLauncher.launch("societypay_members_${CsvExporter.todayStamp()}.csv")
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Save Members CSV")
                            }
                            OutlinedButton(
                                onClick = {
                                    val csv = CsvExporter.buildSubscriptionsCsv(society, subscriptions)
                                    pendingCsvContent = csv
                                    saveCsvLauncher.launch("societypay_subscriptions_${CsvExporter.todayStamp()}.csv")
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Save Plans CSV")
                            }
                        }
                    }
                }

                // Device Reminder Schedule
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
                            .padding(18.dp),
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
                                Text("Monthly Collection Reminder", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Device notification on the 5th of each month",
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
                                        pendingEnableReminder = true
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        NotificationHelper.scheduleMonthlyReminder(
                                            context = context,
                                            dayOfMonth = 5,
                                            societyName = society.name,
                                            amountLabel = formatCurrency(society.currencySymbol, society.monthlyTarget)
                                        )
                                        localReminderEnabled = true
                                        onFeedback("Monthly reminder scheduled")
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

                // Bulk Customer Notification Composer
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Campaign,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Send Reminder to Due Members (${dueCustomers.size})",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        OutlinedTextField(
                            value = reminderTitle,
                            onValueChange = { reminderTitle = it },
                            label = { Text("Notification Title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = reminderMessage,
                            onValueChange = { reminderMessage = it },
                            label = { Text("Message ({name}, {unit}, {amount})") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    onSendBulkReminders(dueCustomers, reminderTitle, reminderMessage)
                                },
                                enabled = !isBusy && dueCustomers.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("send_bulk_reminders_button")
                            ) {
                                Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Notify Due (${dueCustomers.size})")
                            }
                            FilledTonalButton(
                                onClick = {
                                    onSendBulkReminders(customers, reminderTitle, reminderMessage)
                                },
                                enabled = !isBusy && customers.isNotEmpty(),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Notify All (${customers.size})")
                            }
                        }
                    }
                }

                Text(
                    text = "Sent Notifications Log (${notifications.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }

        if (notifications.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    EmptyLedgerState(
                        title = "No notifications sent yet",
                        subtitle = "Send a payment reminder above or notify an individual member from the Members tab."
                    )
                }
            }
        } else {
            items(notifications, key = { it.id }) { notif ->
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
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(notif.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (notif.read) "Read" else "Unread",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (notif.read) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                                )
                            }
                            Text(
                                text = "To: ${notif.recipientName} (${notif.recipientEmail})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(notif.message, style = MaterialTheme.typography.bodyMedium)
                            val ts = notif.createdAt?.toDate()?.let { timeFormatter.format(it) } ?: "Just now"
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

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}
