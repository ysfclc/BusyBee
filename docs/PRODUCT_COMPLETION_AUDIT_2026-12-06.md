# BusyBee Product Completion Audit — 2026-12-06

Status: active engineering audit. This is a working defect register and acceptance plan, not a declaration that the product is complete.

## Product standard

BusyBee is one driver operating experience. Drive, provider activity, offers, navigation, places, money and driver setup must share explicit state and consistent actions. A feature is not complete because it compiles or appears on screen; the driver must be able to understand its state, act on it, recover from errors and trust its source.

## Verified findings on main before this increment

- The map already has route planning, alternative route display, turn steps, voice announcements, GPS progress, camera follow, off-route recalculation and multi-stop route geometry.
- Nearby POIs are loaded from OpenStreetMap/Overpass and rendered as markers with labels/details.
- POI markers had no marker-click listener or feature-to-marker action mapping. A driver could see a parking/food/fuel marker but could not turn that marker into an in-app route destination. This increment adds a BusyBee-owned place details panel with Directions, Save Place and Open in Maps actions.
- Transient camera/guidance fields remain in `MainActivity`, while the selected `RoutePlan`, ordered personal stops, route origin, phase and progress are persisted in `DriveSessionStore`. On process restoration, a formerly navigating session becomes an interrupted route preview and requires explicit resume. Provider-accepted and active passenger-trip continuity are still not implemented.
- No provider-neutral active-trip state is connected to the map/navigation lifecycle. A planned route is not the same entity as a provider-accepted ride or an active passenger trip.
- Ride app capture currently recognises Uber (`com.ubercab.driver`) and Bolt (`ee.mtakso.driver`). FreeNow is not currently recognised by the ride notification/accessibility identity mapping.
- The accessibility observer is explicitly read-only. Notification/accessibility capture is partial user-visible evidence, not an official API connection or proof that an offer is still actionable.
- No verified provider API adapter currently demonstrates simultaneous live offer ingestion, provider accept/decline, or coordinated pause of competing apps.
- Route search/routing currently uses public Nominatim and the public OSRM demo service. These are prototype dependencies and must not be presented as production-grade search/routing or live traffic.
- OSM roadwork/hazard observations and map POIs are reference/community data, not verified live traffic telemetry.

## Active defect register and order

### P0 — Make the map usable as a driver tool

- [x] Make visible POI markers selectable and provide in-app place details, saved-place action and route action.
- [x] Make search results, route start/destination/personal-stop markers, OSM road observations and private driver-report markers tappable through one shared marker-action registry. Personal-stop markers expose a direct remove-from-route action.
- [ ] Validate POI hit targets, detail panel placement, marker density and actions on a physical Android device.
- [ ] Replace the generic-looking vehicle marker with one deliberate taxi/vehicle silhouette system. It must remain recognisable at normal zoom, 2D/3D tilt, all headings and day/night styles; vehicle category must visibly affect the silhouette.
- [x] Make navigation mode visually distinct from Explore: hide the Explore filter rail and offer pulse, prioritise a dedicated top manoeuvre prompt with direction/distance, and keep the bottom driver dock compact.
- [x] Improve the existing taxi marker's legibility with a larger 76 dp render and a higher-contrast roof light; final visual acceptance still requires device review.
- [x] Improve route-line hierarchy with a day/dusk/night-aware casing beneath the active route so the line separates from the basemap.
- [ ] Improve navigation camera behaviour so the highlighted route, current vehicle position, next turn and destination remain composed as one connected scene across turns, reroutes and stops.
- [x] Audit map marker tap outcomes for route endpoints, personal stops, reports, road events, POIs and search results; each now opens a BusyBee-owned detail/action panel. Physical-device hit-target validation remains pending.

### P1 — Establish real application state

- [x] Introduce a persisted Drive session model with explicit phases: route preview, navigating, arrived and interrupted.
- [x] Persist/restore the selected route, ordered personal stops, destination, navigation phase and last confirmed progress without automatically resuming unsafe guidance after process death.
- [ ] Separate a planned navigation route from a provider offer, provider-accepted ride and active passenger trip. Correlate only with source evidence; never infer that a route was accepted.
- [ ] Define transitions and recovery for app backgrounding, process recreation, GPS loss, route failure, off-route rerouting, provider cancellation and arrival.
- [x] Add a shared, read-only provider lifecycle projection from the durable event ledger for Drive and Work. Offer and trip states remain separate per provider; freshness and source are visible.
- [ ] Complete a single provider-trip domain state machine with explicit correlation, background/GPS-loss recovery and subscriptions across every screen.

### P1 — Provider workflow and source truth

- [ ] Verify FreeNow package identity from the installed app/catalogue before adding any hard-coded package mapping.
- [ ] Add source capability reporting per provider: official API, notification, foreground accessibility observation, import or manual input. Never label partial capture as a verified connection.
- [x] Project exact-package, package-scoped Uber/Bolt accessibility observations into the durable provider event ledger with source method, evidence fingerprint and missing-field completeness. Ambiguous trip screens remain observations; incomplete offers remain unranked.
- [ ] Improve event lifecycle correlation for offers, accepted rides, active trips, completion and cancellation using durable IDs/evidence where available. The current projection deliberately keeps offer and trip lanes separate until explicit provider correlation IDs are available.
- [ ] Build simultaneous offer comparison only from fresh, comparable, source-labelled offers; expose unknown currency, stale evidence and missing fields.
- [ ] Investigate a safe competing-app workflow. Android public APIs do not grant BusyBee arbitrary force-stop authority; do not promise automatic pausing until a supported, policy-compliant mechanism is proven. Provide explicit user-confirmed handoff/fallback where automation is unavailable.

### P2 — Production map/data quality

- [ ] Replace public demo routing/search dependencies with a production-appropriate provider or a documented self-hosted/licensed deployment, including attribution, rate limits, retries, caching and outage behaviour.
- [ ] Distinguish route estimate from traffic-aware ETA; never imply live traffic without a verified source.
- [ ] Add POI category-specific detail and entrance/access context where source data supports it; retain source/freshness and coordinate precision.
- [ ] Make road observations route-relevant only when coordinates and direction/route matching justify the claim.

## Acceptance gates for every APK

1. Source review confirms no unrelated feature or stored-data path was removed.
2. Unit tests cover state transitions, persistence, route/POI actions, parsing and recovery where applicable.
3. CI compiles and tests the exact merge candidate; signed APK assembly and signature verification pass.
4. Release source commit, APK digest, signer and release asset are recorded.
5. Physical-device checks cover cold start, update install, map interactions, navigation, permission denial, GPS loss, process recreation and day/night rendering. If no device test was run, the release must say so plainly.
6. A build passing CI is not visual acceptance and is not proof of provider API connectivity.

## Non-negotiable preservation rules

- Keep one active development line based on `main`; use old branches only as read-only recovery sources unless a specific change is reviewed and ported.
- Do not delete user ideas or implemented features to simplify architecture. Replace duplicate implementations only after parity tests and recovery evidence exist.
- Do not invent provider APIs, live traffic, offer expiry, event timestamps, coordinates or trip state.
- Keep raw evidence and provenance; unknown values remain unknown.
- Every visible action must either work or be clearly unavailable with a reason.

## Released map-place increment

- PR #44 merged as `32a62bbd3cbcb14089cfa002d9d70d07fdb6ef9b`.
- Signed APK: [BusyBee build-816](https://github.com/ysfclc/BusyBee/releases/tag/build-816).
- APK SHA-256: `d5293dc3d687b55d30b748b3ee8c2aaefa88824b8f750621c52771885e035b6d`.
- Android unit tests, signed release assembly, v2 signature verification and release upload passed in [workflow run #816](https://github.com/ysfclc/BusyBee/actions/runs/47692033333).
- Physical-device interaction and visual acceptance remain pending.

## Released Drive-session increment

- PR #45 merged as `6ca1d13584c987201b22854b5ffe11f778a7d8ff`.
- Signed APK: [BusyBee build-818](https://github.com/ysfclc/BusyBee/releases/tag/build-818).
- APK SHA-256: `05a42b28c4698b26265fa147305d94b2e720a8eba42a85a2f51b1b10940d2331`.
- Android unit tests, signed release assembly, v2 signature verification and release upload passed in [workflow run #818](https://github.com/ysfclc/BusyBee/actions/runs/47693239794).
- Process-restored navigation requires explicit resume; provider active-trip state remains separate and unimplemented.

## Released navigation-cockpit increment

- PR #46 merged as `2db3d770532f9b6e90098007c769e1585f561c7b`.
- Signed APK: [BusyBee build-821](https://github.com/ysfclc/BusyBee/releases/tag/build-821).
- APK SHA-256: `75802bb4a535eb3194e3207679ef8d5b39aee761364e66078e6e6ade2aa1c669`.
- Android unit tests, signed release assembly, v2 signature verification and release upload passed in [workflow run #821](https://github.com/ysfclc/BusyBee/actions/runs/47694785389).
- Physical-device navigation and vehicle-marker visual acceptance remain pending.

## Released scoped provider-observation increment

- PR #47 merged as `3bdcdeeb64af08b201d564b23415641d43c1f511`.
- Signed APK: [BusyBee build-826](https://github.com/ysfclc/BusyBee/releases/tag/build-826).
- APK SHA-256: `b5526c634d4c89ca905306183e535644dbacf08397370e842598d8370fa452e7`.
- Package-scoped Uber/Bolt accessibility observations are projected into the Provider Bridge ledger with source evidence and explicit completeness; ambiguous lifecycle phrases remain observations.
- FreeNow, official provider APIs, unified active-trip reduction and automatic competing-app pausing remain unimplemented.

## Released map marker interaction increment

- PR #48 merged as `bea989a0c36b55f60eb39527cd97296ada1bff76`.
- Signed APK: [BusyBee build-828](https://github.com/ysfclc/BusyBee/releases/tag/build-828).
- APK SHA-256: `0de5d7366a4acbf09ad6a4c022d712920ddc240d1e3154848e0b891c9caf2b22`.
- Android unit tests, signed release assembly, v2 signature verification and release upload passed in [workflow run #828](https://github.com/ysfclc/BusyBee/actions/runs/47711346142).
- All map marker types route through the shared action registry; physical-device hit-target validation remains pending.

## Released provider journey projection increment

- PR #49 merged as `86e2b1c678dcbcb7bfb6fe3ef3a291126083ef5a`.
- The read-only Provider Bridge projection now keeps latest offer and trip evidence lanes separate for each supported provider, prioritises a fresh observed active trip in Drive, and surfaces source/freshness/completeness in Work.
- Accepted does not imply started; two lanes are not correlated without a shared explicit provider ID.
- Signed APK: [BusyBee build-831](https://github.com/ysfclc/BusyBee/releases/tag/build-831).
- APK SHA-256: `2ce15cce763a7f7cfc98c0088a9e641024638c3a50991366393eda1d87ccf54b`.
- Android unit tests, signed release assembly, v2 signature verification and release upload passed in [workflow run #831](https://github.com/ysfclc/BusyBee/actions/runs/47713139605).
- The read-only Provider Bridge projection keeps offer and trip evidence lanes separate for each supported provider, prioritises a fresh observed active trip in Drive, and surfaces source/freshness/completeness in Work. Accepted does not imply started; separate events are not linked without explicit provider identity.
- Physical-device provider refresh and stale/fresh presentation checks remain pending.

The active route now receives a contrasting casing beneath the existing route line. The casing color adapts to day, dusk and night basemaps; route geometry, navigation calculations and route state are unchanged. Unit tests cover the visual policy. Physical-device visual acceptance remains pending.

## Released mainline capture and map increment — 2026-12-07

- Main commit: `44488840390ccba279c45659c4d34c750a5ad96d` (GitHub commit signature verified).
- The increment adds privacy-preserving per-package capture-health counters/timestamps/outcomes; captures ordinary visible screens only from explicitly selected exact-package Uber/Bolt Driver apps; separates fresh offers from older stored offers using a 15-minute freshness policy; refreshes source health after returning from provider apps; and improves map rendered-feature hit testing, map palettes, driver-source controls, POI resolution and road-report symbols.
- Workflow [#861](https://github.com/ysfclc/BusyBee/actions/runs/47732520654) passed all 29 steps: actionlint, Rust tests/native builds, Android tests, owned-app observer POC tests/build, persistent release-key preparation, release assembly, APK signature verification, provenance/checksum generation and publication.
- Signed prerelease: [build-861](https://github.com/ysfclc/BusyBee/releases/tag/build-861), package `com.ysfclc.busybee.drivercommandcentre`, version `0.1.861`; GitHub release asset metadata reports APK SHA-256 `382f89d214b9fe3d53bfe4b60766fcaf9b10b66749f9709a980c6dc639235e81`.
- **Not accepted on device:** map marker hit targets and visual hierarchy, capture permission/health behavior, actual Uber/Bolt screen coverage, update-over-existing data continuity, navigation/GPS lifecycle and day/night appearance still require the Redmi Note 12 Pro 5G.
- This is a CI-verified source/release increment, not evidence that the earlier user-reported BB-001/BB-002 runtime defects are resolved. The STOP-WORK stabilization gate remains active; no additional feature work is authorised by this verification record.
