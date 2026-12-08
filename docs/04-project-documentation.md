# 4. SpecMatch: complete project documentation

> One document for the whole project: what SpecMatch is, what is built today, how every part works, how to run and test it, and the exact checklist to finish it.
> Deeper background lives in the other docs: [01 Product](01-product-and-idea-selection.md) · [02 Architecture](02-architecture.md) · [03 Ten-day plan](03-ten-day-plan.md).

**Status legend:** ✅ built and running · 🟡 partly built · ⬜ not started

---

## Contents

1. [Product summary](#1-product-summary)
2. [Project status at a glance](#2-project-status-at-a-glance)
3. [System architecture](#3-system-architecture)
4. [Technology stack](#4-technology-stack)
5. [Repository layout](#5-repository-layout)
6. [Services in detail](#6-services-in-detail)
7. [Database](#7-database)
8. [Security model](#8-security-model)
9. [API reference](#9-api-reference)
10. [Real-time events](#10-real-time-events)
11. [Configuration and environment variables](#11-configuration-and-environment-variables)
12. [Running locally](#12-running-locally)
13. [Testing](#13-testing)
14. [Troubleshooting](#14-troubleshooting)
15. [Completion roadmap (Days 2–10)](#15-completion-roadmap-days-210)
16. [Production readiness checklist](#16-production-readiness-checklist)
17. [Known limitations](#17-known-limitations)
18. [Glossary](#18-glossary)

---

## 1. Product summary

**SpecMatch finds the Indian Standards (IS) that a procurement specification must meet.** A user pastes one specification or uploads a whole tender. SpecMatch returns ranked IS numbers with reasons, warns when a standard has been superseded, and lists related standards.

- **Origin:** Smart India Hackathon 2026, problem statement **SIH26108** (Ministry of Consumer Affairs, Food & Public Distribution).
- **Problem:** tender specifications often cite no standard, a withdrawn one or the wrong one. Finding the right IS among about 23,000 published standards is manual keyword searching.
- **Answer:** a trained ranking model picks the candidates. Claude explains them using catalogue facts only. Bulk jobs process whole tenders, and alerts fire when a standard you relied on changes.

| User | Job to be done |
|---|---|
| Procurement officer (buyer) | "Which IS numbers must my tender cite, and are they the latest versions?" |
| MSME vendor (seller) | "Which standards will my products be tested against for this 60-line tender?" |
| Quality consultant | "Which related standards (test methods, materials) does this product standard depend on?" |

| Role | Permissions |
|---|---|
| `ADMIN` | Manage members, analytics, AI budget and cost, audit trail, plus everything an analyst can do |
| `ANALYST` | Run analyses and bulk jobs, request AI explanations, give feedback |
| `VIEWER` | Read analyses, results and reports |

Every organization is a separate **tenant**: users only ever see their own organization's data.

---

## 2. Project status at a glance

| Area | Status | Notes |
|---|---|---|
| Auth: register, login, refresh, logout | ✅ | RS256 JWT, rotating refresh tokens with reuse detection |
| Roles and tenant isolation | ✅ | `ADMIN` / `ANALYST` / `VIEWER`, tenant from token claim |
| Team administration | ✅ | List, search, filter, sort, paginate, add member, enable/disable |
| Encryption at rest | ✅ | AES-256-GCM converter (phone numbers today) |
| Audit log | ✅ | Logins, failed logins, token reuse, member changes |
| Notifications API (insight-service) | ✅ | List, unread count, mark read, mark all read |
| Live presence (Socket.IO) | ✅ | "Team online", session expiry disconnect |
| ML service skeleton | 🟡 | Health, readiness, model registry; **no models or `/v1/recommend` yet** |
| Standards catalogue | ⬜ | Day 2 |
| Trained models + evaluation | ⬜ | Day 3 |
| Spec analysis end-to-end | ⬜ | Day 4 |
| Bulk tender jobs + service-to-service auth + outbox | ⬜ | Day 5 |
| Live job progress, export | ⬜ | Day 6 |
| Claude structuring + explanations | ⬜ | Day 7 |
| Revision alerts + analytics | ⬜ | Day 8 |
| Rate limits, Testcontainers, Docker Compose, CI | ⬜ | Day 9 |
| Feedback retraining, demo seed, polish | ⬜ | Day 10 |

**Day 1 of 10 is complete.** Section 15 lists everything left.

---

## 3. System architecture

```mermaid
flowchart LR
  SPA["Angular SPA :4200"] -->|"/api/** Bearer JWT"| CORE["core-service :8080"]
  SPA -->|"/api/v1/notifications, /jobs, /analytics"| INS["insight-service :8081"]
  SPA <-->|"WebSocket /socket.io"| GW["realtime-gateway :3000"]

  INS -->|"/internal/v1/analyses (service JWT)"| CORE
  CORE -->|"/internal/v1/events via outbox"| INS
  INS -->|"/internal/v1/events"| GW
  CORE -->|"/v1/recommend (service JWT)"| ML["ml-service :8000"]
  CORE -->|"HTTPS"| CLAUDE{{"Anthropic Claude API"}}

  CORE --> DBC[("MySQL specmatch_core")]
  INS --> DBI[("MySQL specmatch_insight")]
  ML --> ART[("Model artifacts")]

  INS -.->|JWKS| CORE
  GW -.->|JWKS| CORE
  ML -.->|JWKS| CORE
```

In local development, `ng serve` proxies `/api/v1/notifications` to 8081, other `/api` paths to 8080 and `/socket.io` to 3000 ([frontend/proxy.conf.json](../frontend/proxy.conf.json)). Nginx takes that role in production.

| Component | Port | Owns | Responsibility | Never does |
|---|---|---|---|---|
| **core-service** | 8080 | `specmatch_core` | Auth and token issuing (only holder of the private key), roles, tenants, catalogue, analyses, ML and Claude calls, outbox events | Long batch loops, notifications, sockets |
| **insight-service** | 8081 | `specmatch_insight` | Bulk jobs, notifications, revision alerts, analytics read model | Rank standards, read core's database |
| **ml-service** | 8000 | Model files on disk | Group classification, retrieval, learned re-ranking, model versioning | Know about tenants or users |
| **realtime-gateway** | 3000 | In-memory presence | Socket auth, rooms, presence, delivering pushed events | Business logic, database access |
| **frontend** | 4200 | Nothing | User interface; access token kept in memory only | Hold secrets, call ML or Claude directly |

**Design rules**
- Each service owns its database schema. No service reads another service's tables.
- Every service validates JWTs locally with core's public keys (JWKS), with no call to core per request.
- Single analyses are synchronous (about 1 s). Whole tenders are background jobs in insight-service.
- Claude never chooses standards. It only judges and explains the candidates the ranker supplied.

The full rationale, sequence diagrams and failure table are in [02-architecture.md](02-architecture.md).

---

## 4. Technology stack

| Layer | Technology | Version |
|---|---|---|
| Backend (×2) | Java, Spring Boot (Web, Security, OAuth2 Resource Server, Data JPA, Validation, Actuator), Flyway, springdoc | Java 21, Spring Boot 3.5.16 |
| Database | MySQL | 8.0+ |
| ML | Python, FastAPI, Pydantic, scikit-learn, pandas, NumPy, joblib | Python 3.12+, FastAPI 0.165, scikit-learn 1.9.1 |
| Real-time | Node.js, Express 5, Socket.IO, jose | Node 22.22+ / 24.15+, Socket.IO 4.8 |
| Frontend | Angular (standalone components, signals), TypeScript, socket.io-client | Angular 22, TypeScript 6.0 |
| AI | Anthropic Claude Messages API | Model set by `ANTHROPIC_MODEL` (Day 7) |
| Tests | JUnit 5, Mockito, pytest, node:test, Vitest | |
| Planned | Resilience4j, Bucket4j, Testcontainers, Chart.js (ng2-charts), Docker Compose, Nginx, GitHub Actions | Days 4–9 |

---

## 5. Repository layout

```
specmatch/
├── core-service/                         Spring Boot :8080
│   ├── .env / .env.example               local secrets (never commit .env)
│   └── src/main/java/com/specmatch/core/
│       ├── auth/                         AuthController, AuthService, RefreshTokenService, cookies, DTOs
│       ├── security/                     JwtKeyProvider, JwtTokenService, JwkSetController, crypto/ (AES-GCM)
│       ├── user/                         UserController, UserService, User entity, roles, status, mapper
│       ├── organization/                 Organization entity, SlugGenerator
│       ├── audit/                        AuditService, AuditLog, AuditAction
│       ├── config/                       SecurityConfig, CORS, OpenAPI, Clock
│       └── common/                       exceptions, ProblemDetail handler, paging
│   └── src/main/resources/
│       ├── application.yml
│       └── db/migration/V1__auth_users_audit.sql
├── insight-service/                      Spring Boot :8081
│   └── src/main/java/com/specmatch/insight/
│       ├── notification/                 NotificationController, Service, entity, types
│       ├── security/                     JwtDecoderConfig (JWKS), authorities converter
│       ├── config/ · common/
│   └── src/main/resources/db/migration/V1__notifications.sql
├── realtime-gateway/                     Node + Socket.IO :3000
│   ├── src/  index.js · server.js · auth.js · presence.js · rooms.js · config.js
│   └── test/ auth.test.js · gateway.test.js · presence.test.js
├── ml-service/                           FastAPI :8000
│   ├── app/  main.py · dependencies.py · core/ (config, logging) · ml/registry.py · routers/health.py · schemas/
│   ├── models/                           versioned model artifacts (empty until Day 3)
│   └── tests/ test_health.py · test_registry.py
├── frontend/                             Angular 22 :4200
│   └── src/app/
│       ├── core/        auth (service, guards, interceptor) · http (error interceptor, problem parsing)
│       │                notifications · realtime · models
│       ├── features/    auth (login, register) · dashboard · team
│       ├── layout/      shell · notification-bell
│       └── shared/      avatar · field-error · icon · modal · skeleton · toast
├── scripts/
│   ├── mysql/init.sql                    creates both schemas and their users
│   └── generate-jwt-keys.sh / .ps1       persistent RSA key pair for core
├── http/day1.http                        runnable API walkthrough
└── docs/                                 01–04 + screenshots
```

---

## 6. Services in detail

### 6.1 core-service ✅ (Day 1 scope)

| Package | Key classes | What it does |
|---|---|---|
| `auth` | `AuthController`, `AuthService`, `RefreshTokenService`, `RefreshTokenCookies` | Register org + admin, login (BCrypt, equal timing for unknown emails), refresh rotation, reuse detection, logout |
| `security` | `JwtKeyProvider`, `JwtTokenService`, `JwkSetController`, `JwtAuthoritiesConverter` | RSA key loading (PEM files or in-memory), RS256 signing, JWKS publishing, `role` claim → `ROLE_*` |
| `security.crypto` | `AesGcmCipher`, `EncryptedStringConverter` | AES-256-GCM column encryption, stored as `[version][12-byte IV][ciphertext+tag]` |
| `user` | `UserController`, `UserService`, `UserMapper` | Tenant-scoped member list, create, enable/disable (disabling revokes sessions), phone masking |
| `organization` | `Organization`, `SlugGenerator` | Tenants and unique slugs |
| `audit` | `AuditService`, `AuditAction` | Security audit trail |
| `common` | `GlobalExceptionHandler`, `PageResponse` | RFC 7807 `ProblemDetail` errors, paging |

**Audit actions recorded today:** `ORGANIZATION_REGISTERED`, `LOGIN` (success and failure), `REFRESH_TOKEN_REUSE_DETECTED`, `USER_CREATED`, `USER_STATUS_CHANGED`.

### 6.2 insight-service ✅ (Day 1 scope)

- Verifies user tokens with core's JWKS (`NimbusJwtDecoder.withJwkSetUri`); checks `iss` and `aud`.
- Notifications: each user sees only their own, inside their organization.
- Notification types prepared for later days: `BULK_JOB_COMPLETED`, `BULK_JOB_FAILED`, `STANDARD_REVISED`, `STANDARD_WITHDRAWN`, `AI_BUDGET_WARNING`.

### 6.3 realtime-gateway ✅ (presence)

- **Handshake:** the client sends `auth: { token }`. The gateway checks the RS256 signature via JWKS, `exp`, `iss`, `aud`, `typ = access`, and the `sub`, `org` and `role` claims. Otherwise it rejects with `connect_error` `INVALID_TOKEN`.
- **Rooms:** `org:{id}` and `user:{id}`.
- **Session expiry:** the socket is disconnected when the access token expires; the client refreshes and reconnects.
- **Health:** `GET /health`.

### 6.4 ml-service 🟡

- **Built:** `GET /health/live`, `GET /health/ready` (returns 503 until every model in `REQUIRED_MODELS` is loaded), and a model registry that loads `models/<name>/<version>/model.joblib` + `metadata.json`.
- **To build (Day 3):** `group_classifier`, `standard_ranker` (retrieval → learned re-ranker), `POST /v1/recommend`, service-JWT checks and an evaluation report.

### 6.5 frontend ✅ (Day 1 scope)

| Route | Guard | Screen |
|---|---|---|
| `/login` | guest only | Sign in |
| `/register` | guest only | Create workspace (organization + admin) |
| `/dashboard` | signed in | Session countdown, live status chip, team online |
| `/team` | `ADMIN` | Member table, add member dialog, enable/disable |

- **Core services:** `AuthService` (token in memory, session restore from the refresh cookie), `authInterceptor` (one shared refresh on 401, then replays the request), `errorInterceptor` (ProblemDetail → toast), `RealtimeService`, `NotificationService`.
- **Shared UI:** modal, toast, skeleton, avatar, icon, field error.
- Every feature is lazy-loaded.

---

## 7. Database

One MySQL server holds two schemas, one per service:

| Schema | Owner |
|---|---|
| `specmatch_core` | core-service |
| `specmatch_insight` | insight-service |

Flyway creates and upgrades the tables at startup. Hibernate runs with `ddl-auto: validate`, so it only checks that the entities match the schema.

### 7.1 Tables today ✅

| Schema | Table | Purpose | Notable columns / indexes |
|---|---|---|---|
| core | `organizations` | Tenants | `UK slug` |
| core | `users` | Members | `UK email`, `role` / `status` CHECKs, `phone_encrypted VARBINARY`, optimistic `version` |
| core | `refresh_tokens` | Sessions | `token_hash` (SHA-256, raw value never stored), `family_id` for reuse detection, `revoke_reason` |
| core | `audit_logs` | Security trail | No FKs on purpose (rows outlive their subjects); index on `(organization_id, created_at)` |
| insight | `notifications` | In-app alerts | IDs from core stored as plain columns (no cross-schema FKs); index on recipient + read state |
| both | `flyway_schema_history` | Migration history | |

### 7.2 Planned migrations ⬜

| Migration | Day | Contents |
|---|---|---|
| core `V2__catalogue.sql` | 2 | `standards` (`UK is_number`, `FULLTEXT(title, scope_text)`), `standard_references`, `catalogue_imports` |
| core `V3__analyses.sql` | 4 | `analyses` (encrypted input, `input_hash`), `recommendations`, `recommendation_feedback` |
| core `V4__outbox.sql` | 5 | `outbox_events` |
| core `V5__ai.sql` | 7 | `ai_cache`, `ai_usage` |
| insight `V2__jobs.sql` | 5 | `bulk_jobs`, `bulk_job_items`, `recommendation_facts`, `processed_events` |

The full ER diagram is in [02-architecture.md §2.4](02-architecture.md#24-database-design).

---

## 8. Security model

| Concern | How it is handled |
|---|---|
| Passwords | BCrypt; 12–128 characters; a dummy hash for unknown emails keeps response timing equal |
| Access token | RS256 JWT, 15 minutes, kept in JS memory (safe from CSRF) |
| Refresh token | Opaque, 7 days, `HttpOnly` + `SameSite=Strict` cookie `sm_refresh` on path `/api/v1/auth`; only its SHA-256 hash is stored |
| Rotation and theft detection | Each refresh rotates the token. Reusing a rotated token revokes its whole family and writes `REFRESH_TOKEN_REUSE_DETECTED` |
| Token validation everywhere | Signature via JWKS, `exp` / `nbf`, `iss = specmatch-core`, `aud = specmatch-api` |
| Why RS256 | Only core can sign; every other service can verify but cannot forge |
| Authorization | `/api/**` requires a role; admin endpoints use `@PreAuthorize("hasRole('ADMIN')")` |
| Tenant isolation | Every query filters by the `org` claim of the verified token, never by a value from the request |
| Data at rest | AES-256-GCM for sensitive columns (phone today, tender text from Day 4) |
| Errors | RFC 7807 `ProblemDetail`; no stack traces or internal messages returned |
| Secrets | `.env` per service (git-ignored); the Claude key will live only in core's environment |
| Planned | Service-to-service client-credentials tokens (Day 5), rate limits and security headers (Day 9), Claude output guardrails (Day 7) |

---

## 9. API reference

Interactive docs: core at http://localhost:8080/swagger-ui.html, insight at http://localhost:8081/swagger-ui.html, ML at http://localhost:8000/docs.

### 9.1 Endpoints that exist today ✅

| Service | Method | Path | Access | Purpose |
|---|---|---|---|---|
| core | POST | `/api/v1/auth/register` | public | Create organization + admin; returns access token + refresh cookie |
| core | POST | `/api/v1/auth/login` | public | Sign in |
| core | POST | `/api/v1/auth/refresh` | refresh cookie | Rotate refresh token, new access token |
| core | POST | `/api/v1/auth/logout` | refresh cookie | Revoke session, clear cookie |
| core | GET | `/.well-known/jwks.json` | public | Public signing keys |
| core | GET | `/api/v1/users/me` | any role | Current profile |
| core | GET | `/api/v1/users` | `ADMIN` | Members: search, role filter, sort, paging |
| core | POST | `/api/v1/users` | `ADMIN` | Add member (`fullName`, `email`, `role`, `password`, optional `phone`) |
| core | PATCH | `/api/v1/users/{userId}/status` | `ADMIN` | Enable / disable (disabling revokes sessions) |
| core | GET | `/actuator/health`, `/actuator/info` | public | Health and probes |
| insight | GET | `/api/v1/notifications` | any role | My notifications, paged |
| insight | GET | `/api/v1/notifications/unread-count` | any role | Badge count |
| insight | PATCH | `/api/v1/notifications/{notificationId}/read` | any role | Mark one as read |
| insight | POST | `/api/v1/notifications/read-all` | any role | Mark all as read |
| gateway | GET | `/health` | public | Liveness |
| ml | GET | `/health/live`, `/health/ready` | public | Liveness, model readiness |

**Request rules:** `register` needs `organizationName` (2–120), `fullName`, `email` and `password` (12–128). A `phone` must match `^\+?[0-9 ()-]{7,20}$`.

### 9.2 Endpoints to build ⬜

| Day | Service | Endpoint |
|---|---|---|
| 2 | core | `GET /api/v1/standards`, `GET /api/v1/standards/{id}`, admin catalogue import |
| 3 | ml | `POST /v1/recommend` |
| 4 | core | `POST /api/v1/analyses`, `GET /api/v1/analyses`, `GET /api/v1/analyses/{id}`, feedback endpoint |
| 5 | core | `POST /internal/v1/oauth/token`, `POST /internal/v1/analyses` |
| 5 | insight | `POST /api/v1/jobs` (CSV upload), `GET /api/v1/jobs`, `GET /api/v1/jobs/{id}`, `POST /internal/v1/events` |
| 6 | gateway | `POST /internal/v1/events` |
| 7 | core | `POST /api/v1/analyses/{id}/explanations` |
| 8 | insight | `GET /api/v1/analytics/...` |

---

## 10. Real-time events

| Event | Direction | Status | Payload / purpose |
|---|---|---|---|
| `session:ready` | server → client | ✅ | `{userId, organizationId, onlineUsers}` after a successful handshake |
| `presence:update` | server → org room | ✅ | `{onlineUsers}` when someone joins or leaves |
| `session:expired` | server → client | ✅ | Sent just before disconnect at token expiry |
| `job:progress` | insight → gateway → org | ⬜ Day 6 | `{jobId, processed, failed, total}` |
| `job:completed` | insight → gateway → org | ⬜ Day 6 | Final job state |
| `notification:new` | insight → gateway → user | ⬜ Day 6 | Live bell update |
| `catalogue:revised` | insight → gateway → org | ⬜ Day 8 | A standard your analyses used was revised or withdrawn |

**Rule:** real-time is a hint. After reconnecting, the client re-fetches state over REST, so a missed event never leaves stale data.

---

## 11. Configuration and environment variables

Each service reads `.env` from its own folder. The two Spring services also find their `.env` when started from the repository root, for example by an IDE run button. Real environment variables always override `.env`.

### core-service (`core-service/.env`)

| Variable | Required | Default | Purpose |
|---|---|---|---|
| `DB_URL` | no | `jdbc:mysql://localhost:3306/specmatch_core?...` | JDBC URL |
| `DB_USERNAME` | no | `specmatch_core_app` | Database user |
| `DB_PASSWORD` | **yes** | none | Database password |
| `APP_ENCRYPTION_KEY` | **yes** | none | Base64 of 32 random bytes (AES-256) |
| `JWT_PRIVATE_KEY_PATH` / `JWT_PUBLIC_KEY_PATH` | no | empty (in-memory keys) | Persistent RSA keys |
| `JWT_ALLOW_EPHEMERAL_KEYS` | no | `true` | Set `false` in production |
| `JWT_ISSUER` / `JWT_AUDIENCE` | no | `specmatch-core` / `specmatch-api` | Token claims |
| `JWT_ACCESS_TOKEN_TTL` / `JWT_REFRESH_TOKEN_TTL` | no | `15m` / `7d` | Lifetimes |
| `REFRESH_COOKIE_SECURE` | no | `true` | `false` only for local HTTP tools |
| `CORS_ALLOWED_ORIGINS` | no | `http://localhost:4200` | Comma-separated |
| `SWAGGER_ENABLED` | no | `true` | Turn off in production |
| `SERVER_PORT` | no | `8080` | |
| `ANTHROPIC_API_KEY`, `ANTHROPIC_MODEL` | Day 7 | none | Claude |
| `ML_SERVICE_URL` (suggested name) | Day 4 | `http://localhost:8000` | ML endpoint |

### insight-service (`insight-service/.env`)

| Variable | Required | Default |
|---|---|---|
| `DB_URL` | no | `jdbc:mysql://localhost:3306/specmatch_insight?...` |
| `DB_USERNAME` | no | `specmatch_insight_app` |
| `DB_PASSWORD` | **yes** | none |
| `CORE_JWKS_URI` | no | `http://localhost:8080/.well-known/jwks.json` |
| `JWT_ISSUER` / `JWT_AUDIENCE` | no | `specmatch-core` / `specmatch-api` |
| `CORS_ALLOWED_ORIGINS`, `SERVER_PORT`, `SWAGGER_ENABLED` | no | `http://localhost:4200`, `8081`, `true` |

### realtime-gateway (`realtime-gateway/.env`)

`PORT` (3000), `CORE_JWKS_URI`, `JWT_ISSUER`, `JWT_AUDIENCE`, `CORS_ALLOWED_ORIGINS`.

### ml-service (`ml-service/.env`)

`ENVIRONMENT` (`local`), `LOG_LEVEL` (`INFO`), `MODEL_DIR` (`models`), `REQUIRED_MODELS` (empty now; `group_classifier,standard_ranker` from Day 3).

> **Database login in local development.** The project's design gives each service its own MySQL user (`specmatch_core_app`, `specmatch_insight_app`), each limited to its own schema. A local setup may point both `.env` files at the MySQL `root` user for convenience. Before any shared or production deployment, switch back to one least-privilege user per service.

---

## 12. Running locally

### 12.1 Prerequisites

JDK 21+ · Maven 3.9+ · Node 22.22+ or 24.15+ · Python 3.12+ · MySQL 8.0+ · OpenSSL (optional).

On Windows, `mvn` may not be on `PATH`. In that case, use IntelliJ's bundled Maven, or a Maven that the wrapper has already downloaded to `%USERPROFILE%\.m2\wrapper\dists\apache-maven-3.9.x\...\bin\mvn.cmd`.

### 12.2 One-time setup

```bash
# 1. Databases and users (as MySQL root)
mysql -u root -p < scripts/mysql/init.sql
#    PowerShell: cmd /c '"C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" -u root -p < scripts\mysql\init.sql'

# 2. Environment files
cp core-service/.env.example core-service/.env
cp insight-service/.env.example insight-service/.env
cp realtime-gateway/.env.example realtime-gateway/.env
cp ml-service/.env.example ml-service/.env

# 3. Encryption key → APP_ENCRYPTION_KEY in core-service/.env
openssl rand -base64 32

# 4. Optional: persistent JWT keys (tokens survive core restarts)
./scripts/generate-jwt-keys.sh        # or: pwsh ./scripts/generate-jwt-keys.ps1
#    then uncomment JWT_PRIVATE_KEY_PATH / JWT_PUBLIC_KEY_PATH in core-service/.env
```

The passwords in `scripts/mysql/init.sql` must match `DB_PASSWORD` in each `.env`. The script will not change an existing user's password; for that, use `ALTER USER '<user>'@'%' IDENTIFIED BY '<password>';`.

### 12.3 Start the services (one terminal each, core first)

```bash
cd core-service     && mvn spring-boot:run                     # :8080, Flyway runs here
cd insight-service  && mvn spring-boot:run                     # :8081
cd realtime-gateway && npm install && npm start                # :3000 (npm run dev to auto-restart)
cd ml-service       && python -m venv .venv && .venv\Scripts\activate \
                    && pip install -r requirements-dev.txt \
                    && uvicorn app.main:app --reload --port 8000   # :8000 (macOS/Linux: source .venv/bin/activate)
cd frontend         && npm install && npm start                # :4200
```

### 12.4 Check that everything is up

| Check | Expected |
|---|---|
| `curl http://localhost:8080/actuator/health` | `{"status":"UP"}` |
| `curl http://localhost:8081/actuator/health` | `{"status":"UP"}` |
| `curl http://localhost:3000/health` | OK |
| `curl http://localhost:8000/health/ready` | `UP` (no models required yet) |
| http://localhost:4200 → *Create a workspace* | Dashboard; chip turns **Live** |

The end-to-end Day 1 walkthrough (presence, member disable, refresh-token reuse) is in the [README](../README.md#verify-day-1). Single requests can be run from [http/day1.http](../http/day1.http).

---

## 13. Testing

| Service | Command | Covers today |
|---|---|---|
| core-service | `mvn test` | JWT issue/verify, refresh rotation and reuse, login rules, AES-GCM, slugs, phone masking |
| insight-service | `mvn test` | Notification ownership |
| realtime-gateway | `npm test` | JWT verification, presence, socket auth and rooms (real Socket.IO server) |
| ml-service | `pytest` (inside `ml-service/`) | Health/readiness, model registry |
| frontend | `npm test` | Refresh-on-401 interceptor, ProblemDetail parsing, toasts |

**Tests to add while finishing the project**

| Required test | Day |
|---|---|
| Catalogue importer idempotency, supersession chain, HTML parser fixtures | 2 |
| ML endpoint validation (422), missing token (401), quality gate vs baseline | 3 |
| `MlClient` success / timeout / 500 → fallback; tenant isolation (other org → 404); `VIEWER` cannot create (403) | 4 |
| Wrong audience → 401; user token on `/internal` → 403; job resumes after restart; duplicate event → one row | 5 |
| Gateway emit integration test; Angular progress signal; reconnect re-fetch | 6 |
| Claude: timeout, 429 then success, invented IS number rejected, cache hit = zero calls, usage recorded | 7 |
| Revision diff detection; one alert per org; analytics queries | 8 |
| Testcontainers MySQL: Flyway, FULLTEXT, auth flow, analysis flow; Docker Compose startup | 9 |

---

## 14. Troubleshooting

| Symptom | Cause / fix |
|---|---|
| `Access denied for user 'specmatch_core_app'` | User missing or password mismatch: run `init.sql`, or `ALTER USER` to match `.env`. If you configured `root`, the service did not find its `.env` (check the working directory) |
| `Could not resolve placeholder 'DB_PASSWORD'` / `'APP_ENCRYPTION_KEY'` | `.env` missing, or started from a folder other than the module folder or repository root |
| `APP_ENCRYPTION_KEY must decode to exactly 32 bytes` | Regenerate with `openssl rand -base64 32` |
| `Port 8080 was already in use` | Another copy is running: `netstat -ano \| findstr :8080`, then `taskkill /PID <pid> /T /F` |
| `mvn: command not found` | Use IntelliJ's Maven or the cached one in `~/.m2/wrapper/dists` (§12.1) |
| `Schema-validation: missing table` | Flyway did not run, or the schema is from an older experiment: drop and recreate the database |
| Every insight call returns 401 after restarting core | In-memory keys changed. Sign in again, or generate persistent keys |
| Chip stays **Offline** | Gateway not running, or it cannot reach `CORE_JWKS_URI` |
| Refresh cookie ignored in Postman / IntelliJ HTTP client | Set `REFRESH_COOKIE_SECURE=false` locally |
| `ModuleNotFoundError: No module named 'app'` | Run `uvicorn` / `pytest` from inside `ml-service/` |
| Angular CLI rejects the Node version | Install Node 22.22+ or 24.15+ |
| `Name for argument of type [...] not specified` | Name `@PathVariable` / `@RequestParam` explicitly |

---

## 15. Completion roadmap (Days 2–10)

Tick items as you go. **P0** must ship, **P1** only if the day's P0 is done, **P2** only with spare time. Each day ends with something that runs end-to-end and is committed. Detailed reasoning per day is in [03-ten-day-plan.md](03-ten-day-plan.md).

### Day 2: Standards catalogue ⬜
- [ ] Check BIS `robots.txt` / terms; write `ml-service/training/collect_bis.py` (≤1 request/s, cache raw HTML in git-ignored `data/raw/`)
- [ ] Produce `data/catalogue.csv` (≥1,500 standards from 6–8 procurement-heavy groups) and `data/references.csv`
- [ ] Hand-transcribe compendium mappings into `data/ground_truth.csv` (`item_text, is_number, sector`)
- [ ] core `V2__catalogue.sql` (`standards`, `standard_references`, `catalogue_imports`, FULLTEXT index)
- [ ] core `catalogue` package: entities, idempotent `CatalogueImportService` (upsert by IS number, resolve `superseded_by`)
- [ ] `GET /api/v1/standards` (search, group/status filters, paging) and `GET /api/v1/standards/{id}` (references both ways, supersession chain)
- [ ] Angular `features/catalogue`: search table, filters, detail drawer, BIS link
- [ ] Tests: import twice → no duplicates; chain resolution; parser fixtures
- **Done when:** the catalogue page searches ≥1,500 real standards and a detail view shows related standards and the latest version.

### Day 3: ML service ⬜
- [ ] `training/build_dataset.py`: titles → group labels; compendium → positives; template paraphrases; hard negatives
- [ ] `training/train_group_classifier.py`: TF-IDF (word 1–2 + char 3–5) → LogisticRegression
- [ ] `training/train_ranker.py`: TF-IDF + BM25 retrieval (top 50) → HistGradientBoosting re-ranker
- [ ] `training/evaluate.py` → `reports/eval.md`: Recall@5, MRR@10, nDCG@10 on a **held-out compendium sector**, baseline vs re-ranker
- [ ] Save artifacts to `models/<name>/<version>/` with `metadata.json`; set `REQUIRED_MODELS=group_classifier,standard_ranker`
- [ ] `routers/recommend.py`, `schemas/recommend.py` (text 10–5000, topK 1–20), `services/recommender.py`, `security.py` (PyJWT + JWKS)
- [ ] Tests: valid request, 422 cases, 401 without token, quality gate (fails if Recall@5 < baseline)
- **Done when:** "LED luminaire for street lighting, IP65" returns sensible IS numbers and the re-ranker beats TF-IDF on held-out data.

### Day 4: Analysis end-to-end ⬜
- [ ] core `V3__analyses.sql`
- [ ] `MlClient` (RestClient, 1 s connect / 2 s read, Resilience4j retry + circuit breaker), FULLTEXT fallback with `ml_status = FALLBACK`
- [ ] `AnalysisService`: validate candidates against `standards`, drop unknown ones, substitute the latest version, add related standards, persist encrypted input
- [ ] `POST/GET /api/v1/analyses`, detail, feedback (relevant / not relevant); `VIEWER` read-only
- [ ] Add the `/internal/**` rule to `SecurityConfig` (marked as a Day 4 TODO in the code)
- [ ] Angular `features/analyze`: input with samples, result cards (rank, score bar, group chip, "superseded → use IS x" badge, related), feedback, history
- [ ] Tests: `MockRestServiceServer` success / timeout / 500; tenant isolation; 403 for `VIEWER`
- **Done when:** a spec returns results in about 1 s, and with ml-service stopped results still appear labelled as keyword fallback.

### Day 5: Bulk jobs and service-to-service ⬜
- [ ] Client-credentials tokens: `POST /internal/v1/oauth/token` (BCrypt-hashed secret, 5-minute token, `scope=internal`)
- [ ] core `POST /internal/v1/analyses`; core `V4__outbox.sql` + relay (every 2 s, backoff)
- [ ] insight `V2__jobs.sql`; `POST /api/v1/jobs` (CSV ≤500 lines); worker (`FOR UPDATE SKIP LOCKED`, 4 in parallel, 3 attempts with backoff)
- [ ] insight consumes `ANALYSIS_CREATED` → `recommendation_facts` (deduplicated via `processed_events`); notifications on job done / failed
- [ ] Tests: wrong audience, user token on `/internal`, service token on `/api`, resume after restart, duplicate event
- **Done when:** a 50-line CSV completes; killing core mid-job pauses it and it finishes after restart; a notification appears.

### Day 6: Real-time ⬜
- [ ] Gateway `POST /internal/v1/events` (service JWT) → `job:progress`, `job:completed`, `notification:new`
- [ ] Jobs page with live progress bars; live bell; CSV / Excel-friendly results export
- [ ] Tests: gateway emit (node:test + socket.io-client), Angular progress signal, reconnect re-fetch
- **Done when:** two browsers watch one tender progress line by line, and stopping the gateway shows "Offline" and recovers.

### Day 7: Claude ⬜
- [ ] core `V5__ai.sql`; `ai` package: `ClaudeClient` (key from `ANTHROPIC_API_KEY`, model from `ANTHROPIC_MODEL`, 20 s timeout, 2 retries)
- [ ] `SpecStructurer` (forced tool call → structured spec; used for query expansion behind an "AI assist" toggle)
- [ ] `RecommendationExplainer` (top-5 candidates with catalogue facts → `applies: YES/PARTIAL/NO` + reason)
- [ ] Guardrails: reject any IS number not in the candidate set; spec text kept in delimited content; schema validation
- [ ] `ai_cache` (SHA-256 key), `ai_usage` (tokens, latency, cost), monthly org budget → 429 `AI_BUDGET_EXCEEDED`; Bucket4j per-user limit
- [ ] Angular: "Explain" button, verdict chips, structured-spec preview
- [ ] Tests: success, timeout, 429 then success, invented IS rejected, cache hit, usage row
- **Done when:** explanations cite only supplied standards, a repeat request is served from cache, and a bad key shows a clear message while ranking still works.

### Day 8: Revision alerts and analytics ⬜
- [ ] Catalogue re-import diff → `STANDARD_REVISED` / `STANDARD_WITHDRAWN` outbox events
- [ ] insight finds affected orgs (last 12 months of `recommendation_facts`) → one notification each + `catalogue:revised`
- [ ] Analytics: analyses per day, top standards, feedback acceptance rate, fallback rate, AI tokens and cost
- [ ] Angular analytics page (Chart.js via ng2-charts); dashboard tiles switch to analysis KPIs
- [ ] Tests: diff detection, one alert per org, analytics queries
- **Done when:** changing one standard's status and re-importing sends exactly one live alert to the affected org, and the charts show real data.

### Day 9: Hardening, integration tests, containers ⬜
- [ ] Rate limits on login / register / refresh (per IP); security headers; expired refresh-token cleanup job
- [ ] Testcontainers MySQL tests (Flyway, FULLTEXT, auth flow, analysis flow with mocked ML)
- [ ] One Dockerfile per service (multi-stage); `docker-compose.yml` with Nginx, health-checked startup order, named volumes for MySQL and models, `init.sql` mounted
- [ ] P1: `X-Request-Id` correlation id across all services with JSON logs; audit-log viewer; GitHub Actions running all five test suites
- **Done when:** a fresh machine with Docker runs the whole app with one command and CI is green.

### Day 10: Retrain, polish, ship ⬜
- [ ] `training/retrain_with_feedback.py`: export feedback → retrain → compare on the same held-out set → promote via `ACTIVE` only if better
- [ ] Demo seed: org, analysts, about 30 analyses, one bulk job
- [ ] UX pass: empty and error states, keyboard access, mobile layout
- [ ] README: screenshots / GIF, evaluation table; `docs/interview-guide.md`; known limitations
- **Done when:** a 3-minute demo runs cleanly twice and the evaluation table is in the README.

### If time runs short
Cut in this order: P2 items → analytics beyond 3 charts → Day 9 P1 items → spec structuring (keep explanations).
**Never cut:** the held-out evaluation, tenant isolation tests, the ML fallback, the IS-number guardrail.

---

## 16. Production readiness checklist

- [ ] One least-privilege MySQL user per service (no `root`); separate migration (DDL) and runtime (DML) users
- [ ] Persistent RSA keys mounted read-only into core; `JWT_ALLOW_EPHEMERAL_KEYS=false`; key rotation plan
- [ ] `REFRESH_COOKIE_SECURE=true`, HTTPS everywhere, HSTS
- [ ] `SWAGGER_ENABLED=false` (or protected)
- [ ] Secrets in a vault / KMS, not `.env`; encryption-key rotation (envelope encryption)
- [ ] CORS limited to the real frontend origin
- [ ] Rate limits on auth and AI endpoints
- [ ] Backups for both schemas and the model volume; tested restore
- [ ] Health checks wired to the orchestrator (`/actuator/health/readiness`, `/health/ready`, `/health`)
- [ ] Structured logs with correlation id; alerting on error rate, ML fallback rate and AI spend
- [ ] Multiple gateway instances need the Socket.IO Redis adapter

---

## 17. Known limitations

- Day 1 only: no catalogue, models, analyses, jobs or AI features yet.
- Without persistent JWT keys, every core restart signs everyone out of insight and the gateway.
- Only one gateway instance is supported (presence is in memory).
- The catalogue covers a subset of BIS groups (MVP scope), metadata only. Full standard texts are BIS publications and are linked, never redistributed.
- No Docker Compose or CI yet (Day 9).

---

## 18. Glossary

| Term | Meaning |
|---|---|
| **IS** | Indian Standard, published by the Bureau of Indian Standards (BIS) |
| **Superseded** | Replaced by a newer standard; SpecMatch suggests the latest version |
| **Compendium** | BIS documents that map procurement items to IS numbers; used as honest test data |
| **Tenant** | One organization; all its data is isolated from others |
| **JWKS** | JSON Web Key Set: core's public keys that other services use to verify tokens |
| **Refresh-token family** | All rotations of one login; reuse of an old member revokes the family |
| **Outbox** | Events written in the same database transaction as the change, then relayed reliably |
| **Recall@5 / MRR@10 / nDCG@10** | Ranking metrics: whether the right standard appears in the top 5, how high it ranks, and overall ranking quality |
| **Fallback** | MySQL FULLTEXT keyword search used when ml-service is unavailable |
| **Grounded explanation** | A Claude explanation limited to catalogue facts SpecMatch supplied |
