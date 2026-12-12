package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BannerItem
import com.example.model.GameCategory
import com.example.model.Tournament
import com.example.ui.components.AppNetworkImage
import com.example.ui.components.TournamentMatchCard
import com.example.ui.components.openExternalUrl
import com.example.ui.viewmodel.MyMatchFilter
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
  banners: List<BannerItem>,
  games: List<GameCategory>,
  tournaments: List<Tournament>,
  currentUid: String,
  myMatchFilter: MyMatchFilter,
  isLoading: Boolean,
  isRefreshing: Boolean = false,
  onRefresh: () -> Unit = {},
  onSelectFilter: (MyMatchFilter) -> Unit,
  onSelectCategory: (String) -> Unit,
  onOpenMatch: (Tournament) -> Unit,
) {
  val context = LocalContext.current
  val myMatches =
    tournaments.filter { m ->
      m.status == myMatchFilter.label && m.joinedUsers.any { it.userDocId == currentUid }
    }
  val gameRows = games.chunked(2)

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
      if (banners.isNotEmpty()) {
        val pagerState = rememberPagerState(pageCount = { banners.size })
        LaunchedEffect(banners.size) {
          if (banners.size > 1) {
            while (true) {
              delay(3000L)
              val next = (pagerState.currentPage + 1) % banners.size
              pagerState.animateScrollToPage(next)
            }
          }
        }
        HorizontalPager(
          state = pagerState,
          contentPadding = PaddingValues(horizontal = 16.dp),
          pageSpacing = 12.dp,
          modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        ) { page ->
          val banner = banners[page]
          Card(
            modifier =
              Modifier.fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clickable(enabled = banner.link.isNotBlank()) {
                  openExternalUrl(context, banner.link)
                },
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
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
      } else if (isLoading) {
        Box(
          modifier = Modifier.fillMaxWidth().padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          CircularProgressIndicator(modifier = Modifier.size(28.dp))
        }
      }
    }

    item {
      SectionHeader(
        icon = Icons.AutoMirrored.Filled.Assignment,
        title = "My Matches",
      )
      Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
      ) {
        Row(modifier = Modifier.padding(4.dp)) {
          MyMatchFilter.entries.forEach { filter ->
            val selected = filter == myMatchFilter
            Box(
              modifier =
                Modifier.weight(1f)
                  .clip(RoundedCornerShape(9.dp))
                  .background(
                    if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                  )
                  .clickable { onSelectFilter(filter) }
                  .padding(vertical = 10.dp)
                  .testTag("my_matches_tab_${filter.name.lowercase()}"),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = filter.label,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color =
                  if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
    }

    if (isLoading && tournaments.isEmpty()) {
      item {
        Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(modifier = Modifier.size(28.dp))
        }
      }
    } else if (myMatches.isEmpty()) {
      item {
        Text(
          text = "No ${myMatchFilter.label} matches joined.",
          fontSize = 12.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
        )
      }
    } else {
      items(myMatches, key = { "my_${it.id}" }) { match ->
        TournamentMatchCard(
          tournament = match,
          currentUid = currentUid,
          isMyMatchView = true,
          onClick = { onOpenMatch(match) },
        )
      }
    }

    item {
      Spacer(modifier = Modifier.height(8.dp))
      SectionHeader(
        icon = Icons.Filled.SportsEsports,
        title = "Esports Categories",
      )
    }

    if (games.isEmpty() && !isLoading) {
      item {
        Text(
          text = "No games available yet.",
          fontSize = 12.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().padding(20.dp),
        )
      }
    } else {
      items(gameRows) { pair ->
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          pair.forEach { game ->
            GameCategoryCard(
              game = game,
              onClick = { onSelectCategory(game.name) },
              modifier = Modifier.weight(1f),
            )
          }
          if (pair.size == 1) {
            Spacer(modifier = Modifier.weight(1f))
          }
        }
      }
    }
  }
  }
}

@Composable
private fun GameCategoryCard(
  game: GameCategory,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier =
      modifier
        .clickable(onClick = onClick)
        .testTag("game_category_${game.name}"),
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
  ) {
    Column {
      AppNetworkImage(
        url = game.url,
        contentDescription = game.name,
        contentScale = ContentScale.Crop,
        fallbackIcon = Icons.Filled.SportsEsports,
        allowTapRetry = false,
        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
      )
      Text(
        text = game.name,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryMatchesScreen(
  categoryName: String,
  tournaments: List<Tournament>,
  currentUid: String,
  isRefreshing: Boolean = false,
  onRefresh: () -> Unit = {},
  onBack: () -> Unit,
  onOpenMatch: (Tournament) -> Unit,
) {
  BackHandler(onBack = onBack)

  val filtered =
    tournaments.filter {
      it.category == categoryName && it.status != "Results" && it.status != "Cancelled"
    }

  Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    TopAppBar(
      title = {
        Text(
          text = categoryName,
          fontWeight = FontWeight.Bold,
          fontSize = 17.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      },
      navigationIcon = {
        IconButton(onClick = onBack, modifier = Modifier.testTag("category_back_button")) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back",
          )
        }
      },
      colors =
        TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.surface,
          titleContentColor = MaterialTheme.colorScheme.onSurface,
        ),
    )

    PullToRefreshBox(
      isRefreshing = isRefreshing,
      onRefresh = onRefresh,
      modifier = Modifier.weight(1f).fillMaxWidth(),
    ) {
      if (filtered.isEmpty()) {
        Box(
          modifier = Modifier.fillMaxSize().padding(32.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "No upcoming matches here.",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(top = 10.dp, bottom = 100.dp),
        ) {
          items(filtered, key = { "cat_${it.id}" }) { match ->
            TournamentMatchCard(
              tournament = match,
              currentUid = currentUid,
              isMyMatchView = false,
              onClick = { onOpenMatch(match) },
            )
          }
        }
      }
    }
  }
}

@Composable
fun SectionHeader(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(20.dp),
    )
    Text(
      text = title,
      fontSize = 16.sp,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.onBackground,
    )
  }
}
