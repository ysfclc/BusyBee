# BusyBee driver-first product contract

**Status:** Design gate / approval checkpoint  
**Date:** 2026-12-04  
**Scope:** Work experience first; shared system foundations for Drive, Money and You  
**Implementation rule:** No production screen is considered ready until its visual and semantic gates pass.

## 1. Goals, users and first flows

### Primary user goal

A working driver opens BusyBee to understand what needs attention now, decide what to do with a new ride offer, and keep an accurate history of what actually happened—without learning an internal CRM or data-capture system.

### Jobs to be done

1. **Decide on an offer:** see a current, unexpired offer; understand the route, time, fare and estimated economics; open the provider app to make the actual accept/decline decision.
2. **Resolve captured activity:** review uncertain evidence; correct fields; choose the right event type; save only after validation.
3. **Find completed work:** distinguish completed trips from offers, active trips, cancellations, payouts and adjustments.
4. **Trust the record:** see where each value came from, when it was captured, what was changed, and which fields remain unknown.
5. **Keep driving context simple:** reach the map and urgent road information without navigating through operational settings.

### First release flows

| Flow | Entry | Happy path | Edge / recovery |
|---|---|---|---|
| New offer | Work → Inbox | Open offer → inspect details → open Uber/Bolt → return; mark outcome only when known | Expired, duplicate, incomplete or stale offer remains visible with explicit state; never ranked as current |
| Review evidence | Work → Needs review | Inspect source → choose entity type → validate fields → confirm → see saved item | Ambiguous/low-confidence evidence stays unclassified in triage; edit, defer or discard with confirmation |
| Review a trip | Work → Trips | Open trip → inspect route, duration and financial fields → correct → save | Missing money/distance stays unknown; never infer from offer or screen title |
| Inspect history | Work → Activity | Search/filter by type, provider, date and status → open detail | Empty results, unavailable store and partial source coverage have distinct states |
| Source health | You → Data sources | See permission and provider capability → open Android settings or retry | Permission denied, provider approval required, stale, unsupported and disconnected are distinct |

**Non-goals for this increment:** automatic ride acceptance/decline, fabricated live provider APIs, silent financial inference, replacing MapLibre, destructive database consolidation, or a full tablet/desktop product redesign.

## 2. Entity model and semantic rules

### 2.1 Entities are not interchangeable

| Entity | Discriminator | Required fields | Optional fields | Relationships / rules |
|---|---|---|---|---|
| Raw evidence | `evidence_kind` = notification / accessibility text / OCR / import / manual note | stable fingerprint, source method, provider/app, received time, raw or redacted source reference | occurred time, adapter identity, retention policy | Immutable after capture; can support zero or one reviewed candidate; deduplicated by fingerprint |
| Candidate event | `candidate_type` = OFFER / OFFER_OUTCOME / ACTIVE_TRIP / COMPLETED_TRIP / CANCELLED_TRIP / EARNINGS_ADJUSTMENT / PAYOUT / SOURCE_OBSERVATION | candidate ID, provider, source evidence ID, received time, classification status | event time, confidence, parsed fields, correlation ID | Reviewable; low confidence and ambiguous candidates remain in triage, never coerced |
| Offer | `event_type` = OFFER | provider, received time, explicit offer evidence | pickup, destination, fare+currency, bonus+currency, pickup distance, trip distance, duration, expiry | Can transition pending → accepted / rejected / expired / cancelled / skipped; outcome is a separate event linked by correlation/external ID |
| Trip | `event_type` = TRIP_STARTED / TRIP_COMPLETED / TRIP_CANCELLED | provider, event time or received time, source evidence | pickup, destination, distance, duration, gross, fees, bonus, currency, status | Completed trip is not an offer; trip may reference an offer through correlation ID, never by assuming matching route text |
| Payout | `event_type` = PAYOUT | provider, amount, ISO currency, received time, evidence | payout period, transaction ID, settlement status | Separate from trip gross and offer fare; must not be added twice to trip earnings |
| Earnings adjustment | `event_type` = EARNINGS_ADJUSTMENT | provider, amount, currency, evidence, received time | category, description, related trip/payout | Separate from fare, bonus and payout |
| Source observation | `event_type` = SOURCE_OBSERVATION | provider/app, source method, received time, evidence | title, screen type, visible text, candidate hints | Explicit unclassified/triage state; no financial effect |
| Driver expense / task | Existing `DriverItem.kind` discriminator | kind, title, created time | amount, due date, URI, recurrence, completion | Driver expense/task is not provider trip revenue; retain in command store until a deliberate migration |
| Provider notification | Evidence source, not a financial entity | provider, title/body, captured time, fingerprint | parsed candidate link | Never automatically saved as an offer merely because it contains pickup, accept, trip or fare words |

### 2.2 Classification and persistence contract

- Classification is a typed decision based on structured provider-specific cues and event lifecycle, not keyword presence alone.
- Classification precedence is lifecycle-aware: payout/adjustment, completed/cancelled/active trip, offer outcome, explicit new offer, then source observation. The actual provider adapter may refine this order with verified platform fixtures.
- A generic word such as `pickup`, `accept`, `trip`, `km`, `min` or `offer` is never sufficient evidence for an OFFER.
- Confidence is a review hint, not an accuracy probability. Confidence thresholds are adapter-specific and must be calibrated against labelled fixtures before automatic confirmation is considered.
- Unknown or ambiguous data is persisted only as evidence/source observation and remains visible in Needs review. There is no default OFFER, TRIP or generic financial record.
- Validation runs before writes. Invalid values show field-specific corrections; no partial financial record is written on a failed confirmation.
- Duplicate detection uses source fingerprint plus provider/external identity where available. A duplicate is shown as already captured; it is not silently overwritten.
- User corrections create an auditable revision/change record; original evidence remains unchanged.
- Money always carries ISO-4217 currency. Do not mix currencies in totals. Missing gross, fees, bonus or currency remains null/unknown.
- **Legacy storage compatibility:** the existing `records.currency` column is `NOT NULL`. Until a deliberate schema migration, the review path persists unknown currency as an empty-string sentinel; the UI renders it as unknown, and it is never rewritten to PLN. The normalized target schema remains nullable currency.
- New CSV imports also preserve absent currency as unknown and reject malformed codes. Existing imports are not rewritten automatically; rows created by the previous code may still carry an inferred PLN value and need a separate provenance-audited repair.
- The current `DriverOffer` store has no currency field and its non-null bonus defaults to `0`; Work displays currency as unknown and treats a stored zero bonus as unconfirmed/not recorded. A future schema change must distinguish an explicit zero from a missing bonus.
- Distances are kilometres internally; durations are minutes; timestamps are epoch milliseconds/ISO-8601 at boundaries.
- An offer's fare is not a completed trip's gross. A payout is not a trip. A notification is not an event until classified and reviewed.

### 2.3 Existing storage reality and migration guardrails

Current mainline source has three SQLite databases:

1. `busybee_driver_mirror.db`: imports, raw evidence, normalized records and provider events.
2. `busybee_command_centre.db`: offers, notices, driver items, community documents, road reports, settings and WhatsApp-group watch records.
3. `busybee_native_app_capture.db`: raw native app observations and parser hints.

The current `records.record_type` validation supports `offer`, `trip`, `ride`, `completed_trip`, `payout`, and `adjustment`; the native observation queue stores `screen_type` separately. The Provider Bridge already has typed event and payload models. These existing distinctions are the foundation, not permission to collapse them.

**Migration policy:** no destructive rewrite or fourth competing ledger. Before implementation touches storage, document the ownership of each entity, the read path, transaction boundary, dedupe key, migration, rollback, and data-parity tests. Prefer additive changes to the existing Provider Bridge/Mirror model. Do not move records between databases in the first UI increment.

## 3. Design tokens

Tokens are the only source of visual values. Components consume semantic tokens; no screen-level hex, arbitrary spacing, typography or elevation values.

### 3.1 Color palettes

| Semantic token | Light | Dark | Use |
|---|---|---|---|
| surface | #F5F7F5 | #101714 | App canvas |
| surface-raised | #FFFFFF | #19231E | Cards, sheets |
| surface-sunken | #E9EFEB | #0C1210 | Input wells, grouped areas |
| border | #D9E2DC | #2B3A32 | Dividers, outlines |
| text-primary | #17231D | #F1F6F2 | Main content |
| text-secondary | #52645A | #B2C0B7 | Supporting content |
| text-disabled | #65736A | #829188 | Disabled content; still readable against raised surfaces |
| accent | #176B4A | #7BD5A6 | Primary action, selected state |
| accent-contrast | #FFFFFF | #0C2117 | Text on accent |
| success | #18794E | #75D6A0 | Confirmed / healthy |
| warning | #98600A | #F3C46B | Needs attention / incomplete |
| danger | #B42332 | #FF8790 | Failed / destructive |
| info | #245DA8 | #8BB9FF | Informational |
| scrim | #10171466 | #00000099 | Modal backdrop |

### 3.2 Typography

Use system sans (Roboto via Android) with scalable sp. Five roles only:

| Token | Size / weight | Use |
|---|---|---|
| display | 30sp / Bold | One focal amount or page-level hero only |
| title | 22sp / Semibold | Screen title |
| heading | 16sp / Semibold | Card and section title |
| body | 14sp / Normal | Main reading content |
| meta | 12sp / Medium | Timestamp, provenance, supporting metadata |

Never use 8–10sp for essential content. Respect system font scaling and line-height. Use tabular numerals for money and distance.

### 3.3 Spacing, shape, elevation and motion

- Spacing scale: 4, 8, 12, 16, 24, 32, 40, 48dp. Default screen gutter 20dp compact / 24dp expanded.
- Touch target: minimum 48×48dp for all primary controls.
- Radius: 8dp compact control, 12dp standard card, 16dp large card/sheet, 24dp modal top corners, full pill only for chips.
- Elevation: 0dp canvas, 1dp card, 3dp sticky navigation, 8dp menus/sheets, 16dp modal. Prefer tonal surface changes over heavy shadows.
- Motion: 140ms control feedback, 220ms local state transition, 300ms screen transition; ease-out enter/ease-in exit. Disable nonessential motion when animator duration scale is zero.
- Layer order: content 0, sticky chrome 10, floating action 20, menu/sheet 30, modal/scrim 40, system bars 50.
- Density: Comfortable default; Compact is an explicit preference for long activity lists. Never shrink touch targets or essential text to increase density.

### 3.4 Layout and adaptive rules

- Phone compact width: 320–599dp; bottom navigation with four destinations.
- Medium: 600–839dp; navigation rail and content max width 720dp.
- Expanded: 840dp+; rail plus content column max width 880dp; optional detail pane only where it reduces back-and-forth.
- Use 16:9 / 4:3 media only where meaningful; no horizontally scrolling core forms or lists.
- At 320dp, all primary flows remain single-column with no clipped controls.
- Use start/end layout direction, locale-aware dates/numbers and plural resources. Avoid concatenated labels.

## 4. Component inventory and state contract

All components are Compose Material 3 based and use the token layer. Shared states: default, pressed, focused, selected, disabled, loading, error, success and read-only where applicable.

| Component | Purpose | Required states / behaviour |
|---|---|---|
| AppScaffold | One navigation and content shell | Compact bottom bar / expanded rail; consistent back stack; selected destination |
| TopBar | Screen title and contextual actions | Scroll-aware; no duplicate title; loading/connection indicator only when useful |
| PrimaryButton | One primary action per view | Idle, pressed, disabled, submitting, success feedback, inline failure |
| SecondaryButton / IconButton | Secondary and contextual actions | 48dp target, tooltip/content description, destructive variant confirmation |
| FilterChip | Provider/type/status/date filters | Selected state explicit; clear-all; filter count |
| SearchField | Search history and review queue | Empty, focused, query, clear, no results, error |
| StatusBadge | Lifecycle and source state | Text + icon; never color alone; labels for pending/expired/reviewed/unknown |
| EventCard | One semantically typed event | Entity-specific fields; timestamp, provider, lifecycle, evidence freshness; no mixed types |
| EvidencePanel | Original evidence and provenance | Collapsed/expanded; redacted; unavailable; source reference |
| FieldInput | Typed corrections | Label, helper, validation, read-only, disabled; preserves user edits |
| MoneyInput | Amount + currency | Locale-aware decimal input; explicit ISO currency; non-negative validation |
| EventTypePicker | Explicit disambiguation | No default selection for ambiguous candidates; required selection; explanatory descriptions |
| ConfidenceIndicator | Review guidance | High/medium/low/unavailable; never presents heuristic as probability |
| EmptyState | Useful no-data guidance | Specific to screen/filter; one next action |
| ErrorBanner | Persistent issue | Human-readable cause, retry/recovery, retained context |
| SkeletonRow/Card | Loading state | Stable geometry; no spinner-only blank screen |
| ConfirmSheet | Destructive or irreversible choice | Consequence and scope shown; cancel is safe default |
| Snackbar | Transient confirmation | Undo where possible; does not replace persistent error |
| DetailSheet | Secondary context | Predictable close/back; content remains scrollable |
| SegmentedTabs | Inbox/Trips/Activity | Selection persists across refresh; accessible semantics |
| DataCompleteness | Missing fields | Names exactly what is missing; never substitute zero |
| SourceHealthRow | Permission/capability state | Available, partial, permission required, approval required, unsupported, blocked, stale, disconnected, unknown |

## 5. Screen-by-screen information architecture

### Primary navigation

1. **Drive** — map, route, current drive context and concise road alerts.
2. **Work** — offers, review queue, active/completed trips and activity history.
3. **Money** — earnings, payouts, adjustments, expenses and data completeness.
4. **You** — vehicle, documents, reminders, data sources, privacy and settings.

Capture setup is not a primary destination and never lives inside the offer inbox.

### Work

**Goal:** make the next operational decision and maintain correct work history.

- Landing layout: title + compact date context; segmented tabs **Inbox / Trips / Activity**; one search/filter affordance; one clear primary action only when needed.
- Inbox:
  - Sections: Needs review, New offers, Active work.
  - Offer card: provider + lifecycle; pickup → destination; fare/currency; pickup/trip distance; duration; expiry/freshness; source and confidence when review is needed.
  - Primary action: Open provider. Secondary actions: inspect, mark known outcome, dismiss/skip with undo.
  - Never show capture permissions, API disclaimers or vehicle setup in this flow.
- Trips:
  - Active / completed / cancelled filters.
  - Completed trip detail separates route, timing, gross, fees, bonus, currency, evidence and missing values.
- Activity:
  - Unified chronological stream with type-specific icons and text.
  - Filters by provider, event type, lifecycle, date and source.
  - Opening a row shows immutable source evidence and revision history.
- Review detail:
  - Step 1: evidence and source.
  - Step 2: choose entity type if ambiguous.
  - Step 3: typed fields for that entity only.
  - Step 4: validation summary and explicit confirm.
  - Save never silently converts an observation to an offer or trip.

**States:**
- Empty inbox: explain that no current offers/reviews exist; do not suggest fake demo data.
- Empty trips/activity: explain how reviewed provider data appears; offer source-health link in You, not a capture action inside the offer list.
- Loading: stable skeleton cards, preserve filters.
- Error: banner identifies affected data source/store and retry; previously loaded content remains readable.
- Stale offer: visually distinct, not rankable as current; show expiry time if known.
- Low confidence: Needs review; explicit type picker; no preselected entity.
- Validation error: inline field-specific fix, form values preserved.
- Save success: confirmation with saved entity type and link to detail; undo only if safely supported.
- Discard: confirmation with evidence-retention consequence; no silent deletion of original evidence.

### Drive

**Goal:** understand the road and navigate with minimal distraction.

- Full-bleed MapLibre canvas remains mounted and lifecycle-safe.
- Compact route dock; current drive state and concise road alerts.
- No dense event lists or setup controls over the map.
- Empty: no nearby reports; explain coverage is community/source-dependent.
- Loading: map stays interactive; status indicates source refresh.
- Error/offline: last-known map remains usable; freshness timestamp and retry.
- Success: route state and next maneuver are clear; no automatic provider action.

### Money

**Goal:** understand what was earned and what is missing, without mixing unlike transactions.

- Daily/weekly period selector; known net is shown only when its required components are complete.
- Separate totals for completed-trip gross/fees/bonus, payouts, adjustments and expenses.
- Currency partitioning; never sum PLN and other currencies.
- Missing-data panel lists incomplete trips and fields.
- Empty/loading/error/success states parallel Work; no value is displayed as zero when unknown.

### You

**Goal:** configure the driver profile and understand what BusyBee can currently access.

- Vehicle and operating assumptions.
- Documents and reminders.
- Data sources and permissions: capability state, acquisition method, last received time, data scope, open Android settings/retry.
- Privacy and capture controls.
- Source-health empty state: explain what remains unconfigured; never imply API access is available.
- Permission denial and provider approval-required are separate recoverable states.

## 6. Implementation sequence

1. **Foundation:** Compose compiler plugin, Material 3 dependencies, token palettes, typography, spacing, shape, motion, theme preview and adaptive scaffold. Verify Gradle dependency resolution and build before screen work.
2. **Typed domain boundary:** map existing Provider Bridge events and native observations into explicit UI models. Add tests for every discriminator and lifecycle. No database migration in this step.
3. **Primitives:** buttons, fields, chips, badges, cards, evidence panel, empty/loading/error states, confirmation sheet and snackbar.
4. **Work shell:** Inbox / Trips / Activity navigation and list states; preserve existing MapLibre host and current database read paths.
5. **Review flow:** explicit event type selection, entity-specific form, validation, dedupe preview, evidence/provenance, confirmation and revision audit.
6. **Money and You:** separate milestones after Work acceptance.
7. **Migration:** only after data ownership and parity tests are documented; no fourth ledger.
8. **Polish and release:** screenshots at 320/360/600/840/1024dp, light/dark, font scaling, TalkBack, large lists, offline/error states, existing-install update and data-preservation test.

## 7. Acceptance gates and self-audit

### Gate A — visual and interaction quality

- [ ] One consistent scaffold and predictable back behaviour.
- [ ] Clear focal hierarchy; no wall of equally weighted cards.
- [ ] No CRM-like tables or technical setup mixed into daily driver tasks.
- [ ] 48dp minimum targets, readable typography, system font scaling.
- [ ] Light and dark themes from the same semantic tokens.
- [ ] 320dp flow works without horizontal scrolling.
- [ ] Loading, empty, stale, error and success states are visually distinct.
- [ ] Motion respects system reduced-motion settings.
- [ ] TalkBack names and state announcements verified.
- [ ] Screenshot review on target Redmi Note 12 Pro before declaring visual acceptance.

### Gate B — semantic and data integrity

- [ ] Every event has an explicit discriminator and typed payload.
- [ ] Notification/evidence is never auto-coerced into an offer.
- [ ] Unknown/ambiguous inputs remain triage observations.
- [ ] Offer lifecycle outcomes are distinct from offer received.
- [ ] Completed, active and cancelled trips are distinct from offers.
- [ ] Payouts and adjustments remain distinct from trip revenue.
- [ ] Currency, time, distance and duration are normalized and round-trip.
- [ ] Null/missing values remain unknown; no zero/default inference.
- [ ] Validation precedes persistence; invalid save leaves no partial record.
- [ ] Dedupe and revision history are tested; no silent overwrite.
- [ ] Original evidence and source provenance remain accessible.
- [ ] Database migration, rollback and old-data parity tested before any schema change.

### Current evidence-based self-critique

**What looks 2004 today?** The existing app builds screens imperatively in a very large Activity, relies on generic vertical card stacks, uses undersized labels and mixes setup/permissions with offer review. This contract explicitly replaces that information architecture rather than repainting it.

**What data is being coerced today?** The earlier source audit found generic pickup/accept/offer terms and fallback routing that could make trip details or unknown updates appear as offers. The Work UI now keeps native observations unclassified until an explicit type is selected. The review dialog no longer preselects an entity or silently assigns PLN when currency is absent. The lower-level parser and all provider adapters still require fixture-based regression coverage before any automatic confirmation is trusted.

**What Work states are now implemented?** Inbox / Trips / Activity are separate. Search and type/status filters are present; offers show fare and bonus independently and explicitly disclose that the current offer store has no currency field. Older offers are labelled by capture age, never called expired. Destructive evidence deletion and marking an offer skipped require confirmation. Activity and trip records expose source evidence on demand. A partial store-read failure is visible with a retry action rather than being presented as an empty inbox.

**What is not yet verified?** The Work screen has not passed a Gradle build on the latest head, screenshot review at 320/360/600/840/1024dp, font-scaling review, TalkBack, offline/device testing, or installation/update with existing user data on Android 14. The review dialog, Money and You still use legacy View implementations and need their own token/accessibility pass. No screenshot, target-device acceptance, APK, or release pass is claimed.

## 8. Alignment and implementation status

The user approved the four-destination model (**Drive / Work / Money / You**) and the entity boundaries. Drive remains hosted by the existing MapLibre view; this increment changes Work only. Existing SQLite databases and their ownership remain intact, with no schema migration or fourth ledger introduced. The next acceptance gate is a green build/test on the latest branch head, followed by screenshot, accessibility, and existing-data device verification.

## 9. Integration increment — Settings, app handoff and Drive places

This increment consolidates existing capabilities; it does not claim new authority over third-party apps.

### 9.1 Secondary destinations

- The four primary destinations remain Drive, Work, Money and You.
- Settings is a first-class secondary destination reachable from the global app header and the Drive map menu.
- Data Sources is reachable from Settings and the Drive map menu. It exposes the existing source catalogue rather than leaving it as unreachable legacy code.
- Settings is the home for app handoff, permission state, capture controls, local alert preference, map-layer preferences, vehicle profile and offer decision rules.

### 9.2 Driver-app capability boundary

- BusyBee can launch the installed Uber Driver and Bolt Driver apps through Android package launch intents.
- The optional Accessibility service is read-only and package-filtered to the selected ride-driver packages. It does not tap, type, accept, decline, or modify another app.
- Android notification-listener access is a separate optional permission and secondary evidence source.
- MediaProjection OCR is a user-approved, one-session fallback. It must not be described as continuous app control.
- The user revokes Accessibility and notification access in Android Settings. BusyBee cannot silently toggle those Android permissions.
- No provider API connection is implied. Provider API access remains unavailable unless the relevant provider grants authorised access.

### 9.3 Drive place layers

- OpenStreetMap/Overpass lookup includes fuel, parking, EV charging, food and drink, healthcare, toilets, named/addressed buildings and mapped entrances.
- Each mapped place retains its OSM-derived category and optional source tags such as opening hours, fee and wheelchair access. Missing tags remain missing; opening status is not inferred.
- The visible layer selection is stored in app preferences and is applied when markers are rendered.
- POIs are shown at a lower zoom threshold than detailed buildings/entrances, are distance-sorted around the current map centre, and are capped to reduce marker clutter.
- Roadworks/hazards and driver reports remain separate overlays. OSM geometry is not live traffic speed or guaranteed current closure information.
- This is a more useful nearby-place layer, not a replacement for a full navigation-grade map. Search quality, route guidance, POI ranking, marker density, loading/error states and real-device legibility remain acceptance work.

### 9.4 Acceptance still required

- Verify Settings and Data Sources navigation from both the app header and map menu.
- Verify installed/missing Uber and Bolt handoff, Android permission flows, one-session capture start/stop, and alert toggling on Android 14.
- Verify each POI category from a deterministic parser fixture and confirm layer preferences survive process restart.
- Inspect map marker density and legibility at multiple zoom levels, including dense city-centre areas and low-data/offline failure.
- Review 320/360/600/840/1024dp layouts, font scaling and TalkBack before considering the next APK a release candidate.

