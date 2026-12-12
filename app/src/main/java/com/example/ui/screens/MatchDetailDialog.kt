package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.window.DialogProperties
import com.example.data.TournamentRepository
import com.example.model.ChatMessage
import com.example.model.Tournament
import com.example.model.UserProfile
import com.example.ui.components.AppNetworkImage
import com.example.ui.components.AvatarView
import com.example.ui.components.FloatingToastBanner
import com.example.ui.components.LiveCountdownLabel
import com.example.ui.components.ProvideSafeTextToolbar
import com.example.ui.components.VerifiedBlueTick
import com.example.ui.components.copyTextToClipboard
import com.example.ui.components.rememberClearInputOverlays
import com.example.ui.theme.BrandGold
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.ToastBanner

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MatchDetailDialog(
  tournament: Tournament,
  user: UserProfile?,
  isBusy: Boolean,
  toast: ToastBanner? = null,
  chatMessages: List<ChatMessage>,
  onStartChat: (String) -> Unit,
  onStopChat: () -> Unit,
  onSendChat: (String, String, () -> Unit) -> Unit,
  onJoinMatch: (Tournament, List<Int>, Map<Int, Pair<String, String>>, () -> Unit) -> Unit,
  onShowToast: (String, Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  var clearInputOverlays by remember { mutableStateOf({}) }
  val safeDismiss = {
    clearInputOverlays()
    onDismiss()
  }

  val currentUid = user?.uid.orEmpty()
  val isJoined = tournament.joinedUsers.any { it.userDocId == currentUid }
  val mySlotsStr =
    tournament.joinedUsers.filter { it.userDocId == currentUid }.joinToString(", ") { "${it.slot}" }
  val spotsLeft = (tournament.max - tournament.joinedUsers.size).coerceAtLeast(0)
  val isVip = TournamentRepository.isVipActive(user)
  val hasAccess = !tournament.isVipOnly || isVip
  val showChatTab = isJoined || (tournament.status == "Upcoming" && spotsLeft > 0 && hasAccess)

  var activeTab by remember { mutableIntStateOf(0) } // 0=Details, 1=Players, 2=Rules, 3=Chat
  val selectedSlots = remember(tournament.id) { mutableStateListOf<Int>() }
  val slotNames = remember(tournament.id) { mutableStateMapOf<Int, String>() }
  val slotUids = remember(tournament.id) { mutableStateMapOf<Int, String>() }
  var chatInput by remember { mutableStateOf("") }

  DisposableEffect(activeTab, tournament.id) {
    if (activeTab == 3 && isJoined) {
      onStartChat(tournament.id)
    }
    onDispose {
      if (activeTab == 3) onStopChat()
    }
  }

  Dialog(
    onDismissRequest = safeDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    ProvideSafeTextToolbar {
      val innerClear = rememberClearInputOverlays()
      LaunchedEffect(innerClear) { clearInputOverlays = innerClear }
      Box(modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.88f).imePadding()) {
      Card(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.background),
      ) {
      Column(modifier = Modifier.fillMaxSize()) {
        // 16:9 Banner header
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .aspectRatio(16f / 9f)
              .background(Color(0xFFE0E0E0)),
        ) {
          if (tournament.banner.isNotBlank()) {
            AppNetworkImage(
              url = tournament.banner,
              contentDescription = tournament.name,
              contentScale = ContentScale.Crop,
              fallbackIcon = Icons.Filled.SportsEsports,
              allowTapRetry = true,
              modifier = Modifier.fillMaxSize(),
            )
          }
          IconButton(
            onClick = safeDismiss,
            modifier =
              Modifier.align(Alignment.TopEnd)
                .padding(8.dp)
                .size(34.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f))
                .testTag("match_modal_close"),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = "Close",
              tint = Color.White,
              modifier = Modifier.size(18.dp),
            )
          }
        }

        // Tabs row
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .background(MaterialTheme.colorScheme.surface)
              .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        ) {
          val tabs =
            buildList {
              add(0 to "Details")
              add(1 to "Players")
              add(2 to "Rules")
              if (showChatTab) add(3 to "Chat")
            }
          tabs.forEach { (idx, label) ->
            val selected = activeTab == idx
            Box(
              modifier =
                Modifier.weight(1f)
                  .background(
                    if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                  )
                  .clickable {
                    clearInputOverlays()
                    if (idx == 3 && !isJoined) {
                      onShowToast("Only players who joined can access Chat!", true)
                    } else {
                      activeTab = idx
                    }
                  }
                  .padding(vertical = 12.dp),
              contentAlignment = Alignment.Center,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text(
                  text = label,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.SemiBold,
                  color =
                    if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (idx == 3 && !isJoined) {
                  Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = if (selected) Color.White else ErrorRed,
                    modifier = Modifier.size(11.dp),
                  )
                }
              }
            }
          }
        }

        // Tab content
        when (activeTab) {
          0 -> {
            Column(
              modifier =
                Modifier.weight(1f)
                  .verticalScroll(rememberScrollState())
                  .padding(18.dp),
            ) {
              val serialStr = tournament.serial?.let { " [#$it]" }.orEmpty()
              Text(
                text = tournament.name + serialStr,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
              )
              Spacer(modifier = Modifier.height(4.dp))
              val timeMs = TournamentRepository.parseMillis(tournament.timeRaw)
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text =
                    if (timeMs > 0L) TournamentRepository.formatDisplayDate(timeMs)
                    else tournament.timeRaw,
                  fontSize = 12.sp,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (tournament.status == "Upcoming" && timeMs > 0L) {
                  LiveCountdownLabel(targetTimeMillis = timeMs)
                }
              }

              Spacer(modifier = Modifier.height(14.dp))

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                InfoMetricBox("Entry Fee", "₹${tournament.fee}", Modifier.weight(1f))
                InfoMetricBox("Prize Pool", "₹${tournament.pool}", Modifier.weight(1f), Color(0xFFE69500))
              }
              Spacer(modifier = Modifier.height(8.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                InfoMetricBox("Per Kill", "₹${tournament.perKill}", Modifier.weight(1f), SuccessGreen)
                InfoMetricBox("Map & Type", "${tournament.map} | ${tournament.type}", Modifier.weight(1f))
              }

              Spacer(modifier = Modifier.height(16.dp))

              if (tournament.status == "Upcoming" && !isJoined) {
                if (!hasAccess) {
                  StatusNoticeBox(
                    title = "VIP ONLY MATCH",
                    subtitle = "Upgrade to VIP in the Store to join this tournament.",
                    accent = BrandGold,
                  )
                } else if (spotsLeft <= 0) {
                  StatusNoticeBox(
                    title = "MATCH IS FULL",
                    subtitle = "All slots have been booked.",
                    accent = ErrorRed,
                  )
                } else {
                  Text(
                    text = "Select Slots",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                  )
                  Spacer(modifier = Modifier.height(8.dp))

                  val takenSet = tournament.joinedUsers.map { it.slot }.toSet()
                  FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    for (slot in 1..tournament.max) {
                      val isTaken = slot in takenSet
                      val isSelected = slot in selectedSlots
                      val bg =
                        when {
                          isTaken -> ErrorRed.copy(alpha = 0.12f)
                          isSelected -> MaterialTheme.colorScheme.primary
                          else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                        }
                      val fg =
                        when {
                          isTaken -> ErrorRed
                          isSelected -> Color.White
                          else -> MaterialTheme.colorScheme.onSurface
                        }
                      Box(
                        modifier =
                          Modifier.size(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(bg)
                            .border(
                              1.dp,
                              if (isSelected) MaterialTheme.colorScheme.primary
                              else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                              RoundedCornerShape(8.dp),
                            )
                            .clickable(enabled = !isTaken) {
                              if (isSelected) {
                                clearInputOverlays()
                                selectedSlots.remove(slot)
                              } else {
                                selectedSlots.add(slot)
                              }
                            },
                        contentAlignment = Alignment.Center,
                      ) {
                        Text(
                          text = "$slot",
                          fontSize = 12.sp,
                          fontWeight = FontWeight.Bold,
                          color = fg,
                        )
                      }
                    }
                  }

                  if (selectedSlots.isNotEmpty()) {
                    val totalFee = tournament.fee * selectedSlots.size
                    val maxBonus = (totalFee * 0.40).toInt()
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                      text = "Enter Details for Selected Slots",
                      fontSize = 12.sp,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    selectedSlots.sorted().forEach { slot ->
                      Card(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                      ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                          Text(
                            text = "Slot $slot Player Details",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = SuccessGreen,
                          )
                          Spacer(modifier = Modifier.height(6.dp))
                          OutlinedTextField(
                            value = slotNames[slot] ?: "",
                            onValueChange = { slotNames[slot] = it },
                            placeholder = { Text("Exact Free Fire Name (Slot $slot)", fontSize = 12.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                          )
                          Spacer(modifier = Modifier.height(6.dp))
                          OutlinedTextField(
                            value = slotUids[slot] ?: "",
                            onValueChange = { slotUids[slot] = it },
                            placeholder = { Text("Free Fire UID (Slot $slot)", fontSize = 12.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                          )
                        }
                      }
                    }

                    Text(
                      text = "(Max 40% i.e., ₹$maxBonus can be used from Bonus Wallet)",
                      fontSize = 10.sp,
                      color = Color(0xFFE69500),
                      textAlign = TextAlign.Center,
                      modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    )
                  }

                  Spacer(modifier = Modifier.height(10.dp))
                  val totalFee = tournament.fee * selectedSlots.size
                  Button(
                    onClick = {
                      clearInputOverlays()
                      val inputs =
                        selectedSlots.associateWith { s ->
                          (slotNames[s] ?: "") to (slotUids[s] ?: "")
                        }
                      onJoinMatch(tournament, selectedSlots.toList(), inputs, safeDismiss)
                    },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("confirm_join_button"),
                  ) {
                    if (isBusy) {
                      CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                      )
                    } else {
                      Text(
                        text = "Confirm Join (₹$totalFee)",
                        fontWeight = FontWeight.Bold,
                      )
                    }
                  }
                }
              } else if (tournament.status == "Results") {
                StatusNoticeBox(
                  title = "Match Finished!",
                  subtitle = "Check your Winning Wallet for prizes.",
                  accent = SuccessGreen,
                )
              } else if (isJoined) {
                Surface(
                  modifier = Modifier.fillMaxWidth(),
                  shape = RoundedCornerShape(12.dp),
                  color = SuccessGreen.copy(alpha = 0.1f),
                  border = BorderStroke(1.dp, SuccessGreen),
                ) {
                  Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                  ) {
                    Text(
                      text = "ROOM ID & PASSWORD",
                      fontSize = 11.sp,
                      fontWeight = FontWeight.Bold,
                      color = SuccessGreen,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (tournament.publishRoom && tournament.roomId.isNotBlank()) {
                      Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                      ) {
                        Text(
                          text = "ID: ${tournament.roomId}",
                          fontSize = 18.sp,
                          fontFamily = FontFamily.Monospace,
                          fontWeight = FontWeight.Bold,
                        )
                        IconButton(
                          onClick = {
                            copyTextToClipboard(context, "Room ID", tournament.roomId)
                            onShowToast("Copied!", false)
                          },
                        ) {
                          Icon(Icons.Filled.ContentCopy, contentDescription = "Copy Room ID")
                        }
                      }
                      Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                      ) {
                        Text(
                          text = "Pass: ${tournament.roomPass}",
                          fontSize = 14.sp,
                          fontFamily = FontFamily.Monospace,
                          color = Color(0xFFE69500),
                          fontWeight = FontWeight.Bold,
                        )
                        IconButton(
                          onClick = {
                            copyTextToClipboard(context, "Room Pass", tournament.roomPass)
                            onShowToast("Copied!", false)
                          },
                        ) {
                          Icon(Icons.Filled.ContentCopy, contentDescription = "Copy Password")
                        }
                      }
                    } else {
                      Text(
                        text = "You joined Slot(s) #$mySlotsStr",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                      )
                      Spacer(modifier = Modifier.height(4.dp))
                      Text(
                        text = "ID & Pass will be updated here.",
                        fontSize = 12.sp,
                        color = Color(0xFFE69500),
                      )
                    }
                  }
                }
              }
            }
          }

          1 -> {
            // Players Tab
            if (tournament.joinedUsers.isEmpty()) {
              Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                  text = "No players joined yet.",
                  fontSize = 13.sp,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            } else {
              LazyColumn(
                modifier = Modifier.weight(1f).background(MaterialTheme.colorScheme.surface),
                contentPadding = PaddingValues(12.dp),
              ) {
                items(tournament.joinedUsers) { player ->
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Box(
                      modifier =
                        Modifier.size(26.dp)
                          .clip(CircleShape)
                          .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                      contentAlignment = Alignment.Center,
                    ) {
                      Text(
                        text = "${player.slot}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                      )
                    }
                    AvatarView(avatar = player.avatar, size = 32.dp)
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                      Text(
                        text = player.ffName,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                      )
                      if (player.vip || player.crown) {
                        Icon(
                          imageVector = Icons.Filled.WorkspacePremium,
                          contentDescription = null,
                          tint = BrandGold,
                          modifier = Modifier.size(14.dp),
                        )
                      }
                      if (player.tick) {
                        VerifiedBlueTick(size = 13.dp)
                      }
                      Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                      ) {
                        Text(
                          text = "Lv.${player.level} | ${player.rank}",
                          fontSize = 9.sp,
                          modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        )
                      }
                    }
                  }
                  HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                  )
                }
              }
            }
          }

          2 -> {
            // Rules Tab
            Column(
              modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(18.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Description,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                  text = "Match Rules",
                  fontSize = 16.sp,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
              Spacer(modifier = Modifier.height(12.dp))
              Text(
                text = tournament.rules.ifBlank { "No specific rules provided by Admin." },
                fontSize = 13.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          3 -> {
            // Match Chat Tab
            val listState = rememberLazyListState()
            LaunchedEffect(chatMessages.size) {
              if (chatMessages.isNotEmpty()) {
                listState.animateScrollToItem(chatMessages.lastIndex)
              }
            }
            Column(modifier = Modifier.weight(1f)) {
              LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                if (chatMessages.isEmpty()) {
                  item {
                    Text(
                      text = "Welcome to match chat! Say Hi.",
                      fontSize = 12.sp,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      textAlign = TextAlign.Center,
                      modifier = Modifier.fillMaxWidth().padding(20.dp),
                    )
                  }
                } else {
                  items(chatMessages, key = { it.id }) { msg ->
                    ChatMessageBubble(message = msg, currentUid = currentUid)
                  }
                }
              }
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedTextField(
                  value = chatInput,
                  onValueChange = { chatInput = it },
                  placeholder = { Text("Type a message...", fontSize = 13.sp) },
                  singleLine = true,
                  shape = RoundedCornerShape(22.dp),
                  modifier = Modifier.weight(1f),
                )
                IconButton(
                  onClick = {
                    clearInputOverlays()
                    onSendChat(tournament.id, chatInput) { chatInput = "" }
                  },
                  modifier =
                    Modifier.size(48.dp)
                      .clip(CircleShape)
                      .background(MaterialTheme.colorScheme.primary),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send",
                    tint = Color.White,
                  )
                }
              }
            }
          }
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

@Composable
private fun InfoMetricBox(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
  valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(10.dp))
        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.03f))
        .border(
          1.dp,
          MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
          RoundedCornerShape(10.dp),
        )
        .padding(10.dp),
  ) {
    Text(text = label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(modifier = Modifier.height(2.dp))
    Text(text = value, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = valueColor)
  }
}

@Composable
private fun StatusNoticeBox(title: String, subtitle: String, accent: Color) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(12.dp),
    color = accent.copy(alpha = 0.1f),
    border = BorderStroke(1.dp, accent),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(text = title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = accent)
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = subtitle,
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
fun ChatMessageBubble(message: ChatMessage, currentUid: String) {
  val isMine = message.senderType == "user" && message.uid == currentUid
  Column(
    modifier = Modifier.fillMaxWidth(),
    horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
  ) {
    Surface(
      shape =
        RoundedCornerShape(
          topStart = 14.dp,
          topEnd = 14.dp,
          bottomStart = if (isMine) 14.dp else 4.dp,
          bottomEnd = if (isMine) 4.dp else 14.dp,
        ),
      color =
        if (isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
      border =
        if (isMine) null
        else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
      Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        if (!isMine) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            val prefix =
              when (message.senderType) {
                "admin" -> "🌐 "
                "staff" -> "🎧 "
                else -> ""
              }
            if (prefix.isBlank()) {
              AvatarView(avatar = message.avatar, size = 18.dp)
            }
            Text(
              text =
                if (message.senderType == "admin") "🌐 ADMIN"
                else "$prefix${message.senderName}",
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold,
              color = Color(0xFFE69500),
            )
            if (message.isVip || message.hasCrown) {
              Icon(
                imageVector = Icons.Filled.WorkspacePremium,
                contentDescription = null,
                tint = BrandGold,
                modifier = Modifier.size(12.dp),
              )
            }
            if (message.hasTick || message.isVip) {
              VerifiedBlueTick(size = 11.dp)
            }
            if (message.level > 0) {
              Surface(
                shape = RoundedCornerShape(4.dp),
                color = Color(0xFF222222),
              ) {
                Text(
                  text = "Lv.${message.level} | ${message.rank}",
                  fontSize = 8.sp,
                  color = Color.White,
                  modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                )
              }
            }
          }
          Spacer(modifier = Modifier.height(3.dp))
        }
        Text(
          text = message.text,
          fontSize = 13.sp,
          color = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface,
        )
      }
    }
  }
}
