# Accessibility Provider Event Ingestion — 2026-12-06

Status: implementation in progress; CI and physical-device acceptance pending.

## Purpose

Package-scoped accessibility observations were stored in `DriverAppCaptureStore`, but they were not connected to the provider-neutral event ledger. The Work activity timeline and map offer pulse therefore could not surface these observations as source-labelled provider events.

## What this increment does

- Converts only `ACCESSIBILITY_UI` observations from the exact supported Uber/Bolt package identities into provider-neutral `ProviderEvent` records.
- Persists events through `SqliteProviderEventRepository` on a dedicated single-thread executor; duplicate capture rows are not re-ingested.
- Records `ANDROID_ACCESSIBILITY_UI` as the source method, stable event/dedupe IDs, a SHA-256 evidence fingerprint and a redacted reference to the source observation row.
- Projects offer screens as `OFFER` events with known fare/pickup/destination/duration fields and explicit missing-field completeness.
- Leaves pickup/trip distance unknown for offers because the current parser cannot reliably distinguish the two. These observations are explicitly unranked in the map pulse.
- Classifies accepted/started/completed/cancelled/rejected/expired lifecycle events only when explicit visible text phrases support them.
- Keeps ambiguous trip/earnings screens as `SOURCE_OBSERVATION`; an `Accept` button alone is not treated as an accepted ride.
- Uses the existing source-capture broadcast so the map pulse can refresh when the app is foregrounded.

## Safety and evidence boundaries

- Whole-display MediaProjection OCR remains disabled and is rejected by the projector.
- No clicks, gestures, typing, accept/decline actions or provider-app automation are introduced.
- UI observations are not official provider API data and do not prove an offer is still available.
- Unknown or ambiguous fields remain unknown; no guessed currency, distance or lifecycle is inserted.
- FreeNow is still unsupported until its installed package identity and visible UI are verified. No package ID is guessed.
- No force-stop or automatic pause of competing provider apps is implemented.

## What this does not solve yet

- It does not create a complete simultaneous live-offer feed or rank offers with unresolved pickup/trip distance.
- It does not yet reduce provider events into one durable active-trip/focus state across all screens.
- It does not pause other driver apps. Android public APIs do not grant arbitrary force-stop authority.
- It does not provide official API access or guarantee capture of every provider screen.

## Validation required

- Unit tests for package scoping, source method, event lifecycle phrase policy, ambiguous screens, unknown packages, evidence redaction and missing-field completeness.
- Full CI, signed APK and signature verification.
- Physical-device checks with Uber/Bolt accessibility permission enabled and disabled, duplicate screen events, Work timeline refresh and map offer pulse refresh.
- Confirm that a visible offer is labelled as an observation and never ranked when required distances are unknown.