# Container configuration preflight

2026-12-27: configuration checks passed; container runtime gate remains pending.
Application source and the verified native gate are unchanged.

- Docker Compose 5.8.1 standalone Windows binary installed in ignored E-drive
  tooling, verified against the official release SHA-256 file:
  `7a0e8c884521adfb5dbf7c6250f89172cd7f5cb68ce284c401cc3fe1a116f988`.
  Source: [Docker Compose release](https://github.com/docker/compose/releases/tag/v5.8.1).
- `compose config --quiet` passed with existing local configuration.
- `scripts/check-compose.ps1` passed using the resolved Compose model. It checks
  the three expected services, internal-only network attachment, loopback-only
  app publication, health checks, image digests and selected host-access settings.
  It captures interpolated configuration without printing credentials.
- A temporary private override with `internal: false` was rejected as expected.
- Actionlint passed for the manual workflow, which now runs the same policy check.
- Build context exclusions now cover nested/alternate environment files, private
  key files, virtual environments, logs and browser test artifacts.

Docker Desktop/Engine is absent on this workstation. A bounded `wsl --status`
probe failed to finish within ten seconds and was stopped. The current process
is not elevated. No OS repair, reboot, hosted workflow or cloud resource was
started. Configuration validation requires no daemon; it does not establish that
the images build, start, preserve data or block outbound traffic in execution.

Next: provide a working Linux container runtime, run the existing Compose build
and health checks, then verify runtime isolation, persistence and compatible
image rollback. These remain release blockers. Native evidence is retained in
[the release gate](release-gate.md). No showcase material was generated.
