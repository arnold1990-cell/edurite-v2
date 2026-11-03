# Transcript extraction repair — 29 October 2026

## Evidence and root cause

The local `students.transcript_history_json` entry with request ID `1c86996f-6f35-4609-8613-60bf977f202b` points to:

```
storage://student-documents/b82e8f9f-f113-43bb-a51e-c4ae6c2413c4/96d9953e-c5d5-4907-b7a2-b0b3850f7a30/transcript-0ae5456e-842e-4e92-bb6f-31d4a47a219f-Certificate_A4_Fixed.pdf
```

This entry was read without modifying the learner's data. `StorageService.getObject()` read 233,934 bytes. PDFBox opened one page; its two extracted text characters contain no usable results. This is a scanned PDF, requiring the real Gemini document/OCR call. No external Tesseract or Python OCR dependency is involved.

The original reference was present in database history but absent from available repository/backend logs, including ignored logs. The previous exception handler recorded only the exception class. The precise historic stack cannot be recovered from those logs. The failure was reproduced against the exact stored PDF, not a synthetic substitute:

* `821d9ea0-046f-4593-a4eb-60c870095ae0`: Gemini HTTP 200, then `IllegalArgumentException: Invalid text field` in `TranscriptExtractionService.field()` called by `parseModel()` and `vision()`; stage `ACADEMIC_RESULTS_PARSING`.
* `88a932a8-3a8b-4eae-b6a8-e27bbe580bcd`: diagnostic message narrowed this to `Invalid text field: passOutcome (STRING)`.
* The captured real provider response had a **298-character** `passOutcome`: the full declaration printed on the certificate. The parser rejected all text fields longer than **200 characters**, discarding seven correctly read subjects when constructing the final extraction result.

`TRANSCRIPT_EXTRACTION_FAILED` is generated in `vision()` for exceptions outside the typed provider failure codes. The exception came from application results parsing, after successful OCR, rather than upload, PDF corruption, missing OCR software, or Gemini authentication.

## Local runtime configuration

An initial direct run using the default Java trust store failed before the provider request completed:

```
requestId=276f78d9-7919-431b-bd6e-3fdd63fec66e
javax.net.ssl.SSLHandshakeException: (certificate_unknown) PKIX path building failed
Caused by: sun.security.provider.certpath.SunCertPathBuilderException:
unable to find valid certification path to requested target
```

Java 25.0.2, Maven 3.9.11, PostgreSQL 17.7 and PDFBox were available locally. Java 21 also failed certificate validation with its default roots. Docker Desktop was unavailable, so tests used native local PostgreSQL. Gemini's API key was present; the configured model was `gemini-2.5-flash`. No credentials were printed or changed.

Real provider verification succeeded with the Windows machine's existing trusted roots:

```
-Djavax.net.ssl.trustStoreType=Windows-ROOT -Djavax.net.ssl.trustStore=NUL
```

Certificate verification remained enabled. These options were used in test processes and added to the existing local IntelliJ `EduRiteApplication` run configuration in ignored `.idea/workspace.xml`. They are Windows development settings, not production Linux configuration. No global trust store was modified. An already running backend must be restarted to load rebuilt code and those JVM options; it was not restarted against the learner database during verification.

## Changes

* `TranscriptExtractionService.java`: allow up to 2,000 characters for the full stated admission declaration; retain 200-character limits on short fields and all mark/level checks. Log original exceptions with stack, correlation ID and processing stage. Include the rejected field name/type in validation errors without logging its contents.
* `GeminiService.java`, `AiServiceException.java`: preserve original transport/response-parser causes. Identify TLS failures separately from timeouts.
* `StudentService.java`: retain extracted readings in history for review; upload/retry no longer automatically adds marks or fills qualification/school/grade. Existing marks remain unchanged until explicit profile confirmation, including when learner identity matches.
* `StudentPages.tsx`: show a single current transcript status, processing only during a pending request, and the current extraction outcome afterward. Reset stale upload/retry mutation errors when starting the other operation. Keep academic preview status and add the missing transcript metadata types.
* Regression tests: `TranscriptExtractionServiceTest.java`, `StudentServiceTest.java`, `GeminiDocumentFailureTest.java`, `StudentTranscriptStatus.test.tsx`.
* Opt-in real verification: `StoredTranscriptLiveIT.java`, `StoredTranscriptHttpLiveIT.java`. The `IT` names keep account-specific live diagnostics out of the default unit test discovery.

## Actual verification

The rendered affected PDF was inspected and compared with the real pipeline's results:

| Subject | Percentage | Printed level |
| --- | ---: | ---: |
| English Home Language | 60 | 5 |
| Afrikaans First Additional Language | 35 | 2 |
| Mathematics | 73 | 6 |
| Life Orientation | 67 | 5 |
| Geography | 74 | 6 |
| Life Sciences | 64 | 5 |
| Physical Sciences | 60 | 5 |

The real extraction passed with seven subjects and the complete 298-character declaration. No marks were inferred or fabricated. Private provider/output JSON and the rendered PDF are retained only in ignored `backend/target/` artifacts.

The Spring HTTP integration test used a separately created local `transcript_verify_*` PostgreSQL database, real migrations, application controllers/services, real file storage, and real Gemini OCR. Only the unused SES email client was replaced. Authentication used Spring Security's test principal.

It verified:

1. Save a synthetic learner's existing mark (99%) through the profile API.
2. Upload the affected PDF through the multipart transcript endpoint.
3. Existing marks remain unchanged, despite extraction having completed successfully.
4. Fetch extraction history and verify all seven percentages in the preview against the certificate.
5. Explicitly confirm the extracted rows through the profile update endpoint with the expected saved baseline.
6. Fetch the profile in another request and verify all seven confirmed results persist in PostgreSQL.
7. Download the stored PDF and verify byte-for-byte equality.
8. Upload an unreadable PDF; confirm a correlated failed extraction with no subjects, and verify the seven saved marks survive failure and a subsequent profile reload.

The final `StoredTranscriptHttpLiveIT` report records one test, zero failures, zero errors and zero skips. The unreadable-PDF check produced reference `8ce28ea0-95f0-4f56-9e23-8d46bf2cd028`, with the original PDFBox `IOException` retained in the log under stage `PDF_PARSING`. The isolated verification database is absent after cleanup; evidence files remain available locally.

This is real OCR and database evidence, supplemented by UI/regression tests. It is **not a manual browser click-through**. The React test runs the real profile component and query/mutation lifecycle with controlled service responses to verify a single status across processing → failure → retry completion.

Additional checks passed: 51 focused backend regression tests (extraction, profile preservation/review, provider cause preservation and configuration/response contracts), 42 frontend tests (academic draft/replacement rules, section routing and the transcript status lifecycle), TypeScript checking and the frontend production build. The build reported its existing Browserslist age and bundle-size warnings.

Initial evidence logs: `transcript-stored-live.log`, `transcript-stored-trusted.log`, `transcript-stored-shape.log`. Successful evidence: `transcript-fixed-tests.log`, `transcript-http-live.log`, `transcript-http-final.log`, `transcript-status-tests.log`, `transcript-frontend-tests.log`, `transcript-frontend-build.log`. Logs and test artifacts are ignored, not committed.

## Reproduction

From `backend/`, enable `EDURITE_STORED_TRANSCRIPT_LIVE=true`, use the Windows trust JVM options above if required on this machine, then run `mvn -Dtest=StoredTranscriptLiveIT test`. This reads the matching stored reference from the configured local database and never writes learner records.

For the HTTP journey, explicitly provide `EDURITE_TRANSCRIPT_HTTP_DB=jdbc:postgresql://127.0.0.1:5432/transcript_verify_<unique_suffix>`, `EDURITE_TRANSCRIPT_HTTP_USER`, `EDURITE_TRANSCRIPT_HTTP_PASSWORD`, and `EDURITE_TRANSCRIPT_PDF` pointing to the affected local file, then run `mvn -Dtest=StoredTranscriptHttpLiveIT test`. Create the isolated database first. The test refuses to run unless its database URL matches that local verification database pattern. Credentials should be supplied privately via environment variables.

No deployment or production mutation was performed. The original learner's saved marks and transcript history were not changed. The affected PDF is accessible locally, so there is no missing-file blocker.
