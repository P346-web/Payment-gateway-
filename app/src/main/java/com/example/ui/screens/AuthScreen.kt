package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AppSettings
import com.example.ui.components.resolveImageModel

@Composable
fun AuthScreen(
  settings: AppSettings,
  isBusy: Boolean,
  onLogin: (email: String, password: String) -> Unit,
  onRegister: (ffName: String, email: String, password: String, refCode: String) -> Unit,
) {
  var isSignUpMode by remember { mutableStateOf(false) }
  var loginEmail by remember { mutableStateOf("") }
  var loginPassword by remember { mutableStateOf("") }
  var regFfName by remember { mutableStateOf("") }
  var regEmail by remember { mutableStateOf("") }
  var regPassword by remember { mutableStateOf("") }
  var regRefCode by remember { mutableStateOf("") }
  var showPassword by remember { mutableStateOf(false) }

  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val textToolbar = LocalTextToolbar.current
  val clearInputOverlays = {
    if (textToolbar.status == TextToolbarStatus.Shown) textToolbar.hide()
    focusManager.clearFocus(force = true)
    keyboardController?.hide()
  }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .imePadding()
        .verticalScroll(rememberScrollState())
        .padding(20.dp),
    contentAlignment = Alignment.Center,
  ) {
    Card(
      modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp),
      shape = RoundedCornerShape(22.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
      elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        AsyncImage(
          model = resolveImageModel(settings.logoUrl) ?: R.drawable.web_logo,
          placeholder = painterResource(R.drawable.web_logo),
          error = painterResource(R.drawable.web_logo),
          contentDescription = settings.appName,
          contentScale = ContentScale.Fit,
          modifier = Modifier.height(92.dp).aspectRatio(1.5f).clip(RoundedCornerShape(14.dp)),
        )
        Spacer(modifier = Modifier.height(12.dp))

        Text(
          text =
            if (isSignUpMode) "Join the ultimate esports platform"
            else "Welcome back, Gamer!",
          fontSize = 12.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(24.dp))

        if (!isSignUpMode) {
          OutlinedTextField(
            value = loginEmail,
            onValueChange = { loginEmail = it },
            label = { Text("Email Address") },
            leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("login_email_input"),
          )
          Spacer(modifier = Modifier.height(12.dp))
          OutlinedTextField(
            value = loginPassword,
            onValueChange = { loginPassword = it },
            label = { Text("Password") },
            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
            trailingIcon = {
              IconButton(onClick = { showPassword = !showPassword }) {
                Icon(
                  imageVector =
                    if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                  contentDescription = "Toggle password visibility",
                )
              }
            },
            visualTransformation =
              if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("login_password_input"),
          )
          Spacer(modifier = Modifier.height(20.dp))
          Button(
            onClick = {
              clearInputOverlays()
              onLogin(loginEmail, loginPassword)
            },
            enabled = !isBusy,
            shape = RoundedCornerShape(12.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.White,
              ),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("login_button"),
          ) {
            if (isBusy) {
              CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.dp,
                modifier = Modifier.size(20.dp),
              )
            } else {
              Text("Login to Battle", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
          }
          Spacer(modifier = Modifier.height(18.dp))
          Row(
            modifier =
              Modifier.clickable {
                clearInputOverlays()
                isSignUpMode = true
              }.padding(8.dp),
            horizontalArrangement = Arrangement.Center,
          ) {
            Text(
              text = "Don't have an account? ",
              fontSize = 12.sp,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = "Sign Up",
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        } else {
          OutlinedTextField(
            value = regFfName,
            onValueChange = { regFfName = it },
            label = { Text("Exact Free Fire Name") },
            leadingIcon = { Icon(Icons.Filled.SportsEsports, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("signup_ffname_input"),
          )
          Spacer(modifier = Modifier.height(12.dp))
          OutlinedTextField(
            value = regEmail,
            onValueChange = { regEmail = it },
            label = { Text("Email Address") },
            leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("signup_email_input"),
          )
          Spacer(modifier = Modifier.height(12.dp))
          OutlinedTextField(
            value = regPassword,
            onValueChange = { regPassword = it },
            label = { Text("Create Password") },
            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
            trailingIcon = {
              IconButton(onClick = { showPassword = !showPassword }) {
                Icon(
                  imageVector =
                    if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                  contentDescription = "Toggle password visibility",
                )
              }
            },
            visualTransformation =
              if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("signup_password_input"),
          )
          Spacer(modifier = Modifier.height(12.dp))
          OutlinedTextField(
            value = regRefCode,
            onValueChange = { regRefCode = it },
            label = { Text("Referral Code (Optional)") },
            leadingIcon = { Icon(Icons.Filled.CardGiftcard, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("signup_refcode_input"),
          )
          Spacer(modifier = Modifier.height(20.dp))
          Button(
            onClick = {
              clearInputOverlays()
              onRegister(regFfName, regEmail, regPassword, regRefCode)
            },
            enabled = !isBusy,
            shape = RoundedCornerShape(12.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.White,
              ),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("signup_button"),
          ) {
            if (isBusy) {
              CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.dp,
                modifier = Modifier.size(20.dp),
              )
            } else {
              Text("Sign Up", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
          }
          Spacer(modifier = Modifier.height(18.dp))
          Row(
            modifier =
              Modifier.clickable {
                clearInputOverlays()
                isSignUpMode = false
              }.padding(8.dp),
            horizontalArrangement = Arrangement.Center,
          ) {
            Text(
              text = "Already have an account? ",
              fontSize = 12.sp,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = "Login",
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    }
  }
}
