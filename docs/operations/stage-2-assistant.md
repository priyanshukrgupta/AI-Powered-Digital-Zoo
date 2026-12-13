# Stage 2 local multilingual assistant

## Scope and provider choice

The existing assistant routes, account sessions, permissions, public-source catalog, derived MongoDB index, cosine retrieval, citations, conversation limits and animal education editor are retained. Operational records stay in MySQL and authored education stays in MongoDB. No source data migration, Python service, GPU engine or vector database was added.

Chat uses Google's HTTPS OpenAI-compatible endpoint:

`https://generativelanguage.googleapis.com/v1beta/openai/chat/completions`

The verified saved model is **`gemini-3.5-flash-lite`**. Real acceptance on **12 November 2026** found that the configured account's requested `gemini-2.5-flash` returned HTTP 404, so Flash-Lite was explicitly selected while preserving the encrypted key. Google's current notice restricts 2.5 to existing API users until **1 December 2026**, when its alias will route to Flash-Lite. No silent application fallback or billing change occurs. Both have a published free Standard tier, subject to account eligibility, region and quota. Use a project **without linked billing**. Free-tier inputs may be used to improve Google's products. Only visitor questions and retrieved public excerpts are sent to Google; embeddings remain local. Inspect the active project's quota instead of assuming a request allowance.

Official sources: [model notice](https://aistudio.google.com/docs/models/gemini-2.5-flash), [pricing](https://aistudio.google.com/docs/pricing#gemini-3.5-flash-lite), [quotas](https://aistudio.google.com/docs/rate-limits), [OpenAI compatibility](https://aistudio.google.com/docs/openai).

Real Flash-Lite responses verified the existing **JSON-object format and `max_tokens: 700`** interface. The legacy `reasoning_effort: none` setting remains scoped to the exact Google endpoint plus 2.5 model; it is not sent for Flash-Lite. Exact source, numeric, language and current-revision guards remain. Open-ended catalogue questions return one clearly partial cited example; named-location questions state the location directly. Quotations remain in their original source language while answers use the requested language. Provider failures return sanitized retry guidance; fixed HTTP/rejection categories can aid local diagnosis without exposing bodies, prompts or keys.

## Local model and installation

One `intfloat/multilingual-e5-small` model serves English, Hindi and Kannada. It is MIT licensed, with 384 dimensions and a 512-token limit. The official pinned revision is `614241f622f53c4eeff9890bdc4f31cfecc418b3`. The installer downloads the official quantized ONNX artifact (118,346,824 bytes) and tokenizer JSON (17,082,730 bytes), checks their pinned SHA-256 hashes, and preserves any existing mismatched file for review. Assets live under ignored `.runtime/models/multilingual-e5-small`.

Run once from PowerShell in the project root:

```powershell
Set-Location -LiteralPath 'C:\Users\priya\OneDrive\Desktop\AI-powered Digital Zoo'
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\Install-AssistantModel.ps1
```

Repeated installation verifies and reuses the files. A failed download can be retried. No dependency reinstall, database initialization, credential reset or environment-file editing is involved.

The Java CPU runtime is ONNX Runtime **1.31.1**, plus DJL's Hugging Face tokenizer **0.40.0** and its small API/transitive utilities. No DJL inference engine is installed. Windows CPU tokenizer DLLs are bundled in its JAR and extracted to the project model cache. Offline mode and telemetry opt-out are set before tokenizer initialization. The session loads lazily, uses two inference threads, executes one sequence at a time, and closes with the backend. There is no additional server process to manage. Heap limits remain unchanged.

References: [official model/card and license](https://huggingface.co/intfloat/multilingual-e5-small), [official quantized files](https://huggingface.co/intfloat/multilingual-e5-small/tree/614241f622f53c4eeff9890bdc4f31cfecc418b3/onnx), [ONNX Java CPU support](https://onnxruntime.ai/docs/get-started/with-java), [tokenizer](https://djl.ai/extensions/tokenizers/).

## Secure Windows startup

**This checkout is already configured and verified. Use START_PROJECT.bat for daily startup and STOP_PROJECT.bat to finish; no key re-entry is needed.** The setup instructions below apply to first-time preparation or deliberate replacement.

Build changes once if not already built:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\Invoke-Backend.ps1 -Task Build
```

1. Do not initialize Admin accounts again. The existing pinned E5 model files must already be installed.
2. In Google AI Studio, create/use your free project's API key and check access to the selected model. Do not paste the key into this chat, `.env`, a command argument or `VITE_*` setting.
3. Open a PowerShell terminal in the project root and run:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\Setup-ProjectGemini.ps1 -ChatModel gemini-3.5-flash-lite
```

4. Enter the key at the **masked local prompt**, once. Setup stores only DPAPI CurrentUser ciphertext and the selected model in `.runtime/gemini/settings.json`, separately from `.runtime/gmail/settings.json`. The directory and file receive restricted Windows permissions through the existing native private-file helper. No request is sent to Google during setup.
5. If an application is running, double-click **STOP_PROJECT.bat**, then **START_PROJECT.bat**. Daily startup requires only START: it resumes the existing databases, decrypts the saved key in the backend launcher, supplies it only in the Java child's process environment, starts the frontend on 5173 and waits for readiness. No `.env`, Windows User/Machine environment, frontend or command-line secret is created. Existing Gmail settings, ownership checks and duplicate-start behavior remain intact. Backend heap remains 384 MB.
6. Double-click **STOP_PROJECT.bat** when finished. Future starts reuse the saved key. DPAPI requires the same Windows user/profile; copied ciphertext from another account/machine is not a working configuration.

To change only a saved model without decrypting/re-entering the key, explicitly select the verified model:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\Setup-ProjectGemini.ps1 -ModelOnly -ChatModel gemini-3.5-flash-lite
```

To verify local indexing without sending any questions to Google, use `-LocalOnly`. Chat then correctly remains awaiting configuration:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\Start-AssistantBackend.ps1 -LocalOnly
```

Rerun masked setup only to replace the key. The existing selected model is retained unless `-ChatModel` is supplied. Dotted authorization keys are accepted; paste only the key value, without assignments, quotes or spaces. Encryption and a private temporary write complete before atomic replacement; invalid input or a failed write retains the previous settings. Use STOP/START to apply changes. Model-only selection does not decrypt the key or change billing. To remove only saved Gemini settings:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\Setup-ProjectGemini.ps1 -Remove
```

STOP then START to discard a running backend's old key. Removal does not revoke the Google key; revoke it in AI Studio if required. Missing saved settings preserve existing optional/environment configuration. Malformed or undecryptable saved settings fail with sanitized setup/removal instructions rather than silently using another provider. Main launcher preflight reads metadata and checks E5 assets without decrypting; DPAPI decryption occurs only on the backend launch path. Settings and transient files are covered by the existing `.runtime/` Git ignore.

`Start-AssistantBackend.ps1` remains an optional temporary diagnostic helper: `-LocalOnly` indexes without chat, and its ordinary mode prompts for a per-session key. Saved one-time configuration is used by the normal START launcher and `Invoke-Backend.ps1 -Task Run`.

## Exact backend environment contract

The helper supplies these only to the backend child. They can also be supplied through an existing secure backend-only process environment:

| Variable | Value |
| --- | --- |
| `RAG_ENABLED` | `true` |
| `RAG_CHAT_URL` | `https://generativelanguage.googleapis.com/v1beta/openai/chat/completions` |
| `RAG_CHAT_MODEL` | `gemini-3.5-flash-lite` (verified saved selection); 2.5 remains an explicit legacy option for eligible accounts |
| `RAG_CHAT_KEY` | Secret decrypted from saved DPAPI settings by the backend launcher (or entered in the optional temporary helper) |
| `RAG_EMBEDDING_URL` | `http://127.0.0.1:8180/api/v1/internal/embeddings` |
| `RAG_EMBEDDING_MODEL` | `intfloat/multilingual-e5-small` |
| `RAG_EMBEDDING_KEY` | Empty for this exact local adapter only |
| `RAG_LOCAL_MODEL_DIRECTORY` | Absolute project `.runtime/models/multilingual-e5-small` path |

Chat and remote embeddings still require credentials. The backend directly calls the same local session to avoid a loopback round trip. Its compatible HTTP endpoint accepts `{model,input:["query: ..."],encoding_format:"float"}` and returns `{object:"list",model,data:[{object:"embedding",index:0,embedding:[...384 numbers...]}]}`. Passage requests must use `passage: `, including Hindi/Kannada; query requests must use `query: `. The RAG service adds these prefixes automatically without changing stored source text.

This internal endpoint permits only loopback POSTs without browser `Origin` or `Sec-Fetch-Site`, JSON with known Content-Length at most 80,000 bytes, one to eight inputs of at most 4,000 characters each/16,000 combined, and float encoding. Unknown-length/chunked requests are rejected before parsing. It allows 30 requests/minute and one inference operation at a time; the existing visitor/Admin chat API retains normal authentication. Never expose this endpoint through a public proxy. Source/query bodies and keys do not enter application error messages.

## Indexing and demonstration checklist

1. Sign in as an existing Admin with education permissions. Review **Animal register → Details → Human-authored education**. Publish accurate descriptions and diet facts through the existing editor. Wait for document delivery to become SYNCED. Do not enter invented operational figures.
2. Open **Assistant knowledge**. Embeddings can be configured even while chat awaits its key. Select **Index updated knowledge**. The existing 60-second worker indexes incrementally; automatic indexing remains enabled by default. Original documents are never deleted. Model revision/prefix changes invalidate derived fingerprints; unchanged sources reuse vectors.
3. Check READY statuses. Defaults remain 200 sources/group, 1,200-character chunks, 150-character overlap, maximum 64 chunks/source, top five, minimum cosine 0.40. A larger real source group needs an explicit operator review of `RAG_MAX_DOCUMENTS` (up to 500); the isolated acceptance dataset uses 500. Text is truncated at the model's 512-token limit, so keep authored sections focused, especially in Kannada/Hindi.
4. As Visitor, open `/assistant` and ask **Tell me about elephants.**, then **What do they eat?**. Check actual supporting quotations and click each source link. A published source must explicitly support the answer; an elephant's photo/name alone does not supply diet facts.
5. Ask **Give an example of an available ticket category and its price.** and **Where is Simba's enclosure?**. Compare with current configured categories and Simba's actual placement. Broad lists return one cited example; five retrieval candidates do not establish an exhaustive inventory.
6. Ask **हाथी क्या खाते हैं?**, **चिड़ियाघर में कौन-कौन से जानवर हैं?**, **ಆನೆಗಳು ಏನು ತಿನ್ನುತ್ತವೆ?**, and **ಮೃಗಾಲಯದಲ್ಲಿ ಯಾವ ಯಾವ ಪ್ರಾಣಿಗಳಿವೆ?**. Verify both source relevance and answer language. Test an explicit request such as **Tell me about elephants. Answer in Kannada.**
7. Ask **What time does the zoo open?**. No opening-hours source exists; expect an insufficient-information response. Try another unknown question; similarity alone must not authorize an unsupported answer.
8. In a demonstration source, test exclusion, restore, published revision update and archival using existing controls. Exclusion/current-source validation must remove old evidence immediately; after reindex, only the new revision may appear. Do not archive important real animals merely for a demonstration.
9. Confirm a Visitor cannot open Admin knowledge management. Clear chat, sign out/in and confirm account isolation. Source-embedded requests must not reveal private records, execute SQL or perform actions.
10. For live failure handling, stop and run the optional temporary assistant helper with an intentionally invalid **test** key, ask a question with actual evidence and confirm a sanitized unavailable error. Do not replace your saved real key for this check. STOP then normal START restores the saved configuration. Do not paste provider errors/keys into screenshots. Rate-limit errors should ask the user to retry rather than show invented success.

### Short college demonstration

1. Complete the one-time E5 installation and masked Gemini setup before the demonstration; verify a free project without linked billing and the selected model's active quota.
2. Double-click START; wait for PROJECT STARTED. Sign in as your existing Admin and confirm both chat and embeddings are configured in Assistant knowledge.
3. Publish reviewed education, index it and wait for READY. Use a disposable demonstration source for exclusion/restoration or revision changes.
4. As Visitor, ask about elephants in English, Hindi and Kannada; follow with “What do they eat?”. Expand Sources and compare each quote with the animal page.
5. Ask for ticket categories and an animal's enclosure; compare with current records. Ask unknown opening hours and expect insufficient information. Show Visitor denial of `/admin/assistant`.
6. Clear chat and sign out. Double-click STOP; the next demonstration starts with START alone.

### Browser checks still requiring observation

Browser discovery in this finalization returned **“browser access host is unavailable”**. No browser restriction was bypassed and no new visual pass is claimed. When browser access is available, perform these exact checks:

| Workflow | Manual observation required |
| --- | --- |
| Visitor conversation | `/assistant`: send the three diet questions above, observe preparing/disabled-send state, same-language answers, expandable exact quotes and working source links. |
| Errors and retries | With the temporary invalid test key, confirm a sanitized unavailable message and Retry question; restore normal startup, retry, then Clear chat. Never show a real key. |
| Admin knowledge | `/admin/assistant`: index to READY, search a disposable source, confirm exclusion, verify EXCLUDED, restore and reindex to READY. |
| Source update | Edit only a disposable demonstration education record, wait for SYNCED and reindex; confirm the new quote replaces the previous revision. |
| Role/session isolation | Visitor direct navigation to Admin knowledge is denied. Sign out/in as another fixture user; prior chat must be absent. |
| Responsive and keyboard | At 1366×768 and 390×844, check readable Kannada/Hindi, no horizontal overflow, reachable send/source/retry/clear controls, visible focus, Enter to send and Shift+Enter for a newline. Inspect browser console for application errors. |

## Verification and calibration

The [final verification report](../verification/stage-2-provider-integration.md) records actual Gemini English/Hindi/Kannada responses, source quotations, SQL reconciliation, follow-ups, account isolation, management/revision/archival/injection checks, resource samples and exact regression counts. Reviewed generation used existing isolated schemas and clearly owned temporary source fixtures; production authored data was preserved. Final comparisons covered all 67 development SQL tables, five Mongo collections and 13 protected file states. Current runtime is Stopped; actual saved-key START/repeat START/STOP passed.

E5 can produce high cosine values for unrelated passages. The existing labelled threshold grid and new live expected-source checks support retaining 0.40; raising the floor can discard valid Hindi/Kannada matches. Wider relevance calibration remains a limit. Routing, current-source validation and exact quote/numeric checks remain necessary; reviewed live grounding/injection cases passed, with no claim of semantic entailment for every future answer. Two real provider HTTP 503 responses were handled safely and later samples recovered. Keep time for a provider retry during a free-tier demonstration.

## Troubleshooting

- **Awaiting configuration:** `-LocalOnly` intentionally cannot generate answers. Run `Setup-ProjectGemini.ps1` once, then STOP/START for saved chat configuration. Embeddings and chat are reported separately in Admin knowledge management.
- **Saved settings cannot be read/decrypted:** use the same Windows account that ran setup; rerun setup to replace settings or use `-Remove`. Never hand-edit ciphertext or reset databases/Gmail. Setup validation checks key syntax only; provider eligibility and quota require a real response.
- **Provider unavailable:** inspect model access, free quota, connection and key restrictions in AI Studio. The verified saved model is 3.5 Flash-Lite; this account's 2.5 request returned 404. JSON/token compatibility passed with Flash-Lite. Provider HTTP 503 occurred during acceptance; wait and use Retry question. Never enable billing to complete a test. No silent model fallback occurs.
- **Indexing failed:** verify both pinned model files with the installer, source bounds and available RAM. Restart the assistant backend after correcting files. Never reset authored collections.
- **Weak/irrelevant results:** review published source completeness, source revisions, correct prefixes/model and the calibration record. An unspecified diet/enclosure cannot be supplied by the LLM safely.
- **Port already in use:** use the existing STOP launcher for this checkout. The helper refuses duplicates and does not kill unrelated Java processes.
- **Memory pressure:** close unnecessary applications before the demonstration. Do not raise the backend/Node heap limits as a first response. First model load and initial indexing use more CPU; unchanged indexing and cached queries are inexpensive.
- **Browser automation unavailable:** follow the manual checklist. No complete browser/live Gemini acceptance is claimed from API or unit tests alone.
