# 1. Product and idea selection

## Source of the idea

The project is built on a **Smart India Hackathon 2026** problem statement, used as a portfolio project (idea submissions closed in Oct–Nov 2026):

> **SIH26108: AI-Powered Recommendation Engine for Identifying Applicable Indian Standards for Procurement Specifications**, Ministry of Consumer Affairs, Food & Public Distribution (theme: Smart Automation).
> Expected MVP (from the shortlist): paste a product spec or tender text and get the top-k Indian Standards with reasons; allied/normative standards; latest-version flag; feedback loop to improve ranking.

## Shortlist comparison

Seven problem statements were shortlisted. They were compared against the master prompt (a 10-day MVP that uses Angular, two Spring Boot apps, FastAPI + scikit-learn, Claude, Socket.IO and MySQL *naturally*) and against the career goal (backend SDE roles with AI as a differentiator, plus AI-engineer roles).

| PS | Problem | Real ML (scikit-learn) | Claude | Socket.IO | 2nd Spring app | 10-day fit | Resume / overlap |
|---|---|---|---|---|---|---|---|
| **SIH26108 Indian Standards recommender** | Buyers and vendors don't know which IS applies to a spec | **Natural**: retrieval + learned re-ranker + group classifier, measured with Recall@k/MRR | **Natural**: structure messy tender text, grounded explanations | Bulk-tender progress, alerts | Bulk jobs, revision alerts, analytics | **Good** with a scoped catalogue | Strong AI-engineering story; new domain |
| SIH26265 FDR / security-deposit portal | Instrument lifecycle tracking | Forced | Weak (document extraction only) | Natural | Natural | Very good | Reads as a workflow/CRUD app; strong domain fit |
| SIH26100 GeM bid compliance | Check bidder documents vs rules | Moderate | Natural | Moderate | Natural | Medium (OCR) | Same pattern as TradeLens AI |
| SIH26261 AICTE document validation | Validate applications and documents | Moderate (anomaly flags) | Natural | Moderate | Natural | Medium (OCR) | Same pattern as TradeLens AI |
| SIH26045 IP-SAKTI RAG assistant | Source-cited IP guidance (Ayurveda) | Forced | Central | Weak | Weak | Medium (corpus collection) | Good RAG practice; distant domain |
| SIH26117 On-prem agentic workbench | Offline agents on open-weight models | n/a | **Conflicts** (on-prem means no external API) | Moderate | Weak | Poor (GPU, 4–6 weeks) | Strongest AI signal, too heavy |
| SIH26129 Maharashtra interoperability | Connect department systems | Forced | Weak | Moderate | Many services by design | Poor (3–5 weeks) | Great for distributed-systems learning |

### Decision: SIH26108 → product name **SpecMatch**

1. **Every required technology has a real job** (table above). The ML is genuinely needed (search and ranking with offline evaluation); Claude does language work that scikit-learn cannot (turning messy tender text into structure, writing grounded reasons).
2. **It is the best match for the career target.** You get a backend-heavy Spring Boot system plus the AI-engineering topics interviewers probe: retrieval vs ranking, evaluation metrics, grounding and guardrails for LLM output, cost control.
3. **It does not duplicate TradeLens AI** (document examination) the way SIH26100/26261 would.
4. **There is a real buyer.** Government buyers must reference applicable standards in specifications, and MSME vendors must know which standards their products have to meet before bidding.
5. **Backup:** SIH26265 if the catalogue data turns out unusable. It is easy and domain-aligned, but AI-light.

## The product

**SpecMatch: find the Indian Standards a procurement specification must meet.**

| Who | Job to be done |
|---|---|
| Procurement officer / tender drafter (buyer side) | "I'm writing a spec for 500 office chairs and LED luminaires. Which IS numbers must the tender cite, and are they the latest versions?" |
| MSME vendor / bid manager (seller side) | "This tender has 60 line items. Which standards will my products be tested against?" |
| Quality consultant | "Show me the related standards (test methods, materials) this product standard depends on." |

**Roles:** ADMIN (manages the organization, members, analytics, AI budget) · ANALYST (runs analyses and bulk jobs, gives feedback) · VIEWER (read-only).

**MVP features (P0)**
1. **Standards catalogue:** browse and search Indian Standards with group, status, supersession chain and cross-references.
2. **Spec analysis:** paste a spec → top-k standards with scores, predicted product group, latest-version substitution for superseded standards, related standards.
3. **AI assistance:** Claude structures messy tender text and explains why each standard applies, using only catalogue facts (no invented IS numbers).
4. **Feedback:** analysts mark each recommendation relevant or not. This becomes training data for the re-ranker.
5. **Bulk tenders:** upload a CSV of line items; background processing with live progress; downloadable results.
6. **Revision alerts:** when a standard you relied on is revised or withdrawn, affected organizations get notified.
7. **Analytics:** analyses over time, most-recommended standards, acceptance rate, model quality, AI cost.

## Data: what is publicly available (checked 1 Dec 2026)

| Need | Source | What it provides |
|---|---|---|
| Catalogue rows | [BIS group-wise published standards lists](https://www.services.bis.gov.in/php/BIS_2.0/dgdashboard/published/grp_stn_list/17) (example: Medical and Hospital Equipments, 1,265 standards) | IS number, title, number of amendments, reaffirmation year, free download vs buy |
| Per-standard details | ["Know Your Standard" detail page](https://www.services.bis.gov.in/php/BIS_2.0/bisconnect/knowyourstandards/Indian_standards/isdetails/MjU3NzI=) | Superseding IS, revisions, amendments, technical committee, classification (group / sub group / sub sub group), **Indian Standards referred in this standard and referring to it** (the related-standards graph). *Scope is not on this page; it is inside the standard's PDF.* |
| Ground-truth labels | [BIS Compendium on office items](https://www.services.bis.gov.in/tmp/final-compendium-on-office-items-13-06-25.pdf) and the [sector-wise Compendium of Indian Standards](https://www.bis.gov.in/compendium-of-indian-standards) | Procurement items mapped to IS numbers (the office compendium covers about 146 items in 8 sectors). **Human-made, so it is an honest test set.** |
| Scale | [BIS newsletter, April 2026](https://www.bis.gov.in/wp-content/uploads/2026/04/April-Newsletter-.pdf) | About 23,000 published standards in total, so a scoped subset is the right MVP choice |

**Data plan:** collect metadata for 6–8 procurement-heavy groups (target 1,500–4,000 standards) plus their cross-references; hand-transcribe compendium mappings into `ground_truth.csv`; keep scope text optional (titles in BIS lists are already descriptive, e.g. "Specification for laboratory stands (Metallic)").

**Ground rules:** read the site's terms of use and `robots.txt` before collecting; throttle requests (≤1 per second) and cache pages locally; store **metadata only**. Standards' full texts are BIS publications: link to them, never redistribute PDFs.

## Startup roadmap

| Stage | Scope | Proof point |
|---|---|---|
| MVP (10 days) | Catalogue subset, ranked recommendations with grounded reasons, bulk tenders, revision alerts, analytics | Recall@5 on the held-out compendium items vs a keyword-search baseline |
| Pilot (1–3 months) | Full catalogue, PDF tender upload (line-item extraction), Hindi + English queries, GeM product-category mapping, browser extension on GeM bid pages | 3–5 procurement cells / MSME vendors using it weekly |
| Product (3–9 months) | "Compliance pack" per tender (applicable IS + test methods + certification scheme: mandatory or voluntary), vendor-side readiness checklist, API for e-procurement systems | Paid plans for vendors and consultants; per-seat for buyer organizations |
