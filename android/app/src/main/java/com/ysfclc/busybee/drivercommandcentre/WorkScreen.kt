package com.ysfclc.busybee.drivercommandcentre

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class WorkScreenColors(
    val background: Color,
    val surface: Color,
    val raised: Color,
    val accent: Color,
    val text: Color,
    val muted: Color,
    val warning: Color,
    val divider: Color,
    val onAccent: Color
)

private enum class WorkSection { INBOX, HISTORY }

@Composable
fun WorkScreen(
    colors: WorkScreenColors,
    offers: List<DriverOffer>,
    observations: List<NativeDriverObservation>,
    notices: List<CapturedNotice>,
    history: List<DriverRecord>,
    onOpenOffer: (String) -> Unit,
    onSkipOffer: (Long) -> Unit,
    onReviewObservation: (NativeDriverObservation) -> Unit,
    onDiscardObservation: (Long) -> Unit
) {
    var section by remember { mutableStateOf(WorkSection.INBOX) }
    val pendingOffers = offers.filter { it.status == "pending" }
    val inboxCount = pendingOffers.size + observations.size

    MaterialTheme {
        Column(
            modifier = Modifier.fillMaxSize().background(colors.background)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 20.dp, bottom = 12.dp)
            ) {
                Text("Work", color = colors.text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Offers, reviews and completed activity — kept separate.",
                    color = colors.muted,
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().background(colors.surface, RoundedCornerShape(16.dp)).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SectionTab(
                        title = "Inbox",
                        selected = section == WorkSection.INBOX,
                        count = inboxCount,
                        colors = colors,
                        modifier = Modifier.weight(1f)
                    ) { section = WorkSection.INBOX }
                    SectionTab(
                        title = "History",
                        selected = section == WorkSection.HISTORY,
                        count = history.size,
                        colors = colors,
                        modifier = Modifier.weight(1f)
                    ) { section = WorkSection.HISTORY }
                }
            }

            if (section == WorkSection.INBOX) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (pendingOffers.isNotEmpty()) {
                        item { GroupHeading("Offers", pendingOffers.size, colors) }
                        items(pendingOffers, key = { "offer-${it.id}" }) { offer ->
                            OfferWorkCard(offer, colors, onOpenOffer, onSkipOffer)
                        }
                    }
                    if (observations.isNotEmpty()) {
                        item { GroupHeading("Needs review", observations.size, colors) }
                        items(observations, key = { "observation-${it.id}" }) { observation ->
                            ObservationWorkCard(observation, colors, onReviewObservation, onDiscardObservation)
                        }
                    }
                    if (notices.isNotEmpty()) {
                        item { GroupHeading("Notifications · evidence only", notices.size, colors) }
                        items(notices, key = { "notice-${it.id}" }) { notice ->
                            NoticeWorkCard(notice, colors)
                        }
                    }
                    if (pendingOffers.isEmpty() && observations.isEmpty() && notices.isEmpty()) {
                        item {
                            EmptyWorkState(
                                title = "You’re clear",
                                message = "New offers and driver-app observations will appear here. Unknown screens stay unclassified until you review them.",
                                colors = colors
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item { GroupHeading("Confirmed and reviewed activity", history.size, colors) }
                    if (history.isEmpty()) {
                        item {
                            EmptyWorkState(
                                title = "No history yet",
                                message = "Trips and other records appear here after they have been reviewed and saved.",
                                colors = colors
                            )
                        }
                    } else {
                        items(history, key = { "record-${it.id}" }) { record ->
                            HistoryWorkCard(record, colors)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTab(
    title: String,
    selected: Boolean,
    count: Int,
    colors: WorkScreenColors,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.height(44.dp).clickable(role = Role.Tab, onClick = onClick),
        color = if (selected) colors.raised else Color.Transparent,
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(title, color = if (selected) colors.text else colors.muted, fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
            if (count > 0) {
                Spacer(Modifier.width(7.dp))
                Box(
                    modifier = Modifier.background(if (selected) colors.accent else colors.surface, CircleShape).padding(horizontal = 7.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(count.toString(), color = if (selected) colors.onAccent else colors.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun GroupHeading(title: String, count: Int, colors: WorkScreenColors) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 2.dp, top = 8.dp, bottom = 1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.weight(1f))
        Text(count.toString(), color = colors.muted, fontSize = 13.sp)
    }
}

@Composable
private fun OfferWorkCard(
    offer: DriverOffer,
    colors: WorkScreenColors,
    onOpenOffer: (String) -> Unit,
    onSkipOffer: (Long) -> Unit
) {
    WorkCard(colors) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TypePill(offer.platform, colors.accent, colors.onAccent)
            Spacer(Modifier.weight(1f))
            Text(String.format(Locale.US, "%.0f min", offer.durationMin), color = colors.muted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            offer.pickup.ifBlank { "Pickup not provided" } + "  →  " + offer.destination.ifBlank { "Destination not provided" },
            color = colors.text,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Column {
                Text("Fare", color = colors.muted, fontSize = 12.sp)
                Text(String.format(Locale.US, "%.2f PLN", offer.fare + offer.bonus), color = colors.text, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text("Total distance", color = colors.muted, fontSize = 12.sp)
                Text(String.format(Locale.US, "%.1f km", offer.totalKm), color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onOpenOffer(offer.platform) },
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
            ) { Text("Open driver app", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
            OutlinedButton(
                onClick = { onSkipOffer(offer.id) },
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) { Text("Skip", color = colors.text) }
        }
        Spacer(Modifier.height(4.dp))
        Text("BusyBee does not accept or decline rides for you.", color = colors.muted, fontSize = 12.sp)
    }
}

@Composable
private fun ObservationWorkCard(
    observation: NativeDriverObservation,
    colors: WorkScreenColors,
    onReview: (NativeDriverObservation) -> Unit,
    onDiscard: (Long) -> Unit
) {
    WorkCard(colors) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TypePill("Unclassified screen", colors.warning, colors.onAccent)
            Spacer(Modifier.weight(1f))
            Text(observation.platform, color = colors.muted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(10.dp))
        Text("Observed, not yet a trip or offer", color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(5.dp))
        Text(observation.visibleText.take(220), color = colors.muted, fontSize = 13.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(8.dp))
        Text(
            "${if (observation.sourceType == "ACCESSIBILITY_UI") "Live screen text" else "Screen OCR"} · ${timeLabel(observation.capturedAt)} · ${String.format(Locale.US, "%.0f%%", observation.parseConfidence * 100)} parser signal",
            color = colors.muted,
            fontSize = 11.sp
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onReview(observation) },
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
            ) { Text("Review details", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
            OutlinedButton(
                onClick = { onDiscard(observation.id) },
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) { Text("Discard", color = colors.text) }
        }
    }
}

@Composable
private fun NoticeWorkCard(notice: CapturedNotice, colors: WorkScreenColors) {
    WorkCard(colors) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TypePill("Notification", colors.surface, colors.text)
            Spacer(Modifier.weight(1f))
            Text(notice.platform, color = colors.muted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(8.dp))
        Text(notice.title.ifBlank { "Driver app notification" }, color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(notice.body.take(200), color = colors.muted, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(7.dp))
        Text("Evidence only · ${timeLabel(notice.capturedAt)}", color = colors.muted, fontSize = 11.sp)
    }
}

@Composable
private fun HistoryWorkCard(record: DriverRecord, colors: WorkScreenColors) {
    WorkCard(colors) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TypePill(record.type.replace('_', ' ').replaceFirstChar { it.uppercase() }, colors.surface, colors.text)
            Spacer(Modifier.weight(1f))
            Text(record.platform, color = colors.muted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(9.dp))
        Text(
            listOfNotNull(record.pickup, record.dropoff).joinToString("  →  ").ifBlank { "Route not recorded" },
            color = colors.text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Gross ${amountLabel(record.gross, record.currency)}  ·  Fees ${amountLabel(record.fees, record.currency)}  ·  Bonus ${amountLabel(record.bonus, record.currency)}",
            color = colors.muted,
            fontSize = 12.sp
        )
        Spacer(Modifier.height(5.dp))
        Text(record.occurredAt ?: "Date not supplied", color = colors.muted, fontSize = 11.sp)
    }
}

@Composable
private fun EmptyWorkState(title: String, message: String, colors: WorkScreenColors) {
    WorkCard(colors) {
        Text(title, color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(message, color = colors.muted, fontSize = 14.sp)
    }
}

@Composable
private fun WorkCard(colors: WorkScreenColors, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = colors.raised),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), content = content)
    }
}

@Composable
private fun TypePill(label: String, background: Color, foreground: Color) {
    Surface(color = background, shape = RoundedCornerShape(50)) {
        Text(label, color = foreground, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
    }
}

private fun amountLabel(value: Double?, currency: String): String =
    value?.let { String.format(Locale.US, "%.2f %s", it, currency) } ?: "unknown"

private fun timeLabel(timestamp: Long): String =
    SimpleDateFormat("HH:mm · dd MMM", Locale.getDefault()).format(Date(timestamp))
