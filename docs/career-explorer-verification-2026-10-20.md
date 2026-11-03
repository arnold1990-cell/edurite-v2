# Career Explorer verification — 20 October 2026

## Changes

- Reference-inspired student hero, five category photographs, orange/navy tabs, career cards, shortlist controls, roadmap navigation and learning overview.
- Industry filters query the complete backend catalogue and reset pagination. Discovery and shortlist searches have separate state. URL searches update the active workspace.
- Career preview links open the previewed career's path. The shared goal has a persistent save/unsave control. Failed removal preserves comparison selections.
- Profile generation history excludes independent manual generations. Request keys are scoped to the current generation inputs.
- Career and bursary removal run within database transactions, fixing the live HTTP 500 failure.
- Learning-plan generation uses the entity returned by persistence, including its generated ID.
- Invalid AI JSON or unsupported percentages trigger one bounded correction attempt within the same usage reservation; invalid results remain rejected. Diagnostic logs identify failure categories without recording student prompts or generated text.
- V84 adds a general catalogue covering five industries, preserving existing rows and leaving unsupported salary, demand and admission information unset.

## Automated checks

- Frontend: encoding validation, TypeScript, 30 test files / 218 passing tests, production build. Final test run limited to two workers following a worker startup timeout during an earlier run.
- Backend: full PostgreSQL-enabled suite plus the additive catalogue check: 555 tests, zero failures, zero errors, two optional live AI tests skipped. Includes real migrations, academic persistence, learning-plan persistence, concurrent quota enforcement, registration and authentication journeys.
- Catalogue migration checks run separately after adding V84: idempotency, preservation of curated rows, all five industries, complete Flyway migration validation and V77 compatibility.

## Live HTTP verification

`scripts/verify-career-explorer.ps1` uses synthetic journey accounts and the local test database. It checks catalogue searching/filtering, saving/removing, favorites, access enforcement, selected-career persistence, directories, generation history, live generation, retry idempotency and learning completion after login. The script restores its starting shortlist and selected career.

Initial failures caught during this work included a missing delete transaction, Java certificate trust, invalid provider output and provider timeout. The final live run passed all checks: roadmap, readiness, comparison, generation idempotency, learning-plan generation, completion persistence after login, and the shared Discover/Career Match report. Results are recorded in `career-explorer-http-final.log`. Directory APIs for courses, institutions, funding and opportunities also returned HTTP 200. All five career categories return four entries in the test catalogue.

The live research run initially reported Redis unavailable for the distributed official-source refresh lock. Redis was subsequently started and verified with `PING` / `PONG`. Fresh official-source crawling was not separately verified after recovery. Eligibility and numerical readiness remain conditional on supported, verified programme evidence.

The final local backend runs against the normal `edurite` database, with all 84 migrations applied and four careers in each of the five industries. The frontend runs at `http://localhost:5174/student/career-explorer`; its API proxy connects to the backend on port 8080. Synthetic-account live generation used the separate journey database.

For local Java HTTPS calls, the runtime uses the Windows trusted certificate store through `-Djavax.net.ssl.trustStoreType=Windows-ROOT -Djavax.net.ssl.trustStore=NONE`. Certificate validation remains enabled. No global trust store or provider credentials were changed.

## Visual verification limit

This session has no connected browser surface. Generated artwork was inspected, and component behavior was tested, but browser screenshots, mobile overflow and exact pixel parity with the reference remain unverified.

Artwork paths and generation prompts: [career-explorer-assets.md](career-explorer-assets.md).
