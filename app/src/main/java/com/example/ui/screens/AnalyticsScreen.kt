package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.MetaEventEntity
import com.example.data.db.MetaEventStatuses
import com.example.data.db.PageEntity
import com.example.data.db.TelegramConnectionEntity
import com.example.data.repo.AnalyticsFilter
import com.example.data.repo.AnalyticsSnapshot
import com.example.data.repo.EffectiveEntitlement
import com.example.i18n.AppLang
import com.example.i18n.PageSathiCopy
import com.example.i18n.t
import com.example.ui.components.BadgeTone
import com.example.ui.components.MetricCardWithTooltip
import com.example.ui.components.PageSathiCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.ForestEmerald
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.SaffronPrimary
import com.example.ui.theme.SuccessGreen
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnalyticsScreen(
    lang: AppLang,
    snapshot: AnalyticsSnapshot,
    filter: AnalyticsFilter,
    pages: List<PageEntity>,
    telegramConnections: List<TelegramConnectionEntity>,
    metaEvents: List<MetaEventEntity>,
    entitlement: EffectiveEntitlement?,
    onUpdateFilter: (AnalyticsFilter) -> Unit,
    onRetryMetaEvent: (Long) -> Unit,
    onBuildCsv: () -> String,
    onExportCsv: (Uri, ByteArray, String, String) -> Unit
) {
    val csvAllowed = entitlement?.plan?.csvExportEnabled == true && entitlement.isExpired == false
    val maxAnalyticsDays = entitlement?.plan?.analyticsDays ?: 7
    var campaignInput by remember(filter.campaign) { mutableStateOf(filter.campaign) }
    var utmSourceInput by remember(filter.utmSource) { mutableStateOf(filter.utmSource) }

    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            val bytes = onBuildCsv().toByteArray(Charsets.UTF_8)
            onExportCsv(uri, bytes, "CSV रिपोर्ट डाउनलोड हो गई!", "CSV report exported!")
        }
    }

    val failedMetaEvents = metaEvents.filter { it.status == MetaEventStatuses.FAILED }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Filter Card
        item {
            PageSathiCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(t(lang, "एनालिटिक्स और फ़िल्टर", "Analytics & Filters"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        OutlinedButton(
                            onClick = { csvLauncher.launch("pagesathi_analytics.csv") },
                            enabled = csvAllowed
                        ) {
                            Icon(Icons.Filled.Download, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (csvAllowed) "CSV" else t(lang, "CSV (Starter)", "CSV (Starter)"))
                        }
                    }

                    // Date range chips respecting plan analytics limit
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(7, 14, 30).forEach { days ->
                            FilterChip(
                                selected = filter.daysBack == days,
                                enabled = days <= maxAnalyticsDays,
                                onClick = { onUpdateFilter(filter.copy(daysBack = days)) },
                                label = { Text("${days}d") }
                            )
                        }
                    }

                    // Page filter chips
                    if (pages.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = filter.pageId == null,
                                onClick = { onUpdateFilter(filter.copy(pageId = null)) },
                                label = { Text(t(lang, "सभी पेज", "All Pages")) }
                            )
                            pages.forEach { p ->
                                FilterChip(
                                    selected = filter.pageId == p.id,
                                    onClick = { onUpdateFilter(filter.copy(pageId = p.id)) },
                                    label = { Text(p.name) }
                                )
                            }
                        }
                    }

                    // Telegram Connection filter chips
                    if (telegramConnections.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = filter.telegramConnectionId == null,
                                onClick = { onUpdateFilter(filter.copy(telegramConnectionId = null)) },
                                label = { Text(t(lang, "सभी Telegram", "All Telegram")) }
                            )
                            telegramConnections.forEach { c ->
                                FilterChip(
                                    selected = filter.telegramConnectionId == c.id,
                                    onClick = { onUpdateFilter(filter.copy(telegramConnectionId = c.id)) },
                                    label = { Text(c.name) }
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = campaignInput,
                            onValueChange = {
                                campaignInput = it
                                onUpdateFilter(filter.copy(campaign = it))
                            },
                            label = { Text("UTM Campaign") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = utmSourceInput,
                            onValueChange = {
                                utmSourceInput = it
                                onUpdateFilter(filter.copy(utmSource = it))
                            },
                            label = { Text("UTM Source") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Strictly Separated Funnel Metrics with Hindi/English Tooltips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricCardWithTooltip(
                        label = t(lang, "यूनिक विज़िटर", "Unique Visitors"),
                        value = "${snapshot.uniqueVisitors}",
                        tooltipText = PageSathiCopy.tooltipVisitorsVsClicks(lang),
                        lang = lang,
                        accentColor = ForestEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCardWithTooltip(
                        label = t(lang, "Join बटन क्लिक", "Join Button Clicks"),
                        value = "${snapshot.joinButtonClicks}",
                        tooltipText = PageSathiCopy.tooltipVisitorsVsClicks(lang) + "\n\n" + PageSathiCopy.tooltipClickNotConversion(lang),
                        lang = lang,
                        accentColor = SaffronPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricCardWithTooltip(
                        label = t(lang, "Telegram रीडायरेक्ट", "Telegram Redirects"),
                        value = "${snapshot.telegramRedirects}",
                        tooltipText = PageSathiCopy.tooltipClickNotConversion(lang),
                        lang = lang,
                        accentColor = InfoBlue,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCardWithTooltip(
                        label = t(lang, "प्राप्त Join Requests", "Join Requests Received"),
                        value = "${snapshot.joinRequestsReceived}",
                        tooltipText = PageSathiCopy.tooltipRequestVsMember(lang),
                        lang = lang,
                        accentColor = SuccessGreen,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricCardWithTooltip(
                        label = t(lang, "अप्रूव / पेंडिंग / डिक्लाइन", "Approved / Pend / Decl"),
                        value = "${snapshot.approvedRequests} / ${snapshot.pendingRequests} / ${snapshot.declinedRequests}",
                        tooltipText = PageSathiCopy.tooltipRequestVsMember(lang),
                        lang = lang,
                        accentColor = ForestEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCardWithTooltip(
                        label = t(lang, "कन्फ़र्म चैनल सदस्य", "Confirmed Members"),
                        value = if (snapshot.confirmedMembers > 0) "${snapshot.confirmedMembers}" else t(lang, "सत्यापित नहीं", "Not verified"),
                        tooltipText = PageSathiCopy.tooltipRequestVsMember(lang),
                        lang = lang,
                        accentColor = InfoBlue,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricCardWithTooltip(
                        label = t(lang, "क्लिक → रिक्वेस्ट दर", "Click → Request Rate"),
                        value = snapshot.clickToRequestRatePct?.let { String.format(Locale.US, "%.1f%%", it) } ?: t(lang, "उपलब्ध नहीं", "Unavailable"),
                        tooltipText = PageSathiCopy.tooltipClickNotConversion(lang),
                        lang = lang,
                        accentColor = SaffronPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCardWithTooltip(
                        label = t(lang, "रिक्वेस्ट → अप्रूवल दर", "Request → Approval"),
                        value = snapshot.requestToApprovalRatePct?.let { String.format(Locale.US, "%.1f%%", it) } ?: t(lang, "उपलब्ध नहीं", "Unavailable"),
                        tooltipText = PageSathiCopy.tooltipRequestVsMember(lang),
                        lang = lang,
                        accentColor = ForestEmerald,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Meta CAPI Delivery Pipeline (strictly separate from Telegram requests!)
        item {
            PageSathiCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = t(lang, "Meta CAPI डिलीवरी स्थिति", "Meta CAPI Delivery Pipeline"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill("Queued: ${snapshot.metaQueued}", BadgeTone.NEUTRAL)
                        StatusPill("Sent: ${snapshot.metaSent}", BadgeTone.INFO)
                        StatusPill("Accepted: ${snapshot.metaAccepted}", BadgeTone.SUCCESS)
                        StatusPill("Failed: ${snapshot.metaFailed}", if (snapshot.metaFailed > 0) BadgeTone.ERROR else BadgeTone.NEUTRAL)
                    }
                    Text(
                        text = PageSathiCopy.tooltipMetaDelivery(lang),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Daily Chart (Jetpack Compose Canvas)
        item {
            PageSathiCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = t(lang, "दैनिक गतिविधि चार्ट (क्लिक बनाम सत्यापित रिक्वेस्ट)", "Daily Activity Chart (Clicks vs Verified Requests)"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val maxVal = snapshot.dailySeries.maxOfOrNull { maxOf(it.clicks, it.joinRequests, 1) } ?: 1
                    Canvas(
                        modifier = Modifier.fillMaxWidth().height(150.dp).padding(top = 8.dp)
                    ) {
                        val count = snapshot.dailySeries.size.coerceAtLeast(1)
                        val groupW = size.width / count
                        val barW = (groupW * 0.30f).coerceAtMost(24f)
                        snapshot.dailySeries.forEachIndexed { idx, pt ->
                            val baseX = idx * groupW + groupW * 0.2f
                            val clickH = (pt.clicks.toFloat() / maxVal) * (size.height - 16f)
                            val reqH = (pt.joinRequests.toFloat() / maxVal) * (size.height - 16f)
                            drawRoundRect(
                                color = Color(0xFFEA580C),
                                topLeft = Offset(baseX, size.height - clickH),
                                size = Size(barW, clickH.coerceAtLeast(4f)),
                                cornerRadius = CornerRadius(6f, 6f)
                            )
                            drawRoundRect(
                                color = Color(0xFF15803D),
                                topLeft = Offset(baseX + barW + 6f, size.height - reqH),
                                size = Size(barW, reqH.coerceAtLeast(4f)),
                                cornerRadius = CornerRadius(6f, 6f)
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        snapshot.dailySeries.forEach { d ->
                            Text(d.dayLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Diagnostics: Duplicate, Expired, Invalid, Unmatched updates
        item {
            PageSathiCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = t(lang, "गैर-कन्वर्ज़न डायग्नोस्टिक्स", "Non-Conversion Diagnostics"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill("Duplicate: ${snapshot.duplicateUpdates}", BadgeTone.WARNING)
                        StatusPill("Expired: ${snapshot.expiredUpdates}", BadgeTone.WARNING)
                        StatusPill("Invalid: ${snapshot.invalidUpdates}", BadgeTone.ERROR)
                        StatusPill("Unmatched: ${snapshot.unmatchedUpdates}", BadgeTone.NEUTRAL)
                    }
                }
            }
        }

        // Failed Meta Events Retry Queue
        if (failedMetaEvents.isNotEmpty()) {
            item {
                Text(
                    text = t(lang, "विफल Meta इवेंट्स (सुरक्षित रिट्राई)", "Failed Meta Events (Safe Retry Queue)"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(failedMetaEvents, key = { it.id }) { ev ->
                PageSathiCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("${ev.eventName} • ${ev.eventId}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            StatusPill("Code ${ev.lastErrorCode}", BadgeTone.ERROR)
                        }
                        Text(ev.lastErrorMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        HorizontalDivider()
                        Button(onClick = { onRetryMetaEvent(ev.id) }) {
                            Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(t(lang, "पुनः भेजें (Retry)", "Retry Meta Delivery"))
                        }
                    }
                }
            }
        }
    }
}
