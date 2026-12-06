# BusyBee — Canonical Product Contract

**Status:** authoritative product requirements; supersedes conflicting implementation shortcuts in older planning notes  
**Updated:** 2026-11-13  
**Applies to:** Android Driver Command Centre, Kraków pilot

This document records the product requirements that implementation must follow. A working build is not product acceptance. Earlier repository decisions, explicit user corrections and this contract are the source of truth.

## 1. Product definition

BusyBee is a native Android Driver Command Centre for drivers working across Uber, Bolt and other ride platforms. It combines:

1. **Driver Data Mirror:** a private, evidence-backed model of the driver's offers, trips, time, routes, earnings, fees, bonuses, adjustments, vehicle costs and outcomes across platforms.
2. **Road Intelligence Aggregator:** independent map, traffic, roadworks, safety, weather, city and driver-contributed sources reconciled into one spatial picture.
3. **Driver operations:** selected WhatsApp driver-group intelligence, vehicle and document management, insurance/payment reminders and other practical tools.

The map is the primary spatial workspace, not a decorative tab. The Data Mirror and driver workflows are equally core product capabilities.

## 2. Ride-platform data — native integration is the primary path

**Non-negotiable:** BusyBee must integrate with the driver's actual native driver apps and/or authorised provider APIs. Notification capture alone is not an acceptable integration architecture.

For each platform (Uber, Bolt, FREENOW and additional platforms as supported), implement independent adapters and clearly show capability/status:

1. **Official provider API/SDK first.** Where a provider grants driver-level access, authenticate securely, request least-privilege scopes and support disconnect/revocation. Do not imply that fleet APIs or partner-only APIs are available to an individual driver.
2. **Android read-only live UI observer.** Where no usable driver API exists, BusyBee may offer an explicitly enabled Android AccessibilityService that listens only to visible UI events from the exact driver-app package(s) selected and disclosed in BusyBee. It may read visible, non-password UI text for local parsing. It must never click, gesture, type, accept/decline, change the source app, read editable/password fields, capture audio, inspect unrelated apps, or access private app databases. The user must see a prominent in-app disclosure and affirmatively open Android Accessibility Settings to enable it; the service must be easy to disable. Some app screens use custom/secure surfaces or expose no accessibility text, so coverage must be measured and shown as partial rather than promised.
3. **Android notification signal.** A user-enabled NotificationListenerService may capture notification content Android exposes from the exact driver-app packages. This is an event signal and fallback, not the sole or primary data path. Notifications may be redacted, delayed, grouped or absent.
4. **Manual visual fallback.** For screens that do not expose readable accessibility text, a user-started Android MediaProjection session may ask the driver to select the driver-app window. OCR runs on-device; screenshots must not be saved or uploaded. This is a fallback, not the normal listening workflow.
5. **Supported intents/share/API integrations.** Use package-specific intents and share contracts only where the target app actually exposes them. Never use undocumented endpoints or private databases.

The live observer is not a provider account connection and cannot promise all data held inside Uber/Bolt. It can observe only what the active driver-app UI exposes to Android accessibility. Every observation must retain platform, capture time, source type, original visible text/evidence, parser confidence and review status. A detected amount is a suggestion, not a financial record. No earnings or trip enters trusted analytics until the driver reviews/confirms it or a verified API supplies it.

Relevant offer, trip and earnings changes should trigger a local BusyBee notification with a deep link to the appropriate review workspace. Alerts must be deduplicated and controllable by the driver; they must not expose passenger, route or earnings text on the lock screen by default.

API access constraints are real product states: Uber Driver API access may require approval and is not presumed available; Bolt Fleet API is not a universal individual-driver API. Investigate and document actual driver-level access separately for each platform. Accessibility-based reading is a separate, user-enabled Android capability and must not be labelled as an official provider API connection. For Google Play distribution, prepare the applicable Accessibility API declaration and review requirements; do not assume approval.


## 2.1 Native activity and network observation — research direction

BusyBee may add an internal Android Activity & Network Runtime; this does not require a separate application or custom Android OS.

Potential native capabilities include:

1. **UsageStatsManager:** user-granted app/activity usage history and foreground transitions. This is a queryable, short-retention history, not a guaranteed live callback or a record of every touch.
2. **App-scoped VpnService:** an explicitly enabled local VPN can route only selected driver-app packages through BusyBee using `VpnService.Builder.addAllowedApplication`. This can support connection metadata capture (protocol, endpoints, timing, byte counts and available DNS/TLS metadata). It requires a real packet-forwarding implementation and must preserve ride-app connectivity. Android allows only one active VPN per user/profile.
3. **Deeper diagnostics:** local TLS inspection or controlled runtime instrumentation may expose decrypted request/response data for compatible app versions and networking stacks. HTTPS payload visibility is not guaranteed; certificate trust, pinning, QUIC, native networking and app-integrity controls can limit or prevent inspection.

**Observation depth must be labelled honestly.** A network flow is not an HTTP request; a decrypted request is not automatically a valid provider integration; and observing a private endpoint does not authorise BusyBee to invoke or replay it.

Deeper request/response research is limited to controlled, owner-authorised diagnostics. BusyBee must not capture or retain bearer tokens, cookies, refresh tokens, passenger personal data or other secrets; replay or mutate reverse-engineered private provider requests; access private app databases; or use instrumentation to automate ride acceptance/decline. The existing read-only Accessibility boundary remains in force.

The proposed event sources are `ANDROID_USAGE_EVENT`, `ANDROID_VPN_FLOW`, `ANDROID_DNS_OBSERVATION`, `ANDROID_TLS_METADATA` and, only where permitted and validated, `ANDROID_TLS_DECRYPTED_DIAGNOSTIC`. All observations require source provenance, timestamps, app/package identity, observation depth and confidence. Correlation must distinguish raw evidence from inferred offers, trips or earnings.

Actions remain divided into BusyBee-owned operations, documented provider API operations for which access is granted, and user-confirmed handoffs to the original app. No private endpoint becomes an action interface merely because it was observed.

This is a research and architecture direction, not an implementation commitment or change to the current PR scope. See [BusyBee Activity & Network Runtime research](BUSYBEE_ACTIVITY_NETWORK_RUNTIME.md) for technical options, constraints, references and acceptance gates.

## 3. Earnings and trip data — no CSV-first workflow

CSV upload is **not required** for normal use and must not be the primary or default onboarding path. The core workflow is:

**Open driver app → Android observes its visible UI/notification events where permitted → capture locally with source provenance → notify the driver → review/confirm → persist evidence → reconcile → calculate analytics.**

CSV/statement import may remain an optional secondary path for backfill, reconciliation, archive or recovery. It must not block access to the product, dominate the UI, or be required to see useful functionality. Label it as optional. Do not remove historical imports or source evidence during migration.

The canonical model must support trip and offer timestamps, duration, distance, pickup/dropoff or route where available, gross, platform fees, bonuses, adjustments, currency, vehicle cost and platform/source identifiers. Unknown values remain unknown; never infer zero. Effective hourly earnings require explicit duration/time coverage and must disclose missing waiting/dead time. Preserve original source evidence and an auditable correction history.

## 4. WhatsApp — choose groups, do not import chat exports

The intended workflow is **discover driver groups → choose the specific groups to track → inspect/pause/delete each group's data**. Importing WhatsApp .txt chat exports is not the product workflow and must not be required or foregrounded.

Android can expose only notification content permitted by WhatsApp and the OS. BusyBee must be honest about that boundary: group discovery and previews are limited to group names/messages that Android actually exposes in notifications; it cannot silently read WhatsApp's private chat database or guarantee complete group history. The driver chooses which discovered groups to track. No message body is persisted while a group is off. Provide per-group on/off, view, stop, delete and retention controls. Do not monitor private one-to-one conversations.

If notification metadata is unavailable, show the limitation rather than inventing a group or claiming full monitoring. Do not fall back to requesting chat exports as a workaround.

## 5. Map and navigation — map-first, spatial, not stacked cards

The map is the default launch surface and must use the available screen as a full-screen spatial workspace. App navigation should not consume permanent vertical space on the map. Use compact floating controls and context-sensitive bottom sheets/overlays; do not stack a dashboard of cards over the map.

Required map behaviours:
- Map canvas fills the usable display; top controls are compact and floating.
- Driver location, heading-aware camera, reliable recenter, 2D/3D camera, route preview and active-navigation presentation.
- During navigation, prioritise next manoeuvre, route progress and immediate hazards; secondary analytics must not obscure the road.
- Day/dusk/night appearance derived from solar elevation at the last permitted driver location; use a local-clock fallback before location is available. Map style and interface palette must change together without resetting camera, active route or driver position.
- A Waze-like event layer must be built from actual traffic/incident/closure sources with provenance and expiry. Road geometry, mapped OSM tags and weather are not traffic speed or live congestion.
- Layer controls for roadworks, hazards, driver reports and any future licensed traffic/weather sources.
- Distinguish actual live feeds, static map data, user reports, stale data and unavailable feeds. OSRM estimates are not live-traffic ETAs.
- Route and destination selection must be deliberate and visible; no accidental candidate substitution.

The map is not a substitute for driver analytics. Offers, earnings and driver operations need purpose-designed workspaces with clear hierarchy and appropriate density.

## 6. UI/UX — production redesign, not recolouring

A premium visual system is required across all primary surfaces. A palette/launcher update or card padding adjustment is not a redesign.

Design requirements:
- Strong typographic hierarchy, consistent spacing, deliberate negative space and legible contrast.
- Purpose-built layouts for Map, Offers, Earnings/Data Mirror, Driver Hub and Sources; avoid one generic vertically stacked-card template.
- Clear distinction between live, captured, reviewed, estimated, unknown, stale and unavailable data.
- Large touch targets, one-handed use, responsive layout, accessible labels and scalable text.
- Meaningful transitions, restrained motion and tactile feedback; no decorative noise.
- Map-first launch and a bottom-sheet/overlay model for map interactions.
- Every visible control must perform its advertised action and expose permission/error/empty states.

## 7. Privacy, safety and data integrity

- Local-first personal data by default; explicit, revocable consent for Accessibility-based app observation, screen capture, notifications and group tracking.
- The live listener is package-scoped and read-only; no hidden observation of other apps, no actions inside ride apps, and no private database access. Tell the driver exactly what is read and stored before enabling it.
- Lock-screen alerts must use generic text by default; the details remain inside BusyBee after device unlock.
- No silent screen recording, screenshot upload, private app database access or covert accessibility automation.
- No automatic ride acceptance/decline.
- No fabricated data, inferred zeros, false live labels or unsupported API claims.
- Preserve raw evidence, provenance, timestamps, confidence and correction history.
- Per-source licensing, access, retention and revocation constraints are first-class.

## 8. Delivery and acceptance gates

A phase is not complete because code compiles or an APK exists.

For each delivery:
1. Add tests for parsing, package allowlists, Accessibility scope/disclosure, notification classification/deduplication, solar theme transitions, storage/migration, evidence and failure paths.
2. Run Rust and Android unit tests; record actual counts and failures.
3. Build APK and verify package, version, signing, SHA-256 and embedded metadata.
4. Install/run on the target Android device and exercise the real workflow.
5. Compare the installed UI to the agreed product direction; do not claim redesign based on code-only changes.
6. Update docs/STATE.md, docs/PHASE_LOG.md, source register and this contract with exact verification boundaries.

## 9. Explicitly rejected shortcuts

- Notification-only Uber/Bolt integration.
- CSV upload as the required or primary earnings workflow.
- WhatsApp chat-export import as the required group-tracking workflow.
- A generic stacked-card dashboard in place of the Driver Command Centre.
- A map tab that is merely a small panel inside a conventional dashboard.
- Cosmetic recolouring described as a premium UI redesign.
- Treating a successful build/unit test as proof of real-device acceptance.

---

## 10. Product consolidation decision — 2026-12-06

**Status:** approved product direction from the driver's use cases discussed on 2026-12-06. This section extends the existing contract; it does not discard earlier requirements or imply that the capabilities below are already implemented.

### 10.1 Final product definition

BusyBee is a **local-first, map-first Driver Operating System**. It unifies the driver's chosen apps, ride-platform work, navigation, road/place intelligence, driver records and daily operations in one coherent Android application.

BusyBee is not:
- a map skin;
- a replacement clone for Uber, Bolt, FreeNow, Waze, Google Maps or messaging apps;
- a notification dump or generic dashboard;
- a generic screen recorder;
- a collection of unrelated mini-apps.

It is an intelligence and operating workspace over the specialist apps the driver chooses to keep using. The map is its primary spatial surface; dispatch, work history, money and driver administration are equally real product capabilities.

The five connected pillars are:

1. **Dispatch and automation:** multi-platform offer intake, comparison, recommendations, provider action/handoff, provider availability coordination and full trip lifecycle.
2. **Intelligent navigation:** immersive 2D/3D map, buildings, roads, destination entrances, multi-stop routes, saved places, alternatives and route-aware road intelligence.
3. **Universal Connected Apps intelligence:** a dynamic, user-selected app catalogue and source adapters; WhatsApp is one optional source, not a hardcoded product foundation.
4. **Driver Mirror and economics:** one evidence-backed history of offers, trips, payouts, earnings, fees, bonuses, adjustments, expenses, vehicle costs and outcomes.
5. **Driver workspace:** saved places, planned stops, vehicle profile, documents, reminders, expenses, preferences, data controls and other practical operations.

### 10.2 One operating loop

All features participate in one lifecycle:

**Observe → Understand → Correlate → Recommend → Act or hand off → Verify.**

- Observe only through a selected, disclosed and technically supported source.
- Understand source data into typed concepts rather than passing raw provider text directly to screens.
- Correlate events with the driver's current position, heading, route, active trip, saved vehicle and work context.
- Recommend an action with a reason, relevant facts and uncertainty.
- Execute BusyBee-owned actions or permitted provider actions; otherwise perform a clear user-confirmed handoff.
- Verify the result from a provider response or a subsequent trustworthy observation. A button tap alone is not proof of success.

Every displayed fact must retain source, observation/receive time, freshness, location precision where relevant, confidence/completeness and review status. Unknown stays unknown.

### 10.3 Dispatch and cross-platform trip orchestration

The driver's central dispatch workflow is:

1. The driver selects which ride platforms to keep available.
2. BusyBee observes incoming offers through the best available permitted adapter for each platform.
3. Simultaneous offers remain visible and are compared together.
4. BusyBee ranks options using known fare/currency, pickup time and distance, trip duration/distance, platform fees/bonus when known, vehicle operating cost, traffic/route context and the driver's saved decision preferences.
5. The recommendation explains its reasoning and discloses missing or uncertain fields. Revenue is not labelled profit; net return/hour is not calculated as reliable when required inputs are missing.
6. The driver makes the acceptance decision.
7. Once acceptance is confirmed, BusyBee coordinates the other selected platforms: pause/offline where a documented provider action is available, or clearly prompt and hand off where it is not.
8. BusyBee tracks the active trip and restores only the platforms that were online before the trip, and only through supported actions or an explicit driver handoff.

**Acceptance boundary:** direct Accept/Decline controls inside BusyBee are a product goal only where an official provider API or other explicitly supported provider action authorises them. Otherwise BusyBee opens the relevant provider app at the appropriate handoff point and tracks the outcome only when confirmed. Android Accessibility observation remains read-only. BusyBee must not fake an in-app acceptance, tap or gesture inside third-party ride apps, replay private requests, or force-stop a competing provider app.

A click on Accept begins an action; it does not establish that the provider accepted the trip. The competing apps must not be paused until the selected trip's accepted state is confirmed, unless the driver separately requests a manual pause.

The canonical trip lifecycle must distinguish at least: offer detected, offer current/stale/expired, decision pending, accepted, acceptance unknown, pickup en route, arrived at pickup, waiting, passenger onboard/in progress, completed, cancelled and provider state unavailable. Providers may expose only part of this lifecycle. Missing states are shown as unavailable/unknown, never invented. Offer, offer outcome, trip, payout and earnings adjustment remain distinct entities.

### 10.4 Navigation, saved places and multi-stop journeys

Drive is a full-screen spatial workspace with three primary modes:

- **Explore / Free Drive:** live position, heading, nearby places, useful services, demand/context where supported, selected road-event layers, source health and saved places.
- **Route Preview:** destination search, place details, alternatives, route characteristics, stop management and an explicit Start action.
- **Active Navigation:** focused 2D/3D guidance, next manoeuvre, route progress, ETA/freshness, relevant alerts, trip context and arrival details. Exploratory clutter is reduced without removing essential map/source access.

The navigation experience should support:
- A perspective 3D camera with stable vehicle positioning and heading-aware movement.
- Road hierarchy, street/building names, mapped building footprints and 3D extrusions where map data supports them.
- Destination building identity, mapped entrance/navigation points, road-side approach and likely drop-off access when source data actually provides it.
- Multiple candidate approach roads and an explanation of the selected approach.
- User-added stops and ordered multi-stop routes, with add, reorder, skip, edit and remove controls.
- Saved places with user-defined names, categories/tags, notes and available entrance/drop-off details; searchable from Drive and reusable in route planning.
- Recent destinations and route history where the user enables retention.
- Stop insertion while navigating, with a clear distinction between a personal waypoint and an official stop added to a provider-managed ride.

A personal waypoint must not silently change a ride-provider booking, fare or passenger itinerary. An official in-trip stop may be changed only through a supported provider workflow and with the required driver/passenger consent. Otherwise BusyBee explains the difference and asks the driver to use the provider's supported process.

Map facts must be labelled by quality: verified provider/API data, mapped reference data, reported observation, driver-entered information, inferred candidate or unavailable. Building and entrance coverage depends on the underlying source; an approximate address coordinate is not an entrance.

### 10.5 Road and place intelligence

All map sources feed one route-aware event model. It can combine, where accessible and licensed:
- basemap/building/address/entrance/POI data;
- routing and traffic providers;
- navigation telemetry from supported integrations;
- selected-app notifications or foreground observations;
- official roadworks, closure and hazard feeds;
- driver-created reports and user-saved places.

Every event carries a source, event type, observed/received time, expiry, location precision, affected road/segment and direction when known, evidence, confidence and corroboration state.

BusyBee should map-match events to road segments and the active route corridor. It must distinguish ahead/behind, same/opposite carriageway, adjacent road and unlocated report. A notification without usable coordinates must never become an invented map pin. Reported events are not represented as confirmed facts. Stale reports expire or visibly lose freshness.

The driver can configure route preferences for supported routing constraints such as tolls, road closures, traffic, roadworks, access restrictions and hazards. Police-related reports may be displayed as attributed, time-limited situational reports; route planning must not optimise specifically to evade law enforcement. It may reroute around a verified closure, obstruction or other legitimate road restriction.

The underlying map/routing/places providers remain replaceable. Prototype public endpoints are not production guarantees.

### 10.6 Universal Connected Apps — user-selected, not WhatsApp-hardcoded

Connected Apps is a generic source manager:
- Discover installed/launchable apps within Android's package-visibility rules.
- The driver explicitly chooses each app to connect; installation does not mean consent or connection.
- Default every source off.
- Show a capability matrix per selected app: official API, notification fields, foreground visible-UI observation, user-initiated share/import, navigation telemetry, app launch/deep link and any supported action.
- Allow each capability to be enabled, paused, disconnected and cleared independently.
- Show actual permission, scope, coverage, last observation, health and limitations.
- Reuse the generic App Observer understanding pipeline behind per-app adapters. Add provider-specific parsers only where needed; do not hardcode WhatsApp into the app-wide ingestion architecture.
- Allow app-specific sub-scopes where an app exposes them. For messaging apps this may include independently selected groups/conversations, with content captured only for selected scopes.
- Make Pause All, per-app pause, per-scope pause, retention and deletion easy to find.

"Aggregate data from all apps" means present useful, typed and searchable information from every source the driver has selected and that Android/provider interfaces actually expose. It does not mean secretly read every app or promise access to hidden screens, private databases or complete message histories. Supported acquisition methods differ by app and must be disclosed. A source may be installed but unsupported, permission-required, partially readable, stale or disconnected.

### 10.7 One canonical data and intelligence foundation

Use one provider-neutral event/evidence model for ride providers, navigation, selected apps, device context and driver-entered information:

**Source registry/adapters → permission and capability gate → immutable evidence envelope → typed normalisation → correlation/deduplication/state reconciliation → driver intelligence services → Drive / Work / Money / You / notifications / actions.**

The event envelope includes stable identity, source app/provider, adapter and version, acquisition method, event type, event/observed/received times, expiry, location/route data when genuinely supplied, evidence reference, confidence, completeness, consent scope and review status.

Do not create a new isolated database for every feature. Preserve existing stores and IDs through additive, versioned migrations. Before any storage consolidation, document entity ownership, read/write path, deduplication, transaction, rollback and data-parity tests. Original evidence remains immutable; corrections are auditable revisions. The unified timeline must not double-count an offer, trip, payout or imported row.

### 10.8 Final information architecture

Keep four primary destinations, with the map as the default:

- **Drive:** full-screen map; Explore, Route Preview and Active Navigation; contextual offer/route/stop sheets; quick source/event controls.
- **Work:** one operational inbox and unified activity space with Inbox / Trips / Activity views. Includes offers, trip state, selected-app events and review-required observations with source filters.
- **Money:** confirmed trip economics, payouts, bonuses, fees, adjustments, expenses, vehicle cost and completeness.
- **You:** driver and vehicle profile, saved-place management, documents, reminders, Connected Apps, privacy, retention and settings.

Do not turn Drive into a dashboard. Do not make Connected Apps a separate fragmented product. Contextual detail can open as native BusyBee sheets or full workspaces without losing the map/active-trip state.

### 10.9 Delivery and branch-preservation policy

All existing BusyBee ideas, research, implementation branches, tests and product notes are retained as source material. **Do not delete branches or discard a feature merely because it is not on main.** A branch is not automatically production-ready just because it builds.

The current candidate UI lineage is stacked:
- PR #33: driver-first Work/Settings/Drive integration, based on main.
- PR #36: driver workspace and connected-app intelligence foundation, based on the PR #33 feature branch.
- PR #37: map experience v2 and source controls, based on the PR #36 feature branch.
- PR #38: in-app map search/navigation-progress fix, already merged into main.

These are not four independent changes to merge in arbitrary order. Review the #33 → #36 → #37 stack as one cumulative candidate, reconcile the already-merged #38 work into it, and verify feature preservation before merging. Other provider-bridge, observer, navigation, map, crash and research branches remain available as implementation/evidence sources. No branch deletion is part of this decision.

Before each future APK:
1. Record the exact source commit and the features that must remain present.
2. Maintain a feature-preservation matrix for dispatch, map layers/POIs, navigation, Connected Apps, Work, Money, driver records and settings.
3. Run automated tests, migration/data-preservation checks and source-isolation tests.
4. Verify APK package/version/signature/checksum/provenance.
5. Exercise the target Android device and capture screenshots for the agreed screens and states.
6. Label untested provider, GPS, data-feed and visual behavior as unverified. A build passing is not product acceptance.

### 10.10 Product acceptance definition

BusyBee is not considered the intended product until a driver can complete one coherent day using the application:

- Select and manage multiple ride platforms and other chosen apps.
- See all supported incoming offers together, compare simultaneous offers and understand the recommendation.
- Accept through a supported in-app provider action or an explicit handoff, with the true result reflected in BusyBee.
- Coordinate other provider availability without losing the driver's prior online/offline choices.
- Follow the whole observable trip lifecycle in BusyBee.
- Navigate with useful 2D/3D context, place/building identity, entrances where mapped, route alternatives and relevant road events.
- Add, order and manage stops; save and reuse locations.
- See selected-app information in a searchable, source-attributed activity space without WhatsApp-specific assumptions or unconsented app capture.
- Review trustworthy work and money records with raw evidence, corrections and clear unknowns.
- Recover from permissions being revoked, network loss, source failure, app restart and stale data without inventing state or losing existing records.

This is the product target. It is not a claim that every provider API, app observation path, data feed, navigation feature or physical-device workflow is implemented today.
