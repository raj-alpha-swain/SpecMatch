# SpecMatch

**Find the Indian Standards a procurement specification must meet.** Paste a spec or upload a whole tender; get ranked IS numbers with reasons, latest-version warnings and related standards.

Built on Smart India Hackathon 2026 problem statement **SIH26108** (Ministry of Consumer Affairs, Food & Public Distribution).

Angular · Spring Boot (×2) · FastAPI + scikit-learn · Anthropic Claude · Socket.IO · MySQL

![Dashboard](docs/screenshots/dashboard.png)

| | |
|---|---|
| ![Login](docs/screenshots/login.png) | ![Team](docs/screenshots/team.png) |
| ![Add member](docs/screenshots/add-member.png) | ![Notifications](docs/screenshots/notifications.png) |

## Documentation

1. [Product and idea selection](docs/01-product-and-idea-selection.md): SIH shortlist compared, why SIH26108, data sources, startup roadmap
2. [Architecture](docs/02-architecture.md): diagrams, data ownership, ML design and evaluation, Claude guardrails, bulk jobs, failure handling
3. [Ten-day plan](docs/03-ten-day-plan.md): day-by-day tasks, P0/P1/P2, Definition of Done
4. [Complete project documentation](docs/04-project-documentation.md): status, services, APIs, configuration, setup, testing, troubleshooting, completion checklist

## Repository layout

```
specmatch/
├── core-service/        Spring Boot: auth (RS256 JWT + JWKS), users, catalogue, analyses, ML + Claude calls   :8080
├── insight-service/     Spring Boot: bulk tender jobs, notifications, revision alerts, analytics               :8081
├── realtime-gateway/    Node + Socket.IO: socket auth, rooms, presence, live job progress                       :3000
├── ml-service/          FastAPI + scikit-learn: group classifier, retrieval + learned re-ranker                 :8000
├── frontend/            Angular 22 SPA                                                                          :4200
├── scripts/             MySQL init, JWT key generation
├── http/day1.http       Runnable API walkthrough (IntelliJ / VS Code REST Client)
└── docs/                Architecture, plan, screenshots
```

## What works today (Day 1 foundation)

- Register an organization (tenant) + admin; login; logout
- RS256 access tokens (15 min, in memory) + rotating refresh tokens (HttpOnly cookie, reuse detection, family revocation)
- JWKS endpoint: insight-service and the Socket.IO gateway verify tokens with core's **public** key
- Roles ADMIN / ANALYST / VIEWER, tenant-scoped queries, BCrypt passwords, AES-256-GCM encrypted phone numbers (masked in lists)
- Audit log (logins, failed logins, token reuse, member changes); RFC 7807 errors; Swagger on both Spring apps
- Team admin: search, role filter, sort, pagination, add member, enable/disable (revokes sessions)
- Live presence over Socket.IO; notifications API; ML service with versioned model registry and readiness checks
- Tests: JUnit/Mockito, Vitest, node:test, pytest

The catalogue, analyses, bulk jobs, ML models and Claude features are built on Days 2–10 (see the plan).

## Prerequisites

| Tool | Version |
|---|---|
| JDK | 21 |
| Maven | 3.9+ (or IntelliJ's bundled Maven) |
| Node.js | 22.22+ or 24.15+ (required by Angular 22) |
| Python | 3.12+ |
| MySQL | 8.0+ |
| OpenSSL | optional (Git Bash includes it on Windows) |

## Run it locally (no Docker yet)

**1. Databases** (once, as MySQL root)
```bash
mysql -u root -p < scripts/mysql/init.sql
```
This creates `specmatch_core` and `specmatch_insight` with one user each. Keep passwords in sync with the `.env` files.

**2. Secrets**
```bash
cp core-service/.env.example core-service/.env
cp insight-service/.env.example insight-service/.env
cp realtime-gateway/.env.example realtime-gateway/.env
cp ml-service/.env.example ml-service/.env
```
Put an AES key in `core-service/.env` → `APP_ENCRYPTION_KEY=`:
```bash
openssl rand -base64 32
# PowerShell 7: [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
```
Optional, for tokens that survive restarts: run `./scripts/generate-jwt-keys.sh` (or `pwsh ./scripts/generate-jwt-keys.ps1`), then uncomment the two `JWT_*_PATH` lines in `core-service/.env`.

**3. Start the services** (one terminal each; start core first)
```bash
cd core-service && mvn spring-boot:run
cd insight-service && mvn spring-boot:run
cd realtime-gateway && npm install && npm start
cd ml-service && python -m venv .venv && source .venv/bin/activate && pip install -r requirements-dev.txt && uvicorn app.main:app --reload --port 8000
#   Windows: .venv\Scripts\activate
cd frontend && npm install && npm start
```
In IntelliJ, set each Spring run configuration's **working directory** to its module folder so `.env` is found.

**4. Open** http://localhost:4200 → *Create a workspace*.

| Service | URL |
|---|---|
| App | http://localhost:4200 |
| core-service Swagger | http://localhost:8080/swagger-ui.html |
| insight-service Swagger | http://localhost:8081/swagger-ui.html |
| ml-service docs | http://localhost:8000/docs |
| Gateway health | http://localhost:3000/health |

## Verify Day 1

1. Register → dashboard; the top-bar chip turns **Live** and you appear under *Team online*.
2. *Team* → *Add member* → add an Analyst with a phone number. The list masks the phone; `SELECT phone_encrypted FROM users` shows ciphertext.
3. Second browser profile → sign in as the analyst → both browsers show both people online.
4. As admin, disable the analyst → their refresh tokens are revoked at once; within 15 minutes (access-token lifetime) their next refresh fails and they land on the login page.
5. Reload the page → still signed in (session restored from the HttpOnly refresh cookie).
6. Let the dashboard's session countdown reach 00:00, then navigate: one silent refresh, no logout.
7. Run `http/day1.http` top to bottom, including the tampered token rejected by insight-service.
8. Refresh-token reuse detection:
   ```bash
   curl -s -c jar.txt -H "Content-Type: application/json" \
        -d '{"email":"raj@acme-procurement.test","password":"correct horse battery staple"}' \
        http://localhost:8080/api/v1/auth/login > /dev/null
   cp jar.txt stolen.txt
   curl -s -o /dev/null -w "%{http_code}\n" -b jar.txt -c jar.txt -X POST http://localhost:8080/api/v1/auth/refresh   # 200, rotated
   curl -s -w "\n" -b stolen.txt -X POST http://localhost:8080/api/v1/auth/refresh   # 401: old token reused
   curl -s -o /dev/null -w "%{http_code}\n" -b jar.txt -X POST http://localhost:8080/api/v1/auth/refresh               # 401: family revoked
   ```
   `audit_logs` now contains `REFRESH_TOKEN_REUSE_DETECTED`.

## Tests

```bash
cd core-service && mvn test         # JWT, refresh rotation/reuse, login rules, AES-GCM, slugs, masking
cd insight-service && mvn test      # notification ownership
cd realtime-gateway && npm test     # JWT verification, presence, socket auth/rooms (real Socket.IO server)
cd ml-service && pytest             # health/readiness, model registry
cd frontend && npm test             # refresh-on-401 interceptor, error parsing, toasts
```

## Common errors

| Symptom | Cause / fix |
|---|---|
| `Could not resolve placeholder 'APP_ENCRYPTION_KEY'` or `'DB_PASSWORD'` | `.env` missing, or the working directory is not the module folder |
| `APP_ENCRYPTION_KEY must decode to exactly 32 bytes` | Regenerate with `openssl rand -base64 32` |
| `Access denied for user 'specmatch_core_app'` | Run `scripts/mysql/init.sql`; passwords must match `.env` |
| `Schema-validation: missing table [...]` | Flyway didn't run or the schema is from an older experiment: drop and recreate the database |
| `Schema-validation: wrong column type ... datetime` | Keep `hibernate.type.preferred_instant_jdbc_type: TIMESTAMP` in `application.yml` (already set) |
| `Cannot read key file ...private.pem` | `JWT_*_PATH` set but keys not generated, or the path resolves from the wrong working directory |
| Every insight call returns 401 after restarting core | core is using in-memory keys, so old tokens died with it. Sign in again or generate persistent keys |
| Chip stays **Offline** | Gateway not running, or it cannot reach `CORE_JWKS_URI` |
| Refresh cookie ignored by Postman/IntelliJ | Keep `REFRESH_COOKIE_SECURE=false` for local HTTP tools |
| `ModuleNotFoundError: No module named 'app'` | Run `uvicorn` / `pytest` from inside `ml-service/` |
| Angular CLI complains about the Node version | Install Node 22.22+ or 24.15+ |
| `Name for argument of type [...] not specified` (new controllers) | Name `@PathVariable`/`@RequestParam` explicitly |

## Data and licensing

Catalogue metadata (IS numbers, titles, classification, cross-references) comes from the Bureau of Indian Standards' public listings and is collected politely (throttled, cached, metadata only). Full standard texts are BIS publications: SpecMatch links to them and never redistributes them.
