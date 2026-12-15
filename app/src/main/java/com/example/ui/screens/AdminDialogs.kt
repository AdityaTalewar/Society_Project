package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.CashFlowDirection
import com.example.data.CycleType
import com.example.data.NotificationCategory
import com.example.data.PaymentMethod
import com.example.data.Society
import com.example.data.SocietyCustomer
import com.example.data.SubscriptionCategory
import com.example.data.TransactionType

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddCustomerDialog(
    currencySymbol: String,
    onDismiss: () -> Unit,
    onConfirm: (
        fullName: String,
        unitNumber: String,
        email: String,
        phone: String?,
        planTitle: String,
        monthlyAmount: Double,
        billingDay: Long,
        cycleType: CycleType
    ) -> Unit
) {
    var fullName by remember { mutableStateOf("") }
    var unitNumber by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var planTitle by remember { mutableStateOf("Monthly Society Maintenance") }
    var amountText by remember { mutableStateOf("2500") }
    var billingDayText by remember { mutableStateOf("5") }
    var cycleType by remember { mutableStateOf(CycleType.MONTHLY) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Society Customer") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("Customer Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = unitNumber,
                        onValueChange = { unitNumber = it },
                        label = { Text("Flat / Unit") },
                        placeholder = { Text("A-101") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = billingDayText,
                        onValueChange = { billingDayText = it },
                        label = { Text("Due Day (1-28)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Google Gmail Address") },
                    placeholder = { Text("resident@gmail.com") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone (Optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = planTitle,
                    onValueChange = { planTitle = it },
                    label = { Text("Collection Plan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Fee Amount ($currencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CycleType.entries.forEach { cycle ->
                        FilterChip(
                            selected = cycleType == cycle,
                            onClick = { cycleType = cycle },
                            label = { Text(cycle.label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = amountText.toDoubleOrNull() ?: 0.0
                    val day = (billingDayText.toLongOrNull() ?: 5L).coerceIn(1L, 28L)
                    onConfirm(fullName, unitNumber, email, phone, planTitle, amount, day, cycleType)
                },
                enabled = fullName.isNotBlank() && unitNumber.isNotBlank() && email.contains("@")
            ) {
                Text("Add & Invite")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddSubscriptionDialog(
    currencySymbol: String,
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        category: SubscriptionCategory,
        direction: CashFlowDirection,
        amount: Double,
        billingDay: Long,
        frequency: CycleType,
        reminderDaysBefore: Long,
        autoRemind: Boolean,
        notes: String?
    ) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(SubscriptionCategory.MAINTENANCE) }
    var direction by remember { mutableStateOf(CashFlowDirection.OUTFLOW) }
    var amountText by remember { mutableStateOf("") }
    var billingDayText by remember { mutableStateOf("5") }
    var frequency by remember { mutableStateOf(CycleType.MONTHLY) }
    var remindDaysText by remember { mutableStateOf("3") }
    var autoRemind by remember { mutableStateOf(true) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Recurring Payment") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Subscription / Plan Name") },
                    placeholder = { Text("Lift AMC / Water Tanker") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Amount ($currencySymbol)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = billingDayText,
                        onValueChange = { billingDayText = it },
                        label = { Text("Day (1-28)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("Direction", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CashFlowDirection.entries.forEach { dir ->
                        FilterChip(
                            selected = direction == dir,
                            onClick = { direction = dir },
                            label = { Text(dir.label) }
                        )
                    }
                }
                Text("Category", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SubscriptionCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }
                Text("Frequency", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CycleType.entries.forEach { cyc ->
                        FilterChip(
                            selected = frequency == cyc,
                            onClick = { frequency = cyc },
                            label = { Text(cyc.label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto Reminder Alert", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = autoRemind, onCheckedChange = { autoRemind = it })
                }
                if (autoRemind) {
                    OutlinedTextField(
                        value = remindDaysText,
                        onValueChange = { remindDaysText = it },
                        label = { Text("Remind Days Before Due") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (Optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = amountText.toDoubleOrNull() ?: 0.0
                    val day = (billingDayText.toLongOrNull() ?: 5L).coerceIn(1L, 28L)
                    val remindDays = (remindDaysText.toLongOrNull() ?: 3L).coerceIn(0L, 15L)
                    onConfirm(title, category, direction, amount, day, frequency, remindDays, autoRemind, notes)
                },
                enabled = title.isNotBlank() && (amountText.toDoubleOrNull() ?: -1.0) >= 0.0
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecordExpenseDialog(
    currencySymbol: String,
    onDismiss: () -> Unit,
    onConfirm: (title: String, amount: Double, txType: TransactionType, method: PaymentMethod, note: String?) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var txType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var method by remember { mutableStateOf(PaymentMethod.BANK_TRANSFER) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Society Expense") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Expense / Bill Description") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount ($currencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(TransactionType.EXPENSE, TransactionType.SUBSCRIPTION).forEach { t ->
                        FilterChip(
                            selected = txType == t,
                            onClick = { txType = t },
                            label = { Text(t.label) }
                        )
                    }
                }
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
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Reference / Invoice No.") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    onConfirm(title, amt, txType, method, note)
                },
                enabled = title.isNotBlank() && (amountText.toDoubleOrNull() ?: 0.0) > 0.0
            ) {
                Text("Deduct & Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MarkPaidDialog(
    customer: SocietyCustomer,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onConfirm: (PaymentMethod, String?) -> Unit
) {
    var method by remember { mutableStateOf(PaymentMethod.UPI) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Payment • ${customer.unitNumber}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${customer.fullName} • $currencySymbol${customer.monthlyAmount.toInt()}",
                    style = MaterialTheme.typography.titleSmall
                )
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
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Transaction Ref / Note (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(method, note) }) {
                Text("Confirm Paid")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SendNotificationDialog(
    customer: SocietyCustomer,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onConfirm: (title: String, message: String, category: NotificationCategory) -> Unit
) {
    var category by remember { mutableStateOf(NotificationCategory.REMINDER) }
    var title by remember { mutableStateOf("Payment Reminder • Unit ${customer.unitNumber}") }
    var message by remember {
        mutableStateOf(
            "Hi ${customer.fullName}, please clear your ${customer.planTitle} due of $currencySymbol${customer.monthlyAmount.toInt()} by day ${customer.billingDay}."
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Notify ${customer.fullName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NotificationCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Notification Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text("Message") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, message, category) },
                enabled = title.isNotBlank() && message.isNotBlank()
            ) {
                Text("Send Notification")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun PaymentGatewaySetupDialog(
    society: Society,
    onDismiss: () -> Unit,
    onConfirm: (upiId: String, gatewayPaymentUrl: String, bankDetails: String) -> Unit
) {
    var upiId by remember(society.id) { mutableStateOf(society.upiId.orEmpty()) }
    var gatewayUrl by remember(society.id) { mutableStateOf(society.gatewayPaymentUrl.orEmpty()) }
    var bankDetails by remember(society.id) { mutableStateOf(society.bankDetails.orEmpty()) }

    val cleanUrl = gatewayUrl.trim()
    val urlError = cleanUrl.isNotEmpty() && !cleanUrl.startsWith("https://")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Member Payment Gateway") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Configure how society members pay monthly dues directly from the app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = upiId,
                    onValueChange = { upiId = it },
                    label = { Text("Society UPI ID (VPA)") },
                    placeholder = { Text("e.g. society@okicici") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gateway_upi_input")
                )
                OutlinedTextField(
                    value = gatewayUrl,
                    onValueChange = { gatewayUrl = it },
                    label = { Text("Online Checkout Link (HTTPS, Optional)") },
                    placeholder = { Text("https://rzp.io/l/your-society") },
                    isError = urlError,
                    supportingText = if (urlError) {
                        { Text("Checkout link must start with https://") }
                    } else null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gateway_url_input")
                )
                OutlinedTextField(
                    value = bankDetails,
                    onValueChange = { bankDetails = it },
                    label = { Text("Bank Account / IFSC (Optional)") },
                    placeholder = { Text("A/C 1234567890 • IFSC SBIN0001234") },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gateway_bank_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(upiId, gatewayUrl, bankDetails) },
                enabled = !urlError,
                modifier = Modifier.testTag("save_gateway_button")
            ) {
                Text("Save Gateway")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
