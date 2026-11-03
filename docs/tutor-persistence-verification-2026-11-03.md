# EduRite Tutor implementation and verification

Implemented directly in the working tree, preserving the unrelated work already present. No deployment was performed. No screenshot attachment was available; the existing application served as the reference.

## Delivered

- `/student/tutor` is the canonical page, immediately below Study Options in the main navigation. The Learning Resources Tutor tab is removed. Legacy `ai-tutor`, `learning/tutor`, `interview-prep`, and `learning?section=tutor` links redirect while retaining query context.
- Saved, owner-scoped chats support continued conversations, meaningful first-question titles, explicit subject changes, rename, and confirmed deletion. The active chat and drafts are restored per account; chat content lives in PostgreSQL.
- Each turn supplies grade, subject results, the stored summary, recent turns, and the latest question. Message-count and character budgets trigger summary updates during a learner submission. Full stored messages remain visible.
- Session row locking serializes concurrent submissions. Request IDs replay the exact original response without a second generation or credit. Failed requests persist a failed learner turn, release usage, and can reuse that turn on retry. A process interruption rolls back the transaction and reservation; the browser retains its draft and request ID.
- Monthly usage is reserved inside the Tutor service after ownership and replay checks. Successful turns count once, including internal summarization; failures and replayed successes do not consume an additional interaction.
- Safe Markdown, code, lists and KaTeX maths; multiline composer; Enter/Shift+Enter; responding status; preserved failed drafts; reading-position-aware scrolling; collapsible mobile chat history; one usage display.
- Gemini remains server-side. Explicit source/current-information requests enable Google Search grounding. Source links are assembled from actual grounding metadata. Missing sources fail visibly. Failed generations never become canned Tutor replies. The existing provider path is non-streaming; the UI shows a responding indicator.

## Verification

| Check | Result | Scope |
|---|---|---|
| Frontend suite | 261 tests passed, 35 files | Vitest |
| Frontend type check and production build | Passed | TypeScript and Vite |
| Tutor, entitlement, response-advice and security suite | 72 tests passed | Mocked provider except database test below |
| PostgreSQL integration | Passed | Real isolated schema, legacy migration, real repositories/transactions, concurrent replay, one charge, persisted failure/retry, owner denial and cascading deletion |
| Gemini multi-turn | Passed | Real Gemini 2.5 Flash; first quadratic answer supplied to a follow-up checking roots |
| Gemini source retrieval | Passed | Real Gemini Google Search grounding; response includes retrieved source URLs |
| Browser flow | Passed | Real React Tutor and main navigation; mocked HTTP responses |
| Desktop/mobile inspection | Passed | Screenshots reviewed at 1440×1000 and 390×844 |

The browser flow covers main navigation and active state, quadratic follow-up, refresh, separate English chat, reopening quadratics, failed draft/retry, Shift+Enter, retaining scroll while reading earlier messages, mobile drawer, no horizontal overflow, rename, cancellation of deletion, and confirmed deletion. Authenticated logout/login was not manually exercised with real learner accounts; storage restoration and owner checks were verified separately. No claim is made that the browser screenshots contain live Gemini output.

Screenshots: [desktop](tutor-desktop.png), [mobile](tutor-mobile.png).

## Repeatable checks

From `frontend`:

```text
npm ci
npm test -- --run
npm run typecheck
npm run build
npm run dev -- --host 127.0.0.1 --port 5182
```

In another terminal in `frontend`, run `node tests/tutor/browser.mjs`. It uses installed Chrome; set `CHROME_PATH` to override the executable. The test-only harness is under `frontend/tests/tutor` and is not an application route or production build entry.

From `backend`:

```text
mvn -q "-Dtest=TutorPostgresIntegrationTest,TutorGroundingTest,TutorConversationTest,TutorCompletionTest,EntitlementSecurityTest,SubscriptionResponseAdviceTest,AuthAndAiSecurityWebMvcTest" test
```

The PostgreSQL test requires `EDURITE_TRIAL_TEST_DB_URL` pointing to localhost, plus `EDURITE_TRIAL_TEST_DB_USER` and `EDURITE_TRIAL_TEST_DB_PASSWORD`. It creates and drops its own random schema; it never changes existing learner data. Without these variables it skips.

The opt-in `TutorProviderLiveIntegrationTest` requires `EDURITE_LIVE_AI_TEST=true` and server-side `GEMINI_API_KEY`. The live key was loaded from the existing `.env` without printing it.

## Remaining environment and regression issues

- This machine's default Java trust store rejects the Gemini certificate chain. Live checks passed using the Windows trusted roots with `-Djavax.net.ssl.trustStoreType=Windows-ROOT -Djavax.net.ssl.trustStore=NONE` in the test JVM. The application JVM needs a trust store containing the appropriate trusted CA; TLS verification was never disabled.
- A broader run of existing Gemini university-guidance tests has nine errors: seven in `GeminiServiceLivePathTest`, one in `GeminiServiceConfigSafetyTest`, and one in `GeminiServiceResponseContractTest`. Those tests expect fallback/normalized university responses where the existing working-tree implementation throws provider failures. That unrelated university behavior was left intact.
- Vite reports existing large-bundle warnings. Dependency installation reports 18 audit findings across the dependency tree; no unrelated automatic dependency upgrades were applied.
- Flyway V85 and V86 must be included when deploying. V86 extends the existing chat schema, preserves legacy messages, clears only duplicate legacy replay keys before adding uniqueness, and records summary coverage. Migration behavior was verified against local PostgreSQL, not a production database.

Google grounding implementation reference: [Gemini API Google Search grounding](https://ai.google.dev/gemini-api/docs/generate-content/google-search).
