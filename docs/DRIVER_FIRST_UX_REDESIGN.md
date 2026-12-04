# BusyBee — Driver-first product and UX redesign

**Status:** source-audited product direction; implementation not yet started  
**Date:** 2026-12-04  
**Applies to:** Android phone experience, Kraków driver pilot  
**Design principle:** BusyBee should feel like a calm, capable driving companion—not a fleet CRM, admin panel, or analytics console.

This document is based on the current `main` source at `48b7df4ab85d6350c2d0cc837bac3a154c68db85`. It is a redesign brief and acceptance contract, not a claim that the UI has already been redesigned.

## 1. Findings from the current implementation

### 1.1 UI construction and visual language

- `MainActivity.kt` is approximately 2,084 lines / 127 KB and builds the application UI imperatively in one Activity.
- The application uses native `LinearLayout`, `TextView`, `ScrollView`, `Spinner`, and `AlertDialog` construction. The app module currently depends on AppCompat; it does not depend on Jetpack Compose or Material 3.
- The navigation uses five all-caps destinations: MAP, OFFERS, EARNINGS, DRIVER HUB, SOURCES. The map hides both the header and navigation, while secondary workspaces restore them. This makes the app shell change shape depending on the selected screen.
- The shared text helper accepts arbitrary small sizes; the current UI uses many 8–10sp metadata labels and 8.5sp navigation labels. These are too small to carry primary navigation or important status.
- The shared `card()`, `section()`, `label()`, and `action()` helpers encourage repeated vertical card stacks. The screens have become dense, text-heavy workspaces with numerous equal-weight sections.
- The Offers screen combines offer ranking, vehicle settings, Accessibility permission setup, notification permissions, screen-capture setup, provider API disclaimers, manual entry, and notification review.
- Earnings combines financial summary, capture review, vehicle costs, analytics, platform comparisons, time comparisons, and unified activity. These are different user tasks placed in one long scroll.
- Sources is a full navigation destination even though most drivers need to know whether capture is working, not browse a connector inventory every day.

### 1.2 Why this feels like a CRM

The problem is not only the dark palette or card styling. The hierarchy is organised around internal system capabilities and data categories rather than the driver's immediate questions:

1. What is happening now?
2. Is there a new offer worth considering?
3. What work did I complete?
4. How much did I actually earn?
5. Is BusyBee capturing the right information?
6. Is there something I need to take care of with my vehicle or documents?

A driver should not need to understand the difference between Driver Mirror, Offer Desk, Driver Hub, Sources, Provider Bridge, or native capture before getting value.

## 2. Product experience direction

### 2.1 Four top-level destinations

Use four persistent destinations with clear driver language:

| Destination | Driver question | Primary job |
|---|---|---|
| **Drive** | Where am I, and what matters around me? | Full-screen map, route context, current drive state, concise road alerts |
| **Work** | What came in, and what happened? | New offers, captured observations needing review, trips and activity history |
| **Money** | What did I earn and spend? | Today/week/month earnings, fees, bonuses, vehicle costs, confidence/completeness |
| **You** | Is my setup healthy? | Vehicle, documents, reminders, driver groups, capture permissions, source health, privacy |

Do not expose implementation terms such as Provider Bridge, Data Mirror, Command Centre, parser, adapter, or database in primary navigation.

### 2.2 Drive

- Remains the default launch destination and a full-bleed map.
- The map is the main surface, not a dashboard background.
- Keep a compact location/source status and a small set of floating controls.
- Show a single contextual bottom dock for search, route preview, current manoeuvre, or a nearby issue. Do not keep multiple stacked cards on the map.
- A new offer can appear as a temporary, dismissible summary with a clear handoff to the official driver app. Do not show an offer as if it were a route or active trip.
- Detailed route/road information belongs in a bottom sheet. Preserve map camera, active route, and driver marker when opening/closing it.
- Drive mode should be glanceable and low-interaction. Detailed review, settings, and data correction belong in a parked workflow. Do not imply Android Auto certification or safe-to-interact status from a phone UI.

### 2.3 Work

This is the single place for operational events.

Use a simple segmented switch:
- **Inbox** — live offers and observations requiring driver review.
- **History** — accepted/rejected/expired offers, completed trips, payouts, adjustments, and other confirmed events.

Within Inbox, show distinct event types. Do not blend them into one generic offer list.

An offer row/card should answer, at a glance:
- Platform and capture time
- Fare / bonus only when explicitly visible
- Pickup distance and estimated total time only when present or transparently calculated
- Estimated economics with the cost assumption visible
- Missing data marked as unknown, not zero
- One primary action: open the original platform app
- Secondary action: dismiss/archive

A review item should show:
- What BusyBee actually observed
- Which app and source produced it
- When it was observed
- Which fields were extracted and which remain unknown
- Why it was classified as an offer/trip/earnings event
- A clear confirm, correct, classify, or discard action

Do not show permission configuration, screen capture setup, or provider API explanations inside the offer inbox.

### 2.4 Money

Give the driver one clear financial answer first:
- Today and current week, with period selection
- Gross, platform fees, bonuses, and net only when the necessary components are known
- Explicit distinction between confirmed amounts and estimates
- Vehicle operating costs and the assumptions used
- Clear missing-data coverage (for example: trips missing fees or duration)

Use one or two purposeful charts only when they answer a real question. Avoid KPI grids, decorative charts, or a wall of equally weighted metrics. A financial number must never silently mix offers with completed trips.

### 2.5 You

Use grouped, understandable settings:
- Vehicle and running costs
- Documents and reminders
- Driver groups (selected WhatsApp groups only)
- Capture and privacy
- Source health and diagnostics

Capture setup should be a guided, one-time setup flow with a visible status afterward:
- Not set up
- Permission required
- Active
- Paused
- No readable UI exposed
- Last successful observation and source

The driver should not have to revisit a technical source dashboard to know whether capture is working.

## 3. Capture correctness is a product feature

A premium interface cannot compensate for bad classification. The capture system must have a strict evidence pipeline.

### 3.1 Separate the layers

1. **Raw observation** — immutable source evidence: platform/package, source method, capture time, visible text or notification content, and fingerprint.
2. **Candidate event** — a classification hypothesis such as offer, active trip, completed trip, earnings, payout, adjustment, or unknown screen.
3. **Reviewed record** — a driver-confirmed or authorised-API record with corrected fields and provenance.
4. **Reconciled activity** — related observations grouped into one real-world activity only when identity/evidence supports the match.

Never convert a raw observation directly into a financial record merely because it contains words such as `trip`, `pickup`, `accept`, `km`, or a currency amount.

### 3.2 Event taxonomy

Use a typed taxonomy that keeps these distinct:

- `OFFER_RECEIVED`
- `OFFER_UPDATED`
- `OFFER_ACCEPTED`
- `OFFER_REJECTED`
- `OFFER_EXPIRED`
- `TRIP_STARTED`
- `TRIP_UPDATED`
- `TRIP_COMPLETED`
- `TRIP_CANCELLED`
- `EARNINGS_SUMMARY`
- `PAYOUT`
- `EARNINGS_ADJUSTMENT`
- `SOURCE_NOTIFICATION`
- `UNKNOWN_DRIVER_SCREEN`

A screen with unknown meaning remains an observation. It is not a trip or an offer. Classification confidence and field-extraction confidence should be separate; a high-confidence screen type does not prove that the fare, address, or distance is correct.

### 3.3 Adapter strategy

Do not use one global keyword parser as the long-term source of truth for every platform and screen.

Create platform-specific adapters:
- Uber Driver adapter
- Bolt Driver adapter
- Future platform adapters behind the same contract

Each adapter should have:
- Package allowlist and platform identity
- Supported screen/event signatures
- Explicit positive and negative classification examples
- Per-field extraction rules
- Versioned parser/adapter identity
- Confidence and coverage reporting
- Regression fixtures from redacted, driver-provided examples

Generic fallback may retain an observation, but must not assign a financial event type.

### 3.4 Review and reconciliation

- Keep raw observations, candidate events, and confirmed records separate.
- Never overwrite raw evidence when a driver corrects a field.
- Store corrections as reviewed values with provenance and timestamp.
- Unknown values remain null.
- Repeated UI snapshots must be deduplicated without losing meaningful state transitions.
- Notifications are a secondary signal and should be correlated with, not blindly duplicated as, UI observations.
- Do not infer a trip merely because an offer disappeared.
- Do not infer acceptance from a button label or a notification containing the word "accept".
- Do not count offers as trips or earnings.

### 3.5 Existing storage correction

The current production source contains three SQLite database helpers:
- `busybee_command_centre.db`
- `busybee_driver_mirror.db`
- `busybee_native_app_capture.db` (the native observation/review queue)

The current README and state checkpoint describe two production stores but do not account for the capture queue database. PR #29 proposes another database, `busybee_driver_activity.db`, which would make four. Before any database consolidation, explicitly document ownership, lifecycle, migration, backup, retention, and recovery for all three existing stores. Do not introduce another database just to create a new screen or timeline.

## 4. Visual and interaction system

### 4.1 Visual principles

- Contemporary, native, premium, calm, and recognisably built for drivers.
- Use typography and spacing to create hierarchy; not all data needs a card.
- Use a restrained surface system: background, one raised surface, and one accent surface.
- Reserve bright colour for meaning: active, warning, needs review, or confirmed.
- Remove routine all-caps micro-labels. Use sentence case for human-facing text.
- Use large primary values, short supporting text, and visible provenance only when useful.
- Avoid nested cards, borders around every section, excessive dividers, and dense footnotes.
- Keep data-dense analytics in Money/History, not on Drive.
- Provide useful empty states that explain the next action without technical jargon.

### 4.2 Touch and accessibility

- Interactive targets must be at least 48dp by 48dp; use larger controls for frequent driver actions.
- Use readable body text and scalable typography. Do not use 8–10sp for important labels, navigation, or state.
- Every icon-only action must have an accessible label.
- Colour must not be the only way to distinguish event types or status.
- Test TalkBack order, contrast, font scaling, and one-handed reach.
- Keep driving-time content short and interruptible. Detailed editing and multi-step tasks should be deferred until parked.

### 4.3 Navigation and responsive behaviour

- Phone: four-item bottom navigation with clear icon and label.
- Expanded windows: adaptive rail/navigation pattern, not a stretched phone bar.
- Preserve the map as a stable surface while opening contextual sheets.
- Use bottom sheets for details and contextual actions; avoid modal dialogs for routine review.
- Avoid full-screen technical configuration flows except where Android system permission screens require them.

## 5. Technical implementation direction

The current module is Views/AppCompat-only. Move toward Jetpack Compose + Material 3 incrementally, not with a destructive rewrite.

1. Add Compose compiler/plugin and Material 3 dependencies compatible with the existing Kotlin/AGP versions.
2. Establish one theme and token set (colour, typography, spacing, shape, elevation).
3. Introduce a Compose workspace shell while keeping the existing MapLibre view alive and lifecycle-safe.
4. Migrate one secondary screen at a time into independent composables with state supplied by repositories/ViewModels.
5. Keep parsing, database writes, analytics, and permission orchestration out of composables.
6. Retain the current MapLibre renderer and bridge it deliberately with `AndroidView` or the existing stable view host; do not recreate the map on every recomposition.
7. Add screenshot/golden tests for key phone sizes and UI tests for navigation and critical workflows.
8. Remove old view-based screen builders only after parity and device acceptance.

Do not add Compose merely to wrap the current card stacks. The component system must encode the new information architecture and event states.

## 6. Delivery sequence

### Milestone A — Capture integrity
- Fix offer/trip/earnings precedence and unknown-event handling.
- Add negative classification fixtures.
- Preserve unknown observations without forcing a financial type.
- Validate on Android 14 using real Uber/Bolt screens.
- Measure false-positive and missed-event rates from a driver-labelled sample.

### Milestone B — Design system and app shell
- Compose + Material 3 foundation.
- Four-destination navigation.
- Theme, typography, spacing, touch targets, accessibility.
- No database or event semantics change.

### Milestone C — Work
- Offers inbox, review queue, history timeline.
- Strictly separate offers, trips, payouts, and unknown observations.
- No capture setup in the offer list.

### Milestone D — Money
- Today/week financial snapshot.
- Confirmed versus estimated values.
- Missing-data coverage and vehicle cost model.

### Milestone E — You and capture setup
- Vehicle, documents, reminders, groups, source health and privacy.
- Guided capture setup and clear active/paused state.

### Milestone F — Device acceptance
- Install over the existing signed app without clearing data.
- Exercise every workflow on the target Android 14 phone.
- Validate font scale, TalkBack, touch targets, map lifecycle, rotation/window changes, offline and permission-revocation states.
- Compare real screenshots against agreed design references.
- Do not call the redesign complete until the user finds the app understandable and wants to use it.

## 7. Acceptance gates

A milestone is accepted only when all relevant checks pass:

- The driver can explain the four primary destinations without learning internal terminology.
- A new offer is distinguishable from an active/completed trip, earnings summary, notification, and unknown screen.
- Unknown data never becomes a trip or offer by default.
- Every displayed amount/address/distance has source provenance and can remain unknown.
- The Work inbox can be understood in one glance and does not contain permission setup.
- Money never counts offers as completed trips or revenue.
- Primary actions are reachable one-handed with 48dp minimum targets.
- No primary text/navigation relies on 8–10sp microcopy.
- Capture health is visible without opening a technical Sources dashboard.
- No data is lost during UI migration or app update.
- The target device build passes automated tests and real-device acceptance.

## 8. Research references

- Android for Cars design principles: glanceable content, short tasks, interruption/resume, and driving-first hierarchy. These are useful principles for the phone experience, not a claim that BusyBee is an Android Auto app: https://developer.android.com/design/ui/cars/guides/foundations/design-principles
- Android accessibility guidance: at least 48dp touch targets and meaningful accessible labels: https://developer.android.com/guide/topics/ui/accessibility/apps
- Android adaptive navigation: bottom navigation on compact windows and navigation rail on expanded windows: https://developer.android.com/develop/adaptive-apps/guides/build-adaptive-navigation

