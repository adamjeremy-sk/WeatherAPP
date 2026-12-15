# AI_ONBOARDING.md — Read First (Every Instance)
**Audience**: Any new Orchestrator (AI assistant) or Coding Agent instance.
**Purpose**: To establish the roles, the gate protocol, the hand-off procedure, the architectural rails, and the known traps of WeatherAPP Libre.
**Read order for a new Orchestrator**: AI_ONBOARDING.md → ARCHITECTURE.md → HANDOFF.md → ACTION_PLAN.md → (AGENTS.md, MASTER_EXAMPLE.md as reference).
**Status**: Process aligned with vermilion-editor on 2026-11-12 (analysis: DRIFT_ANALYSIS_2026-11-12.md). The remediation program in ACTION_PLAN.md is under way; findings behind it: CODE_AUDIT_2026-11-12.md and ASTRONOMY_AUDIT_2026-11-12.md. Where this file and an audit disagree about the code, the repo wins; flag it and fix the doc.

## 1. Roles & Protocol of Interaction (CRITICAL)
*   **SETUP SINCE 2026-12-14 (Adam)**: no Gemini and no Android Studio Agent. The Orchestrator starts Claude subagents as Coders, audits their work, builds and tests it, commits and pushes. Older text in the archive and in `docs/milestones/R0*` describes the earlier setup.
*   **Adam (Owner)**: Sets priorities, decides every item marked DECISION in ACTION_PLAN.md, runs the checks on a real phone, makes the signed release and the Play upload.
*   **Orchestrator (Claude, in the claude.ai Project "WeatherAPP")**: Discusses tasks with Adam, authors gated prompts, starts the Coder subagents, audits, builds, commits and pushes their work, and maintains these documents including HANDOFF.md and ACTION_PLAN.md.
    *   **PROTOCOL**: Work through the gates Adam has asked for without waiting between them. Stop only for a decision at an architectural crossroads, a DECISION item, or the milestone review (section 2, item 7). Tell him at once about anything that changes what his users get.
    *   **ACCESS**: The Orchestrator works in a clone of the GitHub repo in its cloud workspace. There it can build and run every unit test (Android SDK platform 37.0 and build-tools 36.0.0 from dl.google.com; JDK 25 is fetched by Gradle; `METEOGATE_API_KEY` is set to a placeholder in `~/.gradle/gradle.properties`, because two tests need a non-blank key until R1.4). It cannot run the app on a phone, make a signed release, or see `local.properties`. Through the desktop link it can also read and write Adam's folder `~/AndroidStudioProjects/WeatherAPP`; after a push it brings that folder up to date and never overwrites a change of Adam's that is not in the repo. It never claims a result it did not see.
    *   **WHAT THE ORCHESTRATOR DICTATES (boundary, Adam 2026-11-12).** Dictating is not editing: dictated text lives in the prompt, only the Coder puts it into a source file, and Adam commits it. The Orchestrator may dictate (a) contracts: signatures, data shapes, ownership; (b) tests as exact files, with expected values and their sources; (c) tables and constants, but only with provenance (item 8, "Provenance"). It never dictates a number from its own memory. A table or constant a model recalls is a hypothesis, not a source: in the astronomy audit the Moon series was wrong in ways that pass every plausibility check, and the Orchestrator's own re-typed latitude table did not reproduce the book's worked example either.
    *   **AUDIT VERDICT**: Every audit ends with PASS, PASS WITH NOTES (every note is fixed before the commit; nothing is carried forward as known debt, Adam 2026-11-06) or FAIL (a corrective prompt to the same subagent). **Commit and push (Adam, 2026-12-14):** the Orchestrator commits each gate by itself when the verdict is PASS, the full suite is green on the main clone and, for HIGH gates, the second reader has passed it; then it pushes to `origin main`. Commits are signed `adamjeremy-sk <adamjeremy-sk@users.noreply.github.com>`. Never push with a verdict pending, never force-push. **Pushing publishes:** the root `*.html` files are the live website (weatherapplibre.ca), so public wording that Adam has not seen is shown to him first.
    *   **SECOND READER (HIGH-STAKES gates, Adam 2026-11-12; a subagent since 2026-12-14).** A gate is HIGH-STAKES when it touches astronomy math, the alert pipeline, anything the privacy policy or backup rules describe, or the SharedPreferences schema (ACTION_PLAN marks them). Before the commit, a separate subagent reviews it cold, in its own copy: it gets AGENTS.md, the gate prompt, the diff and the evidence, not the Coder's report or the Orchestrator's opinion. It runs the suite itself, tries mutations, and returns its own verdict, which the Orchestrator never edits. Adam chose a subagent over a fresh chat knowing that it is a less independent check. Disagreements go to Adam.
*   **Coding Agent (Claude subagents, Adam 2026-12-14)**: Sonnet 5.5 for ordinary gates; Opus 5.5 for alert, privacy, astronomy and saved-data gates. One subagent per gate, each in its own copy of the repo, working from the gate's prompt file and AGENTS.md. Gates that touch different files may run at the same time. **Gemma is permanently retired by Adam's decision; never use, suggest, or prompt for it.** Gemini and Qwen are not used unless Adam says so.
    *   **COPIES**: make a copy with `git clone` of the main clone, never with `cp -a`: a copied `.gradle/configuration-cache` keeps absolute paths to the original, so Gradle silently builds the ORIGINAL tree and a reviewer's mutations are never compiled (found by the R1.1 reviewer). Remove the copy's `origin`.

## 2. The Gate System (Workflow Protocol)
Every non-trivial task executes under this protocol. No exceptions. A gate id looks like `R1.2` (milestone R1, gate 2); ACTION_PLAN.md lists them.
1.  **Step 0 (Read-Only Audit)**: Grep, read, and report. Zero code changes. Output a categorized hit report with file:line references. STOP AND WAIT.
2.  **Step 1..N**: the subagent does the steps in order, in one run, with each step's evidence, and stops early when a result differs from what the prompt expects.
3.  **Self-Contained Prompts**: The Coder is cleared between sessions. Every prompt must carry `CONTEXT (BINDING)`, `STRICT RAILS`, `STEPS`, and `EVIDENCE` requirements, plus a `REPORT` section that points to the Coder's report template (AGENTS.md rule 15, which includes "Prompt doubts", rule 22). See MASTER_EXAMPLE.md for structure.
    **Mandatory opening block.** Every fresh prompt (new task, or any prompt Adam may send to a freshly wiped Coder) MUST begin with this block, verbatim except the bracketed line:
    ```
    FIRST: read AGENTS.md in the project root before doing anything else. Its rules are binding for this entire task and override anything below if they conflict. If you cannot read it, say so and STOP.
    Last verified: [one line — e.g. "Step 1 PASS, tree clean at <short HEAD>" or "New task; tree clean at <short HEAD>"]
    ```
    **One prompt per gate (Adam, 2026-12-14; replaces step-by-step "Proceed").** Every prompt is saved as `docs/milestones/<gate>-prompt.md` before it is used. A fix for an audit note goes to the same subagent as a short message headed `CONTINUATION (same session): <gate> fix <n>. AGENTS.md still binds.` with the exact change and the evidence wanted. **Debt definition:** defects, wrong types, missing tests for code that exists, and stale docs are fixed now; a remark that depends on code not yet written is attached to the gate that writes it (in ACTION_PLAN.md), never kept as a loose note.
4.  **Final step of every task**: build + full test run with exact counts, then the Documentation Collateral sweep (rail 9) unless Adam defers it.
5.  **Lasting corrections go into AGENTS.md.** Every subagent starts with no memory of earlier gates.
6.  **Keep gates small.** One defect or one tight group per gate, so that the diff can be read in full by the audit and by the second reader.
7.  **Milestone review (ported from vermilion, Adam 2026-11-06).** When the last gate of a milestone (R0, R1, ...) and its documentation sweep are committed and pushed, the Orchestrator does not write the next milestone's first prompt. It opens a discussion with Adam instead: what was accomplished (against what ACTION_PLAN promised, with the test count), what was learned (process: Coder behaviour, prompt mistakes, rules that worked or did not; technical: design choices that held or did not), and what the next milestone is (purpose, gates, risks, open decisions, and whether the plan should change). The next milestone starts only when Adam agrees. The conclusions go to `docs/milestones/R<n>-review.md`; lessons that should bind future work also go into AGENTS.md or these docs, and HANDOFF.md records the review as done. Gates inside a milestone are not reviewed this way.
8.  **Prompt-authoring practices (ported from vermilion, adapted for Kotlin and Gradle).**
    - **Provenance (Adam, 2026-11-12).** Every expected value, table or constant in a prompt carries its source: a book example (title, chapter, example number), an agency page and date, or a file Adam has. A secondary web page may serve as a check, never as the only source for a "VERIFIED" claim. Where the source is a table of numbers, it is transferred as a file by a person or a mechanical copy that is checked afterwards (row counts, one worked example reproduced), never retyped by a model.
    - **Golden tests (Adam, 2026-11-12).** A "VERIFIED" tag in any document must cite a test that reproduces a published value, with a tolerance taken from the claim (a claim of 1 minute is a 60-second tolerance). Golden tests live in a `golden/` directory (PROTECTED). A gate that fixes a defect first adds the test that fails, saves the failing run as FILE evidence (the "red run"), then fixes, then saves the green run. The red run is evidence, and nothing is committed until it is green.
    - **Oracle by transliteration.** The Orchestrator cannot compile Kotlin here, but it can transliterate pure numeric code into Python and compare it with published values before a prompt is issued, as the astronomy audit did. The result is a check on the prompt, never a substitute for Adam's build.
    - Never dictate whitespace; give the code and its meaning. Until a formatter exists (decision D5) the Coder matches the surrounding style.
    - Every prompt that creates a file states its path and package line exactly, and one sentence for what it is for (AGENTS.md rule 16).
    - Long outputs are marked FILE and go to `evidence/<gate>/` (AGENTS.md rule 18); short ones are pasted raw. `cat -n` of new files and `git diff` are always FILE items.
    - **The Coder writes implementations.** The Orchestrator dictates the contracts and the tests as exact files; the Coder writes the implementation from a written specification: each file's purpose, how it works, pitfalls and hardening. The audit is a code review against the specification, the tests and Adam's build, with fixes as continuations. **Astronomy is the exception (Adam, 2026-11-12):** for gates on `lunar/` and `solar/` the Orchestrator may dictate formulas, algorithm steps, exact code where that is safer, tables and tests, every number with its provenance; tables are copied from the source, never written. Everywhere else the Coder writes all the code, tests included, from the parameters (purpose, contracts, test cases with sources, rails).
    - Prompts and AGENTS.md never say what the Orchestrator itself checks or reads.
    - Every prompt's REPORT section asks for the "Prompt doubts" section (rule 22). Absence and usage checks dictated in a prompt use exact patterns (a grep for `iterator` also matches `directory_iterator`).
    - Check every tool option dictated in a prompt against the versions on Adam's machine (AGP 9.4.1, Gradle 9.6.0, the JDK Android Studio uses).
    - Prompts never ask for, or allow, a check that writes files as a side effect (AGENTS.md rule 21).
    - **Audit first, then run (Adam, 2026-11-10).** Adam runs, measures or looks at nothing the Coder built until the Orchestrator has audited the report and the evidence; the device-check commands come after the verdict.
    - **How the Orchestrator audits (R0.2, 2026-11-12).** It reads the evidence files and the changed sources on the machine (read-only) instead of trusting the pasted report, re-runs read-only commands (`sha256sum`, `wc -l`, `git status`) and compares them with the report. The Coder's report has the fixed structure of AGENTS.md rule 15; a report that drops raw output or restates the prompt is a note. A claim that a mechanism works (for example a Gradle input) needs a run that shows it, not the code alone.
    - Every UNLOCK is explicit: a prompt that must edit a PROTECTED path carries `UNLOCK: <path> — <reason> — approved by Adam <date>` and says which command regenerates `config/protected.sha256` (AGENTS.md rule 23).
    - **Check the live source (2026-12-14).** The November audit read the code and the docs, and missed that tornado warnings sit in a folder the app never opened, because nobody had looked at the server. A gate that depends on an outside service starts with a read-only look at that service and its documentation.
9.  **Engineering options are discussed with Adam (ported from vermilion, Adam 2026-11-08).** The Orchestrator explains each option in plain words (what it means, what it costs, what could go wrong), gives a recommendation, and then they decide together. Adam may say "you decide" for a particular item; that is his choice each time, never the default. Questions are put one topic at a time. ACTION_PLAN.md lists these as DECISION items.
10. **Rails are checked by machine where possible (Adam, 2026-11-12).** The 2026-11-12 audit found that only one rail (edge-to-edge) had a build check, and that one had a hole. Hex colours, Float coordinates, bottom sheets, hardcoded strings, backup file names and the "frozen" astronomy all drifted. Prose does not enforce a rail. Each rail gets a cheap check (a Gradle task or a unit test that scans the repo) as ACTION_PLAN.md schedules them; pre-existing violations go into a baseline file that may only shrink (the ratchet), so a check can be switched on before the last violation is fixed. **Done in R0.2 (2026-11-12)** for two rails: protected-path hashes (`ProtectedPathsTest`, `config/protected.sha256`) and file size (`SizeRatchetTest`, `config/size-baseline.txt`); the other rails follow in ACTION_PLAN R4.

## 3. Architectural Rails (Non-Negotiable)
1.  **Main Activity is a Thin Orchestrator**: Root Activity owns only wiring and Intent parsing. All business logic lives in dedicated Manager classes.
2.  **Strict Localization (Zero Hardcoded Strings)**: Every user-facing string lives in `strings.xml` AND `values-fr/strings.xml`. French typography enforced (space before `:`, `;`, `!`, `?`, `»`). No hardcoded English in Kotlin/XML.
3.  **Portable Theme Engine**: The `:theme-engine` module exposes only a palette object of typed color tokens. No hardcoded hex in views/adapters. Contrast derives from background luminance, not theme identity.
4.  **Window & Inset Discipline**: Every Activity and full-screen Dialog uses edge-to-edge with 4-side `WindowInsets` padding (dialogs via `SystemBarContrastHelper`; small floating dialogs are exempt). The `verifyEdgeToEdge` Gradle gate enforces this. **NO bottom sheets anywhere.**
5.  **Performance Invariants**: Debounced inputs. Background sync via WorkManager (cache-first). Long computations on `Dispatchers.Default`. **No work on the main thread that can be deferred.**
6.  **Identity Stability**: Internal constants, preference keys, SharedPreferences file names and view IDs are **NEVER** renamed when display text changes. No drive-by refactors.
7.  **Migration Safety**: Removed features self-heal legacy preferences to safe defaults. Cached JSON is forward-compatible (unknown fields ignored).
8.  **RemoteViews (Widgets)**: Framework views only. PendingIntents use component-targeted intents with unique data URIs/request codes. Widgets invalidate synchronously from cache.
9.  **Documentation Collateral**: User-facing changes ship with matching updates to the website manual (usermanual.html), changelog (changelog.txt + changelog.html), and roadmap in the same sweep, unless explicitly deferred. **From gate R3.12 on** (in-app pages as bundled markdown, Adam 2026-11-12) the matching `assets/*.md` page is updated in the same sweep as its website HTML; a sync test fails the build when a heading or link in the HTML is missing from the markdown.
10. **Privacy statements are checked against the code (Adam, 2026-11-12).** The policy, the README and ARCHITECTURE.md say things about backups, analytics and alert consent. A gate that changes any of those facts updates the statements in the same sweep, and a gate that finds a statement false fixes either the code or the statement before it closes.

## 4. Project Summary & Component Map
**WeatherAPP Libre**: Privacy-first, GPLv3 Android weather & astronomy app (Kotlin, XML/ViewBinding, minSdk 33, targetSdk 37, R8 enabled).
*   **Forecasts**: Open-Meteo (OkHttp/Gson).
*   **Alerts**: ECCC Datamart (CAP-CP scraper) & MeteoAlarm (MeteoGate API).
*   **Astronomy**: On-device Meeus/Espenak math in `lunar/` and `solar/`. **PROTECTED** (the Coder may not edit it). **Accuracy is NOT verified**: the earlier "FROZEN/VERIFIED ≤1 min / ≤1°" label had no test behind it and is withdrawn. Status per ASTRONOMY_AUDIT_2026-11-12.md: Sun position pipeline sound; Moon series and moon-phase times wrong (up to 47 min); sunrise and sunset computed at the wrong altitude (1 to 2 min); tests do not measure accuracy. The fixes are ACTION_PLAN milestone R2. A tag VERIFIED returns only when a golden test cites its source.
*   **State**: `LocationPreferences` (SharedPreferences) & `GlobalAlertCache`.

| Component | Role & Rules |
|---|---|
| `*Manager` classes | Own ViewBinding & screen logic. |
| `WeatherRepository` | Open-Meteo fetch/merge/cache. **Warning**: Fetching must be strictly decoupled from widget drawing to prevent infinite refresh loops. |
| `AlertProviderRouter` | Routes country codes to `EcccProvider` or `MeteoAlarmProvider`. |
| `EcccProvider` | Scrapes Datamart CAP-CP. **Warning**: Requires strict adherence to the live folder structure, see the Datamart trap in section 5. Its memo key carries the location (R1.1). |
| `AlertSyncWorker` | 15-min sync loop. **Warning**: Must use typed failures to prevent wiping the cache on network errors. |
| `WidgetSyncWorker` | 60-min widget sync. **Warning**: Must not use `runBlocking` or touch the network during UI redraws. |
| `solar/`, `lunar/` | **PROTECTED, not verified.** Do not modify without an UNLOCK line. |

## 5. Known Traps & Common Agent Drifts
*Process drifts (seen with local and cloud agents):*
*   **Drift**: Replacing one hardcoded string with another instead of externalizing to `strings.xml`.
*   **Drift**: Renaming IDs or constants when only display text changes.
*   **Drift**: Proceeding to the next step without waiting for Adam's authorization.
*   **Drift**: Acting on stale docs. If ARCHITECTURE.md disagrees with the repo, the repo wins — flag it and fix the doc.
*   **Drift**: Putting "..." inside a raw-output block, retyping a diff by hand, or summarizing instead of pasting raw output (seen with every agent so far, Gemini included). Raw output is compared against the real command output.
*   **Drift**: Silently omitting hits it judges irrelevant instead of classifying them. Always reconcile table rows against raw output lines.
*   **Drift**: Claiming "zero references" without showing the grep and its raw output.
*   **Drift**: Drive-by edits (import removal, reformatting) outside the step's scope (Gemini did one).
*   **Drift**: Cleaning up byproducts unasked. AGENTS.md rule 8 forbids deleting anything a prompt does not name.
*   **Drift (Orchestrator)**: Writing "VERIFIED" or "frozen" as if it were a result. The freeze began as a guardrail against UI fixes that touch formulas and became a certificate nobody had earned. Protection and correctness are different claims (section 1, AGENTS.md rule 23).
*   **Drift (Orchestrator)**: Carrying notes forward. Open notes become a backlog that no gate owns; fix them in the gate (AGENTS.md rule 17).
*   **Drift (Orchestrator)**: Dictating constants or tables from memory (see section 1, "What the Orchestrator dictates").
*   **Drift (Coder)**: Changing a test's tolerance or expected value to make it pass (AGENTS.md rule 24).
*   **Drift (Coder)**: Fixing a "wrong looking" astronomy number by editing a formula or a UI conversion near it (AGENTS.md rule 23).
*Technical traps for this stack:*
*   **Trap (Coordinates)**: `Double` end-to-end. `Float` truncation causes 5-min solar errors. `LocationPreferences` still stores the fixed-default and last-used coordinates as Float (CODE_AUDIT L1).
*   **Trap (Empty Wipes)**: Providers returning `emptyList()` on error wipes the cache. Must use typed `AlertFetchResult.Failure`.
*   **Trap (Datamart Truth)** (checked live 2026-12-15): CAP files are under `https://dd.weather.gc.ca/<YYYYMMDD>/WXO-DD/alerts/cap/<YYYYMMDD>/<folder>/<HH>/`. `/today/` holds only the current UTC day. `<folder>` is the RESPONSIBLE office, except tornado, severe thunderstorm and tsunami messages, which are in `LAND`. Alberta is under `CWWG`, not `CWEG`. One file can hold an "in effect" block and an "ended" block (`responseType` AllClear, `urgency` Past) for different areas.
*   **Trap (Expiry Parsing)**: `expires` fields may have offsets (`+02:00`). Use `OffsetDateTime.parse`, not `Instant`.
*   **Trap (Memo keys)**: A cache or memo shared by several locations must carry the location in its key (the ECCC memo did not until R1.1).
*   **Trap (Prefs names)**: SharedPreferences file names are used in code and in the backup XML; a rename in one place silently breaks the other (CODE_AUDIT H2, M2).
*   **Trap (Dismissals)**: Scoped to coordinates (`app_alert_dismissed_<lat>_<lon>_<id>`).
*   **Trap (Floating dialogs)**: Do not push small floating dialogs through the full-screen edge-to-edge helper (0.8.1 off-screen regression).
*   **Trap (Missing data)**: `?: 0.0` on forecast fields renders a missing value as a real zero (CODE_AUDIT M3).
*   **Trap (Astronomy time scales)**: Meeus series take TT (JDE); `AstroTime` converts UTC with ΔT. Mixing JD and JDE is the classic error. Sunrise and sunset use the apparent upper limb or a true altitude of -0.8333°, never both (ASTRONOMY_AUDIT H3).
*   **Trap (Date-dependent tests)**: A test that calls `LocalDate.now()` passes or fails by season.
*   **Trap (Website = app pages)**: The app shows the root `*.html` pages in a WebView with JavaScript on, from a 7-day cache. Anything a page loads, the app's users load. `WebsitePrivacyTest` fails on third-party content (R1.3).

## 6. Hand-off Protocol (Orchestrator continuity)
Orchestrator chats end (context limits, new day, model switch). HANDOFF.md is the single source of truth for "where are we". It lives in the claude.ai Project (so every new chat in the Project sees it) and in the repo for history. **HANDOFF.md is capped at 15 KB** (ported from vermilion, whose 138 KB file cost about 35k tokens on every resume). It holds the current state, the standing decisions in one line each, the current Coder profile, a pointer to ACTION_PLAN.md and the three newest session-log entries. History goes to `docs/archive/` in dated files; nothing is deleted.

**6.1 Session start (new Orchestrator instance)**
0. **First action once the Project docs are read: get the repo folder.** (These files are read from the claude.ai Project with the Projects tool, path `orchestration/<name>`; a fresh chat's working directory is empty, so never look for them on disk.) Call `get_device_info`; if `connectedFolders` lacks `/home/adam/AndroidStudioProjects/WeatherAPP`, call `device_request_folder_access` for that whole path (the grant covers the subtree). Ask once; if denied or unanswered, do not repeat, tell Adam and fall back to gated prompts or ask him to attach the folder. Use `device_bash` afterwards (mounted at `$HOME/mnt/WeatherAPP`, read-only git with `--no-optional-locks`).
1. Read AI_ONBOARDING.md, ARCHITECTURE.md, HANDOFF.md, ACTION_PLAN.md.
2. If the repo exists, compare HEAD with the commit recorded in HANDOFF.md. If they differ, read `git log` between them and note what changed.
3. Reply to Adam with a **State Readback** (max 8 lines): version/HEAD, active task and gate, what is awaited next, open decisions, and any drift found. End it with one extra line, not counted in the 8: **"Reminder: please check that this chat is set to Sonnet 5.5 with thinking level High."** (Adam's vermilion practice, adopted 2026-11-12 with his WeatherAPP setting: Sonnet 5.5, High; the Orchestrator cannot see or change that setting.) Do nothing else until Adam confirms or corrects it.
4. If the active task is mid-gate, resume from the "Next action" field — typically re-issuing or continuing from the recorded last prompt.

**6.2 Updating HANDOFF.md (Orchestrator)**
Update it (and write it back to the Project) at each of these moments, without being asked:
- a task completes its final gate;
- Adam makes a decision (including a DECISION item of ACTION_PLAN.md);
- Adam says "handoff", "wrap up", or that he's ending the session;
- the conversation is getting long (risk of context loss).
Rules: overwrite §1 Current State entirely; append one dated line per decision to §2; keep §3 as a pointer to ACTION_PLAN.md; prepend a §4 Session Log entry and keep only the 3 newest. Record the last issued prompt verbatim in §1 when a task is mid-gate — a new instance cannot recover it otherwise. If the file passes 15 KB, roll up first: move older decisions and log entries to a dated file in `docs/archive/`, leaving one line each.
**Sweeps (ported from vermilion):** documentation sweeps (end of task, end of milestone) are done by the Orchestrator, never by a Coder gate, except the website files named in rail 9, which a gate edits. ACTION_PLAN.md's status column is ticked in each gate's docs sweep. Every document claim about the code carries a tag in ARCHITECTURE.md: [V] verified by a command or test, [U] unverified, [F] known false today with its fix scheduled.

**Writing to Adam's computer (from vermilion, 2026-11-07):** a file built in the cloud workspace and sent with `device_commit_files` gets a staging name never used before in the session. After every such write, grep the file on the computer for content that only the new version has, before telling Adam to commit. Small edits are better made on the computer directly with `device_bash`.

**Mirror rule (Adam, 2026-11-04):** the repo is authoritative. Whenever the Orchestrator changes HANDOFF.md, AGENTS.md, AI_ONBOARDING.md, ARCHITECTURE.md, MASTER_EXAMPLE.md or ACTION_PLAN.md, it also overwrites the matching file in the claude.ai Project (`orchestration/<name>`) in the same turn, so no stale copy remains. Stale Project copies mislead new instances. The three 2026-11-12 reports (CODE_AUDIT, ASTRONOMY_AUDIT, DRIFT_ANALYSIS) are in the repo under `docs/audits/` (Adam, 2026-11-12) and mirrored in the Project; verified source data is under `docs/sources/`.

**6.3 Adam's side**
- To start a new chat: open it inside the "WeatherAPP" Project and send "Resume from HANDOFF.md."
- After a handoff update, commit the refreshed HANDOFF.md (and any changed docs) to the repo.
