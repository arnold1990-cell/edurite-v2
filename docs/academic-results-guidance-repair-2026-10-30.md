# Academic results to guidance repair — 30 October 2026

## Runtime and first failing stage

Read README.md and the existing transcript-extraction-repair-2026-10-29.md report. No applicable AGENTS.md was found. Unrelated worktree changes were preserved.

The configured local frontend is http://localhost:5174. Its `/api` requests proxy to http://127.0.0.1:8080. Direct HTTP requests to ports 5174, 5173 and 8080 all failed to connect at the start; no local Java backend was running. The browser inventory had no connected browser. There was therefore no frontend-serving backend here in which to verify the old fix. For this local destination, connection/upload is blocked before stage 1 reaches the API. This does not establish the cause on a different deployed URL. The affected URL was requested asynchronously.

Before editing, StoredTranscriptLiveIT rebuilt the source and read the affected stored PDF and history reference read-only. Real Gemini returned HTTP 200 and all seven expected percentages matched. The historical `IllegalArgumentException: Invalid text field: passOutcome (STRING)` did not recur. The source already allowed 2,000 characters. The earlier 298-character declaration exceeding the former 200-character bound remains the historical stage-3 cause, not a new runtime diagnosis.

## Repairs

- Optional metadata is parsed separately from subject results. Invalid metadata becomes null with zero confidence; absent/invalid field names are reported and the draft requires review. Valid subjects survive. Original exceptions retain stack, stage and request ID without field contents. StudentService preserves these warnings when adding identity/review messages.
- Successful and failed extraction paths now carry correlation IDs.
- Added independently validated letter grades to the academic model, editor, persistence and guidance. Explicit other curricula allow their own subject names and never automatically derive NSC levels from percentages. Conflicting NSC marks/levels require correction. Legacy rows with no curriculum retain their previous NSC interpretation.
- Guidance includes letter-grade-only evidence and preserves the exact grade and curriculum in narrative inputs and report rendering. Letter grades and explicit non-NSC rows are excluded from NSC APS conversion. Missing/comparability limitations remain explicit; self-reported results are not officially verified eligibility.
- Profile readiness uses saved active-profile evidence rather than unsaved editor rows. Extracted results remain drafts until selected and saved. Extraction failure does not erase confirmed results.
- Guidance failures now log their original exception and correlated job ID. Insufficient academic evidence retains an actionable error.

## Manual route

Open `/student/profile?section=academic`. Set qualification/grade, add subjects, select/type curriculum (NSC, CAPS, IEB, BGCSE, ZIMSEC, IGCSE, A Levels, IB, Other), and enter the exact percentage, achievement level or letter grade. For other curricula, enter the printed subject name. Retain grading scale, examination and academic year. Save, refresh, then open `/student/career-match` and generate guidance. No upload or successful OCR is required. Existing subscription/trial requirements still apply.

## Verification

The integration test uses a fresh local PostgreSQL verification database, migrations, real storage, Spring controllers, real Gemini OCR and real Gemini guidance. Authentication uses Spring Security's test principal with a real database student role and an ordinary trial initialized by SubscriptionService. Only the unused SES client is mocked. This is MockMvc controller integration, not a browser click-through or deployed-service verification.

The first A/B/C run passed, but its synthetic account lacked a database role. A stricter rerun with that role correctly returned HTTP 403 because setting users.plan_type alone does not create an entitlement. Response: `Upgrade to PREMIUM to unlock personalised career recommendations`; request ID `b590941d-adaa-4553-8b4f-594a59522e66`. The fixture now initializes the normal trial. Production access rules were not changed.

FINAL_RESULTS_PENDING

The isolated database is removed after verification. A read-only before/after hash checks that the original learner row is unchanged. No deployment or original learner-record changes were performed. Private document artifacts and test logs remain ignored locally.

## Files edited in this task

Backend implementation, under `backend/src/main/java/com/edurite/`:

- `student/dto/StudentSubjectAchievementDto.java`
- `student/service/StudentService.java`
- `student/service/TranscriptExtractionService.java`
- `student/service/ProfileGuidanceContext.java`
- `student/service/StudentProfileCompletionService.java`
- `recommendation/service/RecommendationService.java`
- `roadmap/service/CareerRoadmapService.java`
- `ai/research/AcademicIntelligenceService.java`
- `ai/research/CareerResearchReportBuilder.java`
- `ai/research/ProgrammeEligibilityService.java`
- `ai/research/ResearchNarrativeService.java`
- `ai/research/CareerResearchJobService.java`

Frontend implementation, under `frontend/src/`:

- `types/index.ts`
- `pages/student/StudentPages.tsx`
- `pages/student/academicResults.ts`
- `components/student/profile/StudentProfileView.tsx`
- `components/student/guidance/careerGuidanceModel.ts`

Tests:

- `backend/src/test/java/com/edurite/student/TranscriptExtractionServiceTest.java`
- `backend/src/test/java/com/edurite/student/StudentServiceTest.java`
- `backend/src/test/java/com/edurite/student/StoredTranscriptHttpLiveIT.java`
- `backend/src/test/java/com/edurite/recommendation/RecommendationServiceTest.java`
- `frontend/src/pages/student/academicResults.test.ts`
- `frontend/src/pages/student/StudentManualAcademicResults.test.tsx`

Build also updates the pre-existing generated `frontend/tsconfig.tsbuildinfo`. These files include earlier uncommitted repairs; this list identifies this task's edits, not the entire diff against HEAD.

## Remaining runtime blocker

The exact affected frontend URL and read-only access to its backend process/container, build identity and correlated request logs are needed to diagnose the currently failing user-facing runtime. If this checkout is intended, its frontend/backend must be started with rebuilt code and appropriate trusted Java roots. Tests used Windows trusted roots with certificate validation enabled. No application server was started against the original learner database.
