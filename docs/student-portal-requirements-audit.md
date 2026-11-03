# EduRite V2 — Student Portal requirements audit

Audit date: 19 October 2026. Scope: repository inspection and existing isolated checks only. No implementation, migration, deployment, production access, environment changes, commit or push was performed.

## Baseline and interpretation

- Branch: `main`; HEAD: `a6c917ed45cdff277630607e4d908255437391b7`.
- The working tree initially contained two untracked files: `backend/src/test/java/com/edurite/ai/university/UniversityRegistryBindingTest.java` and `docs/university-intelligence-inspection.md`. They were left untouched. Their existence is not evidence of committed or deployed functionality.
- No `AGENTS.md` was found by the repository file search. No sub-agents were used.
- The only authored file is this report. Test tools may update ignored local build/cache artifacts.
- AWS deployment is acknowledged, but its running revision, applied schema, actual student records, SES account configuration, payment provider settings and persistent volume contents were not inspected. Source findings must not be read as production certification.
- Status is one mutually exclusive overall assessment per requirement. **FULLY IMPLEMENTED** means sufficient source tracing and existing checks support the requested scope; it does not certify AWS operation. **PARTIALLY IMPLEMENTED** means a concrete requirement is missing despite working portions. **IMPLEMENTED BUT BROKEN** means a demonstrated contradiction or defect in an existing implementation. **CANNOT VERIFY WITHOUT RUNTIME TESTING** is used when the remaining decisive issue is operational. Runtime follow-ups also apply to partial/broken features.
- Priority: P0 security/data protection/critical behavior; P1 functional improvement; P2 navigation/presentation. Complexity estimates are relative, not delivery commitments.

## Requirement register

| # | Requirement | Status | Evidence | Missing Work | Priority |
|---|-------------|--------|----------|--------------|----------|
| 1 | Profile navigation | PARTIALLY IMPLEMENTED | `StudentProfileView.tsx:69–94,112,117`: Overview tab and shared Save Profile exist | Explicit save-and-return/cancel behavior; interaction/mobile verification | P2 |
| 2 | Complete FET subjects | PARTIALLY IMPLEMENTED | `StudentSubjectCatalogue.java:16`; V46 and V73; grade validation in `StudentService.java:1046,1128` | Source-controlled curriculum reconciliation, curriculum-specific selection and live catalogue verification | P1 |
| 3 | Qualifications duplication | FULLY IMPLEMENTED | `StudentProfileView.tsx:108,113`; `App.tsx` qualifications alias; one persisted profile field | Preserve one editor and add interaction regression coverage | P2 |
| 4 | 14-day trial | CANNOT VERIFY WITHOUT RUNTIME TESTING | `SubscriptionService.java:149–174`; `StudentPlanAccessService.java:103–109`; V71/V75 | Verify deployed revision, historical dates and provider settings; reconcile contradictory pricing copy | P1 |
| 5 | Account settings location | FULLY IMPLEMENTED | `StudentAppShell.tsx:30`; `StudentPages.tsx:2964`; `/student/settings/password` | Browser regression verification; no relocation required | P2 |
| 6 | Transcript upload completeness | IMPLEMENTED BUT BROKEN | Backend transcript-only score versus `StudentProfileView.tsx:67` and `StudentPages.tsx:931` requiring/scoring CV | Share document-complete rule; verify immediate display refresh and storage durability | P1 |
| 7 | Interest-first career matching | PARTIALLY IMPLEMENTED | `RecommendationService.java:62–100`: real profile text correlations | Explicit primary/related/alternative tiers, meaningful eligibility and enhanced plan differentiation | P1 |
| 8 | Psychometric instructions | PARTIALLY IMPLEMENTED | `StudentAssessment.tsx:34–60`; V74 has 24 self-report statements | Time estimate, fuller scale/submission guidance, accessible runtime QA and assessment content review | P1 |
| 9 | Psychometric results navigation | PARTIALLY IMPLEMENTED | `StudentAssessment.tsx:28–31,61–80`; `PsychometricService.java` saves answers/results/history | Navigable results destination, categories and actionable explanations | P1 |
| 10 | Dashboard study recommendations | PARTIALLY IMPLEMENTED | `StudentDashboard.tsx:45,55,85` and `StudentSectionPages.tsx:25–40` share `/recommendations/me` | Align with richer research/roadmap eligibility and qualification evidence | P1 |
| 11 | AI Guidance accessibility | PARTIALLY IMPLEMENTED | Career Match navigation; `StudentCareerMatchPage.tsx:333–420`; durable research job and source retrieval | Clearer naming, semantic accuracy assurance and operational integration verification | P1 |
| 12 | Learning resources | PARTIALLY IMPLEMENTED | `StudentPages.tsx:1544–2404`; `LearningCentreService.java:85–149` | Pathway alignment, trustworthy availability metadata, durable activity and download semantics | P1 |
| 13 | Study Options presentation | PARTIALLY IMPLEMENTED | `StudentSectionPages.tsx:25–40` puts recommendations first; separate saved research tab | Put institution/requirements/eligibility/reasons together in default personalized section | P1 |
| 14 | Institutions consolidation | FULLY IMPLEMENTED | `App.tsx:178,185,193–194`; Study Options dispatch retains directory/applications/details | Preserve compatibility and saved draft behavior; no deletion required | P2 |
| 15 | Automatic roadmap population | PARTIALLY IMPLEMENTED | `StudentCareerRoadmapsExplorerPage.tsx:88–104`; `CareerRoadmapService.java:131–150`; shared context | Qualifications/education-level integration; completion-triggered initialization and consistent match selection | P1 |
| 16 | Progress and goals consolidation | PARTIALLY IMPLEMENTED | Dashboard widgets at `StudentDashboard.tsx:75,97,106`; `App.tsx:180–181,189` | Preserve old progress subsections/deep links and meaningful goal focus | P2 |
| 17 | Sticky navigation and sidebar hover | PARTIALLY IMPLEMENTED | `student-shell.css:3,24–40`; `StudentAppShell.tsx:52–87` | Desktop hover reveal; browser/keyboard/touch/sticky acceptance tests | P2 |
| 18 | UI consistency | PARTIALLY IMPLEMENTED | Shared shell and primitives, but legacy Tailwind pages and several CSS systems coexist | Reusable typography/card/form/state system and responsive visual QA | P2 |
| 19 | Email verification and POPIA | PARTIALLY IMPLEMENTED | SES registration call and verification flag enforced; consent is registration-only; V72 preserves existing accounts | Applicable consent/notice eligibility policy, legacy-account handling and child-data safeguards | P0 |

Totals: **3 fully implemented; 14 partially implemented; 0 not implemented; 1 implemented but broken; 1 cannot verify without runtime testing.** No entire requirement is absent, although individual required capabilities are missing.

## Repository architecture and route inventory

The frontend is React 18/TypeScript with Vite, React Router 6, Axios, TanStack Query and Tailwind. `frontend/src/main.tsx` mounts providers and `frontend/src/app/App.tsx` owns routing. The Student Portal has one `RequireAuth` → `RequireRole(STUDENT)` → `StudentAppShell` tree. Pages dispatch large feature modules through `StudentSectionPages.tsx`; `StudentPages.tsx` still holds profile, learning, subscription and account functionality. More recent components live under `components/student/{dashboard,profile,guidance,career,explore}`. Several feature barrel directories are organizational exports, not proof of independent implementations.

Backend: Spring Boot 3.5.13/Java 21 modular monolith using Spring Security/JWT, JPA/PostgreSQL, Flyway, Redis caching and provider adapters. Student services generally resolve the principal to `users.id`, then `students.user_id`; the student/profile ID differs from the user ID. APIs commonly support both `/api/v1/...` and `/api/...`. `frontend/src/services/apiClient.ts` provides the shared HTTP client. `ai-service/` contains only `.gitkeep`; the current AI implementation is in the Java backend, not a separate functioning Python service.

All student route declarations are in `frontend/src/app/App.tsx`, approximately lines 140–201. Prefix every path below with `/student/` unless stated otherwise:

| Route group | Direct routes and redirects |
|---|---|
| Root/dashboard | `/student` → dashboard; `dashboard`; `progress` → dashboard; `goals` → dashboard?section=goals; `rewards` and `progress/rewards` → dashboard?section=rewards |
| Profile/documents | `profile`; `documents`; `academic-profile` → profile?section=academic; `qualifications`, `experience` → profile?section=career; `my-school` → profile?section=school; `cv-builder`, `profile/cv` → profile?section=cv |
| Career/guidance | `career-match`; `career-guidance` → component redirect to career-match; `ai-guidance`, `recommendations/careers`, `career-explorer/match` → career-match; `careers`, `explore` → career-explorer; `careers/:id` detail; `career-explorer`; `career-roadmaps` → career-explorer?section=career-path; `career-explorer/interests` → career-explorer?section=interests → assessment; `psychometric`, `psychometric-test` → career-match?step=assessment |
| Study/institutions | `study-options`; `institutions` → study-options; `universities`, `institutions/universities` → study-options?section=universities; `colleges-tvets`, `institutions/colleges-tvets` → study-options?section=colleges-tvets; `university-applications`, `institutions/applications` → study-options?section=applications; `universities/:slug/programmes`; `universities/:slug/admission-requirements` |
| Funding | `funding`; `saved`, `opportunities` → funding?section=opportunities; `applications`, `bursaries` → funding?section=bursaries; `scholarships`, `scholarship-assistant`, `funding/scholarships` → funding?section=scholarships; `recommendations/bursaries`, `funding/matches` → funding?section=matches; `funding/saved` → funding?section=saved; `funding/applications` → funding?section=applications |
| Learning | `learning`; `ai-tutor`, `interview-prep`, `learning/tutor` → learning?section=tutor; `learning-centre` → learning?section=centre |
| Account/other | `notifications`, `subscription`, `settings`, `settings/password`, `messages`; `*` shows student not-found |

`frontend/src/routes/StudentRedirect.tsx:4–19` preserves query/hash values, overriding destination section parameters. Legacy explore categories also dispatch to Study Options/Funding. `/account/change-password` sends students to student settings/password. Public `/institutions/:id`, `/courses/:id`, `/pricing`, `/privacy-policy`, `/verify-email` and authentication routes remain separate and may be linked from student pages.

Sidebar entries: Dashboard, My Profile, Documents, Career Guidance, Career Explorer, Study Options, Bursaries & Funding, Learning Resources, Career Match, Account Settings, Messages. There are no separate sidebar Institutions/My Progress/My Goals entries. Career Guidance and Career Match currently lead to the same experience; “Ask EduRite AI” leads to the tutor.

### Database evidence boundaries

Migrations run through V83 in source; their presence does not prove AWS applied them. Relevant storage includes:

- V1 baseline: `users`, `students`, `student_subjects`, `student_qualifications`, `student_experiences`, `student_documents`, `careers`, `institutions`, `courses`, `recommendations`, `subscriptions`, `payments`.
- V3 extensions and V29 academic structure: active profile fields/subject achievement JSON. `StudentProfile.java` maps to `students`, including text lists for qualifications/skills/interests and JSON for results/preferences/history. Legacy normalized tables are not automatically the active write path.
- V5 settings; V13 consent/preferences/psychometric submissions/learning resources/outcome mappings/points/pricing; V14 and V32 question-based assessment attempts/answers/results; V17 saved profile versions; V18 consent flag.
- V33 CV/tutor/university application/roadmap modules; V35/V36 trial fields; V46 subject catalogue; V56 saved roadmaps and programme requirements; V62 learning aggregation; V63 university information; V70 entitlements/AI usage; V71 trial backfill; V72 verification/transcript history/versioning; V73 subject expansion; V74 assessment v2; V75 free Basic after trial; V77/V79 admission metadata; V78 study plan history; V80 subscription management; V81/V82 password recovery; V83 crawl evidence.
- `backend/src/main/java/com/edurite/upload/service/StorageService.java` stores bytes on the filesystem and returns `storage://` identifiers. PostgreSQL stores references/history, not those file bytes. A table named `student_documents` is not proof that uploads use it.

## Detailed requirement findings

### 01 — Profile navigation

**A. Current implementation.** Skills/interests share `/student/profile?section=interests`. Overview and section tabs remain visible. Save calls the profile mutation, updates `['me']`, syncs auth profile flags and invalidates derived queries; persisted values remain available after returning to Overview. Save leaves the interests section selected. There is no dedicated Cancel/discard control or Save and return action for these fields. Back to overview exists specifically for the personal editor. Leaving with unsaved edits is not guarded.

**B. Frontend.** `frontend/src/components/student/profile/StudentProfileView.tsx:46–94,112,117`; `frontend/src/pages/student/StudentPages.tsx:701–714,778–802,1209–1226`; `frontend/src/services/studentService.ts:28–30`; profile tabs CSS in `components/student/profile/student-profile.css`.

**C. Backend.** `backend/src/main/java/com/edurite/student/controller/StudentController.java` GET/PUT `/profile`; `student/service/StudentService.java:191–232` writes interests and skills using the authenticated student.

**D. Database.** `students.interests`, `students.skills`, `students.career_goals`; V1/V3. Saved versions use V17 `student_saved_profiles`.

**E. Tests.** `frontend/src/components/student/profile/StudentProfileView.test.tsx` checks reachable sections via static rendering, not click/save/cancel. `backend/src/test/java/com/edurite/student/StudentServiceTest.java` exercises profile writes.

**F. Missing.** Explicit cancel/return interaction and proof on narrow screens. The reported inability to return is not reproduced by static inspection: a working navigation path exists.

**G. Recommendation.** Keep the shared editor; provide clear return/cancel semantics with dirty-state handling and retain successful saves. Verify tab navigation, browser Back and error retry in a real session.

**H. Complexity:** low. **I. Dependencies:** shared form state/query invalidation. **J. Risks:** discarding unsaved edits or saving unrelated fields when changing tabs.

### 02 — Complete FET subject list

**A. Current implementation.** The student catalogue reads active Senior/FET rows from `subject_catalogue`; display names include language level. V73 expands named official language options, SASL Home Language, French/Mandarin additional language options and specialist FET subjects. Earlier V46 supplies the wider nonlanguage catalogue. Frontend filters by grade phase and keeps existing entered subjects visible. Backend canonicalizes aliases and rejects subjects outside the selected phase when a nonempty catalogue is available. Subject marks and context are persisted. Curriculum labels exist on results, but selection/validation is still driven by South African grade phase rather than a curriculum registry. A student with a different curriculum may have a real subject rejected; missing catalogue rows cannot be repaired merely by typing into the UI.

**B. Frontend.** `frontend/src/hooks/useSubjectCatalogue.ts:1–6`; `frontend/src/pages/student/StudentPages.tsx:677,864–866,1020–1045`; `frontend/src/components/student/career/SubjectEditor.tsx`; `frontend/src/pages/student/academicResults.ts`.

**C. Backend.** `backend/src/main/java/com/edurite/student/service/StudentSubjectCatalogue.java:14–40`; `student/controller/StudentSubjectController.java`; `student/service/StudentService.java:1046–1074,1128–1143`.

**D. Database.** `subject_catalogue`, V46 and V73; `students.selected_grade` and `subject_achievements_json`, V29. Language metadata includes phase, grade range, language flag and language level.

**E. Tests.** `StudentServiceTest.java` covers named language canonicalization/subject validation; `AcademicProfilePersistenceIntegrationTest.java` exists but was not run. No exhaustive source-to-catalogue reconciliation test was found.

**F. Missing.** A complete, approved, versioned subject-code comparison against the live seeded rows; explicit supported curricula and language-level combinations; school offering distinctions. The V73 comment naming DBE alone does not establish completeness.

**G. Recommendation.** Reconcile the combined catalogue against the [DBE CAPS FET source](https://www.education.gov.za/Curriculum/CurriculumAssessmentPolicyStatements%28CAPS%29/CAPSFET.aspx), associated policy amendments and NSC programme/promotion policy. The official page separates language levels and specialist subjects. Obtain the relevant assessment authority's catalogue for each additional supported curriculum. Do not infer a universal subject list from language names or a UI label. This audit does not certify every seeded subject or propose invented replacements.

**H. Complexity:** medium. **I. Dependencies:** curriculum scope, authoritative catalogue and applied migrations. **J. Risks:** rejecting historical names, duplicate aliases, changing verified results or falsely converting non-NSC grades.

### 03 — Duplicated qualifications

**A. Current implementation.** One profile qualifications list is managed under Career Aspirations. Overview combines a short summary of career goals, qualifications and experience; Academic Details manages qualification level and subjects, which are distinct fields. `/student/qualifications` redirects to the same career section. Dashboard has no duplicate qualifications editor. CV Builder's separate education text is CV content, not a second profile qualifications management interface; it can nevertheless diverge from profile information.

**B. Frontend.** `frontend/src/components/student/profile/StudentProfileView.tsx:60,108,113`; `frontend/src/pages/student/StudentPages.tsx:726–731,764–769,1012`; `frontend/src/pages/student/StudentFeaturePages.tsx:52,88`; `frontend/src/app/App.tsx` qualifications/experience redirects.

**C. Backend.** `backend/src/main/java/com/edurite/student/service/StudentService.java:222–228`; `student/entity/StudentProfile.java`; separate CV service under `com/edurite/cv`.

**D. Database.** Active profile qualifications are `students.qualifications` text; V1 legacy `student_qualifications` must not be mistaken for the actual editor path. V33 `student_cvs.education` serves CV authoring.

**E. Tests.** `StudentProfileView.test.tsx`, `StudentSectionPages.test.tsx`, `studentFeatureParity.test.ts`, `StudentServiceTest.java` support the shared route/write structure; no dedicated count-of-editors interaction test.

**F. Missing.** No required consolidation remains in the current routed profile. CV/profile synchronization is a separate enhancement.

**G. Recommendation.** Retain one editor and concise summaries; make labels distinguish achieved qualifications, qualification level and programme eligibility. Add a focused regression check when modifying these sections.

**H. Complexity:** low/no required relocation. **I. Dependencies:** profile/CV field semantics. **J. Risks:** deleting legitimate CV education or confusing recommended qualifications with achieved ones.

### 04 — 14-day trial

**A. Current implementation.** Current backend initializes a one-time trial from account creation and ends it after 14 days. Effective access clamps stored expiry to start + 14 days, uses an exclusive expiry boundary and awards Premium during the trial. After expiry Basic remains free. V71 includes an existing-account backfill; V75 changes Basic pricing semantics. Paid records/admin overrides/testing grants have distinct behavior. These are source behaviors, not evidence of AWS state.

**B. Frontend.** `frontend/src/features/subscriptions/access.tsx:63–79`; `frontend/src/pages/student/StudentPages.tsx:2908–2958`; `frontend/src/pages/public/AuthPages.tsx:1057,1455`; `frontend/src/lib/pricing.ts`; public pricing in `pages/public/PublicPages.tsx`.

**C. Backend.** `backend/src/main/java/com/edurite/subscription/service/SubscriptionService.java:149–174,795–807`; `StudentPlanAccessService.java:31–56,94–109`; `EntitlementController.java:30–46`; payment adapters under `subscription/payment`; notification services under `notification`.

**D. Database.** `subscriptions`, `pricing_plans`, `payments`; V35/V36 introduce trial timestamps; V71 caps/backfills historical free subscriptions; V75 changes Basic to FREE. Existing dates and migration application require read-only runtime evidence.

**E. Tests.** `StudentPlanAccessServiceTest.java` and `SubscriptionServiceTest.java` passed; `TrialMigrationTest.java` was skipped because its isolated PostgreSQL prerequisite was unavailable. `frontend/src/features/subscriptions/access.test.tsx` passed.

**F. Missing/30-day inventory.** No active **30-day trial duration** was found in searched application code, configuration, migrations, deployment files or frontend source. `30 AI interactions per month` in V70 is an allowance, not a trial; `plusDays(30)` in university deadline logic and school analytics is unrelated. No trial-duration default was found in V35/V36, only flags/timestamps. Provider-side settings and production records were not accessible. Frontend still labels Basic as `Free Trial` and `/14 days only` while backend/V75 provide ongoing free Basic; the expired-trial screen also has obsolete paid-plan wording. No dedicated trial-start/expiry email delivery flow was established from notification scheduler inspection. Do not assume subscription reminder code proves those emails exist.

**G. Recommendation.** Before any change, inspect deployed image/commit, Flyway history, timestamp-only aggregates for historical trials, grants and payment-provider trial configuration. Reconcile pricing/expiry text with the approved Premium-trial/free-Basic policy. Do not rewrite historical migrations or shorten subscriptions during an audit.

**H. Complexity:** low for copy, medium for audited historical reconciliation. **I. Dependencies:** product policy, AWS/provider read-only evidence, dedicated test database. **J. Risks:** resetting/regranting trials, reducing paid access, conflating billing periods with trial length.

### 05 — Account Settings location

**A. Current implementation.** Account Settings is a standalone sidebar/account-menu destination. It contains notification settings, password/subscription/profile links and account deactivation controls. Documents displays uploads and saved profile versions. Historical profile `settings` tab aliases resolve to Documents, but do not mount Account Settings there.

**B. Frontend.** `frontend/src/components/student/StudentAppShell.tsx:30,105`; `frontend/src/pages/student/StudentPages.tsx:2964–3015`; `frontend/src/pages/account/AccountPages.tsx`; `frontend/src/components/student/profile/StudentProfileView.tsx:47–48,115`.

**C. Backend.** `backend/src/main/java/com/edurite/student/controller/StudentController.java` GET/PUT settings; `student/service/StudentService.java` settings accessors; `account/controller/AccountController.java`, `account/service/AccountService.java` password/deactivation.

**D. Database.** Student notification flags (V5), users/account deletion records (V13), token version revocation support (V82).

**E. Tests.** `AccountServiceTest.java` passed; profile tests prove Documents aliases display upload content; student architecture tests verify settings route availability. No browser settings journey was executed.

**F. Missing.** No required location change in the present code.

**G. Recommendation.** Keep canonical settings routes and exercise notification toggles, password errors and deactivation only with disposable test accounts during later runtime verification.

**H. Complexity:** low. **I. Dependencies:** existing account APIs. **J. Risks:** changing legacy aliases or password-change redirects while tidying labels.

### 06 — Transcript upload and profile completeness

**A. Current implementation.** Frontend sends multipart files to `/student/profile/transcript`; backend resolves the authenticated user, finds/creates that user's profile, stores bytes under a user-scoped generated path, updates its transcript reference/history, recalculates completeness and returns the DTO. Download resolves that student's stored reference, rather than accepting an arbitrary object location. Backend transcript weight is 25 points; CV contributes zero. Upload success syncs auth flags and invalidates active `me`, `dash`, progress, recommendations and transcript queries. This supports immediate refetch, but the exact browser timing was not exercised.

The frontend document checklist still uses `cvFileUrl && transcriptFileUrl`; its readiness metric awards 50 points for each document. Thus a transcript-only profile can show full backend document credit while the checklist says incomplete and the document metric says 50%. Documents text correctly calls CV optional. The reported 85% ceiling is not the current backend formula: current maximum without a transcript is 75%.

| Transcript | CV | Required rule | Backend document contribution | Frontend checklist / document metric |
|---|---|---|---|---|
| Present | Absent | Complete | 25/25 | Incomplete / 50% — wrong |
| Present | Present | Complete | 25/25 | Complete / 100% |
| Absent | Present | Incomplete | 0/25 | Incomplete / 50% — misleading |
| Absent | Absent | Incomplete | 0/25 | Incomplete / 0% |

**B. Frontend.** `frontend/src/services/studentService.ts:42–51`; `frontend/src/pages/student/StudentPages.tsx:701–714,805–825,931,1114–1145`; `frontend/src/components/student/profile/StudentProfileView.tsx:61–67,119`; `components/student/dashboard/StudentDashboard.tsx:42–64`.

**C. Backend.** `backend/src/main/java/com/edurite/student/controller/StudentController.java:48–57` downloads and upload handlers; `student/service/StudentService.java:285–309,321–345,1253–1261`; `StudentProfileCompletionService.java:11–21`; `upload/service/StorageService.java`; `TranscriptExtractionService.java` and transcript review controller. Validation checks 5 MB and filename extension PDF/DOC/DOCX; it does not establish file-content authenticity or malware safety. An uploaded file reference alone earns completeness; OCR/extraction success is separate.

**D. Database/storage.** `students.cv_file_url`, `transcript_file_url`, V72 `transcript_history_json` and row version. Bytes are filesystem-backed; `docker-compose.production.yml:6–9` declares a host bind mount. Actual mount, backups, restore and multi-instance durability are unverified.

**E. Tests.** `ProfileCompletenessTest.java`, `DocumentStorageTest.java`, `StudentServiceTest.java` passed. The completeness test covers the transcript/CV distinction, but there is no end-to-end upload-to-dashboard assertion. `TranscriptExtractionServiceTest.java` exists but was not selected.

**F. Missing.** One document-status rule across all displays; runtime refresh/ownership/durability proof; stronger content validation and clear extraction failure semantics.

**G. Recommendation.** Expose a server-derived transcript requirement status and use it everywhere. Retain optional CV/job-readiness as a separate metric. Test all four combinations, upload/download isolation, refetch after upload, persistence after restart and parsing failures.

**H. Complexity:** medium. **I. Dependencies:** storage mount, auth, profile DTO and shared progress components. **J. Risks:** changing scoring weights, making CV mandatory indirectly, losing files during container replacement, or treating a file upload as verified academic results.

### 07 — Interest-first career matching

**A. Current implementation.** `RecommendationService` reads saved interests, skills, career goals, preferred industries, linked profile choices, marked subjects and latest psychometric strengths. Interest matches add 50 each (cap 60), skills 10 (cap 20), subject strength up to 15, assessment up to 5 and preferences 10 per match. Scores cap at 100; results sort by score then title and exclude zero-score careers. This is actual profile-dependent catalogue matching, not random/generated generic careers. Matching uses substring tokens longer than three letters and excludes several generic words. Subject marks affect correlation, not admission eligibility.

There is no explicit primary/related/alternative tier. Preference bonuses/ties can defeat a strict interest-first ordering. Synonyms and short meaningful terms can be missed. All zero-correlation alternatives are removed. Premium/Pro receive uncapped results and guidance services, but the main catalogue algorithm is the same for both; adding a Premium disclaimer is not enhanced personalization.

**B. Frontend.** `frontend/src/services/recommendationService.ts`; `frontend/src/pages/student/StudentCareerMatchPage.tsx`; `components/student/guidance/CareerResearchReportView.tsx`; dashboard cards.

**C. Backend.** `backend/src/main/java/com/edurite/recommendation/service/RecommendationService.java:27–112`; `recommendation/controller/RecommendationController.java`; `psychometric/service/PsychometricService.java` strength threshold; `subscription/service/Feature.java`, `StudentAccessPolicy.java`, `EntitlementService.java`; `ai/research/CareerResearchReportBuilder.java:58–224` reuses ranking and adds programme evidence. Canonical AI guidance uses Gemini for narrative after ranking, not for inventing the ranked catalogue.

**D. Database.** `students`, `student_preferences`, `psychometric_submissions`, `careers`, `courses`; linked choices/research in profile preferences JSON. The legacy `recommendations` table is not written by this calculation; `/recommendations/me` calculates on request.

**E. Tests.** `RecommendationServiceTest.java`, `CareerMatchEvidenceTest.java`, `StudentPlanAccessServiceTest.java`, `EntitlementSecurityTest.java` passed. Research eligibility/evidence tests exist under `backend/src/test/java/com/edurite/ai/research/` but were not run in this audit.

**F. Missing.** Agreed ranking tiers, explicit academic eligibility linkage, domain vocabulary, outcome explanation quality and a substantiated Premium/Pro differentiation contract. Do not present text correlation as a calibrated probability of career success.

**G. Recommendation.** Define one ranked evidence contract with interest alignment first, separately stated admission status, related pathways and labeled alternatives. Improve controlled vocabulary and test counterexamples/ties. Reuse the contract across all surfaces.

**H. Complexity:** high. **I. Dependencies:** approved taxonomy, curriculum/result normalization, programme evidence and entitlements. **J. Risks:** excluding realistic pathways, overstating eligibility, losing explainability, and breaking Basic/Premium/Pro limits.

### 08 — Psychometric instructions and question quality

**A. Current implementation.** The introduction explains optional self-reported interests/work preferences, states that scores are not ability/diagnosis/outcome guarantees, and asks for honest answers. Start is explicit, no answers are preselected, a count shows answered/total, radio inputs use fieldsets/legends, submission is disabled until all questions are answered, errors retain answers, and Cancel exists. There is no estimated duration, complete explanation of intermediate scale choices or robust instructional sequence before starting.

V74 adds 24 items across analytical, creative, communication, leadership, technical, helping, business and work_preferences dimensions. Earlier V28 contains a curated 25-question assessment, and the selector may expose both active versions. The statements meaningfully sample expressed interests and perceived preferences. They do not objectively test aptitude or demonstrated strengths. Low preference ratings are not evidence of skill deficits. Three work-preference items combine structure, collaboration and feedback into one dimension, reducing interpretability. No validation study, norms or reliability evidence was located.

**B. Frontend.** `frontend/src/components/student/career/StudentAssessment.tsx:9–60`; `frontend/src/pages/student/StudentPages.tsx:1542`; `StudentCareerMatchPage.tsx:35–46` entitlement wrapper.

**C. Backend.** `backend/src/main/java/com/edurite/psychometric/controller/PsychometricController.java`; `psychometric/service/PsychometricService.java:80–202` question loading, answer validation and averaging.

**D. Database.** V14/V28/V32/V74 `psychometric_assessments`, `psychometric_questions`, attempts/answers/results; historical content is retained. Questions endpoint takes at most 25 active questions per assessment.

**E. Tests.** `PsychometricServiceTest.java`, `PsychometricHistoryIsolationTest.java`, frontend `services/psychometricService.test.ts` passed. No dedicated browser accessibility/instruction usability test found.

**F. Missing.** Estimated time, full response instructions, question/content governance, and evidence for any scientific validity claims.

**G. Recommendation.** Label this as career exploration/self-report, review questions with a qualified specialist, separate preference from demonstrated capability and provide accessible instructions with a measured completion estimate. Preserve assessment versions.

**H. Complexity:** medium. **I. Dependencies:** assessment content owner and #9 result interpretation. **J. Risks:** implying diagnosis/aptitude measurement, invalid historical comparisons and changing saved question meanings.

### 09 — Psychometric results and navigation

**A. Current implementation.** Success selects the returned result, leaves answering mode, clears draft answers and invalidates psychometric/recommendation/dashboard queries. The same page renders dimension averages, strongest three, lowest three, interpretation and history; students can select an older attempt and retake. Backend validates one answer per active question, range/membership, and saves attempts, answers, results plus a legacy submission for existing integrations. History is scoped to the authenticated student. Submission does **not** navigate to a dedicated results URL or move focus to the result. The return link says refreshed recommendations, but it does not itself regenerate the saved AI report.

**B. Frontend.** `frontend/src/components/student/career/StudentAssessment.tsx:20–31,61–80`; `frontend/src/services/psychometricService.ts`; `frontend/src/app/App.tsx` assessment aliases; no dedicated assessment-results route.

**C. Backend.** `backend/src/main/java/com/edurite/psychometric/controller/PsychometricController.java`; `PsychometricService.java:103–240` persistence/history; `buildInterpretation` creates a short strongest/growth sentence.

**D. Database.** V13 submissions and V14/V32 attempts/answers/results; V74 versioned questions. Retakes append records rather than replacing historical answers; matching uses the latest legacy submission.

**E. Tests.** `PsychometricServiceTest.java`, `PsychometricHistoryIsolationTest.java` and frontend psychometric service tests passed. No test proves post-submit navigation/focus or full requested result content.

**F. Missing.** Bookmarkable result route, understandable interest profile, relevant career categories, substantive next steps and interpretation of ties/low preferences. Top/lowest three may overlap for sparse legacy dimensions; equal scores should not imply distinct strengths/weaknesses.

**G. Recommendation.** Navigate to an owned persisted attempt result and focus its heading. Explain self-report scores, distinguish development suggestions from deficits, link to fresh career evidence and explicitly offer regeneration when an AI snapshot becomes stale.

**H. Complexity:** medium. **I. Dependencies:** #8 content, ranking taxonomy and saved report freshness. **J. Risks:** cross-user history exposure, retroactive score changes and silently using an older viewed result for matching.

### 10 — Dashboard study recommendations

**A. Current implementation.** Dashboard and the default Study Options section use the same `['recs']` query and `/recommendations/me` response, filtering `course-` items. Courses are matched using tokens from visible career titles against course names. Those careers derive indirectly from interests/skills/marks/assessment. Courses themselves are not evaluated for admission eligibility, institution requirements, achieved qualifications or psychometric fit. Career Match's persisted research and roadmap requirements are richer, separate outputs.

**B. Frontend.** `frontend/src/components/student/dashboard/StudentDashboard.tsx:43–55,84–85`; `frontend/src/pages/student/StudentSectionPages.tsx:25–40`; `frontend/src/services/recommendationService.ts`; `frontend/src/components/student/guidance/SavedResearchStudyOptions.tsx`.

**C. Backend.** `backend/src/main/java/com/edurite/recommendation/service/RecommendationService.java:89–100`; research `CareerResearchReportBuilder`, `ResearchCatalogueService`, `ProgrammeEligibilityService` provide a separate route to requirements.

**D. Database.** `courses`, `careers`, `students` for immediate recommendations; profile JSON for saved research; university programmes and career programme requirements for richer eligibility. No shared persisted study recommendation row is consumed by all pages.

**E. Tests.** `components/student/dashboard/dashboardData.test.ts` tests mark/deadline helpers, not cross-page parity. Recommendation tests passed. `SavedResearchStudyOptions.test.tsx` exists and passed in the frontend suite.

**F. Missing.** Default dashboard consistency with researched programme eligibility, achieved qualifications, institution identity and explanations. Basic users can get forbidden recommendation responses even though dashboard fetches the Premium-gated API unconditionally; their dashboard card then reports temporary unavailability instead of a clear entitlement message.

**G. Recommendation.** Feed dashboard/Study Options from the same current ranked programme evidence used in guidance; show eligibility unknown where unsupported. Handle plan restrictions explicitly and reuse freshness/invalidation rules.

**H. Complexity:** medium/high. **I. Dependencies:** #7/#11/#13 and entitlement contract. **J. Risks:** changing course IDs/deep links, showing stale reports, or treating general APS as programme eligibility.

### 11 — AI Guidance accessibility and accuracy

**A. Current implementation.** Sidebar exposes Career Guidance and Career Match; both lead to the same page. Profile quick action calls it EduRite AI Guidance; “Ask EduRite AI” opens the tutor. The canonical page has Generate AI Guidance, a visible Refresh Recommendations action once results exist, profile/transcript summaries, loading stages, errors, retry and plan/usage checks. POST starts a deduplicated background research job; GET polls durable status, not a new chargeable generation. Result shape is validated on both sides.

Jobs read current saved profile, hash evidence, reserve/finish usage, persist report/job JSON and mark reports stale when evidence changes or seven days pass. Worker capacity is bounded; interrupted jobs time out. Research uses catalogue careers, academic analysis, programme-specific eligibility, official-page retrieval/ingestion and available funding evidence before generating a Gemini narrative. This is an actual implemented web-source retrieval path, **not proof that all university information is live, complete or currently reachable**. It is not a university admission-system integration.

**B. Frontend.** `frontend/src/pages/student/StudentCareerMatchPage.tsx:56–134,333–420`; `components/student/guidance/useCareerGuidance.ts:204–337`; `services/aiGuidanceService.ts`; `CareerResearchReportView.tsx`; `SavedResearchStudyOptions.tsx`. Older `AiGuidance.tsx` and profile guidance preview remain separate code paths and should not be assumed to be the active routed page.

**C. Backend.** `backend/src/main/java/com/edurite/ai/research/CareerResearchController.java`; `CareerResearchJobService.java:67–204,281–307`; `CareerResearchReportBuilder.java`; `ResearchNarrativeService.java`; `OfficialCatalogueResearchService.java`; university fetcher/access-policy classes; `student/service/ProfileGuidanceContext.java`; `ai/service/GeminiService.java`; `StudentAiGuidanceService.java` and `UniversitySourcesGuidanceService.java` support other guidance paths. Defaults in `backend/src/main/resources/application.yml:1–23` are Gemini `gemini-2.5-flash`, OpenAI `gpt-4o-mini` fallback configuration and OpenRouter model configuration. These defaults do not establish the deployed selection or provider health; canonical research narrative directly uses Gemini.

**D. Database.** `students.preferences_json` stores `careerResearchJob` and `careerResearchReport`; `row_version` supports safe updates. V7/V63/V79/V83 support crawled pages/university programmes/published evidence/crawl attempts; V70 AI usage. No separate job database table is required by this implementation.

**E. Tests.** Frontend `StudentCareerMatchPage.test.tsx`, report view/research integration/saved study options tests passed. Backend `CareerResearchJobServiceTest.java`, `CareerResearchEvidenceFlowTest.java`, `ResearchNarrativeServiceTest.java`, official catalogue/eligibility/university retrieval tests exist but were not selected in this audit. No paid live provider call was made.

**F. Missing/risks.** Names hide the canonical action; profile preview and roadmap use different prompt/result pipelines. Validators restrict schema, URLs and unsupported percentages, but do not prove every narrative statement, programme claim or minimum requirement is true. Source freshness/coverage, parsing quality and production connectivity remain unverified. Achieved qualifications are absent from shared context and research signature, so changing only that list need not stale an old report. Some query keys exclude evidence present in the server hash; server freshness checks remain essential.

**G. Recommendation.** Use one recognizable AI Guidance label and regenerate action, retain job/usage protections, show citations and checked-at/status per programme, and apply source-backed eligibility everywhere. Add achieved qualification context where relevant and semantic adversarial checks; never imply admission approval from extracted minimum requirements.

**H. Complexity:** high. **I. Dependencies:** ranking, curated sources, network/IAM/provider configuration and entitlements. **J. Risks:** hallucinated prose despite valid JSON, prompt injection via student/source text, repeated charging, stale output and source coverage being mistaken for universal live data.

### 12 — Learning resources

**A. Current implementation.** Catalogue/course/recommended APIs and resource categories exist. UI supports search, grade, subject, category/provider/level/type filters, courses, books, videos, quizzes and past-paper-style browsing. Backend supports approved course aggregation and Open Library, Google Books, Open Trivia and YouTube adapters; frontend additionally has a direct YouTube search path, which introduces another filtering/configuration path. Recommendations use requested outcome mappings or the latest psychometric growth dimensions, then fall back to general free courses. They do not derive from the full career/programme eligibility pipeline.

Resources open external provider links. The resource modal Start/Resume button increases local selected-resource progress by ten; it does not persist genuine course completion. General progress scoring counts tutor sessions separately. External-resource navigation is not a guaranteed download or proof of full free access.

**B. Frontend.** `frontend/src/pages/student/StudentPages.tsx:1544–1745,1905–2068,2107–2140,2258–2272,2389–2401`; `frontend/src/services/learningService.ts`; dashboard resource query at `StudentDashboard.tsx:47`.

**C. Backend.** `backend/src/main/java/com/edurite/learning/controller/LearningCentreController.java`; `learning/service/LearningCentreService.java:85–179`; `LearningCourseAggregationService.java`; `auth/config/LearningCentreDataSeeder.java`. Integration errors receive friendly responses. Recommendation endpoints require full learning entitlement; catalogue is less restricted. The limited/full product distinction is not consistently explained by UI failures.

**D. Database.** V13 `learning_categories`, `learning_resources`, `learning_outcome_mappings`; V62 provider/aggregation metadata. No persisted per-student resource-progress write was traced from Start/Resume.

**E. Tests.** No dedicated LearningCentreService/aggregation test was found in the enumerated backend suite. `StudentSectionPages.test.tsx` checks dispatch, not provider availability, filters or progress persistence. Existing curriculum-resource tests cover a different school/curriculum subsystem.

**F. Missing.** Subject-gap/career pathway mapping, real completion persistence, verified download/licensing semantics, comprehensive link/API checks and reliable free-access labels. Two seed links were sampled read-only: [Coursera communication course](https://www.coursera.org/learn/wharton-communication-skills) returned a course page; [Khan Academy statistics](https://www.khanacademy.org/math/statistics-probability) returned no inspectable text. Neither result proves all content is free/downloadable; no catalogue-wide broken-link verdict is possible without live records.

**G. Recommendation.** Map resources to missing admission subjects, career skills and study-plan tasks, with source/grade/curriculum/license/last-checked metadata. Keep general exploration available but distinguish it from personalization. Persist real learner activity or clearly label local previews; centralize provider searches and run scheduled bounded link checks.

**H. Complexity:** medium/high. **I. Dependencies:** taxonomy, provider terms/API availability, #7/#10 and entitlements. **J. Risks:** implying certificates/content are free, fabricated progress, dead links and inconsistent client/server filtering.

### 13 — Study Options presentation

**A. Current implementation.** Default section shows Recommended for You before Explore Institutions, plus recommendation update and saved Career Research Programmes links. Recommendations display title/rationale and public programme-detail link only. Rich research programmes with institution/eligibility/source information live under `?section=research`, not the default personalized block. Universities, TVET/college browsing, programmes, saved draft applications and application tracking remain subsections. Search exists but filtering capabilities differ by subsection.

**B. Frontend.** `frontend/src/pages/student/StudentSectionPages.tsx:25–40,92–103`; `components/student/guidance/SavedResearchStudyOptions.tsx`; `CareerResearchReportView.tsx` programme collection; `components/student/career/ExploreResources.tsx`; `StudentUniversitiesPage.tsx`, `StudentCollegesTvetsPage.tsx`, `StudentUniversityInfoPages.tsx`.

**C. Backend.** Recommendation service for default block; research controller/job/report/catalogue/eligibility services for research tab; institution/course controllers and `institution/universityinfo/service/UniversityInfoService.java` for directory/programme details.

**D. Database.** `institutions`, `courses`, university programme/admission information (V7/V63/V79/V83), profile research JSON and V33 `university_applications`.

**E. Tests.** Frontend `StudentSectionPages.test.tsx`, `SavedResearchStudyOptions.test.tsx`; backend `InstitutionControllerWebMvcTest.java`, `UniversityInfoServiceTest.java`, `AcademicAndEligibilityTest.java` exist. Only frontend suite was run for these components.

**F. Missing.** One default card model containing recommended programme, related career, institution, assessed eligibility, requirements and reasons. A first heading alone does not satisfy the requested personalized detail.

**G. Recommendation.** Promote current research programme evidence to Section A, using an explicit unavailable/stale state. Keep Section B exploration with institution type/location/qualification/subject filters and search. Avoid manufacturing eligibility for catalogue-only entries.

**H. Complexity:** medium. **I. Dependencies:** #7/#10/#11 and reliable institution data. **J. Risks:** hiding exploration behind AI generation, confusing saved research with general course results, losing public/deep links.

### 14 — Institutions consolidation

**A. Current implementation.** Separate student sidebar entry has already been removed. `/student/institutions` and university/college/application aliases redirect into Study Options. Directory/programme/detail/application components remain available. Saved institutions are currently represented through saved draft/ready university applications, not a separately traced institution-bookmark model. Dashboard's Institutions shortcut still exists but resolves into Study Options via the universities alias. Public institution exploration is intentionally separate from student navigation.

**B. Frontend.** `frontend/src/app/App.tsx:166–170,178,185,193–194`; `frontend/src/pages/student/StudentSectionPages.tsx:92–103`; `StudentUniversitiesPage.tsx`, `StudentCollegesTvetsPage.tsx`, `StudentUniversityInfoPages.tsx`; `components/student/explore/ExploreDirectory.tsx`; `StudentFeaturePages.tsx:294` applications.

**C. Backend.** `backend/src/main/java/com/edurite/institution/controller/InstitutionController.java`, institution/university information service; `universityapplication/service/UniversityApplicationService.java` and its controller.

**D. Database.** Existing institution/programme/crawl tables retained; V33 `university_applications` retains shortlisted drafts, application status and tracking.

**E. Tests.** `frontend/src/routes/studentFeatureParity.test.ts`, student architecture tests and `StudentSectionPages.test.tsx` passed. These validate routing/dispatch, not a browser round trip for every saved draft or detail link.

**F. Missing.** No required consolidation remains at route/navigation level. No evidence supports deleting underlying components/APIs.

**G. Recommendation.** Preserve redirects, saved drafts, slug programme/admission links and public institution detail links. Verify filters/search queries survive aliases before any later cleanup. Rename remaining shortcuts only for clarity.

**H. Complexity:** low. **I. Dependencies:** router aliases, institution slugs and saved application access. **J. Risks:** losing saved drafts, programme/admission deep links, public discovery or subscription-specific application features.

### 15 — Automatic roadmap population

**A. Current implementation.** Roadmap explorer loads profile, APS, saved roadmaps and selected career. An effect fills grade/province and profile subjects; students can choose profile or manual academic inputs. Backend uses saved grade/location/subjects if omitted, and shared guidance context supplies interests, skills, goals, linked choices and psychometric strengths/development areas to AI generation. Generation/save are explicit; there is no profile-completed event automatically creating a roadmap. A saved selection can prefill career, but it does not automatically select the highest career match. Generated state tracks fingerprints and disables saving/exporting outdated analysis; saved roadmaps are persisted snapshots.

**B. Frontend.** `frontend/src/pages/student/StudentCareerRoadmapsExplorerPage.tsx:47–104,155–190,307`; `components/student/career/CareerRoadmapDetails.tsx`; `services/featureModulesService.ts`; `pages/student/roadmapAps.utils.ts`.

**C. Backend.** `backend/src/main/java/com/edurite/roadmap/service/CareerRoadmapService.java:113–150,175–223`; `AiCareerRoadmapService.java:35–99`; `student/service/ProfileGuidanceContext.java:17–52`; roadmap selection and StudyPlan services. Qualification list and qualification level are not included by the shared context; fallback profile grade is not a substitute for the full education history.

**D. Database.** V33 `career_roadmaps`; V56 `saved_career_roadmaps`, `career_program_requirements`; V77/V79 scoring/admission metadata; V78 persisted study plans; selected-career/profile choices in preferences JSON.

**E. Tests.** `CareerRoadmapServiceTest.java` passed; frontend `roadmapAps.utils.test.ts` and study-plan service tests passed. `CareerEvidenceTest.java`, `AiRoadmapFailureTest.java`, `StudyPlanPersistenceIntegrationTest.java` and migration tests exist but were not selected.

**F. Missing.** Achieved qualification/education-level context, a defined completion-trigger/initialization policy and common career-match handoff. Runtime verification is needed for saved snapshot/regeneration behavior and provider output.

**G. Recommendation.** Prepopulate all relevant existing evidence and selected matches without repeated forms. Initialize a suggested draft after sufficient profile evidence; keep chargeable generation explicit and avoid silently overwriting saved roadmaps. Show what changed before regeneration.

**H. Complexity:** medium/high. **I. Dependencies:** #7/#11, academic normalization, saved target selection and AI allowance. **J. Risks:** unrequested AI usage, overwriting snapshots, stale goals, accepting manual marks over verified results and using general APS for institution-specific eligibility.

### 16 — Progress and goals consolidation

**A. Current implementation.** Dashboard displays My Progress, goals/milestones and expandable readiness cards. Goals edit links to the existing profile career-goal field; there is no separate persisted multi-goal task system in this traced flow. Sidebar destinations are consolidated and old routes redirect. `/student/progress?section=academic` now lands on dashboard with an ignored academic section rather than the previous profile/progress subsection; `StudentProgressPage` still contains the old dispatch but is no longer mounted by the route. `/student/goals` adds a query parameter but does not scroll/focus the dashboard goal widget. `/student/progress/rewards` is explicitly preserved.

**B. Frontend.** `frontend/src/components/student/dashboard/StudentDashboard.tsx:46,57–67,75,97–106`; `frontend/src/pages/student/StudentPages.tsx:461–471`; `StudentSectionPages.tsx:104–109`; `StudentProfileView.tsx:114`; `App.tsx:180–181,189`; `StudentRedirect.tsx`.

**C. Backend.** `backend/src/main/java/com/edurite/progress/service/ProgressScoreService.java:54–91` averages profile/CV/tutor/application/saved-career activity; `student/service/StudentService.java:350–474,814–829` generates dashboard goal/milestones; profile writes persist career goals. This is heuristic activity/readiness, not proof of academic achievement.

**D. Database.** `students.career_goals`, saved careers/bursaries, V33 CV/tutor/application records, V13 points/rewards. No independent goal entity was found for the current UI.

**E. Tests.** Static frontend dispatch/redirect tests and dashboard helper tests passed. No dedicated ProgressScoreService test or end-to-end legacy progress subsection test was located in the inventory.

**F. Missing.** Explicit old-link mapping and focus/anchor behavior. Learning progress in the resource modal is local-only and differs from the tutor-count progress metric.

**G. Recommendation.** Keep dashboard consolidation, map old subsections to dashboard anchors/profile routes and preserve rewards. Describe progress dimensions clearly; retain profile goal editing or move it inline using the same persisted field.

**H. Complexity:** low/medium. **I. Dependencies:** navigation compatibility, progress semantics and profile mutation. **J. Risks:** losing academic/learning deep links, implying synthetic percentages are measured outcomes, or creating another unsynchronized goal store.

### 17 — Sticky navigation and sidebar hover

**A. Current implementation.** Final shell stylesheet makes header sticky at top with z-index 50. Sidebar is fixed/off-canvas at every viewport (z-index 80), scrim 70; search/account overlays use 60. Menu button supports click/tap, expanded/control attributes, drawer focus, Escape, Tab cycling, background inert and scroll locking. Close occurs on scrim, close button, link or route change and focus returns to the menu. Reduced-motion styles exist. There is no mouse-enter/pointer-hover open handler or desktop hover media-query behavior. Hover styles only highlight links.

**B. Frontend.** `frontend/src/components/student/StudentAppShell.tsx:45–112`; `frontend/src/components/student/student-shell.css:3,24–40`; `dashboard/student-dashboard.css:2,8,22–24,109–113`. Original sidebar declarations are overridden by the later shell stylesheet; inspecting only the original rule gives the wrong behavior. Workspace has no inspected overflow rule defeating sticky, but browser layout must verify it.

**C. Backend:** none required for visual behavior; unread/profile APIs provide header content. **D. Database:** none for sticky/hover; notifications/profile for displayed data.

**E. Tests.** Architecture tests check ownership/navigation, not actual scrolling, focus trapping or pointer behavior. No browser UI tests were run.

**F. Missing.** Desktop hover reveal and evidence across viewport/scroll/keyboard combinations.

**G. Recommendation.** Retain tap/click controls and focus restoration. Add hover reveal only for fine-pointer/hover-capable desktops with a stable trigger boundary and deliberate close behavior; ensure it cannot turn normal pointer movement into a blocking modal unexpectedly. Verify overlay ordering and sticky behavior in browsers.

**H. Complexity:** medium. **I. Dependencies:** scroll ownership, CSS import order and accessibility design. **J. Risks:** focus theft, accidental opening, inaccessible hover-only controls and mobile scroll locking regressions.

### 18 — UI consistency

**A. Current implementation.** Branding/logo, orange student tokens, shared shell, buttons/input/badges, feedback states, dashboard/profile cards and responsive rules exist. However student features still mix bespoke `ed-`, `ep-`, `cg-`, `ex-` CSS and Tailwind legacy sections, with different text sizes, padding/radii, blue actions and state markup. Dashboard CSS sets a 12px base and some resource metadata at 8–9px, whereas newer page titles/body text use 24/14px. Global shell overrides target broad `.card`/form classes. Different table/card/empty/error implementations remain. Repeated page/section headings are possible because shell section headings and feature headings both render.

**B. Frontend.** `frontend/src/styles/index.css`; `components/ui/{Button,Input,Badge}.tsx`; `components/feedback/States.tsx`; `components/tables/DataTable.tsx`; `components/dashboard/DashboardPrimitives.tsx`; `components/student/student-shell.css`; `dashboard/student-dashboard.css:2,103`; `profile/student-profile.css`; `guidance/career-guidance.css`; `career/explore-workspace.css`; legacy learning/profile/subscription sections in `pages/student/StudentPages.tsx`.

**C. Backend:** no direct styling logic; stable DTO/error contracts enable reusable states. **D. Database:** no design-system migration needed.

**E. Tests.** Frontend suite includes static markup/model assertions; no visual snapshot, full viewport or contrast/accessibility evidence was found. Passing typecheck does not prove visual consistency. Existing encoding validation checks byte validity, not typography or readable copy.

**F. Missing.** Consistent tokens/components for text hierarchy, cards, page headers, form groups, status/eligibility badges, recommendation cards, loading/empty/error states and responsive tables.

**G. Recommendation.** Reuse EduRite's current branding and derive shared components from the existing shell/profile/guidance patterns. Replace broad overrides gradually with explicit variants. Review key pages at phone/tablet/desktop sizes, keyboard zoom and long-content/error states. Do not introduce a new palette.

**H. Complexity:** medium/high across the portal. **I. Dependencies:** stable functional contracts and agreed existing visual reference. **J. Risks:** global CSS collisions, tiny unreadable text, hidden overflow, inconsistent focus states and layout changes obscuring entitlement/error messages.

### 19 — Email verification and POPIA

**A. Current implementation.** New student registration validates a required affirmative checkbox, creates account/profile/trial, sets `emailVerificationRequired=true`, records consent and invokes the verification service. Pending registration does not grant a normal session. SES v2 is wired directly into this service through an AWS SDK client, using the default credential chain and configured region/from/base URL. This is an actual registration-to-SES call path; SES identity/IAM/sandbox/delivery and correct public link domain remain unverified.

Verification uses 32 random bytes, stores only SHA-256 hash, expires after 30 minutes, compares hashes, clears the token after success and locks user lookup for verification/resend. Resend has a one-minute cooldown and generic response. Password login checks the required flag; JWT principal enablement and CurrentUserService also reject it. Google login verifies provider identity and has separate provisioning/activation behavior; it must be included in operational tests rather than assuming the emailed-link journey applies identically.

V72 defaults `email_verification_required` to false for existing users. JWT enablement checks this flag rather than universally requiring `emailVerified=true`; password login additionally checks emailVerified when OTP is enabled. Consequently legacy status remains configuration-dependent and preserved accounts are not forced through the new verification journey. Neither JWT authorization nor CurrentUserService checks consent records/current notice eligibility. Consent persistence always records accepted=true and accepts a client version string/default; it does not establish that the current policy version was presented. New registration has consent checks, but existing-account authorization has no applicable-consent gate.

**B. Frontend.** `frontend/src/pages/public/AuthPages.tsx:213,1600–1628,1689–1698`, verification notice/link/resend pages; `components/forms/PopiaConsentCheckbox.tsx`; `pages/public/PolicyPages.tsx:35–85`; `features/auth/verificationNavigation.ts`; `routes/RequireAuth.tsx` only checks session/password-change state, relying on backend eligibility for security.

**C. Backend.** `backend/src/main/java/com/edurite/auth/service/AuthService.java:226–263,459–507,644–655,1082–1097`; `auth/dto/StudentRegisterRequest.java:29–35`; `auth/controller/EmailVerificationController.java`; `auth/service/EmailVerificationService.java:41–114`; `config/EmailVerificationConfiguration.java:11–27`; `security/service/CustomUserDetailsService.java:48–54`; `security/filter/JwtAuthenticationFilter.java:68–78`; `security/service/CurrentUserService.java:29–46`; `compliance/service/ConsentService.java:25–37`; `security/config/SecurityConfig.java` and rate limits. `application.yml:161–164` defines SES region/from/link defaults. No credentials/tokens are reproduced here.

**D. Database.** `users` verification hash/expiry/sent/required fields (V72), earlier verification/OTP transitions V11/V20/V21/V22, V13 `consent_records` and V18 acceptance flag, V82 token version for password reset. Consent records store user/type/accepted/version/time; no traced withdrawal/current-purpose eligibility/guardian workflow exists in the active registration gate.

**E. Tests.** `EmailVerificationServiceTest.java` (6), `AuthServiceVerificationFlowUnitTest.java` (37) and entitlement security tests passed with mocks. Frontend verification-navigation/auth tests passed. They do not prove real SES delivery or universal verification/consent enforcement for old JWTs/legacy users. Existing recovery database tests target password recovery, not the whole registration/consent journey.

**F. Missing/P0.** Backend applicable-consent/notice eligibility enforcement and a deliberate existing-account policy are absent. There is no demonstrated competent-person authorization process for children, despite the target school-age audience and a privacy-policy statement that guardian consent may be needed. No policy-version validation/withdrawal workflow was traced. This is a technical gap assessment, not a certification that every processing activity is unlawful.

**G. Recommendation.** Establish a reviewed purpose/lawful-basis matrix and implement server-owned eligibility accordingly. Consent is one basis, not a universal requirement: contract, legal obligation and other section 11 grounds may apply. Keep notice acknowledgment distinct from optional consent, provide withdrawal where consent is relied on, and assess child-processing conditions and competent-person evidence. Define a staged legacy-account flow; do not silently fabricate consent or mark emails verified. Verify actual SES acceptance/delivery, secure link routing, expiry/replay/resend, JWT enforcement and Google paths with disposable staging users. See [official POPIA text, especially sections 11, 18 and 34–35](https://www.justice.gov.za/legislation/acts/2013-004.pdf) and the [government Act record](https://www.gov.za/documents/protection-personal-information-act). Full PDF retrieval timed out during this audit; the official indexed section 11 text was available. Legal interpretation and purpose decisions require the responsible party's review.

**H. Complexity:** high. **I. Dependencies:** lawful-basis/child-data decisions, notice versions, legacy-account inventory, SES/IAM and authentication flows. **J. Risks:** locking out legitimate existing users, forced/bundled consent, unrecorded withdrawal, minors self-authorizing where inappropriate, broken verification links and treating SES acceptance as inbox delivery.

## Cross-feature consistency

| Feature | Actual inputs/write path | Relationship and gaps |
|---|---|---|
| Student Profile | `students` fields, subject JSON, preferences; principal-owned profile mutations | Common identity/evidence source, but qualification text, qualification level and CV education are distinct stores |
| Subjects/interests/skills | Grade-phase catalogue + saved profile | No complete curriculum registry; non-NSC normalization/eligibility can conflict |
| Assessment | Persisted versioned attempts/results and mirrored legacy submissions | Recommendation strengths use latest legacy submission threshold >=3.5; results UI shows top three regardless of threshold; learning uses lowest three |
| Career matching | On-demand text correlation across profile/assessment/preferences and career catalogue | No durable unified ranking snapshot; no explicit interest/related/alternative tiers or admission filtering |
| AI Guidance | Same ranked careers + academic analysis + researched programme evidence + Gemini narrative | Durable profile JSON report; seven-day/hash staleness; qualifications list omitted from context/signature |
| Roadmaps/study plans | Profile/APS + selected/manual career/programme + shared prompt context | Saved snapshots/history exist; separate programme requirement model and AI pipeline; no automatic completion event |
| Study Options | Default catalogue course-name matching; richer saved research in separate tab | Same lightweight query as dashboard, but richer guidance evidence is not default |
| Dashboard | Profile/dashboard/progress APIs + lightweight recommendations + learning recommendations | Mixes backend completeness, heuristic progress, CV readiness and several recommendation streams |

Concrete conflicts and missing integration:

1. Backend transcript-only completion contradicts frontend document checklist/readiness metric (#6).
2. Profile preview parses textual requirements locally (`StudentPages.tsx:118–202`) and may display “Qualifies”; roadmap evaluates `career_program_requirements`; research uses published programme evidence/eligibility. These are not a single admission verdict. Parsed minimum checks must not imply an admission decision.
3. Default study matching uses only title tokens after career ranking. Research can show a different institution/programme set and an unknown/ineligible state without the dashboard explaining the difference.
4. Basic permits three catalogue suggestions in `StudentPlanAccessService`, but `/recommendations/**` requires the Premium personalized feature. The dashboard still requests it. Pro-only advanced endpoints exist, but the shared ranked catalogue itself does not perform a separate enhanced Pro analysis.
5. Assessment submit invalidates `psychometric`, `recs`, `dash`, `study-recommendations` and fallback keys, but not `career-research`, `career-research-study-options`, `learning/recommended` or `dashboard-learning-recommended`. Server evidence hashing detects research staleness on a later status request, but already cached client views can remain temporarily inconsistent. Profile updates invalidate more keys, yet do not centralize all consumers. `hooks/useStudentDashboard.ts` uses `['student','dashboard']`; the routed dashboard uses `['dash']`. Future reuse of the hook would bypass current invalidations.
6. Resource Start/Resume changes local modal state; server progress instead uses tutor session counts. No real course-completion write is connected to that action.
7. Seeded curriculum/catalogue/roadmap reference data and static learning metadata exist. These are reference/demo inputs, not proof of current programme availability or measured student progress. No hardcoded fake marks were found in the traced main dashboard; it reads saved subject percentages and displays NSC levels distinctly.
8. Multiple compatibility redirects exist, but old progress subsection semantics are not comprehensively preserved. Institution/programme/saved draft paths are already consolidated and must remain intact.
9. Shared context is a useful integration point but omits achieved qualifications and education level. Profile completion is a 60-point threshold, not proof that all academic evidence or mandatory documents are present; other features must not use that boolean as full readiness.

## Existing checks executed and limits

| Check | Result | What it establishes |
|---|---|---|
| `npm.cmd run typecheck` in `frontend` | Passed | Existing TypeScript check completed |
| `npm.cmd test -- --run` in `frontend` | 29 files, 221 tests passed | Existing unit/static-render/model assertions; not browser/e2e behavior |
| Selected offline Maven tests | 15 suites, 168 tests discovered: 167 passed, 1 skipped; 0 errors/failures; exit 0 | Isolated service/security/storage tests with mocks/temp files |
| `TrialMigrationTest` | Skipped | No verification of PostgreSQL trial migration/backfill behavior in this run |
| Public curriculum/legal/provider page lookups | Read-only; results/limits described above | Authoritative source identification and two sample resource observations only |

Backend command:

```text
mvn -o "-Dtest=ProfileCompletenessTest,DocumentStorageTest,StudentServiceTest,RecommendationServiceTest,CareerMatchEvidenceTest,PsychometricServiceTest,PsychometricHistoryIsolationTest,EmailVerificationServiceTest,AuthServiceVerificationFlowUnitTest,StudentPlanAccessServiceTest,TrialMigrationTest,SubscriptionServiceTest,EntitlementSecurityTest,CareerRoadmapServiceTest,AccountServiceTest" test -q
```

The first sandboxed Maven attempt could not create/access its local repository. The same command completed after approved access to Maven's cache. No application server was started. Test reports are ignored local artifacts under `backend/target/surefire-reports`; only current-run suite results were used. No migrations or production transactions were run. The selected tests were inspected as unit/mock/temp-file checks; the environment-gated trial database test skipped.

Existing CI in `.github/workflows/ci.yml` runs backend clean verify with isolated PostgreSQL prerequisites, enforces test-report expectations, runs frontend encoding/type/tests/build/dist/served-route checks, and validates deployment scripts. `.github/workflows/deploy.yml` ties deployment to verified revisions/artifacts and includes a migration approval/backup route. This audit did not query GitHub run results, trigger CI or deploy; workflow files do not prove the current release passed.

Not executed: full backend suite, PostgreSQL persistence/migration integration tests, Docker/Testcontainers flows, frontend production build, live browser/mobile/a11y sessions, real uploads across restarts, real SES messages, payment checkout/webhooks, AI provider generation or catalogue-wide link checks. These need an isolated staging/test environment; starting the normal application could trigger Flyway/seeders and was deliberately avoided.

Important coverage gaps: post-save/cancel navigation; upload-to-dashboard all-four-combination behavior; existing-account verification/consent enforcement; curriculum catalogue completeness; explicit ranking tier/eligibility counterexamples; assessment submission-to-results navigation; resource persistence/provider failure; whole-journey recommendation consistency; hover/keyboard/mobile layout and expired-trial Basic UI. No new tests were authored because this is an audit.

## Proposed implementation roadmap — requires approval

### Phase A — Security and Account Management

1. **P0:** Resolve lawful purposes/bases, required notices, applicable consent and child-data authorization. Define legacy-account handling and server-owned eligibility; cover password login, refresh/JWT and Google paths. Do not invent historical acceptance records.
2. **P0:** Verify deployment/SES wiring operationally in staging: region, IAM role, sender identity, public URL, sandbox restrictions, accepted-versus-delivered events, resend, replay and expiry. Apply the approved verification policy consistently.
3. **P1:** Verify the already-implemented 14-day boundary and historical migration against an isolated database; reconcile Premium trial/free Basic wording and grant/payment behavior. Leave production subscription/provider changes to a reviewed release plan.
4. **P2:** Retain standalone Settings; regression-check password and notification flows. No new settings relocation project is needed.

Exit evidence: eligibility tests for existing/new accounts, missing/outdated/withdrawn applicable consent, minors/competent person as required, expired/replayed links, Google and revoked JWTs; staging mail delivery evidence without secrets.

### Phase B — Student Profile

1. **P1:** Fix #6 shared transcript-complete rule and immediate state feedback; verify ownership, validation and file durability/restore.
2. **P1:** Approve supported curricula; reconcile subject/language catalogue with authoritative codes and protect historical/verified results.
3. **P2:** Make skills/interests save/cancel/return clear; preserve the existing single qualifications editor and concise summaries.

Exit evidence: four document combinations, saved changes after navigation/reload, cross-student upload/download isolation, real-subject selection by supported grade/curriculum and no duplicate management interface.

### Phase C — Career Intelligence

1. **P1:** Define one evidence/ranking/eligibility contract: primary interests, related pathways, labeled alternatives, actual marks/qualifications and explicit unknowns. Specify Premium/Pro enhancements and keep server enforcement.
2. **P1:** Review assessment content/instructions and results interpretation; add persisted results navigation, categories, next steps and retake/history behavior without unsupported validation claims.
3. **P1:** Make AI Guidance naming/regeneration obvious; unify context, freshness and evidence-backed programme claims across preview/research/roadmap paths.
4. **P1:** Complete roadmap prepopulation and selected career/programme handoff, preserving snapshots and explicit generation costs.

Exit evidence: ranking counterexamples, no invented marks/eligibility, stale-report transitions, source failure handling, isolated histories and plan/usage concurrency checks.

### Phase D — Study and Learning

1. **P1:** Make default Study Options and dashboard consume the shared personalized programme evidence, with related careers/institutions/requirements/reasons and current eligibility.
2. **P1:** Connect learning resources to subject gaps, career skills and study-plan tasks; implement honest persistence/availability/download semantics and provider/link checks.
3. **P2:** Preserve completed institution consolidation, saved drafts and detail/programme deep links. Avoid removing working components simply to reduce route count.

Exit evidence: consistent recommendations on all pages for one student, meaningful Basic/Premium/Pro states, retained saved drafts and real resource activity persistence.

### Phase E — Student Portal Experience

1. **P2:** Complete progress/goals deep-link/anchor behavior while retaining edits and rewards.
2. **P2:** Verify sticky header and implement desktop hover reveal with click/touch/keyboard equivalents and safe close/focus behavior.
3. **P2:** Standardize existing EduRite typography, cards/buttons/forms/tables/states and responsive layouts through reusable components.

Exit evidence: browser back/deep links, phone/tablet/desktop scrolling, keyboard-only navigation, zoom/long content, focus and loading/error/empty visual checks.

### Phase F — Testing and Release Readiness

1. Add focused frontend interaction tests and backend policy/ranking/entitlement tests alongside each approved phase, not only at the end.
2. Run PostgreSQL integration checks in an isolated database, including migrations, persistence, concurrent profile/AI usage changes and historical trials.
3. Execute a disposable staging student journey: registration → applicable notices/consent → email verification → subjects/interests/skills/transcript → assessment/results → recommendations → roadmap → study/learning → dashboard; repeat under Basic, Premium, Pro and expired trial.
4. Verify no cross-user access, secure tokens/resend, current consent/eligibility requirements, source/provider failures, storage restart/restore and paid access preservation.
5. Run full CI/build/served assets/regression checks; prepare a migration/data/backout plan only for approved changes, then obtain release approval before production actions.

Recommended order: **A P0 security/data protection → B transcript/profile/curriculum → C shared intelligence → D study/learning/dashboard → E experience → F final release gate**, with relevant tests running throughout. Trial verification/copy can be handled early in A without rewriting working 14-day logic.

## Completion statement

- Fully implemented: **3** (#3, #5, #14).
- Partially implemented: **14** (#1, #2, #7–#13, #15–#19).
- Not implemented: **0** whole requirements.
- Implemented but broken: **1** (#6).
- Cannot verify without runtime testing: **1** (#4); operational follow-ups also remain for other requirements.
- Critical P0 issues: missing backend applicable-consent/notice eligibility enforcement; unresolved legacy verification/access policy; no demonstrated child-data authorization workflow. SES delivery/configuration is a P0 operational verification item, not a proven outage.
- Report location: `docs/student-portal-requirements-audit.md`.
- Stop here. Implementation, production changes, migration execution, deployment, commit and push require a subsequent approved task.
