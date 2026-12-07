# 82 authenticated relay API

- Public endpoint: `https://82.156.142.57:8082` (TLS terminates in HAProxy; the app itself listens only on `127.0.0.1:18082`).
- Management API: `GET /api/vpn/status`, `POST /api/vpn/start`, `POST /api/vpn/stop` with `Authorization: Bearer <token>`.
- Generic HTTPS CONNECT: configure `https://relay:<token>@82.156.142.57:8082` as the HTTPS proxy. It forwards through the existing on-demand Xray HTTP proxy at `127.0.0.1:10809`.
- The current V2RayN installation is an outbound proxy service, not a device-wide WireGuard tunnel. Starting it refreshes the configured subscription using the existing root helper; stopping it leaves the service disabled/inactive as-is.
- Private, loopback, link-local, and other non-public CONNECT destinations are rejected. The API token is generated on the server in `/etc/82-vpn-relay.env` and must never be committed.

Run the local self-check with `python -m unittest codex/82-relay/test_vpn_relay.py -v`.
