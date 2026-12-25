# ADR 001: reserve keys and lock accounts in PostgreSQL

Use READ COMMITTED transactions. Reserve `(actor, operation, key)` with a unique
insert. A conflicting insert waits for the first transaction; the following
statement sees its committed receipt. Rollback removes the reservation. Store
the original HTTP status and receipt snapshot before commit.

Decisions and reversals lock the target transfer first. All postings then lock
accounts by ascending UUID, recheck ownership, state and funds, and write both
entries and projections. Deferred database constraints check the final journal,
source transfer and reconstructed balance. Return success only after commit.
Risk HTTP calls run before this transaction. No network call holds money locks.

Alternative: optimistic version checks could retry competing balance updates.
They reduce waiting in some workloads but complicate multi-account commands,
idempotent outcomes and error reporting. Explicit row locks make this small
sandbox's contention behavior easier to inspect. Lock waits are bounded at
three seconds. The app has no process-wide financial lock.

Evidence: tests/api/test_transfers.py exercises 20 simultaneous identical keys,
competing withdrawals, opposing directions, injected failure, correction links
and review races over separate HTTP sessions/database transactions.
