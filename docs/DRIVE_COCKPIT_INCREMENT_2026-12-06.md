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

- **Passed on PR head `2d644540626f627a085f9222f3b923241d0d86d3`:** actionlint, Rust tests, Android native library builds, Android unit tests, owned plaintext-observer POC tests/build, signed release APK assembly, `apksigner` verification and checksum/provenance generation.
- PR artifact uploaded as `busybee-pr-40-797`; it is not the final release artifact.
- **Released:** [BusyBee build-798](https://github.com/ysfclc/BusyBee/releases/tag/build-798), version `0.1.798`, built from merge commit `be4d061ef06dd44963b24bb6e398c2bfc1410585`. APK SHA-256: `753bdb3ce404898b2b50c0df19785d329faef862a438a0672fd869626c79ebf8`. Signature verified with `apksigner`.
- **Still pending:** install over the existing signed BusyBee app on the target Redmi Note 12 Pro 5G without clearing app data; verify Drive → Offers → Drive, Drive → Money → Drive and Drive → You → Drive while confirming map/route/camera state; inspect free-drive, route-preview, active-navigation and expanded-sheet states at normal and large font sizes.

This is a focused UX increment, not the completed redesign or full product target. The multi-provider dispatch, offer comparison, provider-authorised actions, multi-stop route editing, route-aware road events and universal selected-app intelligence remain separate unfinished product milestones.
