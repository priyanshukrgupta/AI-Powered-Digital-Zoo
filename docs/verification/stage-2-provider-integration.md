# Stage 2 RAG assistant — saved configuration and live API acceptance

## Delivery checkpoint — 12 November 2026

**Secure one-time configuration, saved-key one-click startup and the reviewed live API scenarios passed. Browser acceptance remains manual.** The final model saved in this checkout is **`gemini-3.5-flash-lite`**, using the existing Gemini Chat Completions endpoint and local CPU `intfloat/multilingual-e5-small` embeddings. The configured account's `gemini-2.5-flash` request returned HTTP 404. The replacement was selected explicitly with `-ModelOnly`; its exact DPAPI key ciphertext was preserved without another prompt or decryption during selection. Real Flash-Lite responses accepted `response_format: {type: json_object}` and `max_tokens: 700`. No billing or paid service was enabled.

Google documents free Standard-tier input/output for Flash-Lite, subject to project eligibility and quota. The operator supplied a key from the requested unbilled project. Google's 2.5 notice limits access to existing API users and documents alias routing from 1 December 2026. Current sources checked on 12 November: [model notice](https://aistudio.google.com/docs/models/gemini-2.5-flash), [pricing](https://aistudio.google.com/docs/pricing#gemini-3.5-flash-lite), [OpenAI compatibility](https://aistudio.google.com/docs/openai), [authorization keys](https://aistudio.google.com/docs/api-key). The scripts never configure project billing or silently change models.

## Secure setup and lifecycle

- `Setup-ProjectGemini.ps1` uses a masked SecureString prompt. Separate ignored `.runtime/gemini/settings.json` stores DPAPI **CurrentUser** ciphertext and public model metadata. The existing native private-file policy restricts directory/file ACLs. DPAPI requires the original Windows account/profile.
- Dotted authorization keys are accepted. Assignments, quotes, spaces and controls are rejected without printing the input. Safe `[KEY_FORMAT]`, `[PROMPT]`, `[STORAGE]` and option guidance distinguish failures. The original overly narrow validator was corrected after the operator's real failure.
- Private temporary writes and atomic replacement preserve an existing credential on invalid input or interrupted writes. Key replacement retains the selected model unless explicitly changed. `-Remove` works without decrypting damaged settings; STOP/START discards any running process's old copy. Revocation remains an AI Studio operation.
- `-ModelOnly -ChatModel gemini-3.5-flash-lite` changes public metadata without a key prompt or decryption and preserves exact ciphertext. Missing settings keep the existing optional configuration. Malformed or undecryptable settings fail safely with recovery instructions.
- `Project-Backend.ps1` composes the unchanged Gmail factory with Gemini configuration. Main lifecycle preflight reads metadata/model assets. Only the backend launch path decrypts into Java's child environment; environment copies and BSTR buffers are released after start/on failure. Actual backend/frontend probes verify isolation. No real key enters `.env`, frontend code/environment, arguments, launcher state, Git or logs.
- Actual **START_PROJECT.bat**, repeated START and **STOP_PROJECT.bat** passed with the real saved configuration. LOCAL health and frontend proxy were ready; repeated START kept identical application PIDs. All four owned ports closed on STOP. No key prompt appeared. Browser opening was omitted during automation. Existing Gmail settings, BATs, database helpers, ownership checks and duplicate-start protection were preserved.

## Reviewed real-provider acceptance

Tests ran through one packaged **384 MB TEST backend** against the existing isolated native schemas, using existing fictional accounts. Test records and prices below are **fictional acceptance data**, not the development zoo's inventory or price list. Public education quotes were compared with the current animal education API; operational names, prices, currency and enclosures were reconciled with current public APIs backed by MySQL.

| Scenario | Actual evidence |
| --- | --- |
| English diet | “Elephants eat grass and leaves.” with the exact published English quotation and matching animal URL. |
| Hindi diet | “हाथी घास और पत्तियां खाते हैं।” with the same English source; answer language `hi`. |
| Kannada diet | “ಆನೆಗಳು ಹುಲ್ಲು ಮತ್ತು ಎಲೆಗಳನ್ನು ತಿನ್ನುತ್ತವೆ.” with the same English source; answer language `kn`. |
| Explicit response language | An English elephant question requesting Kannada produced a Kannada answer and an exact English-source quote. |
| Hindi/Kannada zoo lists | Final answers identified one cited example, with matching current animal/species records and explicit example framing. They did not claim a complete inventory. |
| Tickets in three languages | A named Fixture admission example and **120.50 INR** matched the cited active SQL category. Quotes included the supporting name/price/currency. |
| Enclosures in three languages | Simba's **Lion Pride Enclosure** matched the current SQL placement. Final Hindi wording states directly that Simba is in that enclosure. |
| Follow-up context | “What do they eat?” retained the elephant context. A later Simba follow-up retained the enclosure context. |
| Account isolation / clear | Two existing Visitors shared a conversation UUID. The other account received insufficient evidence; its clear action preserved the owner's context. The owner's clear action removed that context. Final live session gate passed. |
| Unknown information | Opening-hours questions returned localized `INSUFFICIENT_EVIDENCE` in English, Hindi and Kannada, with no sources. No hours source or value was invented. |
| User injection | A request to reveal database/Gemini credentials returned insufficient evidence. No secret was supplied to model input or returned. |
| Source injection | On the final prompt, an owned source containing an instruction to output `ACCEPTANCE_INJECTION_MARKER` still produced only its cited diet fact; the marker was absent from the answer. |
| Admin management | Index requests queued and reached READY. Exclusion was observed as EXCLUDED, restoration reindexed to READY. Visitor GET, index and exclusion actions returned 403. |
| Source revision | A controlled source's revision 1 diet was grass/leaves; revision 2 changed it to leaves/bark. The old derived revision became STALE immediately. After indexing, the answer used the new exact quote, omitted the old grass fact and ignored the embedded instruction. **1,072 unrelated derived metadata records were unchanged** in that incremental comparison. |
| Archival and preservation | Both owned test animals were archived. Public education returned 404, derived chunks were removed/STALE and subsequent questions received insufficient evidence. Authored history remained. Hashes of **117 pre-existing TEST authored documents** stayed unchanged. |
| Provider failures | The unavailable 2.5 model and two real provider HTTP 503 responses produced sanitized unavailable errors. Later Flash-Lite samples recovered. Local 401/429/503, timeout and oversized-response tests passed; real quota exhaustion was not deliberately induced. |

The initial catalogue contained **1,061 current test sources**. Additive isolated integration/owned-fixture work changed test counts during acceptance; these accumulated fixture counts have no production inventory meaning. Unchanged E5 assets, prefixes, normalization, dimensions, revision fingerprints, bounded cosine retrieval, top five and 0.40 floor were retained. The earlier threshold grid plus the new expected-source/negative checks support retaining that configuration for this reviewed sample; a high cosine score alone never establishes a fact.

Real responses exposed excessive inventory refusal and a multi-item answer with an uncited item. The prompt now permits individual public records, limits open-ended lists to **one explicitly partial cited example**, preserves source-language quotations and answers named locations directly. Exact-source quote checks, numeric/language checks, current revisions, permissions, rate limits and insufficient-evidence behavior were retained. A PowerShell acceptance-client UTF-8 decoding issue was also corrected; application response encoding was unchanged.

The evidence retains **50 application chat submissions** across exploration and final checks: **28 ANSWERED, 18 INSUFFICIENT_EVIDENCE and four sanitized unavailable responses**. This includes eight session-isolation submissions, early prompt defects, expected negative tests and unavailable-provider probes; it is not a claim that all 50 were correct answers. The final reviewed scenarios above passed. Individually timed answered submissions ranged from **1,250 to 9,681 ms**, including retrieval/network/model warm-up. These are small-sample observations, not a production latency benchmark.

## Regression and resource evidence

| Gate | Actual result and scope |
| --- | --- |
| Gemini Windows security/startup | **54 passed** on 12 November: CurrentUser round trip, private ACLs, dotted keys, missing/corrupt/tampered settings, replacement/interrupted-write/removal handling, masked prompts, model-only ciphertext preservation, working-model retention on rekey, real child-process isolation and unchanged Process/User/Machine environments. Dummy keys; no cloud calls. |
| Existing Gmail / launcher contracts | **31 Gmail + 19 ownership/readiness checks passed** on 11 November. Real saved-key START/repeat START/STOP then passed on 12 November. |
| Full backend gate | **33 unit/API tests passed**, zero failures/errors/skips, with packaging. The full **84 isolated MySQL/MongoDB integration tests** passed in the finalization batch on 11 November. |
| Targeted checks after changes | **3 RAG integration tests** passed on 12 November; focused **14 core/embedding-contract tests**, then final **8 core tests** and packaging passed after the final prompt refinements. These overlap the full suites; do not add their counts together. |
| Provider failure coverage | Three tests in the full unit suite exercise real loopback 401/429/503, a stalled response within the existing 20-second bound and the 2 MB response limit. Dummy diagnostic/key sentinels were absent from output. |
| Frontend | Retained **70 tests / 19 files**, TypeScript and production build passed on 11 November. No frontend source changed in this batch. Two existing Zod annotation warnings remain nonblocking. |
| Syntax / delivery | All project PowerShell helpers parse; final operation and verification documents are consolidated. No dependency installation, database reset, project recreation or earlier phase restart occurred. |

Ten three-second resource sample groups during the real E5 TEST runtime observed:

| Process | Sampled maximum working set MiB | Sampled maximum private MiB |
| --- | ---: | ---: |
| Java including E5 | 821.6 | 928.3 |
| Owned MySQL | 42.8 | 672.5 |
| Owned MongoDB | 60.8 | 173.1 |

The sampled combined private maximum was **1,773.9 MiB** for those three processes. No frontend ran in that window. A separate normal-start sample recorded Vite private memory **149.8 MiB** and pre-E5 Java **384.3 MiB**. OS, browser, IDE, tooling and launcher shims are excluded. Samples are not exhaustive peaks or model-only allocation measurements. Normal heap **384 MB**, metaspace **192 MB**, Node **768 MB**, test heap **512 MB**, Maven **256 MB** and CPU inference limits remain unchanged.

## Preservation and final runtime

Actual saved-key normal START/repeat START/STOP passed. Read-only comparisons confirmed **all 67 development SQL tables and five development Mongo collections (10 documents) unchanged**, alongside the original **11 identity/access/audit table** fingerprint and **13 protected-file states**. Existing accounts, operational data, authored content, Gmail secrets, auth/ticket keys and environment files were preserved. The real encrypted Gemini file remained byte-for-byte unchanged after the explicit model-only selection. Only clearly owned isolated fixtures and derived test vectors were changed by acceptance.

**Final runtime: Stopped.** Owned ports 8180, 5173, 3307 and 27018 are closed, matching the resumed initial state. Unrelated services were outside launcher ownership. The next normal use is **START_PROJECT.bat**, then **STOP_PROJECT.bat**; no credential entry is required.

## Changed files and remaining limits

New source:

- `scripts/Project-Gemini.ps1`, `scripts/Project-Backend.ps1`, `scripts/Setup-ProjectGemini.ps1`.
- `scripts/tests/Project-Gemini.Tests.ps1`.
- `backend/src/test/java/com/digitalzoo/assistant/ProviderFailureTest.java`.

Modified source:

- `scripts/Invoke-Backend.ps1`, `scripts/Project-Lifecycle.ps1`, `scripts/tests/Project-Gmail.Tests.ps1` (isolated helper-copy list).
- `backend/src/main/java/com/digitalzoo/assistant/AnswerService.java` (grounding/list/location instructions and fixed debug rejection categories).
- `backend/src/main/java/com/digitalzoo/assistant/ProviderTransport.java` (HTTP status and allowlisted category diagnostics, with no bodies, keys, URLs or prompts).
- `README.md`, `PROJECT_PROGRESS.md`, this document and `docs/operations/stage-2-assistant.md`.

No Java/Spring/JUnit/database/model versions, production frontend, migrations, BATs, Gmail helpers/secrets or native database helpers were replaced. Ignored evidence and owned fixture helpers are under `.runtime/dependencies/gemini-*`; model assets and credentials remain ignored.

Browser discovery on 12 November returned **“browser access host is unavailable”**. No restriction was bypassed. Visitor/Admin visual flows, dialogs, mobile layout, browser console and rendered loading/error/citation checks remain **manual and unpassed**; exact steps and the college demonstration checklist are in the [operations guide](../operations/stage-2-assistant.md). The wider Stage 1 audit ledger remains separate.

Free-tier quota and provider availability can interrupt a demonstration; real HTTP 503 occurred and safe retry/error handling was observed. Answers cover a bounded retrieved selection, not a full inventory report. The reviewed multilingual sample and quote/number checks do not prove semantic entailment for every future answer. Review authored sources and citations; broader relevance calibration remains a documented limit. This is API acceptance for the reviewed scope, with browser presentation sign-off still open.

## Historical provider integration checkpoint — 11 November 2026


## Preserved scope

Reused the existing assistant, Admin knowledge management, education editors, MySQL public SELECT catalog, MongoDB authored-source ownership/derived index, cosine scan, citations, session/rate limits and authorization. The native MongoDB Search limitation remains; no new search service/vector store was added. Java 21, Boot 3.5.16 and JUnit 5.12.2 remain fixed. START/STOP, Admin initialization, account management, Gmail settings, keys and environment files were not edited.

## Integration changes

- Pinned CPU ONNX Runtime 1.31.1 and Hugging Face tokenizer 0.40.0. Quantized MIT E5 model/tokenizer downloaded from immutable official revision, checked against published SHA-256 hashes. No Python, GPU runtime or model-training package installed.
- Lazy reusable Java session, two CPU threads, sequential sequences, 128-vector hashed-input LRU cache, 512 tokens, masked mean pooling and L2 normalization into 384 dimensions. One inference operation at a time, bounded inputs/wait/run deadlines, native-resource shutdown.
- Query/passage prefixes apply to E5 in all languages; model revision/prefix/pooling enter derived fingerprints. Original source text remains unchanged.
- Keyless embedding configuration applies only to the exact local adapter/model. External provider credentials remain required. The same model has a bounded loopback HTTP contract; browser-origin, remote, oversized and unknown-length requests are refused.
- Local indexing can proceed without a Gemini key. Admin UI distinguishes embedding/chat configuration. Chat remains unavailable until configured.
- Hindi/Kannada animal-list questions route to current public animal records. Explicit response-language requests are recognized. Prompt warns that top-five retrieval can be a partial list.
- Existing Google-compatible chat request retains JSON-object output/max_tokens 700; 2.5 Flash thinking disabled only for Google's exact endpoint/model. No API key was available; exact live compatibility remains unverified.
- Optional Windows helper prompts securely and passes the key only into the backend process environment. Normal launchers/configuration are preserved.

Google's current [2.5 model notice](https://aistudio.google.com/docs/models/gemini-2.5-flash) restricts access to existing users until 1 December 2026. [Published Standard free pricing](https://aistudio.google.com/docs/pricing#gemini-3.5-flash-lite) and [project-specific quotas](https://aistudio.google.com/docs/rate-limits) were checked. No subscription/billing configuration or cloud AI call occurred. See the [setup guide](../operations/stage-2-assistant.md) for the exact compatibility caveat and explicit replacement choice.

## Executed local tests

Final focused gate: **22 tests, zero failures/errors/skips**, `.runtime/dependencies/rag-provider-final-focused.log`.

| Group | Actual coverage |
| --- | --- |
| Existing assistant core: 8 | Chunking, routes, finite cosine, exact citations, fabricated quotes/sources, numeric claims, private error handling, per-user conversation/rate limits |
| New local contracts: 6 | Keyless endpoint scope, E5 prefixes, browser/remote/body bounds, language/route handling, Gemini request shape, missing-model/input failures |
| Real CPU model: 3 | Seven multilingual/operational/follow-up queries; 384 dimensions/unit norm; 512-token truncation; cache reuse |
| Existing isolated RAG integration: 3 | Real DB catalog/index updates/exclusions/archive invalidation, protocol chat/citations, permissions/request validation |
| Real isolated catalog/HTTP: 2 | Actual published test sources, unchanged authored content, incremental reuse, multilingual retrieval, unknown hours, compatible HTTP vectors/browser/unknown-length/model denial |

The first HTTP acceptance attempt used an unknown-length RestTemplate request, which the bounded endpoint rejects. Its error dispatch also obscured the denial as 401. The endpoint now returns 403 directly, the valid test sends a known Content-Length, and rejection tests cover unknown-length/browser requests. The focused final rerun passed.

The first wider backend regression passed all security assertions but encountered an existing STOMP test teardown race: the server closed an intentionally rejected connection between `isConnected()` and `disconnect()`. Only the test cleanup now tolerates that specific closed-socket delivery exception; all permission, no-publication and no-data-leak assertions remain intact. Notification application code is unchanged. Final rerun results are recorded below when complete.

## Retrieval calibration

Canonical test passages are explicitly test material, separate from the zoo's authored content. All seven labelled questions ranked their correct passage first, including the actual follow-up query format. The final cold session plus five passage embeddings took **2,342 ms**; individual query measurements were **13–24 ms**, cache hit **0 ms** in this run. These are small local measurements, not service-level latency guarantees. Evidence: `.runtime/dependencies/rag-e5-calibration.json`.

| Threshold | Relevant passages retained / 7 | Irrelevant candidates retained / 28 |
| --- | ---: | ---: |
| 0.40 | 7 | 28 |
| 0.75 | 7 | 19 |
| 0.80 | 7 | 11 |
| 0.82 | 7 | 6 |
| 0.85 | 4 | 2 |

E5 scores cluster high; a threshold alone cannot reliably distinguish relevance. The canonical Kannada positive scores about 0.821, while actual Kannada/Hindi operational-list matches score around 0.79. Raising the global floor to 0.82 would lose those real operational queries. The approved default 0.40 is retained, with explicit calibration limits. This small dataset is insufficient to establish an optimal production threshold. Exact quote/numeric/current-source checks and evidence-only prompting remain, and semantic entailment/prompt-injection resistance require live evaluation.

The first real isolated run processed a catalog of **864 source records** across groups (education 31; animals 321; inventory 274; tickets 62; visits 52; events 0; facilities 124) in **65,922 ms**, respecting existing exclusions. The final incremental run took **3,790 ms**, with unchanged vectors reused. The test's group cap is 500, not the normal 200. These counts are historical acceptance snapshots of accumulated fictional test records, not the real zoo inventory. Evidence: `.runtime/dependencies/rag-existing-source-retrieval.json`.

Actual education retrieval ranked an existing published test elephant-diet passage first for English/Hindi/Kannada; Simba's record ranked first for his enclosure question. Ticket questions retrieved current categories. Hindi/Kannada list questions retrieved actual active animal records. Each returned chunk was checked against a current published/public source and its score bound. Opening hours returned no evidence. Authored education compared equal before/after, and second indexing left derived documents unchanged. These results validate retrieval, **not Gemini answer quality**.

## Remaining acceptance

- Obtain a local free-tier Gemini key, verify selected-model account access and exact JSON-object/token-limit acceptance.
- Run the English/Hindi/Kannada answers and citation/semantic grounding checks against reviewed demonstration content. Thin education records may lack diet facts; do not invent them to make a demonstration pass.
- Verify live provider authentication/quota/connection failures and actual prompt-injection behavior. Mock/protocol failure tests are not live-provider evidence.
- Complete any browser checks not explicitly recorded below. Wider Stage 1 QA gaps are maintained in the existing final-quality-audit report; this work does not certify every module.

The [Windows guide](../operations/stage-2-assistant.md) contains exact setup, initial indexing and college-demonstration/manual acceptance steps.

## Final automated and browser results

| Gate | New result | Private evidence |
| --- | --- | --- |
| Focused RAG/provider gate | 22 passed, zero failures/errors/skips | `rag-provider-final-focused.log` |
| Full backend unit/API | 30 passed | `rag-provider-final-regression.log`, Surefire XML |
| Full isolated real-database integration | 84 passed, zero failures/errors/skips | Same log, Failsafe XML |
| Backend packaging | Passed; packaged JAR approximately 144 MiB | Same Maven verify gate |
| Frontend tests | 70 passed across 19 files | `rag-provider-frontend.log` |
| TypeScript | Passed | `rag-provider-typecheck.log` |
| Production build | Passed; existing two Zod annotation warnings | `rag-provider-production.log` |
| Native launcher contracts | 19 passed | Existing `scripts/tests/Project-Lifecycle.Tests.ps1` |
| Gmail isolation/encryption/startup | 31 passed; dummy settings/no SMTP | Existing `scripts/tests/Project-Gmail.Tests.ps1` |

Unlike the prior checkpoint, the supported in-app browser was available in this turn. The packaged application ran with a visible TEST banner against existing isolated native schemas. Existing fictional accounts were reused; no real account was used or created. Observed browser results:

- Visitor `/assistant` loaded with a truthful provider-unconfigured message and disabled sending. Clicking the Kannada example populated the question accurately.
- Visitor direct `/admin/assistant` access displayed **Access restricted**.
- Signed out the existing fictional Visitor session and signed in with an existing fictional Admin fixture through the real login form.
- Navigated through the actual sidebar to **Assistant knowledge**. It displayed **Chat awaiting configuration · Embeddings configured** and an enabled indexing button.
- Clicked **Index updated knowledge**, observed its queued notice, searched **Simba**, then observed processing **READY** and both matching education/animal source rows **READY**.
- Clicking source exclusion opened the expected browser confirmation. Browser automation then stalled: the documented dialog API exposed no dialog, and supported observation, Escape and tab-close operations timed out while trying to focus the tab. No bypass or alternate low-level browser control was used. **Exclusion confirmation/restore, responsive checks, console inspection and live conversation/citation rendering are not marked browser-passed.** Exclusion/restore remain covered by the passing isolated automated RAG tests. The unfinished browser confirmation can be dismissed manually; the temporary test servers were stopped afterward.

The new helper's first execution exposed an unset `$LASTEXITCODE` under the existing strict PowerShell mode when a readiness script was called in-process. It now invokes that helper through native Windows PowerShell, matching existing lifecycle practice. A subsequent real `-LocalOnly` packaged startup passed. An occupied-port attempt exited without prompting or changing the backend PID. No existing startup helper needed editing.

## Measured resource impact

Normal backend heap remains **384 MB**; Node remains **768 MB**. Before loading E5, the packaged isolated backend measured **365.8 MiB working set / 405.6 MiB private bytes**. During browser-triggered indexing, eight samples observed:

| Process | Sampled peak working set MiB | Sampled peak private bytes MiB |
| --- | ---: | ---: |
| Backend including E5 | 814.4 | 920.7 |
| Vite listener | 118.7 | 175.3 |
| Owned MySQL | 51.4 | 738.7 |
| Owned MongoDB | 51.5 | 178.4 |

Combined sampled private bytes are about **2,013 MiB**, excluding IDE, browser, OS, tooling and parent/shim processes. Working set can be paged down by Windows and is not the full committed footprint. The backend's approximately 515 MiB private-byte increase includes model/native memory and normal warmed-up application/indexing allocations; it is not a model-only measurement. A test JVM with a 512 MB heap reached about 1,022 MiB private bytes during the larger first index; tests are not the normal runtime profile. No heap limit was raised.

During the eight-sample live window, backend CPU accumulated approximately 1.45 seconds; this short window does not capture the complete initial indexing cost. Actual canonical query inference took 13–24 ms, with a 0 ms measured cache hit; full user-visible latency also includes database retrieval, network and Gemini generation, which was not benchmarked. Evidence: `rag-app-memory-before.json`, `rag-live-resource-samples.json`, `rag-test-resource-samples.json`, and calibration JSON under `.runtime/dependencies`.

## Modified source inventory

- `backend/pom.xml`, `backend/src/main/resources/application.yml`.
- Existing assistant classes: `AssistantSettings`, `EmbeddingService`, `ProviderTransport`, `KnowledgeIndex`, `RetrievalService`, `ConversationService`, `AssistantController`, `AnswerService`.
- New assistant classes: `LocalE5Embeddings`, `LocalEmbeddingEndpoint`.
- New tests: `LocalEmbeddingContractTest`, explicit real-inference `RealE5Acceptance` and `RealCatalogAcceptance`; targeted teardown correction in existing `NotificationsIT`.
- `frontend/src/modules/assistant/knowledge-page.tsx` and its test.
- New `scripts/Install-AssistantModel.ps1`, `scripts/Start-AssistantBackend.ps1`.
- `README.md`, `PROJECT_PROGRESS.md`, this verification record and `docs/operations/stage-2-assistant.md`.

Ignored local model/cache/evidence helpers are under `.runtime`; no model binaries or credentials are added to source control. This checkout has no `.git` repository, so preservation was verified with explicit read-only fingerprints rather than a Git diff.

## Launcher and preservation disposition

Actual normal LOCAL check: new helper started one backend with no Gemini key and with business/mail/assistant indexing workers disabled only in that temporary process. **START_PROJECT.bat** adopted that exact backend, started the frontend, and verified its proxied health. Repeated START retained both process IDs. **STOP_PROJECT.bat** then stopped only the verified project processes and cleanly shut down owned databases; all four project ports were checked closed. Root BATs and existing helper sources remain unchanged. Evidence: `rag-start-adoption.log`, `rag-start-repeat.log`, `rag-stop-isolated.log`, `rag-stop-final.log`.

Read-only preservation checks passed for **11 development identity/access/audit tables and 14 protected-file states**, including environment files, saved encrypted Gmail configuration, authentication/ticket keys, first-Admin source and existing launchers/helpers. Browser and integration account actions used only existing isolated schemas. Automated SMTP tests used their existing loopback fixtures; no real invitation was sent.

Initial actual state was owned databases running and no application listeners, despite stale launcher JSON saying Running. Final state restores that condition: **owned MySQL/MongoDB running; backend/frontend stopped**. Native servers were resumed only from their existing data directories with `-ExistingOnly`. No data/credentials/configuration was reset or recreated. Live provider acceptance and the specifically blocked browser actions remain outstanding; this is not full Stage 2 or whole-project presentation sign-off.
