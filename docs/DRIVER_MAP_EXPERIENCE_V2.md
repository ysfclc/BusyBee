# BusyBee Driver Map Experience v2

Status: implementation in progress. This document defines the map as a driver workspace, not a decorative map screen. The current implementation is a first coherent layout pass; it is not considered complete until interaction, source truth, visual QA and device checks pass.

## Product job

A driver should be able to glance at BusyBee and answer four questions:

1. Where am I, and is my position trustworthy?
2. What matters on or near my current route?
3. Where can I go for a driver-relevant service or destination?
4. What can BusyBee do for me now, and which source supports that action?

The map is the spatial view of the driver system. It must not pretend that every installed app is connected, every notification is a located incident, or every map feature is live traffic.

## Experience modes

### Explore
- The map remains the primary surface.
- One native BusyBee search field accepts a business, address or destination.
- Results and place details stay inside BusyBee; no Android system search activity or generic system dialog.
- Contextual filters expose useful categories: fuel, parking, EV charging, food, healthcare, toilets, roadworks, hazards and driver reports.
- The collapsed workspace shows driver location state, nearby context and the most important fresh source alert.
- Recenter, 2D/3D and report actions remain reachable without covering the map.

### Route preview
- Search results appear in a BusyBee-owned panel with name, address context and distance from the current fix.
- Selecting a result calculates alternatives and shows the route type, distance and estimated duration.
- The route estimate is explicitly labelled as non-live when no traffic source is connected.
- The workspace expands to show route context and the start-navigation action.
- A destination is not treated as selected until the user chooses a result.

### Navigation
- Navigation mode prioritises the next manoeuvre, distance to it, remaining distance and stop-navigation action.
- Explore-only filters and place clutter should be reduced or hidden.
- The vehicle stays visually stable while the camera follows the road.
- The driver can recenter or leave navigation without losing the route state.
- Voice guidance and route progress must use the same route state as the map.

## Vehicle marker

The vehicle marker is not a generic blue dot or pin. It is a top-down taxi silhouette with:
- A readable body contour, tyres, front/rear glass, mirrors and front/rear lamps.
- A subtle ground shadow and low-contrast location halo, not a large opaque badge.
- A small roof taxi light to connect the marker to the taxi-driver use case.
- Proportions derived from the saved vehicle category (compact/sedan, estate, SUV, MPV, van).
- Heading derived from valid moving GPS course, smoothed across north and compensated for map-camera bearing.
- No noisy rotation from stationary GPS fixes.
- One artwork implementation used by the map marker; no duplicate car drawing in another UI component.

The marker must remain crisp and recognisable at normal and high-density screens. It must be tested at multiple zoom levels, rotations, 2D/3D tilt and day/night palettes.

## Visual system

- One spacing scale, one corner-radius family and one map-overlay surface family.
- Search, quick filters, floating controls and the driver sheet must look like parts of one product.
- The map remains visible around overlays. Avoid stacking opaque panels.
- Touch targets should be at least 44dp where practical.
- Text hierarchy: action/next manoeuvre first, route or place identity second, source/freshness third, technical provenance in details.
- Selected filters have a clear active state; disabled filters remain readable and tappable.
- Day/night transitions must update all overlays and markers together, not just the basemap.

## Map intelligence and evidence

All map intelligence must pass through a common normalisation boundary before presentation. A source adapter may produce:
- Navigation telemetry (trip state, position, ETA, route/traffic where the provider exposes it).
- A notification report (e.g. Waze says police reported ahead).
- A visible-UI observation from an explicitly selected app session.
- A driver-submitted report.
- Reference POI data from OpenStreetMap or a licensed places provider.

Every event carries source identity, source capability, observed/received time, freshness, location precision, event type, evidence and confidence. The UI distinguishes:
- **Reported** from **verified**.
- **Live telemetry** from a cached or stale value.
- **Located** from **unlocated**.
- **Official/provider** data from community/driver reports.
- **No connection** from **connected but idle**.

A notification without coordinates is never rendered as a map pin. A source alert may be shown in the workspace with its evidence and timestamp, but route relevance cannot be asserted without enough location/direction data.

## Search and provider boundaries

- Search UI and result rendering belong to BusyBee.
- Provider adapters are replaceable and return a shared place-result model.
- Public Nominatim is for user-submitted searches, not keystroke autocomplete. Do not query it on every character.
- If type-ahead is required, use a provider that explicitly supports it (e.g. Google Places Autocomplete with project, billing, session and field-mask controls) or operate a suitable geocoder such as Photon.
- The public OSRM demo endpoint is prototype-only. It must not be presented as a production routing service.
- OSM attribution remains visible whenever OSM-derived data is displayed.

## Connected-app truth

- Installed-app discovery is not consent.
- Each source adapter declares exactly what it can read and its health/freshness.
- Notification access, selected-app visible UI observation and provider API connections are separate capabilities.
- The unsafe whole-display MediaProjection OCR path stays disabled. It cannot prove which app produced a frame.
- Accessibility is not a hidden background-app scraping or autonomous click agent. Use only a user-selected, disclosed, foreground app observation scope where platform policy and API behaviour permit it.
- Navigation Connect is the supported direction for Waze/Google Maps trip telemetry; it requires backend/project setup and driver consent. It is not a universal incident feed.
- WhatsApp group tracking remains per-group and must be visibly manageable, pausable and revocable.

## Current implementation in this branch

- Replaced the previous stacked map controls with a single expandable driver workspace sheet, compact search surface, filter rail and unified floating controls.
- Kept search results and route selection inside BusyBee.
- Added a more detailed top-down taxi marker with category proportions and camera-compensated GPS heading.
- Added Robolectric rendering checks for transparent marker bounds, category-specific silhouettes and rotation.
- Connected Apps now defaults every app source off, provides Pause All, per-app saved-data deletion, and WhatsApp group controls in the same manager.
- Added per-source notification deletion tests.
- Preserved truthful labels for notification-based road alerts and no-coordinate cases.

## Remaining acceptance work

- [ ] Verify every map screen state: initial load, no GPS, GPS active, explore, search loading, empty results, results, route preview, active navigation, reroute, stale source alert, no source permissions.
- [ ] Verify small and large font settings, display scaling, portrait and landscape.
- [ ] Verify touch targets, keyboard behaviour, sheet drag/tap, filter selection and map gesture conflicts.
- [ ] Verify vehicle marker at multiple headings, 2D/3D, zoom levels, night/day, and stationary GPS.
- [ ] Validate that map overlays never cover MapLibre attribution.
- [ ] Replace the public OSRM demo dependency before production use.
- [ ] Introduce the common map intelligence event model and route-corridor matching only when real location/direction evidence exists.
- [ ] Complete Connected Apps and WhatsApp source management, including global pause, source health, per-group pause and clear-data actions.
- [ ] Test on Yusuf's Redmi Note 12 Pro 5G (Android 14) with real screenshots and GPS movement.
- [ ] Do not call the map experience complete or ship a release until the above checks pass.
