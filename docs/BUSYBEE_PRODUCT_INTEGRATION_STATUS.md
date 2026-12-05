# BusyBee product integration status

**Working ref:** `product/busybee-integration-settings-map-2026-12-05`  
**Parent product baseline:** PR #33, driver-first Work workspace  
**Status:** integration work in progress; not a release acceptance record

## Product shell

The app's primary destinations are Drive, Work, Money and You. Settings is a first-class destination reachable from the header on non-map screens and from the Drive map menu. Settings is not a fifth bottom-navigation destination; it is a global control surface.

Settings brings existing controls together:
- Installed Uber Driver and Bolt Driver launch handoffs.
- Android Accessibility permission status and system settings handoff for the configured read-only listener.
- Android notification-listener permission status and settings handoff.
- Per-session Android app-window capture start/stop.
- BusyBee local-alert permission and enabled state.
- Vehicle profile and offer decision-rule editors.
- Persisted map overlays and camera perspective preference.
- Source/permission inventory and diagnostic copy.

The old capture/source card was removed from the You screen so the same controls are not presented in two different places.

## External app capability truth

The current production Android integration is **not an external-app action executor**.

Implemented:
- Launch Uber Driver and Bolt Driver when installed and visible to the app package manager.
- Observe visible text-change events from the exact Uber/Bolt package allowlist when the driver enables the Android Accessibility service.
- Read Android notifications when the driver grants notification-listener access.
- Start a user-approved, one-session app-window screen capture and on-device OCR; stop that session from BusyBee or its foreground notification.
- Review captured evidence inside BusyBee.

Not implemented:
- Tap or gesture controls in Uber/Bolt.
- Type into fields or submit forms in those apps.
- Accept, decline, cancel, or otherwise commit a ride action on the driver's behalf.
- General control of arbitrary installed apps.
- A verified Uber Driver or Bolt provider API connection.

The accessibility XML explicitly disables gesture capability and the service implementation is read-only. Settings must not imply otherwise. A future action layer requires a separate, explicit design for supported actions, user confirmation, target-app/package verification, execution evidence, cancellation, and safe failure. Do not silently enable Accessibility gestures as a shortcut.

## Map capability truth

Implemented map sources and behavior:
- OpenFreeMap vector basemap with day/dusk/night styles.
- Android location, driver marker, foreground route guidance and text-to-speech.
- Nominatim destination search restricted to Poland.
- OSRM road-route alternatives; route ETAs do not include live traffic.
- Overpass/OpenStreetMap nearby mapped places, named/addressed buildings and mapped entrances.
- Overpass-derived roadworks/hazard objects and private on-device driver reports.
- Open-Meteo weather context.

The map does **not** currently have a verified live traffic-speed feed, comprehensive live incident feed, provider navigation SDK, or guaranteed complete POI coverage. OSM features are mapped data, not a promise of current operating hours, access, availability or traffic conditions.

Map layers and camera perspective preference are stored in the existing command-centre settings table. Nearby places are now an explicit Places layer. Map details are also requested around the fallback Kraków camera target when location permission has not yet been granted.

## Data ownership truth

BusyBee uses the existing local SQLite stores. This integration does not add a fourth ledger or migrate existing driver records. In-app export, backup/restore, selective deletion and full data deletion are not yet implemented. The Settings screen must state those limitations clearly.

## Acceptance still required

- Kotlin/Android CI on the exact candidate commit.
- Physical installation and update over an existing installation on Android 14.
- Existing SQLite data preserved after update.
- Settings and system-permission round trips verified on device.
- Map validated in Kraków at street, neighbourhood and city zoom levels; POI labels must remain legible and not overwhelm the map.
- Route search, alternative selection, route guidance, recentering, layer persistence and offline/error states verified on device.
- Screenshots at 320/360/600/840/1024dp, font scaling and TalkBack review.
- No claim of external-app action execution until a real action executor is implemented and independently tested.
