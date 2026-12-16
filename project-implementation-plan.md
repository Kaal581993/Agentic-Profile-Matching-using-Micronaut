# Project Implementation Plan & Mentoring Guide (Java + Micronaut)

> **Mentoring Ground Rule:** This plan is your engineering blueprint and study guide. It intentionally **does not write the solution code for you**. Instead, it walks you through the architecture decisions, Micronaut setup, design patterns, and step-by-step build phases so you understand *why* every class exists and can write the code yourself to earn full assessment points.

---

## 1. Bridging the Assignment Brief to Java + Micronaut

The problem statement in [problem-statement.md](file:///home/kaal/Desktop/AssignmentAirtribe/problem-statement.md) uses Python terminology (`matching_agent.py`, `LangGraph`), while your cohort program manager approved **Java + Micronaut**. To score 100% on the rubric, evaluators look for **architectural equivalence and demonstrable behavior**, not Python syntax.

| Brief Requirement (Python/LangGraph) | Java + Micronaut Equivalent | Why This Satisfies the Rubric |
| :--- | :--- | :--- |
| `matching_agent.py` | `MatchingAgentGraph` / `MatchingAgentService` (Micronaut `@Singleton`) | Clear single entry point for the agent orchestration |
| LangGraph `StateGraph` & `AgentState` | Either **LangGraph4j** (`StateGraph<AgentState>`) **or** a custom typed **State Machine** (`GraphEngine` + `AgentState`) | Both model nodes, directed edges, conditional loops, and shared state cleanly |
| `START → Parse JD → ... → Human Feedback Loop → END` | Explicit `NodeId` enum + transition map / conditional edge router | Mirrors the exact required workflow and supports mid-conversation loops |
| Tools (`extract_requirements`, `compare_candidates`, `generate_interview_questions`, M1 File tools, M2 RAG tool) | Typed Java tool components implementing a common interface (or `@Tool` methods with LangChain4j) | Clean tool registry invoked dynamically by agent nodes |
| CLI / Streamlit / Gradio Chat UI | Micronaut CLI loop (`Scanner` / Picocli) **or** Micronaut HTTP + simple HTML/Thymeleaf chat UI | Meets the "Chat interface (CLI or Web)" submission requirement |

### Key Architecture Decision: LangGraph4j vs. Custom Java State Graph

As someone new to programming, choose **one** of these two options for the graph engine:

1. **Option A (Recommended for Beginners — Custom Lightweight State Graph):**
   - You write ~3 small classes: `AgentState` (holds data), `GraphNode` (interface with `execute(AgentState)`), and `WorkflowRunner` (moves from node to node using a transition map and a `while` loop until `END`).
   - **Pros:** Zero magic, 100% debuggable with breakpoints, teaches you how state machines actually work, and zero dependency headaches with Java 25.
   - **Cons:** You manage state transitions explicitly (which is actually great for explaining your diagram in the demo video!).
2. **Option B (Library-Backed — `org.bsc.langgraph4j`):**
   - Uses a Java port of LangGraph (`langgraph4j-core`) alongside LangChain4j.
   - **Pros:** Direct 1-to-1 naming (`StateGraph`, `CompiledGraph`, `MessagesState`) with the Python assignment.
   - **Cons:** Extra library learning curve and potential version friction with Java 25 / Micronaut 5.

> **Mentor Recommendation:** Start with **Option A** (Custom State Graph inside Micronaut). It forces you to master interfaces, maps, enums, and state transitions—and you can still show an identical State Machine diagram to LangGraph!

---

## 2. Micronaut Setup Guide & Package Selection

You have **Java 25**, **Maven**, **Gradle**, and the **Micronaut CLI (`mn` 5.2.4)** available in your environment. You can generate the project either via the `mn` terminal command or via [Micronaut Launch](https://launch.micronaut.io/).

### Step 2.1: Choose Build Tool, Language & Application Type

- **Application Type:** `default` (Micronaut Application — gives you Dependency Injection, configuration, testing, and optional HTTP endpoints if you want a web UI later, while still letting you run a CLI chat loop!).
  - *Alternative:* `cli-app` if you are 100% sure you only want a terminal chat interface. Using `default` is safer because you can start with CLI and optionally add an HTTP endpoint later without recreating the project.
- **Java Version:** `21` (LTS target bytecode recommended for best library compatibility with LangChain4j and Micronaut plugins, even when running on JDK 25) or `25` if all chosen dependencies support it.
- **Build Tool:** **Maven** (`maven`) is often simpler to read for beginners (`pom.xml`), while **Gradle** (`gradle`) has faster incremental builds. Pick whichever you are more comfortable reading.

### Step 2.2: Which Micronaut Features (Packages) to Select & Why

When running `mn create-app` (or ticking features in Micronaut Launch), select these exact features verified in Micronaut 5.2.4:

| Category | Feature Name (`mn` flag) | Purpose in This Project | Required or Optional? |
| :--- | :--- | :--- | :--- |
| **Configuration** | `yaml` | Lets you use `application.yml` (much cleaner than `.properties` for nested LLM keys, file paths, and scoring weights) | **Strongly Recommended** |
| **Serialization** | `jackson-databind` (or default `serialization-jackson`) | Converts JSON responses from LLMs, parsed JDs, resumes, and match reports into clean Java `record`/POJO objects | **Required** |
| **LLM Integration** | Pick **one** provider feature:<br>• `langchain4j-openai`<br>• `langchain4j-googleai-gemini`<br>• `langchain4j-ollama` (free/local!) | Provides Micronaut-managed LLM chat/embedding clients so you don't write raw HTTP JSON boilerplate | **Required** (pick based on your API key / local setup) |
| **Agentic / Tools (Optional)** | `langchain4j-agentic` | Optional helper if you want LangChain4j declarative AI services (`@AiService`) with `@Tool` annotations | Optional |
| **HTTP Client** | `http-client` | Useful if your Milestone 2 RAG tool talks to an external vector DB (like Qdrant/Chroma) or REST API | Optional (add if needed) |
| **Validation** | `validation` | Validates inputs (e.g., ensuring JD isn't blank, top-K > 0) using annotations like `@NotBlank`, `@Min` | **Recommended** |
| **Testing** | `mockito`, `assertj` | Included alongside JUnit 5 so you can mock LLM calls in unit tests (fast, deterministic, free) and write readable assertions | **Required** |
| **Web Chat UI (Optional)** | `views-thymeleaf` (only if building a web chat instead of CLI) | Lets you serve a lightweight HTML chat page from Micronaut without needing React/Node.js | Optional (skip if doing CLI chat) |

### Step 2.3: Commands to Generate Your Skeleton Project

Run **one** of these commands yourself inside `/home/kaal/Desktop/AssignmentAirtribe` (replace `com.airtribe.matching` and choose your preferred LLM feature):

**Example with Maven + OpenAI (or swap `langchain4j-openai` for `langchain4j-googleai-gemini` or `langchain4j-ollama`):**
```bash
mn create-app com.airtribe.matching.resume-matcher \
  --build=maven \
  --lang=java \
  --java-version=21 \
  --test=junit \
  --features=yaml,jackson-databind,validation,mockito,assertj,langchain4j-openai
```

**Verify your setup right after creating it:**
1. `cd resume-matcher`
2. Inspect `pom.xml` (or `build.gradle`) to see how Micronaut's BOM manages versions for you.
3. Run `./mvnw test` (or `./gradlew test`) to confirm the starter test passes before you write a single line of code.
4. Check `src/main/resources/application.yml` and understand how environment variables (e.g., `${OPENAI_API_KEY}` or `${GEMINI_API_KEY}`) keep secrets out of Git!

### Step 2.4: Recommended Java Package Structure

Organize `src/main/java/com/airtribe/matching/` cleanly by responsibility (not as one giant `Main.java`):

- `config/` — Micronaut `@ConfigurationProperties` (e.g., resume folder path, top-K settings, scoring weights)
- `model/` — Immutable Java `record` types (`JobRequirements`, `CandidateProfile`, `CandidateScore`, `MatchReport`, `ChatMessage`, `ScreeningDecision`)
- `state/` — `AgentState`, `WorkflowStage` enum, `RankingSnapshot` (tracks history for explainability)
- `graph/` — `GraphNode` interface, `AgentGraph` / `WorkflowEngine`, `TransitionRouter`
- `graph/nodes/` — One small class per workflow step (`ParseJdNode`, `ExtractRequirementsNode`, `SearchResumesNode`, `RankCandidatesNode`, `GenerateReportNode`, `HumanFeedbackNode`)
- `tools/` — Tool interfaces & implementations:
  - `FileSystemTools` (Milestone 1 equivalent: list/read/write resumes & reports)
  - `RagSearchTool` (Milestone 2 equivalent: semantic/keyword retrieval over resume chunks)
  - `RequirementExtractorTool`, `CandidateComparatorTool`, `InterviewQuestionTool`
- `service/` — Business logic & strategies (`ScreeningPipelineService`, `ScoringStrategy`, `ExplainabilityService`)
- `ui/` — Chat interface (`ConsoleChatRunner` CLI or `ChatController` web UI)

---

## 3. High-Level Design (HLD) Assessment

### 3.1 Recommended HLD Pattern: **Layered + Ports & Adapters (Hexagonal) + Orchestrated State Machine**

Why this is the best HLD for your assignment:
1. **Separation of Concerns:** The Chat UI (`ConsoleChatRunner`) does not know how ranking math works, and the Ranking Engine does not care whether input came from a terminal or a browser.
2. **Testability:** Because LLMs, File I/O, and Vector/RAG search sit behind interfaces ("Ports"), you can test the entire 7-step agent workflow in JUnit using fake/mocked adapters without spending API credits.
3. **Extensibility:** Changing requirements mid-conversation (Part B) or running 3 screening rounds (Part C) simply re-triggers specific nodes in the graph instead of rewriting UI code.

### 3.2 HLD Component Diagram

```mermaid
flowchart TB
    User["Recruiter / User"] --> UI["Presentation Layer (CLI Chat / Web UI)"]
    UI --> Controller["Agent Orchestrator (WorkflowEngine)"]

    subgraph Core["Core Agent Layer"]
        Controller --> State["AgentState + History Snapshots"]
        Controller --> Nodes["Workflow Nodes (Parse, Extract, Search, Rank, Report, Feedback)"]
        Nodes --> Strategy["Scoring & Screening Strategies (Round 1 / 2 / 3)"]
    end

    subgraph Tools["Tool Layer (Adapters)"]
        Nodes --> M1["M1: FileSystemTools (Read Resumes / Save Reports)"]
        Nodes --> M2["M2: RagSearchTool (Vector / Keyword Retrieval)"]
        Nodes --> M3["M3: Domain Tools (Extract, Compare, Interview Qs)"]
    end

    subgraph Infra["External / Storage Layer"]
        M1 --> FS["Local Resume Corpus (100 Resumes) & Reports"]
        M2 --> Vec["In-Memory / Local Embedding Store"]
        M3 --> LLM["LLM Provider (via LangChain4j)"]
        Nodes --> LLM
    end
```

### 3.3 Required State Machine Diagram (Submission Deliverable)

You must include a visual state machine diagram in your submission. Here is the exact workflow from `problem-statement.md`, including the **Human Feedback Loop** and **Iterative Refinement** transitions:

```mermaid
stateDiagram-v2
    [*] --> ParseJD: START (User provides JD or Query)
    ParseJD --> ExtractRequirements: Clean JD text ready
    ExtractRequirements --> SearchResumes: Must-Have & Nice-to-Have parsed
    SearchResumes --> RankCandidates: Top N candidates retrieved (M1 + M2)
    RankCandidates --> GenerateReport: Round 1/2/3 scores & reasoning computed
    GenerateReport --> HumanFeedbackLoop: Match report presented to user

    HumanFeedbackLoop --> ExtractRequirements: User adjusts requirements ("Add GraphQL as must-have")
    HumanFeedbackLoop --> RankCandidates: User asks follow-up ("Compare top 3" / "Why John > Jane?")
    HumanFeedbackLoop --> [*]: User accepts shortlist / types "exit"
```

---

## 4. Low-Level Design (LLD) Patterns & Design Principles

Using these patterns intentionally will make your code clean, beginner-friendly, and impressive during code review.

### 4.1 Design Patterns to Apply

| Pattern | Where to Use It | Problem It Solves |
| :--- | :--- | :--- |
| **State Machine / Graph Pattern** | `WorkflowEngine` + `GraphNode` interface + `WorkflowStage` enum | Replaces a messy 400-line `if/else` method with small, isolated node classes (`ParseJdNode`, `RankCandidatesNode`, etc.) |
| **Strategy Pattern** | `RankingStrategy` interface (`InitialScreenStrategy`, `DeepAnalysisStrategy`) | Part C needs *initial broad filtering* (100 → 10) and *deep analysis* (top 10 → hire/no-hire). Strategy lets you swap scoring logic cleanly |
| **Chain of Responsibility (Pipeline)** | `ScreeningRound` handlers (`Round1Filter` → `Round2DeepDive` → `Round3Recommendation`) | Models the multi-round screening funnel cleanly; each stage narrows or enriches the `AgentState` |
| **Command / Tool Interface** | `AgentTool<I, O>` (or dedicated service interfaces) | Standardizes Milestone 1, Milestone 2, and Milestone 3 tools with consistent logging, validation, and error handling |
| **Snapshot / Memento** | `RankingSnapshot` stored inside `AgentState` before every re-rank | **Crucial for Part B!** To explain *"Why did rankings change after adding React?"*, the agent compares `previousSnapshot` vs `currentSnapshot` |
| **Dependency Injection (Inversion of Control)** | Micronaut `@Singleton` + constructor injection | Automatically wires tools, strategies, and nodes together without `new` keyword spaghetti |

### 4.2 SOLID Principles Checklist for Your Code

1. **Single Responsibility (SRP):** `ParseJdNode` only cleans/structures the JD; `RankCandidatesNode` only scores and sorts. Neither reads directly from `System.in`.
2. **Open/Closed (OCP):** Want to add a new screening round or ranking rule? Add a new `ScreeningRound` or `RankingStrategy` bean instead of editing existing `switch` statements.
3. **Liskov Substitution (LSP):** Any `RagSearchTool` implementation (e.g., an in-memory keyword fallback for unit tests vs. an embedding-based RAG store for production) can be swapped seamlessly.
4. **Interface Segregation (ISP):** Keep tool interfaces small (`FileReaderTool`, `RagSearchTool`, `CandidateComparator`) rather than one giant `EverythingTool` interface.
5. **Dependency Inversion (DIP):** High-level `WorkflowEngine` depends on the `GraphNode` and `LlmClient` abstractions, not on OpenAI/Gemini concrete HTTP classes.

---

## 5. Step-by-Step Mentoring Roadmap (Aligned to Rubric)

Work through these phases **in order**. Do not jump to Phase 4 before Phase 2 works!

---

### Phase 0: Environment, Data Corpus & Setup (Foundation)
- **Goal:** Create your Micronaut project and prepare realistic test data (since Part C mentions screening **100 resumes**).
- **Your Tasks:**
  1. Generate the Micronaut project using the `mn create-app` command from Section 2.3.
  2. Create a `data/resumes/` folder and a `data/jds/` folder in your project.
  3. Prepare sample job descriptions (e.g., Senior React Frontend Engineer, Backend Java Engineer) and at least 20–100 sample resumes (`.txt` or `.md` files—you can write a tiny helper script or data generator later to populate 100 varied resumes with skills, years of experience, and project bullets).
- **Think Before You Code:**
  - *Question:* Should API keys ever be hardcoded in `application.yml`? How do you pass them via environment variables?
- **Done When:** `./mvnw test` (or `./gradlew test`) passes green and your sample files exist on disk.

---

### Phase 1: Core Domain Models & `AgentState` (Part A — State Design)
- **Rubric Target:** Part A (40%): Track conversation history, maintain job requirements understanding, store candidate shortlist & reasoning.
- **Concepts to Learn:** Java `record`s, `enum`s, defensive copies / immutable updates, and storing `RankingSnapshot` history.
- **Your Tasks:**
  1. Design `model/` records:
     - `JobRequirements`: `mustHaveSkills` (List), `niceToHaveSkills` (List), `minYearsExperience` (int), `roleTitle` (String), `customConstraints` (Map/List).
     - `CandidateProfile`: `candidateId`, `name`, `yearsExperience`, `skills`, `rawTextPath`, `summary`.
     - `CandidateEvaluation`: `candidateId`, `score` (0–100), `matchedMustHaves`, `missingMustHaves`, `strengths`, `gaps`, `improvementSuggestions`, `recommendation` (`HIRE`, `BORDERLINE`, `NO_HIRE`), `reasoning`.
     - `ChatTurn`: `role` (`USER` / `ASSISTANT`), `message`, `timestamp`.
  2. Design `AgentState` in `state/`:
     - Fields: `conversationHistory`, `rawJobDescription`, `requirements`, `retrievedCandidates`, `shortlist`, `previousShortlistSnapshot`, `currentStage`, `finalReport`, `userFeedback`, `awaitingUserInput`.
- **Think Before You Code:**
  - *Question:* Why should `AgentState` keep *both* `shortlist` and `previousShortlistSnapshot`? (Hint: Think about Part B's *"Explains changes in rankings"*!)
- **Done When:** You can instantiate an `AgentState`, add chat turns, and write a simple JUnit test verifying state updates.

---

### Phase 2: Implement Milestone 1, 2 & 3 Tools (Part A — Tools Available to Agent)
- **Rubric Target:** Part A (40%): File system tools, RAG search tool, `extract_requirements`, `compare_candidates`, `generate_interview_questions`.
- **Concepts to Learn:** Java NIO (`Files`, `Path`), embeddings/cosine similarity (or TF-IDF/BM25 + LLM hybrid), structured JSON prompting with Jackson.
- **Your Tasks:**
  1. **Milestone 1 (File System Tools):** Build a `@Singleton` class providing safe file listing, reading a resume by path, and saving generated match reports to an `output/` folder (prevent path traversal!).
  2. **Milestone 2 (RAG Search Tool):** Build a `@Singleton` `RagSearchTool`:
     - Ingest resumes from `data/resumes/`, split into chunks, generate embeddings (using LangChain4j `EmbeddingModel` + `InMemoryEmbeddingStore`, or a clean TF-IDF fallback if offline), and expose `search(String query, int topK)`.
  3. **Milestone 3 Domain Tools:**
     - `extractRequirements(String jd)` → Uses LLM with a strict JSON schema prompt (or heuristic + LLM) to separate **Must-Have** vs **Nice-to-Have** requirements.
     - `compareCandidates(List<String> candidateIds)` → Produces a structured side-by-side comparison matrix (skills, experience, pros/cons, score delta).
     - `generateInterviewQuestions(String candidateId)` → Reads the candidate's gaps & strengths and outputs targeted technical + behavioral screening questions.
- **Think Before You Code:**
  - *Question:* What happens if the LLM returns markdown backticks around JSON (like ` ```json ... ``` `)? How will your parser sanitize it cleanly before calling Jackson `ObjectMapper`?
- **Done When:** Each tool has at least 1 unit test (using mocked LLM/file data) verifying inputs and outputs.

---

### Phase 3: Build the Agent Graph Workflow (Part A — Graph Structure)
- **Rubric Target:** Part A (40%): `START → Parse JD → Extract Requirements → Search Resumes → Rank Candidates → Generate Report → Human Feedback Loop → END`.
- **Concepts to Learn:** State Machine Pattern, Conditional Routing, `GraphNode` abstraction.
- **Your Tasks:**
  1. Define `WorkflowStage` enum matching every stage in the diagram (`START`, `PARSE_JD`, `EXTRACT_REQUIREMENTS`, `SEARCH_RESUMES`, `RANK_CANDIDATES`, `GENERATE_REPORT`, `HUMAN_FEEDBACK`, `END`).
  2. Define a `GraphNode` interface with a method like `WorkflowStage execute(AgentState state)` (returns the *next* stage, or let a `TransitionRouter` decide based on `state`).
  3. Implement the 6 node classes in `graph/nodes/`.
  4. Build `WorkflowEngine`: runs a loop from `START` until either `HUMAN_FEEDBACK` pauses for user input or `END` is reached, logging each transition clearly (great for your 5–6 min demo video!).
- **Think Before You Code:**
  - *Question:* How do you prevent an infinite loop if a node transitions back to an earlier node? (Hint: `maxSteps` guard or explicit `awaitingUserInput` pause!)
- **Done When:** Running an integration test with a sample JD prints the full trace: `PARSE_JD -> EXTRACT_REQUIREMENTS -> SEARCH_RESUMES -> RANK_CANDIDATES -> GENERATE_REPORT -> HUMAN_FEEDBACK`.

---

### Phase 4: Multi-Round Screening & Explainability (Part C — 30%)
- **Rubric Target:** Part C (30%): 100 → 10 initial screen, deep analysis of top 10, final hire/no-hire recommendation, detailed reports, strengths/gaps, improvement suggestions for borderline candidates.
- **Concepts to Learn:** Strategy Pattern + Chain of Responsibility, rubric-based weighted scoring, deterministic vs. LLM scoring.
- **Your Tasks:**
  1. **Round 1 (Initial Screen: 100 → Top 10):** Use `RagSearchTool` + fast requirement matching (must-have coverage + years of experience filter) to narrow 100 resumes down to the **Top 10**. Keep this fast and cheap (minimal LLM calls).
  2. **Round 2 (Deep Analysis of Top 10):** Read full resume text via M1 File System tool for the Top 10. Evaluate project depth, leadership, architecture impact, and exact gap details.
  3. **Round 3 (Final Decision & Explainability):**
     - Assign `HIRE`, `BORDERLINE`, or `NO_HIRE`.
     - Populate explicit `strengths`, `gaps`, and—when `BORDERLINE`—concrete `improvementSuggestions` (e.g., *"Strong React fundamentals, but lacks production state-management scale; probe Redux/Zustand in Round 2 or suggest TypeScript testing upskilling"*).
     - Format a clean Markdown/console Match Report and save it using M1 tools.
- **Think Before You Code:**
  - *Question:* Why is doing LLM deep analysis on all 100 resumes bad engineering, and how does Round 1 + Round 2 solve both cost and latency?
- **Done When:** Running the pipeline on 100 resumes produces a Top-10 deep-dive report with clear Hire / Borderline / No-Hire tags and improvement tips.

---

### Phase 5: Conversational Interface & Iterative Refinement (Part B — 30%)
- **Rubric Target:** Part B (30%): Natural language queries (*"Find me candidates with React and 3+ years"*, *"Compare top 3"*, *"Why did John rank higher than Jane?"*), mid-conversation requirement changes, re-ranking, and explaining ranking deltas.
- **Concepts to Learn:** Intent classification (routing user messages inside `HumanFeedbackNode`), Snapshot diffing.
- **Your Tasks:**
  1. Build the Chat Interface (`ConsoleChatRunner` using Micronaut `ApplicationEventListener<StartupEvent>` or `CommandLineRunner`, or a clean Micronaut HTTP + HTML chat page).
  2. Inside `HumanFeedbackNode`, classify the user's natural language message into an intent:
     - `NEW_SEARCH` (e.g., *"Find me candidates with React and 3+ years experience"*) → routes to `PARSE_JD` / `EXTRACT_REQUIREMENTS`.
     - `REFINE_REQUIREMENTS` (e.g., *"Actually, make TypeScript a must-have and lower experience to 2 years"*) → snapshots current rankings, updates `JobRequirements`, routes to `RANK_CANDIDATES`, then computes rank deltas (`#4 → #1 (+3)` and explains *why*).
     - `COMPARE_CANDIDATES` (e.g., *"Compare the top 3 matches side by side"*) → calls `compareCandidates(...)`.
     - `EXPLAIN_RANKING` (e.g., *"Why did John rank higher than Jane?"*) → reads both `CandidateEvaluation` records and explains exact score/criteria differences.
     - `INTERVIEW_PREP` (e.g., *"Generate interview questions for John"*) → calls `generateInterviewQuestions(...)`.
     - `EXIT` → routes to `END`.
- **Think Before You Code:**
  - *Question:* If the user asks *"Why did John rank higher than Jane?"*, should the agent re-run the whole 100-resume search, or answer directly from `AgentState`? Why?
- **Done When:** You can have a multi-turn conversation testing all 5+ query types without restarting the app.

---

### Phase 6: Test Scenarios, Visual Diagram & Demo Video (Submission Guidelines)
- **Rubric Target:** Submission guidelines (all 5 items).
- **Your Tasks:**
  1. **5+ Test Conversation Flows:** Write automated JUnit integration tests AND/OR a `test-scenarios.md` transcript covering:
     1. **Flow 1:** Initial natural-language search (`"React and 3+ years experience"`) → 100 → 10 → Report.
     2. **Flow 2:** Mid-conversation requirement refinement (adding a must-have skill) → re-rank + rank-change explanation.
     3. **Flow 3:** Side-by-side comparison (`"Compare the top 3 matches side by side"`).
     4. **Flow 4:** Ranking justification (`"Why did Candidate A rank higher than Candidate B?"`).
     5. **Flow 5:** Borderline candidate deep-dive + targeted `generate_interview_questions` call.
     6. **Flow 6 (Bonus):** Edge case — overly strict requirements returning 0 matches, where the agent suggests relaxing a constraint.
  2. **State Machine Diagram:** Export your Mermaid state diagram (from Section 3.3) as PNG/SVG or include it in your `README.md`.
  3. **5–6 Minute Demo Video Plan:**
     - `0:00–1:00`: Problem overview + HLD & State Machine diagram walkthrough.
     - `1:00–2:30`: Live run showing Multi-Round Screening (100 → 10 → Deep Analysis → Report) and node transition logs.
     - `2:30–4:00`: Interactive chat queries (`Compare top 3`, `Why did X rank higher than Y?`, `Generate interview questions`).
     - `4:00–5:30`: Iterative refinement mid-conversation + explanation of ranking changes + borderline candidate improvement suggestions.

---

## 6. Full Assessment Score Verification Checklist

Before submitting, verify every box below:

- [ ] **Part A (40%):** `AgentState` tracks history, requirements, shortlist, and reasoning.
- [ ] **Part A (40%):** Graph executes `START → Parse JD → Extract Requirements → Search Resumes → Rank Candidates → Generate Report → Human Feedback Loop → END`.
- [ ] **Part A (40%):** All tool groups present: M1 File System tools, M2 RAG Search tool, `extract_requirements`, `compare_candidates`, `generate_interview_questions`.
- [ ] **Part B (30%):** Handles NL queries (search, side-by-side compare, pairwise "why higher" reasoning).
- [ ] **Part B (30%):** Mid-conversation requirement refinement triggers re-ranking AND explains *what changed and why*.
- [ ] **Part C (30%):** Multi-round screening clearly narrows 100 → 10 → Deep Analysis → Hire/No-Hire/Borderline.
- [ ] **Part C (30%):** Match reports show strengths, gaps, and actionable improvement suggestions for borderline candidates.
- [ ] **Submission:** Visual State Machine diagram, working Chat interface, 5+ tested conversation flows, and 5–6 minute demo video showing agent reasoning.

---

## Next Step With Your Mentor

When you are ready to begin **Phase 0**:
1. Run the `mn create-app` command from Section 2.3 (tell me which LLM provider you plan to use—OpenAI, Gemini, or local Ollama—and whether you prefer Maven or Gradle).
2. Share any questions or show me the generated directory structure, and we will walk through **Phase 1 (`AgentState` & `model/` records)** together!
