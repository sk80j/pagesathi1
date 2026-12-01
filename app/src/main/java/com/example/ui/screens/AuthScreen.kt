package com.example.ui.screens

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.i18n.AppLang
import com.example.i18n.PageSathiCopy
import com.example.i18n.t
import com.example.ui.components.BadgeTone
import com.example.ui.components.LanguageSwitchChip
import com.example.ui.components.PageSathiCard
import com.example.ui.components.StatusPill

private enum class AuthTab { LOGIN, SIGNUP, RESET }

@Composable
fun AuthScreen(
    lang: AppLang,
    needsFirstAdmin: Boolean,
    signupEnabled: Boolean,
    isBusy: Boolean,
    onToggleLang: () -> Unit,
    onSetupFirstAdmin: (String, String, String) -> Unit,
    onLogin: (String, String) -> Unit,
    onSignUp: (String, String, String) -> Unit,
    onRequestReset: (String, (String) -> Unit) -> Unit,
    onCompleteReset: (String, String, String, () -> Unit) -> Unit
) {
    var activeTab by remember { mutableStateOf(AuthTab.LOGIN) }
    var displayName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    // Password reset state
    var resetRequested by remember { mutableStateOf(false) }
    var resetCodeInput by remember { mutableStateOf("") }
    var resetHintCode by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top bar with Brand + Hindi/English switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Page Sathi",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = t(lang, "लैंडिंग पेज + सत्यापित Telegram व Meta ट्रैकिंग", "Landing Pages + Verified Telegram & Meta Tracking"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LanguageSwitchChip(lang = lang, onToggle = onToggleLang)
            }

            // Hero Card with generated 3D editorial illustration
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_pagesathi),
                        contentDescription = t(lang, "Page Sathi परिचय चित्र", "Page Sathi overview banner"),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(164.dp)
                            .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                    )
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusPill(t(lang, "कोई AutoPay नहीं", "No AutoPay"), BadgeTone.SUCCESS)
                            StatusPill(t(lang, "मैनुअल UPI • ₹799/माह", "Manual UPI • ₹799/mo"), BadgeTone.INFO)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = t(
                                lang,
                                "बिना कोडिंग लैंडिंग पेज बनाएं और केवल असली Telegram जॉइन रिक्वेस्ट पर Meta CAPI इवेंट भेजें।",
                                "Build no-code or custom HTML landing pages and send Meta CAPI events only on genuine Telegram join requests."
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (needsFirstAdmin) {
                // Secure First-Admin Setup Flow (no hardcoded admin password!)
                PageSathiCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.AdminPanelSettings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = t(lang, "पहला सुरक्षित एडमिन सेटअप", "Secure First-Admin Setup"),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = t(
                                        lang,
                                        "कोई हार्डकोडेड पासवर्ड नहीं है। अपना मुख्य एडमिन खाता बनाएं — सेटअप होते ही यह लॉक हो जाएगा।",
                                        "No hardcoded admin password exists. Create the initial administrator account — this bootstrap locks automatically after setup."
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            label = { Text(t(lang, "एडमिन का नाम", "Admin Name")) },
                            leadingIcon = { Icon(Icons.Filled.Person, null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("first_admin_name_input")
                        )
                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text(t(lang, "एडमिन ईमेल", "Admin Email")) },
                            leadingIcon = { Icon(Icons.Filled.Email, null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("first_admin_email_input")
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text(t(lang, "मजबूत पासवर्ड (कम से कम 8 अक्षर)", "Strong Password (min 8 chars)")) },
                            leadingIcon = { Icon(Icons.Filled.Lock, null) },
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, "Toggle password")
                                }
                            },
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("first_admin_password_input")
                        )
                        Button(
                            onClick = { onSetupFirstAdmin(email, password, displayName) },
                            enabled = !isBusy && email.isNotBlank() && password.length >= 8,
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("first_admin_submit_button")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            } else {
                                Text(t(lang, "एडमिन खाता बनाएं और शुरू करें", "Initialize Admin Account"))
                            }
                        }
                    }
                }
            } else {
                // Normal Login / Signup / Reset Card
                PageSathiCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        TabRow(
                            selectedTabIndex = when (activeTab) {
                                AuthTab.LOGIN -> 0
                                AuthTab.SIGNUP -> 1
                                AuthTab.RESET -> 2
                            },
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            Tab(
                                selected = activeTab == AuthTab.LOGIN,
                                onClick = { activeTab = AuthTab.LOGIN },
                                text = { Text(t(lang, "लॉगिन", "Sign In")) },
                                modifier = Modifier.testTag("auth_tab_login")
                            )
                            Tab(
                                selected = activeTab == AuthTab.SIGNUP,
                                onClick = { activeTab = AuthTab.SIGNUP },
                                text = { Text(t(lang, "नया खाता", "Sign Up")) },
                                modifier = Modifier.testTag("auth_tab_signup")
                            )
                            Tab(
                                selected = activeTab == AuthTab.RESET,
                                onClick = { activeTab = AuthTab.RESET },
                                text = { Text(t(lang, "रीसेट", "Reset")) },
                                modifier = Modifier.testTag("auth_tab_reset")
                            )
                        }

                        when (activeTab) {
                            AuthTab.LOGIN -> {
                                OutlinedTextField(
                                    value = email,
                                    onValueChange = { email = it },
                                    label = { Text(t(lang, "ईमेल पता", "Email Address")) },
                                    leadingIcon = { Icon(Icons.Filled.Email, null) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("login_email_input")
                                )
                                OutlinedTextField(
                                    value = password,
                                    onValueChange = { password = it },
                                    label = { Text(t(lang, "पासवर्ड", "Password")) },
                                    leadingIcon = { Icon(Icons.Filled.Lock, null) },
                                    trailingIcon = {
                                        IconButton(onClick = { showPassword = !showPassword }) {
                                            Icon(if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, "Toggle password")
                                        }
                                    },
                                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("login_password_input")
                                )
                                Button(
                                    onClick = { onLogin(email, password) },
                                    enabled = !isBusy && email.isNotBlank() && password.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("login_submit_button")
                                ) {
                                    Text(t(lang, "लॉगिन करें", "Sign In"))
                                }
                                TextButton(
                                    onClick = { activeTab = AuthTab.RESET },
                                    modifier = Modifier.align(Alignment.End)
                                ) {
                                    Text(t(lang, "पासवर्ड भूल गए?", "Forgot password?"))
                                }
                            }

                            AuthTab.SIGNUP -> {
                                if (!signupEnabled) {
                                    StatusPill(t(lang, "साइन-अप एडमिन द्वारा बंद किया गया है", "Signups are currently disabled by admin"), BadgeTone.WARNING)
                                }
                                OutlinedTextField(
                                    value = displayName,
                                    onValueChange = { displayName = it },
                                    label = { Text(t(lang, "आपका नाम", "Your Name")) },
                                    leadingIcon = { Icon(Icons.Filled.Person, null) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("signup_name_input")
                                )
                                OutlinedTextField(
                                    value = email,
                                    onValueChange = { email = it },
                                    label = { Text(t(lang, "ईमेल पता", "Email Address")) },
                                    leadingIcon = { Icon(Icons.Filled.Email, null) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("signup_email_input")
                                )
                                OutlinedTextField(
                                    value = password,
                                    onValueChange = { password = it },
                                    label = { Text(t(lang, "पासवर्ड (न्यूनतम 8 अक्षर)", "Password (min 8 chars)")) },
                                    leadingIcon = { Icon(Icons.Filled.Lock, null) },
                                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("signup_password_input")
                                )
                                Button(
                                    onClick = { onSignUp(email, password, displayName) },
                                    enabled = !isBusy && signupEnabled && email.isNotBlank() && password.length >= 8,
                                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("signup_submit_button")
                                ) {
                                    Text(t(lang, "निजी वर्कस्पेस बनाएं", "Create Private Workspace"))
                                }
                            }

                            AuthTab.RESET -> {
                                OutlinedTextField(
                                    value = email,
                                    onValueChange = { email = it },
                                    label = { Text(t(lang, "पंजीकृत ईमेल", "Registered Email")) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (!resetRequested) {
                                    Button(
                                        onClick = {
                                            onRequestReset(email) { hint ->
                                                resetHintCode = hint
                                                resetRequested = true
                                            }
                                        },
                                        enabled = email.isNotBlank(),
                                        modifier = Modifier.fillMaxWidth().height(48.dp)
                                    ) {
                                        Text(t(lang, "रीसेट कोड प्राप्त करें", "Request Reset Code"))
                                    }
                                } else {
                                    if (resetHintCode.isNotBlank()) {
                                        Text(
                                            text = t(lang, "ईमेल सेवा सेट नहीं है — आपका रीसेट कोड: $resetHintCode", "Email not configured — Reset Code: $resetHintCode"),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    OutlinedTextField(
                                        value = resetCodeInput,
                                        onValueChange = { resetCodeInput = it },
                                        label = { Text(t(lang, "6-अंकों का कोड", "6-Digit Code")) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = newPassword,
                                        onValueChange = { newPassword = it },
                                        label = { Text(t(lang, "नया पासवर्ड (8+ अक्षर)", "New Password (8+ chars)")) },
                                        visualTransformation = PasswordVisualTransformation(),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { resetRequested = false },
                                            modifier = Modifier.weight(1f)
                                        ) { Text(t(lang, "वापस", "Back")) }
                                        Button(
                                            onClick = {
                                                onCompleteReset(email, resetCodeInput, newPassword) {
                                                    resetRequested = false
                                                    activeTab = AuthTab.LOGIN
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) { Text(t(lang, "पासवर्ड बदलें", "Update Password")) }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Independent platform disclaimer
            Text(
                text = PageSathiCopy.disclaimer(lang),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
    }
}
