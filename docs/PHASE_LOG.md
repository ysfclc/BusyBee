## 2026-11-27 — Map-first consolidation and signed mainline release

**Status:** merged and CI-verified; target-device acceptance pending.

- Merged PR #16 into main as `954bf872d29ea3e43c23f80d615487c902dbc8cc`, consolidating the map-first app shell, adaptive launcher artwork, lifecycle-safe MapLibre host, crash diagnostics, native capture workflows and typed Provider Bridge.
- Closed superseded source PRs #3–#9, #14–#15 and duplicate roadmap PR #25. Branches are retained for rollback/history; they are not active release lines.
- Kept PR #29 draft because its `busybee_driver_activity.db` third-database migration remains the active read source on that branch and has not completed device parity/read-path cutover.
- Corrected the mainline release workflow to use the existing `BUSYBEE_KEYSTORE_BASE64` and `BUSYBEE_KEYSTORE_PASSWORD` secrets, discover the private-key alias, and refuse debug-only main releases. Added a CI guard for the production package ID and launcher resources.
- Added the canonical Maven Central Robolectric dependency endpoint after intermittent HTTP 429 failures from repo1.
- Workflow #627 passed actionlint, Rust tests/native builds, Android tests, owned-app observer POC checks, signed release assembly, apksigner verification and checksum/provenance generation.
- Published signed APK [build-627](https://github.com/ysfclc/BusyBee/releases/tag/build-627), package `com.ysfclc.busybee.drivercommandcentre`, version `0.1.627`, SHA-256 `d7b6abde654677352a45ae06c07935b378f0eff8346d7992b25ed177115b7af4`. Its certificate digest matches signed build #622.
- Physical-device install/upgrade, launcher appearance, repeated tab interaction, GPS/navigation and permission-gated capture smoke tests remain pending. CI success is not device acceptance.

# Phase Log

## 2026-11-05 — Phase 1: product and architecture lock

**Status:** merged to `main`  
**Merge commit:** `70138166aabdc5143cbe1facbea22c9c705ec9d4`

Completed:
- Locked the provider-neutral, multi-source aggregator direction.
- Recorded the product charter, system architecture, source register, ADRs and phased roadmap.
- Established Rust as the deterministic domain core and Kotlin as the Android platform/UI layer.
- Defined provenance, freshness, licence, privacy, evidence-fusion and source-health requirements.
- Corrected three ShellCheck findings in the existing import workflow.
- Added Rust workspace tests and Android unit-test execution to the importer before APK assembly.
- Confirmed the existing `incoming/foundation.zip` is a 1-byte placeholder and must not be imported.

Verification boundary:
- The original importer runs actionlint before archive validation, repository creation or any push. The three reported ShellCheck findings were corrected in the committed workflow.
- The importer has not yet been re-run against a real project archive. Its first valid archive import is the final CI verification gate.
- The connected GitHub integration can edit BusyBee, but repository creation is delegated to the workflow's `REPO_CREATE_TOKEN` secret. Secret presence cannot be inspected through the repository contents API.

## Phase 2 — executable foundation

**Status:** queued

Exit criteria:
- A complete source snapshot is imported into a dedicated private `driver-command-centre` repository.
- Rust workspace tests pass.
- Android unit tests pass.
- CI produces an APK.
- The app launches on a real Android device and renders the pilot map.

## 2026-11-05 — Phase 2: executable foundation (implementation checkpoint)

**Status:** source merged to main; CI validation passed; device and release-signing gates pending.

Implemented:
- Kotlin Android app with MapLibre map surface and OpenStreetMap attribution.
- Kraków pilot camera, map gestures, recenter and pitch toggle.
- Rust road-event domain crate with freshness/TTL tests.
- JNI bridge called from the Android app.
- Stable release application ID; debug uses a separate suffix.
- Signed release workflow with persistent keystore requirement, signature verification and downloadable artifact.
- Debug APK fallback for build validation when signing secrets are not yet configured.

Signing dependency:
- The four persistent Android signing secrets are documented in docs/ANDROID_SIGNING.md.
- The same keystore is required for every future update. No random CI signing key is generated.

Scope boundary:
- This is the executable map/core foundation only. Multi-source connectors and live road intelligence begin in Phase 3.

### CI verification — 2026-11-05

- Workflow run: 42107024805 (success).
- actionlint: passed for all repository workflows.
- Rust workspace tests: 4 passed.
- Rust native libraries: built for arm64-v8a, armeabi-v7a and x86_64.
- Android unit tests: passed.
- Debug APK: assembled and uploaded as artifact BusyBee-Driver-Command-Centre-debug-9 (19,710,964 bytes; expires 2026-11-12).
- Release APK: not built because persistent Android signing secrets were absent at build time.
- Real-device install/launch: not yet verified.

## 2026-11-05 — Phase 3: Driver Data Mirror (first vertical slice)

**Status:** implementation committed; CI and real-device verification pending; provider-specific import adapters not yet validated.

Implemented:
- Replaced the irrelevant nearby-amenity map screen with the Driver Data Mirror as the app's primary experience.
- Added a local SQLite source ledger and canonical records for platform, record type, external ID, timestamp, route, distance, gross, fees, bonus, currency and status.
- Added a provider-neutral CSV import path through Android's system file picker.
- Preserved every imported raw row in a separate evidence table, including duplicates; canonical fingerprints prevent duplicate financial/activity records from being counted twice.
- Added import history, recent cross-platform activity, source-row evidence preview and initial financial rollups.
- Missing amounts remain unknown. Headline totals are PLN-only; foreign currencies are excluded rather than incorrectly converted. Known net remains incomplete unless gross, fees and bonuses are all present.
- Added parser tests for quoted fields, escaped quotes, missing values, required headers and comma decimals.
- Removed unused location permissions and the unused map renderer dependency from this milestone.

Boundaries:
- This is a generic import contract, not a direct Uber/Bolt integration. Real provider statement formats must be validated against user-owned exports before adapter claims are made.
- No account linking, scraping, notification listener, network upload or background collection is implemented.
- Vehicle costs, statement reconciliation, temporal/zone analytics and road-intelligence fusion remain future work.

Verification:
- Source and tests are committed to `main`.
- Automated build status and device install/launch have not yet been confirmed in this checkpoint.

## 2026-11-05 — Driver Command Centre product build

**Status:** route-planning build at commit 39bf6fadd6ddcf7443295377da75809a753bf01f passed Android unit tests and APK assembly; recurring-payment and source coverage additions are now in the next checkpoint.

Delivered:
- Five product surfaces: spatial map, offer command, earnings mirror, driver hub and source network.
- MapLibre map with tilted camera, OpenStreetMap attribution, Overpass mapped roadwork/hazard observations, Open-Meteo current weather, private driver reports and destination route planning using Nominatim + OSRM, with external turn-by-turn handoff.
- Offer Desk with opt-in Android notification listener, manual structured offer entry, vehicle cost per km, pickup-distance, minimum net/hour and passenger-rating rules; ranking is deterministic by estimated net hourly value.
- Driver Hub with local document references, reminders, recurring insurance/payment schedules, completion history, WhatsApp TXT export import/search and trusted service contacts.
- Source catalogue explicitly separates live integrations from credential/partner-dependent providers.
- Unit tests cover offer economics and filtering.

Boundaries:
- Platform notifications may not contain all trip fields; missing details require driver review. No private app database access, unsupported partner API claims or automatic offer acceptance.
- Route planning uses public low-volume OSM geocoding/routing services; turn-by-turn guidance is handed to an installed navigation app.
- Current map event data is mapped road observations, not a real-time traffic-speed service.
- Personal data stays on-device; chat exports and notification capture are opt-in.

## 2026-11-05 — Spatial map upgrade

The map renderer moved from a flat OSM raster layer to OpenFreeMap Liberty vector styling with 3D building extrusions and a tilted neighbourhood camera. MapLibre's official Android example documents Liberty's building extrusion support. The app still labels roadwork/hazard data as mapped observations, not live traffic speeds.

## 2026-11-06 — Driver economics and distribution checkpoint

**Status:** implementation committed; workflow run 42 succeeded end-to-end. Rust tests, Android unit tests, debug APK assembly and publication as a private-repository GitHub Release asset all passed. The earlier Actions artifact upload failure was resolved by moving APK distribution to GitHub Releases.

Delivered in this checkpoint:
- Added deterministic driver analytics grouped by platform and recorded trip start hour.
- Estimated net after vehicle cost only when gross, fees, bonus and distance are all present; incomplete rows remain excluded and surfaced as data gaps.
- Added per-platform economics, source coverage, import history and original evidence previews to the Driver Mirror screen.
- Documented analytics semantics and explicit limitations: no effective hourly wage, weekday/zone analysis or dead-mileage claim without duration and empty-distance source data.
- Verified Kraków MSIP open-data access options, ZDMK's human-readable roadworks register and the GDDKiA DATEX / Geoportal access boundaries in the source register.
- Replaced Actions artifact distribution with a versioned prerelease asset to avoid the exhausted artifact quota.

Verification:
- Workflow run 41: actionlint passed, Rust tests passed, Android unit tests passed, debug APK assembly passed; Actions artifact upload failed solely because storage quota was exhausted.
- Workflow run 42 (success): actionlint passed, Rust tests passed, Android unit tests passed, debug APK assembled and published at https://github.com/ysfclc/BusyBee/releases/tag/build-42.
- Persistent release-signing secrets were not present in run 42; the published APK is debug-only (`.debug` application ID) and cannot update the signed production package. Configure the four secrets in docs/ANDROID_SIGNING.md to publish an install-over-existing signed APK.

## 2026-11-06 — Route-choice improvement

Implemented route alternatives in the map: the route planner requests up to three OSRM candidates, ranks fastest first with distance as a tie-breaker, removes duplicate metric pairs, and lets the driver select an alternative in-app. The selected route remains explicitly labelled as an OSRM estimate, not live-traffic guidance. Added unit tests for ordering, deduplication and candidate limits.

Workflow run 46 succeeded end-to-end: actionlint, Rust tests, Android unit tests, debug APK assembly and GitHub Release asset publication all passed. Download: https://github.com/ysfclc/BusyBee/releases/tag/build-46. The APK is debug-only because persistent release-signing secrets are still not configured.

## 2026-11-15 — Uber/Bolt provider activity integration stress test and design baseline

**Status:** research/design recorded on `docs/provider-activity-integration-design`; no production integration or app code changed.

User requirement clarified:
- BusyBee should investigate observing ride-hailing activity inside the provider app process at the plaintext boundary: outbound request data before TLS encryption and inbound response data after TLS decryption.
- This is materially different from VPN packet capture, notification access, screen capture, OCR or Android usage statistics.
- Desired downstream capability is a unified, provider-neutral offer/trip activity stream feeding the Driver Data Mirror and Offer Desk.

Repository baseline confirmed:
- Phase 3 already contains a local-first Driver Data Mirror, CSV evidence ledger, notification/manual Offer Desk inputs and source-provenance direction.
- Existing app/repo documentation does not claim a direct Uber/Bolt API or in-process integration.
- No existing implementation was changed during this design pass.

Technical findings:
- In-process plaintext observation is technically plausible in controlled/authorised instrumentation environments.
- Frida Server generally relies on privileged/root access for injection into an unmodified target process; Frida Gadget is loaded by the target app and the Gadget route requires a modified/re-signed target APK.
- Re-signing a third-party app can invalidate its original signature and may break integrity/attestation, updates, pinning, login or other functionality. Current Uber/Bolt compatibility is unverified.
- A BusyBee APK cannot simply inject Gadget into untouched Uber/Bolt processes on stock Android.
- VPN packet observation does not ordinarily reveal HTTPS plaintext.
- Android notifications and user-visible capture are separate, limited adapters, not substitutes for the requested process-level observation.
- No evidence currently establishes that current production Uber/Bolt builds can be instrumented reliably, permissibly and without compromising their operation on the driver's daily phone.

Decisions:
- Preserve plaintext-boundary observation as an explicit research requirement; do not silently downgrade the goal to OCR or VPN metadata.
- First validate outbound and inbound plaintext observation in an owned Android test app and local test endpoint.
- Then assess documented/provider-permitted Uber and Bolt input paths independently.
- Keep production adapters source-neutral and decouple the domain model from Frida, TLS internals, provider networking libraries and UI structure.
- Separate observation from action. Initial flow is observe → normalise → explain → hand back to the official provider app. No request replay or unsupported auto-accept.
- Do not make root, APK repackaging, bypassing anti-tamper/authentication/pinning, or modified provider apps a production dependency.
- Require provenance, event/receive timestamps, field completeness, redaction, stale-event handling, deduplication, conflict visibility and explicit source-health states.

Next design/engineering sequence:
1. Design the owned Android plaintext-observation test harness and synthetic offer lifecycle.
2. Define and test the provider-neutral adapter/evidence envelope against the current Rust/SQLite domain.
3. Complete separate Uber and Bolt access/terms/capability assessments.
4. Validate real user-owned export samples and reconciliation.
5. Only then decide whether any provider-specific live adapter is supportable.

Detailed record: [Platform Activity Integration — Research and Design](PLATFORM_ACTIVITY_INTEGRATION.md). The next experiment is specified in [Plaintext Observer Proof of Concept — Design](PLAINTEXT_OBSERVER_POC.md): owned Android app, local HTTPS fixture, outbound/inbound observation, synthetic lifecycle, redaction and instrumentation-health tests.

Verification boundary:
- This commit is documentation/architecture only. No provider APK was modified, no third-party app was instrumented, no device root or access-control bypass was attempted, and no BusyBee APK was built for this change.
- The owned test harness is the next implementation task; no plaintext-capture acceptance test has passed yet.


## 2026-11-15 — Native Provider Bridge product design

**Status:** design baseline committed to branch `design/native-provider-bridge`; implementation not started.

User outcome clarified:
- The driver wants to see their Uber/Bolt driver-app data inside BusyBee through a native-feeling, API-like integration.
- This is a product outcome, not a request to make an instrumentation console or expose raw network payloads.
- BusyBee must present one unified view of offers, offer outcomes, active/completed trips, trip details, fare components, payouts and history wherever the source actually exposes those fields.

Repository inspection:
- DriverMirrorStore.kt holds CSV-imported trip/earnings records and raw import evidence in busybee_driver_mirror.db.
- DriverCommandStore.kt holds offers and captured notification records in a separate busybee_command_centre.db.
- PlatformNotificationListener.kt extracts visible notification title/body for recognised ride-platform packages.
- MainActivity.kt has Offers, Earnings and Sources surfaces, but no typed provider adapter registry, capability discovery, unified event stream or verified connection-health model.
- Thus the current app has useful partial inputs, but not a first-class provider integration. Its two data stores are not yet reconciled.

Design decisions:
- Add a first-class internal Provider Bridge API with one typed adapter contract per provider.
- Normalise every input into provider-neutral offer/trip/earnings events; UI and analytics never parse provider-specific notification text, JSON or CSV directly.
- Add capability discovery (offers, offer lifecycle, active/completed trips, route/distance/duration, fare breakdown, payouts, session and history) and explicit states for available, partial, permission-required, approval-required, unsupported, blocked and unknown.
- Connected Apps UX shows source method, last event/sync, capability coverage and health. Detecting an installed app or granting notification access does not equal a verified API connection.
- Driver Mirror becomes the unified timeline and overview. Every event shows provider, source method, event/receive time, freshness and evidence/field completeness.
- Keep provider acquisition separate from canonical API and UI. Official documented access first; user-owned exports for authoritative history; Android-native notification/share signals as partial live inputs; plaintext instrumentation remains a separate feasibility track.
- Do not fabricate fields, call gross profit, replay requests, bypass app protections or claim provider API access without proof.
- Reconcile existing offer/notice and import stores with non-destructive versioned migrations; no third disconnected store.

Next implementation slices:
1. Typed Provider Bridge domain contract, adapter registry, capability and health models.
2. Unified event repository/ledger and non-destructive reconciliation of existing stores.
3. Connected Apps UX and Driver Mirror activity timeline using current notification/import data.
4. Validate provider-specific source access and add only supported live adapters.
5. Reconcile trips and earnings against user-owned statements and build verified driver economics.

Detailed design: [Native Provider Bridge](NATIVE_PROVIDER_BRIDGE.md).

Verification boundary:
- This checkpoint is design only. No Android app code, database schema, provider integration or APK was changed. The next implementation issue tracks the Provider Bridge contract and unified timeline.


## 2026-11-15 — Native Provider Bridge core contract

**Status:** first implementation slice committed on `feat/native-provider-bridge-core`; review/CI pending.

Implemented:
- Added provider-neutral Kotlin domain types for Uber, Bolt and future providers.
- Added capability reports and explicit connection states; a synthetic fixture can only report `PARTIAL`, never a verified provider connection.
- Added typed offer, trip and earnings payloads with provider identity, adapter identity/version, acquisition method, event/receive/expiry times, correlation/external IDs, completeness, evidence retention/redaction and dedupe key.
- Added adapter registry keyed by adapter identity, allowing multiple acquisition methods for one provider.
- Added repository ingestion boundary and in-memory implementation with provider-scoped idempotency and chronological ordering.
- Added deterministic synthetic adapter and unit tests for idempotency across adapter sources, provider-scoped keys, ordering, partial fields, stale/late-expired events, multi-source registration and honest synthetic connection state.

Safety/correctness details:
- A late-arriving event whose expiry is already in the past remains ingestible and is marked stale; expiry is not treated as a reason to erase evidence.
- Missing fields remain null and are represented in completeness metadata.
- No third SQLite database was introduced. Existing DriverMirrorStore and DriverCommandStore schemas/data remain unchanged.
- No Uber/Bolt live adapter or provider access is claimed.

Verification boundary:
- Source and test files are committed to the feature branch. A dedicated Android validation workflow has been added; its execution result is pending.
- This is the domain/API foundation only; existing offers, notices and imported records are not yet routed through the new repository or shown in a unified timeline.


## 2026-11-15 — First unified Driver Mirror projection

**Status:** implemented on the same feature branch; Android validation workflow running.

- Added a read-only projector that adapts existing offers, captured notifications and imported Driver Mirror rows into the canonical ProviderEvent envelope.
- Existing SQLite databases remain the source of truth. The projector performs no schema change, migration, deletion or rewrite; it creates an in-memory unified query from the two existing stores.
- Added a Connected Apps section for Uber Driver and Bolt Driver that distinguishes notification permission and observed/imported record counts from a verified provider API connection.
- Added a unified Driver Mirror activity list with provider, event type, event time, receive time, source method, field completeness and missing-field disclosure.
- Imported currency values are only represented as Money when they are valid three-letter currency codes; malformed/unknown currency does not crash the timeline or get silently converted.
- Non-finite legacy offer values are omitted from typed amounts and marked missing rather than crashing projection.
- Provider-side acceptance/decline actions remain in the official driver apps.

Remaining work:
- Durable cross-source reconciliation and conflict/evidence handling.
- Persisted source capability/health and last-sync tracking.
- Real provider access validation and real-device acceptance.

Verification:
- Dedicated Android validation workflow was added and is executing for this PR. No test/build result is claimed until the run completes.

## 2026-11-15 — Durable Provider Bridge event ledger

**Status:** implemented on `feat/native-provider-bridge-core`; CI verification pending.

Delivered:
- Added a versioned `provider_events` table to the existing `busybee_driver_mirror.db`; no third database was created.
- Added an additive SQLiteOpenHelper migration from schema version 1 to 2. Existing imports, raw evidence and records are neither rewritten nor deleted.
- Added a durable `SqliteProviderEventRepository` implementing the same ProviderEventRepository contract used by the in-memory test repository.
- Added a versioned binary event codec (Base64 storage envelope) covering every typed payload, nullable fields, provider/adapter/source metadata, completeness, evidence and dedupe identity. Unknown format versions and malformed payloads fail rather than being silently accepted.
- Changed the legacy projector to ingest into the durable repository and read the unified timeline from it. Existing source stores remain authoritative; projection is repeatable and idempotent.
- Offer lifecycle dedupe keys now include status, so a pending offer and its later accepted/rejected/expired/cancelled state can coexist as distinct observations rather than the first state hiding later changes.
- Added codec round-trip tests for offer, trip, earnings and observation payloads, plus an unsupported-version test.

Data-safety boundaries:
- The migration is additive and transactional under Android's SQLiteOpenHelper upgrade flow.
- The event ledger stores the canonical normalised event envelope; original import evidence remains in the existing raw_evidence table and notification/offer evidence remains in the command-centre store.
- No existing financial totals or source rows are rewritten, merged or deleted. Durable event persistence is not yet a claim that source records have been fully reconciled or conflict-resolved.
- No provider API or plaintext observation path is implemented or claimed.

Next:
- Verify migration and repository behaviour on Android, including persistence across process restart and preservation of a pre-existing version-1 database.
- Add durable conflict/reconciliation records and persisted adapter health only after the storage acceptance tests pass.
- Continue owned-app plaintext-boundary validation separately from production provider access.

## 2026-11-15 — Owned Android plaintext-observer harness (implementation checkpoint)

**Status:** source implemented on `feat/native-provider-bridge-core`; Android CI and controlled emulator execution pending. No provider app or provider account was touched.

Delivered:
- Added an isolated Android application project under `research/plaintext-observer/android`; it has a separate application ID and does not add dependencies or runtime permissions to BusyBee.
- Added explicit app-owned plaintext boundaries: outbound JSON after serialisation and immediately before HTTPS transport; inbound response body after TLS decryption and before JSON parsing/state handling.
- Added a deterministic local Python HTTPS fixture that returns a synthetic offer-observed → offer-updated → offer-expired lifecycle.
- Added an ephemeral local CA/server-certificate generator. Private keys and certificates are ignored by Git; only the user-installed local CA is used by the test app's dedicated network-security config.
- Added a Frida script that hooks only the two methods in the owned POC package and emits allowlisted fields. Secret/token/cookie/password-like fields are never printed; raw payloads and headers are omitted.
- Added a reproducible runbook covering build, local HTTPS, adb reverse, test CA installation, Frida attachment, expected evidence and cleanup.
- Extended Android validation CI to test and assemble the separate POC app whenever its source changes.

What this demonstrates, once executed:
- The application has plaintext available before handing its request body to TLS transport.
- The application receives plaintext after the TLS stack decrypts the response body.
- The observer can capture those two deliberately exposed app-owned boundaries without packet interception.

What is not yet proven:
- The Gradle build and emulator execution for this new project have not yet completed.
- Frida hook attachment and the full outbound/inbound lifecycle have not yet been observed in a running emulator.
- This is not a generic TLS/OkHttp hook and says nothing about Uber/Bolt internal method names, libraries, protections, terms or compatibility.
- No provider app, credentials, live trip data, request replay or provider-side action is involved.

Next verification:
1. Pass Android CI for both BusyBee and the isolated POC app.
2. Execute the runbook in a controlled emulator and retain redacted console evidence for all six boundary events.
3. Add malformed, duplicate, delayed and out-of-order fixture cases plus instrumentation-overhead comparison.
4. Keep Uber and Bolt access/terms/capability assessments separate; do not move to provider instrumentation absent a documented, permitted path.
 
## 2026-11-16 — Integrated map-first Driver Command Centre candidate

**Status:** integration candidate assembled on `integration/driver-command-centre-2026-11-16`; automated validation and target-device acceptance pending.

- Combined the PR #8 → #9 map-first/native-capture feature lineage with the PR #14 Provider Bridge implementation without changing the original branches or `main`.
- Kept the full-screen map as the default spatial workspace and retained Driver Mirror, capture/review and Driver Operations as equally core workflows.
- Merged the Provider Bridge timeline and Connected Apps partial-source status into the map-first MainActivity.
- Advanced `busybee_driver_mirror.db` from feature-line version 3 to version 4. Existing duration and parse-confidence migrations remain ordered; the provider event table is created on fresh install and added on upgrade. Existing records, imports and raw evidence are not rewritten.
- Added Robolectric migration regression coverage for a fresh install and populated version-1/version-3 databases.
- Added an integration checkpoint with source SHAs, known limitations and separate implementation/build/device acceptance gates.

**Not yet verified:** Android compilation, unit/Robolectric test execution, signed APK assembly, update signature compatibility, installation over the existing phone app, or real driver-app/map workflows. The unified event timeline is not yet a cross-source reconciled financial ledger; do not use it for earnings totals.


## 2026-11-16 — CI verification and provenance correction

- GitHub Actions Android validation run #39 passed Rust native-library compilation, Android unit/Robolectric tests, debug APK assembly, and the owned-app POC test/build step.
- APK workflow #358 passed actionlint, Rust tests, native-library builds, Android tests, debug APK assembly, signature verification and checksum/provenance generation.
- Release signing was skipped because persistent signing secrets were not configured. The generated package is the separate .debug application and cannot update the installed release app.
- The separate POC-only workflow encountered Maven Central HTTP 429 while running concurrently; its tests and assembly passed in the combined Android validation workflow. The redundant standalone workflow is removed from this candidate.
- Corrected legacy event provenance so Accessibility UI and MediaProjection OCR observations retain their actual acquisition method. Notification deduplication now uses the stored notification identity, so separate identical notifications do not collapse. Trip duration is carried into Provider Bridge events and completeness reporting.
- Added pure unit tests for acquisition provenance and stable source identities.

**Still pending:** rerun CI on this correction commit, release signing with the existing key, and target-device acceptance.


## 2026-11-16 — Map icon family implementation

- Replaced Unicode glyphs in map controls and workspace navigation with locally drawn icons and accessible control descriptions.
- Replaced generic route endpoint, road event and private driver report pins with semantic custom marker artwork. Existing custom vehicle/building/entrance markers remain.
- Added pure category-policy tests for roadworks, hazards, closures, weather and unknown categories.
- Kept source honesty: no severity or freshness badges without source evidence. Target-phone visual and interaction acceptance remains pending.


## 2026-11-16 — CI rate-limit hardening

- Consolidated Android unit tests, the owned-app POC tests/build and APK assembly into one serialized workflow after parallel Gradle runs caused Maven Central HTTP 429 responses.
- Enabled Gradle cache writes for same-repository PRs while retaining read-only caching for fork PRs. The next workflow run is the verification gate for this workflow change.


## 2026-11-16 — Consolidated build passed and event-read resilience

- Single workflow run #361 passed Rust tests/native builds, Android tests, POC tests/build, debug APK assembly, signature verification and checksum generation.
- Added safe Provider Bridge reads: malformed event blobs are counted, skipped without deletion, and surfaced in the unified activity UI while valid events continue to load.
- Added Robolectric regression coverage proving a corrupt row remains in SQLite while valid events are still returned.
- Release signing and target-device update acceptance remain pending.


## 2026-11-16 — Integrated candidate verification after event-read fix

- Workflow run #362 completed successfully (29/29 steps, no failures) on `6ca1f81190d915f4469762531fb7ff5a4466fbf5`.
- The run includes the malformed-event read resilience and regression test; Android tests, native builds, owned-app POC checks and debug APK signature/checksum verification passed.
- Exact artifact provenance and remaining release/device gates are recorded in `docs/INTEGRATION_CHECKPOINT_2026-11-16.md`.


## 2026-12-06 — Drive-native cockpit navigation increment

**Status:** implementation committed to `feature/drive-cockpit-dock-2026-12-06`; PR validation and device acceptance pending.

- Drive hides the conventional global bottom tab rail so the MapLibre canvas receives the available workspace height.
- Added an integrated map-dock navigation row with direct Offers, Money and You destinations. The map stays the default home; the other workspaces remain accessible in one tap.
- Resized the dock and repositioned report/recenter controls for collapsed, expanded and active-navigation states.
- No database, capture, permissions, provider integration, route calculation or persisted-data behaviour changed.
- Existing MapLibre attachment is retained by `TabScreenHost`; this increment does not intentionally recreate the map on tab changes.

**Verification:** PR #40 validation run #797 passed on exact source `2d644540626f627a085f9222f3b923241d0d86d3`: actionlint, Rust domain tests, Rust Android native libraries, Android unit tests, owned plaintext-observer POC tests/build, signed release APK assembly, apksigner verification, SHA-256/provenance generation and PR artifact upload. The artifact is `busybee-pr-40-797`; it is a PR artifact, not the final main release. The squash merge is `be4d061ef06dd44963b24bb6e398c2bfc1410585`. Main release run #798 completed successfully on that exact source commit and published [build-798](https://github.com/ysfclc/BusyBee/releases/tag/build-798): signed release APK `0.1.798`, package `com.ysfclc.busybee.drivercommandcentre`, APK SHA-256 `753bdb3ce404898b2b50c0df19785d329faef862a438a0672fd869626c79ebf8`; `apksigner` verification passed. Target-phone install/visual/interaction acceptance remains pending. See [Drive cockpit increment](DRIVE_COCKPIT_INCREMENT_2026-12-06.md).


## 2026-12-06 — Map-native offer intelligence increment

**Status:** implementation committed to `feature/map-offer-intelligence-2026-12-06`; PR validation and device acceptance pending.

- Added a map-native pending-offer pulse showing the highest-ranked stored comparable offer and a direct route into Work comparison.
- Work Inbox now presents a transparent best-match and top-offer comparison using the existing saved decision rules.
- Added explicit offer currency persistence. Only confirmed PLN offers are ranked against the PLN/km vehicle-cost assumption; unknown and foreign currency offers remain visible and unranked.
- Added non-destructive SQLite v3 → v4 currency migration and downgrade recovery coverage. Existing rows are preserved; only historical `manual` and `notification-review` entries are backfilled to PLN because their input form explicitly labelled amounts PLN. Other historical capture/import rows remain unknown.
- Manual/review offer entry explicitly labels the entered amount as PLN. Captured offer currency remains unknown unless explicitly confirmed by the review flow.
- No provider automation, accept/decline control, cross-platform pausing, trip mutation or live provider adapter was added.

**Verification:** PR #41 validation run #803 passed on exact source `db348ee1ea4e65877398069db191ed9ac5ff128d`: actionlint, Rust domain tests, Rust Android native libraries, Android unit tests, owned plaintext-observer POC tests/build, signed release APK assembly, apksigner v2 verification, SHA-256/provenance generation and PR artifact upload. The artifact is `busybee-pr-41-803` (PR artifact, not final release); PR APK SHA-256 `013075ba730e192f45d0dd9aa1264a8eed5934657e48aef77c20486aa0e812d8`. Signer certificate SHA-256 `f81db0b63d9948c645aaeb0ec01960cf4da0c3ef0d4c37e649b950e49fa84864`. PR #41 was squash-merged as `600375568aa5f212b84cd77bb5682ed576ba0b79`. Main release run #804 completed successfully on that merge commit and published [build-804](https://github.com/ysfclc/BusyBee/releases/tag/build-804): signed release APK `0.1.804`, package `com.ysfclc.busybee.drivercommandcentre`, APK SHA-256 `7d6600a75831d5f129bd6eb84a3d94901af0b9df1da258f164dee20f7654af79`; `apksigner` v2 verification passed. Signer certificate SHA-256 `f81db0b63d9948c645aaeb0ec01960cf4da0c3ef0d4c37e649b950e49fa84864`. Target-device visual/interaction acceptance remains pending. See [Offer intelligence increment](OFFER_INTELLIGENCE_INCREMENT_2026-12-06.md).


## 2026-12-06 — Multi-stop Drive and saved places

**Status:** implementation submitted for CI validation; physical-device acceptance pending.

- Added continuous multi-leg route planning through up to five personal intermediate waypoints and one final destination.
- Added map-native stop insertion, journey stop listing/removal, and off-route recalculation that preserves the remaining waypoint sequence.
- Added a local-only saved places list, capped at 20, with coordinate validation and duplicate-place protection. Search results can be saved and reused as destinations or personal stops.
- External Google Maps handoff now includes intermediate waypoint coordinates where the installed Maps client supports them.
- Kept the product boundary explicit: personal navigation waypoints do not modify an official provider-managed ride, passenger itinerary or fare.
- Added Robolectric tests for multi-leg route geometry/manoeuvre ordering and saved-place codec validation/capacity.
- Verification remains pending CI; no physical-device install or route-following test is claimed.
- Detailed record: [Multi-stop Drive and Saved Places](MULTI_STOP_DRIVE_INCREMENT_2026-12-06.md).


## 2026-12-06 — Route-aware mapped road intelligence

**Status:** merged in PR #43 and released in build-814; physical-device/source acceptance pending.

- Replaced map-centre-only Overpass lookup during active journeys with up to eight distance-balanced query centres along the planned route, each querying a 2.2 km radius for mapped construction and hazard objects.
- Retained map-centre lookup when no route is active.
- Automatically refreshes mapped observations when a route is planned or recalculated.
- Shows geometric distance from each mapped event to the planned route and prioritises nearer-route markers.
- Requests OSM metadata and displays the element's last-edit timestamp when returned; this is explicitly not represented as a live observation timestamp.
- Source honesty retained: sampled coverage can have gaps on long routes; this is not live traffic, a confirmed closure, or a route-avoidance system. Weather remains a separate map-centre lookup.
- Added policy tests for fallback, endpoint-preserving distance-balanced sampling, Overpass query construction and route-distance labels.
- PR #43 validation run #813 passed; merged to main as `8c28d7438d5ec9d04afd4acd79a77f394924b61c`.
- Main release build #814 published signed APK `build-814`; SHA-256 `6c816bcf21f02e6d2ba2ca9d3bfa14be1a4aaa9397d8e5f7a6a175c3b63af393`.
- Detailed record: [Route-aware Road Intelligence](ROUTE_AWARE_ROAD_INTELLIGENCE_2026-12-06.md).
