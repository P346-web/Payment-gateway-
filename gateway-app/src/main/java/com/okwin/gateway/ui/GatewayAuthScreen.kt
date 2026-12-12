package com.okwin.gateway.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.okwin.gateway.R
import com.okwin.gateway.model.FirebaseTargetConfig

@Composable
fun GatewayAuthScreen(
  defaultProjectId: String,
  initialTarget: FirebaseTargetConfig,
  isBusy: Boolean,
  onLogin: (
    email: String,
    password: String,
    useCustomProject: Boolean,
    customProjectId: String,
    customApiKey: String,
  ) -> Unit,
) {
  var email by remember { mutableStateOf("") }
  var password by remember { mutableStateOf("") }
  var showPassword by remember { mutableStateOf(false) }

  var useCustomProject by remember(initialTarget.isCustom) { mutableStateOf(initialTarget.isCustom) }
  var customProjectId by remember(initialTarget.projectId) { mutableStateOf(initialTarget.projectId) }
  var customApiKey by remember(initialTarget.apiKey) { mutableStateOf(initialTarget.apiKey) }

  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val textToolbar = LocalTextToolbar.current

  Box(
    modifier = Modifier.fillMaxSize().background(GatewayBg).padding(20.dp),
    contentAlignment = Alignment.Center,
  ) {
    Card(
      modifier = Modifier.fillMaxWidth().widthIn(max = 440.dp),
      shape = RoundedCornerShape(22.dp),
      colors = CardDefaults.cardColors(containerColor = GatewayCard),
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Image(
          painter = painterResource(id = R.drawable.gateway_icon_fg),
          contentDescription = "Okwin Gateway Logo",
          modifier = Modifier.size(76.dp).clip(RoundedCornerShape(18.dp)),
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
          text = "Okwin Payment Gateway",
          fontSize = 22.sp,
          fontWeight = FontWeight.ExtraBold,
          color = Color.White,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "Merchant Auto-Verify & Cancel Console",
          fontSize = 13.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(18.dp))

        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(14.dp),
          color = GatewayBg.copy(alpha = 0.65f),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                  text = "Use New Firebase Project",
                  fontSize = 13.sp,
                  fontWeight = FontWeight.Bold,
                  color = Color.White,
                )
                Text(
                  text =
                    if (useCustomProject) {
                      "Standalone Payment Gateway Firebase Project"
                    } else {
                      "Default: ${defaultProjectId.ifBlank { "okwin-esports" }}"
                    },
                  fontSize = 11.sp,
                  fontFamily = FontFamily.Monospace,
                  color = if (useCustomProject) GatewayGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = useCustomProject,
                onCheckedChange = { useCustomProject = it },
                modifier = Modifier.testTag("gw_custom_project_toggle"),
              )
            }

            AnimatedVisibility(visible = useCustomProject) {
              Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                  value = customProjectId,
                  onValueChange = { customProjectId = it.lowercase().filter { ch -> ch.isLetterOrDigit() || ch == '-' } },
                  label = { Text("New Firebase Project ID") },
                  placeholder = { Text("e.g. okwin-pay-gateway") },
                  leadingIcon = { Icon(Icons.Filled.CloudQueue, contentDescription = null) },
                  singleLine = true,
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.fillMaxWidth().testTag("gw_firebase_project_id"),
                )
                OutlinedTextField(
                  value = customApiKey,
                  onValueChange = { customApiKey = it.trim() },
                  label = { Text("Firebase Web API Key") },
                  placeholder = { Text("AIzaSy...") },
                  leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null) },
                  singleLine = true,
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.fillMaxWidth().testTag("gw_firebase_api_key"),
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(14.dp))

        OutlinedTextField(
          value = email,
          onValueChange = { email = it },
          label = { Text("Merchant Firebase Email") },
          leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("gw_login_email"),
        )
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
          value = password,
          onValueChange = { password = it },
          label = { Text("Password") },
          leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
          trailingIcon = {
            IconButton(onClick = { showPassword = !showPassword }) {
              Icon(
                imageVector =
                  if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                contentDescription = "Toggle password",
              )
            }
          },
          visualTransformation =
            if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("gw_login_password"),
        )
        Spacer(modifier = Modifier.height(18.dp))
        Button(
          onClick = {
            if (textToolbar.status == TextToolbarStatus.Shown) textToolbar.hide()
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
            onLogin(email, password, useCustomProject, customProjectId, customApiKey)
          },
          enabled = !isBusy,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().height(50.dp).testTag("gw_login_button"),
        ) {
          if (isBusy) {
            CircularProgressIndicator(
              color = Color.White,
              strokeWidth = 2.dp,
              modifier = Modifier.size(20.dp),
            )
          } else {
            Text("Connect Gateway Console", fontWeight = FontWeight.Bold)
          }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
          text = "Deploy exclusively in any new Firebase project by entering its Project ID & Web API Key above, or leave off for the default project.",
          fontSize = 11.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
      }
    }
  }
}
