# Rani AI Backend (`https://muhammad-azam.fly.dev`)

This folder contains the complete, zero-dependency Node.js backend ready to deploy to **Fly.io** (primary) and **Render / Railway / Koyeb** (secondary backup server from another company for automatic failover).

## Deploy to Fly.io (Primary)

```bash
cd server
flyctl auth login
flyctl secrets set JWT_SECRET="$(openssl rand -hex 32)" OTP_PEPPER="$(openssl rand -hex 32)"
# Optional: connect your SMS/email webhook provider for real external OTP delivery:
# flyctl secrets set OTP_DELIVERY_WEBHOOK_URL="https://your-provider.example.com/send" OTP_DELIVERY_WEBHOOK_TOKEN="..."
flyctl deploy -a muhammad-azam
```

`fly.toml` is configured with `auto_stop_machines = "stop"`, `auto_start_machines = true`, and `min_machines_running = 0` so Fly.io sleeps the machine when idle and stretches your free monthly allowance.

## Deploy Backup Server (Second Company — Render)

1. Push `/server` to GitHub.
2. Create a new Web Service / Blueprint on Render using `server/render.yaml` (`SERVER_ROLE=secondary`).
3. Paste the secondary `https://...` URL into **Server Management Control -> Backup Server URL** inside Rani AI and tap **Save Config**.

When the primary server hits its free usage limit (`429` / `quotaExhausted`) or goes unreachable, Rani automatically switches to the secondary server, and switches back when the secondary runs out or fails.

## Routes

- `GET /api/health` — Health, latency, free usage %, active/sleeping engines, Server Monitor state
- `POST /api/auth/otp/send` — Generates CSPRNG 6-digit OTP (hashed with HMAC-SHA256, rate-limited)
- `POST /api/auth/otp/verify` — Verifies OTP, issues HS256 JWT + rotating SHA-256-hashed refresh token + Home bypass flags
- `POST /api/auth/session/refresh` — Rotates refresh token and issues new JWT
- `GET /api/auth/session/verify` — Verifies Bearer JWT
- `POST /api/auth/logout` — Revokes active JWT `jti`
- `GET /api/server/config` & `POST /api/server/config` — Syncs model, timeout, failover, and backup URL config
- `GET /api/engines/status` — Lists all 20 Rani engines (all sleeping by default)
- `POST /api/engines/run` — Wakes only the needed engine, executes, returns written answer, and puts it back to sleep immediately; big actions return `requiresApproval: true`
- `POST /api/monitor/test` — Wakes Server Monitor for an on-demand test and shuts it right back down after responding
- `POST /api/actions/approve` — Confirms or cancels pending big actions

## Local Tests

```bash
cd server
npm test
```
