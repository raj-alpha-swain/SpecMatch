# 3. Ten-day plan

**Priorities:** **P0** must ship by Day 10 · **P1** do if the day's P0 is done · **P2** only with slack.
**Rule:** every day ends with something that runs end-to-end and is committed. No technology is left for the last day.

| Day | Theme | End-of-day result |
|---|---|---|
| 1 ✅ | Foundations + auth (starter) | 5 apps boot; register/login/refresh; team admin; JWKS validation; live presence |
| 2 | Standards catalogue | Real BIS metadata imported; browse/search UI; supersession chain + related standards |
| 3 | ML service | Group classifier + ranker trained, evaluated against a baseline, served at `/v1/recommend` |
| 4 | Analysis end-to-end | Paste a spec → ranked standards in the UI, with fallback and feedback |
| 5 | Bulk jobs + service-to-service | CSV tender → insight job → core per line; outbox events; notifications |
| 6 | Real-time | Live job progress, live bell, results export |
| 7 | Claude | Spec structuring + grounded explanations with guardrails, cache, budget, cost tracking |
| 8 | Revision alerts + analytics | Catalogue re-import triggers alerts; analytics page with charts |
| 9 | Hardening + integration tests + containers | Rate limits, Testcontainers, Docker Compose, CI |
| 10 | Retrain, polish, ship | Feedback-driven retrain, evaluation report, demo, README, interview guide |

---

## Day 1: Foundations ✅ (delivered)
- **Delivered:** auth (RS256 + JWKS, rotating refresh with reuse detection), RBAC (ADMIN/ANALYST/VIEWER), tenant-scoped team admin, AES-256-GCM converter, audit log, ProblemDetail errors, Swagger, notifications API (insight), Socket.IO presence, ML registry + readiness, Angular shell with interceptors, guards, toasts, modal, skeletons, view transitions. Tests in all four languages.
- **Your work today:** run everything via the README; read `SecurityConfig` → `AuthService` → `RefreshTokenService` → `JwtKeyProvider` → `auth.interceptor.ts` → `realtime-gateway/src/server.js`; run the four test suites.
- **Definition of Done:** register → dashboard shows "Live" → add an analyst → sign in as them in another browser profile → both appear under "Team online" → disable them → their refresh fails.

## Day 2: Standards catalogue
- **Objective:** real data in, browsable, with relationships. Everything later depends on this.
- **Features:** P0 import of BIS metadata for 6–8 procurement-heavy groups (target ≥1,500 standards), cross-references, supersession chain, browse/search/filter, standard detail. P1 scope text for standards with free PDFs (first paragraph of the "Scope" clause). P2 Hindi titles.
- **Data:** `ml-service/training/collect_bis.py` (requests + BeautifulSoup): reads group lists and "Know Your Standard" pages, ≤1 request/second, caches raw HTML in `data/raw/` (git-ignored), writes `data/catalogue.csv` + `data/references.csv`. Check `robots.txt`/terms first. Hand-transcribe compendium mappings into `data/ground_truth.csv` (`item_text, is_number, sector`).
- **Backend:** core `catalogue` package: `Standard`, `StandardReference`, `CatalogueImport` entities; `CatalogueImportService` (upsert by IS number, resolve `superseded_by`, idempotent, reports inserted/updated/changed); admin/internal import endpoint; `GET /api/v1/standards` (FULLTEXT search, group/status filters, pagination); `GET /api/v1/standards/{id}` (references both ways + supersession chain).
- **Frontend:** `features/catalogue`: searchable table (reuse team-table patterns), group/status filters, detail drawer with "superseded by", related standards, BIS link.
- **Database:** `V2__catalogue.sql` with `FULLTEXT(title, scope_text)`.
- **Testing:** importer idempotency (import twice, no duplicates), supersession chain resolution, parser tests on saved HTML fixtures.
- **DoD:** catalogue page searches ≥1,500 real standards; IS detail shows its related standards and latest version.

## Day 3: ML service
- **Objective:** a real, evaluated ranking model behind a typed API.
- **Features:** P0 `group_classifier`, `standard_ranker` (retrieval + learned re-ranker), evaluation report, `/v1/recommend`, service-JWT check. P1 ablation table (retrieval only vs +re-ranker vs +group feature). P2 embeddings experiment.
- **ML:** `training/build_dataset.py` (titles → group labels; compendium → positives; template paraphrases per standard, e.g. "Supply of {title without 'Specification for'} conforming to relevant IS"; hard negatives from retrieval); `training/train_group_classifier.py`; `training/train_ranker.py`; `training/evaluate.py` → `reports/eval.md` with Recall@5, MRR@10, nDCG@10 on a **held-out compendium sector**. Artifacts + `metadata.json`; `REQUIRED_MODELS=group_classifier,standard_ranker`.
- **API:** `routers/recommend.py`, `schemas/recommend.py` (text 10–5000 chars, topK 1–20, optional keywords), `services/recommender.py`, `security.py` (PyJWT + JWKS, `aud=ml-service`, `scope=internal`).
- **Testing:** pytest endpoint tests (valid, 422 cases, missing token → 401); **quality gate**: fails if Recall@5 drops below the baseline.
- **DoD:** `curl /v1/recommend` with "LED luminaire for street lighting, IP65" returns sensible IS numbers; `reports/eval.md` shows the re-ranker beating TF-IDF on held-out data.

## Day 4: Analysis end-to-end
- **Objective:** the core user story works in the browser.
- **Features:** P0 `POST /api/v1/analyses` (ML → validate candidates → latest-version substitution → related standards → persist with encrypted input), history list, detail view, feedback (relevant / not relevant). P1 "copy citation list" for a tender file. P2 compare two analyses.
- **Backend:** core `analysis` package: `MlClient` (RestClient, timeouts, Resilience4j retry + circuit breaker), FULLTEXT fallback, `AnalysisService`, `RecommendationFeedbackService`; VIEWER read-only; tenant-scoped queries.
- **Frontend:** `features/analyze`: textarea with sample specs, results as cards (rank, IS number, title, score bar, group chip, "superseded → use IS x" badge, related standards), feedback buttons, history page.
- **Database:** `V3__analyses.sql`.
- **Testing:** `MlClient` with `MockRestServiceServer` (success, timeout, 500 → fallback); service tests for substitution and unknown-IS dropping; tenant isolation (`@WebMvcTest`: other org's analysis → 404); VIEWER cannot create (403).
- **DoD:** paste a spec → results in about 1 s; stop ml-service → results still appear, labelled as keyword fallback.

## Day 5: Bulk jobs and service-to-service communication
- **Objective:** process whole tenders reliably through the supporting service.
- **Features:** P0 client-credentials service tokens; core `POST /internal/v1/analyses`; insight `POST /api/v1/jobs` (CSV upload, max 500 lines), worker (claim with `FOR UPDATE SKIP LOCKED`, 4 in parallel, retries with backoff), job status API; core outbox → insight events (`ANALYSIS_CREATED`) → `recommendation_facts`; notifications on job completion/failure. P1 cancel job. P2 per-org concurrency quotas.
- **Database:** core `V4__outbox.sql`; insight `V2__jobs.sql`.
- **Testing:** wrong audience → 401, user token on `/internal` → 403, service token on `/api` → 403; worker resumes after restart (items left RUNNING are reclaimed); duplicate event → one fact row.
- **DoD:** upload a 50-line CSV → job completes; kill core mid-job → job pauses and finishes after restart; notification appears.

## Day 6: Real-time
- **Objective:** the team watches tenders being processed live.
- **Features:** P0 gateway `POST /internal/v1/events` (service JWT), `job:progress` / `job:completed` / `notification:new`; jobs page with live progress bars; bell updates live; CSV/Excel-friendly results export. P1 per-line result stream into the table. P2 "who is viewing this job".
- **Testing:** gateway emit integration test (node:test + socket.io-client); Angular test that a progress event updates the job signal; reconnect re-fetch.
- **DoD:** two browsers: one uploads a tender, both see progress move line by line; killing the gateway shows "Offline" and recovers.

## Day 7: Claude
- **Objective:** language features that make results trustworthy and usable.
- **Features:** P0 spec structuring (query expansion, "AI assist" toggle), on-demand grounded explanations for top-5, IS-number guardrail, `ai_cache`, `ai_usage`, monthly org budget, timeouts/retries; rate limit on AI endpoints (Bucket4j, per user). P1 AI cost card for admins. P2 tender paragraph → line items splitter for bulk jobs.
- **Backend:** core `ai` package: `ClaudeClient` (RestClient → Messages API; key from `ANTHROPIC_API_KEY`; model from `ANTHROPIC_MODEL`), prompt templates with versions, tool schemas, `SpecStructurer`, `RecommendationExplainer`, output validators.
- **Frontend:** "Explain" button per result (skeleton while loading), YES/PARTIAL/NO verdict chips, structured-spec preview.
- **Database:** `V5__ai.sql`.
- **Testing:** `MockRestServiceServer`: success; timeout; 429 then success; output containing an IS number not in candidates → rejected; cache hit makes zero calls; usage row recorded.
- **DoD:** explanations cite only provided standards; the second request is free (cache); an invalid key shows a clear message while ranking still works.

## Day 8: Revision alerts and analytics
- **Objective:** keep users safe from outdated standards and show value.
- **Features:** P0 catalogue re-import diff → `STANDARD_REVISED` / `STANDARD_WITHDRAWN` events → insight notifies affected organizations (from `recommendation_facts`) + `catalogue:revised` real-time; analytics: analyses per day, top standards, feedback acceptance rate, fallback rate, AI tokens and cost. P1 model-quality panel (metrics from `metadata.json`). P2 weekly email digest.
- **Frontend:** analytics page with charts (Chart.js via `ng2-charts`), dashboard tiles switch to analysis KPIs.
- **Testing:** diff detection unit tests; alert sent once per org; analytics query tests.
- **DoD:** edit one standard's status in the import file, re-import → affected org gets exactly one alert live; charts render real data.

## Day 9: Hardening, integration tests, containers
- **Objective:** prove it works as a system and runs anywhere.
- **Features:** P0 rate limits on login/register/refresh (per IP); security headers; refresh-token cleanup job; Testcontainers MySQL tests (Flyway, FULLTEXT search, full auth flow, analysis flow with mocked ML); Docker Compose (you build it from architecture §2.13). P1 correlation id (`X-Request-Id`) across Angular → Spring → FastAPI → Node with JSON logs; audit-log viewer; GitHub Actions CI. P2 Playwright smoke test.
- **DoD:** fresh machine with Docker → one command → working app; all suites green in CI.

## Day 10: Retrain, polish, ship
- **Objective:** close the ML feedback loop and make the project sell itself.
- **Tasks:** P0 `training/retrain_with_feedback.py` (export feedback from core → add to training pairs → retrain → compare on the same held-out set → promote via `ACTIVE` only if better); demo seed (org, analysts, ~30 analyses, one bulk job); UX pass (empty/error states, keyboard, mobile); README with screenshots/GIF and the evaluation table; `docs/interview-guide.md` (architecture walkthrough, 10 likely questions with answers, trade-offs, next steps); resume bullets; known limitations.
- **DoD:** a 3-minute demo runs flawlessly twice; the evaluation table is in the README.

---

## If a day slips
Cut in this order: P2 items → Day 8 analytics beyond 3 charts → Day 9 P1 items → spec structuring (keep explanations). **Never cut:** the held-out evaluation, tenant isolation tests, the ML fallback, the IS-number guardrail.

## Test coverage map (master prompt §9)

| Required test | Where |
|---|---|
| Unit | Every day (Day 1: auth, JWT, crypto, notifications, presence, interceptor) |
| Integration | Day 9 Testcontainers; gateway socket test since Day 1 |
| REST API | `http/day1.http`, MockMvc from Day 4 |
| JWT authentication | Day 1 (`JwtTokenServiceTest`, gateway `auth.test.js`), Day 9 end-to-end |
| Authorization | Day 4 tenant isolation + VIEWER read-only, Day 5 service vs user tokens |
| Spring ↔ Spring | Day 5 service tokens, outbox, job resume |
| Spring ↔ FastAPI | Day 4 `MockRestServiceServer` + fallback; Day 3 pytest endpoint tests |
| ML prediction | Day 3 quality gate vs baseline |
| Claude failure handling | Day 7 timeout / 429 / hallucinated IS number |
| Socket.IO | Day 1 presence test, Day 6 event delivery |
| Docker Compose startup | Day 9 |
