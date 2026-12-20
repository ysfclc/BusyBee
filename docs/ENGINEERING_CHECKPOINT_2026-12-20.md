# BusyBee engineering checkpoint — 2026-12-20

## Repository and exact source

- Repository: `ysfclc/BusyBee`
- Default branch: `main`
- Application source baseline before this documentation-only checkpoint: `e1e2e0cb0f639c66af53cd3e76156c6eadaede47`
- Documentation-only main HEAD after this checkpoint: `5306839e384ad341b48a6b4fed46b704606f1562`
- Latest source commit: [Build coherent driver workspace foundation](https://github.com/ysfclc/BusyBee/commit/e1e2e0cb0f639c66af53cd3e76156c6eadaede47)
- Product authority: [README](../README.md), [canonical product contract](PRODUCT_CONTRACT.md), [roadmap](ROADMAP.md), [stabilization plan](STABILIZATION_PLAN.md).

## What main now contains

The December 7 mainline increment adds a deterministic, read-only `DriverWorkspaceStateBuilder` and wires its snapshot into Work. It composes existing evidence rather than introducing a third persistent data store:

- fresh and stale pending offers;
- provider journey activity and focused provider evidence;
- an active provider trip only when fresh explicit `TRIP_STARTED` evidence exists;
- a separate navigation summary derived from the Drive session;
- per-source enabled/health/last-signal state;
- pending evidence-review count.

The implementation explicitly does not infer a provider trip from an accepted offer or a planned route. `DriverWorkspaceStateBuilderTest` covers fresh/stale offer separation, accepted-offer versus trip distinction, route versus provider-trip distinction, explicit fresh trip-start evidence, and source-health counts.

## Exact-source CI and signed release evidence

GitHub Actions push run [#866](https://github.com/ysfclc/BusyBee/actions/runs/47859528219) is associated with the exact main HEAD above and completed successfully on 2026-12-07.

The single job completed all listed steps successfully, including:

1. release identity and launcher-artwork guard;
2. workflow validation and actionlint;
3. Java 17 and Android SDK/NDK setup;
4. Rust domain tests and Android native-library builds;
5. Android app tests;
6. owned plaintext-observer POC tests and build;
7. persistent release-keystore preparation;
8. signed release APK assembly;
9. APK signature verification;
10. APK provenance/checksum generation;
11. GitHub Release publication.

The published artifact is [BusyBee build-866](https://github.com/ysfclc/BusyBee/releases/tag/build-866), version `0.1.866`, production package `com.ysfclc.busybee.drivercommandcentre`. The workflow's debug APK validation step was skipped because the signed release path succeeded. The workflow run's Actions artifact list is empty; the APK is published as a GitHub Release asset.

## Open acceptance gates

- **BB-002 runtime stability:** the historical `IllegalStateException` still has no exact reproduction sequence or target-device DIAG/logcat evidence. Do not claim the workspace increment fixes it.
- **Physical-device acceptance:** install/update without uninstall or clearing data; exercise map, Work, Money, You, Settings and Sources; validate location, route lifecycle, permissions, background/foreground transitions and local data preservation.
- **Provider integration:** Accessibility and notification observations remain explicitly enabled, read-only and partial. No verified Uber/Bolt individual-driver API is claimed.
- **Provider Bridge:** issue [#12](https://github.com/ysfclc/BusyBee/issues/12) still tracks cross-source deduplication/conflict handling, migration acceptance and complete capability-health reporting. PR #29's third-database design remains draft and requires an explicit architecture decision; do not merge it wholesale.
- **Owned plaintext observer:** issue [#11](https://github.com/ysfclc/BusyBee/issues/11) remains a separate controlled owned-app research track, not a production provider integration.
- **PR #58:** remains a draft documentation handoff based on the older `4448884` source revision; it is not evidence for the newer `e1e2e0c` mainline state.

## Next engineering order

1. Preserve the current two production SQLite stores and all existing user data.
2. Obtain BB-002 DIAG/logcat evidence and reproduce the exact failure on the target phone.
3. Fix only the confirmed root cause and add a focused regression test.
4. Re-run exact-head Rust/Android tests, signed build and update-compatibility checks.
5. After stabilization, advance the Work decision workflow: unified evidence inbox, comparable fresh offers, transparent missing fields and explicit handoff to the official provider app.

A green CI run is build/test/signing evidence, not physical-device acceptance or product completion.
