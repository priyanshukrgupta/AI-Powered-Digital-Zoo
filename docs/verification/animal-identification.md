# Animal identification verification — updated 15 December 2026

## Current coverage expansion

The later coverage update enables nine categories, including **Cattle**, while retaining independent information panels and original model assets. See the [current expansion report](animal-identification-expansion.md) for all accepted/rejected samples, disabled candidates, the mixed-image regression correction, actual cattle/no-match/retry browser results and updated resource measurements. The earlier delivery below remains historical evidence and is not overwritten or counted as new independent testing.

## Independent information update — 15 December

**Implementation and the recorded automated/browser gates are complete; the manual gaps below remain explicit.** Preserved the previous delivery, all 24 initially changed/new files, fixed FP32 weights/preprocessing/rejection and the RAG implementation. No dependency, schema, launcher, environment, saved credential or authored-production-content changes. Evidence for this update is ignored under `.runtime/dependencies/identification-update`; the 14 December evidence/report below is retained as the historical model/photo baseline.

Before: an accepted model category was changed to unsupported when catalogue matches were empty, and SQL failure could lose the prediction while occupying the recognition worker. After: recognition returns its accepted category immediately; separate authenticated/no-store general-reference and public-zoo endpoints have independent statuses. Two UI panels load/retry separately. Unsupported/uncertain outcomes mount neither information lookup.

| Gate | Actual result |
| --- | --- |
| Focused backend/package gate | **37 active checks passed**, zero failures/errors. JUnit reports 40 total with three opt-in historical evaluation modes deliberately skipped. `backend-gate.log`. |
| Recognition/image/security contracts | Seven `IdentificationTest` checks pass, retaining content/size/dimension/EXIF, busy/deadline and transient-photo coverage. Two `IdentificationCatalogTest` checks prove SQL failure differs from no matches, no unnecessary Mongo read, and failed Mongo retains SQL matches. |
| External provider/cache | Seven `AnimalReferenceTest` checks pass: reviewed canonical GET/identity/attribution/privacy, invalid category before network, bounded/malformed/missing/wrong identity/disambiguation/licence/redirect responses, timeout, numeric/date Retry-After, single-flight callers, cache reuse/expiry/stale failure/successful refresh/global rate, and the opt-in real lookup. Controlled cases share tests; they are not seven separate providers. |
| Real native HTTP/model | Existing `IdentificationIT` and two new `IdentificationInformationIT` checks pass. The **same real lion photo** remains IDENTIFIED with active matches, empty animal view, newly archived owned animal, no corresponding active species, and a controlled SQL failure. Prediction calls make zero catalogue/reference calls. New endpoint authentication/Staff denial/Visitor and Admin acceptance, no-store, public enclosure/map, published education, exclusion of archived education/private notes and unchanged uploaded-file count pass. |
| Fixture/data isolation | All mutations use existing test schemas and newly owned fixtures. Real SQL reads are filtered by a test spy to this run's IDs, leaving accumulated historical fixtures untouched. No-animal and SQL-failure views are controlled; archived animal/inactive species are actual SQL changes to owned fixtures. General HTTP content is a controlled test bean, never a real invitation/provider call. Initial fixture used unsupported DRAFT; Mongo correctly rejected it. Corrected only the fixture to ARCHIVED; final gate passes without validator/schema changes. |
| RAG compatibility | Eight `AssistantCoreTest`, six `LocalEmbeddingContractTest`, three existing `AssistantIT`, and the opt-in real E5 → vision → vision-close → E5 check pass. Counts are included in the 37, not additional. No RAG production source changed. |
| Frontend | **89 tests / 21 files passed**, one worker; TypeScript and production build passed (9.10 s Vite build). Includes 16 identification component checks with independent loading/failures/no matches/retry/stale attribution/plain-text rendering plus retained upload/camera/resource/session cleanup. Two existing Zod comment-annotation warnings remain nonblocking. Logs `frontend-focused.log`, `frontend-all.log`, `typecheck.log`, `frontend-build.log`. |
| Launcher | **19 ownership/readiness contracts passed**. Actual unchanged STOP safely stopped this exact test backend/frontend and authenticated owned databases. No repeated installation or initialization. |

The real Java-client provider check fetched the **Elephant** article, page 9279/Q7378, revision **1390351498**, 903 characters, CC BY-SA 4.0, retrieved 15 December at 00:48 IST. `real-reference.json` stores source/revision/licence/time/character count, not photos or account details. The four canonical page/entity mappings and provider policies were also verified. A separate live Lion request in the packaged app succeeded and subsequent calls hit its memory cache. No API key, Gemini request or SMTP message was used.

### Actual browser observations for this update

The browser host again reported unavailable; supported native Chrome Guest interaction worked with the existing fictional Visitor and **TEST** banner. No personal browser profile or development account was used.

1. Anonymous identification redirected to sign-in; existing test Visitor sign-in and navigation passed.
2. File chooser selected attributed `named-lion-4.jpg`; browser preprocessing and visible preview passed; real recognition returned **Prediction: Lion**.
3. **About this animal** rendered the live/cached Lion introduction, Wikipedia/CC BY-SA 4.0 links, contributor attribution and retrieval/revision metadata. **In our zoo** separately rendered Nala/Simba, recorded African Lion/Panthera leo, enclosure/location and their existing published descriptions. No individual/subspecies identity was claimed.
4. Chrome's supported responsive device toolbar at **400 × 616 CSS pixels** showed stacked panels, wrapped reference/licence metadata, usable upload/analysis/retry controls and the zoo section below. This is actual browser emulation, not a physical-phone check.
5. Scoped DevTools request blocking of only `/api/v1/identification/general/*` produced **General information temporarily unavailable** and its retry button while the accepted Lion prediction and SQL/Mongo matches stayed visible. This is an actual UI **transport-failure** check, not a claimed live provider outage. Disabled the temporary rule; **Retry general information** restored sourced text without another identification or loss of zoo results.
6. **View zoo map** navigated to the real map/route controls. Returning to identification cleared photo, prediction and information panels. Existing animal-profile URLs rendered correctly; their destination browser check remains the 14 December evidence below.
7. Console review saw the expected initial anonymous `/auth/refresh` 401 in a clean Guest session, the ordinary React development-tools notice and the deliberately blocked-request warning. After authenticated reload, no new JavaScript exception was observed in this flow. This is scoped observation, not a claim of every application request being reviewed.
8. Device emulation was turned off, request blocking disabled and the Guest window closed; absence verified. No camera permission or Windows privacy setting changed.

**Manual/unverified browser items:** physical camera permission/snapshot/retake/indicator shutdown, physical phone/other browsers, Admin visual flow, no-matches and failed-database rendered flows against a real browser, a deliberately slow general provider load, and live browser stale-cache display. Their relevant component/API/provider-fixture checks passed; they are not relabelled as browser passes. Existing TEST categories already have matching records; no historical animal/species was changed to manufacture a live no-match screen. The user can rehearse camera on the presentation browser using the operations guide. Existing wider QA gaps remain separate.

### Resource comparison

One packaged Java backend with **384 MB heap / 192 MB metaspace**, Vite **768 MB Node** and both native databases; actual E5 loaded before vision. No Maven/test JVM ran during measurement. Same existing attributed lion image; three recognition requests overlapped uncached three-query E5 batches. Both models remained usable. Results are small samples, not controlled benchmarks or peak/accuracy guarantees.

| Measurement | 14 December baseline | 15 December update |
| --- | ---: | ---: |
| Model verification/session load (log event) | 108 ms | 51 ms |
| Warm recognition HTTP during E5 work (three samples) | 145 / 124 / 91 ms | **93 / 70 / 62 ms** |
| Complete recognition + E5 pairs | 152 / 127 / 93 ms | 97 / 74 / 64 ms |
| E5-loaded backend private before vision | 897.84 MiB | 898.27 MiB |
| Highest sampled backend private before reference lookup | 932.78 MiB | 934.08 MiB |
| Incremental vision/private over E5 baseline | 34.94 MiB | 35.81 MiB |
| Highest sampled backend private including reference/catalogue | 932.78 MiB | **951.71 MiB** |
| Highest sampled combined Java/Vite/MySQL/Mongo private | 1,884.79 MiB | **1,931.53 MiB** |

The first live general lookup took **802 ms**; another recognition completed in **64 ms** during that lookup. The immediate reference cache hit took **16 ms**, and separate zoo lookup **145 ms**. These are separate HTTP measurements: network wait is excluded from recognition time. Backend sampled private was 18.93 MiB above the previous maximum; combined difference 46.74 MiB also includes different database allocation. Process private memory includes native allocations beyond Java heap; excludes OS, browser, IDE, tooling and launcher shims. Differences do not establish a general performance improvement/regression.

Two initial overlapping requests still yielded exactly one 200 IDENTIFIED and one 429, with one model load. In this run the *first* submitted request lost the race; the old measurement helper timed that request before awaiting the accepted one. Its saved `coldVisionPairMs=151` is therefore **not an accepted cold-recognition latency** and is excluded from comparison. The ignored helper is corrected to time both completions in future; it was not rerun to manufacture a better number. Warm/reference/memory measurements above are unaffected. Raw evidence: `resource-results.json`, `measurement.log`, `runtime.log`.

### Preservation and final state

Before/after read-only fingerprints match **all 67 development SQL tables**, **five authored Mongo collections/18 documents**, identity/audit data and **23 protected-file states**, including environment, keys, saved Gmail/Gemini configuration/helpers, native launchers and both models' pinned assets. No existing production account, animal, media or authored document was changed. Existing model, preprocessing, policy/evaluation source, installer, RAG production code, route/auth/navigation integration and attribution manifest remain unchanged from the initial snapshots. The original 33-photo evaluation is reused, not presented as a newly independent evaluation.

Changed from this update's starting state: recognition service/controller/catalogue, two new Java reference/cache components; one new React information component plus identification page/tests/scoped CSS; focused backend unit/HTTP tests; README, progress and three identification guides. No new package, migration, runtime service or model. Prior changes remain present. Normal next use: **START_PROJECT.bat → Visitor/Admin → Identify an animal**; **STOP_PROJECT.bat** afterward. Final owned runtime is **Stopped**, restoring the initial state.

## Historical baseline — 14 December 2026

## Delivered scope

Transient JPEG/PNG upload and explicit camera-snapshot page at `/identify`, for authenticated Visitor/Admin. The backend uses one local, lazy MobileNetV3-Small CPU session with existing ONNX Runtime. Results are broad predictions plus current public catalogue matches; no individual identity, subspecies guarantee, confidence percentage, photo history or external vision provider. No new dependency, schema, continuously running service, Python installation or credential configuration. Existing zoo/RAG functionality and native launchers are retained.

Read [architecture/model provenance](../architecture/animal-identification.md), [setup/demo/manual checks](../operations/animal-identification.md) and the [attributed evaluation manifest](animal-identification-sources.json). Ignored raw evidence is under `.runtime/dependencies/identification`.

## Model selection and evaluation protocol

The 2.73 MB int8 candidate gave unrelated top labels on actual animal calibration photos with the pinned RGB preprocessing. Its SHA-256 was verified. Comparing the 10.20 MB FP32 reference with exactly the same pipeline correctly recognised representative tiger, elephant and macaw photographs. The reference was selected; the failed quantized candidate is not loaded by the feature. This is a measured candidate rejection, not an assumption that all quantized vision models fail.

Collected **33 independent attributed photographs**, with 33 unique source URLs and SHA-256 hashes. Authors, expected categories, licenses and splits are recorded in the manifest. Thumbnails were obtained under each file's CC BY/CC BY-SA/CC0/public-domain terms; a contact sheet was visually inspected for labels and obvious duplicates. No near-duplicate edits of the same photograph were intentionally split across calibration/evaluation. This is a modest curated evaluation, not training or a representative zoo accuracy dataset. Early search requests encountered rate limiting; a single named-file metadata batch and paced image downloads were used for the final collection. Unused earlier downloads remain ignored and are not evaluation evidence.

The original split has **13 calibration** images and **13 held-out** images: four examples each of lion/tiger/elephant/macaw, two each of leopard/domestic cat/zebra, and four non-animal images (landscape, building, apple, strawberries). Alternating independently authored/located photographs established the split before evaluation. Calibration alone determined main/full-view thresholds (0.60/0.25 category mass and 0.40/0.10 separation), full-field consistency and image-quality rejection. Scores are ranking evidence, not calibrated correctness probabilities.

The first held-out run exposed a taxonomy omission: ImageNet's **tusker** index 101 is an elephant category. It was added to the existing elephant indices 385/386 without changing thresholds. The original held-out evidence is retained. Its corrected rerun is explicitly **retrospective**, so no untouched-holdout accuracy claim is made from that rerun. An additional **seven fresh held-out** photographs, collected after this correction with frozen rules, include two elephants, two people, a car and two Komodo dragons.

| Evaluation | Correct accepted predictions | Incorrect accepted predictions | Rejected | Interpretation |
| --- | ---: | ---: | ---: | --- |
| Original held-out, before taxonomy correction (13) | 4 | 0 | 9 | Lion, tiger and two macaws accepted; tusker omission caused extra elephant rejections. |
| Same held-out after correction (13), retrospective | 6 | 0 | 7 | One lion, one tiger, two elephants and two macaws accepted. The old lion pose and drinking tiger were rejected; all five negative images rejected. |
| Fresh held-out (7), frozen corrected mapping | 1 | 0 | 6 | Elephant portrait accepted; another elephant uncertain; both people, car and both unsupported Komodos rejected. |
| Degradation/mixed probes (4, derived calibration images) | 0 | 0 | 4 | Strong blur, heavy obstruction, partial crop and equal lion/tiger composite rejected. These are not independent accuracy samples. |

Calibration includes a lion cub mistaken by the raw classifier for another animal and a distant elephant dominated by scenery; the rejection policy refuses those examples. The drinking tiger's raw classifier chose tiger cat. One fresh elephant remains uncertain despite being an elephant. These are observed false rejections, not hidden successes. The generic macaw/elephant categories do not prove fine-grained species distinctions. Unsupported/OOD detection is incomplete by nature; zero accepted errors in this small set is **not** a universal reliability guarantee. Backgrounds, juvenile animals, difficult poses, drawings/screens, mixed scenes and future uploads can still fail. The UI explicitly requests one clearly visible animal.

Raw files: `calibration.log`, `reference-calibration.log`, `comparison.log`, `original-held-out-evaluation.json`, `held-out-evaluation.json`, `fresh-held-out-evaluation.json`, `degraded-evaluation.json`, `contact-sheet.png`. The comparison/calibration records include exploratory failures. Optional evaluation test branches are skipped unless explicitly selected; they are not counted as passed.

## Automated/application checks

| Gate | Actual result |
| --- | --- |
| Identification and affected RAG unit/contracts | **21 passed**, zero failures/errors: seven image/policy/service checks plus eight assistant-core and six local-embedding contracts. Content validation, pre-decode bounds, RGB/NCHW/normalisation, JPEG orientation, missing/corrupt assets, no individual-identity claim, live catalogue use, rate limits, first-request serialization and busy retention after a simulated deadline are covered. |
| Existing RAG HTTP integration | **3 passed** on the existing isolated MySQL/Mongo schemas. This is the existing loopback provider fixture, not a new Gemini cloud acceptance claim. |
| Identification HTTP integration | Passed real authentication, Visitor/Admin access, pure Staff and anonymous denial, actual pinned lion inference, no-store, no secret/confidence fields, active/archive/inactive catalogue changes, unchanged uploaded-file count, invalid/oversized/empty/missing images. Final package gate passed at 23:58 IST (`http-final.log`). The initial test fixture collided with an existing unique species name; the fixture now uses a unique explicitly fictional taxon instead of altering the existing species. |
| Missing-model application | Passed: full Spring application starts with an absent vision directory; signed-in status says not installed; existing public animals and database health still work. |
| Shared native resources | Passed real E5 embedding → vision inference → vision cleanup → a new 384-dimensional E5 embedding. Vision shutdown does not close RAG's environment. |
| Frontend regression | **84 passed across 21 files**, zero failures. Includes 11 new identification tests; the focused identification/assistant run also passed 14 tests. |
| Frontend types/build | TypeScript passed; production build passed (11.28 seconds). Two existing Zod annotation warnings remain nonblocking. |
| Native launcher contracts | **19 passed** with no process/database changes. Actual unchanged STOP safely stopped the owned isolated backend/frontend and native databases. Installer rerun verified all three installed assets without downloads or prompts. |

New component tests cover upload/preview/submission/result navigation, uncertainty/unsupported/unavailable/retry states, size/type checks, browser resize/orientation/bitmap cleanup, explicit video-only rear-camera request, denied permission/insecure context, snapshot capture, stream closure on stop/capture/account change/navigation and closure after a late permission response. Hardware-camera acceptance remains separate below.

The final real-model/missing-model package gate executed ten active checks successfully; two other opt-in evaluation modes were deliberately skipped. Counts overlap earlier gates and must not be added. The final HTTP missing/empty-part and packaging check also passed in `http-final.log`. No unrelated full backend regression or completed setup phase was restarted.

## Actual native Chrome workflow

The browser connector initially reported **“The browser access host is unavailable.”** A supported native Chrome fallback worked. A new Guest window used an existing fictional Visitor in the **TEST** environment, leaving personal profiles/development accounts untouched.

Observed and passed through actual UI:

1. Anonymous `/identify` redirects to sign-in.
2. Test Visitor signs in; the new sidebar/discovery link is visible.
3. File chooser selects attributed `named-lion-4.jpg`; browser preprocessing/preview renders the photo.
4. **Identify animal** obtains real **Prediction: Lion**, **African Lion — Panthera leo**, and catalogue links to Nala/Simba. Text explicitly separates catalogue matches from photographed individual identity.
5. Opening Simba's link loads its existing public animal profile, scientific name and habitat. Returning to identification clears the previous transient image/result.
6. A non-animal apple photo (`named-nonanimal-3.jpg`) receives **Species not currently supported**, with no fabricated animal match.
7. **Remove photo** clears preview, action controls and result after React's update.
8. The Guest window is closed and its absence verified.

This was a desktop window about 1038 × 790. An attempted native resize did not change its size, so it is **not** a mobile-layout pass. Actual camera permission/hardware snapshot/retake/indicator shutdown, true mobile layout, other browsers, rendered loading/busy/error retry, Admin browser flow and developer-console/network review remain manual/unpassed. These states have relevant component/API evidence, which is not relabelled as live browser verification. No privacy setting or camera permission was changed.

## Measured resource and latency results

One packaged Java 21 backend at **384 MB heap / 192 MB metaspace**, Vite at **768 MB Node**, and the existing owned MySQL/Mongo instances were running. Maven/tests were not running during this measurement. The assistant's real quantized E5 CPU model was loaded first, then real vision requests were overlapped with uncached three-query E5 embedding batches. All three pairs had a photo request still pending when the embedding request began. No Gemini call, SMTP message or paid API was used.

| Measurement | Observed value |
| --- | ---: |
| Vision checksum verification + native session loading (single runtime log event) | **108 ms** |
| Cold complete recognition request | **674 ms** |
| Warm recognition HTTP round trips during E5 activity (3) | **145, 124, 91 ms** |
| Complete recognition + three-query E5 pairs | **152, 127, 93 ms** |
| Cold E5 request including loading | **2,895 ms** |
| Backend private before E5 | **383.71 MiB** |
| Backend private with E5, before vision | **897.84 MiB** |
| Backend private after vision loading | **926.45 MiB** |
| Highest sampled backend private during combined work | **932.78 MiB** |
| Sampled incremental private over the E5-loaded baseline | **34.94 MiB** |
| Highest sampled combined Java/Vite/MySQL/Mongo private | **1,884.79 MiB** |

At that combined sample: Java 932.78 MiB private/897.54 resident, Vite 105.22/64.36, MySQL 676.98/55.40 and Mongo 169.81/49.56. Process private memory includes native allocations outside the JVM heap. Six before/after/concurrent sample groups are not exhaustive allocation peaks; OS, Chrome, IDE, tools and launcher shims are excluded. CPU embeddings were exercised, not cloud chat-generation performance. The observed incremental footprint is below the approximate 512 MiB design target without increasing resource limits.

Two simultaneous first recognition requests produced exactly one **200 IDENTIFIED** and one **429 busy**, and the runtime logged one model load. Unit deadline probes additionally verify that a caller timing out cannot release the native work slot early. The benchmark client initially needed corrections for the SPA's raw-cookie CSRF token and PowerShell strict-mode result formatting; a clean backend restart preceded the final successful measurements. Those client mistakes are not claimed application defects or successful benchmark samples. Evidence: `resource-results.json`, `measurement-final.log`, `runtime-final.log`.

## Preservation and changed-file scope

Read-only before/after fingerprints match **all 67 development SQL tables**, **five authored Mongo collections/18 documents**, the development identity/audit records and **14 protected file states**, including environment/credentials/auth keys and both BATs/native/Gmail helpers. Saved Gemini settings were not read, decrypted or changed by this feature's tests. No existing production account, animal, authored content or media was reset/deleted/overwritten. Only existing isolated schemas and clearly owned fictional fixtures were used. No schema migration or package installation was added.

New production source: six Java classes in `backend/src/main/java/com/digitalzoo/identification`, `frontend/src/modules/identification/identification-page.tsx`, and `scripts/Install-IdentificationModel.ps1`.

Scoped integration edits: one authenticated route matcher in `SecurityConfiguration.java`; one React route; identification links in the existing workspace/discovery navigation; feature-scoped CSS. `README.md`, `PROJECT_PROGRESS.md`, the model design, operations guide, this report and attribution manifest document delivery. Tests are in `IdentificationTest`, `VisionEvaluationTest`, `IdentificationIT`, `IdentificationUnavailableIT` and `identification-page.test.tsx`. No existing RAG production file, launcher, database/schema, dependency baseline, environment or secret file was edited.

**Final runtime: Stopped**, restoring the initial state. Final preservation comparisons passed, and the authenticated native shutdown helper closed the owned database processes; all four project ports are closed. Normal next use is START_PROJECT.bat / STOP_PROJECT.bat. Outstanding manual items above prevent a blanket camera/mobile/browser sign-off; the implemented photo workflow and recorded automated/API/resource gates have actual evidence.
