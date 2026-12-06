# Persisted Drive Session — 2026-12-06

Status: implementation in progress; CI and physical-device acceptance pending.

## Problem

Drive route state was held only in `MainActivity` fields. `onSaveInstanceState` delegated to MapLibre but did not persist the selected route, ordered personal stops, navigation phase or progress. A process recreation therefore discarded the route and could not explain whether the driver had been navigating.

## State model

`DriveSessionSnapshot` persists:
- Explicit phase: `ROUTE_PREVIEW`, `NAVIGATING`, `INTERRUPTED`, or `ARRIVED`.
- The selected `RoutePlan`: destination, full route geometry, manoeuvre steps and ordered personal stops.
- Route origin and bounded progress along the route.
- Last state update timestamp.

## Safety and recovery

- A process-restored `NAVIGATING` state is demoted to `INTERRUPTED`; BusyBee never silently resumes turn-by-turn guidance after process death.
- The restored route is rendered as a preview. The driver must explicitly resume after BusyBee obtains a fresh GPS fix.
- A deliberate stop returns the route to `ROUTE_PREVIEW`; arrival is a separate terminal phase and no longer exposes a misleading Start Navigation button.
- Route geometry is written when a route is selected. Frequent progress writes update only small scalar metadata keys, avoiding repeated serialization of the full route on the main thread.
- Corrupt or unsupported session payloads are not interpreted as valid routes.

## Boundaries

- This is local navigation-session state, not provider trip state.
- It does not claim that a route was accepted by Uber, Bolt or FreeNow.
- Personal waypoints remain BusyBee navigation waypoints and do not modify a provider-managed passenger itinerary.
- Provider active-trip correlation, background navigation service, GPS-loss state transitions and full cross-screen state unification remain separate work.

## Validation required

- Round-trip tests for geometry, steps and ordered stops.
- Process-restoration test proving `NAVIGATING` becomes `INTERRUPTED`.
- Stop/arrival phase tests and malformed-payload recovery tests.
- CI compile, unit tests, signed APK and signature verification.
- Device checks: force-stop/process recreation while route preview and navigation are active; confirm route restore and explicit resume behaviour.