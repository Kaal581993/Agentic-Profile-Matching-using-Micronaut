# TalentMatch AI — Candidate Matching & Screening Agent (Java 21 + Micronaut + LangChain4j)

An agentic candidate matching and multi-round resume screening platform built with **Java 21** (built on JDK 25), **Micronaut 5.2.4**, **LangChain4j 1.20.0**, **LangGraph4j 2.0.0-beta3**, **Apache Lucene 9.12.3**, **Apache Tika 4.0.0**, and **PostgreSQL + `pgvector`**, implementing all requirements in [problem-statement.md](problem-statement.md) and addressing all 4 prior mentor review gaps.

---

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| Language & Build | Java 21 bytecode (`<release.version>21</release.version>`, built with JDK 25 + Maven `./mvnw`) |
| Framework & Web | Micronaut `5.2.4` (Netty HTTP/SSE, `Flux<Event<Object>>`, Micronaut Validation, Micronaut Serde `@Serdeable`, RFC-7807 Problem JSON, Micronaut Retry `@Retryable`) |
| AI & Agent Graph | `micronaut-langchain4j-openai` (`@AiService`, `@Tool`), `micronaut-langchain4j-store-pgvector`, LangGraph4j `2.0.0-beta3` (`StateGraph<MatchingAgentState>`) |
| Hybrid Retrieval | Apache Lucene `9.12.3` (`BM25Similarity`, multi-value `StringField` skill tokenization, `DoublePoint` numeric range queries) + `pgvector` / `InMemoryEmbeddingStore` + Reciprocal Rank Fusion (`k = 60`) |
| Document Parsing | Apache Tika `4.0.0` (`AutoDetectParser` + `TikaInputStream`) for `.pdf`, `.docx`, `.txt`, `.md` behind `DocumentParserPort` |
| Persistence & Audit | Micronaut Data JPA + Hibernate `7.4` (`candidates`, append-only `execution_traces`, `agent_checkpoints`) |
| Frontend Web UI | React 19 + TypeScript + Vite 8 + TanStack Router (`my-frontend/`) |
| Cross-Platform Desktop | Native C++ / Qt 6 Quick / QML client (`desktop-qml/`) |
| Testing & CI Gate | JUnit 5, `@MicronautTest`, AssertJ, Mockito, H2 PostgreSQL-mode, Testcontainers (`pgvector/pgvector:pg16`), GitHub Actions |

---

## Agent Workflow (State Machine)

```mermaid
stateDiagram-v2
    [*] --> ParseJD : "START (JD or Query)"
    ParseJD --> ExtractRequirements : "Normalized JD text"
    ParseJD --> [*] : "CLARIFY_JD (too short)"
    ExtractRequirements --> SearchResumes : "mustHave[] + niceToHave[] + filters"
    SearchResumes --> RankCandidates : "Round 1 (100+ -> Top 10 via BM25 + pgvector + RRF)"
    RankCandidates --> GenerateReport : "Round 2 Deep Eval + RankDelta + Round 3 Hire/No-Hire"
    GenerateReport --> HumanFeedbackLoop : "MatchReport + Evidence Citations"
    HumanFeedbackLoop --> ExtractRequirements : "REFINING (criteria/weights change)"
    HumanFeedbackLoop --> [*] : "AWAITING_FEEDBACK / END"
```

---

## Prior Mentor Review Gaps Addressed (5/5 Acceptance Criteria)

1. **Proper BM25 Multi-Value Tokenization & Numeric Filtering (`LuceneBm25Adapter` & `MetaDataExtractor`):**
   - Each normalized skill is indexed as a separate Lucene `StringField` (never comma-joined), preserving symbols (`c++`, `c#`, `node.js`, `react.js`) and escaping queries via `QueryParser.escape(...)`.
   - `yearsOfExperience` is indexed as `DoublePoint` + `StoredField` so range filters (`minYears=3.0`) strictly exclude `2.9` while including `3.0` and `3.1`.
2. **Persistent Immutable Audit Traces & Checkpoints (`ExecutionTraceEntity`, `AgentCheckpointEntity`, `TraceController`):**
   - Append-only `execution_traces` table indexed on `(session_id, created_at)` with `@Enumerated(EnumType.STRING)` (`NODE_START`, `NODE_END`, `TOOL_CALL`, `ERROR`, `SECURITY_BLOCK`, `VERIFICATION`).
   - `agent_checkpoints` indexed on `(session_id, step_index)` with rehydrated typed state JSON (`PostgresCheckpointStore`).
   - Exposed via `GET /api/sessions/{sessionId}/trace` (with optional `?eventType=`). Trace state is never deleted on completion.
3. **Deterministic Grounding & Injection Security (`GroundingVerifierService`, `PromptInjectionSanitizer`, `PathSandboxGuard`):**
   - Every `EvidenceCitation.exactQuote` is verified via normalized substring containment against retrieved chunk text; hallucinated quotes are flipped to `verified = false`.
   - `weightedScore` is deterministically recomputed in Java, overriding tampered LLM scores and emitting `VERIFICATION` trace events.
   - Untrusted resumes are sanitized against prompt-injection rules, wrapped in `<untrusted_resume_content>` XML tags, and emit `SECURITY_BLOCK` trace events; file access is sandboxed by `PathSandboxGuard` against traversal, absolute paths, null bytes, and symlink escapes.
4. **26-Scenario Golden Eval Suite & CI Gate (`AgentEvalSuiteTest`, `golden-eval-dataset.json`, `.github/workflows/ci-evals.yml`):**
   - Covers `RET-01..06`, `INT-01..06`, `DEC-01..04`, `GRD-01..03`, and `SEC-01..05` including a 120-resume Round 1 benchmark (`< 500 ms`), enforced in GitHub Actions CI.

---

## Live Workflow Demo Video & Feature Screenshots

Recorded live in **one continuous 30 fps screen capture** (`Xvfb :99` + Chromium + `ffmpeg x11grab -draw_mouse 1`) against the running **Micronaut 5.2.4 + PostgreSQL 17 (`pgvector`)** backend (`:8080`) and **React 19** frontend (`:5173`) — **not** a slideshow compilation of screenshots.

![Live Continuous Workflow Recording](docs/workflow-demo.gif)

- **Full HD MP4 Recording:** [`docs/workflow-demo.mp4`](docs/workflow-demo.mp4) *(H.264 MP4, `1440x900`, `30 fps`, `53.07 s`, `3.1 MB` — inline multi-file resume upload on `/` → `/resumes` live text ingestion → character-by-character JD typing & 3-round screening → Dark/Light theme toggle → iterative requirement refinement & Rank Delta → side-by-side Compare math → persistent PostgreSQL `execution_traces`)*
- **Animated Inline Preview:** [`docs/workflow-demo.gif`](docs/workflow-demo.gif) *(`800x500`, `6 fps`, `6.8 MB`)*

| Screening Workspace (Dark, Live API) | Screening Workspace (Light + Inline Uploader) |
| :---: | :---: |
| ![Screening Workspace Dark](docs/screenshots/01-screening-workspace-dark.png) | ![Screening Workspace Light](docs/screenshots/02-screening-workspace-light.png) |

| Resume Corpus Manager (`/resumes`) | Iterative Refinement & Rank Delta |
| :---: | :---: |
| ![Resume Corpus Manager](docs/screenshots/03-resumes-upload.png) | ![Refinement Rank Delta](docs/screenshots/04-refinement-rank-delta.png) |

| Side-by-Side Compare & Pairwise Math | Persistent Audit Traces (PostgreSQL) |
| :---: | :---: |
| ![Compare Side by Side](docs/screenshots/05-compare-side-by-side.png) | ![Audit Traces](docs/screenshots/07-audit-traces-evals.png) |

---

## REST API & SSE Endpoints

| Endpoint | Purpose |
| :--- | :--- |
| `POST /api/resumes/upload` | Multipart upload (`.pdf`, `.docx`, `.txt`, `.md`) with `PathSandboxGuard`, SHA-256 deduplication, and `IngestionReport` |
| `POST /api/resumes/text` | Ingest raw pasted resume text (`{ name, content }`) as a sanitized `.txt` file |
| `POST /api/resumes/ingest-dir` | Batch ingest resumes from the sandboxed directory |
| `GET /api/resumes` | List indexed `CandidateSummary` records |
| `POST /api/sessions` | Start a screening session from a JD (`{ jdText }`) |
| `POST /api/sessions/{sessionId}/message` | Handle follow-ups (`NEW_JD_SEARCH`, `REFINE_REQUIREMENTS`, `COMPARE_CANDIDATES`, `EXPLAIN_RANKING`, `GENERATE_QUESTIONS`, `END_SESSION`) |
| `GET /api/sessions/{sessionId}/report` | Fetch persisted `MatchReport` |
| `GET /api/sessions/{sessionId}/stream` | Server-Sent Events (`Flux<Event<Object>>`) turn updates |
| `GET /api/sessions/{sessionId}/trace` | Fetch append-only `execution_traces` (optional `?eventType=`) |

All validation, security (`403`), missing resource (`404`), payload size (`413`), unsupported media type (`415`), parsing (`422`), and unexpected (`500` redacted) errors return RFC-7807 `application/problem+json` via `GlobalExceptionHandler`.

---

## Verified Benchmarks

| Component | Metric | Measured Result |
| :--- | :--- | :--- |
| **Golden Eval Suite** | 26-scenario CI eval gate (`./mvnw clean test -B`) | **26 / 26 PASS** (`overallPassRate=1.0`, `avgRecallAt10=1.0`, `groundingPassRate=1.0`, `decisionAccuracy=1.0`, `securityBlockRate=1.0`) |
| **Backend Retrieval** | 120-resume Round 1 Lucene BM25 shortlist (`RET-05`) | **Top 10 in `< 500 ms`** |
| **Backend Test Suite** | Unit + Service Layer + `@MicronautTest` HTTP + Eval suite | **65 / 65 tests PASS** (`0` failures, `0` errors, `0` skipped) |
| **React Production Build** | `npm run build` (`tsc -b && vite build`) | **857 ms** (`356.67 KB` raw / `110.98 KB` gzip) |
| **Frontend Micro-Bench** | 120-candidate filter+sort / 50k intent classification | **0.0367 ms/op** / **0.137 µs/op** |
| **Qt 6 Desktop Binary** | Compiled native Linux executable (`CMake` + `Qt 6`) | **203 KB** (`desktop-qml/build/talentmatch-desktop`) |
| **Debian `.deb` Package** | `packaging/debian/build-deb.sh` (`dpkg-deb`) | **48.6 KB** (`talentmatch-desktop_1.3.0_amd64.deb`) |

---

## Cross-Platform Desktop Binaries & Packaging

Prebuilt desktop artifacts (Linux binary + `.deb`, Windows `.exe` + `windeployqt` zip, macOS `.app` bundle, Micronaut JAR, React dist bundle) are built automatically by [`.github/workflows/desktop-release.yml`](.github/workflows/desktop-release.yml).

### Local Desktop Installers
| OS | Command | Output |
| :--- | :--- | :--- |
| **Linux** | `./desktop-qml/install-linux.sh` | `~/.local/bin/talentmatch-desktop` + desktop entry |
| **Windows** | `powershell -ExecutionPolicy Bypass -File .\desktop-qml\install-windows.ps1` | `%LOCALAPPDATA%\Programs\TalentMatchAI\talentmatch-desktop.exe` + shortcut |
| **macOS** | `./desktop-qml/install-macos.sh` | `/Applications/TalentMatch AI.app` |

### Package Manager Manifests (`packaging/`)
| Target | Files | Local Build / Publish Instructions |
| :--- | :--- | :--- |
| **Arch / Garuda (AUR)** | [`packaging/aur/PKGBUILD`](packaging/aur/PKGBUILD), [`packaging/aur/.SRCINFO`](packaging/aur/.SRCINFO) | Verified `.SRCINFO` via `makepkg --printsrcinfo`; push `PKGBUILD` + `.SRCINFO` to `ssh://aur@aur.archlinux.org/talentmatch-micronaut-desktop-git.git` using your AUR SSH key. |
| **Arch / Garuda (Pacman)** | [`packaging/pacman/PKGBUILD`](packaging/pacman/PKGBUILD) | Build & install locally from tagged release tarball with `cd packaging/pacman && makepkg -si`. |
| **Debian / Ubuntu (`.deb`)** | [`packaging/debian/build-deb.sh`](packaging/debian/build-deb.sh) | Verified locally via `dpkg-deb`; install with `sudo apt install ./talentmatch-desktop_1.3.0_amd64.deb`. |
| **Microsoft WinGet** | [`packaging/winget/`](packaging/winget/) (`Kaal581993.TalentMatchAIMicronaut`) | After tagging `v1.3.0` release, update `InstallerSha256` from `SHA256SUMS.txt` and submit PR to `microsoft/winget-pkgs` via `wingetcreate submit`. |
| **FreeBSD Ports** | [`packaging/freebsd/`](packaging/freebsd/) (`Makefile`, `pkg-descr`, `pkg-plist`) | Ready for `deskutils/talentmatch-desktop`; generate `distinfo` via `make makesum` on FreeBSD and submit to FreeBSD Bugzilla / Ports. |
| **Snap** | [`packaging/snap/snapcraft.yaml`](packaging/snap/snapcraft.yaml) | Build with `snapcraft pack` and upload to Snap Store (`snapcraft upload`). |
| **Flatpak** | [`packaging/flatpak/io.github.kaal581993.TalentMatchAI.yml`](packaging/flatpak/io.github.kaal581993.TalentMatchAI.yml) | Build locally with `flatpak-builder build-dir packaging/flatpak/io.github.kaal581993.TalentMatchAI.yml` or submit to Flathub. |

---

## Local Development Quickstart

Never commit real database credentials, API keys, or auth tokens. Copy/generate your gitignored local runtime config from system tooling (`agy`, `OLLAMA_HOST`, `JAVA_HOME`, Docker `pgvector`) and start the full stack with one script:

```bash
# 1. Detect local system tooling (agy, JAVA_HOME, OLLAMA_HOST, pgvector) and write gitignored .env.local (mode 600)
./scripts/configure-env.sh

# 2. Optional preflight check (does not launch services)
./run-all-services.sh --check

# 3. Start PostgreSQL (pgvector), Micronaut API (:8080), and React frontend (:5173)
#    Works from EITHER the repo root (.) OR resume-matcher/
#    Pass --desktop to also launch desktop-qml/build/talentmatch-desktop
./run-all-services.sh
```

> **Tip:** `run-all-services.sh` exists at both the repository root (`./run-all-services.sh`) and inside `resume-matcher/` (`cd resume-matcher && ./run-all-services.sh`), which delegates to the root launcher. If an IDE (such as Eclipse JDT) overwrites `target/classes` without Micronaut entity introspections, the script automatically runs `./mvnw clean compile -DskipTests -B` before launching `mn:run`.

See [`.env.example`](.env.example) for supported environment variable placeholders (`DB_URL`, `DB_USER`, `DB_PASSWORD`, `OPENAI_API_KEY`, `AGY_BIN`, `OLLAMA_HOST`, `PORT`, `FRONTEND_PORT`). Both the React web app and the Qt 6 desktop client talk directly to the live Micronaut REST API with no dummy/demo seed data.

To run the test suite standalone:

```bash
cd resume-matcher
./mvnw clean test -B
```
