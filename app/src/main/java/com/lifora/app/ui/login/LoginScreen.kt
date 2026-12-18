package com.lifora.app.ui.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.lifora.app.data.ApiError
import com.lifora.app.data.GoogleAuth
import com.lifora.app.ui.components.SecondaryButton
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import com.lifora.app.data.Session
import com.lifora.app.ui.components.GhostButton
import com.lifora.app.ui.components.LCard
import com.lifora.app.ui.components.PrimaryButton
import com.lifora.app.ui.theme.Lc
import com.lifora.app.ui.theme.Space
import com.lifora.app.ui.theme.LiforaLogo
import kotlinx.coroutines.launch

/** Sign in or create an account (src/pages/Login.tsx). The same account works on the web. */
@Composable
fun LoginScreen(session: Session, showGoogle: Boolean = GoogleAuth.SIGN_IN_ENABLED) {
    var signup by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    // a Google sign-in that came back without working
    val googleMessage by session.googleMessage.collectAsState()
    val shownError = error ?: googleMessage
    val submit = {
        session.clearGoogleMessage()
        error = when {
            signup && name.isBlank() -> "Enter your name."
            !email.contains('@') -> "Enter your email address."
            password.length < (if (signup) 8 else 1) -> if (signup) "Use at least 8 characters for the password." else "Enter your password."
            else -> null
        }
        if (error == null && !busy) scope.launch {
            busy = true
            try { if (signup) session.signup(email, password, name) else session.login(email, password) }
            catch (e: ApiError) { error = if (e.status == 0) "No internet connection. Connect and try again." else e.message }
            finally { busy = false }
        }
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(Space.xl),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        LCard(Modifier.widthIn(max = 420.dp).fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(LiforaLogo, null, Modifier.size(34.dp), tint = Lc.ink)
                Text("Lifora", style = MaterialTheme.typography.titleLarge)
            }
            Text(if (signup) "Create your account" else "Sign in", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = Space.lg))
            Text("Tasks, bills, habits, money and reminders in one place.", color = Lc.muted, style = MaterialTheme.typography.bodyMedium)
            Column(Modifier.padding(top = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                if (signup) OutlinedTextField(name, { name = it }, label = { Text("Your name") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
                OutlinedTextField(email, { email = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next))
                OutlinedTextField(password, { password = it }, label = { Text("Password") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done))
                shownError?.let { Text(it, color = Lc.bad, style = MaterialTheme.typography.bodyMedium) }
                PrimaryButton(if (busy) "Please wait" else if (signup) "Create account" else "Sign in", submit, Modifier.fillMaxWidth(), enabled = !busy)
                if (showGoogle) {
                    Text("or", color = Lc.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.CenterHorizontally))
                    SecondaryButton("Continue with Google", {
                        session.clearGoogleMessage()
                        error = if (GoogleAuth(ctx, session.api).startSignIn()) null else "Could not open the browser."
                    }, Modifier.fillMaxWidth(), enabled = !busy)
                }
                GhostButton(if (signup) "I already have an account" else "Create a new account", { signup = !signup; error = null }, Modifier.fillMaxWidth())
            }
        }
    }
}
