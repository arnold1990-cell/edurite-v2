# University intelligence inspection — 19 October 2026

The working tree was clean at the start of this review. The implementation was already in commit `52a661ab91c2d2cc68dc72fa282e6f6946d021d6` (`fixing career guidance page`). This report covers the additional, uncommitted inspection fixes. No commit, push, deployment, production database access, migration-history modification or secret modification was performed.

## Fixes and retained methods

- Removed four unused Java imports, four unused browser-header constants and one unnecessary test exception declaration; simplified redundant eligibility conditions. The crawler continues to use its honest access-policy user agent.
- Removed the nullable PDF element lookup in `OfficialPageAccessPolicy`, rejected null robots responses, and replaced a cache contains/get race with one stable lookup. Added regressions for null robots content, missing 304 evidence, cache eviction and PDF extraction.
- Preserved Spring property accessors, repository query methods, scheduler/controller entry points and protected HTTP/DNS test seams. Framework binding and test overrides make apparent lack of direct callers insufficient evidence for removal. Added binding tests for the real YAML and metadata setters. No Lombok conversion was made.
- Moved `research-programmes` onto a stable report wrapper. Native anchor navigation now has a statically resolvable target that survives career filtering; the regression checks two career selections, the href and stable target identity. Existing design and functionality are preserved.
- Excluded programme recommendations without an approved official source; existing database records are retained. An unapproved curated record can no longer suppress approved extracted evidence. Admission subject extraction now requires an explicit admission/entry requirements section and stops before curriculum and other unrelated sections.
- Fixed release execution validation to independently recheck the narrow crawler configuration exception against actual base/candidate Git blobs. A plan cannot assert its own exemption. Both Git revisions must exist in the deployment checkout; missing objects fail closed without fetching or changing production configuration.

## Verification

Evidence logs are local ignored artifacts under `build/`.

- Backend `mvn -B clean verify`: **532 tests, 530 passed, zero failures/errors, two optional live-provider skips**; compilation, required database suites, crawler/guidance regressions and JAR packaging passed (`inspection-backend-final.log`). `scripts/check-test-reports.py` passed with all required suites present and no unexpected skips.
- Frontend `npm run verify`: UTF-8 check, TypeScript validation, **221 tests in 29 files**, and production build passed (`inspection-frontend.log`).
- Frontend `npm run check:dist` passed, verifying eight built asset references.
- CI/CD Python suite: **48 tests passed** (`inspection-cicd.log`), including real temporary Git histories proving configuration classification/execution consistency, forged downgrade rejection and unavailable-source rejection.
- Java syntax-tree import inspection found no remaining unused explicit imports in the implementation/review Java files. This is not a claim of a clean full IDE inspection.
- The seven files implicated in the earlier missing-module CI failure exist and are already tracked with the expected filename capitalization. The frontend TypeScript build resolves their imports.
- The historical release from the parent of `52a661a` to `52a661a`, including V83, classifies as `DATABASE_MIGRATION` (`inspection-v83-classification.json`).

Remaining baseline warnings: deprecated API usage in `CacheConfig` and `EmailPasswordRecoveryServiceTest`; unchecked operations in `CurriculumService` and `DistributedJobLockServiceTest`; Mockito/ByteBuddy agent and JVM class-sharing notices; stale Browserslist metadata and the frontend bundle-size advisory. These were not suppressed. No full IntelliJ inspection export was available.

## V83 and recovery

`V83__university_intelligence_evidence.sql` is unchanged. It follows V82, uses PostgreSQL UUID/TIMESTAMPTZ/TEXT syntax, adds two new metadata/history tables and a nullable evidence column, and contains no deletes, drops or updates to existing records. The directory has primary-key and university-name uniqueness constraints; crawl history has a primary key and `(university_name, created_at DESC)` index. Crawl attempts intentionally permit multiple attempts per URL; programme duplicate prevention remains in existing ingestion and catalogue logic. No restrictive foreign key was added to discard historical crawl evidence when registry membership changes.

The migration regression uses a fresh local PostgreSQL 17.7 cluster bound only to loopback port 55449, not a production database. It migrates to V82, inserts synthetic institution/programme records, migrates to V83, validates Flyway checksums/history, verifies all 83 successful migrations and a no-op repeated migrate, compares institution and programme row hashes/counts, checks the history index and proves the directory unique constraint rejects duplicates. Other required database suites use fresh local test databases. Docker was unavailable, so the Docker/PostgreSQL 16 deployment environment was not exercised here.

Recovery procedure:

1. Stop deployment progression on validation failure and preserve logs and backup evidence. Do not edit V83, delete Flyway history, run automatic Flyway repair, or drop the new tables/column.
2. Prefer a new forward migration for a schema correction. An application rollback requires explicit compatibility review, retaining the additive schema and confirming that the older application's Flyway configuration accepts the current history. Otherwise use a forward fix.
3. For disaster recovery, restore the fresh verified backup into a new isolated cluster first. Run the existing `scripts/validate-restore.py` procedure against the exact committed candidate, validate checksums, migration inventory and preserved data, and record restoration evidence. Never automatically restore production from this review.
4. For deployment that first applies V83, obtain fresh production backup and successful restore-validation evidence (currently required within 24 hours), tied to the exact committed release, backup SHA and source/target migration versions. Local synthetic migration tests are not production backup evidence. This review did not determine production's current Flyway version.

The read-only GitHub environment check confirmed a required reviewer for `production-migrations` and `can_admins_bypass=false`. Existing backup, restore, checksum and approval gates remain enabled; no workflow protection was changed. Migration execution still requires its validation evidence.

## University coverage and limits

The real configuration binding/bootstrap test confirms all **26 South African public universities** and the four existing Botswana/Zimbabwe institutions (University of Botswana, BIUST, University of Zimbabwe, NUST). Public entries have the government directory provenance and approved official URLs. Private institutions remain a separate category requiring current registration evidence.

The registry baseline and per-institution unverified programme status are documented in [the coverage report](south-african-university-coverage.md). Today's additional fetch of the [government directory](https://www.education.gov.za/FurtherStudies/Universities.aspx) timed out; it supplies no new live verification evidence. Automated tests mock external sources. They cover discovery, crawl scheduling/failures, robots/access denials, retries/cache, duplicate handling, admission/APS matching, evidence flow and existing guidance behavior. Failures yield unavailable/unverified results rather than invented facts or an admission guarantee.

Live programme, fee, application date and bursary completeness has not been established. Runtime coverage and last-verified timestamps must be checked after an authorized crawl. Registry coverage is not 100% programme coverage. Botswana/Zimbabwe configuration and mocked behavior pass; this does not certify live reachability of every university site.

## Changed files

- Java production: `ProgrammeEligibilityService`, `PublishedProgrammeEvidenceExtractor`, `ResearchCatalogueService`, `MultiUniversityPageFetcherService`, `OfficialPageAccessPolicy`.
- Java tests: `PublishedProgrammeEvidenceTest`, `ResearchCatalogueServiceTest`, `GovernmentUniversityDirectoryServiceTest`, `OfficialPageAccessPolicyTest`, `UniversityIntelligenceMigrationTest`, new `UniversityRegistryBindingTest`.
- Frontend: `CareerResearchReportView.tsx` and its test.
- Release tooling: `scripts/release.py`, `scripts/tests/test_classified_release.py`.
- Documentation: this report. No migration, deployment workflow or production configuration was changed.

The changes are ready for review and safe to commit with the stated live-coverage and environment limitations. The new binding test and this report must be included when committing. Generated frontend TypeScript cache changes were restored. Review and commit remain the user's decision; deployment remains subject to the production evidence and approval gates above.
