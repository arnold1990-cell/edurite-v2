# AI Career Guidance restoration - 2026-10-29

## Confirmed cause and production evidence

Local branch: main. HEAD: a6c917ed45cdff277630607e4d908255437391b7. The working tree already contained extensive Career Explorer and backend changes; these were preserved.

An uncommitted rewrite of frontend/src/pages/student/StudentCareerMatchPage.tsx replaced the original AI Career Guidance component with CareerDevelopmentWorkspace. App.tsx still routed /student/career-match to StudentCareerMatchPage, so that rewrite made the Explorer appear on the guidance route. The original implementation is present at HEAD; its last file-changing commit is da1c63d46798b085844b65757f814bf022040e44. No feature flag selects between these pages, and there is no service-worker registration in the frontend.

Production provenance was checked rather than inferred from main:
- Latest successful deployment: https://github.com/arnold1990-cell/edurite-v2/actions/runs/39248060479
- Deploy job 118054338597 records RELEASE_SHA=a6c917ed45cdff277630607e4d908255437391b7 and a healthy deployment on 2026-10-19 at 12:21:33 UTC.
- The public production HTML loads /assets/index-BdhevVYa.js, with Cache-Control: no-store and Last-Modified 2026-10-19 11:54:22 UTC. The downloaded bundle contains AI Career Guidance, Gemini AI, the three expected card labels, Generate AI Guidance and /ai/career-research; it does not contain Generate My Career Matches.
- This identifies the latest successfully deployed source release with corroborating live assets. No production host/image inspection or changes were performed; browser pixel equivalence was not verified.

The GitHub connector reported unavailable tools, so deployment evidence was read through gh CLI. No workflows were triggered.

## Changes in this task

- frontend/src/pages/student/StudentCareerMatchPage.tsx: restored the original component exactly from the evidenced HEAD. It therefore no longer appears as modified against HEAD. Original illustrations and career-guidance.css remain unchanged. Names, subjects, marks, averages, completion, transcript status and APS come from authenticated student queries.
- frontend/src/components/student/career/CareerDevelopmentWorkspace.tsx: retained Explorer matching at /student/career-explorer?section=matches and linked its internal tab there. Corrected the stale-result notice to read the current job status, even when no successful result is rendered.
- frontend/src/components/student/StudentSectionNavigation.tsx: Explorer's matching link targets that Explorer section. The standalone sidebar Career Match link remains /student/career-match and now opens AI Career Guidance.
- frontend/src/pages/student/StudentCareerMatchPage.test.tsx: restored original guidance lifecycle tests; added explicit page-layout and current transcript, reviewed status, provisional APS and transcript-error checks.
- frontend/src/pages/student/CareerExplorerWorkspace.test.tsx: preserved the previous Explorer tests in a separate suite targeting its own route.
- frontend/src/pages/student/StudentSectionPages.test.tsx: added coverage for the retained matches section. Existing guidance/assessment aliases remain intact.
- backend/src/main/java/com/edurite/ai/service/GeminiService.java: getCareerResearchNarrative now calls Gemini directly. The page's Gemini AI badge must not silently label another provider's response as Gemini. Other AI flows retain their existing provider configuration. Pre-existing token-usage changes were preserved.
- backend/src/test/java/com/edurite/ai/service/CareerResearchProviderBindingTest.java: verifies Gemini success/failure never invokes the fallback orchestrator.
- backend/src/test/java/com/edurite/ai/research/ResearchNarrativeLiveTest.java: opt-in actual provider check using synthetic education/interests and the production research response validator.

No repository reset, environment edits, production changes or deployment occurred.

## Generation and data flow

Profile/transcript/APS cards use studentService.getMe, studentService.transcripts and featureModulesService.apsProfile with student-scoped query keys. Transcript status matches the current document; an older reviewed upload cannot make the current upload appear reviewed.

Generate AI Guidance -> useCareerGuidance -> aiGuidanceService.startCareerResearch -> authenticated POST /api/ai/career-research (also /api/v1) -> existing subscription/access filter -> CareerResearchJobService owner-scoped profile store and usage reservation -> CareerResearchReportBuilder -> ResearchNarrativeService -> GeminiService.getCareerResearchNarrative -> GeminiService.generateContent. Narrative and full report validation run before SUCCEEDED is persisted. Status GET restores/polls results without starting another generation. Failure propagates; catalogue recommendations are not displayed as a successful generated report without a valid AI interpretation.

Existing ownership, entitlement, quota, idempotency and persistence checks were left intact. Frontend lifecycle tests cover loading, duplicate submissions, retries, invalid responses, exhausted allowance, saved results, profile changes and account isolation.

## Verification

- Frontend: 105 tests passed across StudentCareerMatchPage, CareerExplorerWorkspace, StudentSectionPages, studentArchitecture, CareerDevelopmentWorkspace and CareerResearchReportView.
- Frontend production build passed, including TypeScript compilation. Existing Browserslist freshness and bundle-size warnings remain.
- Backend: 34 tests passed across CareerResearchProviderBindingTest, ResearchNarrativeLiveTest, CareerResearchJobServiceTest, CareerResearchControllerTest, CareerResearchEvidenceFlowTest and AuthAndAiSecurityWebMvcTest.
- REAL Gemini request: gemini-2.5-flash returned HTTP 503 on the first attempt, then HTTP 200 on the existing second-attempt retry. ResearchNarrativeService validated the returned response. This used synthetic input through the real provider/service/validator, not a signed-in browser or live database.
- Live test used EDURITE_LIVE_GEMINI=true and process-local JAVA_TOOL_OPTIONS="-Djavax.net.ssl.trustStoreType=Windows-ROOT -Djavax.net.ssl.trustStore=NUL". It used the machine's existing trusted certificates; no TLS bypass or global trust changes. Credentials were read server-side and not printed.
- Local port inspection: 5173 belongs to mabt-platform, a different project. EduRite's Vite process runs on 5174. HTTP inspection of http://localhost:5174/src/pages/student/StudentCareerMatchPage.tsx confirms all expected headings and no CareerDevelopmentWorkspace import. VITE_API_BASE_URL remains /api; the existing backend proxy uses port 8080 by default.
- Browser tooling has no connected browsers/apps. Therefore actual browser rendering, screenshot comparison and signed-in browser-to-database generation remain unverified.

## Remaining differences / local action

Open http://localhost:5174/student/career-match. The page source/layout is restored from the evidenced deployed release. Other retained local Explorer enhancements remain separate from that page.

Rebuild/restart the IDE-managed backend to load the narrow Gemini-only research change. This machine previously failed Java's default TLS trust; the live check succeeds with its Windows trust store. Configure an approved truststore for the actual local JVM as appropriate. No environment or running IDE process was changed.

Logs: guidance-restoration-frontend-tests.log, guidance-restoration-backend-tests.log, guidance-restoration-build.log, guidance-restoration-typecheck.log. Read-only deployment evidence: guidance-production-deployment-evidence.json and guidance-production-deploy.log.
