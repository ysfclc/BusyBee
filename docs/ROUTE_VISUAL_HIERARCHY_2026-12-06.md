# Route Visual Hierarchy — 2026-12-06

Status: implementation in progress; CI and physical-device visual acceptance pending.

## Driver problem

The active route was rendered as one flat mint/amber polyline. On a detailed map, nearby road lines and labels could compete with it, making the route feel like a line drawn over the map rather than a highlighted navigation path.

## Change

- Add a wider route casing polyline beneath the existing active-route polyline.
- Keep the active route color bound to the existing BusyBee theme accent.
- Adapt the casing to lighting phase: dark contrast on the day basemap; light contrast on dusk/night basemaps.
- Reuse the same drawing helper for initial route selection and restored routes after style reload.
- Remove both polyline annotations during map annotation cleanup and route replacement so stale lines cannot remain.
- Redraw the route casing when dusk/night palette changes occur while the map style URL remains the same.

## Behaviour preserved

- Route geometry, route choice, distance/time estimates, turn steps, off-route detection, rerouting and navigation camera are unchanged.
- No traffic-aware ETA, road closure certainty or external provider navigation control is introduced.
- Existing route endpoint and personal-stop marker actions remain in place.

## Tests

- `RouteVisualPolicyTest` verifies the two line-width hierarchy and distinct day/dusk/night casing colours.
- Full Android unit test suite and signed release workflow required before merge.

## Acceptance still required

- Physical Redmi Note 12 Pro 5G checks at normal zoom and 3D tilt: casing must remain visible but not visually overwhelm the active line.
- Check across day, dusk and night styles; ensure no casing colour disappears into the map.
- Check route replacement, adding/removing stops, reroute, style change, returning from background and process-restored route preview for duplicate/stale lines.
- No claim of visual acceptance until these checks are performed.