# UI state and navigation

The native application uses React components, typed fetch requests, semantic HTML
controls and local CSS. This supersedes the initially proposed React Router,
TanStack Query, Tailwind, dialog and icon packages for this implementation.

The application has one same-origin workspace per session. Anchor navigation and
inline receipt details preserve the filters and scroll context without routing
configuration. Back controls restore keyboard focus. Native selects, dates and
forms avoid custom widget keyboard behavior. Text identifies every action and
status; icons are not needed to understand an outcome.

Server data is never used as an optimistic balance. Refreshes retain error context,
responses are not cached, and session invalidation unmounts the workspace. Commands
retain actor-scoped keys and payloads in session storage only while an outcome is
unknown. Receipts retained after success store an ID and reload authoritative data.

This reduces dependencies and the number of cache invalidation paths for the local
sandbox. The tradeoff is explicit loading/error state in components and a longer
single-page workspace. Add routing and a query cache if independently addressable
screens or shared server state expand enough to justify them. Do not introduce a
cache for authoritative balances without an invalidation design and tests.

The functional requirements remain unchanged: server-side authorization, exact
money, accessible actions, preserved filters, safe retry, and responsive layouts.
