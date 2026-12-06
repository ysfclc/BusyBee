# Multi-stop Drive and Saved Places — 2026-12-06

**Status:** implementation submitted for CI validation. Physical-device acceptance is pending.

## Driver outcome

Drive now treats a planned journey as an ordered route rather than a single destination:
- Add up to five intermediate personal waypoints before the final destination.
- View the current stop sequence from the route dock.
- Remove an intermediate stop and recalculate the remaining journey.
- Recalculate the entire multi-leg route after an off-route event, preserving all remaining waypoints.
- Save up to 20 frequently used places locally and reuse them as a destination or an intermediate stop.
- Send destination and waypoint coordinates to Google Maps through its directions URL when the driver chooses external navigation.

## Architecture

- OSRM receives one ordered coordinate chain and returns a single route geometry with multiple legs.
- BusyBee retains that continuous geometry and all ordered leg manoeuvres in one RoutePlan. GPS progress, off-route detection and turn guidance therefore use the same end-to-end route.
- RoutePlan stores intermediate stops separately from its final destination. Existing single-destination routes remain source-compatible through the default empty stop list.
- SavedDestinationStore stores the driver's explicitly saved places in a dedicated SharedPreferences namespace. It is local-only, bounded to 20 entries, validates coordinates and ignores duplicate nearby places.
- Search results can be previewed, saved, routed to, or inserted as a waypoint.

## Safety and product boundary

These are **personal navigation waypoints**. They do not update a passenger's official itinerary, fare, provider booking, or provider-managed trip state. BusyBee does not claim that a stop has been added to Uber, Bolt, FreeNow, or any other provider. The driver must use the provider's supported workflow and obtain required consent for an official ride stop.

The OSRM estimate does not include live traffic. External navigation handoff depends on the installed map app's waypoint support. BusyBee's in-app route remains the reference for the stored waypoint sequence.

## Tests added

- Saved-place codec round-trip and 20-entry cap.
- Saved-place malformed-coordinate rejection.
- Multi-leg route geometry and ordered manoeuvre retention.
- Existing single-destination route, route progress, off-route projection and route-alternative tests remain in place.

## Verification boundary

CI is the next gate for compilation, unit tests and signed APK assembly. No physical-device visual or navigation acceptance is claimed until the driver installs and exercises the build.
