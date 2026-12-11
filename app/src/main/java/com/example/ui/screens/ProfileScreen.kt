package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.TournamentRepository
import com.example.model.AppSettings
import com.example.model.Tournament
import com.example.model.UserProfile
import com.example.ui.components.AvatarView
import com.example.ui.components.RankTierBadge
import com.example.ui.components.VerifiedBlueTick
import com.example.ui.components.openExternalUrl
import com.example.ui.components.shareAppText
import com.example.ui.theme.BrandGold
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.SuccessGreen
import kotlin.math.ceil

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
  user: UserProfile?,
  settings: AppSettings,
  tournaments: List<Tournament>,
  isBusy: Boolean,
  isRefreshing: Boolean = false,
  onRefresh: () -> Unit = {},
  onOpenAvatarPicker: () -> Unit,
  onOpenEditName: () -> Unit,
  onOpenLevelModal: () -> Unit,
  onOpenVipStore: () -> Unit,
  onOpenDirectMessage: () -> Unit,
  onRedeemCode: (code: String, onCleared: () -> Unit) -> Unit,
  onOpenRefer: () -> Unit,
  onOpenGlobalChat: () -> Unit,
  onOpenChangePassword: () -> Unit,
  onToggleNotifications: (Boolean) -> Unit,
  onOpenPolicy: (title: String) -> Unit,
  onLogout: () -> Unit,
) {
  val context = LocalContext.current
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val textToolbar = LocalTextToolbar.current
  var redeemInput by remember { mutableStateOf("") }

  val uid = user?.uid.orEmpty()
  val joined = tournaments.filter { m -> m.joinedUsers.any { it.userDocId == uid } }
  val played = joined.count { it.status == "Results" }
  val won =
    if ((user?.wallets?.winning ?: 0.0) > 0.0 && played > 0) ceil(played / 3.0).toInt() else 0
  val level = (joined.size / 10) + 1
  val isVip = TournamentRepository.isVipActive(user)
  val hasCrown = isVip || TournamentRepository.ownsItem(user, "gold_crown")
  val hasTick = isVip || TournamentRepository.ownsItem(user, "blue_tick")

  PullToRefreshBox(
    isRefreshing = isRefreshing,
    onRefresh = onRefresh,
    modifier = Modifier.fillMaxSize(),
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(bottom = 110.dp),
    ) {
    item {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .background(
              Brush.verticalGradient(
                listOf(
                  MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f),
                  Color.Transparent,
                ),
              ),
            )
            .padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        RankTierBadge(monthlyWinnings = user?.currentMonthWinnings ?: 0.0)
        Spacer(modifier = Modifier.height(14.dp))

        Box(
          modifier =
            Modifier.size(92.dp)
              .clickable(onClick = onOpenAvatarPicker)
              .testTag("profile_avatar_button"),
          contentAlignment = Alignment.Center,
        ) {
          AvatarView(
            avatar = user?.avatar ?: "👦",
            size = 86.dp,
            showGoldBorder = isVip || hasCrown,
            showCrownBadge = isVip || hasCrown,
          )
          Box(
            modifier =
              Modifier.align(Alignment.BottomEnd)
                .size(28.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Filled.PhotoCamera,
              contentDescription = "Edit Avatar",
              tint = Color.White,
              modifier = Modifier.size(14.dp),
            )
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = user?.ffName?.ifBlank { "Player" } ?: "Player",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
          )
          if (hasTick) {
            VerifiedBlueTick(size = 16.dp)
          }
          Icon(
            imageVector = Icons.Filled.Edit,
            contentDescription = "Edit Name",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier =
              Modifier.size(18.dp)
                .clickable(onClick = onOpenEditName)
                .testTag("edit_name_button"),
          )
        }

        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = user?.email.orEmpty(),
          fontSize = 12.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = "UID: ${uid.take(8).uppercase()}",
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.primary,
        )

        Spacer(modifier = Modifier.height(10.dp))

        Surface(
          modifier = Modifier.clickable(onClick = onOpenLevelModal).testTag("level_pill_button"),
          shape = RoundedCornerShape(8.dp),
          color = Color(0xFFF59E0B).copy(alpha = 0.14f),
          border = BorderStroke(1.dp, Color(0xFFF59E0B)),
        ) {
          Text(
            text = "Lv. $level",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFD97706),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
          )
        }
      }
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        ProfileStatBox(
          value = joined.size.toString(),
          label = "Total Matches",
          valueColor = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f),
        )
        ProfileStatBox(
          value = played.toString(),
          label = "Played Matches",
          valueColor = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f),
        )
        ProfileStatBox(
          value = won.toString(),
          label = "Matches Won",
          valueColor = SuccessGreen,
          modifier = Modifier.weight(1f),
        )
      }
      Spacer(modifier = Modifier.height(12.dp))
    }

    item {
      Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // VIP Store Highlight Card
        Card(
          modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenVipStore).testTag("vip_store_card"),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.2.dp, BrandGold),
          colors = CardDefaults.cardColors(containerColor = DeepNavy),
        ) {
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(Color(0xFF1A1A2E), Color(0xFF16213E))))
                .padding(horizontal = 18.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.WorkspacePremium,
                contentDescription = null,
                tint = BrandGold,
              )
              Text(
                text = "VIP & Premium Store",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = BrandGold,
              )
            }
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = null,
              tint = BrandGold,
            )
          }
        }

        ProfileMenuItem(
          icon = Icons.Filled.HeadsetMic,
          iconTint = Color(0xFF00BFFF),
          title = "Direct Admin Message (VIP Only)",
          onClick = onOpenDirectMessage,
          testTag = "menu_vip_dm",
        )

        // Inline Redeem Gift Code Card
        Card(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        ) {
          Column(modifier = Modifier.padding(14.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.CardGiftcard,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "Redeem Gift Code",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedTextField(
                value = redeemInput,
                onValueChange = { redeemInput = it },
                placeholder = { Text("Enter Code", fontSize = 13.sp) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).testTag("redeem_code_input"),
              )
              Button(
                onClick = {
                  if (textToolbar.status == TextToolbarStatus.Shown) textToolbar.hide()
                  focusManager.clearFocus(force = true)
                  keyboardController?.hide()
                  onRedeemCode(redeemInput) { redeemInput = "" }
                },
                enabled = !isBusy,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(54.dp).testTag("redeem_apply_button"),
              ) {
                Text("Apply", fontWeight = FontWeight.Bold)
              }
            }
          }
        }

        ProfileMenuItem(
          icon = Icons.Filled.GroupAdd,
          iconTint = MaterialTheme.colorScheme.primary,
          title = "Refer & Earn",
          onClick = onOpenRefer,
          testTag = "menu_refer_earn",
        )
        ProfileMenuItem(
          icon = Icons.Filled.Public,
          iconTint = SuccessGreen,
          title = "Global Public Chat",
          onClick = onOpenGlobalChat,
          testTag = "menu_global_chat",
        )
        ProfileMenuItem(
          icon = Icons.Filled.Share,
          iconTint = MaterialTheme.colorScheme.primary,
          title = "Share App",
          onClick = {
            val link = context.getString(R.string.app_download_share_link)
            val code = user?.myReferralCode.orEmpty()
            val msg =
              if (code.isNotBlank()) {
                "Download ${settings.appName} and play tournaments! Use my Referral Code: $code. Link: $link"
              } else {
                "Download ${settings.appName} and play esports tournaments! Link: $link"
              }
            shareAppText(context, msg)
          },
          testTag = "menu_share_app",
        )
        ProfileMenuItem(
          icon = Icons.Filled.Code,
          iconTint = Color(0xFF00BFFF),
          title = "App Developer Contact",
          onClick = {
            openExternalUrl(context, context.getString(R.string.developer_telegram_url))
          },
          testTag = "menu_dev_contact",
        )
        ProfileMenuItem(
          icon = Icons.Filled.Lock,
          iconTint = MaterialTheme.colorScheme.primary,
          title = "Change Password (₹10)",
          onClick = onOpenChangePassword,
          testTag = "menu_change_password",
        )

        // Notifications toggle row
        Card(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Notifications,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
              Text(
                text = "Notifications",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            Switch(
              checked = user?.notifOn != false,
              onCheckedChange = onToggleNotifications,
              modifier = Modifier.testTag("notifications_switch"),
            )
          }
        }

        ProfileMenuItem(
          icon = Icons.Filled.Security,
          iconTint = MaterialTheme.colorScheme.primary,
          title = "Privacy Policy",
          onClick = { onOpenPolicy("Privacy Policy") },
          testTag = "menu_privacy_policy",
        )
        ProfileMenuItem(
          icon = Icons.Filled.Balance,
          iconTint = MaterialTheme.colorScheme.primary,
          title = "Fair Play Policy",
          onClick = { onOpenPolicy("Fair Play Policy") },
          testTag = "menu_fair_play_policy",
        )

        Card(
          modifier = Modifier.fillMaxWidth().clickable(onClick = onLogout).testTag("logout_button"),
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.3f)),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Logout,
              contentDescription = null,
              tint = ErrorRed,
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = "Logout",
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold,
              color = ErrorRed,
            )
          }
        }
      }
    }
  }
  }
}

@Composable
private fun ProfileStatBox(
  value: String,
  label: String,
  valueColor: Color,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(12.dp))
        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.03f))
        .border(
          1.dp,
          MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
          RoundedCornerShape(12.dp),
        )
        .padding(vertical = 12.dp, horizontal = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(text = value, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = valueColor)
    Spacer(modifier = Modifier.height(2.dp))
    Text(text = label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}

@Composable
private fun ProfileMenuItem(
  icon: ImageVector,
  iconTint: Color,
  title: String,
  onClick: () -> Unit,
  testTag: String,
) {
  Card(
    modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).testTag(testTag),
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
        Text(
          text = title,
          fontSize = 13.sp,
          fontWeight = FontWeight.Medium,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}
