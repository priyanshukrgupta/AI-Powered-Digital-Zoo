# Recognition coverage expansion — 15 December 2026

## Delivered scope

Enabled **Lion, Tiger, Elephant, Macaw, Cattle, Zebra, Bear, Crocodilian and Ostrich**. The new categories are the last five. Recognition remains independent of catalogue presence, archive status, missing active species, SQL failure and general-reference availability. Cattle is a broad label, not a claim about sex/breed/subspecies or an individual. No zoo records or authored education are created automatically.

Retained Java 21, Spring Boot 3.5.16, JUnit 5.12.2, React/TypeScript, existing ONNX Runtime, native Windows, original 10,204,519-byte FP32 Small weights and all installed model metadata. No package, migration, GPU, training, Python service, paid recognition API, RAG production edit or launcher change. Existing working changes were snapshotted before modification. Ignored raw evidence is under `.runtime/dependencies/identification-expansion`.

## Model and calibration decisions

The old policy enabled four categories, so even a leading model **ox (345)** was unsupported. Zoo records were already independent after the earlier update. The complete 1,000-label metadata was inspected: cattle uses 345 alone, excluding buffalo 346, bison 347, oxcart 690 and unrelated bovines. Dog breed indexes 151–268 exclude wolves/coyote/dingo, but correct taxonomy grouping alone did not prevent model look-alike failures.

Actual calibration with original Small weights and legacy processing accepted **0/4 cattle**; the tentative dog grouping incorrectly accepted a goat. A separately pinned/checksummed **21,949,218-byte MobileNetV3-Large** with identical labels/main preprocessing also accepted **0/4 cattle**, so it was rejected. It remains ignored comparison evidence and is never selected or loaded by normal startup. Upstream [timm model](https://huggingface.co/timm/mobilenetv3_large_100.ra_in1k), [ONNX conversion](https://huggingface.co/onnx-community/mobilenetv3_large_100.ra_in1k), revision `ded3e24c1c5a7972b79cf589903e00353a253217`, SHA-256 `a88a7545cb3fbafffeb6f09140d56c88f73cebf6a892cd80cf8c5ce4f2a0293d`, Apache-2.0 upstream. No replacement model was deployed; full-stack performance below uses Small only.

The auxiliary gray-padded view shrank subjects and disagreed on clear cattle. Calibration compared an unpadded aspect-preserving shortest-edge-224 / central-224 corroboration, retaining the standard shortest-edge-256 / central-224 main view. Final cattle gates: main category mass/separation **.20/.03**, auxiliary **.30/.10**, with cattle leading both. All 1,000 labels remain in the denominator/competition; these uncalibrated ranking gates never become correctness percentages. Frozen cattle calibration accepted **2/4**, rejected two, without incorrect acceptance across calibration controls after candidate deselection. No cattle threshold was tuned using held-out results.

Regression then caught an all-category unpadded experiment accepting the retained lion/tiger collage. The delivered fix scopes this crop **only to a cattle-leading main view**. Every other category retains the original padded corroboration and .60/.40 main, .25/.10 auxiliary thresholds. This keeps two inferences per photo, one session, two/one native threads, the same deadlines and transient cleanup. Original degraded/mixed rejection passes again. Monkey coverage then had no accepted held-out case under the retained safety view and was disabled. The initial global-view proposal and its failures remain in evidence; they are not presented as the final policy or concealed as passes.

`IdentificationCategories` is the single production registry for grouping, status labels, reviewed taxonomy, canonical article identity and gates. Exact names/word boundaries are used, never loose common-name similarity. Cattle maps reviewed domestic `Bos taurus`, `Bos indicus` and their explicitly domestic aliases; it excludes buffalo/bison/gaur/yak/banteng. Bear mappings cover the four model bear labels; direct samples here are brown/polar. Crocodilian mappings are Nile crocodile/American alligator, not a claim of all crocodilian species. The architecture guide contains the full current registry/reference table.

## Evaluation protocol and results

The [attribution manifest](animal-identification-expansion-sources.json) records **95 unique original source images**: **31 calibration, 31 held-out, 33 historical regression**. Of 64 acquired candidates, two overlapping cat collages were excluded before inference; a distribution map and a skeleton were labelled unsupported controls before held-out inference. Review balanced the four remaining new cat images and added one natural ostrich image before held-out evaluation. Exact SHA/source checks and 64-bit dHash screening found no candidate duplicate pairs; contact-sheet/manual review supplements that screen and does not prove universal near-duplicate detection. Photos stay ignored. Licences/authors/source URLs and hashes are retained; images were not used to train any project model. Public-internet overlap with upstream pretraining is unknown.

Calibration includes four cattle examples and held-out has four different cattle examples, across taurine/zebu appearances, viewpoints/backgrounds. Other controls include buffalo, bison, wolves, goats, deer, wildcats, people, fruit, vehicles and buildings. Historical images were already used in earlier evaluation and are explicitly **regression**, not newly independent held-out evidence. Four derived degraded/mixed probes are separate and not added to the 95 unique-source count.

| Final enabled new category | Calibration: correct / rejected / incorrect | Held-out: correct / rejected / incorrect | Observed held-out precision | Held-out recall |
| --- | --- | --- | --- | --- |
| Cattle | 2 / 2 / 0 | **3 / 1 / 0** | 3/3 accepted | 3/4 (75%) |
| Zebra | 2 / 0 / 0 | 2 / 0 / 0 | 2/2 | 2/2 |
| Bear | 1 / 1 / 0 | 2 / 0 / 0 | 2/2 | 2/2 |
| Crocodilian | 1 / 1 / 0 | 1 / 1 / 0 | 1/1 | 1/2 |
| Ostrich | 2 / 0 / 0 | 1 / 1 / 0 | 1/1 | 1/2 |

These are tiny samples, not population accuracy or species-wide guarantees. All held-out accepted predictions matched their expected broad category. No observed confusion between final enabled categories occurred. Rejections remain visible in the results rather than being removed from an accuracy denominator.

| Final-policy split | Inputs | Correct accepted | Incorrect accepted | Rejected | Acceptance / rejection |
| --- | ---: | ---: | ---: | ---: | --- |
| Calibration | 31 | 8 | 0 | 23 | 25.8% / 74.2% |
| Held-out | 31 | 9 | 0 | 22 | 29.0% / 71.0% |
| Historical regression | 33 | 15 | 0 | 18 | 45.5% / 54.5% |

The 19 held-out images outside final enabled coverage all reject. Aggregate acceptance is not classification accuracy: rejecting an unsupported input is intended. Historical regression retained actual accepted Lion/Tiger/Elephant/Macaw examples and added two correctly accepted zebras. Blurry, obstructed, partial and mixed lion/tiger derived probes produce UNCERTAIN/UNSUPPORTED. This does not establish a general multi-animal detector; use one clearly visible animal.

Disabled candidates and evidence:

- **Dog:** broad grouping accepted a goat; the unpadded experiment also accepted a wolf as a dog. Kept disabled, even though several dog photos were accepted correctly. No breed claim is exposed.
- **Domestic cat:** one calibration acceptance with Small, zero held-out acceptance; kept disabled.
- **Monkey:** the global-view experiment accepted one held-out macaque, but retained safety processing accepted neither held-out monkey. Kept disabled rather than weakening the regression guard.
- **Horse:** only the narrow sorrel label is available; calibration horses were confused with unsupported camel/plough/bison outputs. Kept disabled; unrelated equines are not remapped.
- **Sheep:** ram label accepted one calibration image while another sheep failed; coverage remains too limited. Wild bighorn/ibex are not grouped as domestic sheep.
- **Deer:** no direct reviewed deer label; gazelle/impala are not deer. Komodo and all other unreviewed labels remain unsupported.

Raw calibration, Large comparison, unpadded experiment, initial frozen proposal, selected-view correction and final-policy result files are retained. Final calibration is reconstructed from already measured matching main/auxiliary outputs, without rerunning or inventing inference. Held-out selected-view results are from actual Java inference. Candidate removal only reduces enabled coverage; cattle thresholds stay frozen. The safety-view correction followed a **historical mixed regression failure**, not tuning to held-out thresholds.

## Tests and actual browser verification

| Gate | Actual result |
| --- | --- |
| Backend final gate | **46 active checks passed**, zero failures/errors; JUnit 49 total with three historical opt-in modes skipped. Packaging passed. `backend-final.log`. |
| Real recognition | One selected session recognises a retained real photo for each of the **nine** enabled categories; four retained degraded/mixed probes reject. Another opt-in check records 33 actual historical regression outputs. These JUnit checks contain many images; image counts are not additional test counts. |
| Real native HTTP cattle independence | The same real cattle image stays IDENTIFIED across active matching fixtures, no matching animal view, actual owned-animal archival, no corresponding active species, and controlled SQL failure. Prediction calls make zero catalogue/reference calls. General information remains independent and no uploaded-file row is created. Only newly owned isolated fixtures are archived/deactivated for cleanup. |
| Provider/registry/security | All nine categories use their reviewed broad reference fixtures; live Java-client **Cattle** source lookup passes. Registry/status/taxonomy alignment, excluded bovines/wild canids/disabled labels, no-store/access rules, provider timeout/rate/cache/privacy and published-content protections pass. |
| RAG | Existing core/embedding contracts, three RAG HTTP ITs and real E5 → vision → vision close → E5 compatibility pass. RAG source was not changed. |
| Frontend | **23 focused checks** (18 identification, three assistant, two knowledge) pass, plus TypeScript and production build (9.45 s). Camera/permission/snapshot/resource/session cleanup contracts remain. Existing Zod annotation warnings are nonblocking. Previous 89-test full frontend evidence is retained; unrelated suites were not rerun. |
| Launcher | **19 ownership/readiness checks** pass; actual unchanged safe STOP restored initial stopped state. No initialization or repeated asset download. |

Earlier gate failures were corrected rather than relabelled as successes: an old unit “unsupported” fixture used zebra, now enabled, so it now uses still-unsupported Komodo; new frontend cattle tests used a Lion-only helper, corrected to accept the expected label. The real mixed-image regression caused the scoped production fix described above. Backend HTTP/RAG checks already passed during the earlier gate, and the final gate confirms the final implementation.

Supported native Chrome Guest fallback worked despite “browser access host unavailable,” using an existing fictional **TEST Visitor**:

1. Anonymous identification redirects to sign-in; Visitor login/sidebar navigation works. The nine-category status text renders.
2. Actual file chooser/preparation/preview of attributed `cattle-taurine-2.jpg` produces **Prediction: Cattle**.
3. **About this animal** shows the actual Wikipedia Cattle excerpt, source, CC BY-SA 4.0 attribution and revision/retrieval metadata. **In our zoo** shows **No matching animal currently listed in this zoo**, retaining the prediction. No zoo records were changed to manufacture absence.
4. At **400 × 616** CSS-pixel browser emulation, preview/result controls, stacked panels, attribution and no-match text wrap correctly. Physical-phone behaviour is not claimed.
5. Actual Lion upload retains the existing category and Nala/Simba/enclosure/published education. A scoped DevTools block of only the general endpoint leaves prediction/zoo information visible with an unavailable message; disabling it and selecting **Retry general information** restores the sourced Lion description without another recognition.
6. **Remove photo** clears preview/prediction/information. A new same-session tab uploads the apple example and receives **Species not currently supported**, with no animal-information panels.
7. **Start camera** reached Chrome's permission prompt. Permission was left unchanged; that tab was closed. No live snapshot/retake/physical camera-indicator pass is claimed. The computer-use skill's guidance prohibits acting on privacy permission requests; hardware capture remains a manual demonstration check. No Windows privacy setting was changed.
8. Initial anonymous refresh was denied with 403; sign-in succeeded. After authenticated reload, scoped console observation showed the ordinary React notice and deliberate request-block warning, without a new JavaScript exception. This is not an exhaustive application/network audit. Request blocking and device emulation were disabled again, Guest window closed and absence verified.

Live provider Cattle check: page **26051975**, entity **Q830**, revision **1390276146**, **905 characters**, CC BY-SA 4.0. Metadata-only `real-reference.json` is retained; no image/account/auth data is sent externally. The packaged app also fetched Cattle successfully; later browser calls reused the bounded cache.

Remaining manual items: hardware camera permission/capture/retake/indicator, physical phone/other browsers, Admin visual flow and rendered actual SQL/Mongo outage/stale-cache screens. Their relevant automated contracts are distinct from browser passes. Existing wider QA gaps remain separate. This is not a claim that every animal or every existing website module is now verified.

## Resource measurements

One Java backend at **384 MB heap / 192 MB metaspace**, Node **768 MB**, real E5 loaded, Vite and both owned native databases; no test/Maven JVM during samples. Memory includes native allocations, excluding OS, browser, IDE and tooling. Samples are not exhaustive peaks; different images/session allocation prevent causal performance claims.

| Measurement | Latest prior information-update baseline (Lion) | Coverage update (Cattle) |
| --- | ---: | ---: |
| Session verification/load | 51 ms | 81 ms |
| Warm recognition during E5, three HTTP samples | 93 / 70 / 62 ms | **105 / 79 / 77 ms** |
| Full recognition + E5 pairs | 97 / 74 / 64 ms | 112 / 81 / 79 ms |
| E5-loaded Java private before vision | 898.27 MiB | 911.46 MiB |
| Highest sampled Java private, including reference/catalogue | 951.71 MiB | **957.99 MiB** |
| Sampled combined Java/Vite/MySQL/Mongo private | 1,931.53 MiB | **1,932.54 MiB** |

An 811 ms live reference fetch overlapped an **80 ms** accepted cattle recognition. Cached reference **21 ms**; no-match zoo lookup **63 ms**. Network wait is separate from recognition. The cold two-request pair completed in **550 ms**, with one 200 IDENTIFIED and one 429; the corrected helper waits for both completions, so this is a pair measurement, not a directly comparable single-request cold baseline. Real E5 cold request **2,089 ms**. One vision load was logged. All three warm recognition/E5 overlap pairs passed. App/Maven/test/Node heap caps and native deadlines/threads remain unchanged.

## Preservation and use

Read-only before/after fingerprints cover all **67 development SQL tables**, **five authored Mongo collections/18 documents**, identity/audit data and **23 protected-file states**. No development animal/account/media/authored content/credential/environment/key was reset or overwritten. Native startup reused existing owned data directories; tests use existing isolated schemas and fictional owned fixtures. Existing source changes, Small/E5 assets, Gmail/Gemini settings, RAG, admin/recovery flows and launchers are preserved. Final runtime is **Stopped**.

Changed production scope: shared registry, policy, cattle-only image corroboration/model orchestration, status/reference derivation and cache documentation comment. Existing catalogue/auth/upload/UI infrastructure is reused; no frontend production module needed modification because it already consumes dynamic status/results. Focused unit/HTTP/frontend tests and README/progress/design/operations/verification/attribution documentation are updated. The installer remains unchanged and reuses existing matching assets.

Demo: **START_PROJECT.bat → Visitor/Admin → Identify an animal → clear cattle photo → Prediction / About this animal / In our zoo**. `cattle-taurine-2.jpg` is the recorded browser example; `named-lion-4.jpg` shows existing zoo matches; `named-nonanimal-3.jpg` shows rejection. Source/licence attribution is in the manifest. Finish with **STOP_PROJECT.bat**. Do not import or delete zoo records to teach recognition.
