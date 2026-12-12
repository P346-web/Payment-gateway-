package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.TournamentRepository
import com.example.model.BannerItem
import com.example.model.LeaderboardEntry
import com.example.model.PaymentOrder
import com.example.model.PaymentOrderStatus
import com.example.model.SocialLinks
import com.example.model.TransactionItem
import com.example.model.UserProfile
import com.example.ui.components.AppNetworkImage
import com.example.ui.components.AvatarView
import com.example.ui.components.RankTierBadge
import com.example.ui.components.VerifiedBlueTick
import com.example.ui.components.openExternalUrl
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.SuccessGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletScreen(
  user: UserProfile?,
  transactions: List<TransactionItem>,
  paymentOrders: List<PaymentOrder> = emptyList(),
  isVerifying: Boolean = false,
  isLoading: Boolean,
  isRefreshing: Boolean = false,
  onRefresh: () -> Unit = {},
  onOpenDeposit: () -> Unit,
  onOpenWithdraw: () -> Unit,
  onVerifyOrder: (String) -> Unit = {},
  onCancelOrder: (String) -> Unit = {},
  onRetryOrder: (PaymentOrder) -> Unit = {},
) {
  val wallets = user?.wallets
  var selectedFilter by remember { mutableStateOf("All") }
  val filters = listOf("All", "Success", "Pending", "Cancelled", "Failed")
  val filteredTxns =
    remember(transactions, selectedFilter) {
      when (selectedFilter) {
        "Success" -> transactions.filter { it.status == "Success" || it.status == "Approved" }
        "Pending" ->
          transactions.filter {
            it.status == "Pending" || it.status == "Verifying" || it.status == "Created"
          }
        "Cancelled" -> transactions.filter { it.status == "Cancelled" }
        "Failed" -> transactions.filter { it.status == "Failed" || it.status == "Rejected" }
        else -> transactions
      }
    }
  val manageableOrders =
    remember(paymentOrders) {
      paymentOrders.take(5)
    }

  PullToRefreshBox(
    isRefreshing = isRefreshing,
    onRefresh = onRefresh,
    modifier = Modifier.fillMaxSize(),
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(bottom = 110.dp, top = 12.dp),
    ) {
      item {
        Card(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
          elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        ) {
          Column(modifier = Modifier.padding(18.dp)) {
            WalletBalanceRow(
              icon = Icons.Filled.MonetizationOn,
              iconTint = SuccessGreen,
              label = "Winning Balance",
              amount = wallets?.winning ?: 0.0,
              amountColor = SuccessGreen,
            )
            HorizontalDivider(
              modifier = Modifier.padding(vertical = 12.dp),
              color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            )
            WalletBalanceRow(
              icon = Icons.Filled.Savings,
              iconTint = MaterialTheme.colorScheme.onSurface,
              label = "Deposit Balance",
              amount = wallets?.deposit ?: 0.0,
              amountColor = MaterialTheme.colorScheme.onSurface,
            )
            HorizontalDivider(
              modifier = Modifier.padding(vertical = 12.dp),
              color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            )
            WalletBalanceRow(
              icon = Icons.Filled.CardGiftcard,
              iconTint = MaterialTheme.colorScheme.primary,
              label = "Bonus Balance",
              amount = wallets?.bonus ?: 0.0,
              amountColor = MaterialTheme.colorScheme.primary,
            )
          }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Button(
            onClick = onOpenDeposit,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = Color.White),
            modifier = Modifier.weight(1f).height(50.dp).testTag("add_cash_button"),
          ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Add Cash", fontWeight = FontWeight.Bold)
          }
          OutlinedButton(
            onClick = onOpenWithdraw,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.weight(1f).height(50.dp).testTag("withdraw_button"),
          ) {
            Icon(
              Icons.Filled.AccountBalance,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onBackground,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              "Withdraw",
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onBackground,
            )
          }
        }

        if (manageableOrders.isNotEmpty()) {
          Spacer(modifier = Modifier.height(14.dp))
          SectionHeader(icon = Icons.Filled.AccountBalance, title = "Payment Orders & Cancel Management")
        }
      }

      if (manageableOrders.isNotEmpty()) {
        items(manageableOrders, key = { "ord_mgr_${it.orderId}" }) { ord ->
          PaymentOrderManagementCard(
            order = ord,
            isVerifying = isVerifying,
            onVerify = { onVerifyOrder(ord.orderId) },
            onCancel = { onCancelOrder(ord.orderId) },
            onRetry = { onRetryOrder(ord) },
          )
        }
      }

      item {
        Spacer(modifier = Modifier.height(10.dp))
        SectionHeader(icon = Icons.Filled.History, title = "Transaction History")
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .horizontalScroll(rememberScrollState())
              .padding(horizontal = 16.dp, vertical = 4.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          filters.forEach { label ->
            FilterChip(
              selected = selectedFilter == label,
              onClick = { selectedFilter = label },
              label = { Text(label, fontSize = 12.sp) },
              modifier = Modifier.testTag("wallet_tx_filter_${label.lowercase()}"),
            )
          }
        }
      }

      if (isLoading && filteredTxns.isEmpty()) {
        item {
          Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(modifier = Modifier.size(28.dp))
          }
        }
      } else if (filteredTxns.isEmpty()) {
        item {
          Text(
            text = "No transactions found.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(24.dp),
          )
        }
      } else {
        items(filteredTxns, key = { it.id }) { tx ->
          TransactionRowCard(tx)
        }
      }
    }
  }
}

@Composable
private fun PaymentOrderManagementCard(
  order: PaymentOrder,
  isVerifying: Boolean,
  onVerify: () -> Unit,
  onCancel: () -> Unit,
  onRetry: () -> Unit,
) {
  val statusColor =
    when (order.status) {
      PaymentOrderStatus.SUCCESS -> SuccessGreen
      PaymentOrderStatus.CREATED, PaymentOrderStatus.VERIFYING -> Color(0xFFFFAA00)
      PaymentOrderStatus.CANCELLED -> Color(0xFF78909C)
      PaymentOrderStatus.FAILED, PaymentOrderStatus.EXPIRED -> ErrorRed
    }
  val dateStr = TournamentRepository.formatDisplayDate(order.createdAtMillis)
  val reasonText =
    when (order.status) {
      PaymentOrderStatus.CANCELLED -> order.cancelReason
      PaymentOrderStatus.FAILED, PaymentOrderStatus.EXPIRED -> order.failureReason
      PaymentOrderStatus.SUCCESS -> if (order.utr.isNotBlank()) "UTR: ${order.utr}" else ""
      else -> "Awaiting auto-verification"
    }

  Card(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "₹${order.amount} • ${order.provider}",
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "${order.orderId}${if (dateStr.isNotBlank()) " • $dateStr" else ""}",
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = statusColor.copy(alpha = 0.14f),
        ) {
          Text(
            text = order.status.label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = statusColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }
      if (reasonText.isNotBlank()) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = reasonText,
          fontSize = 11.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (!order.status.isTerminal) {
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = onCancel,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRed),
            border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(1f).height(48.dp).testTag("order_cancel_${order.orderId}"),
          ) {
            Text("Cancel", fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }
          Button(
            onClick = onVerify,
            enabled = !isVerifying,
            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(1f).height(48.dp).testTag("order_verify_${order.orderId}"),
          ) {
            Text("Verify", fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }
        }
      } else if (order.status == PaymentOrderStatus.CANCELLED ||
        order.status == PaymentOrderStatus.FAILED ||
        order.status == PaymentOrderStatus.EXPIRED
      ) {
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
          onClick = onRetry,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("order_retry_${order.orderId}"),
        ) {
          Text("Retry Payment ₹${order.amount}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

@Composable
private fun WalletBalanceRow(
  icon: ImageVector,
  iconTint: Color,
  label: String,
  amount: Double,
  amountColor: Color,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
      Text(text = label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Text(
      text = "₹${amount.toInt()}",
      fontSize = 17.sp,
      fontWeight = FontWeight.ExtraBold,
      color = amountColor,
    )
  }
}

@Composable
private fun TransactionRowCard(tx: TransactionItem) {
  val statusColor =
    when (tx.status) {
      "Approved", "Success" -> SuccessGreen
      "Pending", "Verifying", "Created" -> Color(0xFFFFAA00)
      "Cancelled" -> Color(0xFF78909C)
      else -> ErrorRed
    }
  val sign =
    when {
      tx.isCredit -> "+"
      tx.isDebit -> "-"
      else -> ""
    }
  val amtColor =
    when {
      tx.isCredit -> SuccessGreen
      tx.isDebit -> ErrorRed
      else -> MaterialTheme.colorScheme.onSurface
    }
  val dateStr = TournamentRepository.formatDisplayDate(tx.timestampMillis)

  Card(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = tx.type,
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        if (tx.desc.isNotBlank()) {
          Text(
            text = tx.desc,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (dateStr.isNotBlank()) {
          Text(
            text = dateStr,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Spacer(modifier = Modifier.width(10.dp))
      Column(horizontalAlignment = Alignment.End) {
        Text(
          text = "${sign}₹${tx.amount.toInt()}",
          fontSize = 14.sp,
          fontWeight = FontWeight.Bold,
          color = amtColor,
        )
        Text(
          text = tx.status.ifBlank { "Success" },
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          color = statusColor,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeaderboardScreen(
  entries: List<LeaderboardEntry>,
  isLoading: Boolean,
  isRefreshing: Boolean = false,
  onRefresh: () -> Unit = {},
) {
  PullToRefreshBox(
    isRefreshing = isRefreshing,
    onRefresh = onRefresh,
    modifier = Modifier.fillMaxSize(),
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(bottom = 110.dp, top = 8.dp),
    ) {
    item {
      SectionHeader(icon = Icons.Filled.EmojiEvents, title = "Top Players")
    }

    if (isLoading && entries.isEmpty()) {
      item {
        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(modifier = Modifier.size(28.dp))
        }
      }
    } else if (entries.isEmpty()) {
      item {
        Text(
          text = "No leaderboard data available.",
          fontSize = 13.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().padding(24.dp),
        )
      }
    } else {
      item {
        Card(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        ) {
          Column {
            entries.forEachIndexed { index, entry ->
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(
                  modifier = Modifier.weight(1f),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Text(
                    text = "${entry.rankPosition}",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                    color =
                      when (entry.rankPosition) {
                        1 -> Color(0xFFFFB300)
                        2 -> Color(0xFF90A4AE)
                        3 -> Color(0xFFCD7F32)
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                      },
                    modifier = Modifier.width(22.dp),
                    textAlign = TextAlign.Center,
                  )
                  AvatarView(
                    avatar = entry.avatar,
                    size = 38.dp,
                    showGoldBorder = entry.isVip || entry.hasCrown,
                    showCrownBadge = entry.isVip || entry.hasCrown,
                  )
                  Column {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                      Text(
                        text = entry.ffName,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                      )
                      if (entry.hasTick || entry.isVip) {
                        VerifiedBlueTick(size = 14.dp)
                      }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      RankTierBadge(monthlyWinnings = entry.currentMonthWinnings)
                      Text(
                        text = "Lv.${entry.level}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                }
                Text(
                  text = "₹${entry.winnings.toInt()}",
                  fontSize = 16.sp,
                  fontWeight = FontWeight.Black,
                  color = Color(0xFFE69500),
                )
              }
              if (index < entries.lastIndex) {
                HorizontalDivider(
                  color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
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

@Composable
fun HelpScreen(
  socials: SocialLinks,
  banners: List<BannerItem>,
) {
  val context = LocalContext.current
  val socialButtons =
    buildList {
      if (socials.whatsapp.isNotBlank()) add(Triple("WhatsApp", Color(0xFF25D366), Icons.Filled.Chat) to socials.whatsapp)
      if (socials.instagram.isNotBlank()) add(Triple("Instagram", Color(0xFFE1306C), Icons.Filled.PhotoCamera) to socials.instagram)
      if (socials.discord.isNotBlank()) add(Triple("Discord", Color(0xFF5865F2), Icons.Filled.Forum) to socials.discord)
      if (socials.telegram.isNotBlank()) add(Triple("Telegram", Color(0xFF0088CC), Icons.Filled.Send) to socials.telegram)
      if (socials.youtube.isNotBlank()) add(Triple("YouTube", Color(0xFFFF0000), Icons.Filled.PlayArrow) to socials.youtube)
    }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = 110.dp, top = 8.dp),
  ) {
    item {
      SectionHeader(icon = Icons.Filled.HeadsetMic, title = "Connect With Us")
      Text(
        text = "Follow our official social media handles for support and updates.",
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
      )
      Spacer(modifier = Modifier.height(10.dp))
      if (socialButtons.isEmpty()) {
        Text(
          text = "No social links configured yet.",
          fontSize = 12.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().padding(12.dp),
        )
      } else {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
        ) {
          socialButtons.forEach { (meta, url) ->
            val (label, bgColor, icon) = meta
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Surface(
                modifier =
                  Modifier.size(48.dp)
                    .clip(CircleShape)
                    .clickable { openExternalUrl(context, url) },
                shape = CircleShape,
                color = bgColor,
                shadowElevation = 4.dp,
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(imageVector = icon, contentDescription = label, tint = Color.White)
                }
              }
              Spacer(modifier = Modifier.height(4.dp))
              Text(text = label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))
      SectionHeader(icon = Icons.Filled.Campaign, title = "Special Promotions")
    }

    if (banners.isEmpty()) {
      item {
        Text(
          text = "No promotions available",
          fontSize = 12.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
      }
    } else {
      items(banners, key = { "help_${it.id}" }) { banner ->
        Card(
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 7.dp)
              .aspectRatio(16f / 9f)
              .clickable(enabled = banner.link.isNotBlank()) {
                openExternalUrl(context, banner.link)
              },
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        ) {
          AppNetworkImage(
            url = banner.url,
            contentDescription = "Promotion Banner",
            contentScale = ContentScale.Crop,
            allowTapRetry = banner.link.isBlank(),
            modifier = Modifier.fillMaxSize(),
          )
        }
      }
    }
  }
}
