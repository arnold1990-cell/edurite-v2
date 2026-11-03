# Career Roadmap repair verification - 2026-10-29

## Cause and flow

The displayed empty goal disables the button before an API or provider request. Career Path previously linked Change Career back to Discover; it provided no local way to populate the existing selectedCareer preference. The shared selection service already stores canonical catalogue titles in the authenticated student's preferences. No evidence of a broken persistence model was found.

Separate issues found: profile prerequisites were only rejected by the backend; history was not filtered by career; failed regeneration hid the last successful result; Retry only fetched saved status; manual roadmap topic could diverge from the shared goal. The generic schema accepted roadmaps missing requested stages.

Flow: CareerDevelopmentWorkspace / ManualCareerExploration -> careerIntelligenceService -> authenticated POST /api/student/career-intelligence (also /api/v1) -> feature entitlement check -> student context and quota reservation -> CareerIntelligenceService worker -> existing GeminiService.generateContent -> schema and seven-stage validation -> student preference/history persistence -> polling and staged rendering. No static success fallback is used.

## Files changed for this repair

- frontend/src/components/student/career/CareerDevelopmentWorkspace.tsx: searchable modal selector using the catalogue and existing selection API, prerequisite messages, scoped history, previous-success rendering, regeneration and actual retry, scoped mutation state.
- frontend/src/components/student/career/ManualCareerExploration.tsx: shared roadmap goal, minimum education inputs, saved input restoration/snapshot, catalogue availability guard, previous success and retry.
- frontend/vite.config.ts: local proxy follows SERVER_PORT, default 8080; only existing VITE-prefixed values are exposed to client code.
- backend/src/main/java/com/edurite/ai/research/CareerIntelligenceService.java: canonical shared manual roadmap goal validation, explicit seven-stage roadmap contract, nonempty activities/durations, safer provider failure messages and admissions instructions.
- frontend/src/components/student/career/CareerDevelopmentWorkspace.test.tsx: direct selection, refresh restoration, missing grade, profile/manual generation, duplicate prevention, rendering, failure/retry, unrelated career suppression.
- backend/src/test/java/com/edurite/ai/research/CareerIntelligenceServiceTest.java: updated contract, incomplete output rejection, failure/retry retention, minimum inputs, manual context isolation, student isolation, stale manual goal rejection, opt-in live Gemini test.
- backend/src/test/java/com/edurite/roadmap/CareerSelectionPersistenceTest.java: canonical persisted selection, unrelated preference preservation, stale selection rejection and student isolation.

Existing unrelated modified/untracked work was retained. No deployment, migrations, subscription changes or global certificate changes were performed.

## Results

- Final backend suite: 37 tests, 36 passed, 1 intentionally skipped opt-in live test, zero failures. Command: mvn -f backend/pom.xml -Dtest=CareerIntelligenceServiceTest,CareerIntelligenceControllerTest,CareerSelectionPersistenceTest,AuthAndAiSecurityWebMvcTest test
- Frontend: 47 tests passed across CareerDevelopmentWorkspace, StudyPlans and StudentSectionPages.
- Frontend production build and TypeScript checks passed. Existing bundle-size and Browserslist freshness warnings remain.
- Live verification: GeminiService called configured gemini-2.5-flash with synthetic grade/career context. HTTP 200, production seven-stage validation passed, successful result entered student-owned test persistence. This run passed all 36 tests then present. The test uses mocked repositories/transactions, not the running database or an authenticated browser session.
- Default Java trust first failed with SSLHandshakeException / PKIX certification-path error. A second run using Windows' existing trusted roots succeeded, with certificate verification enabled. Test-process settings were EDURITE_LIVE_GEMINI=true and JAVA_TOOL_OPTIONS="-Djavax.net.ssl.trustStoreType=Windows-ROOT -Djavax.net.ssl.trustStore=NUL". These settings were not persisted globally.
- Observed local backend port: 8080. Vite's default proxy matches. The frontend uses /api when no explicit VITE_API_BASE_URL is set.

## Remaining local verification/configuration limits

The IDE-managed backend was not restarted. To use these backend changes, rebuild/restart it. Its default JVM trust failed the live check; configure the approved corporate CA in its Java truststore, or on this Windows development machine use the Windows-ROOT VM options above. Do not disable TLS validation or apply Windows-specific options to production Linux.

No browser automation surface was connected (IAB unavailable). The repository's journey-pro synthetic credential returned HTTP 401 against the currently running backend, so authenticated browser-to-database verification remains unperformed. Real provider success is established independently through the service/validator test; it is not claimed as a completed browser end-to-end test.

Logs: roadmap-backend-final.log, roadmap-backend-system-trust.log, roadmap-frontend-tests.log, roadmap-frontend-build.log. The earlier roadmap-backend-check.log records the failed default-trust attempt and should not be interpreted as the final test result.
