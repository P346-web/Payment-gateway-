package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Paragliding
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.window.DialogProperties
import com.example.data.TournamentRepository
import com.example.model.AirdropOffer
import com.example.model.AppSettings
import com.example.model.PaymentOrder
import com.example.model.PaymentOrderStatus
import com.example.model.UserProfile
import com.example.ui.components.AppNetworkImage
import com.example.ui.components.FloatingToastBanner
import com.example.ui.components.ProvideSafeTextToolbar
import com.example.ui.components.copyTextToClipboard
import com.example.ui.components.openExternalUrl
import com.example.ui.components.rememberClearInputOverlays
import com.example.ui.theme.BrandGold
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.ToastBanner
import kotlinx.coroutines.delay
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DepositBottomSheet(
  user: UserProfile?,
  settings: AppSettings,
  activeOrder: PaymentOrder? = null,
  isVerifying: Boolean = false,
  isBusy: Boolean,
  toast: ToastBanner? = null,
  onStartAutoOrder: (amount: Int) -> Unit,
  onVerifyNow: () -> Unit,
  onCancelOrder: (orderId: String, reason: String) -> Unit,
  onSubmitUtr: (orderId: String, utr: String) -> Unit,
  onClearOrder: () -> Unit,
  onSubmitDeposit: (amount: Int, utr: String, screenshotUri: Uri?, orderId: String?, onDone: () -> Unit) -> Unit,
  onShowToast: (String, Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  var clearInputOverlays by remember { mutableStateOf({}) }
  val safeDismiss = {
    clearInputOverlays()
    if (activeOrder?.status?.isTerminal == true) {
      onClearOrder()
    }
    onDismiss()
  }

  val isVip = TournamentRepository.isVipActive(user)
  val minDep = if (isVip) max(1, settings.minDeposit / 2) else settings.minDeposit

  var amtInput by remember { mutableStateOf("") }
  var utrInput by remember { mutableStateOf("") }
  var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
  var showManualFallback by remember(activeOrder?.orderId) { mutableStateOf(false) }
  var showCancelReasonSheet by remember(activeOrder?.orderId) { mutableStateOf(false) }

  val photoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) selectedImageUri = uri
    }

  ModalBottomSheet(
    onDismissRequest = safeDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
  ) {
    ProvideSafeTextToolbar {
      val innerClear = rememberClearInputOverlays()
      LaunchedEffect(innerClear) { clearInputOverlays = innerClear }
      Box(modifier = Modifier.fillMaxWidth()) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text(text = "Add Cash", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.VerifiedUser,
                contentDescription = null,
                tint = SuccessGreen,
                modifier = Modifier.size(13.dp),
              )
              Text(
                text = "${settings.paymentGateway.provider} Gateway",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = SuccessGreen,
              )
            }
          }
          IconButton(onClick = safeDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") }
        }
        Spacer(modifier = Modifier.height(12.dp))

        if (activeOrder == null) {
          Text(
            text = "Min Deposit: ₹$minDep" + if (isVip) " (50% VIP Discount)" else "",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedTextField(
            value = amtInput,
            onValueChange = { amtInput = it },
            placeholder = { Text("0") },
            leadingIcon = { Icon(Icons.Filled.CurrencyRupee, contentDescription = null) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("deposit_amount_input"),
          )
          Spacer(modifier = Modifier.height(12.dp))
          Text(
            text = "Quick Amount",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(8.dp))
          val quickAmounts = listOf(10, 20, 30, 50, 100, 500)
          quickAmounts.chunked(3).forEach { rowAmts ->
            Row(
              modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              rowAmts.forEach { amt ->
                OutlinedButton(
                  onClick = { amtInput = amt.toString() },
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.weight(1f).height(48.dp),
                ) {
                  Text("₹$amt", fontWeight = FontWeight.SemiBold)
                }
              }
            }
          }
          Spacer(modifier = Modifier.height(10.dp))
          Button(
            onClick = {
              clearInputOverlays()
              val parsed = amtInput.trim().toIntOrNull() ?: 0
              if (parsed < minDep) {
                onShowToast("Minimum deposit is ₹$minDep", true)
              } else {
                onStartAutoOrder(parsed)
              }
            },
            enabled = !isBusy,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("deposit_next_button"),
          ) {
            if (isBusy) {
              CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.dp,
                modifier = Modifier.size(20.dp),
              )
            } else {
              Text("Proceed to Pay", fontWeight = FontWeight.Bold)
            }
          }
        } else {
          when (activeOrder.status) {
            PaymentOrderStatus.SUCCESS -> {
              Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = SuccessGreen.copy(alpha = 0.12f),
                border = BorderStroke(1.5.dp, SuccessGreen),
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(22.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Payment Successful",
                    tint = SuccessGreen,
                    modifier = Modifier.size(56.dp),
                  )
                  Spacer(modifier = Modifier.height(10.dp))
                  Text(
                    text = "Payment Successful!",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = SuccessGreen,
                  )
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = "₹${activeOrder.amount} added to Deposit Wallet",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Spacer(modifier = Modifier.height(10.dp))
                  Text(
                    text = "Order ID: ${activeOrder.orderId}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  if (activeOrder.utr.isNotBlank()) {
                    Text(
                      text = "UTR: ${activeOrder.utr}",
                      fontFamily = FontFamily.Monospace,
                      fontSize = 11.sp,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
              Spacer(modifier = Modifier.height(16.dp))
              Button(
                onClick = safeDismiss,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("deposit_success_done_button"),
              ) {
                Text("Done", fontWeight = FontWeight.Bold)
              }
            }

            PaymentOrderStatus.FAILED, PaymentOrderStatus.EXPIRED -> {
              Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = ErrorRed.copy(alpha = 0.1f),
                border = BorderStroke(1.5.dp, ErrorRed),
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(22.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = "Payment Failed",
                    tint = ErrorRed,
                    modifier = Modifier.size(54.dp),
                  )
                  Spacer(modifier = Modifier.height(10.dp))
                  Text(
                    text = "Payment Failed",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = ErrorRed,
                  )
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = activeOrder.failureReason.ifBlank { "No payment received for this order." },
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Spacer(modifier = Modifier.height(8.dp))
                  Text(
                    text = "Order ID: ${activeOrder.orderId} • ₹${activeOrder.amount}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              Spacer(modifier = Modifier.height(16.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                OutlinedButton(
                  onClick = safeDismiss,
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.weight(0.45f).height(50.dp),
                ) {
                  Text("Close")
                }
                Button(
                  onClick = { onStartAutoOrder(activeOrder.amount) },
                  enabled = !isBusy,
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.weight(1f).height(50.dp).testTag("deposit_retry_button"),
                ) {
                  Text("Try Again ₹${activeOrder.amount}", fontWeight = FontWeight.Bold)
                }
              }
            }

            PaymentOrderStatus.CANCELLED -> {
              Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFFFFAA00).copy(alpha = 0.1f),
                border = BorderStroke(1.5.dp, Color(0xFFFFAA00)),
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(22.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  Icon(
                    imageVector = Icons.Filled.Cancel,
                    contentDescription = "Payment Cancelled",
                    tint = Color(0xFFD97706),
                    modifier = Modifier.size(54.dp),
                  )
                  Spacer(modifier = Modifier.height(10.dp))
                  Text(
                    text = "Payment Cancelled",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFFD97706),
                  )
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = activeOrder.cancelReason.ifBlank { "Cancelled by user" },
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Spacer(modifier = Modifier.height(8.dp))
                  Text(
                    text = "Order ID: ${activeOrder.orderId} • ₹${activeOrder.amount}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              Spacer(modifier = Modifier.height(16.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                OutlinedButton(
                  onClick = safeDismiss,
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.weight(0.45f).height(50.dp),
                ) {
                  Text("Close")
                }
                Button(
                  onClick = { onStartAutoOrder(activeOrder.amount) },
                  enabled = !isBusy,
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.weight(1f).height(50.dp).testTag("deposit_retry_cancelled_button"),
                ) {
                  Text("Retry ₹${activeOrder.amount}", fontWeight = FontWeight.Bold)
                }
              }
            }

            PaymentOrderStatus.CREATED, PaymentOrderStatus.VERIFYING -> {
              var remainingSec by remember(activeOrder.orderId, activeOrder.expiresAtMillis) {
                mutableLongStateOf(
                  ((activeOrder.expiresAtMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L),
                )
              }
              LaunchedEffect(activeOrder.orderId, activeOrder.expiresAtMillis) {
                while (remainingSec > 0L) {
                  delay(1000L)
                  remainingSec =
                    ((activeOrder.expiresAtMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                  if (remainingSec == 0L) {
                    onVerifyNow()
                    break
                  }
                }
              }
              val mm = remainingSec / 60L
              val ss = remainingSec % 60L
              val timerText = "%02d:%02d".format(mm, ss)

              Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column {
                    Text(
                      text = "Order: ${activeOrder.orderId}",
                      fontFamily = FontFamily.Monospace,
                      fontSize = 11.sp,
                      fontWeight = FontWeight.Bold,
                    )
                    Text(
                      text = "Pay Exactly ₹${activeOrder.amount}",
                      fontSize = 15.sp,
                      fontWeight = FontWeight.ExtraBold,
                      color = SuccessGreen,
                    )
                  }
                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFFFAA00).copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, Color(0xFFFFAA00)),
                  ) {
                    Text(
                      text = timerText,
                      fontFamily = FontFamily.Monospace,
                      fontWeight = FontWeight.ExtraBold,
                      fontSize = 13.sp,
                      color = Color(0xFFD97706),
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                  }
                }
              }

              Spacer(modifier = Modifier.height(12.dp))

              Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                val upiUri =
                  activeOrder.upiUri.ifBlank {
                    "upi://pay?pa=${settings.upiId}&pn=${Uri.encode(settings.appName)}&tr=${Uri.encode(activeOrder.orderId)}&am=${activeOrder.amount}&cu=INR"
                  }
                if (upiUri.isNotBlank()) {
                  val qrUrl =
                    "https://api.qrserver.com/v1/create-qr-code/?size=250x250&data=${Uri.encode(upiUri)}"
                  AppNetworkImage(
                    url = qrUrl,
                    contentDescription = "UPI QR Code",
                    contentScale = ContentScale.Fit,
                    fallbackIcon = Icons.Filled.QrCode2,
                    allowTapRetry = true,
                    backgroundColor = Color.White,
                    modifier =
                      Modifier.size(172.dp)
                        .clip(RoundedCornerShape(12.dp)),
                  )
                  Spacer(modifier = Modifier.height(8.dp))
                  if (activeOrder.upiId.isNotBlank()) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                      Text(
                        text = "UPI: ${activeOrder.upiId}",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0099CC),
                        fontSize = 12.sp,
                      )
                      IconButton(
                        onClick = {
                          copyTextToClipboard(context, "UPI ID", activeOrder.upiId)
                          onShowToast("UPI Copied!", false)
                        },
                      ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy UPI")
                      }
                    }
                  }
                  Button(
                    onClick = { openExternalUrl(context, upiUri) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("deposit_pay_upi_button"),
                  ) {
                    Text("Pay ₹${activeOrder.amount} via UPI App", fontWeight = FontWeight.Bold)
                  }
                  if (activeOrder.paymentUrl.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                      onClick = { openExternalUrl(context, activeOrder.paymentUrl) },
                      shape = RoundedCornerShape(12.dp),
                      modifier = Modifier.fillMaxWidth().height(46.dp).testTag("deposit_open_web_checkout"),
                    ) {
                      Text("Open Web Gateway Checkout", fontWeight = FontWeight.SemiBold)
                    }
                  }
                } else {
                  Text(
                    text = "Admin UPI ID is not configured yet.",
                    fontSize = 12.sp,
                    color = ErrorRed,
                  )
                }
              }

              Spacer(modifier = Modifier.height(12.dp))

              Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
              ) {
                Column(modifier = Modifier.padding(12.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text =
                        if (settings.paymentGateway.gatewayUrl.isNotBlank()) {
                          "Auto-Verify Active: checking every 4s..."
                        } else {
                          "Awaiting Gateway / Bank Verification..."
                        },
                      fontSize = 12.sp,
                      fontWeight = FontWeight.SemiBold,
                    )
                    if (isVerifying) {
                      CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    }
                  }
                  if (isVerifying) {
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                  }
                }
              }

              Spacer(modifier = Modifier.height(10.dp))

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                OutlinedButton(
                  onClick = {
                    clearInputOverlays()
                    showCancelReasonSheet = true
                  },
                  enabled = !isBusy,
                  shape = RoundedCornerShape(12.dp),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRed),
                  border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.5f)),
                  modifier = Modifier.weight(1f).height(48.dp).testTag("deposit_cancel_button"),
                ) {
                  Text("Cancel Payment", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Button(
                  onClick = {
                    clearInputOverlays()
                    onVerifyNow()
                  },
                  enabled = !isBusy && !isVerifying,
                  colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.weight(1f).height(48.dp).testTag("deposit_verify_now_button"),
                ) {
                  Text("Verify Now", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
              }

              Spacer(modifier = Modifier.height(10.dp))
              OutlinedTextField(
                value = utrInput,
                onValueChange = { utrInput = it.filter { ch -> ch.isDigit() }.take(12) },
                label = { Text("Paid? Enter 12-Digit UTR") },
                leadingIcon = { Icon(Icons.Filled.Tag, contentDescription = null) },
                trailingIcon = {
                  TextButton(
                    onClick = {
                      clearInputOverlays()
                      onSubmitUtr(activeOrder.orderId, utrInput)
                    },
                    enabled = !isBusy && utrInput.length == 12,
                    modifier = Modifier.testTag("deposit_submit_utr_button"),
                  ) {
                    Text("Submit", fontWeight = FontWeight.Bold)
                  }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("deposit_utr_input"),
              )
              if (activeOrder.utr.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = "Submitted UTR: ${activeOrder.utr} (Verifying...)",
                  fontSize = 11.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = SuccessGreen,
                )
              }

              if (settings.paymentGateway.allowManualUtrFallback) {
                Spacer(modifier = Modifier.height(6.dp))
                TextButton(
                  onClick = {
                    clearInputOverlays()
                    showManualFallback = !showManualFallback
                  },
                  modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                  Text(
                    text =
                      if (showManualFallback) "Hide Screenshot Upload"
                      else "Upload Payment Screenshot Proof",
                    fontSize = 12.sp,
                  )
                }

                if (showManualFallback) {
                  HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                  OutlinedButton(
                    onClick = {
                      photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                      )
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("deposit_pick_screenshot"),
                  ) {
                    Icon(Icons.Filled.Image, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                      text =
                        if (selectedImageUri != null) "Screenshot Selected"
                        else "Pick Payment Screenshot",
                    )
                  }
                  Spacer(modifier = Modifier.height(8.dp))
                  Button(
                    onClick = {
                      clearInputOverlays()
                      onSubmitDeposit(
                        activeOrder.amount,
                        utrInput,
                        selectedImageUri,
                        activeOrder.orderId,
                      ) {
                        showManualFallback = false
                        utrInput = ""
                        selectedImageUri = null
                      }
                    },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("deposit_confirm_button"),
                  ) {
                    Text("Submit Screenshot for Verification", fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(24.dp))
      }
      FloatingToastBanner(
        toast = toast,
        modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
      )
      }
    }
  }

  if (showCancelReasonSheet && activeOrder != null) {
    val reasons =
      listOf(
        "Changed my mind",
        "UPI app not opening / issue",
        "Entered wrong amount",
        "Will pay later",
      )
    AlertDialog(
      onDismissRequest = { showCancelReasonSheet = false },
      title = { Text("Cancel Payment?", fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Select reason to cancel Order ${activeOrder.orderId}:",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          reasons.forEach { reason ->
            OutlinedButton(
              onClick = {
                showCancelReasonSheet = false
                onCancelOrder(activeOrder.orderId, reason)
              },
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
              Text(reason, fontSize = 13.sp)
            }
          }
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(onClick = { showCancelReasonSheet = false }) { Text("Keep Paying") }
      },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WithdrawBottomSheet(
  user: UserProfile?,
  settings: AppSettings,
  isBusy: Boolean,
  toast: ToastBanner? = null,
  onSubmitWithdraw: (amount: String, upiId: String, accountName: String, onDone: () -> Unit) -> Unit,
  onDismiss: () -> Unit,
) {
  var clearInputOverlays by remember { mutableStateOf({}) }
  val safeDismiss = {
    clearInputOverlays()
    onDismiss()
  }

  val isVip = TournamentRepository.isVipActive(user)
  val winBal = user?.wallets?.winning?.toInt() ?: 0
  var amt by remember { mutableStateOf("") }
  var upi by remember { mutableStateOf("") }
  var holderName by remember { mutableStateOf("") }

  ModalBottomSheet(
    onDismissRequest = safeDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
  ) {
    ProvideSafeTextToolbar {
      val innerClear = rememberClearInputOverlays()
      LaunchedEffect(innerClear) { clearInputOverlays = innerClear }
      Box(modifier = Modifier.fillMaxWidth()) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
      ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = "Withdraw Winnings", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        IconButton(onClick = safeDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") }
      }
      Spacer(modifier = Modifier.height(10.dp))
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFFFAA00).copy(alpha = 0.1f),
        border = BorderStroke(1.dp, Color(0xFFFFAA00)),
      ) {
        Column(modifier = Modifier.padding(12.dp)) {
          Text(
            text = "Available Winnings: ₹$winBal",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFD97706),
          )
          Text(
            text = "Limits: ₹${settings.widMin} to ₹${settings.widMax}",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "Daily limit: ${if (isVip) 3 else 1} withdrawal(s)",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Spacer(modifier = Modifier.height(14.dp))
      OutlinedTextField(
        value = amt,
        onValueChange = { amt = it },
        label = { Text("Withdraw Amount") },
        leadingIcon = { Icon(Icons.Filled.CurrencyRupee, contentDescription = null) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("withdraw_amount_input"),
      )
      Spacer(modifier = Modifier.height(10.dp))
      OutlinedTextField(
        value = upi,
        onValueChange = { upi = it },
        label = { Text("UPI ID or PhonePe Number") },
        leadingIcon = { Icon(Icons.Filled.PhoneAndroid, contentDescription = null) },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("withdraw_upi_input"),
      )
      Spacer(modifier = Modifier.height(10.dp))
      OutlinedTextField(
        value = holderName,
        onValueChange = { holderName = it },
        label = { Text("Account Holder Name") },
        leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("withdraw_name_input"),
      )
      Spacer(modifier = Modifier.height(16.dp))
      Button(
        onClick = {
          clearInputOverlays()
          onSubmitWithdraw(amt, upi, holderName, safeDismiss)
        },
        enabled = !isBusy,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("withdraw_submit_button"),
      ) {
        if (isBusy) {
          CircularProgressIndicator(
            color = Color.White,
            strokeWidth = 2.dp,
            modifier = Modifier.size(20.dp),
          )
        } else {
          Text("Request Withdraw", fontWeight = FontWeight.Bold)
        }
      }
      Spacer(modifier = Modifier.height(24.dp))
      }
      FloatingToastBanner(
        toast = toast,
        modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
      )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VipStoreBottomSheet(
  user: UserProfile?,
  settings: AppSettings,
  isBusy: Boolean,
  toast: ToastBanner? = null,
  onBuyItem: (itemKey: String, onDone: () -> Unit) -> Unit,
  onOpenDeposit: () -> Unit = {},
  onRefreshStore: () -> Unit = {},
  onDismiss: () -> Unit,
) {
  var selectedTab by remember { mutableIntStateOf(0) }
  var confirmItem by remember { mutableStateOf<Triple<String, String, Int>?>(null) }

  val isVip = TournamentRepository.isVipActive(user)
  val pricing = settings.pricing
  val vipEligibleBalance = ((user?.wallets?.deposit ?: 0.0) + (user?.wallets?.winning ?: 0.0)).toInt()
  val bonusBalance = (user?.wallets?.bonus ?: 0.0).toInt()
  val itemEligibleBalance = vipEligibleBalance + bonusBalance
  val displayedBalance = if (selectedTab == 1) itemEligibleBalance else vipEligibleBalance
  val balanceLabel =
    if (selectedTab == 1) "Bonus + Dep + Win: ₹$displayedBalance"
    else "Deposit + Winning: ₹$displayedBalance"
  val ownsCrown = TournamentRepository.ownsItem(user, "gold_crown")
  val ownsTick = TournamentRepository.ownsItem(user, "blue_tick")
  val ownsAvatar = TournamentRepository.ownsItem(user, "avatar_upload")

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = DeepNavy,
    contentColor = Color.White,
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
      ) {
        if (isBusy) {
          LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            color = BrandGold,
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Filled.WorkspacePremium, contentDescription = null, tint = BrandGold)
            Text(
              text = "VIP & Store",
              fontSize = 18.sp,
              fontWeight = FontWeight.Bold,
              color = BrandGold,
            )
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onRefreshStore, enabled = !isBusy) {
              Icon(Icons.Filled.Refresh, contentDescription = "Refresh Balance", tint = Color.White)
            }
            IconButton(onClick = onDismiss) {
              Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
            }
          }
        }

        Surface(
          modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
          shape = RoundedCornerShape(10.dp),
          color = Color.White.copy(alpha = 0.08f),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                Icons.Filled.AccountBalanceWallet,
                contentDescription = null,
                tint = BrandGold,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = balanceLabel,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
              )
            }
            Text(
              text = "+ Add Cash",
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              color = SuccessGreen,
              modifier = Modifier.clickable {
                onDismiss()
                onOpenDeposit()
              },
            )
          }
        }

      Spacer(modifier = Modifier.height(10.dp))

      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.1f))
            .padding(4.dp),
      ) {
        listOf("VIP Passes", "Individual Items").forEachIndexed { idx, label ->
          val active = selectedTab == idx
          Box(
            modifier =
              Modifier.weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(if (active) Color.White.copy(alpha = 0.22f) else Color.Transparent)
                .clickable { selectedTab = idx }
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = label,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              color = Color.White,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      if (selectedTab == 0) {
        Text(
          text =
            "Unlock All Premium Features:\n" +
              "✔ Profile Avatar Upload\n" +
              "✔ Exclusive Gold Crown & Blue Tick\n" +
              "✔ Direct Admin Message Access\n" +
              "✔ 3 Daily Withdrawals (Normal is 1)\n" +
              "✔ Deposit limits reduced by 50%\n" +
              "✔ Access to 'VIP Only' Matches",
          fontSize = 12.sp,
          lineHeight = 20.sp,
          color = Color(0xFFCCCCCC),
        )
        Spacer(modifier = Modifier.height(14.dp))
        if (isVip) {
          val expMs = TournamentRepository.parseMillis(user?.vipExpiryIso)
          val expStr =
            if (expMs > 0L) TournamentRepository.formatDisplayDate(expMs)
            else user?.vipExpiryIso.orEmpty()
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = SuccessGreen.copy(alpha = 0.2f),
            border = BorderStroke(1.dp, SuccessGreen),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = SuccessGreen)
                Text("VIP Active", fontWeight = FontWeight.Bold, color = SuccessGreen)
              }
              Spacer(modifier = Modifier.height(4.dp))
              Text("Expires on: $expStr", fontSize = 12.sp, color = Color.White)
            }
          }
        } else {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            VipPassCard(
              title = "Weekly Pass",
              price = pricing.vipWeekly,
              onClick = {
                confirmItem =
                  Triple("vip_weekly", "Weekly VIP for ₹${pricing.vipWeekly}", pricing.vipWeekly)
              },
              modifier = Modifier.weight(1f),
            )
            VipPassCard(
              title = "Monthly Pass",
              price = pricing.vipMonthly,
              onClick = {
                confirmItem =
                  Triple("vip_monthly", "Monthly VIP for ₹${pricing.vipMonthly}", pricing.vipMonthly)
              },
              modifier = Modifier.weight(1f),
            )
          }
        }
      } else {
        Text(
          text = "Buy using Bonus, Deposit, or Winning wallet. Items expire 1 month from purchase date.",
          fontSize = 12.sp,
          color = Color(0xFFBBBBBB),
        )
        Spacer(modifier = Modifier.height(12.dp))
        StoreItemRow(
          title = "Gold Crown",
          subtitle = "Show crown & gold border",
          price = pricing.itemCrown,
          owned = ownsCrown,
          expiryIso = user?.purchasedItemExpiries?.get("gold_crown"),
          accent = BrandGold,
          isBusy = isBusy,
          onBuy = {
            confirmItem =
              Triple("gold_crown", "Gold Crown for ₹${pricing.itemCrown}", pricing.itemCrown)
          },
        )
        StoreItemRow(
          title = "Blue Tick",
          subtitle = "Verified tick next to your name",
          price = pricing.itemTick,
          owned = ownsTick,
          expiryIso = user?.purchasedItemExpiries?.get("blue_tick"),
          accent = Color(0xFF1DA1F2),
          isBusy = isBusy,
          onBuy = {
            confirmItem =
              Triple("blue_tick", "Blue Tick for ₹${pricing.itemTick}", pricing.itemTick)
          },
        )
        StoreItemRow(
          title = "Avatar Upload",
          subtitle = "Unlock custom profile picture",
          price = pricing.itemAvatar,
          owned = ownsAvatar,
          expiryIso = user?.purchasedItemExpiries?.get("avatar_upload"),
          accent = Color.White,
          isBusy = isBusy,
          onBuy = {
            confirmItem =
              Triple("avatar_upload", "Avatar Upload for ₹${pricing.itemAvatar}", pricing.itemAvatar)
          },
        )
      }

      Spacer(modifier = Modifier.height(24.dp))
      }
      FloatingToastBanner(
        toast = toast,
        modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
      )
    }
  }

  confirmItem?.let { (key, desc, price) ->
    val isVipPass = key == "vip_weekly" || key == "vip_monthly"
    val availableBalance = if (isVipPass) vipEligibleBalance else itemEligibleBalance
    val needsFunds = availableBalance < price
    AlertDialog(
      onDismissRequest = { confirmItem = null },
      title = { Text(if (needsFunds) "Insufficient Balance" else "Confirm Purchase") },
      text = {
        Text(
          if (needsFunds) {
            if (isVipPass) {
              "You need ₹$price in Deposit/Winning wallet (current: ₹$vipEligibleBalance). Bonus wallet cannot be used for VIP Passes."
            } else {
              "You need ₹$price across Bonus, Deposit, or Winning wallet (current: ₹$itemEligibleBalance)."
            }
          } else {
            if (isVipPass) {
              "Buy $desc from your Deposit/Winning wallet?"
            } else {
              "Buy $desc? (Bonus wallet will be used first, then Deposit/Winning)"
            }
          },
        )
      },
      confirmButton = {
        if (needsFunds) {
          Button(
            onClick = {
              confirmItem = null
              onDismiss()
              onOpenDeposit()
            },
          ) {
            Text("Add Cash")
          }
        } else {
          Button(
            onClick = {
              confirmItem = null
              onBuyItem(key) {}
            },
            enabled = !isBusy,
          ) {
            Text("Buy Now")
          }
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmItem = null }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun VipPassCard(
  title: String,
  price: Int,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier.clickable(onClick = onClick),
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.06f)),
    border = BorderStroke(1.dp, BrandGold),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(title, fontSize = 12.sp, color = Color(0xFFDDDDDD))
      Spacer(modifier = Modifier.height(6.dp))
      Text("₹$price", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = BrandGold)
    }
  }
}

@Composable
private fun StoreItemRow(
  title: String,
  subtitle: String,
  price: Int,
  owned: Boolean,
  expiryIso: String? = null,
  accent: Color,
  isBusy: Boolean = false,
  onBuy: () -> Unit,
) {
  val expMs = TournamentRepository.parseMillis(expiryIso)
  val expLabel =
    if (owned && expMs > 0L) "Active until ${TournamentRepository.formatDisplayDate(expMs)}"
    else subtitle

  Card(
    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.06f)),
    border =
      BorderStroke(
        1.dp,
        if (owned) SuccessGreen else Color.White.copy(alpha = 0.2f),
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
        Text(title, fontWeight = FontWeight.Bold, color = accent, fontSize = 14.sp)
        Text(
          text = expLabel,
          fontSize = 11.sp,
          color = if (owned) SuccessGreen else Color(0xFFAAAAAA),
        )
      }
      Button(
        onClick = onBuy,
        enabled = !owned && !isBusy,
        shape = RoundedCornerShape(10.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = if (owned) SuccessGreen else MaterialTheme.colorScheme.primary,
            disabledContainerColor = if (owned) SuccessGreen.copy(alpha = 0.85f) else Color.Gray,
            disabledContentColor = Color.White,
          ),
      ) {
        Text(if (owned) "Owned" else "₹$price", fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
fun AirdropDialog(
  drop: AirdropOffer,
  settings: AppSettings,
  isBusy: Boolean,
  toast: ToastBanner? = null,
  onSubmit: (AirdropOffer, String, Uri?, () -> Unit) -> Unit,
  onExpired: () -> Unit,
  onDismiss: () -> Unit,
) {
  val expiresMs = TournamentRepository.parseMillis(drop.expiresAtIso)
  var remainingMs by remember(drop.expiresAtIso) {
    mutableLongStateOf((expiresMs - System.currentTimeMillis()).coerceAtLeast(0L))
  }
  LaunchedEffect(drop.expiresAtIso) {
    while (true) {
      val diff = expiresMs - System.currentTimeMillis()
      remainingMs = diff.coerceAtLeast(0L)
      if (diff <= 0L) {
        onExpired()
        break
      }
      delay(1000L)
    }
  }

  var utr by remember { mutableStateOf("") }
  var screenshotUri by remember { mutableStateOf<Uri?>(null) }
  val photoPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) screenshotUri = uri
    }

  var clearInputOverlays by remember { mutableStateOf({}) }
  val safeDismiss = {
    clearInputOverlays()
    onDismiss()
  }

  val totalSec = remainingMs / 1000L
  val h = totalSec / 3600L
  val m = (totalSec % 3600L) / 60L
  val s = totalSec % 60L
  val timerLabel = "Expires in: ${h}h ${m}m ${s}s"

  Dialog(
    onDismissRequest = safeDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    ProvideSafeTextToolbar {
      val innerClear = rememberClearInputOverlays()
      LaunchedEffect(innerClear) { clearInputOverlays = innerClear }
      Box(modifier = Modifier.fillMaxWidth(0.9f)) {
      Card(
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(2.dp, Color(0xFFFFAA00)),
      ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .background(Brush.linearGradient(listOf(ErrorRed, DeepNavy)))
            .verticalScroll(rememberScrollState())
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.Filled.Paragliding, contentDescription = null, tint = Color(0xFFFFAA00))
          Text(
            text = "SPECIAL AIRDROP",
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFFFFAA00),
          )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = timerLabel,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold,
          color = BrandGold,
          fontSize = 15.sp,
        )
        Spacer(modifier = Modifier.height(14.dp))

        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(12.dp),
          color = Color.Black.copy(alpha = 0.3f),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(drop.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(modifier = Modifier.height(4.dp))
            Text(drop.desc, fontSize = 13.sp, color = Color(0xFFDDDDDD), textAlign = TextAlign.Center)
          }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (drop.requirePay) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = Color.White,
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                text = "Pay via UPI to Claim",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF222222),
              )
              if (settings.upiId.isNotBlank()) {
                val upiUri =
                  "upi://pay?pa=${settings.upiId}&pn=${Uri.encode(settings.appName)}&am=${drop.price}&cu=INR"
                val qrUrl =
                  "https://api.qrserver.com/v1/create-qr-code/?size=150x150&data=${Uri.encode(upiUri)}"
                Spacer(modifier = Modifier.height(8.dp))
                AppNetworkImage(
                  url = qrUrl,
                  contentDescription = "Airdrop UPI QR",
                  contentScale = ContentScale.Fit,
                  fallbackIcon = Icons.Filled.QrCode2,
                  allowTapRetry = true,
                  backgroundColor = Color.White,
                  modifier = Modifier.size(120.dp).clip(RoundedCornerShape(10.dp)),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = "UPI: ${settings.upiId}",
                  fontFamily = FontFamily.Monospace,
                  fontWeight = FontWeight.Bold,
                  fontSize = 12.sp,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
              Spacer(modifier = Modifier.height(10.dp))
              OutlinedTextField(
                value = utr,
                onValueChange = { utr = it },
                label = { Text("12-Digit UTR Number") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
              )
              Spacer(modifier = Modifier.height(8.dp))
              OutlinedButton(
                onClick = {
                  photoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                  )
                },
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(if (screenshotUri != null) "Screenshot Selected" else "Upload Screenshot")
              }
              Spacer(modifier = Modifier.height(10.dp))
              Button(
                onClick = {
                  clearInputOverlays()
                  onSubmit(drop, utr, screenshotUri, safeDismiss)
                },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text("Claim Offer", fontWeight = FontWeight.Bold)
              }
            }
          }
        } else {
          Button(
            onClick = {
              clearInputOverlays()
              onSubmit(drop, "", null, safeDismiss)
            },
            enabled = !isBusy,
            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = if (drop.type == "FreeBonus") "Claim ₹2 Bonus" else "Dismiss",
              fontWeight = FontWeight.Bold,
            )
          }
        }

        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
          onClick = safeDismiss,
          border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text("Close", color = Color.White)
        }
      }
    }
    FloatingToastBanner(
      toast = toast,
      modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
    )
      }
    }
  }
}
