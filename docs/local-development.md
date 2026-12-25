# Local runtime and verification

Pinned baseline: Java 21; Maven 3.9.11 (wrapper); Spring Boot 3.5.16;
PostgreSQL 16; Node 24; Python 3.12. Exact web dependencies are in package-lock.json;
Python dependencies and hashes are in requirements.lock. Maven dependency
versions are managed by the pinned Spring Boot parent.

## Native PostgreSQL fallback

Use a separate disposable cluster and port; never reuse another project's data.
Initialize it with `initdb -D <local-data> -U finledger_owner -A scram-sha-256 -W`.
Start it with `pg_ctl -D <local-data> -l <local-log> -o "-p 55432 -h 127.0.0.1" start`.
Using psql as the cluster owner, create database `finledger` and the restricted
login `finledger_app` with the generated `.env` application password. Do not
grant superuser, schema ownership or role-management privileges to this login.

Load `.env` values into process environment variables and set
`DB_URL=jdbc:postgresql://localhost:55432/finledger`. Flyway uses the migration
login; application queries use the restricted login. Build web with
`npm.cmd ci` and `npm.cmd run build` in web, then `./mvnw.cmd package` in backend.
Run `java -jar backend/target/finledger-0.1.0-SNAPSHOT.jar` from the root.
Run the risk service from risk-service with
`python -m uvicorn app.main:app --host 127.0.0.1 --port 8000`.

To verify T01, record the installation row, stop only the disposable cluster,
assert `/api/v1/readiness` returns 503, restart it, assert 200, and verify the
installation row is unchanged. Unit tests alone do not complete T01.

## Dependency sources

Java archives: https://adoptium.net/installation/archives/ (verify SHA-256).
Maven wrapper: https://maven.apache.org/tools/wrapper/.
Spring baseline: https://docs.spring.io/spring-boot/3.5/index.html.
Dependencies are fetched during setup only. Runtime must work without internet;
container-network isolation remains a required release check.
