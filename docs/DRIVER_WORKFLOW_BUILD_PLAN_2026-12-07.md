# BusyBee — Driver Workflow Build Plan
**Created:** 2026-12-07  
**Original baseline:** `main` at `44488840390ccba279c45659c4d34c750a5ad96d`  
**Current mainline checkpoint (2026-12-20):** `e1e2e0cb0f639c66af53cd3e76156c6eadaede47`  
**Status:** Active build plan. This document does not declare any feature complete.

## Product outcome

BusyBee must become one coherent driver workspace over the apps a driver already uses. It should reduce app switching and help the driver understand what is happening, what is known, what is uncertain, and what action is possible next.

It is not a map skin, a dashboard of disconnected cards, a screen recorder, or a replacement for provider apps. Provider decisions remain in the official app unless a supported official integration proves otherwise.

## Driver's working journey

1. **Start shift** — see location/GPS health, selected vehicle, connected-source status, today's known work and unresolved setup blockers.
2. **Receive activity** — ingest permitted Uber/Bolt/provider observations and notifications; label every item with provider, capture method, time, freshness and completeness.
3. **Evaluate an offer** — compare only fresh, comparable offers. Show pickup, trip distance/time, gross, estimated vehicle cost and estimated net/hour when the inputs exist. Keep unknown fields unknown; never rank incomparable offers as if they were complete.
4. **Take action** — open the exact provider app/screen for the driver to decide. Any prepared action must be previewed and explicitly confirmed; no silent taps, acceptance or decline.
5. **Continue a trip** — keep provider trip evidence separate from a planned navigation route. When an explicit provider event supports a trip transition, carry the trip context into navigation; otherwise show the uncertainty rather than inventing a state.
6. **Navigate and report** — foreground navigation, GPS quality, next manoeuvre, route progress, stops and road reports remain usable without burying the map in controls.
7. **Close the shift** — review captured evidence, classify confirmed work, inspect earnings and costs, and retain provenance.
8. **Manage the operation** — vehicle, documents, expenses, reminders and selected WhatsApp group signals remain available without competing with live driving tasks.

## Information architecture

- **Drive** — map and active-trip/navigation cockpit. One compact, contextual surface; Explore and Active Navigation are distinct modes.
- **Work** — live activity inbox, offer comparison, provider event timeline and evidence review. Each row has a meaningful next action or a clear reason it is unavailable.
- **Money** — confirmed earnings, expenses and vehicle economics. Unreviewed observations never silently become financial records.
- **You** — vehicle, documents, reminders and driver administration.
- **Sources** — connected-app registry, per-adapter consent, actual capability, permission state, last signal, health and clear/pause controls. Installed never means connected.

The existing four-item bottom navigation and map-first launch can remain; this is a product-level organisation, not a mandate to replace the navigation pattern.

## What the repository currently proves

- The map already has route planning, alternatives, turn guidance, GPS progress, rerouting and place/road marker actions. Physical-device usability remains unverified.
- A persisted Drive session exists, but it represents a planned route/navigation phase, not a provider-accepted ride or authoritative active passenger trip.
- Uber/Bolt package-scoped accessibility observations and notifications exist as partial evidence. They are not official provider APIs and do not provide guaranteed live offer availability.
- FreeNow is not yet a verified provider adapter.
- The provider event ledger and read-only journey reducer exist, but offer/trip correlation and a complete shared trip state machine remain unfinished.
- Simultaneous offer comparison must not be presented as complete until freshness, currency, missing fields and comparability are handled end-to-end.
- Public Nominatim/OSRM endpoints are prototype routing dependencies, not production traffic services.
- `MainActivity.kt` is approximately 236 KB and owns map, navigation, tab routing and much of the UI. This concentration makes regressions and inconsistent presentation harder to control.
- The existing stabilization plan and product audit both require physical-device acceptance; CI alone is not acceptance.

## Build sequence

### Milestone 0 — Baseline and preservation (this branch)
- Record the exact main commit and existing product contracts.
- Map every visible destination/action to its data source, permission, persistence and failure behavior.
- Keep old branches as read-only recovery sources. No bulk merge, branch deletion, schema replacement or feature removal.
- Establish a repeatable test/build/device acceptance ledger.

**Exit:** inventory and acceptance criteria are reviewed; no feature has been declared complete from its presence in the UI.

### Milestone 1 — Driver workspace foundation
- Introduce a small, testable application-level workspace snapshot that reads provider events, live offers, navigation session and source health without making the UI independently re-derive state.
- Preserve provenance, timestamps, freshness, completeness and explicit unknowns.
- Separate provider trip lifecycle from route/navigation lifecycle; define explicit transitions and recovery.
- Add reducer/persistence tests before wiring the snapshot into screens.

**Exit:** one deterministic, test-covered state model; no invented provider states and no data loss.

### Milestone 2 — Work that actually helps decide
- Build a single activity inbox from existing evidence sources.
- Add offer comparison only for fresh, comparable offers with source and missing-field disclosure.
- Make review, skip, open-provider and unavailable states explicit and test each action.
- Do not automate provider acceptance or decline.

**Exit:** a driver can understand why an item is shown, whether it is current, and what happens when each action is tapped.

### Milestone 3 — Visual system and interaction redesign
- First capture and review the current running screens; identify what is visually broken before changing layouts.
- Establish hierarchy, spacing, typography, surfaces, contrast, map overlay density and touch-target rules.
- Replace the large Activity incrementally with screen-level components; do not perform a risky all-at-once rewrite.
- Preserve all existing routes, data and features while migrating one screen at a time.
- Use real app state in every screen; no decorative placeholder metrics or dead-end buttons.

**Exit:** visual review on the target Xiaomi device in light/dark mode, normal font scale and driving-relevant conditions; every visible control has a verified outcome.

### Milestone 4 — End-to-end shift workflow
- Connect source activity → evidence → offer review/decision handoff → explicit trip evidence → navigation → close-shift review.
- Exercise process death, background/foreground, permission denial, stale data, offline routing and GPS loss.
- Verify update installation without uninstalling and without losing local records.

**Exit:** documented end-to-end physical-device run, signed APK provenance and known limitations.

## UI quality bar

- A clear primary task per screen; secondary controls do not compete with it.
- Readable at a glance, generous touch targets and restrained use of color.
- No repeated oversized section headings, stacks of equal-weight cards or decorative status badges without actionable meaning.
- Empty, loading, stale, permission-denied, offline and error states are designed—not hidden behind generic toasts.
- Every number has a source and a definition. Unknown is not zero.
- Map controls remain contextual and do not cover the route, vehicle or next manoeuvre.
- Visual changes are reviewed against screenshots/device observations, not judged from source code alone.

## Non-negotiable engineering rules

1. One active development line based on `main`; old branches are recovery references until a specific diff is reviewed.
2. No branch deletion or wholesale merging as part of this work.
3. No new APK solely to demonstrate activity.
4. No "fixed" claim from a green CI run; report source tests, build/signing, and device checks separately.
5. Database changes must be additive, versioned, tested against populated older/newer schemas and non-destructive.
6. No fabricated provider APIs, offer freshness, route/traffic data, trip state or GPS coordinates.
7. No hidden automation in third-party driver apps. Any external action is a visible handoff or a preview + explicit user confirmation through a supported mechanism.
8. Preserve existing functionality and user data. Refactor only behind parity tests and recovery evidence.

## Milestone 1 implementation checkpoint — 2026-12-20

**Implemented on main:** commit `e1e2e0cb0f639c66af53cd3e76156c6eadaede47` adds `DriverWorkspaceState.kt`, `DriverWorkspaceStateBuilderTest.kt`, and the Work projection wiring. The deterministic snapshot composes fresh/stale pending offers, provider journey evidence, a separately represented navigation session, source health and pending evidence-review count. Tests cover freshness separation, accepted-offer/route non-equivalence to an active provider trip, explicit fresh trip-start evidence, and disabled/stale source counting.

**Exact-source validation:** GitHub Actions run [#866](https://github.com/ysfclc/BusyBee/actions/runs/47859528219) succeeded. The job completed Rust domain tests, Android native builds, Android app tests, owned plaintext-observer POC tests/build, signed release APK assembly, signature verification and provenance/checksum generation. This is automated acceptance evidence only; target-device workflow and migration checks remain open.

**Exit status:** implementation and CI gates passed; physical-device acceptance remains open. This milestone is not product-complete.

## Immediate implementation target

Proceed to **Milestone 2 — Work that actually helps decide** only after the current stabilization/device gate is resolved. First obtain BB-002's actual DIAG/logcat evidence and reproduce the reported `IllegalStateException` on the target device. Do not infer that the successful build #866 fixed it. Once the stabilization gate is cleared, continue with the unified activity inbox and comparable-offer decision workflow, preserving source freshness, currency, missing fields and explicit provider handoff.

## Release gate

A release candidate must identify its exact source commit, automated test results, APK checksum and signing identity. Physical-device checks must separately cover cold start, update install, primary navigation, source opt-in/off, live evidence arrival, offer review, route preview/navigation, GPS loss/recovery, process recreation and local-data preservation. Any unchecked item stays explicitly unverified.
