package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.AppSettingsEntity
import com.example.data.db.ManualPaymentEntity
import com.example.data.db.PaymentStatus
import com.example.data.db.PlanEntity
import com.example.data.repo.EffectiveEntitlement
import com.example.i18n.AppLang
import com.example.i18n.PageSathiCopy
import com.example.i18n.t
import com.example.ui.components.BadgeTone
import com.example.ui.components.Icon3DBadge
import com.example.ui.components.PageSathiCard
import com.example.ui.components.SetupRequiredNotice
import com.example.ui.components.StatusPill
import com.example.ui.components.UpiQrCodeView
import com.example.ui.components.formatShortDate
import com.example.ui.components.formatTimestamp
import com.example.util.UpiQrHelper

@Composable
fun BillingScreen(
    lang: AppLang,
    workspaceId: Long,
    settings: AppSettingsEntity,
    plans: List<PlanEntity>,
    entitlement: EffectiveEntitlement?,
    payments: List<ManualPaymentEntity>,
    onSubmitPayment: (Long, String, String, String?, () -> Unit) -> Unit,
    onCopiedHint: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var selectedPlanForPay by remember { mutableStateOf<PlanEntity?>(null) }
    var refNote by remember(selectedPlanForPay?.id) {
        mutableStateOf("PS-${workspaceId}-${System.currentTimeMillis().toString().takeLast(6)}")
    }
    var utrInput by remember { mutableStateOf("") }
    var proofUri by remember { mutableStateOf<String?>(null) }

    // Zero-permission Android Photo Picker (Google Play Policy compliant!)
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) proofUri = uri.toString()
    }

    val activePlans = plans.filter { it.active && !it.archived }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Active Plan & Zero-AutoPay Transparency Card
        item {
            PageSathiCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon3DBadge(R.drawable.img_icon_3d_upi, "UPI Billing", size = 48.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = t(lang, "प्लान और मैनुअल UPI बिलिंग", "Plans & Manual UPI Billing"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = t(
                                    lang,
                                    "वर्तमान प्लान: ${entitlement?.plan?.nameHi ?: "फ्री प्लान"} • वैधता: ${formatShortDate(entitlement?.expiresAt)}",
                                    "Current Plan: ${entitlement?.plan?.nameEn ?: "Free Plan"} • Expires: ${formatShortDate(entitlement?.expiresAt)}"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(PageSathiCopy.noAutoPayNotice(lang), style = MaterialTheme.typography.bodySmall)
                    Text(
                        PageSathiCopy.neverSharePinNotice(lang),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }

        // Plans catalog (Free + Starter ₹799/mo + any Admin custom plans)
        items(activePlans, key = { it.id }) { plan ->
            val isCurrent = entitlement?.plan?.id == plan.id && entitlement.isExpired == false && entitlement.isRevoked == false
            PageSathiCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (lang == AppLang.HI) plan.nameHi else plan.nameEn,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (plan.priceInr == 0) t(lang, "₹0 / हमेशा मुफ़्त", "₹0 / Free")
                                else t(lang, "₹${plan.priceInr} / ${plan.durationDays} दिन (मैनुअल UPI)", "₹${plan.priceInr} / ${plan.durationDays} days (Manual UPI)"),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (isCurrent) {
                            StatusPill(t(lang, "सक्रिय", "Active"), BadgeTone.SUCCESS)
                        }
                    }
                    Text(
                        text = if (lang == AppLang.HI) plan.descriptionHi else plan.descriptionEn,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = t(
                            lang,
                            "• ${plan.maxPages} लैंडिंग पेज  • ${plan.maxSmartTrackingSlots} Smart Tracking स्लॉट  • ${plan.analyticsDays} दिन एनालिटिक्स  • CSV: ${if (plan.csvExportEnabled) "हाँ" else "नहीं"}",
                            "• ${plan.maxPages} landing pages  • ${plan.maxSmartTrackingSlots} Smart Tracking slot(s)  • ${plan.analyticsDays}d analytics  • CSV: ${if (plan.csvExportEnabled) "Yes" else "No"}"
                        ),
                        style = MaterialTheme.typography.labelMedium
                    )
                    if (plan.priceInr > 0) {
                        Button(
                            onClick = { selectedPlanForPay = plan },
                            modifier = Modifier.fillMaxWidth().testTag("select_plan_pay_${plan.code}")
                        ) {
                            Text(t(lang, "UPI QR से ₹${plan.priceInr} भुगतान करें", "Pay ₹${plan.priceInr} via Manual UPI"))
                        }
                    }
                }
            }
        }

        // Manual UPI QR & UTR Submission Panel
        selectedPlanForPay?.let { plan ->
            item {
                PageSathiCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = t(lang, "${plan.nameHi} — ₹${plan.priceInr} मैनुअल UPI भुगतान", "${plan.nameEn} — ₹${plan.priceInr} Manual UPI Payment"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        if (settings.upiVpa.isBlank()) {
                            SetupRequiredNotice(
                                title = PageSathiCopy.setupRequired(lang),
                                instructions = t(
                                    lang,
                                    "एडमिन ने अभी तक UPI ID (VPA) और पेई नाम कॉन्फ़िगर नहीं किया है। एडमिन पैनल > Payments & UPI में जाकर UPI ID सेट करें।",
                                    "Admin has not configured the payee UPI ID (VPA) yet. Configure UPI settings in Admin Panel → Payments & UPI."
                                )
                            )
                        } else {
                            val upiUri = remember(settings.upiVpa, settings.payeeName, plan.priceInr, refNote) {
                                UpiQrHelper.buildUpiPaymentUri(settings.upiVpa, settings.payeeName, plan.priceInr, refNote)
                            }

                            UpiQrCodeView(upiUri = upiUri, size = 210.dp)

                            if (settings.upiQrUri.isNotBlank()) {
                                Text(
                                    text = t(lang, "एडमिन द्वारा अपलोड किया गया बैकअप UPI QR:", "Admin uploaded backup UPI QR:"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                AsyncImage(
                                    model = settings.upiQrUri,
                                    contentDescription = t(lang, "एडमिन UPI QR छवि", "Admin UPI QR image"),
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(160.dp)
                                )
                            }

                            Text(
                                text = "${settings.payeeName.ifBlank { "Page Sathi" }} • ${settings.upiVpa}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = t(lang, "रेफ़रेंस नोट: $refNote", "Reference Note: $refNote"),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = if (lang == AppLang.HI) settings.paymentInstructionsHi else settings.paymentInstructionsEn,
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (settings.supportContact.isNotBlank()) {
                                Text(
                                    text = t(lang, "सपोर्ट संपर्क: ${settings.supportContact}", "Support Contact: ${settings.supportContact}"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(upiUri))
                                        runCatching { context.startActivity(intent) }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(t(lang, "UPI ऐप खोलें", "Open UPI App"))
                                }
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(settings.upiVpa))
                                        onCopiedHint()
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.ContentCopy, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(t(lang, "UPI ID कॉपी", "Copy UPI ID"))
                                }
                            }

                            OutlinedTextField(
                                value = utrInput,
                                onValueChange = { utrInput = it },
                                label = { Text(t(lang, "UPI UTR / ट्रांज़ैक्शन रेफ़रेंस ID *", "UPI UTR / Transaction Reference ID *")) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("billing_utr_input")
                            )

                            OutlinedButton(
                                onClick = {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.PhotoLibrary, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (proofUri != null) t(lang, "भुगतान स्क्रीनशॉट चुना गया ✓", "Payment screenshot attached ✓")
                                    else t(lang, "भुगतान प्रमाण अपलोड करें (वैकल्पिक)", "Attach Payment Proof (Optional)")
                                )
                            }

                            Text(
                                text = t(
                                    lang,
                                    "ध्यान दें: सबमिट करने पर स्थिति 'Pending' रहेगी। एडमिन द्वारा सत्यापन व स्वीकृति के बाद ही प्लान सक्रिय होगा।",
                                    "Note: Submitting keeps status as 'Pending'. Plan activates ONLY after manual admin approval."
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Button(
                                onClick = {
                                    onSubmitPayment(plan.id, refNote, utrInput, proofUri) {
                                        utrInput = ""
                                        proofUri = null
                                        selectedPlanForPay = null
                                    }
                                },
                                enabled = utrInput.trim().length >= 6,
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("billing_submit_payment_btn")
                            ) {
                                Text(t(lang, "सत्यापन के लिए UTR सबमिट करें", "Submit Payment for Admin Review"))
                            }
                        }
                    }
                }
            }
        }

        // Payment & Plan History
        item {
            Text(
                text = t(lang, "भुगतान इतिहास", "Payment History"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (payments.isEmpty()) {
            item {
                PageSathiCard {
                    Text(
                        text = t(lang, "अभी तक कोई भुगतान सबमिट नहीं किया गया है।", "No manual UPI payments submitted yet."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(payments, key = { it.id }) { pay ->
                val tone = when (pay.status) {
                    PaymentStatus.APPROVED -> BadgeTone.SUCCESS
                    PaymentStatus.PENDING -> BadgeTone.WARNING
                    else -> BadgeTone.ERROR
                }
                PageSathiCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("₹${pay.amountInr} • UTR: ${pay.utrReference}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            StatusPill(pay.status, tone)
                        }
                        Text("Ref: ${pay.referenceNote} • ${formatTimestamp(pay.createdAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (pay.status == PaymentStatus.REJECTED && !pay.rejectionReason.isNullOrBlank()) {
                            HorizontalDivider()
                            Text(
                                text = t(lang, "अस्वीकृति का कारण: ${pay.rejectionReason}", "Rejection reason: ${pay.rejectionReason}"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}
