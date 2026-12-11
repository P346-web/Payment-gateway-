package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.TournamentRepository
import com.example.model.AppSettings
import com.example.model.AppStatusConfig
import com.example.model.ChatMessage
import com.example.model.NotificationItem
import com.example.model.ReferralItem
import com.example.model.Tournament
import com.example.model.UserProfile
import com.example.ui.components.FloatingToastBanner
import com.example.ui.components.copyTextToClipboard
import com.example.ui.components.openExternalUrl
import com.example.ui.components.openWhatsAppSupport
import com.example.ui.components.shareAppText
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.ToastBanner
import java.util.Calendar
import kotlinx.coroutines.delay

private val EMOJI_LIST =
  listOf(
    "👦", "👧", "👨", "👩", "🧔", "👱‍♂️", "🧑‍🦰", "👮‍♂️", "🕵️‍♂️", "💂‍♂️", "👷‍♂️", "🤴",
    "🧛‍♂️", "🧟‍♂️", "🦸‍♂️", "🦹‍♂️", "🧙‍♂️", "🧚‍♂️", "👼", "👽", "🤖", "🤡", "👹", "👺",
    "👻", "💀", "☠️", "🐵", "🦍", "🐶", "🐺", "🦊", "🦁", "🐯", "🐴",
  )

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AvatarPickerBottomSheet(
  user: UserProfile?,
  isBusy: Boolean,
  toast: ToastBanner? = null,
  onSelectEmoji: (String, () -> Unit) -> Unit,
  onUploadPhoto: (Uri, () -> Unit) -> Unit,
  onLockedUploadClick: () -> Unit,
  onDismiss: () -> Unit,
) {
  val hasAccess =
    TournamentRepository.isVipActive(user) || TournamentRepository.ownsItem(user, "avatar_upload")
  var pickedUri by remember { mutableStateOf<Uri?>(null) }
  val photoPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) pickedUri = uri
    }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
  ) {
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
        Text("Choose Avatar", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") }
      }
      Text(
        "Select an emoji (Free for all)",
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(10.dp))

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        EMOJI_LIST.forEach { emoji ->
          Box(
            modifier =
              Modifier.size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f))
                .border(
                  1.dp,
                  MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                  RoundedCornerShape(10.dp),
                )
                .clickable { onSelectEmoji(emoji, onDismiss) },
            contentAlignment = Alignment.Center,
          ) {
            Text(text = emoji, fontSize = 24.sp)
          }
        }
      }

      HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          text = "Upload Custom Photo ",
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = "(VIP/Store)",
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary,
        )
      }
      Spacer(modifier = Modifier.height(8.dp))

      if (hasAccess) {
        OutlinedButton(
          onClick = {
            photoPicker.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
          },
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
          Text(if (pickedUri != null) "Photo Selected" else "Choose Photo from Gallery")
        }
        Spacer(modifier = Modifier.height(10.dp))
        Button(
          onClick = { pickedUri?.let { onUploadPhoto(it, onDismiss) } },
          enabled = pickedUri != null && !isBusy,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().height(50.dp),
        ) {
          if (isBusy) {
            CircularProgressIndicator(
              color = Color.White,
              strokeWidth = 2.dp,
              modifier = Modifier.size(20.dp),
            )
          } else {
            Icon(Icons.Filled.CloudUpload, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Upload", fontWeight = FontWeight.Bold)
          }
        }
      } else {
        Button(
          onClick = {
            onDismiss()
            onLockedUploadClick()
          },
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().height(50.dp),
        ) {
          Text("Unlock Avatar Upload in VIP Store", fontWeight = FontWeight.Bold)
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

@Composable
fun ChatModalDialog(
  title: String,
  isVipSupport: Boolean,
  emptyMessage: String,
  placeholder: String,
  messages: List<ChatMessage>,
  currentUid: String,
  toast: ToastBanner? = null,
  onStartPolling: () -> Unit,
  onStopPolling: () -> Unit,
  onSendMessage: (String, () -> Unit) -> Unit,
  onDismiss: () -> Unit,
) {
  var input by remember { mutableStateOf("") }
  val listState = rememberLazyListState()
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val textToolbar = LocalTextToolbar.current
  val safeDismiss = {
    if (textToolbar.status == TextToolbarStatus.Shown) textToolbar.hide()
    focusManager.clearFocus(force = true)
    keyboardController?.hide()
    onDismiss()
  }

  DisposableEffect(Unit) {
    onStartPolling()
    onDispose { onStopPolling() }
  }

  LaunchedEffect(messages.size) {
    if (messages.isNotEmpty()) {
      listState.animateScrollToItem(messages.lastIndex)
    }
  }

  Dialog(
    onDismissRequest = safeDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Box(modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.85f).imePadding()) {
      Card(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.background),
      ) {
        Column(modifier = Modifier.fillMaxSize()) {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .background(MaterialTheme.colorScheme.surface)
              .padding(horizontal = 16.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = if (isVipSupport) Icons.Filled.HeadsetMic else Icons.Filled.Public,
              contentDescription = null,
              tint = if (isVipSupport) Color(0xFF00BFFF) else MaterialTheme.colorScheme.primary,
            )
            Text(
              text = title,
              fontSize = 17.sp,
              fontWeight = FontWeight.Bold,
              color = if (isVipSupport) Color(0xFF00BFFF) else MaterialTheme.colorScheme.primary,
            )
          }
          IconButton(onClick = safeDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

        LazyColumn(
          state = listState,
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentPadding = PaddingValues(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (messages.isEmpty()) {
            item {
              Text(
                text = emptyMessage,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(24.dp),
              )
            }
          } else {
            items(messages, key = { it.id }) { msg ->
              ChatMessageBubble(message = msg, currentUid = currentUid)
            }
          }
        }

        Row(
          modifier =
            Modifier.fillMaxWidth()
              .background(MaterialTheme.colorScheme.surface)
              .padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            placeholder = { Text(placeholder, fontSize = 13.sp) },
            singleLine = true,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.weight(1f),
          )
          IconButton(
            onClick = {
              if (textToolbar.status == TextToolbarStatus.Shown) textToolbar.hide()
              onSendMessage(input) { input = "" }
            },
            modifier =
              Modifier.size(48.dp)
                .clip(CircleShape)
                .background(
                  if (isVipSupport) Color(0xFF00BFFF) else MaterialTheme.colorScheme.primary,
                ),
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
      FloatingToastBanner(
        toast = toast,
        modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsBottomSheet(
  notifications: List<NotificationItem>,
  toast: ToastBanner? = null,
  onShowToast: (String, Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
  ) {
    Box(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.75f)) {
      Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
      ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Notifications", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") }
      }
      Spacer(modifier = Modifier.height(8.dp))

      if (notifications.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text(
            "No new notifications.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(bottom = 24.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(notifications, key = { it.id }) { notif ->
            Card(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
            ) {
              Column(modifier = Modifier.padding(14.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = notif.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                  )
                  Text(
                    text = TournamentRepository.formatDisplayDate(notif.timestampMillis),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = notif.body,
                  fontSize = 12.sp,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (notif.isManual && notif.category == "Redeem" && !notif.code.isNullOrBlank()) {
                  Spacer(modifier = Modifier.height(8.dp))
                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SuccessGreen.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, SuccessGreen),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Text(
                        text = notif.code,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFE69500),
                      )
                      Button(
                        onClick = {
                          copyTextToClipboard(context, "Promo Code", notif.code)
                          onShowToast("Copied!", false)
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                      ) {
                        Text("Copy", fontSize = 11.sp)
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
      FloatingToastBanner(
        toast = toast,
        modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReferEarnBottomSheet(
  user: UserProfile?,
  settings: AppSettings,
  referrals: List<ReferralItem>,
  toast: ToastBanner? = null,
  onShowToast: (String, Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val refCode = user?.myReferralCode?.ifBlank { "N/A" } ?: "N/A"
  val downloadLink = context.getString(R.string.app_download_share_link)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
  ) {
    Box(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.8f)) {
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
      ) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Refer & Earn", fontSize = 18.sp, fontWeight = FontWeight.Bold)
          IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") }
        }
        Spacer(modifier = Modifier.height(10.dp))

        Card(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Icon(
              imageVector = Icons.Filled.CardGiftcard,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(48.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = "Share your code and earn bonus!",
              fontSize = 14.sp,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = "(Bonus unlocks when your friend plays their 1st Match)",
              fontSize = 11.sp,
              color = Color(0xFFE69500),
              textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(14.dp))
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f),
              border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
            ) {
              Text(
                text = refCode,
                fontFamily = FontFamily.Monospace,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = Color(0xFFE69500),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(14.dp),
              )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              OutlinedButton(
                onClick = {
                  copyTextToClipboard(context, "Referral Code", refCode)
                  onShowToast("Copied!", false)
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).height(48.dp),
              ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Copy")
              }
              Button(
                onClick = {
                  val msg =
                    "Hey! Download ${settings.appName} and play tournaments with me. Use my Referral Code: *$refCode* to get a signup bonus! Download here: $downloadLink"
                  shareAppText(context, msg)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).height(48.dp),
              ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Share", fontWeight = FontWeight.Bold)
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            Icons.Filled.History,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Text("Referral History", fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(10.dp))
      }

      if (referrals.isEmpty()) {
        item {
          Text(
            "You haven't referred anyone yet.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
          )
        }
      } else {
        items(referrals, key = { it.id }) { ref ->
          val statusColor =
            when (ref.status) {
              "Approved" -> SuccessGreen
              "Pending" -> Color(0xFFFFAA00)
              else -> ErrorRed
            }
          Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            shape = RoundedCornerShape(10.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(ref.refereeName, fontWeight = FontWeight.Bold, fontSize = 13.sp)
              Text(ref.status, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = statusColor)
            }
          }
        }
      }
      item { Spacer(modifier = Modifier.height(24.dp)) }
      }
      FloatingToastBanner(
        toast = toast,
        modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
      )
    }
  }
}

@Composable
fun LevelRewardsDialog(
  user: UserProfile?,
  tournaments: List<Tournament>,
  isBusy: Boolean,
  toast: ToastBanner? = null,
  onClaimReward: (completedLevel: Int, onDone: () -> Unit) -> Unit,
  onDismiss: () -> Unit,
) {
  val uid = user?.uid.orEmpty()
  val totalMatches = tournaments.count { t -> t.joinedUsers.any { it.userDocId == uid } }
  val level = (totalMatches / 10) + 1
  val nextMatches = level * 10
  val progress = ((totalMatches % 10) * 10) / 100f
  val claimed = user?.claimedLevels.orEmpty()
  val claimableLevel = if (level > 1 && !claimed.contains(level - 1)) level - 1 else null

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Level Rewards", fontWeight = FontWeight.Bold) },
    text = {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          text = "Play 10 matches to reach the next level. Claim ₹5 for every level completed!",
          fontSize = 13.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
          text = "$totalMatches/$nextMatches Matches",
          fontSize = 15.sp,
          fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
          progress = { progress },
          modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(6.dp)),
          color = Color(0xFF00BFFF),
        )
        if (toast?.isError == true) {
          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = toast.message,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = ErrorRed,
            textAlign = TextAlign.Center,
          )
        }
      }
    },
    confirmButton = {
      if (claimableLevel != null) {
        Button(
          onClick = { onClaimReward(claimableLevel, onDismiss) },
          enabled = !isBusy,
          colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
        ) {
          Text("CLAIM ₹${claimableLevel * 5} REWARD", fontWeight = FontWeight.Bold)
        }
      } else {
        TextButton(onClick = onDismiss) { Text("Close") }
      }
    },
    dismissButton =
      if (claimableLevel != null) {
        { TextButton(onClick = onDismiss) { Text("Close") } }
      } else null,
  )
}

@Composable
fun EditNameDialog(
  initialName: String,
  isBusy: Boolean,
  toast: ToastBanner? = null,
  onSave: (String, () -> Unit) -> Unit,
  onDismiss: () -> Unit,
) {
  var name by remember { mutableStateOf(initialName) }
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val textToolbar = LocalTextToolbar.current
  val clearInputOverlays = {
    if (textToolbar.status == TextToolbarStatus.Shown) textToolbar.hide()
    focusManager.clearFocus(force = true)
    keyboardController?.hide()
  }
  val safeDismiss = {
    clearInputOverlays()
    onDismiss()
  }
  AlertDialog(
    onDismissRequest = safeDismiss,
    title = { Text("Edit Username (Free)", fontWeight = FontWeight.Bold) },
    text = {
      Column {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("New Free Fire Name") },
          leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("edit_name_input"),
        )
        if (toast?.isError == true) {
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = toast.message,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = ErrorRed,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          clearInputOverlays()
          onSave(name, safeDismiss)
        },
        enabled = !isBusy,
      ) {
        Text("Save Changes", fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(onClick = safeDismiss) { Text("Cancel") }
    },
  )
}

@Composable
fun ChangePasswordDialog(
  isBusy: Boolean,
  toast: ToastBanner? = null,
  onSubmit: (String, () -> Unit) -> Unit,
  onDismiss: () -> Unit,
) {
  var newPass by remember { mutableStateOf("") }
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val textToolbar = LocalTextToolbar.current
  val clearInputOverlays = {
    if (textToolbar.status == TextToolbarStatus.Shown) textToolbar.hide()
    focusManager.clearFocus(force = true)
    keyboardController?.hide()
  }
  val safeDismiss = {
    clearInputOverlays()
    onDismiss()
  }
  AlertDialog(
    onDismissRequest = safeDismiss,
    title = { Text("Change Password (₹10 Fee)", fontWeight = FontWeight.Bold) },
    text = {
      Column {
        OutlinedTextField(
          value = newPass,
          onValueChange = { newPass = it },
          label = { Text("Enter New Password") },
          leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (toast?.isError == true) {
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = toast.message,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = ErrorRed,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          clearInputOverlays()
          onSubmit(newPass, safeDismiss)
        },
        enabled = !isBusy,
      ) {
        Text("Pay ₹10 & Update", fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(onClick = safeDismiss) { Text("Cancel") }
    },
  )
}

@Composable
fun PolicyDialog(
  title: String,
  content: String,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val displayText = content.ifBlank { "Policy not configured by admin yet." }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title, fontWeight = FontWeight.Bold) },
    text = {
      Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        if (displayText.startsWith("http")) {
          Text(
            text = "Tap below to view $title",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(10.dp))
          Button(onClick = { openExternalUrl(context, displayText) }) {
            Text("Open Policy Link")
          }
        } else {
          Text(
            text = displayText,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Close") }
    },
  )
}

@Composable
fun AppScheduleLockOverlay(appStatus: AppStatusConfig) {
  if (appStatus.status == "open") return

  var showLock by remember(appStatus) { mutableStateOf(appStatus.status == "closed") }
  var timerText by remember(appStatus) { mutableStateOf("") }

  LaunchedEffect(appStatus) {
    if (appStatus.status == "scheduled" && appStatus.start.contains(":") && appStatus.end.contains(":")) {
      while (true) {
        val st = appStatus.start.split(":")
        val en = appStatus.end.split(":")
        val now = Calendar.getInstance()
        val startCal =
          Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, st[0].toIntOrNull() ?: 0)
            set(Calendar.MINUTE, st[1].toIntOrNull() ?: 0)
            set(Calendar.SECOND, 0)
          }
        val endCal =
          Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, en[0].toIntOrNull() ?: 0)
            set(Calendar.MINUTE, en[1].toIntOrNull() ?: 0)
            set(Calendar.SECOND, 0)
          }
        if (now.timeInMillis in startCal.timeInMillis..endCal.timeInMillis) {
          showLock = false
        } else {
          showLock = true
          if (startCal.timeInMillis < now.timeInMillis) {
            startCal.add(Calendar.DAY_OF_YEAR, 1)
          }
          val diff = (startCal.timeInMillis - now.timeInMillis).coerceAtLeast(0L) / 1000L
          val h = diff / 3600L
          val m = (diff % 3600L) / 60L
          val s = diff % 60L
          timerText = "${h}h ${m}m ${s}s"
        }
        delay(1000L)
      }
    } else {
      showLock = appStatus.status == "closed"
    }
  }

  if (showLock) {
    Surface(
      modifier = Modifier.fillMaxSize(),
      color = MaterialTheme.colorScheme.background,
    ) {
      Column(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Icon(
          imageVector = Icons.Filled.Lock,
          contentDescription = "Locked",
          tint = ErrorRed,
          modifier = Modifier.size(64.dp),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
          text =
            if (appStatus.status == "scheduled") "SCHEDULED DOWNTIME" else "APP IS CLOSED",
          fontSize = 22.sp,
          fontWeight = FontWeight.Black,
          color = MaterialTheme.colorScheme.primary,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text =
            appStatus.message.ifBlank {
              if (appStatus.status == "scheduled") "App will open exactly at:"
              else "Maintenance in progress. Please check back later."
            },
          fontSize = 14.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
        if (timerText.isNotBlank()) {
          Spacer(modifier = Modifier.height(18.dp))
          Text(
            text = timerText,
            fontSize = 36.sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.Monospace,
            color = Color(0xFFFFAA00),
          )
        }
      }
    }
  }
}

@Composable
fun ForceUpdateOverlay(updateLink: String) {
  val context = LocalContext.current
  Surface(
    modifier = Modifier.fillMaxSize(),
    color = MaterialTheme.colorScheme.background,
  ) {
    Column(
      modifier = Modifier.fillMaxSize().padding(28.dp),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Icon(
        imageVector = Icons.Filled.CloudDownload,
        contentDescription = "Update Available",
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(68.dp),
      )
      Spacer(modifier = Modifier.height(16.dp))
      Text(
        text = "UPDATE AVAILABLE",
        fontSize = 22.sp,
        fontWeight = FontWeight.ExtraBold,
      )
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = "A new version of the app is required to continue playing.",
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(22.dp))
      Button(
        onClick = { if (updateLink.isNotBlank()) openExternalUrl(context, updateLink) },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().height(50.dp),
      ) {
        Text("UPDATE NOW", fontWeight = FontWeight.Bold)
      }
    }
  }
}
