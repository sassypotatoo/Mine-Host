# MINEHOST — MASTER CONTEXT

> Generated from **direct source inspection** on 2026-12-16. Git HEAD: `ef8cf92`.
> Every claim below is traceable to `file:line`. See `MINEHOST_FEATURE_LEDGER.md` for
> per-feature verification status and `MINEHOST_PROBLEMS.md` for confirmed defects.

---

## 1. What MineHost is

MineHost is an **Android app that hosts and manages real Minecraft servers on the device
itself**. It runs genuine Minecraft server engines (Bedrock Nukkit-family + Java Edition
Paper/Vanilla/Fabric) as real JVM processes, driven by a real Java runtime that the app
extracts/validates on-device. It is **not** a remote-control client and **not** a simulator —
the app's own docs and code repeatedly emphasise "never fake" (see `CLAUDE.md`, engine
comments such as `EnginePlayerListParser.kt:10` — *"never synthesizes names from player
counts"*).

- **Package namespace / source dir:** source lives under package `com.example`
  (`app/build.gradle.kts:52`), but the **applicationId is `com.aistudio.minehost.qweras`**
  (`app/build.gradle.kts:59`). Do not confuse the two.
- **Single Gradle module `:app`** — no multi-module split (`settings.gradle.kts`).
- **Build versions:** AGP `9.1.1`, Gradle `9.3.1` (wrapper), Kotlin `2.2.10`,
  minSdk 26, targetSdk/compileSdk 36, buildTools 36.0.0, versionCode 4, versionName "1.0"
  (`gradle/libs.versions.toml`, `gradle/wrapper/gradle-wrapper.properties`, `app/build.gradle.kts`).
- **Binary ABIs:** native code ships **ARM64 only** (`abiFilters = arm64-v8a`,
  `app/build.gradle.kts:76-78`).

---

## 2. Architecture in one page

```
UI (Jetpack Compose, Material3)
   └── MainViewModel  (orchestrates every user action)
         ├── ServerProfileRepository   (JSON profile store, transactional)
         ├── EngineVersionCatalogRepository (static + dynamic version catalog)
         ├── ServerManager             (owns REAL processes, keyed by profile UUID)
         │      ├── ServerFactory → JvmServerEngineBase → real Process
         │      │      ├── JavaEditionEngineBase   (Paper/Vanilla/Fabric)
         │      │      └── BedrockJavaEngineBase   (Nukkit/PowerNukkitX/Cloudburst/MOT/PM1E)
         │      ├── JavaRuntimeManager → libminehost_jvm_launcher.so → JLI_Launch/execv bin/java
         │      ├── Downloader / JavaRuntimeInstaller (real network I/O + SHA-256)
         │      └── TunnelManager (FRP), metrics, console routers
         ├── LocalServerDataService    (per-server files: properties, worlds, plugins, backups)
         ├── WorldManagerV2           (LevelDB world import/export, journal + working copies)
         └── feature repos: auth (Supabase), marketplace, friends, AI (Gemini)
```

**Key invariant (see `ServerManager.kt:40-44`):** every real server process is owned by
`ServerManager`, keyed by immutable profile UUID. UI selection never owns or destroys a
process. This is deliberate and load-bearing.

---

## 3. Module / package map (`app/src/main/java/com/example/`)

| Package | Responsibility | Notes |
|---|---|---|
| `MainActivity.kt`, `MainViewModel.kt` | Entry point + single orchestrator ViewModel | ViewModel is large (~3065 lines) |
| `MineHostApplication.kt` | Application-scoped singletons + notification channels | lazily builds all repos/managers |
| `server/` | Process lifecycle, engines, download, runtime, versioning | the heart of the app |
| `server/engine/` | `ServerEngine` interface + engine base classes | real `Process` I/O |
| `server/version/` | Version catalog, install transactions, compatibility | fail-closed validation |
| `server/updates/` | Release-discovery sources (GitHub/Jenkins) + atomic JSON store | |
| `server/players/` | Player list parsing from **real** console output | never fabricated |
| `server/health/` | Log-line health classification | drives ONLINE transitions |
| `world/` | LevelDB world import/export, working copies, journals | large subsystem (~35 files) |
| `data/` | Profiles, per-server data service, persistence | transactional JSON |
| `auth/` | Supabase OAuth + REST (real) | Google login via Supabase provider |
| `marketplace/` | Marketplace catalog + installer | catalog from assets |
| `plugins/` | Plugin install/lifecycle (real file copy) | pending-verification model |
| `ai/` | Gemini-backed assistant + context redactor | BYO API key / proxy |
| `friends/` | Remote-access / friend management (Supabase-backed) | |
| `tunnel/` | FRP tunneling (frpc binary executed as real process) | future-facing |
| `backup/` | `BackupManagerV2` — real Zip + manifest | used across the app |
| `security/` | `EncryptedPreferences` | token/credential storage |
| `performance/` | DeviceHealthMonitor + optimization manager | telemetry + safe plans |
| `ui/` | Compose screens + navigation | `MineHostNavHost` |
| `notifications/` | Notification management | channels in Application |
| `diagnostics/` | Diagnostic bundle export | |
| `prepare/` | `PrepareServerCoordinator` (batch prepare) | |
| `javaedition/` | Java-edition specific helpers | |

---

## 4. The most important classes

- **`ServerManager`** (`server/ServerManager.kt`) — the real-process owner. `startServer`,
  `stopServer`, `restartServer`, `sendCommand`, player refresh, save coordination, tunnels,
  `restorePersistedState` (process-death recovery via `ServerRunStateStore`).
- **`JvmServerEngineBase`** (`server/engine/JvmServerEngineBase.kt`, ~1070 lines) — the actual
  engine: downloads/verifies the engine JAR, builds JVM args, launches the process via
  `JavaRuntimeManager.createLauncherProcessBuilder(...).start()`, reads real stdout/stderr,
  writes real stdin, detects crash loops, does graceful stop + force-kill.
- **`JavaEditionEngineBase`** / **`BedrockJavaEngineBase`** (`server/engine/`) — readiness
  probes. Java: writes `eula.txt`, applies `server.properties`, does a real TCP + Server-List-Ping
  probe. Bedrock: sends a real RakNet unconnected ping (`server/health/BedrockRakNetProbe.kt`).
- **`JavaRuntimeManager`** (`server/JavaRuntimeManager.kt`, ~696 lines) — runtime
  ensure/validate/orchestrate. `SUPPORTED_RUNTIME_MAJORS = {17, 21, 25}`.
- **`JavaRuntimeInstaller`** (`server/JavaRuntimeInstaller.kt`) — downloads `.deb` packages
  (OkHttp), verifies SHA-256, extracts (commons-compress `TarArchiveInputStream`), normalizes
  a Java home (`JavaRuntimeInstaller.kt:155,165,171,189`).
- **`main.cpp`** (`app/src/main/cpp/minehost_jvm_launcher/main.cpp`) — native launcher;
  `dlopen`+`dlsym` `JLI_Launch` on `libjli`, else `execv` `bin/java`. Reads args from env vars
  (`MINEHOST_RUNTIME_HOME`, `MINEHOST_JAVA_MAJOR`, `MINEHOST_ARG_COUNT`, `MINEHOST_ARG_<i>`,
  `MINEHOST_LIBJLI_PATH`). Built by CMake into `libminehost_jvm_launcher.so`.
- **`EngineVersionCatalogRepository`** (`server/version/`) — merges the static bundled catalog
  (`res/raw/engine_versions.json`) with a dynamic `verified_remote_versions.json`, fail-closed.
- **`ServerProfileRepository`** (`data/ServerProfileRepository.kt`, ~600 lines) — UUID-authoritative
  transactional profile store; master `profiles.json` + per-server `.minehost/profile.json`.
- **`WorldManagerV2`** (`world/WorldManagerV2.kt`, ~970 lines) — world import/export with a
  journal + working-copy protection.

---

## 5. Server lifecycle (real)

1. **Create** — `MainViewModel.createServer` (`MainViewModel.kt:736`): validates installability,
   trusted checksum / official-resolved-jar / manual-JAR+SHA-256, `EngineCompatibilityValidator`,
   then `ServerProfileRepository.createProfile` (allocates UUID + port), writes `server.properties`.
2. **Start** — `MainViewModel.startServer` (`:1034`) → checks `template.available` →
   `ServerManager.startServer(id, memoryMb)` → `ServerFactory.createEngine(...)` →
   `JvmServerEngineBase.startServer()` → `JavaRuntimeManager.ensureRuntimeReady` →
   `createLauncherProcessBuilder().start()` → real `Process`.
3. **Readiness → ONLINE** —
   - Java: eula + properties + real TCP connect + real Server-List-Ping →
     `maybeMarkJavaOnline` (`javaedition`/`server/engine/JavaEditionEngineBase.kt`).
   - Bedrock: engine-ready log line (e.g. `"Done ("`) + real RakNet unconnected-ping pong
     + bound-port parse + world-identity verified → `markOnline` (`server/engine/BedrockJavaEngineBase.kt:581-826`).
   - `ServerManager` reconciles via `RuntimeStateTruth`.
4. **Stop/Restart** — graceful `stop` command with 5s wait then force-kill; `ServerManager`
   maps exit → `STOPPED/CRASHED/FAILED/PORT_MISMATCH`.
5. **Crash-loop guard** — 3 crashes / 60s trips a guard (see `JvmServerEngineBase`, `ServerManager`).
6. **Process-death recovery** — `ServerManager.restorePersistedState` reads `ServerRunStateStore`
   so status/logs survive the app process being killed.

---

## 6. Runtime + native integration

- **Runtimes live at** `context.noBackupFilesDir/minehost-runtimes/java<major>`
  (`JavaRuntimeManager.getRuntimeHome`). Supported majors: **17, 21, 25**.
- **Integrity gate:** metadata `minehost-runtime-metadata.json` + `release` file + ABI check
  (`arm64-v8a`) + required files + executable `bin/` + fingerprint
  (`JavaRuntimeManager.verifyRuntimeIntegrity`). Fail-closed.
- **Launch:** `createLauncherProcessBuilder` prefers the native launcher
  (`libminehost_jvm_launcher.so`), passing JVM args via env vars; removes
  `JAVA_TOOL_OPTIONS/_JAVA_OPTIONS/CLASSPATH` from the child env.
- **Native launcher path is PROTECTED** — do not rewrite casually (project restriction).
- CMake (`app/src/main/cpp/minehost_jvm_launcher/CMakeLists.txt`) builds the `.so` into the APK
  jniLibs (`useLegacyPackaging = true`).

---

## 7. Storage architecture

- **Profiles:** `filesDir/servers/profiles.json` (master) + per-server
  `.minehost/profile.json`. Atomic writes via `AtomicJsonFileStore`. Crash recovery via
  `emergencyScanIndividualProfilesLocked` (`ServerProfileRepository.kt:389`).
- **Per-server files** under the server directory: `server.properties`, `worlds/`, `plugins/`,
  `backups/*.zip`, `.minehost/icon`, `.minehost/engine-installation.json`.
- **Version catalog:** static `res/raw/engine_versions.json` (bundled) + dynamic
  `filesDir/version-catalog/verified_remote_versions.json` (starts empty, populated by
  `promoteRelease`).
- **Run state:** `ServerRunStateStore` (persisted status/logs survive process death).
- **Credentials:** `EncryptedPreferences` (`security/`).
- All file writes in `LocalServerDataService` are atomic (`moveAtomically` with `ATOMIC_MOVE`,
  fallback to `REPLACE_EXISTING`, `:603`). Path traversal is checked in `resolve()` (`:37-43`).

---

## 8. Networking

- **Ports:** Bedrock default 19132/UDP (RakNet), Java default 25565/TCP. Ports allocated by
  `PortAllocator.findAvailable`; UDP availability tested by real `DatagramSocket.bind`
  (`server/PortBinder.kt`). Reservations in `RuntimePortReservationRegistry` (session-aware,
  both TCP/UDP).
- **Bedrock readiness probe:** real RakNet `ID_UNCONNECTED_PING` (0x01 + 8-byte timestamp +
  16-byte magic + 8-byte GUID) sent to `127.0.0.1:<port>`; expects 0x1C pong and parses the
  `;`-delimited advertisement (`server/health/BedrockRakNetProbe.kt:28-117`).
- **Java readiness:** real TCP connect + Server List Ping protocol (`JavaStatusPingProbe`).
- **Tunneling (FRP):** `TunnelManager` + `TunnelCredentialStore`; frpc ARM64 binary installed
  with a publisher SHA-256 (`MainViewModel.installTunnelBinary`). Future-facing feature.
- **Minecraft traffic itself** is bound by the server JAR process, not the app.

---

## 9. World management

- **Import = two-phase:** `prepareArchive`/`prepareFolder` (inspect + stage) then
  `finalizeImport` (atomic commit). Journaled by `WorldImportJournalManager`
  (`startTransaction`, `recoverIncompleteTransactions`) for crash safety
  (`world/WorldManagerV2.kt:597-605`, `LocalServerDataService.prepareWorldImport/finalizeWorldImport`).
- **Working-copy / protected-world mechanism:** `WorldWorkingCopyManager` with registration;
  the active world can be protected during import so a failed import cannot corrupt it.
  Real file copies, `ATOMIC_MOVE`.
- **LevelDB inspection:** `world/BedrockLevelDbReader.kt` + NBT readers — real parsers for
  Bedrock level data (used by `BedrockWorldInspector` for verification/metadata).
- **Verification states:** verified vs provisionally-loaded vs failed are decided by real checks
  (see `BedrockWorldInspector`, `ProtectedWorldLaunchGate`, `ImportedWorldVerificationStore`).
- **World ADAPTER status:** the adapter pipeline is **intentionally disabled by default**
  (`ServerProfile.worldAdapterEnabled = false`; git `9227872` "completely turn off world adapter
  by default"). The launch path currently **hard-codes `worldAdapterEnabled = false`**
  (`ServerManager.kt:458`), so the adapter classes (`NukkitMotWorldAdapter`, etc.) are present
  but **not wired into live launches**. `BedrockJavaEngineBase` uses a pass-through adapter when
  disabled (`:226`, `:435`). See PROBLEMS #4 (dead UI toggle).

---

## 10. Engine integrations (all real JAR launches)

| Engine | Template id | Java default | Catalog status |
|---|---|---|---|
| PowerNukkitX | `bedrock_power_nukkit_x` | 21 | available, recommended (2.0.0) |
| Cloudburst Nukkit | `bedrock_cloudburst_nukkit` | 21 | available, recommended (1241) |
| PM1E (Nukkit) | `bedrock_nukkit` | 17 | available, recommended (4508) |
| Nukkit-MOT | `nukkit-mot` | 17 | available, recommended (1361) |
| PowerNukkit (legacy) | `bedrock_power_nukkit` | 17 | **`available=false`** ("Legacy engine no longer supported") |
| Paper | `java_paper` | 17 | available (dynamic PAPER_API) |
| Vanilla | `java_vanilla` | 25 | available (26.2, Mojang) |
| Fabric | `java_fabric` | 25 | available (26.2, Fabric meta) |

`ServerFactory.createEngine` throws `error("Unsupported engine ID")` for unknown IDs and
requires `engineVersion.engineId == template.id`. Catalog entries carry **real download URLs
(GitHub/Jenkins/Mojang/Fabric/PaperMC) with SHA-256** (`res/raw/engine_versions.json`).
`ServerType` enum still lists `PURPUR/FORGE/CROSSPLAY` with **no factory mapping** — see ledger.

---

## 11. Key dependencies (`gradle/libs.versions.toml`)

Compose BOM 2024.09.00, Navigation-Compose 2.8.9, WorkManager 2.10.0, OkHttp 4.10.0,
Moshi 1.15.2, Coil 2.7.0, snakeyaml 2.3, commons-compress 1.27.1 (tar/`.deb` extract),
xz 1.10. Tests: Robolectric 4.16.1, mockk 1.13.13, roborazzi 1.59.0. Secrets via
`com.google.android.libraries.mapsplatform.secrets-gradle-plugin` reading `.env`
(properties file) with `.env.example` defaults (`app/build.gradle.kts:138-140`).

---

## 12. Configuration & secrets

- Runtime-config values are injected into `BuildConfig` by the **secrets Gradle plugin** from
  `.env` (or the `.env.example` defaults). `.env` is **git-ignored and absent** in a fresh clone.
- `.env.example` (committed) contains a **real Supabase URL and publishable key** — the
  publishable (anon) key is public by design (RLS-guarded, per the file's own comment) but the
  app depends on that specific Supabase project. The AI proxy URL defaults to `http://localhost`
  (placeholder). See PROBLEMS #9.
- Build requires `.env` (or the env vars) for auth/AI to actually work; **compilation still
  succeeds** via `.env.example` defaults.

---

## 13. Project restrictions & philosophy (respect these)

- **Do NOT** use PRoot. **Do NOT** suggest Termux as a dev environment.
- **PROTECTED components — do not rewrite casually:** native JVM launcher, runtime
  extraction/validation, runtime normalization, CMake config, native launcher binary, engine
  download, server launch commands.
- No official BDS. FRP is future, not immediate. Supabase-auth/marketplace/plugin-ecosystem/
  AI-assistant/remote management are roadmap items unless prioritised. Google/Allay caveats as
  stated by the project owner.
- **Never fake**: no simulated logs/startup/player counts/progress. Never claim "works" without
  execution evidence. Never silently ignore errors or hide compatibility failures. Never destroy
  working functionality. No unnecessary architectural changes.