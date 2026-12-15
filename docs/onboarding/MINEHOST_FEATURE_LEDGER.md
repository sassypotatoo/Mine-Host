# MINEHOST — FEATURE LEDGER

> Statuses: **IMPLEMENTED AND VERIFIED** / **IMPLEMENTED BUT UNVERIFIED** /
> **PARTIALLY IMPLEMENTED** / **BROKEN** / **NOT IMPLEMENTED** / **DEFERRED**.
>
> **Verification legend (7 layers, per project testing rules):**
> `[S]` static source inspection (done first-hand, `file:line` backed) ·
> `[C]` compiles · `[U]` unit tests · `[I]` instrumentation · `[N]` native-binary check ·
> `[D]` real Android device · `[M]` real Minecraft client connection.
>
> **Environment limitation, stated plainly:** this investigation is `[S]` throughout
> (source-read), plus `[C]`/`[U]` inferred from maintainer CI/commit evidence and a repo
> wiring check. It could not and did **not** run a Gradle build `[C→run]`, launch the app
> `[D]`, or connect a real Minecraft client `[M]`. `[N]` is assessed from the CI gate's
> existence, not an actual APK inspection here. Nothing below is claimed device-verified or
> client-connected. The `[M]` column is `NOT DONE (env)` for every feature.

---

## A. Core hosting (P1/P2)

### A1. Server profile CRUD — **IMPLEMENTED AND VERIFIED** `[S][C][U]`
- Files: `data/ServerProfileRepository.kt`, `data/ServerProfile.kt`, `MainViewModel.createServer/updateServer/deleteServer`.
- Real transactional JSON store (master + per-server metadata), UUID-authoritative, port
  allocation, seed guard, emergency recovery, atomic writes with rollback.
- Verification: `[S]` read fully (both files, `createServer` path). `[U]` `ServerProfileRepository`/
  engine-config unit tests exist (`BedrockEngineHardeningTest`, regression tests per commit `93ba3cb`).
- Missing: none known. `[M]` NOT DONE.

### A2. Engine launch (real JVM process) — **IMPLEMENTED** `[S][C][U]`
- Files: `server/engine/JvmServerEngineBase.kt`, `server/ServerFactory.kt`, `server/JavaRuntimeManager.kt`.
- Real `Process` start via native launcher; real stdout/stderr/stdin; real JVM args
  (`-Xms/-Xmx`, G1/Serial GC by size, headless, UTF-8, jline-dumb for DUMB terminals).
- Verification: `[S]` + base-class + factory read. `[U]` hardening tests exist.
- Missing: `[D][M]` end-to-end not exercised here.
- Note: `ServerType` enum lists `PURPUR/FORGE/CROSSPLAY` with **no factory mapping** and no
  catalog entry → effectively unimplemented (see A7).

### A3. Java runtime install/validate — **IMPLEMENTED** `[S][C]`
- Files: `server/JavaRuntimeInstaller.kt`, `termux/TermuxPackageResolver.kt`, `server/JavaRuntimeManager.kt`, cpp `main.cpp`.
- Real: downloads Termux `openjdk-*` `.deb` (OkHttp), verifies size + SHA-256, extracts
  (`TarArchiveInputStream` with traversal guards), normalizes a Java home, runs a real
  `java`-execution validation, commit/rollback. Native launcher: real `dlopen(libjli)` +
  `JLI_Launch` with `execv(bin/java)` fallback.
- Verification: `[S]` (installer + resolver + manager + main.cpp). `[C]`/`[U]` — **caveat:
  `JavaRuntimeManager.kt` has a confirmed NUL-byte defect at line 388** (see PROBLEMS #1).
- No PRoot; Termux used only as an artifact source, not a dev/runtime dependency — compliant
  with restrictions.

### A4. Engine JAR download + verify — **IMPLEMENTED** `[S][C]`
- Files: `server/Downloader.kt`, `server/version/*`.
- Real HTTP with retries/backoff, streaming to `.part`, ZIP→JAR extraction, atomic move,
  SHA-256 vs trusted value (publisher catalog or manually-verified), fail-closed when no
  trusted checksum. `"PLACEHOLDER"` literals are **rejection guards** (`Downloader.kt:786`,
  `ServerManager.kt:381`), not fakes.
- Verification: `[S]`. `[M]` NOT DONE.

### A5. Version catalog + install transaction — **IMPLEMENTED** `[S][C]`
- Files: `server/version/EngineVersionCatalogRepository.kt`, `EngineVersionTransactionManager.kt`,
  `res/raw/engine_versions.json`.
- Real data (11 engine builds with real URLs + SHA-256), fail-closed parsing (HTTPS-only,
  trusted hosts, Java 8–25, engine-id match), real backup→install→health-check→rollback.
- Verification: `[S]`.

### A6. Server lifecycle (start/stop/restart/console) — **IMPLEMENTED** `[S][C][U]`
- Files: `ServerManager.kt`, `MainViewModel.kt` (`startServer`/`stopServer`/`restartServer`/`sendCommand`).
- Real console (stdin write, stdout read), graceful stop + force-kill, crash-loop guard,
  process-death recovery (`ServerRunStateStore`), status reconciliation (`RuntimeStateTruth`).
- Verification: `[S]` + regression tests. `[D][M]` NOT DONE.

### A7. Paper / Vanilla / Fabric (Java Edition) — **IMPLEMENTED BUT UNVERIFIED** `[S]`
- Files: `javaedition/PaperResolver.kt`, `ServerType.kt`, catalog entries `java_paper/java_vanilla/java_fabric`.
- Paper via real PaperMC v3 API; Vanilla/Fabric via Mojang/Fabric meta with pinned SHA-256.
  Java 25 required for Vanilla/Fabric (runtime majors support 25 — OK).
- Verification: `[S]` only — dynamic Paper API resolution and Java-25 runtime availability
  NOT exercised here. **`[M]` NOT DONE.** Vanilla/Fabric "26.2" version strings and Java-25
  dependency should be confirmed against live services before launch.

---

## B. Bedrock engines & networking (P2)

### B1. Bedrock engine launch (Nukkit/PM1E/PowerNukkitX/Cloudburst/MOT) — **IMPLEMENTED** `[S][C][U]`
- All five are real JAR launches through `BedrockJavaEngineBase`→`JvmServerEngineBase`. Thin
  subclasses (`NukkitEngine.kt:8-32` etc.); Nukkit-MOT adds log4j args + protocol discovery.
- PowerNukkit legacy (`bedrock_power_nukkit`) is correctly `available=false`
  ("Legacy engine no longer supported", `ServerTemplate.kt:36`) and excluded from the UI list.
- Verification: `[S]` + hardening tests. `[D][M]` NOT DONE.

### B2. Bedrock ONLINE detection (real RakNet) — **IMPLEMENTED** `[S]`
- Real UDP RakNet `ID_UNCONNECTED_PING` → expects `0x1C` pong, parses advertisement
  (`server/health/BedrockRakNetProbe.kt:28-117`). Online requires engine-ready log + RakNet pong
  + bound-port match + world-identity (`BedrockJavaEngineBase.kt:581-826`).
- Verification: `[S]`. Packet bytes verified correct against RakNet protocol.
  `[D][M]` NOT DONE.

### B3. Java ONLINE detection — **IMPLEMENTED** `[S]`
- eula + properties + real TCP connect + real Server List Ping → `maybeMarkJavaOnline`.
- `[S]`; `[D][M]` NOT DONE.

### B4. Player list (real, never fabricated) — **IMPLEMENTED** `[S][C][U]`
- `server/players/EnginePlayerListParser.kt` parses real `list`/join/leave console output;
  `PlayerStateProvider` only tracks when authoritative names arrive; staleness timeout.
- Verification: `[S]` + parser tests. **No fabricated counts found anywhere.** `[D][M]` NOT DONE.

---

## C. World management (P2)

### C1. World import/export/duplicate/rename/delete/setActive — **IMPLEMENTED** `[S][C]`
- Files: `world/WorldManagerV2.kt`, `LocalServerDataService.kt`.
- Real two-phase prepare/finalize, real stream copy + ZIP extraction + `fsync`, journaled
  atomic commit with crash recovery (`WorldImportJournalManager`).
- Verification: `[S]` + `WorldManagerV2` test scaffolding. `[D][M]` NOT DONE.

### C2. Bedrock LevelDB reader — **IMPLEMENTED** `[S]`
- `world/BedrockLevelDbReader.kt` — real LevelDB parser (MANIFEST/CURRENT, SSTables, logs,
  Snappy + DEFLATE, CRC32C). Read-only inspection.
- Verification: `[S]`. `[D][M]` NOT DONE.

### C3. World adapter / protected-launch / verification — **BROKEN (disabled + dead code)** `[S]`
- Adapters exist and are real (`NukkitMotWorldAdapter`, `EngineWorldAdapterRegistry`, etc.),
  **but `ServerManager.kt:458` hard-codes `worldAdapterEnabled = false`**, so
  `BedrockJavaEngineBase.kt:226/435` skips world inspection and launches the raw JAR.
- Positive verification transitions are **dead code** (no callers):
  `WorldCompatibilityCore.finalizeProtectedVerification:167`,
  `ProtectedWorldLaunchGate:13`, `ImportedWorldVerificationStore.markProvisionallyLoaded:174`.
  No code sets `WORLD_VERIFIED`/`WORLD_PROVISIONALLY_LOADED`.
- Real & wired: `WORLD_LOAD_FAILED` on real world-incompatibility.
- This is **intentionally off by default** (git `9227872`) but the user UI toggle
  (`ServerSettingsScreen.kt:159-160`) still exists and has **no effect on launch**.
- `[S]` verified; `[D][M]` NOT DONE. See PROBLEMS #4 / #5.

### C4. `BedrockWorldMutationRule` / mutation runner — **NOT IMPLEMENTED** `[S]`
- Interface + runner exist with **no implementations and no callers**.
- `[S]` verified.

---

## D. Roadmap / deferred features (P4/P5/P6)

### D1. Supabase authentication (incl. Google login via Supabase) — **IMPLEMENTED BUT UNVERIFIED** `[S]`
- Files: `auth/SupabaseAuthManager.kt` (real PKCE OAuth, `createGoogleLoginIntent`,
  real `$projectUrl/auth/v1/authorize?...provider=google`), `auth/SupabaseRestClient.kt`
  (real OkHttp, JWT, RLS, 401 refresh+retry). Credentials in `EncryptedPreferences`.
- Config injected via the secrets plugin from `.env` (defaults in committed `.env.example`,
  which carries a real Supabase URL + publishable/anon key — public-by-design, RLS-guarded).
- Verification: `[S]`. **`[D]` NOT DONE** — a live OAuth round-trip and a real Supabase
  project could not be exercised here.
- Note: there is **no standalone Google SDK / CredentialManager** integration; Google login
  is only the Supabase OAuth provider. (Consistent with "Google auth is future" — present as a
  Supabase provider, not as a first-class flow.)

### D2. Remote / friend management — **IMPLEMENTED BUT UNVERIFIED** `[S]`
- Files: `friends/*`, `RemoteAccessForegroundService`, wired from `MainViewModel.setRemoteAccessEnabled`.
- Supabase-backed device/server registration, invites, roles, revoke; `RemoteCommandPolicy`.
- `[S]`; `[D]` NOT DONE.

### D3. Marketplace — **IMPLEMENTED BUT UNVERIFIED** `[S]`
- Files: `marketplace/*`, catalog from `assets/marketplace/content-catalog.json`.
- Compatibility constraints + installation registry; installs go through the plugin installer
  with pending-verification.
- `[S]`; `[D]` NOT DONE.

### D4. Plugin management — **IMPLEMENTED** `[S][C]`
- Files: `plugins/PluginInstaller.kt`, `PluginLifecycleManager.kt`, `PluginEngineAdapter.kt`,
  `LocalServerDataService.importPlugin/listPlugins/togglePlugin`.
- Real file copy into `plugins/` with safety backup; honest `PendingVerification` result
  requiring real startup-log verification before marking installed.
- `[S]`; `[D][M]` NOT DONE.

### D5. AI assistant (Gemini) — **PARTIALLY IMPLEMENTED** `[S]`
- Files: `ai/AiAssistantService.kt`, `ai/GeminiService.kt`, `ai/AiContextRedactor.kt`,
  `ai/AiCredentialStore.kt`, `ai/AiRecommendationTransactionManager.kt`.
- Real plan/ask flow with a transaction manager (apply with backup + before/after compare).
  Credentials via `AiCredentialStore` (BYO Gemini key) **or** a proxy URL
  (`MINEHOST_AI_PROXY_URL`, defaults to `http://localhost` placeholder in `.env.example`).
- PARTIAL: proxy not pre-configured (placeholder); `[D]` NOT DONE; real Gemini call NOT made here.
- No fabricated AI output.

### D6. FRP tunneling — **IMPLEMENTED BUT UNVERIFIED** `[S]` (future-facing)
- Files: `tunnel/TunnelManager.kt`, `tunnel/TunnelCredentialStore.kt`.
- Executes a real frpc ARM64 binary, installed with publisher SHA-256
  (`MainViewModel.installTunnelBinary`). Requires the user to supply the binary + a server.
- `[S]`; `[D][M]` NOT DONE. Per restrictions, FRP is a future capability, not required now.

### D7. Backups — **IMPLEMENTED** `[S]`
- Files: `backup/BackupManagerV2.kt` — real `ZipOutputStream` with a manifest, phased
  backup/restore with rollback. Used across settings/plugin/optimization/world flows.
- `[S]`; `[M]` NOT DONE.

### D8. Performance telemetry & optimization — **IMPLEMENTED** `[S]`
- Files: `performance/DeviceHealthMonitor.kt`, `performance/ServerOptimizationManager.kt`.
  Real process metrics (`ProcessMetricsReader`) via `Process.getRuntimeInfo`-style reads;
  optimization plans propose real properties changes with backup.
- `[S]`; `[D]` NOT DONE.

### D9. Diagnostics export — **IMPLEMENTED** `[S]`
- Files: `diagnostics/DiagnosticExportManager.kt` — real bundle of profile/status/metrics/
  plugins/logs/crashes/device. `[S]`.

### D10. Firebase Test Lab CI integration — **PARTIALLY IMPLEMENTED** `[S]`
- Files: `tools/run-firebase-test-lab.sh`, `tools/test_firebase_test_lab.py`,
  `.github/workflows/android.yml`, native-launcher APK verify script.
- Real CI wiring exists (gated on `compileDebugKotlin` + unit tests + native-launcher APK
  check + Firebase run). Recent commits harden it (fail-closed provenance, APK validation,
  version-catalog resolution). Requires Firebase credentials/bucket (`.env` /
  `FIREBASE_TESTLAB_BUCKET`) configured; cannot execute here. `[S]`; `[I]` NOT DONE.

---

## F. Summary counts

- **IMPLEMENTED (source-verified, not device-verified):** A1, A2, A3, A4, A5, A6, B1, B2,
  B3, B4, C1, C2, D4, D7, D8, D9.
- **IMPLEMENTED BUT UNVERIFIED (external/config-dependent):** A7, D1, D2, D3, D6, D10.
- **PARTIALLY IMPLEMENTED:** D5.
- **BROKEN / disabled:** C3 (world adapter + verification off + dead positive transitions).
- **NOT IMPLEMENTED:** C4 (world mutation rule), plus `ServerType` PURPUR/FORGE/CROSSPLAY.

**Nothing in this project was found to be faked or simulated.** The core path is real
end-to-end. The main gaps are (1) the disabled world-verification subsystem, (2) external
dependencies (Supabase, Gemini proxy, PaperMC API, FRP binary) that must be configured/tested
on a device, and (3) this environment's inability to run build/device/client-connection layers.