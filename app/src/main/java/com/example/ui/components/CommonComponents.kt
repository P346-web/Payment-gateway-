package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest
import com.example.R
import com.example.data.TournamentRepository
import com.example.model.Tournament
import com.example.ui.theme.BrandGold
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.ToastBanner
import kotlinx.coroutines.delay

fun copyTextToClipboard(context: Context, label: String, text: String) {
  val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
  cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

fun openExternalUrl(context: Context, rawUrl: String) {
  val trimmed = rawUrl.trim()
  if (trimmed.isBlank()) return
  val normalized =
    if (trimmed.startsWith("http://") || trimmed.startsWith("https://") || trimmed.contains("://")) {
      trimmed
    } else {
      "https://$trimmed"
    }
  try {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized))
    context.startActivity(intent)
  } catch (_: ActivityNotFoundException) {
    Toast.makeText(context, context.getString(R.string.unable_to_open_link), Toast.LENGTH_SHORT).show()
  }
}

fun openWhatsAppSupport(context: Context, phone: String, message: String) {
  val clean = phone.trim()
  if (clean.isBlank()) return
  val number = if (clean.length == 10) "91$clean" else clean
  val url = "https://wa.me/$number?text=${Uri.encode(message)}"
  openExternalUrl(context, url)
}

fun shareAppText(context: Context, message: String) {
  val sendIntent =
    Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_TEXT, message)
    }
  context.startActivity(Intent.createChooser(sendIntent, context.getString(R.string.action_share_app)))
}

private val DRIVE_FILE_REGEX = Regex("drive\\.google\\.com/file/d/([a-zA-Z0-9_-]+)")
private val DRIVE_OPEN_REGEX = Regex("drive\\.google\\.com/(?:open|uc)\\?(?:.*&)?id=([a-zA-Z0-9_-]+)")

fun isImageUrlOrDataUri(raw: String): Boolean {
  val trimmed = raw.trim()
  return trimmed.startsWith("http://", ignoreCase = true) ||
    trimmed.startsWith("https://", ignoreCase = true) ||
    trimmed.startsWith("data:image", ignoreCase = true) ||
    trimmed.startsWith("//")
}

fun resolveImageModel(rawUrl: String): Any? {
  val trimmed = rawUrl.trim()
  if (trimmed.isBlank()) return null

  if (trimmed.startsWith("data:image", ignoreCase = true)) {
    val commaIdx = trimmed.indexOf(',')
    if (commaIdx > 0 && commaIdx < trimmed.lastIndex) {
      val payload = trimmed.substring(commaIdx + 1).replace("\\s+".toRegex(), "")
      val bytes =
        runCatching { Base64.decode(payload, Base64.DEFAULT) }
          .recoverCatching { Base64.decode(payload, Base64.URL_SAFE) }
          .getOrNull()
      if (bytes != null && bytes.isNotEmpty()) return bytes
    }
    return null
  }

  val withScheme =
    when {
      trimmed.startsWith("//") -> "https:$trimmed"
      trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true) -> trimmed
      trimmed.contains("://") -> trimmed
      else -> "https://$trimmed"
    }

  DRIVE_FILE_REGEX.find(withScheme)?.groupValues?.getOrNull(1)?.let { fileId ->
    return "https://drive.google.com/uc?export=view&id=$fileId"
  }
  DRIVE_OPEN_REGEX.find(withScheme)?.groupValues?.getOrNull(1)?.let { fileId ->
    return "https://drive.google.com/uc?export=view&id=$fileId"
  }
  return withScheme
}

@Composable
fun AppNetworkImage(
  url: String,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  contentScale: ContentScale = ContentScale.Crop,
  @DrawableRes fallbackDrawableRes: Int? = null,
  fallbackIcon: ImageVector = Icons.Filled.BrokenImage,
  showLoadingSpinner: Boolean = true,
  allowTapRetry: Boolean = false,
  backgroundColor: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
) {
  val context = LocalContext.current
  var retryCount by remember(url) { mutableIntStateOf(0) }
  val resolvedModel = remember(url) { resolveImageModel(url) }
  var painterState by remember(url, retryCount) {
    mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty)
  }

  val request =
    remember(resolvedModel, retryCount, fallbackDrawableRes, context) {
      val targetData = resolvedModel ?: fallbackDrawableRes
      targetData?.let { data ->
        ImageRequest.Builder(context)
          .data(data)
          .apply {
            if (retryCount > 0) {
              setParameter("retry", retryCount, memoryCacheKey = null)
            }
          }
          .crossfade(120)
          .build()
      }
    }

  Box(
    modifier =
      modifier
        .background(backgroundColor)
        .let { base ->
          if (allowTapRetry && painterState is AsyncImagePainter.State.Error && resolvedModel != null) {
            base.clickable { retryCount++ }
          } else {
            base
          }
        },
    contentAlignment = Alignment.Center,
  ) {
    if (request != null) {
      AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = contentScale,
        onState = { painterState = it },
        modifier = Modifier.matchParentSize(),
      )
    }

    val isLoading = painterState is AsyncImagePainter.State.Loading
    val isError = request == null || painterState is AsyncImagePainter.State.Error

    if (isLoading && showLoadingSpinner) {
      CircularProgressIndicator(
        strokeWidth = 2.dp,
        modifier = Modifier.size(24.dp),
      )
    } else if (isError) {
      if (fallbackDrawableRes != null) {
        Image(
          painter = painterResource(fallbackDrawableRes),
          contentDescription = contentDescription,
          contentScale = contentScale,
          modifier = Modifier.matchParentSize(),
        )
      } else {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier.padding(8.dp),
        ) {
          Icon(
            imageVector = if (allowTapRetry && resolvedModel != null) Icons.Filled.Refresh else fallbackIcon,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier.size(28.dp),
          )
          if (allowTapRetry && resolvedModel != null) {
            Text(
              text = "Tap to retry",
              fontSize = 10.sp,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
fun AvatarView(
  avatar: String,
  size: Dp,
  showGoldBorder: Boolean = false,
  showCrownBadge: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val borderColor =
    if (showGoldBorder) BrandGold else MaterialTheme.colorScheme.outlineVariant
  val borderWidth = if (showGoldBorder) 2.5.dp else 1.5.dp
  val trimmed = avatar.trim()
  val isImage = isImageUrlOrDataUri(trimmed)
  val resolvedModel = remember(trimmed) { if (isImage) resolveImageModel(trimmed) else null }
  var loadFailed by remember(trimmed) { mutableStateOf(false) }

  Box(modifier = modifier, contentAlignment = Alignment.Center) {
    Box(
      modifier =
        Modifier.size(size)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.surface)
          .border(borderWidth, borderColor, CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      if (resolvedModel != null && !loadFailed) {
        AsyncImage(
          model = resolvedModel,
          contentDescription = "Player avatar",
          contentScale = ContentScale.Crop,
          onError = { loadFailed = true },
          modifier = Modifier.size(size).clip(CircleShape),
        )
      } else {
        Text(
          text = if (isImage || trimmed.isBlank()) "👦" else trimmed,
          fontSize = (size.value * 0.48f).sp,
        )
      }
    }
    if (showCrownBadge) {
      Icon(
        imageVector = Icons.Filled.WorkspacePremium,
        contentDescription = "VIP Crown",
        tint = BrandGold,
        modifier = Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-6).dp).size(size * 0.34f),
      )
    }
  }
}

@Composable
fun VerifiedBlueTick(size: Dp = 16.dp) {
  Box(
    modifier = Modifier.size(size).clip(CircleShape).background(Color(0xFF1DA1F2)),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = Icons.Filled.Check,
      contentDescription = "Verified",
      tint = Color.White,
      modifier = Modifier.size(size * 0.65f),
    )
  }
}

@Composable
fun RankTierBadge(monthlyWinnings: Double, modifier: Modifier = Modifier) {
  val tier = TournamentRepository.getRankTier(monthlyWinnings)
  var iconFailed by remember(tier.iconUrl) { mutableStateOf(false) }
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(8.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      if (!iconFailed) {
        AsyncImage(
          model = resolveImageModel(tier.iconUrl),
          contentDescription = tier.name,
          onError = { iconFailed = true },
          modifier = Modifier.size(16.dp),
        )
      } else {
        Icon(
          imageVector = Icons.Filled.EmojiEvents,
          contentDescription = tier.name,
          tint = BrandGold,
          modifier = Modifier.size(15.dp),
        )
      }
      Text(
        text = tier.name,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

@Composable
fun LiveCountdownLabel(targetTimeMillis: Long, prefix: String = "Starts in: ") {
  var remainingMillis by remember(targetTimeMillis) {
    mutableLongStateOf((targetTimeMillis - System.currentTimeMillis()).coerceAtLeast(0L))
  }
  LaunchedEffect(targetTimeMillis) {
    while (true) {
      val diff = targetTimeMillis - System.currentTimeMillis()
      remainingMillis = diff.coerceAtLeast(0L)
      if (diff <= 0L) break
      delay(1000L)
    }
  }
  val text =
    if (remainingMillis <= 0L) {
      "Match Started!"
    } else {
      val totalSec = remainingMillis / 1000L
      val h = totalSec / 3600L
      val m = (totalSec % 3600L) / 60L
      val s = totalSec % 60L
      "$prefix${h}h ${m}m ${s}s"
    }
  Text(
    text = text,
    fontSize = 12.sp,
    fontWeight = FontWeight.Bold,
    color = MaterialTheme.colorScheme.primary,
  )
}

@Composable
fun TournamentMatchCard(
  tournament: Tournament,
  currentUid: String,
  isMyMatchView: Boolean,
  onClick: () -> Unit,
) {
  val isJoined = tournament.joinedUsers.any { it.userDocId == currentUid }
  val spotsTaken = tournament.joinedUsers.size
  val spotsLeft = (tournament.max - spotsTaken).coerceAtLeast(0)
  val progress =
    if (tournament.max > 0) (spotsTaken.toFloat() / tournament.max.toFloat()).coerceIn(0f, 1f)
    else 0f
  val matchTimeMillis = TournamentRepository.parseMillis(tournament.timeRaw)
  val formattedTime =
    if (matchTimeMillis > 0L) TournamentRepository.formatDisplayDate(matchTimeMillis)
    else tournament.timeRaw

  val isResult = tournament.status == "Results"
  val (btnLabel, btnColor) =
    when {
      isMyMatchView && isResult -> "VIEW WINNINGS" to MaterialTheme.colorScheme.onSurfaceVariant
      isJoined -> "VIEW DETAILS" to MaterialTheme.colorScheme.onSurfaceVariant
      spotsLeft <= 0 -> "FULL" to ErrorRed
      else -> "JOIN NOW" to MaterialTheme.colorScheme.primary
    }

  Card(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp),
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
  ) {
    Column {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.03f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = tournament.name,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (!tournament.serial.isNullOrBlank()) {
            Text(
              text = "[#${tournament.serial}]",
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              color = Color(0xFFFFAA00),
            )
          }
          if (tournament.isVipOnly) {
            Icon(
              imageVector = Icons.Filled.EmojiEvents,
              contentDescription = "VIP Match",
              tint = BrandGold,
              modifier = Modifier.size(15.dp),
            )
          }
          if (tournament.type.isNotBlank()) {
            Text(
              text = "(${tournament.type})",
              fontSize = 11.sp,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = formattedTime,
          fontSize = 11.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

      Row(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        StatBox(
          label = "Prize Pool",
          value = "₹${tournament.pool}",
          valueColor = Color(0xFFE69500),
          modifier = Modifier.weight(1f),
        )
        StatBox(
          label = "Per Kill",
          value = "₹${tournament.perKill}",
          valueColor = SuccessGreen,
          modifier = Modifier.weight(1f),
        )
        if (!isMyMatchView) {
          StatBox(
            label = "Entry Fee",
            value = "₹${tournament.fee}",
            valueColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
          )
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement =
          if (isMyMatchView && isResult) Arrangement.Center else Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (isMyMatchView) {
          if (!isResult) {
            Text(
              text = "JOINED",
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              color = SuccessGreen,
            )
          }
        } else {
          Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = "$spotsLeft",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (spotsLeft > 0) SuccessGreen else ErrorRed,
              )
              Text(
                text = " spots left",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Spacer(modifier = Modifier.height(5.dp))
            LinearProgressIndicator(
              progress = { progress },
              modifier = Modifier.width(120.dp).height(6.dp).clip(RoundedCornerShape(4.dp)),
              color = MaterialTheme.colorScheme.primary,
              trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
            )
          }
        }

        Button(
          onClick = onClick,
          shape = RoundedCornerShape(10.dp),
          colors = ButtonDefaults.buttonColors(containerColor = btnColor, contentColor = Color.White),
          contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
          modifier = Modifier.testTag("match_action_${tournament.id}"),
        ) {
          Text(text = btnLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

@Composable
private fun StatBox(
  label: String,
  value: String,
  valueColor: Color,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(10.dp))
        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.03f))
        .border(
          1.dp,
          MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
          RoundedCornerShape(10.dp),
        )
        .padding(vertical = 8.dp, horizontal = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(text = value, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = valueColor)
    Text(text = label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}

@Composable
fun FloatingToastBanner(toast: ToastBanner?, modifier: Modifier = Modifier) {
  AnimatedVisibility(
    visible = toast != null,
    enter = fadeIn() + slideInVertically { it / 2 },
    exit = fadeOut() + slideOutVertically { it / 2 },
    modifier = modifier,
  ) {
    if (toast != null) {
      Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (toast.isError) ErrorRed else SuccessGreen,
        shadowElevation = 6.dp,
      ) {
        Text(
          text = toast.message,
          color = Color.White,
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
        )
      }
    }
  }
}
