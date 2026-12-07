# BusyBee Navigation Product Contract

## Product boundary

BusyBee is a driver command centre with navigation as one of its primary capabilities. It is not a map-only clone of Waze, Google Maps or Yandex Navigator.

Preserve three connected product pillars:

1. **Driver Data Mirror** — connected driver-app context, timestamped evidence, offer and journey observations, and reviewed records.
2. **Road Intelligence & Navigation** — place search, route planning, turn-by-turn guidance, mapped road observations and private driver reports.
3. **Driver Operations** — offer decisions, trip records, earnings and expenses, vehicle profile/economics, source management and the wider driver workspace.

A mode change may hide controls that are irrelevant to the current task. It must not delete, reset or silently discard the underlying feature, stored data, route, evidence or user preferences.

## Three map modes

### 1. Explore

Purpose: find places and understand the surrounding area.

Keep:
- Native in-app search for businesses, addresses and destinations.
- Nearby place categories and map-layer controls.
- Saved destinations, place details and route entry points.
- Vehicle location, map recentering and sourced road observations.
- Access to Offers, Money, vehicle setup and other driver workspaces.

### 2. Route Preview

Purpose: decide whether and how to make the journey.

Show:
- Destination and route geometry.
- Route distance and provider-estimated duration.
- Available route alternatives, when returned by the routing provider.
- Ordered personal stops and the ability to add/remove stops.
- Start navigation and open-in-external-maps actions.
- Clear disclosure when an estimate excludes live traffic.

### 3. Active Navigation

Purpose: guide a driver with minimal glance time and minimal screen clutter.

Default collapsed view:
- Map occupies the majority of the screen.
- Large, high-contrast next-manoeuvre panel with directional glyph, distance and road instruction.
- Clear destination, remaining route distance, estimated arrival time and remaining estimate.
- Visible GPS state, including when a reliable fix is being reacquired.
- Large, reachable Recenter, Stop, Add Stop and road-report actions.
- Search, Explore filters, POI markers, offer pulse and the Offers/Money/You dock stay out of the default driving view.

Expanded driver sheet:
- Retain access to source status, weather, connected-app management and the Offers/Money/You workspace.
- Expansion must not end navigation or discard route progress.
- Collapse returns to the focused cockpit without resetting the route.

Adding a stop is a temporary task state: expose the destination search, add/remove the waypoint, recalculate the route, and resume the active BusyBee navigation session when a fresh location fix and valid route are available. It must not change a provider-managed ride.

## Source truth and estimates

- Route geometry, manoeuvre steps and base duration currently come from OSRM/OpenStreetMap.
- Place search and nearby place records come from OpenStreetMap/Nominatim/Overpass.
- Road notices may include mapped observations, private on-device driver reports, or notification evidence from connected apps. Show source and age where available.
- Do not display invented live traffic, congestion, lane-level guidance, speed limits, live police alerts or incident certainty.
- A remaining ETA derived from the route provider's base duration is an **estimate** and must be labelled as such. It is not a live-traffic ETA.
- A notification without trustworthy coordinates must not be turned into a map pin.

## Interaction and accessibility acceptance

- Active navigation has a dominant manoeuvre prompt and a clear visual hierarchy; the instruction is readable at a glance and not duplicated in a tiny secondary line.
- Default navigation hides unrelated search/filter/workspace chrome. Those features return when navigation ends or the driver deliberately expands the workspace.
- Primary actions have generous touch targets (at least 48dp where layout allows).
- The GPS state remains visible when position confidence falls; the app must not silently imply that a stale position is live.
- Recenter restores follow mode without discarding the active route.
- Adding/removing a waypoint preserves the navigation session when a fresh fix and updated route are available.
- Route progress does not move backwards on noisy GPS.
- Text contrast and layout are checked in day/night styles and at enlarged Android font scale.

## Engineering and validation

- Treat each user complaint as a separate, testable increment. Add unit/regression coverage for policy decisions and keep feature-preserving UI changes separate from unrelated refactors.
- Android CI must pass unit tests, assemble the signed release APK, verify its signature and produce checksum/provenance.
- Do not claim real navigation quality based on CI alone. Physical acceptance must verify smooth marker movement, camera follow, heading stability, turn updates, GPS-loss recovery, Add Stop, reporting and portrait/landscape usability on a real device.
- No feature is considered removed merely because it is hidden in a different mode; test that the corresponding workspace can be restored.
