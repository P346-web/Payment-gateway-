package com.okwin.gateway

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.okwin.gateway.model.GatewayTab
import com.okwin.gateway.ui.AlertsMonitorScreen
import com.okwin.gateway.ui.CancelManagementScreen
import com.okwin.gateway.ui.GatewayAuthScreen
import com.okwin.gateway.ui.GatewayBg
import com.okwin.gateway.ui.GatewayCard
import com.okwin.gateway.ui.GatewayGreen
import com.okwin.gateway.ui.GatewayRed
import com.okwin.gateway.ui.GatewaySetupScreen
import com.okwin.gateway.ui.GatewayViewModel
import com.okwin.gateway.ui.OkwinGatewayTheme
import com.okwin.gateway.ui.OrdersDashboardScreen

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      OkwinGatewayTheme {
        com.okwin.gateway.ui.ProvideSafeTextToolbar {
          GatewayAppRoot()
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GatewayAppRoot(viewModel: GatewayViewModel = viewModel()) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        viewModel.refreshListenerPermission()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val openListenerSettings: () -> Unit = {
    runCatching {
      context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }.onFailure {
      viewModel.showToast("Open Settings -> Notification access and allow Okwin Gateway", isError = true)
    }
    Unit
  }

  var lastBackPressMs by remember { mutableLongStateOf(0L) }
  BackHandler(enabled = uiState.session != null) {
    if (uiState.currentTab != GatewayTab.ORDERS) {
      viewModel.selectTab(GatewayTab.ORDERS)
    } else {
      val now = System.currentTimeMillis()
      if (now - lastBackPressMs < 2000L) {
        (context as? ComponentActivity)?.finish()
      } else {
        lastBackPressMs = now
        Toast.makeText(context, context.getString(R.string.press_back_again_to_exit), Toast.LENGTH_SHORT).show()
      }
    }
  }

  Box(modifier = Modifier.fillMaxSize()) {
    when {
      uiState.isBootstrapping -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      }
      uiState.session == null -> {
        GatewayAuthScreen(
          defaultProjectId = uiState.defaultProjectId,
          initialTarget = uiState.firebaseTarget,
          isBusy = uiState.isBusy,
          onLogin = viewModel::login,
        )
      }
      else -> {
        Scaffold(
          contentWindowInsets = WindowInsets.safeDrawing,
          containerColor = GatewayBg,
          topBar = {
            TopAppBar(
              colors = TopAppBarDefaults.topAppBarColors(containerColor = GatewayCard),
              title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Image(
                    painter = painterResource(id = R.drawable.gateway_icon_fg),
                    contentDescription = "Okwin Gateway Icon",
                    modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)),
                  )
                  Spacer(modifier = Modifier.width(10.dp))
                  androidx.compose.foundation.layout.Column {
                    Text(
                      text = "Okwin Gateway",
                      fontWeight = FontWeight.ExtraBold,
                      fontSize = 16.sp,
                    )
                    if (uiState.activeProjectId.isNotBlank()) {
                      Text(
                        text = "Firebase: ${uiState.activeProjectId}",
                        fontSize = 11.sp,
                        color = GatewayGreen,
                      )
                    }
                  }
                }
              },
              actions = {
                IconButton(
                  onClick = { viewModel.refreshDashboard(silent = false) },
                  modifier = Modifier.testTag("gw_refresh_btn"),
                ) {
                  Icon(Icons.Filled.Refresh, contentDescription = "Refresh Gateway")
                }
              },
            )
          },
          bottomBar = {
            NavigationBar(containerColor = GatewayCard) {
              GatewayTab.entries.forEach { tab ->
                val icon =
                  when (tab) {
                    GatewayTab.ORDERS -> Icons.Filled.ReceiptLong
                    GatewayTab.ALERTS -> Icons.Filled.NotificationsActive
                    GatewayTab.CANCELS -> Icons.Filled.Cancel
                    GatewayTab.SETUP -> Icons.Filled.Settings
                  }
                NavigationBarItem(
                  selected = uiState.currentTab == tab,
                  onClick = { viewModel.selectTab(tab) },
                  icon = { Icon(icon, contentDescription = tab.label) },
                  label = { Text(tab.label, fontSize = 11.sp) },
                )
              }
            }
          },
        ) { innerPadding ->
          Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (uiState.currentTab) {
              GatewayTab.ORDERS ->
                OrdersDashboardScreen(
                  orders = uiState.orders,
                  listenerGranted = uiState.listenerPermissionGranted,
                  listenerConnected = uiState.listenerServiceConnected,
                  autoVerifyEnabled = uiState.prefs.autoVerifyEnabled,
                  isRefreshing = uiState.isRefreshing,
                  isBusy = uiState.isBusy,
                  onOpenListenerSettings = openListenerSettings,
                  onRefresh = { viewModel.refreshDashboard(silent = false) },
                  onApproveOrder = viewModel::approveOrder,
                  onFailOrder = viewModel::failOrder,
                  onCancelOrder = viewModel::cancelOrder,
                )
              GatewayTab.ALERTS ->
                AlertsMonitorScreen(
                  alertLogs = uiState.alertLogs,
                  isBusy = uiState.isBusy,
                  onProcessSmsText = viewModel::processPastedSmsOrAlert,
                )
              GatewayTab.CANCELS -> CancelManagementScreen(orders = uiState.orders)
              GatewayTab.SETUP ->
                GatewaySetupScreen(
                  merchantEmail = uiState.session?.email.orEmpty(),
                  activeProjectId = uiState.activeProjectId,
                  settings = uiState.settings,
                  prefs = uiState.prefs,
                  isBusy = uiState.isBusy,
                  onUpdatePrefs = viewModel::updatePreferences,
                  onSaveSettings = viewModel::saveGatewaySettings,
                  onOpenListenerSettings = openListenerSettings,
                  onLogout = viewModel::logout,
                )
            }
          }
        }
      }
    }

    uiState.toast?.let { toast ->
      Surface(
        modifier =
          Modifier.align(Alignment.BottomCenter)
            .padding(horizontal = 20.dp, vertical = 92.dp),
        shape = RoundedCornerShape(999.dp),
        color = if (toast.isError) GatewayRed else GatewayGreen,
        shadowElevation = 6.dp,
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = toast.message,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }
  }
}
