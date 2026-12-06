# Map offer intelligence increment — 2026-12-06

**Branch:** `feature/map-offer-intelligence-2026-12-06`
**Base:** current `main` after BusyBee build-798 documentation commits
**Scope:** first offer-intelligence slice after the Drive cockpit dock.

## Driver experience

- Drive shows a compact, map-native offer pulse only while pending offers exist.
- The pulse identifies the highest-ranked stored comparable offer and opens Work for full comparison.
- Work Inbox adds a best-current-match panel and a short ranked comparison of other comparable offers.
- Every pending offer remains visible below the comparison, including offers that cannot currently be ranked.
- Existing saved decision rules (vehicle cost/km, minimum net/hour, maximum pickup distance, optional passenger rating) are reused. The ranking is not duplicated with a second ruleset.
- The estimate discloses the 25 km/h pickup-time assumption and excludes platform fees, tax, waiting time and unknown adjustments.
- Opening Work is review-only; opening a provider app remains a handoff. No third-party accept/decline action or competing-app pause is introduced.

## Data correctness: currency

The existing offers table did not store currency, while the vehicle-cost assumption is explicitly PLN/km. Comparing an unknown-currency fare against PLN vehicle costs would create a false recommendation.

- Added nullable `offers.currency` with a non-destructive SQLite v3 → v4 migration.
- Existing offers retain all values. Prior `manual` and `notification-review` rows are backfilled to PLN because the old entry form explicitly labelled those amounts as PLN; all other historical rows receive `currency = NULL`.
- The manual/review offer form explicitly labels fare and bonus as PLN and stores `PLN`.
- Captured/imported offers without confirmed currency remain visible but are excluded from PLN ranking.
- Foreign-currency offers remain visible but are not compared against the PLN vehicle-cost model.
- The downgrade recovery path also ensures the nullable column exists without dropping rows or unknown tables.

## Verification

- **Passed on PR head `db348ee1ea4e65877398069db191ed9ac5ff128d`, run #803:** actionlint, Rust domain tests, Android native library builds, Android unit tests, owned plaintext-observer POC tests/build, signed release APK assembly, `apksigner` v2 verification and SHA-256/provenance generation.
- PR artifact: `busybee-pr-41-803`; APK SHA-256: `013075ba730e192f45d0dd9aa1264a8eed5934657e48aef77c20486aa0e812d8`. This is a PR artifact, not the final main release.
- Signer certificate SHA-256: `f81db0b63d9948c645aaeb0ec01960cf4da0c3ef0d4c37e649b950e49fa84864`.
- PR #41 was squash-merged as `600375568aa5f212b84cd77bb5682ed576ba0b79`.
- **Released:** [BusyBee build-804](https://github.com/ysfclc/BusyBee/releases/tag/build-804), version `0.1.804`, built from merge commit `600375568aa5f212b84cd77bb5682ed576ba0b79`. APK SHA-256: `7d6600a75831d5f129bd6eb84a3d94901af0b9df1da258f164dee20f7654af79`. Signature verified with `apksigner` v2; signer certificate SHA-256: `f81db0b63d9948c645aaeb0ec01960cf4da0c3ef0d4c37e649b950e49fa84864`.
- **Still pending:** install over the existing signed app on Redmi Note 12 Pro 5G; verify map pulse visibility, Work comparison, theme changes and map/route persistence.
- Live Uber/Bolt offer acquisition and simultaneous provider capture are not claimed by this increment. Those require supported provider acquisition paths and remain separate milestones.
