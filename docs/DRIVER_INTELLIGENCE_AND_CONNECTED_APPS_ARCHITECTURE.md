# BusyBee Driver Intelligence & Connected Apps Architecture

**Status:** architecture decision record / implementation plan  
**Date:** 2026-12-05  
**Scope:** map experience, installed-app management, cross-app observation, navigation intelligence and driver-controlled actions  
**Implementation baseline:** `feat/map-workspace-ux-2026-12-05`  
**Related work:** `NATIVE_PROVIDER_BRIDGE.md`, `PLATFORM_ACTIVITY_INTEGRATION.md`, `INTEGRATION_MAP_UX_ROADMAP.md`, App Observer capture research under `research/app-observer-capture/`

## 1. Product decision

BusyBee is the driver's **intelligence and control workspace**. It is not a map skin, a notification inbox, a generic screen recorder or a clone of Uber, Bolt, Waze and Google Maps.

The driver should be able to keep using the specialist apps they already trust. BusyBee should:

1. Discover the apps the driver chooses to connect.
2. Explain which signals each app can actually provide.
3. Observe only enabled sources and scopes.
4. Convert permitted signals into a common, evidence-backed event model.
5. Combine those events with the driver's location, active route, vehicle profile and work context.
6. Present the useful result in BusyBee's own UI.
7. Offer a safe, explicit action or handoff when the source app must perform the operation.

The intended experience is **one driver workspace over several specialist apps**, not a collection of disconnected integrations.

## 2. Verified implementation audit

### 2.1 BusyBee production app

The current production path is narrower and more fragmented than the product goal:

- `DriverAppAccessibilityService` accepts only `com.ubercab.driver` and `ee.mtakso.driver`. It reads visible non-editable UI text, parses Uber/Bolt-specific screen types and persists observations. It does not currently observe Waze or Google Maps.
- `accessibility_driver_bridge.xml` also hardcodes those two packages. The package filter is not a user-managed app list.
- `PlatformNotificationListener` captures notifications from Uber Driver and Bolt Driver. It separately recognises WhatsApp and WhatsApp Business group notifications.
- WhatsApp group names are discovered from Android notifications. A group row is persisted even while tracking is off; message preview text is saved only when that exact group's `tracking_enabled` flag is on. The choice persists in the local database until paused or deleted. This is a persisted per-group choice, not a dynamic app integration manager.
- `DriverAppCaptureService` used MediaProjection with `VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR`, OCR'd the entire mirrored display and saved parsed text under a free-form platform name. It was not app-scoped and could misattribute another app's content. This branch disables the service and migrates historical OCR records to an untrusted scope.
- The current branch now adds ConnectedAppCatalog and ConnectedAppStore, a searchable launchable-app manager in Sources, per-app notification switches, and per-app Uber/Bolt Accessibility switches. **Every app source now defaults OFF**, including Uber, Bolt and WhatsApp; each notification and visible-UI source requires an explicit in-app opt-in. The notification listener checks the exact package gate before persisting a notification. Sources also exposes Pause All, per-app saved-data deletion and per-group WhatsApp controls. Generic screen understanding is not yet connected for arbitrary apps.
- **Cross-app capture defect found and disabled:** the legacy manual MediaProjection service created a full-display AUTO_MIRROR virtual display, then parsed its OCR using a free-form platform label such as Uber or Bolt. It did not enforce an app-window boundary. If the driver switched apps, unrelated visible text could be attributed to the chosen driver app. The service now refuses to start, MainActivity stops any lingering instance on launch, and the old capture controls are replaced with a privacy warning. Existing MediaProjection OCR rows are migrated to an unscoped legacy state; their text is hidden in Work and they cannot be converted into trip/earnings evidence. They are preserved until the user deletes them.
- `RoutePlanner` submits a query to Nominatim, limited to Poland, and routes through the public OSRM demo service. The current branch replaces the destination and route-choice AlertDialogs with a BusyBee-owned in-map results panel and route cards. Search remains submit-based; it is not type-ahead autocomplete.
- The current branch now uses the saved vehicle category to shape the top-down marker and rotates the artwork from smoothed GPS course relative to the map camera. Rotation is quantised and cached to avoid creating a new icon on every location fix.
- Selected Waze/Google Maps notification text can be classified into conservative reported-road-alert types and surfaced in the map dock. The first-pass classifier deliberately does not invent coordinates or draw a pin when the notification exposes none; it labels the source report and expires it after 15 minutes.

### 2.2 Separate App Observer research

The App Observer capture research is valuable and should be reused rather than reinvented:

- `AppCatalog.installedLaunchableApps()` dynamically discovers launchable apps visible to Android's package-visibility rules.
- A user manually selects one app and starts one observation session for that package.
- `ObserverAccessibilityService` checks the active session target before capturing app UI evidence. Events from other packages are counted as target mismatches, not processed as another app's content.
- A separate optional system-surface rule can request screenshots of Android system surfaces. That is a distinct, user-authored scope and must be visible in BusyBee's future controls.
- The capture pipeline combines screenshots, local OCR/image labelling, Accessibility structure, notification metadata and optional PCAPdroid packet-header metadata. It learns recurring screen states and transitions locally.
- PCAPdroid is configured with the selected app package filter. The observer retains allowlisted packet metadata only; it does not retain TLS application payloads or raw packet captures.
- User-authored semantic rules can explicitly allow additional Accessibility or notification text for a selected region. Those permissions are not global defaults.

**Important distinction:** a dynamic list of installed apps is not permission to collect data from every app. App Observer's actual capture session is target-scoped. The production BusyBee observer is currently Uber/Bolt-scoped. The current repository does not establish that arbitrary installed-app content is intentionally ingested by BusyBee. If unrelated records are visible on a device, the record's source/provenance and the active App Observer session/system-surface rules must be inspected before attributing the cause.

## 3. Why the current experience feels wrong

The app has separate mechanisms with separate assumptions:

- A hardcoded Uber/Bolt accessibility allowlist.
- A notification listener with its own Uber/Bolt and WhatsApp branches.
- A manual screen-capture flow that accepts a free-form platform name.
- A standalone App Observer app catalog and machine-understanding engine.
- A map that has its own search, route, road-event and location code.
- A persisted WhatsApp group choice that is not managed as part of a broader Connected Apps experience.

The user cannot answer one simple question in the app: **"Which apps are connected, what exactly can BusyBee read from each one, what is currently active, and what will BusyBee do with that information?"**

That is the central product defect. A new search bar alone does not solve it.

## 4. Target architecture

### 4.1 Connected Apps registry

Create one local-first `ConnectedAppRegistry` with a durable record per installed app:

- Package name (stable identity), current display name and icon.
- Installed / missing / updated state and app version.
- User-selected enabled state (default off).
- Per-adapter state: navigation, notifications, Accessibility-visible UI, manual screen capture, import/API.
- Per-capability state: available, partial, permission required, consent required, unsupported, stale, blocked or disconnected.
- Explicit observation scope, such as selected package, selected notification categories, or a specific WhatsApp conversation.
- Last observed event, last successful connection and source health.
- Data retention and clear-source-data controls.

The app directory should discover launchable apps dynamically and allow searching the installed list. It must not equate "installed" with "connected". Use the narrowest Android package visibility possible. Do not add `QUERY_ALL_PACKAGES` just to make a picker easier; broad visibility is policy-restricted and must be justified by the core interoperability purpose.

The user must be able to:
- Enable or disable an app without uninstalling it.
- Enable/disable individual signal adapters for that app.
- See exact capabilities and limitations.
- Start/stop a manual observation session.
- Pause all sources globally.
- Clear one app's stored observations without deleting unrelated work data.
- Manage app-specific workflows and notification scopes.

### 4.2 App Observer migration map

The existing App Observer capture experiment is the implementation source for the generic foreground-app understanding path. Reuse its proven pieces instead of starting another observer:

| Existing App Observer component | BusyBee destination |
|---|---|
| AppCatalog | ConnectedAppCatalog (already reused for installed launchable-app discovery) |
| ObservationStore | BusyBee observation-session store, scoped to one explicitly selected package |
| ObserverAccessibilityService | Merge its target-session logic into DriverAppAccessibilityService; do not make users enable two competing Accessibility services |
| ObserverNotificationListener | Merge selected-session metadata/rule handling into PlatformNotificationListener, behind ConnectedAppStore gates |
| ScreenUnderstandingService | Local on-device analysis adapter for selected-app screenshots |
| MultimodalInference + ScreenSceneGraph | Shared screen-state and concept extraction core |
| LocalLearningMemory | Per-package, local-only state/transition learning |
| SemanticRuleStore | Per-app user-authored semantic/region permissions, visible in Connected Apps |
| PcapdroidCaptureService + PcapdroidPacketParser | Optional network-metadata adapter, only when PCAPdroid is installed and the exact selected package filter is passed |
| ObserverReport + ObserverSignals | BusyBee source health, evidence provenance and diagnostics |

The capture experiment uses ML Kit Text Recognition and Image Labeling locally. Its Accessibility path records UI structure rather than node text; the screenshot pipeline performs ephemeral local OCR and image labelling, discards raw OCR strings, and retains selected machine inferences. Screenshots themselves are stored locally and may contain private visual content, so they require an explicit session, visible capture state, retention controls and a clear delete action. PCAPdroid is optional; the experiment passes the selected package to its app filter and stores allowlisted packet metadata only, not TLS payloads or raw PCAP.

**Do not enable all-app continuous observation.** Keep notification adapters independently selectable per app, but allow only one explicit foreground UI-observation session at a time. System-surface screenshots remain a separate opt-in scope. The session stops when the user stops it or the target app disappears; it must never silently switch to another app.

### 4.2 Source adapters and capability reporting

Every source is an adapter behind one internal contract. A provider may expose multiple adapters, and each adapter has its own permission and coverage:

| Adapter | What it can provide | Background behaviour | What it cannot promise |
|---|---|---|---|
| Official API / partner API | Documented fields and actions within approved scopes | Depends on provider API | Unapproved private endpoints |
| Navigation Connect | Supported Waze / Google Maps trip telemetry | Yes, through the backend while the navigation app is in use | Arbitrary Waze police/camera notification feed |
| Android notification listener | Notification fields exposed by a selected app | Yes, when a notification is posted | Hidden app state or messages that are not in notifications |
| Accessibility UI observer | Visible UI structure/text for explicitly selected apps | Only when app/system UI events expose a visible interactive window | Arbitrary background-screen scraping |
| MediaProjection capture | User-approved visible screen capture, local OCR | Active capture session only | Reading a background app's hidden UI |
| Import / share intent | User-selected statements, files and shared content | On user action | Continuous live state |
| App launch/deep link | Launch/search/navigation handoff | On user action | A data-return channel unless a separate API exists |

A capability must not be marked "connected" merely because an app is installed or a global Android permission is enabled. Show the real coverage, e.g. "Waze navigation: trip location + ETA via Navigation Connect; incident text: notification/visible UI only if exposed."

### 4.3 One event bus and canonical evidence envelope

All source adapters emit the same envelope before any UI or intelligence code consumes an event:

```text
DriverApp / Navigation / Device / PublicRoadFeed
                    |
             Source Adapter
                    |
          Capability + Permission Gate
                    |
           Canonical Event Envelope
                    |
          Validation + Normalisation
                    |
          Correlation / Deduplication
                    |
        Driver Intelligence + Local Ledger
                    |
       Map / Work / Alerts / Review / Actions
```

Minimum envelope:

- Stable event ID and deduplication key.
- App package, source adapter and adapter version.
- Event family and typed event kind.
- Event time, observed time, received time and expiry.
- Location/route geometry when genuinely supplied.
- Raw evidence reference or safe fingerprint.
- Confidence, completeness and provenance.
- Permission/scope that allowed collection.
- Review status and retention class.

Do not let screens parse raw notification text or provider-specific payloads directly. Do not merge unrelated events solely because their text looks similar.

### 4.4 Driver intelligence engine

Build an event normaliser and rule engine around driver-relevant concepts:

- Navigation: route started, route changed, ETA changed, remaining distance, arrived, suspended, route deviation.
- Road: reported police, speed camera, crash, stopped vehicle, road hazard, roadworks, closure, congestion.
- Ride work: offer, accepted trip, pickup, passenger onboard, dropoff, completed/cancelled trip, fare/earnings update.
- Driver context: current position, heading, speed, shift state, saved vehicle, cost/km.
- Communications: selected WhatsApp group message previews and other explicitly enabled notifications.

Every road event should carry a type, source, reported/observed distinction, timestamp, expiry, location precision, direction/road segment when known, confidence and corroboration state.

The route-aware rule engine should:
1. Match an event to the active route corridor, not just straight-line proximity.
2. Check whether it is ahead of the driver, behind, opposite direction or on a nearby road.
3. Apply source-specific freshness and expiry rules.
4. Deduplicate repeated observations and merge corroboration without erasing provenance.
5. Notify only when the event is relevant to the driver's current route and configured alert policy.
6. Explain why the alert appeared and which source reported it.

Example: if Waze exposes "police reported ahead" through a notification or visible UI, BusyBee can classify it as **reported police**, attach Waze as the source, determine route relevance if location/direction are available, and surface an alert. It must not label a report as confirmed police presence. If no location is exposed, show an unlocated source alert rather than inventing a map pin.

## 5. Waze and Google Maps integration decision

### 5.1 Preferred background navigation bridge: Navigation Connect

Navigation Connect is the most directly aligned supported route for the requested workflow. It lets BusyBee create a trip, launch the consumer Google Maps or Waze app with a trip token, and receive trip telemetry in a backend while the driver uses the familiar navigation app. The documented data includes trip status, current location, ETA, remaining distance/time and, with the relevant feature, remaining route polyline and traffic conditions. Waze-only route-deviation events are supported.

This is a backend integration, not an Android-only SDK call. It requires a Google Cloud project, API enablement/app verification, OAuth, a service account and a backend to create trips and retrieve/consume telemetry. The app handles the consent prompt; the driver must approve sharing and reconfirm every 12 months.

For Poland, Google's current coverage table marks the traffic layer, driving directions/road snapping and pedestrian routes as available with good coverage. Coverage of Waze can differ. Supported minimum Android versions at the time of this record are Waze 5.15.5 for Navigation Connect, 5.20.0.2 for remaining-route reporting and 5.22 for route-deviation reporting; Google Maps 26.14 for Navigation Connect and 26.27 for remaining-route reporting. Google Maps route-deviation reporting is not supported.

Navigation Connect is currently Preview. Google states that API usage is free during Preview, but a billing-enabled Google Cloud project is still required. Standard trip telemetry updates every 60 seconds by default; high-frequency updates can be configured at 5 seconds. High-frequency updates, remaining-route reporting and route-deviation reporting trigger the Enterprise SKU, so those options must be treated as potentially billable after Preview. Do not assume Preview pricing is a permanent free tier.

### 5.2 Do not build on the retired Waze Transport SDK

Waze Transport SDK support ended on 1 November 2026; new partner registrations and downloads have stopped. It is not a viable new integration dependency.

Waze Deep Links remain useful for a simple handoff: search for a place, show a coordinate, or start navigation. They do not return a continuous trip-data stream to BusyBee. Use Navigation Connect when telemetry is required; use Deep Links only as the no-telemetry fallback.

### 5.3 Incident alerts are a separate capability

Navigation Connect's documented trip telemetry must not be confused with a complete Waze incident feed. It supplies navigation-session data, route/traffic updates and Waze route deviations. It does not document a general API for every police, camera or hazard report shown in Waze.

For those alert types, evaluate separate user-authorised notification and visible-UI adapters. Their capability status must say exactly what was observed and when. A background app's hidden screen is not readable through ordinary Android Accessibility or MediaProjection APIs.

### 5.4 Google Navigation SDK alternative

The Navigation SDK embeds a Google-powered navigation experience directly in BusyBee and exposes native navigation callbacks. It is an alternative if the product later decides to own the full navigation UI. It is not the same as observing the installed Google Maps consumer app. It also replaces the Maps SDK in the app, so it is a separate architectural choice, not a small add-on.

## 6. Android boundaries and safe automation model

The product must separate **observe**, **understand**, **recommend** and **act**:

- Observation is opt-in and app-scoped.
- Understanding runs locally where possible and records evidence/provenance.
- Recommendations are presented with confidence and rationale.
- External actions use documented APIs, Android intents/deep links or a clear user-confirmed handoff.
- Accessibility remains read-only in the initial integration architecture. Do not use it as an autonomous click/gesture agent.

Android's Accessibility API is not a general background-app scraping interface. It exposes UI events and visible interactive windows, and its content can be unavailable or stale. Android MediaProjection requires user consent and captures a display/window session, not a hidden app process. Notification access is a separate user-granted permission. Android 14 also requires the appropriate foreground-service type and runtime prerequisites for long-running services.

Google Play policy restricts using Accessibility to bypass platform controls or power autonomous action/decision agents. Any Accessibility-based capability must be necessary, narrowly scoped, prominently disclosed and documented. Prefer provider APIs, Navigation Connect, notifications, intents and purpose-built Android APIs whenever they satisfy the use case.

No root requirement, APK repackaging, private provider database access, silent TLS interception or provider request replay is part of the production design.

## 7. WhatsApp: remove the single-group feeling

The current implementation discovers groups from notification metadata and persists each discovered group. It only stores message previews for groups whose own tracking switch is enabled. That behaviour should become a proper **Messaging source manager**:

- Show WhatsApp and WhatsApp Business as separate app sources.
- Show all groups/conversations actually discovered through Android notifications.
- Allow multiple groups to be enabled independently.
- Provide Pause all, Resume selected, Clear one group and Clear all group data.
- Show last notification observed, number of captured previews and exact scope.
- Explain that Android notification previews are not full chat history and that no private WhatsApp database is read.
- Never silently re-enable a group after the user disables it.
- Do not persist a message body for a group that is off.

A previously enabled group remains enabled because the current preference is durable. The future UI must make that persisted choice visible and easy to revoke.

## 8. Map experience: the map becomes the driver's live workspace

### 8.1 Visual and interaction model

The map should be immersive and map-first. Do not stack old-style opaque control rows or route dialogs on top of it.

- **Top search surface:** one clear destination/business search field with a visible provider/status affordance and recent searches.
- **Inline results:** custom BusyBee result cards over the map, not a system search activity or a generic Android AlertDialog.
- **Place selection:** tap a result to focus the map, show its marker and open a compact place detail sheet with address, source, available hours/phone if licensed and navigation actions.
- **Quick filters:** contextual, horizontally scrollable chips for fuel, parking, charging, food, toilets, hazards and roadworks. Hide filters that are irrelevant at the current zoom/context.
- **Map controls:** floating locate/follow, 2D/3D/orientation and report actions with consistent iconography and reachable touch targets.
- **Bottom workspace sheet:** collapsed state shows active route/driver state and the most important live alert; expanded state shows next manoeuvre, ETA, road events, nearby driver services and source evidence.
- **Navigation mode:** remove exploratory clutter, increase route legibility, keep the next action and route-relevant warnings prominent.
- **Explore mode:** show useful nearby places and contextual cards without pretending that map geometry is live traffic.

### 8.2 Vehicle marker

Replace the generic fixed marker with a vehicle-aware, heading-aware marker:

- Draw a clean top-down silhouette selected from the saved vehicle category (compact/sedan, estate, SUV, MPV/van; taxi identity is a separate accent, not a different GPS source).
- Rotate it using a valid GPS course/bearing while moving, with wraparound-safe smoothing.
- Do not rotate from noisy compass heading while stationary; retain the last reliable course.
- Show a subtle accuracy halo only when GPS accuracy is known.
- Keep the marker visually above route and POI layers, with a clear tap target and driver-status card.
- Use the same vehicle identity in the map, vehicle profile and cost/offer calculations.

### 8.3 Native business search

Current Nominatim use is submit-based and is not an autocomplete implementation. The public Nominatim policy explicitly prohibits client-side autocomplete and requires an identifiable User-Agent, attribution, low request volume, caching and the ability to switch providers.

Therefore:
- Keep the search UI fully owned by BusyBee; do not launch Android's system search UI.
- Introduce a `PlaceSearchProvider` interface so the UI is independent of the geocoder.
- For a low-cost prototype, retain user-submitted Nominatim queries only, with caching and proper attribution; show results in BusyBee's own result sheet.
- For true search-as-you-type and richer business data, use a provider that explicitly supports it. Google Places SDK/API Autocomplete (New) supports programmatic predictions and custom result UI, but requires a Google Cloud project, API key, enabled billing, session tokens and field-mask/cost controls. A self-hosted Photon instance is an open-source OSM option with search-as-you-type, but requires operating the geocoder and its data; the public Photon demo is best-effort and has no uptime guarantee.
- Do not call public Nominatim on every keystroke. Its public service has a maximum of one request per second and prohibits client-side autocomplete; cache user-submitted searches and keep the provider replaceable.
- The current route calculation also uses the public OSRM demo endpoint. It is useful for prototyping but has no production SLA; before real driver reliance, use a properly hosted/licensed routing provider or operate the routing engine.

### 8.4 Map intelligence layers

The map should render normalised events, not source-specific widgets:

- Active navigation route and route corridor.
- Route-relevant road reports with direction and freshness.
- Waze/Maps trip position and ETA where connected.
- Official road closures and roadworks when validated feeds are integrated.
- Nearby driver-useful places.
- User-submitted reports, visually distinguished from official/partner reports.
- Data source and confidence available on every event detail.

No heatmaps, traffic-speed colours or police markers without a real source, location and timestamp.

## 9. Delivery sequence

### Milestone 0 — Source truth and privacy boundaries
- Add tests proving which package/source can emit which record.
- Expose active session target, selected app list, system-surface rules and source permissions in diagnostics.
- Verify no source stores content when disabled.
- Add source provenance to every new record.

**Exit:** we can explain every record shown in BusyBee and prove disabled sources do not ingest it.

### Milestone 1 — Connected Apps manager
- [x] Port the dynamic launchable-app catalog concept from App Observer.
- [x] Add a persistent, user-managed app registry with per-app notification controls.
- [x] Add per-app Uber/Bolt Accessibility capture gates.
- [x] Gate generic notification capture so newly enabled apps are opt-in and all other packages are ignored.
- [x] Add a global pause action and per-app saved notification/observation deletion controls.
- [x] Move WhatsApp group pause/view/clear controls into the Connected Apps manager; group discovery and each group's message previews remain separate opt-ins.
- [ ] Add source capability/health details and a unified app-scoped observation session manager.
- [ ] Replace the free-form platform-name capture flow with app selection.
- [ ] Integrate the generic App Observer screen-understanding engine; until then, generic app screen capture is explicitly unavailable.

**Exit:** the user can see and control exactly which apps and sources are active. No app is observed merely because it is installed.

**Current branch implementation:** ConnectedAppRegistry.kt, ConnectedAppStoreTest.kt, PlatformNotificationListener.kt, DriverAppAccessibilityService.kt, the Sources screen in MainActivity.kt, and the scoped launcher query in AndroidManifest.xml. This is the first functional slice, not the completed manager.

### Milestone 2 — Shared observation and intelligence engine
- Migrate the reusable App Observer local understanding components into BusyBee behind a source-neutral interface.
- Preserve local OCR/image labelling, structural UI evidence, learned screen states/transitions and explicit meaning rules.
- Keep raw OCR ephemeral unless a user-defined rule authorises specific text.
- Feed typed events into the canonical Provider Bridge / Driver Mirror ledger, not another disconnected database.

**Exit:** one selected app can generate explainable typed events that appear in BusyBee's Work/Map surfaces with provenance.

### Milestone 3 — Navigation Connect backend
- Verify project eligibility, preview terms, Poland coverage, required app versions and billing controls.
- Implement trip creation, token issuance, Google Maps/Waze deep-link launch and authenticated trip retrieval or Pub/Sub consumption.
- Add user consent/connection state and a clear disconnect path.
- Keep local GPS as fallback and show telemetry freshness.

**Exit:** a driver-started Waze or Google Maps trip produces verified live telemetry in BusyBee. No fake connection state.

### Milestone 4 — Route-aware event intelligence
- Add typed road-event classifiers and adapters for permitted notification/visible UI/public road sources.
- Add route-corridor matching, direction checks, freshness, deduplication and confidence.
- Add alert policy, audio/haptic controls and explanation/evidence details.

**Exit:** a real, timestamped source event is surfaced only when it is relevant to the driver's route; reported events are never described as confirmed facts.

### Milestone 5 — Map workspace redesign
- [x] Replace destination and route-choice AlertDialogs with a BusyBee-owned in-map results and route-choice panel.
- [x] Implement vehicle-category artwork and smoothed, camera-relative GPS heading rotation.
- [x] Surface selected Waze/Google Maps notification alerts in the map dock with source, evidence, freshness and no invented location.
- [ ] Build the full collapsed/expanded workspace sheet and navigation/explore modes.
- [ ] Make map filters and road intelligence contextual.
- [ ] Add a richer licensed/self-hosted business-search provider if type-ahead and business metadata are required.
- [ ] Validate on the Redmi Note 12 Pro 5G at normal and large font sizes, day/night, active route and dense POI areas.

**Exit:** the map is a useful driver workspace, not a map demo; core actions are reachable and the route/vehicle/events remain legible.

**Current branch implementation:** MainActivity.kt, MapSpatialData.kt, VehicleMarkerMath tests, RoutePlanner integration and NavigationAlertClassifier.kt. The search provider is still Nominatim submit-search and does not provide autocomplete or a complete business directory.

## 10. Acceptance criteria

- App inventory is not treated as consent or active connection.
- A disabled app produces no new content observations.
- A selected app's session cannot ingest another app's UI content.
- System-surface capture is a separately visible, revocable scope.
- Each source has a real capability and freshness state.
- WhatsApp supports multiple selected groups and obvious global pause/reset controls.
- Search results and place details render inside BusyBee.
- Vehicle marker follows the saved vehicle identity and valid GPS course.
- Waze/Google Maps telemetry is only marked live when Navigation Connect confirms it.
- A Waze police report is labelled as a report, not a verified police location.
- Every map alert shows source, time, freshness and location precision.
- All existing user databases migrate additively; no user records are discarded.
- No merge to `main` or release claim until the relevant CI, migration and on-device checks pass.

## 11. Research references

- [Navigation Connect overview](https://developers.google.com/maps/documentation/navigation/connect/overview)
- [Navigation Connect setup and supported app versions](https://developers.google.com/maps/documentation/navigation/connect/setup-overview-requirements)
- [Navigation Connect country coverage](https://developers.google.com/maps/documentation/navigation/connect/coverage)
- [Navigation Connect usage and billing](https://developers.google.com/maps/documentation/navigation/connect/usage-and-billing)
- [Waze Transport SDK retirement and migration](https://developers.google.com/waze/intro-transport)
- [Waze Deep Links](https://developers.google.com/waze/deeplinks)
- [Android package visibility](https://developer.android.com/training/package-visibility)
- [Android AccessibilityService](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService)
- [Google Play Accessibility API policy](https://support.google.com/googleplay/android-developer/answer/18265346)
- [Android NotificationListenerService](https://developer.android.com/reference/android/service/notification/NotificationListenerService)
- [Android 14 foreground-service type requirements](https://developer.android.com/about/versions/14/changes/fgs-types-required)
- [Nominatim usage policy](https://operations.osmfoundation.org/policies/nominatim/)
- [Google Places Autocomplete (New)](https://developers.google.com/maps/documentation/places/android-sdk/place-autocomplete)
- [Photon geocoder](https://github.com/komoot/photon)
