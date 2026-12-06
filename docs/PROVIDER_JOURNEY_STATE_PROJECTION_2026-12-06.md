# Provider Journey State Projection — 2026-12-06

Status: implementation in progress; CI and physical-device acceptance pending.

## Problem

BusyBee already stores package-scoped Uber/Bolt accessibility observations in the durable Provider Bridge event ledger. The map pulse could show a recent raw offer event, and Money could show a unified activity timeline, but Drive and Work did not share one consistent provider lifecycle summary.

## State projection

`ProviderJourneyStateReducer` derives a lightweight read model from the existing event ledger. It does not create another database or mutate source events.

- Each supported provider has two separate evidence lanes: latest offer lifecycle event and latest trip lifecycle event.
- Explicit offer states include observed, accepted, rejected, expired and cancelled.
- Explicit trip states include started, completed and cancelled.
- An accepted offer does not imply the passenger trip has started.
- A later offer does not erase the latest trip lane, and a trip event does not overwrite the latest offer lane.
- Events are kept separate unless the source supplies explicit correlation/external identity. BusyBee does not infer that the latest offer and latest trip are the same ride.

## Freshness and Drive focus

- Freshness is based on `receivedAtEpochMs`, not the provider-screen timestamp, because the visible UI timestamp is not guaranteed to be an event occurrence time.
- Future-dated or older-than-window evidence is not treated as current and is labelled `LAST SEEN`.
- Drive focus prioritises a fresh, explicitly observed `TRIP_STARTED` state over a newer unaccepted offer from another provider. If no fresh started trip exists, the latest received lifecycle event is shown.
- Observed offers are labelled `NOT RANKED`; this projection does not add a new live-offer ranking algorithm.

## UI surfaces

- Drive map pulse: surfaces a fresh accepted/start/completed/cancelled lifecycle event ahead of an unaccepted offer pulse; if no fresh provider lifecycle exists, it can show the latest observed provider event with freshness/source.
- Work Inbox: displays the latest offer lane and latest trip lane separately for Uber/Bolt, with source method, received time, completeness and explicit missing fields.
- The Work card opens the native provider app for verification. It does not accept, decline, cancel, pause or otherwise control that provider app.
- Money's existing activity projection remains an event-history view; it is not an authoritative active-ride reconciliation.

## Evidence boundaries

- Current supported identities remain the exact Uber Driver and Bolt Driver package identities already verified in the app.
- The current live source is package-scoped, read-only Android accessibility UI observation, not an official Uber or Bolt API.
- Notification evidence is secondary. It is not proof that a ride is available or active.
- FreeNow is not yet a supported live provider source.
- No competing-app pause/force-stop mechanism is implemented.

## Tests

`ProviderJourneyStateReducerTest` covers:
- Separate per-provider offer/trip lanes.
- Accepted offer is not promoted to started trip.
- Later offer does not erase the trip lane.
- Unsupported providers and ambiguous source observations do not create lifecycle state.
- Freshness uses received time; stale/future events are not current.
- Incomplete offers remain unranked and missing fields remain absent.
- Fresh active-trip focus outranks a newer unaccepted offer; a stale active-trip observation does not.

## Acceptance still required

- Full PR CI and signed APK verification.
- Physical-device checks with Uber/Bolt accessibility access on/off, Work inbox reload, Drive pulse reload and stale event display.
- Confirm that a process restart rebuilds the projection from the durable provider ledger and does not create duplicate events.
- Confirm that a provider app handoff is an explicit user action and that no screen controls are activated.

## Remaining architecture work

This is a derived status projection, not the final provider/trip domain model. BusyBee still needs a carefully correlated active passenger trip entity with source identity, state transitions, cancellation/completion semantics, and cross-screen subscriptions. Until source IDs/correlation are available, separate provider evidence lanes remain intentionally unlinked.