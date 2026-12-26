# Local runtime and verification

Pinned baseline: Java 25, Maven 3.9.11 (wrapper), Spring Boot 4.2.1,
PostgreSQL 16, Node 24 and Python 3.12. Web versions are pinned in
package-lock.json; Python versions and hashes are in requirements.lock.
Maven versions come from the pinned Spring Boot parent.

Use the [README native setup](../README.md#native-windows-setup) as the single
startup path. It generates ignored secrets, builds the packaged same-origin UI,
and starts separate app and migration roles on a private disposable PostgreSQL
cluster. The start script checks readiness; stop preserves data. Reset is a
separate explicit destructive command confined to the native data directory.

Run scripts/verify.ps1 with PostgreSQL and k6 paths for the complete native suite.
The harness creates disposable databases and checks actual HTTP sessions,
concurrent postings, service interruption, browser behavior, restore and load.
See [engineering evidence](evidence/release-gate.md). Tests never reset the
persistent native workspace or another project's database.

Runtime uses local PostgreSQL, local deterministic Python rules, bundled scripts
and styles, and system fonts. No paid provider or external API key is required.
Command clients must send Content-Length: unknown body lengths receive 411;
requests over 2 MiB receive 413, with a smaller 1 MiB statement-file limit.

Docker, outbound-disabled container execution, hosted CI and deployment are
separate deferred work. Native results do not establish container or production
readiness. Keep credentials, database files and raw diagnostic captures ignored.
