# Animal identification — Windows use and demonstration

The feature is available to signed-in **Visitor and Admin** accounts at `/identify`. Staff-only and anonymous API access is denied. Normal START/STOP and saved Gmail/Gemini configuration remain unchanged. Recognition does not need an API key, paid service, GPU or network after vision assets are installed. General Wikipedia descriptions use the internet independently.

## First-time assets, only if absent

This checkout already contains verified assets. On another already prepared native installation, run from the project root:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\Install-IdentificationModel.ps1
```

It downloads only the selected model, config and processor metadata at revision `b1a19675d33130739e56503b5bfd6534a0f9e01d`, verifies lengths/SHA-256, and keeps them under ignored `.runtime/models/mobilenetv3-small`. Existing matching files are reused. A mismatched file is preserved and reported; the helper never deletes or overwrites it. Review mismatches before replacement. Do not remove any RAG model directory or saved keys. Model licensing/provenance and exact checksums are in the architecture note.

The normal launcher starts Java with `backend` as its working directory, so the model is found automatically. An advanced launch from another working directory can explicitly set Spring property `app.identification.model-directory` to the existing absolute model directory. No new variable is necessary for normal use and the existing `.env` is not edited.

## College demonstration

1. Double-click **START_PROJECT.bat** and wait for the readiness message.
2. Sign in as a Visitor (use a separate browser/private session when also demonstrating Admin).
3. Choose **Identify an animal** from the workspace sidebar or the public **Explore more** menu.
4. Choose a clear JPEG/PNG showing one animal, up to 5 MiB and 12 MP. Check the preview, then select **Identify animal**. The first request loads the model; later requests reuse it.
5. Show **Prediction: Lion** (or another accepted supported category). Explain that this result remains even when no matching animal is listed. In **About this animal**, show the general Wikipedia excerpt, source/licence links and retrieval/revision metadata. In **In our zoo**, show matching recorded names/species, current enclosure, published zoo description and profile/map links. These records do not establish the photographed individual's identity. Do not archive real animals merely to demonstrate absence; use isolated fixtures or explain the recorded test evidence.
6. Replace the photo with a non-animal or unsupported animal. Show the honest unsupported/uncertain result and directory link. Do not promise every photo will work.
7. Select **Remove photo** and verify that the preview and result disappear.
8. For camera use, choose **Start camera** and grant video permission deliberately. Position one animal/photo in good light, select **Capture snapshot**, review it and select **Identify animal**. Use **Retake with camera** for another shot; **Stop camera** stops a live/pending stream. The browser camera indicator should disappear after capture, stop or leaving this page.
9. Double-click **STOP_PROJECT.bat** when finished. No recognition photos or history are stored.

For a reproducible local rehearsal, ignored attributed evaluation images are under `.runtime/dependencies/identification/photos`. `named-lion-4.jpg` was accepted in the actual browser and `named-nonanimal-3.jpg` was rejected. Use these as clearly labelled evaluation examples, not zoo-owned media or proof of broad accuracy. Their authors/licenses/source pages are in the checked-in attribution manifest. Do not commit evaluation photos or weights.

## Limits and troubleshooting

- **Supported:** Lion, Tiger, Elephant, Macaw, Cattle, Zebra, Bear, Crocodilian and Ostrich, independently of catalogue records. Model labels include all 1,000 ImageNet classes for negative comparison; outputs are not renormalised over enabled animals. Cattle does not establish female sex, breed or individual identity; buffalo/bison are excluded. Bear examples cover brown/polar bears; crocodilian examples cover Nile crocodile/American alligator. Do not promise every species within these broad groups.
- **Unsupported:** Dogs, domestic cats, horses, sheep, deer, monkeys, Komodo and unreviewed categories. These were not enabled merely because related labels exist: observed confusions or poor accepted coverage require further work. A Bengal-tiger catalogue match does not mean subspecies recognition. A macaw match does not establish scarlet vs other macaws. Elephant groups model elephant/tusker labels.
- **Uncertain:** juveniles, unusual poses, distant, blurry, partial or obstructed animals may be rejected. The small evaluation includes these failures. There is no reliable multi-animal detector; use one clear animal.
- **Wrong file:** only actual JPEG/PNG content is accepted. Server checks bytes, dimensions and decoded pixels independently. Maximum 5 MiB, 12 MP, 8192 pixels per side; minimum 64 pixels each side. HEIC/GIF/WebP require an ordinary JPEG/PNG export first.
- **Busy/limit:** one active analysis, no waiting queue; six requests per minute per account. Wait and retry the retained photo. The user-facing request deadline is 12 seconds; native work retains its slot until it actually finishes or terminates.
- **Unavailable:** verify the three assets with the installer and retry. A bad/missing model returns a useful error; animal information, bookings and the RAG assistant remain separate. No setup or database reset is appropriate.
- **Camera:** localhost/127.0.0.1 or HTTPS is normally required. An ordinary HTTP LAN address may be refused. Upload remains available after permission/device/browser errors. Close other camera apps if the device is busy. Do not change global Windows privacy settings merely for this feature.

## Reference loading, cache and offline use

Only accepted predictions request either information section. Reviewed references are Wikipedia **Lion, Tiger, Elephant, Macaw, Cattle, Zebra, Bear, Crocodylia and Ostrich**; broad predictions receive broad articles. The backend sends the fixed article name with a public project user agent. It never sends the image, account details, application auth, conversations or Gmail/Gemini keys. The UI includes Wikipedia-contributor attribution and the provider's CC BY-SA 4.0 licence link. External descriptions never replace zoo-authored Mongo content or enter the RAG index.

- **General information temporarily unavailable:** offline, provider failure/timeout, malformed/unreviewed response or rate limit. Prediction and zoo records remain usable. Select **Retry general information** later; repeated clicks cannot bypass provider cooldown (at least 60 seconds on failure, or longer `Retry-After`).
- **Previously cached description:** explicitly labelled old text is usable while refresh runs or fails. Memory cache has at most nine category entries, six-hour freshness and at most seven-day usable age. Restart clears it, so offline startup has no descriptions until one is fetched online. A successful refresh appears on a later lookup/retry.
- **No matching animal currently listed in this zoo:** accepted prediction, successful catalogue read, no matching active listed record. This does not establish physical absence. General information can still load.
- **Zoo information temporarily unavailable:** catalogue read failed, distinct from no matches. Retry that section; neither other result is discarded.
- **Published zoo descriptions temporarily unavailable:** SQL matches still display when Mongo education fails. Only published English titles/descriptions are included; other private content is excluded.

Normal use needs no new settings or file changes. Advanced optional process-only settings are `APP_IDENTIFICATION_REFERENCE_CACHE_SECONDS` (default `21600`, 1–86400) and `APP_IDENTIFICATION_REFERENCE_STALE_SECONDS` (default `604800`, at least cache seconds and at most 604800). They map to the Spring properties in the design note. Keep the existing launcher/environment intact for the default behaviour. No cache database, model download or credential prompt is added.

## Cattle demonstration

1. Start normally with **START_PROJECT.bat** and sign in as Visitor/Admin. No model download, key prompt or catalogue import is needed.
2. Choose **Identify an animal** and verify the nine supported categories are listed.
3. Use a clear cattle JPEG/PNG. For an attributed rehearsal image, `.runtime/dependencies/identification-expansion/photos/cattle-taurine-2.jpg` passed actual browser upload; the manifest links its original source/licence. This is an evaluation photo, not proof of zoo ownership. Check the preview and select **Identify animal**.
4. Show **Prediction: Cattle**, then **About this animal** with Wikipedia/CC attribution. If no active cattle is listed, **In our zoo** says **No matching animal currently listed in this zoo**, while retaining the prediction. Do not add/delete zoo records just to make recognition work.
5. Use `.runtime/dependencies/identification/photos/named-lion-4.jpg` to show the existing category and available zoo records. Replace it with `named-nonanimal-3.jpg` to show honest rejection without animal descriptions.
6. Remove the photo when done, then **STOP_PROJECT.bat**. Use separate browser/private sessions for different accounts.

Some apparently clear cattle are still rejected. In the small held-out set, 3/4 were accepted correctly; this is not a general accuracy guarantee. Zebu is included within broad cattle, while water buffalo, bison, gaur and yak are not cattle mappings. [Detailed category results and limitations](../verification/animal-identification-expansion.md) include all rejections and candidate failures.

## Remaining manual acceptance

The 15 December native Chrome Guest workflow passed for sign-in protection, Visitor navigation, the nine-category status, cattle upload/preprocessing/preview, **Prediction: Cattle**, actual sourced Wikipedia text/licence/revision metadata and **No matching animal currently listed in this zoo** without losing the prediction. Lion upload showed existing catalogue/enclosure/published education. **400 × 616 browser emulation**, a scoped general-request failure retaining prediction/zoo matches, successful independent retry, photo removal and actual apple rejection also passed. Earlier animal-profile/map navigation and return cleanup retain their previous browser evidence. Automated tests cover permission denied/no secure context, video-only rear-camera preference, snapshot encoding, pending/open stream cleanup, photo resource cleanup, retries, unsupported/unavailable states and account changes.

Start camera reached Chrome's permission prompt; permission was left unchanged and that tab was closed. Actual camera hardware capture/retake, physical camera-indicator shutdown, physical-phone/other-browser operation, Admin visual flow and real-browser failed-database/slow-provider/stale-cache views remain **not signed off**. Relevant API/component/provider-fixture checks passed, separately recorded. Scoped console review found only expected anonymous refresh and deliberate test-blocking messages; this is not an exhaustive network audit. Rehearse step 8 on the presentation browser and on an actual phone if needed. Do not describe component or emulation results as a real hardware-camera/phone pass. No camera permission or Windows privacy setting was changed.
