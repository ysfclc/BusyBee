# Drive cockpit increment — 2026-12-06

**Branch:** `feature/drive-cockpit-dock-2026-12-06`
**Base:** `main` at `e22e62f3a542e35a2b6ecd3a27eb909915bdf6d9`
**Scope:** first visible UX increment after the one-product consolidation.

## What changes in the next candidate

- Drive remains the default, full-screen MapLibre workspace.
- The conventional global bottom navigation rail is hidden while Drive is active, reclaiming map viewport space.
- The map's own bottom dock now exposes three direct, working destinations: Offers (Work), Money and You.
- The dock height and floating-control/report offsets are adjusted for the new navigation row and for collapsed, expanded and active-navigation states.
- Non-map workspaces retain the existing global navigation rail.
- Existing map search, layer chips, route preview, Start/Stop, external Maps handoff, map annotations, source controls and navigation state are not replaced.

## Why this is the first visible step

The product contract defines Drive as a full-screen spatial workspace, with contextual controls and a bottom-sheet/overlay model. A permanent global tab rail competing with the map dock diluted that hierarchy. The new dock makes the map feel like the operating surface and makes the other driver workspaces one tap away without turning Drive into a dashboard.

## Preservation / safety

- No database schema, persisted data, permissions, source adapters, provider actions or navigation calculations are changed.
- No third-party ride app is controlled or tapped.
- Existing app navigation remains available outside Drive.
- The map view remains attached through `TabScreenHost`; this change does not recreate MapLibre on tab switches.
- The global rail is hidden only when `selectedTab == DRIVE`; it is restored for Work, Money and You.

## Verification still required

- Android unit tests, Rust tests/native library build and signed APK assembly on this exact branch head.
- Inspect CI output for compile/test/signature/artifact provenance.
- Install over the existing signed BusyBee app on the target Redmi Note 12 Pro 5G without clearing app data.
- Verify Drive → Offers → Drive, Drive → Money → Drive and Drive → You → Drive, confirming the map, current route and camera survive.
- Check dock and floating controls in free-drive, route-preview, active-navigation and expanded-sheet states, including small-screen/large-font behaviour.

This is a focused UX increment, not the completed redesign or full product target. The multi-provider dispatch, offer comparison, provider-authorised actions, multi-stop route editing, route-aware road events and universal selected-app intelligence remain separate unfinished product milestones.
