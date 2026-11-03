# Career Explorer implementation report

## Status

The six-page Career Explorer is implemented and connected to existing authenticated APIs plus new career intelligence endpoints. Automated verification covers the core workflows. **Production acceptance remains partial:** live AI, PostgreSQL integration, browser screenshots, mobile visual checks, and exact reference-image parity have not been verified in this session.

No deployment, schema reset, production data edits, provider replacement, or subscription-limit changes were performed.

## Repository inspection and reused functionality

The frontend is React, TypeScript, Vite, React Router, and TanStack Query. The Student Portal is mounted through `StudentAppShell`, `StudentSectionNavigation`, and `StudentSectionPages`. The previous Career Explorer routed several sections to a combined roadmap workspace.

The backend is a Spring Boot modular monolith with PostgreSQL/Flyway. This implementation reuses:

- `StudentService`, `StudentContextService`, `ProfileGuidanceContext`, and the existing student entity and versioned preference JSON. Profile context includes recorded grade, academic evidence, interests, skills, linked choices, preferred industries, and available psychometric strengths/development areas.
- Existing transcript review and academic results. A CV does not substitute for a transcript. Existing profile-completion rules remain unchanged and do not require a CV.
- `CareerRepository`, catalogue search, institution/course directories, funding and opportunity services.
- `RecommendationService`, whose interest-heavy deterministic ranking is explicitly an ordering weight, not a probability or admission score.
- `CareerResearchJobService`, `CareerResearchReportBuilder`, `ResearchNarrativeService`, controlled official-source research, `ResearchCatalogueService`, and `ProgrammeEligibilityService`.
- `CareerSelectionService` and existing saved-career APIs. The authenticated principal determines ownership; no student ID is accepted by the new APIs.
- `StudyPlanService`, `SavedCareerRoadmap`, existing completion storage, and the existing AI Tutor.
- Configured Gemini/OpenAI provider orchestration, provider retries/timeouts, backend entitlements, `AiUsageService`, and the existing 14-day trial configuration.

Existing migrations and entities were inspected. No additional table or migration was needed. Existing user-created untracked files were left intact.

## Frontend files

New:

- `frontend/src/components/student/career/CareerDevelopmentWorkspace.tsx`: shared workspace, six-tab navigation, catalogue/category exploration, career previews, explicit AI generation, research/history selection, shared goals, career cards, strengths, roadmap timeline, readiness tables, official programme evidence, shortlist/favorites/comparison controls, accessible native dialog.
- `frontend/src/components/student/career/career-development.css`: orange/navy visual treatment, white cards, grids, responsive breakpoints, focus styles, skeletons, timeline, comparison cards, readable tables, learning layouts.
- `frontend/src/services/careerIntelligenceService.ts`: generation/status/history/favorite API calls and types.
- `frontend/src/components/student/career/StudyPlans.test.tsx`: completion, goal isolation, saved plan reads, stale state, and tutor context tests.

Updated:

- `frontend/src/pages/student/StudentSectionPages.tsx`: mounts the new workspace while preserving legacy redirects.
- `frontend/src/pages/student/StudentCareerMatchPage.tsx`: mounts the same workspace for Career Match and retains assessment routing and its entitlement gate.
- `frontend/src/components/student/StudentSectionNavigation.tsx`: removes Career Guidance from the Career Explorer section and avoids duplicate navigation above the workspace. Unrelated guidance navigation remains.
- `frontend/src/components/student/career/StudyPlans.tsx`: personalized learning overview, actual completion progress, weekly modules, subject results, skill activities, resources, milestones, history, and tutor links.
- `frontend/src/pages/student/StudentFeaturePages.tsx`: preloads the existing AI Tutor question with topic, objective, grade, and supported subject. Opening a tutor link does not automatically make a paid request.
- `frontend/src/services/studyPlanService.ts`: receives the additive `stale` flag.
- `frontend/src/pages/student/StudentCareerMatchPage.test.tsx`: replaces expectations for the retired combined screen with six-page workflow tests.
- `frontend/src/pages/student/StudentSectionPages.test.tsx`: verifies the new canonical workspace destination.

Reusable components within the workspace include `Panel`, `Notice`, `Chips`, `ProgrammeCards`, `SelectedCareer`, and `CareerPreview`; learning continues through the existing `StudyPlans` component.

## Backend files and behavior

New:

- `CareerIntelligenceService`: ROADMAP, READINESS, and COMPARISON generations; bounded worker queue; authenticated evidence; selected/saved career validation; strict JSON validation; fingerprints; duplicate-request handling; existing quota reservation/finalization; timeouts/stale-job recovery; successful history; favorites in the existing profile store.
- `CareerIntelligenceController`: validates requests and enforces the appropriate existing entitlement per generation kind. History is filtered by currently permitted features.
- `CareerReadinessMetrics`: deterministic per-programme coverage and percentage-point gaps.
- `ProviderTokenUsage`: captures exact token counts when provider responses supply them, without logging prompts or credentials. Counts are logged by provider and retained on successful new intelligence jobs. Missing counts remain unavailable.

Updated:

- `CareerResearchJobService`: retains successful research history, exposes owner-specific history, and excludes generated outputs from input fingerprints so one career page does not invalidate another merely by saving a result.
- `CareerResearchController`: exposes research history.
- `CareerResearchReportBuilder`: distinguishes declared-interest alignment from alternatives based on other evidence.
- `CareerRoadmapService`: provides `studyEvidence` without another paid roadmap narrative generation.
- `StudyPlanService`: makes one plan AI call; sanitizes preferences sent to AI; includes available assessment context; validates complete structured plans; stores input snapshots and flags stale plans; reserves quota after idempotency checks; preserves earlier plans and completions.
- `StudentAccessPolicy`: keeps study-plan feature enforcement while moving its usage reservation after service-level deduplication; protects research-history routes with the existing matching entitlement.
- `GeminiService` / `OpenAiService`: capture supplied token usage metadata during response parsing.

No AI credentials are sent to the browser. No new paid provider was added.

## Endpoints

All new career intelligence paths support both `/api/student` and `/api/v1/student` prefixes:

| Method | Path | Responsibility |
| --- | --- | --- |
| POST | `/student/career-intelligence` | Start/cache a ROADMAP, READINESS, or COMPARISON generation using a UUID request key |
| GET | `/student/career-intelligence?kind=...&careerIds=...` | Read status and saved result; no provider call |
| GET | `/student/career-intelligence/history` | Read permitted, authenticated generation snapshots |
| GET | `/student/career-intelligence/favourites` | Read saved-career favorite flags |
| PUT | `/student/career-intelligence/favourites/{careerId}` | Change a favorite after saved-career ownership validation |
| GET | `/ai/career-research/history` | Read previous successful Discover/Career Match research; both existing API prefixes supported |

Existing career search, saved-career management, selected-career, study-plan, progress, tutor, institution, course, and funding endpoints are retained.

## Generation and persistence

Discover and Career Match share the existing asynchronous research engine and report. Discover presents exploration; Career Match presents reasons, strengths, and alternatives. New successful reports are retained in `careerResearchHistory`; earlier legacy current reports are retained on the next successful generation.

Career Path, Academic Readiness, and Saved Careers use dedicated kinds of the new shared service. Evidence and results are stored in existing versioned profile preferences under `careerIntelligence` and `careerIntelligenceHistory`. Favorites use `careerFavourites`. Requests are deduplicated while active and cached when their evidence fingerprint matches. Explicit refreshes can generate a new snapshot. Existing provider timeouts/retries/fallbacks are reused; interrupted jobs expire and release their reservation.

Learning Path reuses existing saved study-plan rows and completion arrays. New generations append history rather than replacing plans. Input fingerprints live under `studyPlanInputs`, and changed profile evidence makes a plan stale without removing completed activities. A duplicate successful request key returns its existing plan before reserving usage.

Saving, removing, favoriting, selecting, reading history, and recording completion do not call AI. AI generation remains an explicit user action. Usage is committed only for successful generation according to the existing reservation service.

## Scoring and official evidence

Career ordering remains interest-heavy catalogue correlation. Internal ranking weights are not displayed as match percentages. A calibrated numeric suitability score is **not implemented**; the UI provides qualitative alignment and explains why a percentage is unavailable.

Academic coverage is calculated separately for each qualification: equal-weight count of individually checked published conditions met, plus APS only where an explicit programme rule supports it. A percentage is withheld unless all relevant subjects have reviewed, comparable results, all statuses are known, no unchecked conditions remain, and the eligibility engine returns a supported determined status. The displayed score names its programme and is not an admission probability.

For comparable percentage requirements, gap = `max(0, required percentage - student percentage)`, in percentage points. Levels are not converted into percentages. Unknown or incompatible thresholds have no numerical gap. Institution cards retain verification status, source URL, last-verified date, missing requirements, and uncertainty. APS is displayed only for supported programme evidence. There is no Botswana-to-NSC conversion.

Controlled official-source research and cached programme information are reused. No general web crawler was introduced. Native admission-rule support beyond the existing verified systems remains limited; unsupported systems return insufficient information.

## Page acceptance

| Page | Implementation | Evidence / limits |
| --- | --- | --- |
| Discover | IMPLEMENTED; core behavior TESTED | Catalogue search, five categories, existing directories, AI research, save, details, shared goal. Exact visual parity unverified. |
| Career Match | PARTIALLY IMPLEMENTED; core behavior TESTED | Explicit AI research, saved reports, interest alignment, reasons, strengths, alternatives. Calibrated numeric suitability scores unavailable. |
| Career Path | IMPLEMENTED; core behavior TESTED | Background AI roadmap, collapsible timeline, shared goal, skills, considerations, verified programme cards, history. Career-specific imagery and visual parity need browser review. |
| Learning Path | IMPLEMENTED; core behavior TESTED | Existing AI plan generation, history, actual completion, stale input snapshots, subjects, activities, resource entry points, tutor context. Generation remains a synchronous endpoint with provider/client timeout handling; external resources are not individually curated for every module. |
| Academic Readiness | PARTIALLY IMPLEMENTED; supported logic TESTED | Deterministic eligibility, subject gaps, conditional coverage, official evidence, AI explanation, history. Coverage depends on verified records and comparable curricula; broader country-specific admission systems are not newly implemented. |
| Saved Careers | IMPLEMENTED; core behavior TESTED | Save/remove, search, favorites, primary goal, selection of two/three careers, personalized AI comparison and history. Existing qualitative match results are reused. |

All six pages have separate responsibilities. The standalone Career Guidance entry is removed only from Career Explorer navigation. Existing bookmarks and the optional psychometric route remain available.

## Validation

Final command outcomes and counts are recorded after verification below. Tests use mocked AI provider responses; live paid-AI tests are explicitly disabled. Environment-dependent PostgreSQL/Docker checks may be skipped and must not be interpreted as live database persistence proof.

Final results (2026-10-19):

- `npm run verify`: **exit 0**, UTF-8 validation passed, TypeScript passed, **30 test files / 214 tests passed**, production build passed.
- `mvn test` with live AI disabled: **exit 0 / BUILD SUCCESS**, **550 tests total: 516 passed, 34 skipped, 0 failures, 0 errors**.
- `git diff --check`: passed. Git reports normal LF-to-CRLF worktree notices for several edited files; no whitespace errors were reported.

Commands:

- Frontend: `npm run verify` (UTF-8 validation, TypeScript, Vitest, production build).
- Backend: `mvn test` with `EDURITE_LIVE_AI_TEST=false`.
- Source hygiene: `git diff --check`.

New backend tests cover intelligence schema validation, deduplication, cached reads, invalidation, quota refusal, provider failure, favorite ownership, controller validation/entitlements, unauthenticated and nonstudent API denial, deterministic readiness metrics, and token usage scopes. Existing academic eligibility, research, authentication, subscription, transcript, and roadmap tests remain in the suite.

Frontend tests cover six destinations, removal of the Guidance tab, explicit generation, disabled/loading states, catalogue goal selection, save without AI, category navigation, comparison selection, favorite writes, stale results, expandable saved timelines, actual learning completion, goal isolation, and tutor context.

## Remaining limits and configuration

- No browser surface was available; attempting the local page through the browser tool returned `Browser is not available`. Desktop/mobile visual QA and exact reference-image fidelity are **NOT TESTED**.
- Live configured-provider requests and authenticated end-to-end journeys against a running database are **NOT TESTED**. These require the existing AI credentials, a running backend/database, an authorized student test account, and fresh official source records. No new external service is required.
- PostgreSQL integration tests require their existing explicitly named disposable database variables or Docker. Production data must not be used to satisfy these checks.
- Institution/source coverage remains dependent on the existing registry and extraction accuracy. Unverified programmes, requirements, bursaries, or deadlines are not fabricated.
- AI prose is structurally validated and numerical/link restrictions are enforced for new narrative jobs, but semantic correctness still requires live evaluation with representative student profiles.
- The new worker queue is bounded and job snapshots are durable, but interrupted work is expired rather than resumed automatically after server restart.
- History uses existing JSON stores and is not paginated; a separate archival strategy may be needed at larger generation volumes.
- Existing production-build warnings about bundle size and Browserslist freshness remain.

The implementation is ready for integration/visual review, **not a verified production-ready acceptance claim**. Nothing was deployed.
