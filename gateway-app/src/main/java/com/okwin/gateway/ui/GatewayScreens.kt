package com.okwin.gateway.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.okwin.gateway.data.GatewayRepository
import com.okwin.gateway.model.GatewayOrder
import com.okwin.gateway.model.GatewayPreferences
import com.okwin.gateway.model.GatewaySettings
import com.okwin.gateway.model.OrderStatus
import com.okwin.gateway.model.UpiAlertLog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrdersDashboardScreen(
  orders: List<GatewayOrder>,
  listenerGranted: Boolean,
  listenerConnected: Boolean,
  autoVerifyEnabled: Boolean,
  isRefreshing: Boolean,
  isBusy: Boolean,
  onOpenListenerSettings: () -> Unit,
  onRefresh: () -> Unit,
  onApproveOrder: (orderId: String, utr: String) -> Unit,
  onFailOrder: (orderId: String, reason: String) -> Unit,
  onCancelOrder: (orderId: String, reason: String) -> Unit,
) {
  var selectedFilter by remember { mutableStateOf("Active") }
  var searchQuery by remember { mutableStateOf("") }
  var approveTarget by remember { mutableStateOf<GatewayOrder?>(null) }
  var failTarget by remember { mutableStateOf<GatewayOrder?>(null) }
  var cancelTarget by remember { mutableStateOf<GatewayOrder?>(null) }

  val totalVerifiedVolume = remember(orders) { orders.filter { it.status == OrderStatus.SUCCESS }.sumOf { it.amount } }
  val activeCount = remember(orders) { orders.count { it.status.isActive } }
  val cancelCount = remember(orders) { orders.count { it.status == OrderStatus.CANCELLED } }
  val failCount = remember(orders) { orders.count { it.status == OrderStatus.FAILED || it.status == OrderStatus.EXPIRED } }

  val filteredOrders =
    remember(orders, selectedFilter, searchQuery) {
      val q = searchQuery.trim().lowercase()
      orders.filter { o ->
        val matchesTab =
          when (selectedFilter) {
            "Active" -> o.status.isActive
            "UTR Submitted" -> o.status.isActive && o.utr.isNotBlank()
            "Success" -> o.status == OrderStatus.SUCCESS
            "Cancelled" -> o.status == OrderStatus.CANCELLED
            "Failed" -> o.status == OrderStatus.FAILED || o.status == OrderStatus.EXPIRED
            else -> true
          }
        val matchesQuery =
          q.isBlank() ||
            o.orderId.lowercase().contains(q) ||
            o.userEmail.lowercase().contains(q) ||
            o.utr.lowercase().contains(q)
        matchesTab && matchesQuery
      }
    }

  PullToRefreshBox(isRefreshing = isRefreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        ListenerStatusBanner(
          listenerGranted = listenerGranted,
          listenerConnected = listenerConnected,
          autoVerifyEnabled = autoVerifyEnabled,
          onOpenListenerSettings = onOpenListenerSettings,
        )
      }

      item {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          KpiBox("Credited", "₹$totalVerifiedVolume", GatewayGreen, Modifier.weight(1f))
          KpiBox("Active", "$activeCount", GatewayBlue, Modifier.weight(1f))
          KpiBox("Cancelled", "$cancelCount", GatewayAmber, Modifier.weight(1f))
          KpiBox("Failed", "$failCount", GatewayRed, Modifier.weight(1f))
        }
      }

      item {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text("Search Order ID, Email or UTR") },
          leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("gw_orders_search"),
        )
      }

      item {
        val filters = listOf("Active", "UTR Submitted", "Success", "Cancelled", "Failed", "All")
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          filters.forEach { f ->
            FilterChip(
              selected = selectedFilter == f,
              onClick = { selectedFilter = f },
              label = { Text(f, fontSize = 12.sp) },
            )
          }
        }
      }

      if (filteredOrders.isEmpty()) {
        item {
          Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = GatewayCard),
            shape = RoundedCornerShape(14.dp),
          ) {
            Text(
              text = "No $selectedFilter payment orders right now.",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(20.dp),
            )
          }
        }
      } else {
        items(filteredOrders, key = { it.orderId }) { order ->
          GatewayOrderCard(
            order = order,
            isBusy = isBusy,
            onVerifyClick = { approveTarget = order },
            onFailClick = { failTarget = order },
            onCancelClick = { cancelTarget = order },
          )
        }
      }
    }
  }

  approveTarget?.let { target ->
    var utrField by remember(target.orderId) { mutableStateOf(target.utr) }
    AlertDialog(
      onDismissRequest = { approveTarget = null },
      title = { Text("Verify & Credit ₹${target.amount}?", fontWeight = FontWeight.Bold) },
      text = {
        ProvideSafeTextToolbar {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Order ${target.orderId} for ${target.userEmail.ifBlank { target.userId }}")
            OutlinedTextField(
              value = utrField,
              onValueChange = { utrField = it.filter { ch -> ch.isDigit() || ch.isLetter() }.take(18) },
              label = { Text("UTR / Ref No (optional)") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            approveTarget = null
            onApproveOrder(target.orderId, utrField)
          },
          colors = ButtonDefaults.buttonColors(containerColor = GatewayGreen),
        ) {
          Text("Credit Wallet", fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { approveTarget = null }) { Text("Back") }
      },
    )
  }

  failTarget?.let { target ->
    var reason by remember(target.orderId) { mutableStateOf("Payment not received in UPI account") }
    AlertDialog(
      onDismissRequest = { failTarget = null },
      title = { Text("Mark Payment Failed?", fontWeight = FontWeight.Bold) },
      text = {
        ProvideSafeTextToolbar {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("User will see Failed status and ₹0 will be credited.")
            OutlinedTextField(
              value = reason,
              onValueChange = { reason = it },
              label = { Text("Failure Reason") },
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            failTarget = null
            onFailOrder(target.orderId, reason)
          },
          colors = ButtonDefaults.buttonColors(containerColor = GatewayRed),
        ) {
          Text("Mark Failed")
        }
      },
      dismissButton = {
        TextButton(onClick = { failTarget = null }) { Text("Back") }
      },
    )
  }

  cancelTarget?.let { target ->
    var reason by remember(target.orderId) { mutableStateOf("Cancelled by Merchant Admin") }
    AlertDialog(
      onDismissRequest = { cancelTarget = null },
      title = { Text("Cancel Order ${target.orderId}?", fontWeight = FontWeight.Bold) },
      text = {
        ProvideSafeTextToolbar {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = reason,
              onValueChange = { reason = it },
              label = { Text("Cancel Reason") },
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            cancelTarget = null
            onCancelOrder(target.orderId, reason)
          },
          colors = ButtonDefaults.buttonColors(containerColor = GatewayAmber),
        ) {
          Text("Confirm Cancel")
        }
      },
      dismissButton = {
        TextButton(onClick = { cancelTarget = null }) { Text("Back") }
      },
    )
  }
}

@Composable
private fun ListenerStatusBanner(
  listenerGranted: Boolean,
  listenerConnected: Boolean,
  autoVerifyEnabled: Boolean,
  onOpenListenerSettings: () -> Unit,
) {
  val isReady = listenerGranted && autoVerifyEnabled
  val accent = if (isReady) GatewayGreen else GatewayAmber
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    color = accent.copy(alpha = 0.12f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector =
            if (isReady) Icons.Filled.NotificationsActive else Icons.Filled.NotificationsOff,
          contentDescription = null,
          tint = accent,
          modifier = Modifier.size(28.dp),
        )
        Column {
          Text(
            text =
              when {
                !listenerGranted -> "Enable UPI Notification Listener"
                !autoVerifyEnabled -> "Auto-Verify Paused in Setup"
                listenerConnected -> "UPI Auto-Verify LIVE"
                else -> "UPI Listener Enabled (Ready)"
              },
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = accent,
          )
          Text(
            text =
              if (listenerGranted) {
                "PhonePe / GPay / Paytm / Bank alerts auto-credit matching orders."
              } else {
                "Grant Notification Access so received UPI money verifies automatically."
              },
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      if (!listenerGranted) {
        Spacer(modifier = Modifier.width(8.dp))
        Button(
          onClick = onOpenListenerSettings,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.height(44.dp).testTag("gw_enable_listener_btn"),
        ) {
          Text("Allow", fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
      }
    }
  }
}

@Composable
private fun KpiBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
  Card(
    modifier = modifier,
    colors = CardDefaults.cardColors(containerColor = GatewayCard),
    shape = RoundedCornerShape(12.dp),
  ) {
    Column(modifier = Modifier.padding(10.dp)) {
      Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Spacer(modifier = Modifier.height(2.dp))
      Text(value, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = color)
    }
  }
}

@Composable
private fun GatewayOrderCard(
  order: GatewayOrder,
  isBusy: Boolean,
  onVerifyClick: () -> Unit,
  onFailClick: () -> Unit,
  onCancelClick: () -> Unit,
) {
  val statusColor =
    when (order.status) {
      OrderStatus.SUCCESS -> GatewayGreen
      OrderStatus.CANCELLED -> GatewayAmber
      OrderStatus.FAILED, OrderStatus.EXPIRED -> GatewayRed
      else -> GatewayBlue
    }
  Card(
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = GatewayCard),
    shape = RoundedCornerShape(14.dp),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = order.orderId,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
          )
          Text(
            text = order.userEmail.ifBlank { order.userId },
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Column(horizontalAlignment = Alignment.End) {
          Text(
            text = "₹${order.amount}",
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            color = statusColor,
          )
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = statusColor.copy(alpha = 0.16f),
          ) {
            Text(
              text = order.status.label,
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold,
              color = statusColor,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
          }
        }
      }

      if (order.utr.isNotBlank()) {
        Text(
          text = "UTR: ${order.utr}",
          fontFamily = FontFamily.Monospace,
          fontSize = 12.sp,
          color = GatewayGreen,
        )
      }
      val note = order.cancelReason.ifBlank { order.failureReason }
      if (note.isNotBlank()) {
        Text(
          text = note,
          fontSize = 11.sp,
          color = statusColor,
        )
      }
      if (order.createdAtMillis > 0L) {
        Text(
          text = GatewayRepository.formatDisplayDate(order.createdAtMillis),
          fontSize = 10.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      if (order.status.isActive) {
        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = onVerifyClick,
            enabled = !isBusy,
            colors = ButtonDefaults.buttonColors(containerColor = GatewayGreen),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(1.2f).height(44.dp),
          ) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Verify Paid", fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }
          OutlinedButton(
            onClick = onFailClick,
            enabled = !isBusy,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = GatewayRed),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(0.8f).height(44.dp),
          ) {
            Text("Fail", fontSize = 12.sp)
          }
          OutlinedButton(
            onClick = onCancelClick,
            enabled = !isBusy,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = GatewayAmber),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(0.9f).height(44.dp),
          ) {
            Text("Cancel", fontSize = 12.sp)
          }
        }
      }
    }
  }
}

@Composable
fun AlertsMonitorScreen(
  alertLogs: List<UpiAlertLog>,
  isBusy: Boolean,
  onProcessSmsText: (String) -> Unit,
) {
  var pastedText by remember { mutableStateOf("") }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = GatewayCard),
        shape = RoundedCornerShape(16.dp),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Manual UPI / Bank SMS Matcher",
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
          )
          Text(
            text = "Paste any incoming PhonePe / GPay / Paytm / Bank credit SMS to auto-match & credit the player order.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedTextField(
            value = pastedText,
            onValueChange = { pastedText = it },
            placeholder = { Text("e.g. Received ₹100 for OKW... UTR 412345678901") },
            minLines = 2,
            maxLines = 4,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("gw_paste_sms_input"),
          )
          Button(
            onClick = {
              onProcessSmsText(pastedText)
              pastedText = ""
            },
            enabled = !isBusy,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gw_process_sms_btn"),
          ) {
            Text("Parse & Auto-Verify Alert", fontWeight = FontWeight.Bold)
          }
        }
      }
    }

    item {
      Text(
        text = "Recent UPI Notification Alerts (${alertLogs.size})",
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
      )
    }

    if (alertLogs.isEmpty()) {
      item {
        Card(
          modifier = Modifier.fillMaxWidth(),
          colors = CardDefaults.cardColors(containerColor = GatewayCard),
          shape = RoundedCornerShape(14.dp),
        ) {
          Text(
            text = "No incoming UPI notifications logged yet. Once Notification Access is enabled, incoming UPI payments appear here in real time.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            modifier = Modifier.padding(18.dp),
          )
        }
      }
    } else {
      items(alertLogs, key = { it.id }) { log ->
        val isSuccess = log.outcome.startsWith("Auto-Credited")
        Card(
          modifier = Modifier.fillMaxWidth(),
          colors = CardDefaults.cardColors(containerColor = GatewayCard),
          shape = RoundedCornerShape(14.dp),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "${log.appLabel} • ₹${log.parsedAmount}",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
              )
              Text(
                text = GatewayRepository.formatDisplayDate(log.timestampMillis),
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (log.body.isNotBlank()) {
              Text(
                text = log.body,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (log.parsedUtr.isNotBlank()) {
              Text(
                text = "UTR: ${log.parsedUtr}",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = GatewayBlue,
              )
            }
            Text(
              text = log.outcome,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              color = if (isSuccess) GatewayGreen else GatewayAmber,
            )
          }
        }
      }
    }
  }
}

@Composable
fun CancelManagementScreen(orders: List<GatewayOrder>) {
  val cancelledOrFailed =
    remember(orders) {
      orders.filter {
        it.status == OrderStatus.CANCELLED ||
          it.status == OrderStatus.FAILED ||
          it.status == OrderStatus.EXPIRED
      }
    }
  val cancelledCount = remember(cancelledOrFailed) { cancelledOrFailed.count { it.status == OrderStatus.CANCELLED } }
  val failedCount = remember(cancelledOrFailed) { cancelledOrFailed.count { it.status != OrderStatus.CANCELLED } }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        KpiBox("User / Admin Cancelled", "$cancelledCount", GatewayAmber, Modifier.weight(1f))
        KpiBox("Failed / Unpaid Expired", "$failedCount", GatewayRed, Modifier.weight(1f))
      }
    }

    if (cancelledOrFailed.isEmpty()) {
      item {
        Card(
          modifier = Modifier.fillMaxWidth(),
          colors = CardDefaults.cardColors(containerColor = GatewayCard),
          shape = RoundedCornerShape(14.dp),
        ) {
          Text(
            text = "No cancelled or failed orders recorded.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp),
          )
        }
      }
    } else {
      items(cancelledOrFailed, key = { it.orderId }) { o ->
        val isCancel = o.status == OrderStatus.CANCELLED
        val color = if (isCancel) GatewayAmber else GatewayRed
        Card(
          modifier = Modifier.fillMaxWidth(),
          colors = CardDefaults.cardColors(containerColor = GatewayCard),
          shape = RoundedCornerShape(14.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector = if (isCancel) Icons.Filled.Cancel else Icons.Filled.ErrorOutline,
              contentDescription = null,
              tint = color,
              modifier = Modifier.size(28.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "${o.orderId} • ₹${o.amount}",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
              )
              Text(
                text = o.userEmail.ifBlank { o.userId },
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = o.cancelReason.ifBlank { o.failureReason.ifBlank { o.status.label } },
                fontSize = 12.sp,
                color = color,
              )
              if (o.updatedAtMillis > 0L) {
                Text(
                  text = GatewayRepository.formatDisplayDate(o.updatedAtMillis),
                  fontSize = 10.sp,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun GatewaySetupScreen(
  merchantEmail: String,
  activeProjectId: String,
  settings: GatewaySettings,
  prefs: GatewayPreferences,
  isBusy: Boolean,
  onUpdatePrefs: ((GatewayPreferences) -> GatewayPreferences) -> Unit,
  onSaveSettings: (GatewaySettings) -> Unit,
  onOpenListenerSettings: () -> Unit,
  onLogout: () -> Unit,
) {
  var upiIdInput by remember(settings.upiId) { mutableStateOf(settings.upiId) }
  var timeoutInput by remember(settings.timeoutSeconds) { mutableStateOf(settings.timeoutSeconds.toString()) }
  var gatewayUrlInput by remember(settings.gatewayUrl) { mutableStateOf(settings.gatewayUrl) }
  var manualFallback by remember(settings.allowManualUtrFallback) { mutableStateOf(settings.allowManualUtrFallback) }

  var webhookUrl by remember(prefs.webhookForwardUrl) { mutableStateOf(prefs.webhookForwardUrl) }
  var webhookSecret by remember(prefs.webhookSecret) { mutableStateOf(prefs.webhookSecret) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = GatewayCard),
        shape = RoundedCornerShape(16.dp),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = GatewayGreen)
            Column {
              Text("Merchant Account", fontWeight = FontWeight.Bold, fontSize = 15.sp)
              Text(merchantEmail, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
              if (activeProjectId.isNotBlank()) {
                Text(
                  text = "Firebase Project: $activeProjectId",
                  fontSize = 11.sp,
                  fontFamily = FontFamily.Monospace,
                  color = GatewayGreen,
                )
              }
            }
          }
          HorizontalDivider()
          SettingToggleRow(
            title = "Auto-Verify Incoming UPI Alerts",
            subtitle = "Matches PhonePe / GPay / Paytm / Bank alerts automatically",
            checked = prefs.autoVerifyEnabled,
            onCheckedChange = { checked -> onUpdatePrefs { it.copy(autoVerifyEnabled = checked) } },
          )
          SettingToggleRow(
            title = "Auto-Fail Expired Unpaid Orders",
            subtitle = "Marks unpaid orders as Failed after timeout window",
            checked = prefs.autoFailExpired,
            onCheckedChange = { checked -> onUpdatePrefs { it.copy(autoFailExpired = checked) } },
          )
          SettingToggleRow(
            title = "Listen All Notification Apps",
            subtitle = "Enable if your regional bank SMS/app isn't in default UPI list",
            checked = prefs.listenAllApps,
            onCheckedChange = { checked -> onUpdatePrefs { it.copy(listenAllApps = checked) } },
          )
          OutlinedButton(
            onClick = onOpenListenerSettings,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp),
          ) {
            Text("Open Android Notification Access Settings")
          }
        }
      }
    }

    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = GatewayCard),
        shape = RoundedCornerShape(16.dp),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Okwin eSports Gateway Sync", fontWeight = FontWeight.Bold, fontSize = 15.sp)
          OutlinedTextField(
            value = upiIdInput,
            onValueChange = { upiIdInput = it },
            label = { Text("Merchant UPI ID") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("gw_setup_upi"),
          )
          OutlinedTextField(
            value = timeoutInput,
            onValueChange = { timeoutInput = it.filter { ch -> ch.isDigit() }.take(3) },
            label = { Text("Order Timeout (Seconds)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = gatewayUrlInput,
            onValueChange = { gatewayUrlInput = it },
            label = { Text("Optional Web Gateway Server (https://...)") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          )
          SettingToggleRow(
            title = "Allow Manual UTR / Screenshot Fallback",
            subtitle = "Let players enter 12-digit UTR or upload receipt",
            checked = manualFallback,
            onCheckedChange = { manualFallback = it },
          )
          Button(
            onClick = {
              onSaveSettings(
                settings.copy(
                  upiId = upiIdInput,
                  timeoutSeconds = (timeoutInput.toIntOrNull() ?: 300).coerceIn(60, 900),
                  gatewayUrl = gatewayUrlInput,
                  allowManualUtrFallback = manualFallback,
                  provider = "Okwin Own Gateway",
                  enabled = true,
                ),
              )
            },
            enabled = !isBusy,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gw_save_settings_btn"),
          ) {
            Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Save & Sync to User App", fontWeight = FontWeight.Bold)
          }
        }
      }
    }

    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = GatewayCard),
        shape = RoundedCornerShape(16.dp),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Optional Webhook Server Forwarder", fontWeight = FontWeight.Bold, fontSize = 15.sp)
          OutlinedTextField(
            value = webhookUrl,
            onValueChange = { webhookUrl = it },
            label = { Text("Webhook Endpoint (https://.../api/webhooks/upi-alert)") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = webhookSecret,
            onValueChange = { webhookSecret = it },
            label = { Text("x-webhook-secret") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedButton(
            onClick = {
              onUpdatePrefs {
                it.copy(webhookForwardUrl = webhookUrl.trim(), webhookSecret = webhookSecret.trim())
              }
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp),
          ) {
            Text("Save Webhook Forwarder")
          }
        }
      }
    }

    item {
      OutlinedButton(
        onClick = onLogout,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = GatewayRed),
        border = BorderStroke(1.dp, GatewayRed.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("gw_logout_btn"),
      ) {
        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text("Sign Out Merchant Console", fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
private fun SettingToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
      Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
      Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
