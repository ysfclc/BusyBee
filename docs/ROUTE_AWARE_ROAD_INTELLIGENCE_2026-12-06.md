# Route-aware Road Intelligence — 2026-12-06

**Status:** implementation submitted for CI validation. Physical-device and live-source acceptance are pending.

## Driver outcome

When a route is planned, BusyBee now queries mapped OpenStreetMap roadworks and hazard observations around evenly spaced points along that route, instead of querying only around the current map centre. Without a planned route, the existing map-centre lookup remains.

- Selects up to eight query centres, spaced by travelled route distance rather than raw geometry vertex count.
- Queries a 2.2 km radius around each centre for mapped construction and hazard objects.
- Automatically refreshes the road observations when a route is planned or recalculated.
- Shows each event's distance from the planned route in its marker details and prioritises nearer-route events in marker draw order.
- Requests OSM element metadata and displays the OSM last-edit timestamp when the source returns one.

## Source and confidence boundaries

This remains **mapped OpenStreetMap data**, not a live road-closure, traffic-speed, crash, or police feed. The OSM timestamp is the element's last edit time, not proof that the road condition was observed at that time or is still active. Events are marked "near route" only as a geometric distance cue; BusyBee does not infer a closure or obstruction from proximity.

The query uses a bounded set of samples, not a continuous full-route polygon. Long routes may have gaps between sampled areas. Overpass availability and response time remain external dependencies. No traffic-speed, ETA correction, demand heatmap, or route-avoidance claim is added.

Weather remains an independent Open-Meteo current-weather lookup around the map centre; it is not presented as an incident feed.

## Tests added

- Map-centre fallback when no route exists.
- Eight-centre route sampling and endpoint preservation.
- Distance-balanced sampling when route geometry has uneven vertex density.
- Query construction for mapped construction and hazard elements.
- Route-distance label formatting.

## Verification boundary

CI is the next gate for compile, unit tests, signed APK assembly and signature verification. No physical-device map visual, GPS route, or live Overpass acceptance is claimed until tested on the driver's phone.
