# Native UI engineering review

This is verification evidence, not showcase material or a WCAG certification.
Temporary diagnostic captures remain private and are not published. Visual
captures were reviewed at `c05276d`; the final browser rerun on `196b662` covers
the later receipt, audit, clipboard and service-status changes.

The running customer and analyst workspaces were visually inspected at 1440 and
390 pixels, and with 200% CSS enlargement. The browser suite also checks widths
320, 390, 768 and 1440. These checks found no horizontal document overflow.
The layouts use readable system fonts, visible labels, tabular amounts, sufficient
button targets, a desktop rail and mobile bottom navigation. No animation is used.
CSS enlargement is not a claim that every browser/OS zoom combination was tested.

Keyboard checks cover sign-in tab order and submission, receipt heading focus,
and return to activity with dates preserved. Native form controls retain standard
keyboard behavior. Automated axe checks cover the customer account view and the
recovered receipt. Browser journeys additionally exercise analyst review, statement
exception investigation, and receipt navigation on desktop and phone.

The UI uses real account balances, server-filtered transfer statuses and dates,
current receipt data, attributed audit events and database operational counts.
Pending/rejected transfers never appear as posted ledger entries. Original and
reversal receipts remain separate. Exact-money formatting includes negative values
between zero and minus one euro without losing the sign.

Both customer and analyst ambiguous command outcomes retain their original keys
across reloads. Tests drop the response only after the actual server has committed,
then recover the original transfer or decision. Session invalidation removes the
account/operations workspace. Empty, loading and failed-refresh states are explicit.

The initial expanded browser run failed because a test selected the text Posted
without limiting its scope to the receipt; it also matched the new status option.
The assertion was corrected, the failure retained in private logs, and the suite
rerun against a fresh database. Automatic retries remain disabled.

UI implementation choices are recorded in [ADR 002](../adr/002-ui-state.md).
See the [release record](release-gate.md) for the exact final tested revision.
