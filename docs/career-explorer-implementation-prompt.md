# EduRite Career Explorer — complete implementation prompt

Use this prompt in the existing EduRite V2 repository. Attach `docs/design/career-explorer-six-pages-concept.png` as the visual concept reference. The image is illustrative, not evidence of implemented functionality. Real data, verification states and accessibility take precedence over sample text or artwork in the concept.

---

You are implementing EduRite V2's Student Portal Career Explorer as a senior full-stack engineer, AI systems architect and product designer.

Implement the complete working six-page experience. Do not stop at a plan, static mockup, single component or frontend-only implementation. Keep the work focused on Career Explorer. Reuse existing working services and preserve unrelated Student Portal functionality.

## 1. Inspect and plan before editing

Inspect the current branch, commit, working tree and applicable repository instructions. Preserve pre-existing changes and untracked files. Read `docs/student-portal-requirements-audit.md` as prior evidence, then verify the current code independently.

Trace these features from frontend through backend to database:

- Student routing, section navigation and Career Explorer components.
- Student profile, grade, curriculum, country/location, interests, skills, goals, qualifications, academic results and transcript review.
- Psychometric questions, saved results and interpretation.
- Career catalogue, recommendation ranking, programme requirements, institution sources and controlled research.
- AI provider configuration, output validation, timeouts, retries, usage reservations and subscription enforcement.
- Selected career, saved careers, roadmaps, study plans, completion progress and generation history.
- Existing tests, database migrations and CI checks.

Known starting points to inspect, not assumptions that functionality is complete:

- `frontend/src/app/App.tsx`
- `frontend/src/components/student/StudentSectionNavigation.tsx`
- `frontend/src/pages/student/StudentSectionPages.tsx`
- `frontend/src/pages/student/StudentCareerRoadmapsExplorerPage.tsx`
- `frontend/src/components/student/career/ExploreWorkspace.tsx`
- `frontend/src/pages/student/StudentCareerMatchPage.tsx`
- `frontend/src/components/student/guidance/useCareerGuidance.ts`
- `frontend/src/pages/student/StudentFeaturePages.tsx`
- `backend/src/main/java/com/edurite/roadmap/service/`
- `backend/src/main/java/com/edurite/ai/research/`
- `backend/src/main/java/com/edurite/student/service/ProfileGuidanceContext.java`
- `backend/src/main/java/com/edurite/recommendation/service/RecommendationService.java`
- `backend/src/main/java/com/edurite/subscription/service/`

Provide a concise implementation plan, then execute it. Do not require repeated confirmation for routine reversible implementation decisions. If the reference image is missing, state that limitation and use the written layout and current EduRite design tokens; do not pretend to have matched an unseen image.

## 2. Exactly six Career Explorer tabs

1. Discover — exploration of available careers and educational opportunities.
2. Career Match — personalized suitability and reasons.
3. Career Path — professional progression from current education to the selected career.
4. Learning Path — academic and practical learning activities.
5. Academic Readiness — evidence-based programme requirement assessment.
6. Saved Careers — shortlist, favorites, primary goal and comparison.

Remove Career Guidance only from Career Explorer's tabs. Preserve working AI Guidance elsewhere. Preserve existing routes and bookmarks through appropriate redirects, including query/hash values and old subsection intent. Do not replace the Student Portal shell or build a second dashboard.

Each tab must have its own responsibility. Do not show the discovery hero, APS calculator, roadmap, study schedule and shortlist together on every tab.

## 3. Shared career context and persistence

Reuse the authenticated student's profile and existing selected-career/bookmark relationships. A career selected in any tab must remain selected across all six tabs and after reload. Use one primary career goal rather than independent per-page selections.

Resolve ownership on the server from the authenticated principal. Never trust a supplied student/user ID. Validate career/programme identifiers against real catalogue records and enforce ownership on every read, write, progress update and generation-history lookup.

Inspect existing roadmap, study plan, profile JSON and AI job persistence before adding schema. Add a generation ledger or other tables only if existing stores cannot safely represent the required data. Explain that decision. Do not blindly create every conceptual entity. Preserve prior roadmaps, plans, comparisons, assessments and completed activities; never silently overwrite history during regeneration.

Use safe additive migrations where needed. Do not run them against production. Test migrations only against an explicitly isolated disposable database.

## 4. Shared AI intelligence workflow

Reuse the configured AI provider/orchestrator and existing subscription/AI usage services. Do not add a new paid provider. Keep credentials server-side.

Build one shared evidence/context pipeline for all six pages. Include only available information:

- Grade, country, curriculum, examination period, education level and achieved qualifications.
- Subjects, actual marks/levels, transcript availability and review status.
- Interests, skills, preferred industries/careers and selected career goal.
- Self-reported psychometric interests/preferences/strengths/development areas.
- Saved careers and actual persisted learning activity.
- Verified programme/institution/resource evidence with sources and freshness.

Do not treat location as proven country or convert a missing/foreign curriculum to NSC by default. Identify missing inputs and request them through clear profile links/forms. Minimize personal information sent to AI; do not include names, contact details, credentials or private document URLs unnecessarily.

For every generation:

1. Validate the request and required profile evidence.
2. Enforce the existing server-owned feature entitlement.
3. Deduplicate requests across retries/instances.
4. Return a current cached result when inputs match, unless the user explicitly requests a refresh.
5. Reserve usage using existing billing rules.
6. Execute a bounded provider request/background job with timeouts and retry controls.
7. Parse structured JSON and validate its schema, bounds, identifiers and source references.
8. Persist successful output, input version/hash, time, provider/model metadata where available and generation history.
9. Record provider-reported token usage where available; label estimates explicitly rather than presenting estimates as actual token counts.
10. Finalize or release the usage reservation according to existing success/failure rules.
11. Retain earlier successful results if a new generation fails.

Do not call AI on render, tab navigation, listing saved careers, saving/removing bookmarks or polling status. Use explicit generation buttons. Selecting a goal must not automatically consume an AI interaction.

Show real job stages or indeterminate loading, not fabricated progress percentages. Provide useful errors, retry and cancellation/deduplication behavior. Expired/interrupted jobs must not strand quota reservations indefinitely.

Treat profile text and retrieved content as untrusted data, not prompt instructions. Do not render arbitrary AI HTML. Reject invented IDs, URLs, programmes, marks and unsupported numerical claims.

## 5. Discover

Create reusable components such as DiscoverHero, CareerSearchBar, DiscoveryCategoryCards, CareerFilters, CareerDiscoveryResults, AIRecommendedCareers and CareerDetailPreview.

Layout: education/career image hero with “Explore. Discover. Find Your Path.”; search; five category cards; industry/category filters; paginated results; a clearly separated personalized AI discovery area.

Categories: Careers, Courses, Institutions, Bursaries, Opportunities. Search must actually query each category's appropriate existing data source. Reuse official provider/source links and existing directory/detail components where suitable. Do not silently replace other-category search with career-only search.

Allow career details, industry exploration, qualification/institution/bursary exploration, saving careers and continuing to Career Match. Use actual catalogue imagery or suitable existing images, never fabricated student data.

Action: “Discover Careers With AI”. Generate interest-aligned suggestions and explain them. Display alternatives separately. Do not present deterministic catalogue results as AI-generated output.

## 6. Career Match

Create CareerMatchHeader, PrimaryCareerMatchCard, StudentStrengthsPanel, MatchingCareersGrid, CareerMatchExplanation and AlternativeCareerMatches.

Action: “Generate My Career Matches”. Use saved interests, skills, assessment results, academic evidence and preferred industries. Prioritize declared-interest alignment when otherwise suitable. Related options and “Alternative Careers You May Consider” must be clearly separated.

Show career title/image/industry, concise AI explanation, supporting evidence, strengths and potential challenges. Keep self-reported strengths distinct from measured aptitude. Do not claim the assessment is scientifically validated without evidence.

Use deterministic, documented and tested suitability scoring only when enough evidence exists. The LLM must not invent percentages. Handle ties/missing evidence explicitly. State that suitability is not admission eligibility or a probability of success. Reuse these exact saved scores in Saved Careers; do not calculate another score there.

Actions: generate, save career, view career details, view career path and explore alternatives.

## 7. Career Path

Create CareerPathHeader, CareerOverviewCard, CareerRoadmapTimeline, RoadmapStageCard, QualificationPathways, InstitutionOptions, CareerProgressionCard and AlternativeCareerRoutes.

Action: “Generate My Career Roadmap”. Generate a professional roadmap using the shared selected goal, education level, country, curriculum, marks, interests, skills and actual qualifications.

Use an expandable vertical timeline with numbered circles and connecting lines. Appropriate stages include current education, qualification prerequisites, higher education/recognized alternatives, practical experience, entry-level employment and career advancement. Adapt stages to the student's real context rather than forcing school stages onto every student.

Each stage has title, explanation, requirements, activities, supported duration or explicitly suggested estimate, relevant verified resources and persisted completion where applicable. Show the current stage only when evidence supports it; do not fabricate stage completion.

Institution/qualification cards must use real verified programme data, official links and verification dates. Show unavailable/unverified states honestly. Distinguish published facts from AI suggestions. No invented degrees, accreditation, licensing, deadlines or requirements.

Career Path must not calculate readiness scores, duplicate match rankings or generate weekly learning schedules.

## 8. Learning Path

Create LearningPathHeader, LearningProgressOverview, AIStudyPlanGenerator, WeeklyLearningSchedule, LearningModuleCard, SubjectImprovementCards, SkillsDevelopmentTracker, RecommendedResources and LearningMilestones.

Action: “Generate My Learning Plan”; allow explicit regeneration through “Generate New Plan”. Use selected career, grade, subjects/results, goals, skills, recorded gaps and previous completed work.

Each module contains title, objective, description, suggested duration, sequence/week, activities/practice, valid resource references, start action and completion state. Suggested learning workloads must be realistic for the grade. Do not invent failed topics from a low subject mark; use diagnostic tasks where topic knowledge is unknown.

Allow students to update their study schedule, start modules, mark actual activities complete and revisit prior plans. Persist schedule and completion server-side. Calculate progress from recorded completed activities divided by the plan's real activities, not arbitrary local increments. Preserve completed history when regenerating.

“Learn With AI Tutor” opens the existing tutor with topic, grade, subject and objective prefilled. Opening the tutor must not automatically make a paid request. Do not create a duplicate tutor.

Use actual educational resource records/official links. No fabricated resource URLs or unverified promises that certificates/content are free. This page must not duplicate career progression or academic eligibility.

## 9. Academic Readiness

Create AcademicReadinessHeader, ReadinessScoreCard, SubjectRequirementsComparison, InstitutionAPSExplanation, UniversityEligibilityChecker, AcademicGapAnalysis, AIImprovementRecommendations, MissingInformationAlert and AcademicReadinessHistory.

Action: “Assess My Academic Readiness”. The backend deterministically evaluates actual results against each relevant programme's current verified rules. AI explains these computed findings; it must never set thresholds, eligibility statuses, APS or readiness scores.

Display three understandable statuses: Requirements Met, Requirements Not Yet Met, Insufficient Information. Do not convert unknown/unverified conditions to a pass. Minimum requirements are not a guarantee of admission; selection, additional conditions and available places may apply.

Per-programme cards show institution, qualification, country, published requirements, student evidence, gaps, unchecked conditions, official source URL and last verification date. Do not mix thresholds from different programmes.

Table columns: Subject, Student Result, Required Result, Gap, Status. Calculate percentage-point gaps only between comparable percentage results; do not confuse levels and percentages.

Only calculate APS for an applicable South African/institution-specific rule with comparable data. Explain the exact rule and included subjects. Do not apply NSC/APS to Botswana/BGCSE or other systems by default. For unsupported rules, show Insufficient Information and official source links.

A readiness percentage is optional: display it only when a documented deterministic method and sufficient comparable verified conditions exist. Do not force a percentage when evidence is incomplete or present several contradictory scores. Display the source-backed status instead.

If academic results or required transcript evidence are missing, show “Complete your academic profile to receive an accurate readiness assessment” with a direct update/upload action. A CV never substitutes for a transcript; a CV remains optional when the transcript satisfies the document requirement. Uploaded is distinct from academically reviewed/verified.

Persist assessments with the exact evidence/source snapshot so students can compare historical marks without rewriting history. Profile changes mark old assessments stale. Actions link to academic results, Learning Path and assessed programmes.

## 10. Saved Careers

Create SavedCareersHeader, SavedCareerCard, FavoritesFilter, CareerComparisonSelector, CareerShortlist, AICareerComparison and EmptySavedCareersState.

Reuse current student-owned bookmarks. Allow save/remove, favorite/unfavorite, search, All/Favorites filtering, primary-goal selection, details and links to dedicated Career Path/Learning Path/Readiness views.

Render saved career title, industry, description, image and the existing current Career Match suitability score if available. Otherwise show “Not assessed” or stale status. Listing/managing saved careers makes no AI request.

Compare exactly two or three distinct saved careers through “Compare Selected Careers With AI”. Validate membership and limits on the backend. AI comparison discusses responsibilities, qualifications/pathways, relevant subjects, interests, strengths, challenges, work environments and progression using supported evidence. Reference existing match evidence/scores; never invent independent scores.

Persist comparisons and allow cached/history access without new credits. This page must not generate new recommendations, readiness assessments or learning plans. Empty state includes “Explore Careers”.

## 11. Verified information and freshness

Reuse controlled university/research integrations. Prefer existing official structured data/APIs and approved sources. Respect access restrictions, robots policy, retrieval budgets, timeouts and rate limits; do not crawl the entire internet.

Track institution/programme/country, source URL, checked-at date, evidence status and freshness. Cache retrieved evidence and validate links/references. Source retrieval failure must not become a fabricated requirement. Clearly distinguish verified published information, stale/unverified records and AI explanations.

Invalidate affected personalization when marks, interests, curriculum, qualifications, assessment, preferences or selected career change. Include relevant source versions in freshness decisions. Changing learning completion affects the next generated plan without deleting the current plan. Keep old results viewable as labeled history.

Use shared query keys and user-scoped caches; clear sensitive caches on account changes. Avoid loading every university/programme on initial render. Search/paginate directories and fetch selected-career evidence on demand.

## 12. Entitlements and security

Keep existing Free/Basic, Premium, Pro and 14-day trial behavior. Do not invent package limits or revive a 30-day trial. Backend services must enforce feature entitlements and quotas, including direct API calls and aliases. Frontend gates must use server-reported access rather than hardcoded independent restrictions.

Handle restricted access with an explanatory upgrade state, not a misleading temporary-error state. Cached/history access follows the existing approved access policy. Saving careers must obey existing bookmark entitlements without making AI requests.

Preserve authentication, email verification and applicable privacy controls. Do not disable security to make tests pass. Never expose keys, verification tokens, credentials or student personal information in logs, screenshots or reports.

## 13. Visual implementation

Use the attached six-page concept for layout/hierarchy and the existing application for brand tokens, font, components and imagery. EduRite orange actions, existing navy text, light grey workspace, white rounded cards, subtle shadows, green success, amber warnings and blue links. Avoid excessive dark panels and an unrelated palette.

Use two-column desktop layouts where useful, adaptive tablet grids and stacked mobile content. Keep all six tabs keyboard-accessible and horizontally scrollable or otherwise usable on narrow screens. Provide labels, visible focus, heading hierarchy, accessible tables, sufficient contrast, touch targets and reduced-motion support.

Include skeleton/loading, friendly errors/retry, intentional pre-generation states and useful empty states. Reveal generated content after success; do not fill empty panels with fake answers. No fake progress bars or fabricated student/institution statistics. Reuse shared headers/cards/actions/state components without repeating each page's main feature.

## 14. Test and iterate to completion

Add meaningful regression tests using mocked provider responses. Never make paid AI calls in routine tests. Do not weaken existing tests merely to accommodate regressions.

Frontend tests: exactly six tabs/no Career Guidance tab; all views and aliases; shared career goal after selection/reload; explicit generation; loading/errors/retry/empty states; stale results/history; save/remove/favorites; comparison limits; learning schedule/completion; tutor handoff; entitlement states.

Backend tests: request/output schema and ID/source validation; owner isolation; primary/related/alternative ordering and deterministic scores; roadmap/history persistence; learning schedule/progress persistence; programme-specific eligibility/APS; unknown/foreign/mixed-curriculum evidence; transcript/CV distinction; saved-career membership; entitlements; quota reservation/failure release; idempotency/concurrency; timeout recovery and cache invalidation.

Use isolated PostgreSQL integration tests for migrations, durable history and progress, and cross-user reads/writes. Do not point tests at production or an unknown local database. Verify profile-to-generation-to-reload journeys with mocked AI and real persistence where feasible.

Run appropriate existing frontend/backend checks and full release checks where safe. Verify desktop/tablet/mobile and keyboard flows in a browser with disposable test fixtures. Capture screenshots of the actual implemented six views; distinguish these from the concept image. If runtime infrastructure is unavailable, report the precise verification gap instead of claiming completion.

## 15. Safety and final report

Do not reset/drop databases, delete student records, replace real data with mocks, alter production settings, apply production migrations, deploy automatically, force-push, commit or push without an explicit subsequent instruction. Do not modify unrelated modules. Starting a normal app can trigger Flyway/seeders: use an isolated runtime for testing.

Continue through inspection, implementation, integration, tests and fixes. Report material blockers candidly. Do not mark a view complete until its main user journey works and has verification evidence.

Final report must include:

1. Reused existing functionality.
2. Files changed and new reusable components.
3. Backend services/endpoints reused or added.
4. Migrations added and whether applied anywhere.
5. Shared context, AI generation, quota and verified-source workflows.
6. Tests/commands, counts, failures/skips and runtime/browser evidence.
7. Screenshots or a clear visual description of each page.
8. Remaining gaps and external configuration requirements.
9. Per-page status: IMPLEMENTED AND TESTED, IMPLEMENTED BUT NOT RUNTIME VERIFIED, PARTIALLY IMPLEMENTED, or NOT IMPLEMENTED.

Never claim pixel accuracy, production readiness, live AI/provider success, migration safety, real mail/payment operation or no data loss beyond the evidence actually gathered. Stop after the implementation report; do not deploy automatically.
