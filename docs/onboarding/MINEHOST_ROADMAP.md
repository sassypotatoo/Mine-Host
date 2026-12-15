# MINEHOST — ROADMAP

> Prioritised P1→P6 (P1 existing-functionality/build blockers first). Every task names the
> problem it solves, the files it touches, dependencies, the approach, the **testing
> requirement** (which of the 7 verification layers it needs), and **acceptance criteria**.
> No task requires guessing — each is anchored to a finding in `MINEHOST_PROBLEMS.md`.
>
> ⚠️ Nothing here is implemented. Implementation waits for the owner's explicit go-ahead
> (project rule: no source changes until authorised).

---

## R1 — Replace the NUL byte in `JavaRuntimeManager.kt` (P1)  ✅ trivial
- **Solves:** PROBLEMS #1 — corrupted source byte that breaks grep/CI text gates and smells in
  a protected file.
- **Files:** `app/src/main/java/com/example/server/JavaRuntimeManager.kt:388`.
- **Change:** replace the raw `0x00` between the quotes with the escape `'\u0000'`
  (i.e. `it.indexOf('\u0000') >= 0`). Byte-for-byte; no logic change.
- **Dependencies:** none.
- **Approach:** single-character edit; keep the guard's intent identical.
- **Testing:** `[C]` `:app:compileDebugKotlin`; confirm `file` no longer reports `data`;
  `grep '\\u0000'` on the file now matches; `[U]` runtime manager unit tests still pass.
- **Acceptance:** file is UTF-8 text, byte offset 14856 no longer `0x00`, build+tests green,
  no behavior change.

## R2 — Resolve the world-adapter "dead control" (P2)  ⭐ needs an owner decision
- **Solves:** PROBLEMS #2/#5 — a user-facing toggle that does nothing, plus a disabled
  adapter/verification subsystem.
- **Decision first (owner):** (A) *make it real*, or (B) *remove the dead surface*. Pick one.
- **Path A — make it real:**
  - Files: `ServerManager.kt:458` (pass `worldAdapterEnabled = profile.worldAdapterEnabled`),
    `BedrockJavaEngineBase.kt:226/435`, `WorldCompatibilityCore.finalizeProtectedVerification:167`,
    `ProtectedWorldLaunchGate:13`, `ImportedWorldVerificationStore.markProvisionallyLoaded:174/215`,
    and the ONLINE transition site.
  - Change: honour the profile flag; call `finalizeProtectedVerification` on engine-ready so
    `markVerified` runs and `ProtectedWorldLaunchGate.evaluate` gates the real ONLINE transition.
  - Dependencies: adapters (`NukkitMotWorldAdapter`, `EngineWorldAdapterRegistry`) already exist.
  - Testing: `[U]` regression tests for the flag plumbing + verification state machine;
    `[D][M]` real device import of a Bedrock world → confirm it reaches `WORLD_VERIFIED` and
    `ONLINE`, and that a mismatched world reaches `WORLD_LOAD_FAILED`.
  - Acceptance: toggle visibly changes launch behavior; verified/provisional/failed states are
    all reachable via real evidence; no fake success.
- **Path B — remove the dead surface (lower risk, faster):**
  - Files: `ServerSettingsScreen.kt:159-160`, `ServerProfile.worldAdapterEnabled`,
    `MineHostModels.kt:117`, and the unreachable verification code
    (`finalizeProtectedVerification`, `ProtectedWorldLaunchGate`, `markProvisionallyLoaded`).
  - Change: drop the UI toggle + profile field (or keep field pinned `false` but hide the
    control); delete unreachable methods so the code map is honest.
  - Testing: `[U]` existing profiles still load (backward-compat: default `false`); `[C]` build.
  - Acceptance: no control exists that cannot change behavior; code map has no dead gate.

## R3 — Wire (or explicitly retire) positive world verification (P2)  ⚠️ do WITH R2-A
- **Solves:** PROBLEMS #2 — dead `finalizeProtectedVerification` / launch gate.
- Fold into R2 Path A. Standalone only if the owner wants verification restored before the
  adapter is re-enabled.
- **Testing:** `[U]` state-machine tests (PENDING→PROVISIONAL→VERIFIED, and
  PROVISIONAL→FAILED); `[D][M]` as in R2.
- **Acceptance:** `WORLD_VERIFIED` is reachable only through real checks; `markVerified` has a
  live caller.

## R4 — First-party build/version confirmation (P1)  ✅ verification
- **Solves:** PROBLEMS #4 — no build was reproduced here; AGP/Gradle/Kotlin versions should be
  confirmed resolvable by the owner.
- **Files:** none (verification) — but be ready to adjust `gradle/libs.versions.toml`
  (`agp`, `kotlin`, `composeBom`) and the wrapper if resolution fails.
- **Approach:** on a clean machine, `./gradlew clean :app:assembleDebug :app:testDebugUnitTest`.
- **Testing:** `[C][U][N]` — plus `tools/verify_native_launcher_apk.sh` to confirm
  `lib/arm64-v8a/libminehost_jvm_launcher.so` is packaged.
- **Acceptance:** clean build + unit tests + native-launcher APK check all pass on a first-party
  machine; record the exact AGP/Gradle/Kotlin versions that work.

## R5 — Implement or delete `BedrockWorldMutationRule` (P3)  🟢 cleanup
- **Solves:** PROBLEMS #7 — interface + runner with no implementers/callers.
- **Files:** `world/BedrockWorldMutationRule.kt` (+ a real implementation if needed).
- **Dependencies:** decision on whether a world-mutation feature is in scope.
- **Approach:** if out of scope, delete; if in scope, implement a concrete rule and wire a caller.
- **Testing:** `[U]`.
- **Acceptance:** no unexplained "registered but unused" type in the world package.

## R6 — Remove debug `println` from Downloader (P3)  🟢 trivial
- **Solves:** PROBLEMS #5.
- **Files:** `server/Downloader.kt:393-405`.
- **Testing:** `[C]`.
- **Acceptance:** no `println("DEBUG")` in the Paper-identity failure branch.

## R7 — Gate legacy/unbacked engines out of the factory (P4)  🟢 consistency
- **Solves:** PROBLEMS #6/#8 — legacy PowerNukkit still mappable; `PURPUR/FORGE/CROSSPLAY`
  selectable-but-unmapped.
- **Files:** `server/ServerFactory.kt`, `server/ServerType.kt`, `EngineCatalog.kt`.
- **Approach:** in `createEngine`, reject ids whose template is `available=false`, and keep
  unmapped enum values out of any selectable list (or remove them).
- **Testing:** `[U]` createEngine throws for disabled/unknown ids; `[C]`.
- **Acceptance:** a disabled engine cannot reach `createEngine`.

## R8 — Verify dynamic external integrations against live services (P4)  ⚠️ needs device/network
- **Solves:** risk in A7/D1/D3/D5/D6 — PaperMC v3 API, Paper/Vanilla/Fabric catalog "26.2" +
  Java 25, Supabase OAuth/REST, Gemini, FRP.
- **Files (verify, likely no change):** `javaedition/PaperResolver.kt`, `res/raw/engine_versions.json`
  (`java_vanilla/java_fabric` "26.2"), `auth/*`, `ai/GeminiService.kt`.
- **Approach:** with a configured `.env`, on a real device: complete a Supabase login, start a
  Paper server, confirm Vanilla/Fabric version strings resolve and Java 25 runtime installs.
- **Testing:** `[D][M]`.
- **Acceptance:** each external dependency either works end-to-end on device or is reclassified
  in the ledger as blocked/unconfigured. No "works" claim without device evidence.

## R9 — (Optional) Decompose `MainViewModel` (P5)  🟢 refactor, behavior-preserving
- **Solves:** PROBLEMS #10 — 3065-line orchestrator as a change-risk concentrator.
- **Files:** `MainViewModel.kt` → extract `ServerActionsViewModel`, `WorldActionsViewModel`,
  `AccessViewModel`, etc., delegating to the same repositories.
- **Dependencies:** all of the above first (don't refactor moving code).
- **Approach:** pure move-composition; no logic change; keep public API stable for the UI.
- **Testing:** `[U]` full existing suite stays green before/after.
- **Acceptance:** identical behavior, smaller files, tests unchanged-and-passing.

---

## P6 — Future (NOT now; respect the "no premature deferred features" rule)
- FRP tunnel UI polish / server-side (R2 in the original intent) — do only when prioritised.
- Marketplace expansion, plugin ecosystem growth, AI-assistant productization,
  remote-management hardening. Each needs its own scoped task when the owner prioritises it.

## Recommended order
1. **R1** (free) → **R6** (free) → confirm **R4**.
2. Owner **decides R2 path** (real vs remove) → do R2 (+R3 if Path A).
3. **R5**, **R7** cleanups.
4. **R8** device/network verification when a configured device is available.
5. **R9** refactor last, only if the codebase keeps growing.