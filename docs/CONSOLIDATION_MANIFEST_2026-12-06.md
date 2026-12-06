# BusyBee consolidation manifest — 2026-12-06

**Purpose:** record how the existing BusyBee work is being consolidated into one driver app and one release line without discarding useful work.

## Integration candidate

- Branch: `integration/busybee-one-product-2026-12-06`
- Starting UI baseline: `feat/driver-map-experience-v2-2026-12-06`
- Starting commit: `f429f19da5699862d1ac75f72aea4476788e991f`
- Canonical target: `main`
- Final APK must be built from the merged `main` commit, not from an old PR artifact.

## Included and reconciled work

| Source | Disposition |
|---|---|
| PR #33 — driver-first Work, Settings and Drive | Included as the foundation of the cumulative UI stack |
| PR #36 — connected-app intelligence and map workspace | Included through the stack base; selected later camera improvements restored explicitly |
| PR #37 — map experience v2 | Selected as the current map/workspace baseline |
| PR #38 — in-app search and navigation progress | Reconciled into the candidate without replacing its richer in-app results panel with the older dialog UX: place preview marker, route action, explicit Google Maps handoff and monotonic progress are present |
| PR #30 — startup recovery / SQLite downgrade safety | Startup recovery surface and privacy-filtered diagnostics added; idempotent database downgrade coverage added against the candidate schema |
| PR #31 — conservative capture classification | Notification and screen classification tightened; generic pickup/accept language no longer creates a new offer; observations remain reviewable as observations |
| PR #36 camera work | Smooth vehicle marker interpolation, speed-adaptive look-ahead/zoom and bounded camera animation restored, with regression tests |

## Deliberately not copied wholesale

These are retained as source branches. Their useful work is not deleted, but their entire trees are not safe to merge wholesale into the current release line.

| Source | Reason for selective treatment |
|---|---|
| PR #35 — Settings and app-access UI | Older overlapping MainActivity/settings implementation. The selected map branch already has a settings surface and a generic Sources catalogue. The branch remains available for component-level design review. |
| PR #29 — native provider bridge / unified activity ledger | Large parallel line (176 commits ahead and 71 behind current main at audit time) with overlapping MainActivity, DriverCommandStore and DriverMirrorStore changes plus an isolated App Observer project. Its provider-neutral ledger, coverage and money modules are valuable, but require a separate schema/API reconciliation rather than a wholesale merge that could overwrite current app and database work. |
| PR #24 — observation foundation and App Observer research | Includes a separate research Android application and its own capture pipeline. It remains research/source material; the production BusyBee APK must remain one application. |
| PR #32, #26, #27, #19 and documentation/research branches | Keep their product, UX, privacy and nearby-alert research available; fold relevant decisions into the canonical contract rather than duplicating old roadmaps in the app. |
| Historical navigation, proximity and provider branches | Preserve as recoverable history. Reuse only specific capabilities after comparing them against the current map/navigation implementation. |

## Preservation rules

1. No source branch is deleted as part of this consolidation.
2. Do not merge a branch merely because its CI once passed. CI applies only to the exact commit tested.
3. Do not replace a richer screen or feature with a smaller implementation without an explicit preservation comparison.
4. Database changes must be additive, versioned and tested against populated older and newer schemas.
5. The final release must be built from the final `main` commit and have a fresh signed APK, checksum and provenance.
6. CI success is not physical-device acceptance. Map rendering, GPS, provider capture, route guidance and permissions must remain labelled device-unverified until exercised on the target phone.

## Known product capabilities not to misrepresent

The integrated candidate is a driver workspace with map, sources, work and money surfaces. It does **not** yet prove that third-party ride providers expose official APIs for in-app Accept/Decline or automatic online/offline switching. Unsupported actions must remain explicit handoffs. Multi-stop provider-trip editing, full route-aware incident avoidance and the complete canonical cross-provider trip ledger remain acceptance targets, not claims of already-complete implementation.
