# Navigation Cockpit Increment — 2026-12-06

Status: implementation in progress; CI and physical-device acceptance pending.

## Driver problem

Explore controls were still visible during turn-by-turn guidance. The next manoeuvre was presented in the lower driver sheet, where it competed with route actions and workspace navigation. The map did not clearly switch from browsing to driving.

## Changes in this increment

- Add a dedicated top navigation prompt in the map viewport with a clear turn glyph, distance-to-turn label and instruction.
- Map route modifiers to distinct readable glyphs for left/right, slight/sharp turns, U-turns and roundabouts.
- Show live distance-to-turn in metres or kilometres and a clear NOW threshold.
- Hide Explore quick filters, the place search panel and pending-offer pulse while navigation is active.
- Keep the bottom driver dock compact during navigation and retain Stop, Add stop and external Maps actions.
- Show off-route recalculation in the top navigation prompt.
- Restore Explore filters and offer pulse when navigation stops or when an interrupted route is restored as a preview.
- Increase the top-down taxi marker from 64 dp to 76 dp and improve roof-light contrast/legibility; category-specific silhouettes and heading rotation remain intact.

## Existing navigation foundations retained

- Route geometry, route alternatives, route progress, off-route detection/recalculation, GPS-follow camera, 3D tilt and spoken manoeuvre announcements remain in place.
- The top prompt uses the same route-step source as spoken guidance; it does not invent traffic, road closures or ETA.
- The persisted Drive session from build-818 continues to restore a route preview and requires explicit resume after process death.

## Tests

- `NavigationPromptPolicyTest`: turn glyph mapping and distance formatting.
- `MapMarkerArtworkTest`: taxi marker output size remains prominent at normal map density.
- Full Android unit test suite and signed release workflow required before merge.

## Acceptance still required

- Physical Redmi Note 12 Pro 5G checks in portrait: map remains readable, top prompt does not collide with search, bottom dock does not hide the route, marker is recognisable at normal zoom.
- Verify all turn arrows against actual OSRM modifiers and confirm NOW/near-turn behaviour.
- Verify Explore filters/offer pulse return after Stop and after process restoration.
- Verify 2D/3D tilt, day/night map style and heading rotation.
- If these device checks have not been performed, this increment is not visually accepted.

## Explicit non-goals

- No live traffic or Waze data is added.
- No provider accepted-trip or passenger-trip state is inferred.
- No force-stop or automatic pause of competing provider apps is implemented.