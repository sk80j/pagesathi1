package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.AppSettingsEntity
import com.example.data.db.UserEntity
import com.example.i18n.AppLang
import com.example.i18n.PageSathiCopy
import com.example.i18n.t
import com.example.ui.components.LanguageSwitchChip
import com.example.ui.components.PageSathiCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacySettingsScreen(
    lang: AppLang,
    user: UserEntity,
    settings: AppSettingsEntity,
    darkMode: Boolean,
    onBack: () -> Unit,
    onToggleLang: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onPurgeOldData: (Int) -> Unit,
    onLogout: () -> Unit
) {
    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(t(lang, "प्राइवेसी, नियम और खाता सेटिंग्स", "Privacy, Terms & Account")) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                PageSathiCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(t(lang, "खाता और भाषा वरीयता", "Account & Language Preference"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("${user.displayName} • ${user.email} (${user.role})", style = MaterialTheme.typography.bodySmall)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(t(lang, "इंटरफ़ेस भाषा (सहेजी जाती है)", "Interface Language (Saved)"))
                            LanguageSwitchChip(lang = lang, onToggle = onToggleLang)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(t(lang, "डार्क थीम", "Dark Theme"))
                            Switch(checked = darkMode, onCheckedChange = { onToggleDarkMode() })
                        }
                    }
                }
            }

            item {
                PageSathiCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(t(lang, "प्राइवेसी नीति (Privacy Policy)", "Privacy Policy"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (lang == AppLang.HI) settings.privacyTextHi else settings.privacyTextEn,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = PageSathiCopy.disclaimer(lang),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                PageSathiCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(t(lang, "सेवा की शर्तें और डेटा रिटेंशन", "Terms & Data Retention Controls"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = t(
                                lang,
                                "• सभी भुगतान मैनुअल UPI द्वारा हैं; कोई AutoPay या ऑटो-डेबिट नहीं है।\n• प्लान समाप्त होने पर आपके पेज और डेटा सुरक्षित रहते हैं।\n• रिटेंशन अवधि: ${settings.dataRetentionDays} दिन।",
                                "• All paid plans use manual UPI only; no AutoPay or automatic debit.\n• Your pages and data remain preserved if a plan expires.\n• Configured retention window: ${settings.dataRetentionDays} days."
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedButton(
                            onClick = { onPurgeOldData(settings.dataRetentionDays) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.DeleteSweep, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(t(lang, "${settings.dataRetentionDays} दिन से पुराना ट्रैकिंग डेटा हटाएं", "Purge Tracking Data Older Than ${settings.dataRetentionDays}d"))
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = onLogout,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().testTag("settings_logout_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(t(lang, "लॉगआउट करें", "Sign Out"))
                }
            }
        }
    }
}
