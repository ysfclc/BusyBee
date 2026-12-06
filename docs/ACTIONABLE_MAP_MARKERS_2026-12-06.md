# Actionable Map Markers — 2026-12-06

Status: implementation in progress; CI and physical-device interaction checks pending.

## Problem

POI markers were fixed in PR #44, but the rest of the map still had dead-end pins. Route endpoints, personal stops, OSM road observations, private driver reports and search preview markers did not share the marker click handler. A driver could see important map objects but had no consistent detail/action surface.

## Implementation

- Add one marker-to-action registry consumed by the MapLibre marker-click listener.
- Keep bindings tied to marker lifecycle: remove old action bindings whenever marker annotations are cleared, refreshed, replaced or a route is redrawn.
- Use one BusyBee-owned detail panel for title, source/context, coordinates and actions.
- POI and search-result pins: in-app directions, save place and Open in Maps.
- Route start/final destination pins: inspect, directions and save.
- Personal-stop pins: inspect, re-route to the stop or remove that stop from the current route.
- OSM road-event pins: see event/category/source context and request directions to the mapped observation.
- Private driver-report pins: see private report details and request directions to the reported coordinate.

## Preservation

- The existing route, saved-destination, add/remove-stop and external navigation code paths are reused; this does not create an alternate route engine.
- Driver reports remain private to the device.
- Road-event pins continue to represent OSM observations, not live verified closures.
- A route still represents BusyBee navigation intent only, not a provider-accepted ride.

## Acceptance required

- Unit/CI validation for the exact PR commit.
- Physical Redmi Note 12 Pro 5G checks: each marker type is tappable at normal and tilted zoom; detail panels do not obscure important route context; directions start from a fresh GPS fix; saved places persist; personal-stop removal recalculates and persists the new route.
- Verify style changes/reloads do not leave stale marker actions or remove newly rendered actions.
- Verify tap targets and marker density while driving; no tiny or ambiguous clusters should require unsafe repeated taps.

## Out of scope

- Live Waze traffic, continuous closure verification, provider accepted-trip correlation and automatic provider-app pausing.