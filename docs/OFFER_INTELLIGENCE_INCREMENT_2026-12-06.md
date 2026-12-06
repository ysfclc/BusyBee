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

## Verification required

- Offer engine tests: only pending PLN offers are ranked; unknown/EUR amounts are not compared against PLN/km.
- SQLite tests: new currency value round-trips; v3 rows migrate with null currency; downgrade retains existing offer rows and unrelated data.
- Android/Rust CI, signed APK verification and provenance on the exact PR head.
- Device acceptance on Redmi Note 12 Pro 5G: map pulse visibility, compare navigation, theme change, and no loss of map/route state.
- Live Uber/Bolt offer acquisition and simultaneous provider capture are not claimed by this increment. Those require supported provider acquisition paths and remain separate milestones.
