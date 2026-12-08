# 2. Architecture

> Status legend: **[Day 1 ✅]** is in the starter and runs today. **[Day N]** is designed here and built on that day of the plan.

## 2.1 Overview

**SpecMatch** takes free-text procurement specifications (a single item or a whole tender) and returns the Indian Standards (IS) that apply. Results are ranked by a trained model, explained by Claude using only catalogue facts, upgraded to the latest version when a standard has been superseded, and linked to related standards. A supporting service runs bulk tender jobs, notifies teams when a standard they rely on changes, and computes analytics.

**Problem statement.** Specifications in tenders frequently cite no standard, a withdrawn standard, or the wrong one, because finding the applicable IS among tens of thousands means manual searching by keyword. Vendors face the mirror problem when bidding. SpecMatch turns "which standards apply?" into a ranked, explained, auditable answer in seconds.

| Role | Can do |
|---|---|
| ADMIN | Manage members, see analytics and AI cost, audit trail |
| ANALYST | Run analyses and bulk jobs, request AI explanations, give feedback |
| VIEWER | Read analyses, results and reports |

## 2.2 System architecture

```mermaid
flowchart LR
  subgraph Client
    SPA["Angular SPA"]
  end

  SPA -->|"HTTPS /api/** (Bearer JWT)"| RP["Reverse proxy<br/>(ng serve proxy in dev, Nginx later)"]
  SPA <-->|"WebSocket /socket.io (JWT in handshake)"| RP

  RP -->|"/api/**"| CORE["core-service<br/>Spring Boot :8080"]
  RP -->|"/api/v1/notifications, /jobs, /analytics"| INS["insight-service<br/>Spring Boot :8081"]
  RP -->|"/socket.io"| GW["realtime-gateway<br/>Node + Socket.IO :3000"]

  INS -->|"POST /internal/v1/analyses (service JWT)"| CORE
  CORE -->|"POST /internal/v1/events (service JWT, via outbox)"| INS
  INS -->|"POST /internal/v1/events (service JWT)"| GW
  CORE -->|"POST /v1/recommend (service JWT)"| ML["ml-service<br/>FastAPI :8000"]
  CORE -->|"HTTPS, x-api-key from env"| CLAUDE{{"Anthropic Claude API"}}

  CORE --> DBC[("MySQL schema<br/>specmatch_core")]
  INS --> DBI[("MySQL schema<br/>specmatch_insight")]
  ML --> ART[("Model artifacts<br/>index + re-ranker")]

  INS -.->|"JWKS"| CORE
  GW -.->|"JWKS"| CORE
  ML -.->|"JWKS"| CORE
```

## 2.3 Responsibilities and data ownership

| Component | Owns (writes) | Responsibilities | Never does |
|---|---|---|---|
| **core-service** | `specmatch_core`: organizations, users, refresh_tokens, audit_logs, **standards, standard_references, catalogue_imports, analyses, recommendations, recommendation_feedback**, outbox_events, ai_cache, ai_usage | Auth and token issuing (only holder of the private key), RBAC, tenant isolation, **source of truth for the catalogue**, runs an analysis (ML call → catalogue enrichment → persistence), calls Claude, emits events | Long-running batch loops, notifications, sockets |
| **insight-service** (supporting app) | `specmatch_insight`: notifications, **bulk_jobs, bulk_job_items, recommendation_facts**, processed_events | Runs bulk tender jobs (resumable, rate-limited) by calling core per line item; reacts to events (job done, standard revised) with notifications; analytics read model; pushes real-time events | Rank standards itself, read core's DB, change catalogue data |
| **ml-service** | Model artifacts on disk (search index + models, versioned) | Group classification, candidate retrieval, learned re-ranking, model versioning, readiness | Know about tenants or users; persist anything per request |
| **realtime-gateway** | In-memory presence only | Socket auth, rooms, presence, delivering events pushed by insight | Business logic, database access |
| **Angular SPA** | Nothing | UI; access token in memory only | Hold secrets or call ML/Claude directly |

**Why a second Spring Boot app.** An analysis takes about 1 s, so a single spec is answered synchronously by core. A 60-line tender takes minutes, has to survive restarts, must respect ML and Claude rate limits, and reports progress line by line. That is a job system, not a request. insight-service owns it, and it reaches core only through core's API, which also demonstrates authenticated service-to-service calls. The same service reacts to catalogue changes and feeds analytics, so core stays focused on fast, correct answers.

**Why the catalogue lives in core while ml-service holds an index of it.** The catalogue (the `standards` table) is business data with a single owner: core. ml-service holds a *derived* search index built from a catalogue export at training time, keyed by IS number. Every candidate the model returns is re-validated against core's table, which handles withdrawn or superseded standards and ignores unknown numbers. Rebuilding the index after a catalogue import is a versioned, testable step.

## 2.4 Database design

```mermaid
erDiagram
  ORGANIZATIONS ||--o{ USERS : "has members"
  USERS ||--o{ REFRESH_TOKENS : "has sessions"
  STANDARDS |o--o{ STANDARDS : "superseded by"
  STANDARDS ||--o{ STANDARD_REFERENCES : "refers to"
  ORGANIZATIONS ||--o{ ANALYSES : "owns"
  USERS ||--o{ ANALYSES : "creates"
  ANALYSES ||--o{ RECOMMENDATIONS : "produces"
  STANDARDS ||--o{ RECOMMENDATIONS : "is recommended in"
  RECOMMENDATIONS ||--o{ RECOMMENDATION_FEEDBACK : "receives"
  USERS ||--o{ RECOMMENDATION_FEEDBACK : "gives"

  STANDARDS {
    bigint id PK
    varchar is_number UK "e.g. IS 3705 : 2024"
    varchar title
    varchar group_name
    varchar sub_group
    varchar aspect "Specification, Method of test"
    varchar status "ACTIVE SUPERSEDED WITHDRAWN"
    bigint superseded_by_id FK "self reference"
    int amendment_count
    text scope_text "optional"
  }
  STANDARD_REFERENCES {
    bigint standard_id PK
    bigint referenced_standard_id PK
  }
  ANALYSES {
    bigint id PK
    bigint organization_id FK
    bigint created_by FK
    varchar source "SINGLE BULK"
    varbinary input_text_encrypted "AES-256-GCM"
    varchar input_hash "cache and dedupe"
    json structured_spec "from Claude"
    varchar predicted_group
    varchar model_version
    varchar ml_status "OK FALLBACK"
  }
  RECOMMENDATIONS {
    bigint id PK
    bigint analysis_id FK
    bigint standard_id FK
    int rank_position
    decimal score
    boolean latest_substitute
    text explanation
    varchar explanation_status
  }
  RECOMMENDATION_FEEDBACK {
    bigint id PK
    bigint recommendation_id FK
    bigint user_id FK
    varchar verdict "RELEVANT NOT_RELEVANT"
  }
```

| Migration | Day | Contents |
|---|---|---|
| core `V1__auth_users_audit.sql` | 1 ✅ | organizations, users, refresh_tokens, audit_logs |
| core `V2__catalogue.sql` | 2 | standards (`UK is_number`, index `group_name`, `FULLTEXT(title, scope_text)` for fallback search), standard_references (PK pair + reverse index), catalogue_imports |
| core `V3__analyses.sql` | 4 | analyses (index `(organization_id, created_at)`), recommendations (`UK(analysis_id, standard_id)`), recommendation_feedback (`UK(recommendation_id, user_id)`) |
| core `V4__outbox.sql` | 5 | outbox_events (`UK event_id`, index `(status, next_attempt_at)`) |
| core `V5__ai.sql` | 7 | ai_cache (`UK cache_key`), ai_usage |
| insight `V1__notifications.sql` | 1 ✅ | notifications (generic `subject_type` / `subject_id`) |
| insight `V2__jobs.sql` | 5 | bulk_jobs, bulk_job_items (`UK(job_id, line_no)`, index `(status, next_attempt_at)`), recommendation_facts, processed_events |

**Encryption choice.** Draft tender text is confidential before publication, so `analyses.input_text_encrypted` uses the AES-256-GCM converter already in the starter (it encrypts member phone numbers today). Search never needs that column; `input_hash` (SHA-256) supports caching and duplicate detection without exposing the text. insight stores bulk line text only until the item is processed, then clears it.

## 2.5 Authentication and JWT validation [Day 1 ✅]

```mermaid
sequenceDiagram
  autonumber
  participant B as Angular
  participant C as core-service
  participant DB as MySQL (core)
  B->>C: POST /api/v1/auth/login {email, password}
  C->>DB: find user by email
  C->>C: BCrypt verify (dummy hash if email unknown, so timing is equal)
  C->>DB: insert refresh_tokens(hash, family, expiry)
  C-->>B: 200 {accessToken (RS256, 15 min), user} + Set-Cookie sm_refresh (HttpOnly, SameSite=Strict, Path=/api/v1/auth)
  B->>C: GET /api/v1/users/me (Authorization: Bearer ...)
  C->>C: verify signature, exp, iss, aud, then map role claim to ROLE_*
  C-->>B: 200 profile
  Note over B,C: 15 minutes later the access token expires
  B->>C: GET /api/v1/users (expired token)
  C-->>B: 401 INVALID_TOKEN
  B->>C: POST /api/v1/auth/refresh (cookie sent automatically)
  C->>DB: SELECT ... FOR UPDATE by token hash
  C->>DB: revoke old token (ROTATED), insert new one in same family
  C-->>B: 200 new accessToken + rotated cookie
  B->>C: retry original request with new token
  Note over B,C: Presenting a ROTATED token again revokes the whole family (theft signal)
```

Every service validates tokens locally, with no call to core per request:
1. Read `kid` from the header.
2. Find that public key: core holds it in memory; insight (`NimbusJwtDecoder.withJwkSetUri`), the gateway (`jose.createRemoteJWKSet`) and ml-service (`PyJWKClient`, Day 3) fetch `/.well-known/jwks.json` once and re-fetch only for an unknown `kid`.
3. Verify the RS256 signature.
4. Check `exp`/`nbf`.
5. Check `iss = specmatch-core` and the expected `aud`.

Claims then become identity: `sub` = user, `org` = tenant, `role` = `ROLE_*`. **Tenant rule:** every query filters by `org` from the verified token, never by a value from the request.

**RS256, not HS256:** only core can sign; every other service can verify but cannot forge.

**Cookie vs memory:** the access token lives in JS memory (immune to CSRF); the refresh token is HttpOnly (immune to XSS reads), SameSite=Strict and scoped to `/api/v1/auth`.

## 2.6 Spec analysis flow [Day 4, ML from Day 3, AI from Day 7]

```mermaid
sequenceDiagram
  autonumber
  participant B as Angular (analyst)
  participant C as core-service
  participant M as ml-service
  participant DB as core DB
  B->>C: POST /api/v1/analyses {text, aiAssist}
  opt aiAssist and structured spec not cached
    C->>C: Claude structures text (product, materials, requirements, keywords)
  end
  C->>M: POST /v1/recommend {text, keywords, topK: 10} (timeout 2s, 1 retry, circuit breaker)
  alt ML healthy
    M-->>C: predictedGroups + candidates [{isNumber, score}] + modelVersion
  else timeout, 5xx or breaker open
    C->>DB: FULLTEXT search on title and scope (keyword fallback)
    Note over C: ml_status = FALLBACK, shown to the user
  end
  C->>DB: load standards by IS number, drop unknown ones
  C->>C: superseded? add the latest version and flag it
  C->>DB: load related standards (references, both directions)
  C->>DB: save analysis (encrypted input) + recommendations
  C-->>B: 201 {groups, recommendations[], related[], mlStatus}
  B->>C: POST /api/v1/analyses/{id}/explanations (on demand)
  C-->>B: grounded reasons per standard (section 2.8)
```

## 2.7 Machine learning [Day 3]

Two models, both trained offline with scikit-learn and served by FastAPI:

| Model | Task | How | Training data | Metrics |
|---|---|---|---|---|
| `group_classifier` | Predict the BIS product group of a spec (e.g. Electrotechnical, Furniture) | TF-IDF (word 1–2-grams + char 3–5-grams) → LogisticRegression; top-3 groups with probabilities | Standard titles labeled with their BIS group (thousands of free labels from the catalogue itself) | Macro-F1, top-3 accuracy |
| `standard_ranker` | Rank candidate standards for a spec | **Stage 1, retrieval:** TF-IDF cosine + BM25 over title + group path + aspect + scope → top 50. **Stage 2, re-ranking:** a learned scorer (HistGradientBoosting) over features: TF-IDF cosine, BM25, title-only similarity, char-n-gram similarity, predicted-group match probability, aspect = Specification, status active, log(times referenced), term overlap | Positives: compendium item → IS pairs and template/LLM-paraphrased queries per standard. Negatives: hard negatives from stage 1. Later: analyst feedback | **Recall@5, MRR@10, nDCG@10 on a held-out compendium sector**, compared with the TF-IDF-only baseline |

- **Why ML rather than asking an LLM:** the catalogue has tens of thousands of entries; an LLM cannot hold them in context and will happily invent IS numbers. Retrieval + ranking is cheap (milliseconds, no per-call cost), deterministic and evaluable. Claude is used where language helps (2.8).
- **Honest evaluation:** test items come from a compendium sector never used in training. The README reports baseline vs re-ranker numbers.
- **Artifacts:** `models/<name>/<version>/model.joblib` + `metadata.json` (catalogue snapshot hash, data hash, metrics, features). The registry **[Day 1 ✅]** loads them; `ACTIVE` pins the served version; every recommendation stores `model_version`.
- **API:** `POST /v1/recommend` with Pydantic validation (text 10–5000 chars, topK 1–20), 422 on bad input, service JWT required, camelCase JSON.
- **Spring → FastAPI:** `RestClient` (connect 1 s / read 2 s), Resilience4j retry + circuit breaker, DTOs mirroring the Pydantic schemas, FULLTEXT fallback when unavailable.

## 2.8 Claude integration [Day 7]

| Feature | Input | Output (forced tool call, JSON schema) | Why Claude |
|---|---|---|---|
| Spec structuring | Raw tender line or paragraph | `{productName, productCategory, materials[], keyRequirements[], testMethods[], searchKeywords[], isNumbersMentioned[]}` | Tender text is messy, abbreviated and mixed; structure improves retrieval (query expansion) |
| Grounded explanations | Spec + top-5 candidates **with their catalogue facts** (number, title, group, aspect, scope excerpt, status) | `{items: [{isNumber, applies: YES/PARTIAL/NO, reason, matchedRequirements[]}], noApplicableStandard}` | Writing a short, specific justification an officer can paste into a file note |

**Guardrails**
- Claude never chooses standards. It only judges and explains candidates the ranker supplied.
- Any IS number in the output that was not in the input is rejected, and the call is treated as failed.
- Spec text is untrusted (it may contain prompt injection): instructions live in the system prompt, the spec goes in delimited content, and the output must validate against the schema.
- `applies = NO` demotes a result in the UI. The model's opinion is advisory; analyst feedback is the label.

**Cost and resilience**
- Results are cached in `ai_cache` (SHA-256 of feature + prompt version + model + input).
- Every call is recorded in `ai_usage` (input/output tokens, latency, outcome, estimated cost from configured per-million-token prices).
- Each organization has a monthly token budget; exceeding it returns 429 `AI_BUDGET_EXCEEDED`.
- Timeout is 20 s, with up to 2 retries with backoff on 429/5xx/overloaded.
- Explanations are on demand, so the fast path (ML only) never waits for an LLM.
- The model is configurable via `ANTHROPIC_MODEL`; start with the smallest current model.
- `ANTHROPIC_API_KEY` exists only in core's environment.

## 2.9 Bulk tender jobs and service-to-service calls [Day 5]

**Service authentication: client-credentials tokens issued by core.**
- insight calls `POST /internal/v1/oauth/token` with `client_id` + `client_secret` from env; core stores the secret BCrypt-hashed. Core returns a 5-minute RS256 token: `typ=service`, `scope=internal`, `aud=core-service`.
- Core mints tokens for its own outbound calls directly.
- Receivers require their own `aud` and `SCOPE_internal`. User tokens never pass `/internal/**`, and service tokens never pass `/api/**`.
- Alternatives considered: static API keys (no expiry or audience), mTLS (heavy without a mesh), Keycloak (the production answer, one more moving part).

```mermaid
sequenceDiagram
  autonumber
  participant B as Angular
  participant I as insight-service
  participant DBi as insight DB
  participant C as core-service
  participant G as realtime-gateway
  B->>I: POST /api/v1/jobs (CSV of line items)
  I->>DBi: insert bulk_job (QUEUED) + items (PENDING)
  I-->>B: 202 {jobId}
  loop worker, up to 4 items in parallel
    I->>DBi: claim items (SELECT ... FOR UPDATE SKIP LOCKED)
    I->>C: POST /internal/v1/analyses {orgId, userId, text, jobId, lineNo} (service JWT)
    alt success
      C-->>I: {analysisId, top standards}
      I->>DBi: item DONE, clear line text, update counters
    else core or ML failing
      I->>DBi: attempts + 1, next_attempt_at with backoff (FAILED after 3)
    end
    I->>G: POST /internal/v1/events job:progress (service JWT)
    G-->>B: job:progress {processed, failed, total}
  end
  I->>DBi: job COMPLETED + notification
  I->>G: job:completed + notification:new
```

**Events from core (outbox).** When core saves an analysis or imports catalogue changes, it writes an `outbox_events` row in the same transaction. A relay (every 2 s, exponential backoff) posts the events to insight, which ignores duplicates via `processed_events`. insight uses them for `recommendation_facts` (analytics) and revision alerts. If insight is down, nothing is lost; the relay catches up.

## 2.10 Real-time [Day 1 ✅ presence, Day 6 events]

- **Handshake:** `auth: { token }`; the gateway verifies the JWT via JWKS, or rejects with `connect_error {code}`.
- **Rooms:** `org:{id}` (presence, catalogue alerts, team-visible job progress) and `user:{id}` (personal notifications).
- **Events:** `presence:update`, `job:progress`, `job:completed`, `notification:new`, `catalogue:revised`. insight produces them and pushes them to `POST /internal/v1/events` on the gateway.
- **Semantics:** real-time is a hint. On reconnect the client re-fetches job state over REST, so a missed event never leaves stale data. The gateway disconnects expired tokens; the client refreshes and reconnects.

## 2.11 Catalogue revision alerts [Day 8]

1. A catalogue re-import diffs incoming rows against `standards` by IS number: new amendments, status changes, new superseding standards.
2. Each change emits `STANDARD_REVISED` / `STANDARD_WITHDRAWN` through the outbox.
3. insight finds organizations whose analyses accepted that standard in the last 12 months (`recommendation_facts`).
4. It creates one notification per organization, e.g. "IS 3705 : 2024, used in 3 of your analyses, was amended", and pushes `catalogue:revised`.

## 2.12 Failure handling

| Failure | What the user sees | Mechanism |
|---|---|---|
| ml-service down or slow | Results still appear, labelled "keyword search (model unavailable)" | 2 s timeout, retry, circuit breaker, MySQL FULLTEXT fallback |
| Model returns an unknown or withdrawn IS | It is dropped or replaced by its successor | Core re-validates every candidate against `standards` |
| Claude timeout / 429 / 5xx | "AI explanation unavailable, try again"; ranking unaffected | Timeout, bounded retries, `AI_UNAVAILABLE` |
| Claude invents an IS number | Nothing shown from that call | Output validation against the candidate set |
| AI budget exhausted | "Monthly AI budget reached" | Budget check before the call |
| core down during a bulk job | The job pauses and resumes automatically | Item retries with backoff; state in DB |
| insight restarts mid-job | The job continues from the next pending item | `SKIP LOCKED` claiming, idempotent item updates |
| insight down | Single analyses work; analytics and alerts catch up later | Outbox + relay retries |
| Duplicate event | No double counting or notification | `processed_events` |
| Gateway down | "Offline" chip; REST still works; progress refreshes on reconnect | Socket.IO reconnect + REST re-fetch |
| Access token expired | Invisible single refresh | Interceptor refresh + replay, one shared refresh |
| Refresh token reused | Forced re-login for that session | Family revocation + audit row |

## 2.13 Deployment (Docker, built by you later)

```mermaid
flowchart TB
  subgraph host["docker compose (network: specmatch-net)"]
    NG["nginx :80<br/>Angular build + reverse proxy"]
    CO["core-service :8080"]
    IN["insight-service :8081"]
    GA["realtime-gateway :3000"]
    MLS["ml-service :8000<br/>volume: models"]
    DB[("mysql:8.4<br/>volume: mysql-data")]
  end
  User((Browser)) -->|":80 (443 in prod)"| NG
  NG --> CO
  NG --> IN
  NG --> GA
  CO --> DB
  IN --> DB
  CO --> MLS
  IN --> CO
  CO --> IN
  IN --> GA
```

Checklist:
- **Images:** one Dockerfile per service, multi-stage (Maven → JRE 21 slim; `ng build` → nginx; Python slim + uvicorn).
- **Networking:** only nginx publishes a port; services address each other by service name.
- **Startup order:** `depends_on: condition: service_healthy`, with health checks `/actuator/health/readiness`, `/health/ready` and `/health`.
- **Volumes:** a named volume for MySQL and one for model artifacts; `scripts/mysql/init.sql` mounted into `/docker-entrypoint-initdb.d`.
- **Secrets:** an untracked `.env`; JWT keys mounted read-only into core only.

## 2.14 Additional technologies

| Technology | Decision | Reason |
|---|---|---|
| Flyway, Actuator, springdoc, JUnit 5, Mockito, pytest, Vitest | **In (Day 1)** | Fundamentals; already wired |
| MySQL FULLTEXT | **In (Day 2)** | Zero-dependency fallback search when ML is down |
| Resilience4j | **In (Day 4)** | Retry + circuit breaker around ML and Claude |
| API versioning | **In** | `/api/v1`, `/v1` from the first endpoint |
| Structured logs + correlation id | **Day 9 (P1)** | Trace one bulk item across 4 services |
| Testcontainers, Nginx, Docker Compose | **Day 9** | Real MySQL in tests; one-command run |
| GitHub Actions | **Day 9 (P1)** | All five test suites on every push |
| Sentence embeddings (hybrid search) | **P2** | Adds PyTorch weight; only worth it if Recall@5 plateaus |
| Neo4j | **No** | Cross-references are one table with two indexes; a graph DB adds ops for no MVP gain |
| Redis | **P2** | Needed only when scaling gateway/API horizontally (Socket.IO adapter, shared rate limits) |
| Prometheus + Grafana | **P2** | Actuator metrics are enough for the MVP |
| Kafka / RabbitMQ | **No (MVP)** | Outbox + REST and DB-backed jobs give reliability with fewer parts; named as the scale-up path |

## 2.15 Fast MVP vs production

| Area | MVP | Production |
|---|---|---|
| Catalogue | Scoped subset, manual re-import | Full catalogue, scheduled sync, change-data audit |
| Search | TF-IDF/BM25 + learned re-ranker | Hybrid with embeddings, per-tenant feedback models, A/B tests |
| Model ops | Offline training, `ACTIVE` pin | Model registry (MLflow), scheduled retraining from feedback, drift monitoring |
| Jobs | DB-backed queue with `SKIP LOCKED` | Kafka/SQS workers, autoscaling |
| Identity | Own auth, RS256, rotation | External IdP (SSO for government/enterprise), MFA |
| Service auth | Client credentials issued by core | Auth server or mTLS via mesh |
| Secrets/keys | Env vars, one AES key | Vault/KMS, envelope encryption, rotation |
| Real-time | One gateway instance | N instances + Redis adapter |

## 2.16 Versions

Java 21 · **Spring Boot 3.5.16** (final open-source 3.5 release, June 2026; upgrading to 4.x is P2) · springdoc 2.8.17 · MySQL 8.x · Angular 22 · Node 22.22+ · Socket.IO 4.8 · Python 3.12+ · FastAPI 0.165 · scikit-learn 1.9.
