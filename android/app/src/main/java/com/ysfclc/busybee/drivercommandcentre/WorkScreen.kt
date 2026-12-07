package com.ysfclc.busybee.drivercommandcentre

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.Date
import java.util.Locale

private enum class WorkSection { INBOX, TRIPS, ACTIVITY }
private enum class TripFilter(val label: String) { ALL("All"), COMPLETED("Completed"), ACTIVE("Active"), CANCELLED("Cancelled") }
private enum class ActivityFilter(val label: String) {
    ALL("All"), OFFERS("Offers"), TRIPS("Trips"), PAYOUTS("Payouts"),
    ADJUSTMENTS("Adjustments"), OBSERVATIONS("Observations"), NOTIFICATIONS("Notifications")
}

private sealed interface WorkActivity {
    val key: String
    val timestamp: Long
    data class Record(val value: DriverRecord) : WorkActivity {
        override val key = "record-${value.id}"
        override val timestamp = value.occurredAt?.let(::parseTimestamp) ?: 0L
    }
    data class Offer(val value: DriverOffer) : WorkActivity {
        override val key = "offer-${value.id}"
        override val timestamp = value.capturedAt
    }
    data class Observation(val value: NativeDriverObservation) : WorkActivity {
        override val key = "observation-${value.id}"
        override val timestamp = value.capturedAt
    }
    data class Notice(val value: CapturedNotice) : WorkActivity {
        override val key = "notice-${value.id}"
        override val timestamp = value.capturedAt
    }
}

@Composable
fun WorkScreen(
    offers: List<DriverOffer>,
    observations: List<NativeDriverObservation>,
    notices: List<CapturedNotice>,
    history: List<DriverRecord>,
    workspace: DriverWorkspaceSnapshot,
    rankedOffers: List<RankedOffer> = emptyList(),
    unrankedCurrencyCount: Int = 0,
    loadError: String? = null,
    onRetry: () -> Unit = {},
    onOpenOffer: (String) -> Unit,
    onSkipOffer: (Long) -> Unit,
    onReviewObservation: (NativeDriverObservation) -> Unit,
    onDiscardObservation: (Long) -> Unit
) {
    val colors = LocalBusyBeeColors.current
    var section by remember { mutableStateOf(WorkSection.INBOX) }
    var query by remember { mutableStateOf("") }
    var tripFilter by remember { mutableStateOf(TripFilter.ALL) }
    var activityFilter by remember { mutableStateOf(ActivityFilter.ALL) }
    var confirmSkip by remember { mutableStateOf<Long?>(null) }
    var confirmDelete by remember { mutableStateOf<Long?>(null) }

    val nowEpochMs = workspace.generatedAtEpochMs
    val livePendingOffers = workspace.freshOffers
    val earlierPendingOffers = workspace.staleOffers
    val providerActivity = workspace.providerActivity
    val trips = history.filter { it.type.lowercase(Locale.ROOT) in TRIP_TYPES }
    val normalizedQuery = query.trim().lowercase(Locale.ROOT)

    if (confirmSkip != null) {
        AlertDialog(
            onDismissRequest = { confirmSkip = null },
            title = { Text("Mark offer as skipped?") },
            text = { Text("This changes the offer status to Skipped. It does not accept or decline the ride with the provider.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmSkip?.let(onSkipOffer)
                    confirmSkip = null
                }) { Text("Mark skipped") }
            },
            dismissButton = { TextButton(onClick = { confirmSkip = null }) { Text("Keep offer") } }
        )
    }

    if (confirmDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete captured evidence?") },
            text = { Text("This permanently removes this observation from BusyBee on this device. It will not be converted into a trip or offer.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete?.let(onDiscardObservation)
                    confirmDelete = null
                }, colors = ButtonDefaults.textButtonColors(contentColor = colors.danger)) {
                    Text("Delete evidence")
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } }
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().background(colors.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = BusyBeeLayout.contentMaxWidth)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = BusyBeeSpace.screenGutter, vertical = BusyBeeSpace.x5)
        ) {
            Text("Work", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
            Spacer(Modifier.height(BusyBeeSpace.x1))
            Text(
                "Your offers, trips and captured activity.",
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textSecondary
            )
            Spacer(Modifier.height(BusyBeeSpace.x4))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceSunken, BusyBeeShape.largeCard)
                    .padding(BusyBeeSpace.x1),
                horizontalArrangement = Arrangement.spacedBy(BusyBeeSpace.x1)
            ) {
                WorkTab("Inbox", livePendingOffers.size + observations.size + providerActivity.size, section == WorkSection.INBOX, Modifier.weight(1f)) { section = WorkSection.INBOX }
                WorkTab("Trips", trips.size, section == WorkSection.TRIPS, Modifier.weight(1f)) { section = WorkSection.TRIPS }
                WorkTab("Activity", history.size + offers.size + observations.size + notices.size, section == WorkSection.ACTIVITY, Modifier.weight(1f)) { section = WorkSection.ACTIVITY }
            }
            Spacer(Modifier.height(BusyBeeSpace.x3))
            WorkspaceContextStrip(workspace)
        }

        if (loadError != null) {
            ErrorBanner(loadError, onRetry)
        }

        when (section) {
            WorkSection.INBOX -> {
                val filteredOffers = livePendingOffers.filter {
                    normalizedQuery.isBlank() || listOf(it.platform, it.pickup, it.destination, it.source).any { value -> value.lowercase(Locale.ROOT).contains(normalizedQuery) }
                }
                val filteredEarlierOffers = earlierPendingOffers.filter {
                    normalizedQuery.isBlank() || listOf(it.platform, it.pickup, it.destination, it.source).any { value -> value.lowercase(Locale.ROOT).contains(normalizedQuery) }
                }
                val filteredObservations = observations.filter {
                    normalizedQuery.isBlank() || listOf(it.platform, it.screenType, it.visibleText).any { value -> value.lowercase(Locale.ROOT).contains(normalizedQuery) }
                }
                val filteredNotices = notices.filter {
                    normalizedQuery.isBlank() || listOf(it.platform, it.title, it.body).any { value -> value.lowercase(Locale.ROOT).contains(normalizedQuery) }
                }
                val filteredProviderActivity = providerActivity.filter { state ->
                    normalizedQuery.isBlank() || buildString {
                        append(state.providerLabel)
                        listOfNotNull(state.latestOfferEvent,state.latestTripEvent).forEach { event ->
                            append(" ")
                            append(ProviderJourneyStateReducer.statusLabel(event,ProviderJourneyStateReducer.isFresh(event,System.currentTimeMillis())))
                            append(" ")
                            append(ProviderJourneyStateReducer.detailLabel(event))
                            append(" ")
                            append(ProviderJourneyStateReducer.sourceLabel(event))
                        }
                    }.lowercase(Locale.ROOT).contains(normalizedQuery)
                }
                WorkListFrame {
                    item { SearchBox(query, { query = it }, "Search offers, provider status and captured evidence") }
                    if (normalizedQuery.isBlank() && livePendingOffers.isNotEmpty()) {
                        item {
                            OfferComparisonPanel(
                                rankedOffers = rankedOffers,
                                unrankedCurrencyCount = unrankedCurrencyCount,
                                pendingCount = livePendingOffers.size
                            )
                        }
                    }
                    if (filteredProviderActivity.isNotEmpty()) {
                        sectionHeading("Provider status · observed", filteredProviderActivity.size)
                        items(filteredProviderActivity, key = { "provider-state-${it.provider.name}" }) { state ->
                            ProviderActivityCard(state, onOpenProvider = onOpenOffer)
                        }
                    }
                    if (filteredObservations.isNotEmpty()) {
                        sectionHeading("Needs review", filteredObservations.size)
                        items(filteredObservations, key = { "inbox-observation-${it.id}" }) { observation ->
                            ObservationCard(observation, onReviewObservation) { confirmDelete = observation.id }
                        }
                    }
                    if (filteredOffers.isNotEmpty()) {
                        sectionHeading("Live offers", filteredOffers.size)
                        items(filteredOffers, key = { "inbox-offer-${it.id}" }) { offer ->
                            OfferCard(offer, onOpenOffer) { confirmSkip = offer.id }
                        }
                    }
                    if (filteredEarlierOffers.isNotEmpty()) {
                        sectionHeading("Earlier offers · stored, not live", filteredEarlierOffers.size)
                        items(filteredEarlierOffers, key = { "inbox-earlier-offer-${it.id}" }) { offer ->
                            OfferCard(offer, onOpenOffer) { confirmSkip = offer.id }
                        }
                    }
                    if (filteredNotices.isNotEmpty()) {
                        sectionHeading("Notifications · evidence only", filteredNotices.size)
                        items(filteredNotices, key = { "inbox-notice-${it.id}" }) { notice -> NoticeCard(notice) }
                    }
                    if (filteredObservations.isEmpty() && filteredOffers.isEmpty() && filteredEarlierOffers.isEmpty() && filteredNotices.isEmpty() && filteredProviderActivity.isEmpty()) {
                        item {
                            EmptyState(
                                if (normalizedQuery.isBlank()) "Inbox clear" else "No matching items",
                                if (normalizedQuery.isBlank()) "New offers and captured evidence will appear here. Unknown screens stay unclassified until you review them."
                                else "Try another search. Nothing has been changed or removed.",
                                "Inbox"
                            )
                        }
                    }
                }
            }
            WorkSection.TRIPS -> {
                val filteredTrips = trips.filter { record ->
                    val status = record.status.orEmpty().lowercase(Locale.ROOT)
                    val matchesStatus = when (tripFilter) {
                        TripFilter.ALL -> true
                        TripFilter.COMPLETED -> status.contains("complete") || record.type.equals("completed_trip", true)
                        TripFilter.ACTIVE -> status.contains("active") || status.contains("started")
                        TripFilter.CANCELLED -> status.contains("cancel")
                    }
                    val matchesQuery = normalizedQuery.isBlank() || listOf(record.platform, record.pickup.orEmpty(), record.dropoff.orEmpty(), record.status.orEmpty(), record.raw).any { it.lowercase(Locale.ROOT).contains(normalizedQuery) }
                    matchesStatus && matchesQuery
                }
                WorkListFrame {
                    item { SearchBox(query, { query = it }, "Search trips") }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(BusyBeeSpace.x2)
                        ) {
                            TripFilter.entries.forEach { filter ->
                                FilterChip(
                                    selected = tripFilter == filter,
                                    onClick = { tripFilter = filter },
                                    label = { Text(filter.label) },
                                    modifier = Modifier.defaultMinSize(minHeight = BusyBeeSpace.x8)
                                )
                            }
                        }
                    }
                    if (filteredTrips.isEmpty()) {
                        item {
                            EmptyState(
                                if (normalizedQuery.isBlank() && tripFilter == TripFilter.ALL) "No trips yet" else "No matching trips",
                                "Only records explicitly saved as trips appear here. Offers, payouts and notifications stay separate.",
                                "Trips"
                            )
                        }
                    } else {
                        sectionHeading("Trip records", filteredTrips.size)
                        items(filteredTrips, key = { "trip-${it.id}" }) { record -> TripCard(record) }
                    }
                }
            }
            WorkSection.ACTIVITY -> {
                val feed = remember(history, offers, observations, notices) {
                    buildList {
                        history.forEach { add(WorkActivity.Record(it)) }
                        offers.forEach { add(WorkActivity.Offer(it)) }
                        observations.forEach { add(WorkActivity.Observation(it)) }
                        notices.forEach { add(WorkActivity.Notice(it)) }
                    }.sortedByDescending { it.timestamp }
                }
                val filteredFeed = feed.filter { item ->
                    val matchesFilter = when (activityFilter) {
                        ActivityFilter.ALL -> true
                        ActivityFilter.OFFERS -> item is WorkActivity.Offer ||
                            (item is WorkActivity.Record && item.value.type.equals("offer", true))
                        ActivityFilter.TRIPS -> item is WorkActivity.Record && item.value.type.lowercase(Locale.ROOT) in TRIP_TYPES
                        ActivityFilter.PAYOUTS -> item is WorkActivity.Record && item.value.type.equals("payout", true)
                        ActivityFilter.ADJUSTMENTS -> item is WorkActivity.Record && item.value.type.equals("adjustment", true)
                        ActivityFilter.OBSERVATIONS -> item is WorkActivity.Observation ||
                            (item is WorkActivity.Record && item.value.type.equals("observation", true))
                        ActivityFilter.NOTIFICATIONS -> item is WorkActivity.Notice
                    }
                    val text = when (item) {
                        is WorkActivity.Record -> listOf(item.value.platform, item.value.type, item.value.pickup.orEmpty(), item.value.dropoff.orEmpty(), item.value.raw).joinToString(" ")
                        is WorkActivity.Offer -> listOf(item.value.platform, item.value.pickup, item.value.destination, item.value.status).joinToString(" ")
                        is WorkActivity.Observation -> listOf(item.value.platform, item.value.screenType, item.value.visibleText).joinToString(" ")
                        is WorkActivity.Notice -> listOf(item.value.platform, item.value.title, item.value.body).joinToString(" ")
                    }.lowercase(Locale.ROOT)
                    matchesFilter && (normalizedQuery.isBlank() || text.contains(normalizedQuery))
                }
                WorkListFrame {
                    item { SearchBox(query, { query = it }, "Search activity") }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(BusyBeeSpace.x2)
                        ) {
                            ActivityFilter.entries.forEach { filter ->
                                FilterChip(
                                    selected = activityFilter == filter,
                                    onClick = { activityFilter = filter },
                                    label = { Text(filter.label) },
                                    modifier = Modifier.defaultMinSize(minHeight = BusyBeeSpace.x8)
                                )
                            }
                        }
                    }
                    if (filteredFeed.isEmpty()) {
                        item {
                            EmptyState(
                                if (feed.isEmpty()) "No activity recorded" else "No matching activity",
                                "Saved records, offers and captured evidence will appear here with their original type and source.",
                                "Activity"
                            )
                        }
                    } else {
                        sectionHeading("Recent activity", filteredFeed.size)
                        items(filteredFeed, key = { it.key }) { item ->
                            when (item) {
                                is WorkActivity.Record -> ActivityRecordCard(item.value)
                                is WorkActivity.Offer -> ActivityOfferCard(item.value)
                                is WorkActivity.Observation -> ActivityObservationCard(item.value)
                                is WorkActivity.Notice -> ActivityNoticeCard(item.value)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkTab(label: String, count: Int, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = LocalBusyBeeColors.current
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = BusyBeeSpace.x8)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = "$label tab, ${if (selected) "selected" else "not selected"}" },
        color = if (selected) colors.surfaceRaised else androidx.compose.ui.graphics.Color.Transparent,
        shape = BusyBeeShape.card
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(BusyBeeSpace.x8).padding(horizontal = BusyBeeSpace.x2),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = if (selected) colors.textPrimary else colors.textSecondary, style = MaterialTheme.typography.labelLarge, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
            if (count > 0) {
                Spacer(Modifier.width(BusyBeeSpace.x1))
                Box(
                    modifier = Modifier.background(if (selected) colors.accent else colors.surfaceSunken, CircleShape).padding(horizontal = BusyBeeSpace.x2, vertical = BusyBeeSpace.x1),
                    contentAlignment = Alignment.Center
                ) {
                    Text(count.toString(), color = if (selected) colors.accentContrast else colors.textSecondary, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.WorkListFrame(content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth().widthIn(max = BusyBeeLayout.contentMaxWidth).align(Alignment.CenterHorizontally),
        contentPadding = PaddingValues(
            start = BusyBeeSpace.screenGutter,
            end = BusyBeeSpace.screenGutter,
            top = BusyBeeSpace.x2,
            bottom = BusyBeeSpace.x8
        ),
        verticalArrangement = Arrangement.spacedBy(BusyBeeSpace.x3),
        content = content
    )
}

private fun androidx.compose.foundation.lazy.LazyListScope.sectionHeading(title: String, count: Int) {
    item {
        val colors = LocalBusyBeeColors.current
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = BusyBeeSpace.x2),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            Spacer(Modifier.weight(1f))
            Text(count.toString(), style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        }
    }
}

@Composable
private fun SearchBox(value: String, onValueChange: (String) -> Unit, label: String) {
    val colors = LocalBusyBeeColors.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(label) },
        trailingIcon = {
            if (value.isNotEmpty()) TextButton(onClick = { onValueChange("") }) { Text("Clear") }
        },
        shape = BusyBeeShape.control,
        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.accent,
            unfocusedBorderColor = colors.border,
            focusedLabelColor = colors.accent,
            cursorColor = colors.accent
        )
    )
}

@Composable
private fun ProviderActivityCard(state: ProviderActivityState, onOpenProvider: (String) -> Unit) {
    val colors = LocalBusyBeeColors.current
    val now = System.currentTimeMillis()
    WorkCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(state.providerLabel,style=MaterialTheme.typography.titleMedium,color=colors.textPrimary,fontWeight=FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            StatusPill("EVENT LEDGER",colors.surfaceSunken,colors.textSecondary)
        }
        state.latestOfferEvent?.let { event ->
            ProviderLifecycleEvidenceLine("LATEST OFFER",event,now)
        }
        state.latestTripEvent?.let { event ->
            ProviderLifecycleEvidenceLine("LATEST TRIP",event,now)
        }
        Spacer(Modifier.height(BusyBeeSpace.x2))
        Text(
            "Provider events are source evidence, not ride controls. Offer and trip rows are separate lifecycle lanes; BusyBee does not assume they describe the same ride without a matching provider identifier. Verify the current state in the provider app.",
            style=MaterialTheme.typography.bodySmall,
            color=colors.textSecondary
        )
        Spacer(Modifier.height(BusyBeeSpace.x2))
        OutlinedButton(
            onClick={onOpenProvider(state.providerLabel)},
            modifier=Modifier.fillMaxWidth().defaultMinSize(minHeight=BusyBeeSpace.x8)
        ) { Text("OPEN ${state.providerLabel.uppercase(Locale.ROOT)} APP") }
    }
}

@Composable
private fun ProviderLifecycleEvidenceLine(title:String,event:ProviderEvent,nowEpochMs:Long) {
    val colors=LocalBusyBeeColors.current
    val fresh=ProviderJourneyStateReducer.isFresh(event,nowEpochMs)
    Spacer(Modifier.height(BusyBeeSpace.x3))
    Text(title,style=MaterialTheme.typography.labelLarge,color=colors.textSecondary,fontWeight=FontWeight.SemiBold)
    Spacer(Modifier.height(BusyBeeSpace.x1))
    Text(
        ProviderJourneyStateReducer.statusLabel(event,fresh),
        style=MaterialTheme.typography.titleSmall,
        color=if(fresh)colors.accent else colors.warning,
        fontWeight=FontWeight.SemiBold
    )
    Spacer(Modifier.height(BusyBeeSpace.x1))
    Text(
        ProviderJourneyStateReducer.detailLabel(event),
        style=MaterialTheme.typography.bodyMedium,
        color=colors.textPrimary
    )
    Spacer(Modifier.height(BusyBeeSpace.x1))
    Text(
        "${ProviderJourneyStateReducer.sourceLabel(event)} · ${timeLabel(event.receivedAtEpochMs)} · ${event.completeness.presentFields.size}/${event.completeness.expectedFields.size} fields",
        style=MaterialTheme.typography.labelSmall,
        color=colors.textSecondary
    )
    if(event.completeness.missingFields.isNotEmpty()) {
        Text(
            "NOT PROVIDED: ${event.completeness.missingFields.joinToString()}",
            style=MaterialTheme.typography.labelSmall,
            color=colors.warning
        )
    }
}

@Composable
private fun ObservationCard(value: NativeDriverObservation, onReview: (NativeDriverObservation) -> Unit, onDelete: () -> Unit) {
    val colors = LocalBusyBeeColors.current
    val unscopedLegacy = value.captureScope == "UNSCOPED_LEGACY_FULL_DISPLAY"
    WorkCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusPill(
                if (unscopedLegacy) "Unverified legacy" else "Needs review",
                colors.surfaceSunken,
                colors.warning
            )
            Spacer(Modifier.weight(1f))
            Text(
                if (unscopedLegacy) "Unknown app scope" else value.platform,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary
            )
        }
        Spacer(Modifier.height(BusyBeeSpace.x3))
        Text(
            if (unscopedLegacy) "Full-display capture · source app unknown" else "Unclassified screen evidence",
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary
        )
        Spacer(Modifier.height(BusyBeeSpace.x1))
        Text(
            if (unscopedLegacy) {
                "Content hidden. This legacy capture mirrored the entire display and may contain another app's information. It cannot be used as driver-app evidence."
            } else {
                value.visibleText.take(260)
            },
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textSecondary,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(BusyBeeSpace.x2))
        Text(
            if (unscopedLegacy) "Legacy full-display OCR · " + timeLabel(value.capturedAt)
            else (if (value.sourceType == "ACCESSIBILITY_UI") "Package-filtered live UI text" else "Screen OCR") + " · " + timeLabel(value.capturedAt),
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary
        )
        if (!unscopedLegacy) {
            Text(
                "Parser signal: " + String.format(Locale.ROOT, "%.0f%%", value.parseConfidence * 100) + " · heuristic, verify values",
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary
            )
        }
        Spacer(Modifier.height(BusyBeeSpace.x3))
        Row(horizontalArrangement = Arrangement.spacedBy(BusyBeeSpace.x2)) {
            if (!unscopedLegacy) {
                Button(
                    onClick = { onReview(value) },
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = BusyBeeSpace.x8),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.accentContrast)
                ) { Text("Review details") }
            }
            OutlinedButton(
                onClick = onDelete,
                modifier = if (unscopedLegacy) Modifier.fillMaxWidth().defaultMinSize(minHeight = BusyBeeSpace.x8)
                    else Modifier.defaultMinSize(minHeight = BusyBeeSpace.x8),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = if (unscopedLegacy) colors.danger else colors.textPrimary)
            ) { Text(if (unscopedLegacy) "Delete unverified capture" else "Delete") }
        }
    }
}

@Composable
private fun OfferComparisonPanel(rankedOffers: List<RankedOffer>, unrankedCurrencyCount: Int, pendingCount: Int) {
    val colors = LocalBusyBeeColors.current
    WorkCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("OFFER COMPARISON", style = MaterialTheme.typography.labelLarge, color = colors.accent)
            Spacer(Modifier.weight(1f))
            StatusPill("$pendingCount pending", colors.surfaceSunken, colors.textSecondary)
        }
        if (rankedOffers.isEmpty()) {
            Spacer(Modifier.height(BusyBeeSpace.x2))
            Text("No pending offer currently meets the saved decision rules with a confirmed PLN amount.", style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
        } else {
            val best = rankedOffers.first()
            Spacer(Modifier.height(BusyBeeSpace.x2))
            Text("BEST STORED MATCH", style = MaterialTheme.typography.labelMedium, color = colors.success)
            Text(best.offer.platform, style = MaterialTheme.typography.headlineSmall, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            Text(String.format(Locale.ROOT, "%.1f PLN/hour estimate", best.netPerHour), style = MaterialTheme.typography.titleLarge, color = colors.accent)
            Text(routeLabel(best.offer.pickup, best.offer.destination), style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary)
            Text("Estimated ${String.format(Locale.ROOT, "%.2f PLN", best.estimatedNet)} after the saved per-km vehicle cost · ${String.format(Locale.ROOT, "%.0f min", best.totalMinutes)} including estimated pickup travel", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
            if (rankedOffers.size > 1) {
                Spacer(Modifier.height(BusyBeeSpace.x2))
                Text("OTHER COMPARABLE OFFERS", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                rankedOffers.drop(1).take(3).forEachIndexed { index, score ->
                    Row(modifier = Modifier.fillMaxWidth().padding(top = BusyBeeSpace.x1), verticalAlignment = Alignment.CenterVertically) {
                        Text("${index + 2}. ${score.offer.platform}", color = colors.textPrimary, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.weight(1f))
                        Text(String.format(Locale.ROOT, "%.1f PLN/h", score.netPerHour), color = colors.textPrimary, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        Spacer(Modifier.height(BusyBeeSpace.x2))
        Text("Estimate only: uses the saved PLN/km vehicle-cost assumption and 25 km/h pickup estimate. Platform fees, tax, waiting time and unknown adjustments are excluded. This is a comparison aid, not confirmed profit.", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        if (unrankedCurrencyCount > 0) {
            Text("$unrankedCurrencyCount pending offer(s) have unknown or non-PLN currency and are kept visible below, but are not ranked against PLN vehicle costs.", style = MaterialTheme.typography.labelMedium, color = colors.warning)
        }
    }
}

@Composable
private fun OfferCard(value: DriverOffer, onOpen: (String) -> Unit, onSkip: () -> Unit) {
    val colors = LocalBusyBeeColors.current
    val isLiveCapture = DriverOfferFreshnessPolicy.isFresh(value.capturedAt, System.currentTimeMillis())
    WorkCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusPill(if (isLiveCapture) "Live capture" else "Stored · not live", colors.surfaceSunken, if (isLiveCapture) colors.success else colors.warning)
            Spacer(Modifier.weight(1f))
            Text(value.platform, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        }
        Spacer(Modifier.height(BusyBeeSpace.x3))
        Text(
            listOf(value.pickup.takeIf(String::isNotBlank), value.destination.takeIf(String::isNotBlank)).filterNotNull().joinToString("  →  ").ifBlank { "Route not provided" },
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary
        )
        Spacer(Modifier.height(BusyBeeSpace.x3))
        Row(horizontalArrangement = Arrangement.spacedBy(BusyBeeSpace.x5)) {
            AmountFact("Fare", value.fare)
            AmountFact("Bonus", value.bonus.takeIf { it > 0.0 })
            Column {
                Text("Distance", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                Text(String.format(Locale.ROOT, "%.1f km", value.totalKm), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            }
        }
        Spacer(Modifier.height(BusyBeeSpace.x2))
        Text("${value.currency?.let { "Currency $it" } ?: "Currency not recorded"} · ${String.format(Locale.ROOT, "%.0f min", value.durationMin)} estimated trip", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        Text("Captured ${timeLabel(value.capturedAt)} · ${if (isLiveCapture) "within the live window" else "kept for history"}", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        EvidenceDisclosure(value.source, value.raw)
        Spacer(Modifier.height(BusyBeeSpace.x3))
        Row(horizontalArrangement = Arrangement.spacedBy(BusyBeeSpace.x2)) {
            Button(
                onClick = { onOpen(value.platform) },
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = BusyBeeSpace.x8),
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.accentContrast)
            ) { Text("Open driver app") }
            OutlinedButton(onClick = onSkip, modifier = Modifier.defaultMinSize(minHeight = BusyBeeSpace.x8)) { Text("Skip") }
        }
    }
}

@Composable
private fun AmountFact(label: String, amount: Double?) {
    val colors = LocalBusyBeeColors.current
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        Text(amount?.let { String.format(Locale.ROOT, "%.2f", it) } ?: "Not recorded", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
    }
}

@Composable
private fun NoticeCard(value: CapturedNotice) {
    val colors = LocalBusyBeeColors.current
    WorkCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusPill("Notification · evidence", colors.surfaceSunken, colors.textSecondary)
            Spacer(Modifier.weight(1f))
            Text(value.platform, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        }
        Spacer(Modifier.height(BusyBeeSpace.x2))
        Text(value.title.ifBlank { "Driver app notification" }, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        Spacer(Modifier.height(BusyBeeSpace.x1))
        Text(value.body.take(240), style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary, maxLines = 4, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(BusyBeeSpace.x2))
        Text("Evidence only · ${timeLabel(value.capturedAt)}", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
    }
}

@Composable
private fun TripCard(value: DriverRecord) {
    val colors = LocalBusyBeeColors.current
    WorkCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusPill(recordTypeLabel(value.type), colors.surfaceSunken, colors.textPrimary)
            Spacer(Modifier.weight(1f))
            Text(value.platform, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        }
        Spacer(Modifier.height(BusyBeeSpace.x2))
        Text(routeLabel(value), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        Spacer(Modifier.height(BusyBeeSpace.x2))
        Row(horizontalArrangement = Arrangement.spacedBy(BusyBeeSpace.x4)) {
            MoneyFact("Gross", value.gross, value.currency)
            MoneyFact("Fees", value.fees, value.currency)
            MoneyFact("Bonus", value.bonus, value.currency)
        }
        Spacer(Modifier.height(BusyBeeSpace.x2))
        Text(
            listOfNotNull(value.distanceKm?.let { String.format(Locale.ROOT, "%.1f km", it) }, value.durationMinutes?.let { String.format(Locale.ROOT, "%.0f min", it) }, value.status?.takeIf(String::isNotBlank)).joinToString(" · ").ifBlank { "Trip details incomplete" },
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary
        )
        Text(value.occurredAt ?: "Date not supplied", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        EvidenceDisclosure(value.sourceName, value.raw)
    }
}

@Composable
private fun MoneyFact(label: String, value: Double?, currency: String) {
    val colors = LocalBusyBeeColors.current
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        Text(
            value?.let { String.format(Locale.ROOT, "%.2f", it) } ?: "Unknown",
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textPrimary
        )
        Text(currencyLabel(currency), style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
    }
}

@Composable
private fun ActivityRecordCard(value: DriverRecord) {
    val colors = LocalBusyBeeColors.current
    WorkCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusPill(recordTypeLabel(value.type), colors.info, colors.accentContrast)
            Spacer(Modifier.weight(1f))
            Text(value.platform, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        }
        Spacer(Modifier.height(BusyBeeSpace.x2))
        Text(routeLabel(value), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        Spacer(Modifier.height(BusyBeeSpace.x1))
        Text(
            when (value.type.lowercase(Locale.ROOT)) {
                "observation" -> "Source observation · no financial event confirmed"
                "payout" -> "Payout · ${moneyLabel(value.gross, value.currency)}"
                "adjustment" -> "Earnings adjustment · ${moneyLabel(value.gross, value.currency)}"
                "offer" -> "Saved offer record · no trip revenue inferred"
                else -> "Gross ${moneyLabel(value.gross, value.currency)} · fees ${moneyLabel(value.fees, value.currency)} · bonus ${moneyLabel(value.bonus, value.currency)}"
            },
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textSecondary
        )
        Text(value.occurredAt ?: "Date not supplied", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        EvidenceDisclosure(value.sourceName, value.raw)
    }
}

@Composable
private fun ActivityOfferCard(value: DriverOffer) {
    val colors = LocalBusyBeeColors.current
    WorkCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusPill("Offer · ${value.status}", colors.surfaceSunken, colors.warning)
            Spacer(Modifier.weight(1f))
            Text(value.platform, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        }
        Spacer(Modifier.height(BusyBeeSpace.x2))
        Text(routeLabel(value.pickup, value.destination), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        val bonusText=value.bonus.takeIf { it > 0.0 }?.let { String.format(Locale.ROOT, "%.2f", it) } ?: "not recorded"
        Text("Fare ${String.format(Locale.ROOT, "%.2f", value.fare)} · bonus $bonusText · currency unknown", style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary)
        if (value.bonus == 0.0) {
            Text("The legacy offer store cannot distinguish a zero bonus from a missing bonus.", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        }
        Text("Captured ${timeLabel(value.capturedAt)}", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        EvidenceDisclosure(value.source, value.raw)
    }
}

@Composable
private fun ActivityObservationCard(value: NativeDriverObservation) {
    val colors = LocalBusyBeeColors.current
    val unscopedLegacy = value.captureScope == "UNSCOPED_LEGACY_FULL_DISPLAY"
    WorkCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusPill(
                if (unscopedLegacy) "Unverified legacy" else "Unclassified evidence",
                colors.surfaceSunken,
                colors.warning
            )
            Spacer(Modifier.weight(1f))
            Text(if (unscopedLegacy) "Unknown app scope" else value.platform, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        }
        Spacer(Modifier.height(BusyBeeSpace.x2))
        Text(
            if (unscopedLegacy) "Content hidden · full-display capture may include another app" else value.visibleText.take(180),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textSecondary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
        Text(timeLabel(value.capturedAt), style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
    }
}

@Composable
private fun ActivityNoticeCard(value: CapturedNotice) {
    val colors = LocalBusyBeeColors.current
    WorkCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusPill("Notification evidence", colors.surfaceSunken, colors.textSecondary)
            Spacer(Modifier.weight(1f))
            Text(value.platform, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        }
        Spacer(Modifier.height(BusyBeeSpace.x2))
        Text(value.title.ifBlank { "Driver app notification" }, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        Text(timeLabel(value.capturedAt), style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
    }
}

@Composable
private fun EmptyState(title: String, message: String, section: String) {
    val colors = LocalBusyBeeColors.current
    WorkCard {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = colors.textPrimary)
        Spacer(Modifier.height(BusyBeeSpace.x2))
        Text(message, style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary)
    }
}

@Composable
private fun ErrorBanner(message: String, onRetry: () -> Unit) {
    val colors = LocalBusyBeeColors.current
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = BusyBeeSpace.screenGutter, vertical = BusyBeeSpace.x2),
        shape = BusyBeeShape.card,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceRaised),
        elevation = CardDefaults.cardElevation(defaultElevation = BusyBeeElevation.none)
    ) {
        Column(Modifier.fillMaxWidth().padding(BusyBeeSpace.x3)) {
            Text("Some Work data could not be loaded", style = MaterialTheme.typography.titleMedium, color = colors.danger)
            Spacer(Modifier.height(BusyBeeSpace.x1))
            Text(message, style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary)
            Spacer(Modifier.height(BusyBeeSpace.x2))
            OutlinedButton(onClick = onRetry, modifier = Modifier.defaultMinSize(minHeight = BusyBeeSpace.x8)) {
                Text("Retry")
            }
        }
    }
}

@Composable
private fun EvidenceDisclosure(source: String, raw: String) {
    val colors = LocalBusyBeeColors.current
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        TextButton(onClick = { expanded = !expanded }, modifier = Modifier.defaultMinSize(minHeight = BusyBeeSpace.x8)) {
            Text(if (expanded) "Hide source evidence" else "View source evidence")
        }
        if (expanded) {
            Column(
                modifier = Modifier.fillMaxWidth().background(colors.surfaceSunken, BusyBeeShape.control).padding(BusyBeeSpace.x3)
            ) {
                Text("Source · ${source.ifBlank { "Not recorded" }}", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                Spacer(Modifier.height(BusyBeeSpace.x1))
                Text(raw.take(800).ifBlank { "No original text was stored." }, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                if (raw.length > 800) {
                    Text("Showing first 800 characters", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun WorkCard(content: @Composable ColumnScope.() -> Unit) {
    val colors = LocalBusyBeeColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = BusyBeeShape.largeCard,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceRaised),
        elevation = CardDefaults.cardElevation(defaultElevation = BusyBeeElevation.none)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(BusyBeeSpace.x4), content = content)
    }
}

@Composable
private fun StatusPill(label: String, background: androidx.compose.ui.graphics.Color, foreground: androidx.compose.ui.graphics.Color) {
    Surface(color = background, shape = BusyBeeShape.pill) {
        Text(label, color = foreground, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = BusyBeeSpace.x3, vertical = BusyBeeSpace.x2))
    }
}

private val TRIP_TYPES = setOf("trip", "ride", "completed_trip")

private fun recordTypeLabel(type: String): String =
    type.replace('_', ' ').replaceFirstChar { it.uppercase(Locale.ROOT) }

private fun routeLabel(value: DriverRecord): String = routeLabel(value.pickup.orEmpty(), value.dropoff.orEmpty())
private fun routeLabel(pickup: String, destination: String): String =
    listOf(pickup.takeIf(String::isNotBlank), destination.takeIf(String::isNotBlank)).filterNotNull().joinToString("  →  ").ifBlank { "Route not recorded" }

private fun currencyLabel(currency: String): String =
    currency.takeIf(::isIso4217CurrencyCode) ?: "Currency unknown"

private fun moneyLabel(value: Double?, currency: String): String =
    value?.let { "${String.format(Locale.ROOT, "%.2f", it)} ${currencyLabel(currency)}" } ?: "unknown"

private fun timeLabel(timestamp: Long): String =
    SimpleDateFormat("HH:mm · dd MMM", Locale.getDefault()).format(Date(timestamp))

private fun parseTimestamp(value: String): Long = try {
    Instant.parse(value).toEpochMilli()
} catch (_: DateTimeParseException) {
    0L
}


@Composable
private fun WorkspaceContextStrip(snapshot: DriverWorkspaceSnapshot) {
    val colors = LocalBusyBeeColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surfaceSunken,
        shape = BusyBeeShape.card
    ) {
        Column(
            modifier = Modifier.padding(horizontal = BusyBeeSpace.x3, vertical = BusyBeeSpace.x2),
            verticalArrangement = Arrangement.spacedBy(BusyBeeSpace.x2)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                WorkspaceMetric("FRESH OFFERS", snapshot.freshOffers.size.toString())
                WorkspaceMetric("TO REVIEW", snapshot.pendingEvidenceReviewCount.toString())
                WorkspaceMetric(
                    "SOURCES",
                    if (snapshot.enabledSourceCount == 0) "—"
                    else "${snapshot.receivingSourceCount}/${snapshot.enabledSourceCount}"
                )
            }
            val providerLine = snapshot.activeProviderTrip?.let {
                "${ProviderJourneyStateReducer.sourceLabel(it)} · ${it.provider.name} TRIP OBSERVED"
            } ?: snapshot.focusedProviderEvent?.let {
                ProviderJourneyStateReducer.statusLabel(
                    it,
                    ProviderJourneyStateReducer.isFresh(it, snapshot.generatedAtEpochMs)
                )
            } ?: "No provider trip observed"
            Text(
                providerLine,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            snapshot.navigation?.let { route ->
                val remainingKm = String.format(Locale.US, "%.1f km left", route.remainingMeters / 1000.0)
                Text(
                    "ROUTE · ${route.destination} · $remainingKm · ${route.phase.name.replace('_', ' ')}",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun WorkspaceMetric(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = LocalBusyBeeColors.current.textSecondary
        )
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            color = LocalBusyBeeColors.current.textPrimary,
            fontWeight = FontWeight.SemiBold
        )
    }
}
