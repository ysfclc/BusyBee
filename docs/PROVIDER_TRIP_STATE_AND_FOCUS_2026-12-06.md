# Provider Trip State and Focus — 2026-12-06

Status: implementation in progress; CI and physical-device acceptance pending.

## Purpose

Provider lifecycle events now enter the shared ledger, but the app still had no single rule for deciding whether a ride was merely accepted, actually in progress, completed, cancelled, stale or conflicting across providers.

## State model

- `OFFER_ACCEPTED` creates an `ACCEPTED` state; it is not shown as an active passenger trip.
- `TRIP_STARTED` creates `IN_PROGRESS` only when an explicit lifecycle event was captured.
- `TRIP_COMPLETED` and `TRIP_CANCELLED` end that provider's active state.
- Generic trip screens and `SOURCE_OBSERVATION` events never create active trip state.
- Late acceptance evidence cannot downgrade an already active trip.
- State older than four hours is treated as stale and cannot claim current focus.
- If more than one provider is accepted/active, the reducer returns a conflict rather than choosing a provider.

## Map behaviour

- An explicit active trip takes priority over stored-offer comparison in the map pulse.
- An accepted-but-not-started ride is shown separately from an active trip.
- Multiple provider states show a conflict card and require review.
- The card includes the evidence source label and opens the Work event timeline.

## Critical boundary

BusyBee focus is an in-app presentation decision only. It does not pause, force-stop, silence or control Uber/Bolt/FreeNow. The card explicitly tells the driver that competing apps remain running. No provider is auto-selected when evidence conflicts.

## Tests

- Accepted → started → completed/cancelled transitions.
- Accepted is not reported as active.
- Ambiguous observations are ignored.
- Multiple providers create conflict.
- Stale states do not claim current focus.
- Out-of-order events and late acceptance do not regress an active trip.
- A new acceptance after completion creates a new accepted state.

## Remaining work

- Physical-device verification of event capture and map state transitions.
- FreeNow package identity and source support remain unverified.
- No official provider API adapters are connected.
- Actual competing-app pause/force-stop remains unsupported through ordinary Android app permissions.
- A full cross-screen trip lifecycle and user-controlled focus override are still separate work.