# TalentMatch AI — Micronaut Backend (`resume-matcher`)

Backend service for the **Candidate Matching & Screening Agent**, built with **Java 21** (compiled on JDK 25), **Micronaut 5.2.4**, **LangChain4j 1.20.0**, **LangGraph4j 2.0.0-beta3**, **Apache Lucene 9.12.3**, **Apache Tika 4.0.0**, and **PostgreSQL + `pgvector`**.

For the full monorepo overview (React 19 frontend, Qt 6 / QML desktop client, cross-platform packaging, benchmarks, and architecture), see the [root README](../README.md).

---

## Live Workflow Demo Video & Screenshots

Recorded live in **one continuous 30 fps screen capture** (`Xvfb :99` + Chromium + `ffmpeg x11grab -draw_mouse 1`) against the running **Micronaut 5.2.4 + PostgreSQL 17 (`pgvector`)** backend (`:8080`) and **React 19** frontend (`:5173`) — **not** a slideshow compilation of screenshots.

![Live Continuous Workflow Recording](../docs/workflow-demo.gif)

- **Full HD MP4 Recording:** [`../docs/workflow-demo.mp4`](../docs/workflow-demo.mp4) *(H.264 MP4, `1440x900`, `30 fps`, `53.07 s`, `3.1 MB`)*
- **Animated Inline Preview:** [`../docs/workflow-demo.gif`](../docs/workflow-demo.gif) *(`800x500`, `6 fps`, `6.8 MB`)*

| Screening Workspace (Dark, Live API) | Screening Workspace (Light + Inline Uploader) |
| :---: | :---: |
| ![Screening Workspace Dark](../docs/screenshots/01-screening-workspace-dark.png) | ![Screening Workspace Light](../docs/screenshots/02-screening-workspace-light.png) |

| Resume Corpus Manager (`/resumes`) | Iterative Refinement & Rank Delta |
| :---: | :---: |
| ![Resume Corpus Manager](../docs/screenshots/03-resumes-upload.png) | ![Refinement Rank Delta](../docs/screenshots/04-refinement-rank-delta.png) |

| Side-by-Side Compare & Pairwise Math | Persistent Audit Traces (PostgreSQL) |
| :---: | :---: |
| ![Compare Side by Side](../docs/screenshots/05-compare-side-by-side.png) | ![Audit Traces](../docs/screenshots/07-audit-traces-evals.png) |

---

## Running All Services

A wrapper script is provided right inside `resume-matcher/` (delegates to `../run-all-services.sh`):

```bash
# Detect local system tooling (agy, OLLAMA_HOST, JAVA_HOME, pgvector) into gitignored ../.env.local
../scripts/configure-env.sh

# Preflight check without starting services
./run-all-services.sh --check

# Start PostgreSQL (pgvector), Micronaut API (:8080), and React frontend (:5173)
./run-all-services.sh

# Include optional Qt 6 / QML desktop client
./run-all-services.sh --desktop
```

## Running Tests & Golden Evals

```bash
./mvnw clean test -B
```

Runs all **65 unit, service-layer, `@MicronautTest` integration, and 26-scenario Golden Eval Suite tests** (including the 120-resume Round 1 benchmark `< 500 ms`).

## REST API Endpoints

| Endpoint | Purpose |
| :--- | :--- |
| `POST /api/resumes/upload` | Multipart upload (`.pdf`, `.docx`, `.txt`, `.md`) via `@Body MultipartBody` with `PathSandboxGuard` & SHA-256 deduplication |
| `POST /api/resumes/text` | Ingest raw pasted resume text (`{ name, content }`) |
| `POST /api/resumes/ingest-dir` | Batch ingest resumes from the sandboxed directory |
| `GET /api/resumes` | List indexed `CandidateSummary` records |
| `POST /api/sessions` | Start a screening session from a JD (`{ jdText }`) |
| `POST /api/sessions/{sessionId}/message` | Follow-up intents (`NEW_JD_SEARCH`, `REFINE_REQUIREMENTS`, `COMPARE_CANDIDATES`, `EXPLAIN_RANKING`, `GENERATE_QUESTIONS`, `END_SESSION`) |
| `GET /api/sessions/{sessionId}/report` | Fetch persisted `MatchReport` |
| `GET /api/sessions/{sessionId}/stream` | Server-Sent Events (`Flux<Event<Object>>`) updates |
| `GET /api/sessions/{sessionId}/trace` | Append-only `execution_traces` (optional `?eventType=`) |
