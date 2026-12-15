# MINEHOST — PROBLEMS

> Only **actual** problems verified against source, with `file:line`. Where something could
> not be confirmed in this environment (no Gradle build / no device), that is stated
> explicitly instead of guessed. Ordered roughly by severity.

---

## P1 — Source-integrity defect: literal NUL byte in a "protected" runtime file  ⚠️ CODE DEFECT
- **Where:** `app/src/main/java/com/example/server/JavaRuntimeManager.kt:388`
  (byte offset 14856). The line reads
  `require(javaArguments.none { it.indexOf('<0x00>') >= 0 }) {`
  where `<0x00>` is a **raw NUL byte**, not the Kotlin escape `'\u0000'`.
- **Evidence:** `file ...JavaRuntimeManager.kt` reports `data` (not text); the byte is a real
  `0x00` between the single quotes of a char literal (confirmed by a byte-level scan).
- **Impact:** the file is treated as binary by `grep`/ripgrep, silently breaking code search and
  CI grep gates for that file; it is a corrupted-byte smell inside a protected system
  (runtimeManager). Kotlin likely still lexes `'<0x00>'` as codepoint 0 (commit `e5df515`
  says this file compiles), so it is **probably not a hard compile failure** — but that is not
  proven here (no build run).
- **Simplest fix:** replace the raw byte with the escape: `it.indexOf('\u0000') >= 0`.
- **Category:** code hygiene / tooling; possible latent compile risk. Not a runtime data bug.

## P2 — World-adapter subsystem is OFF and its verification path is dead code  🔴 FUNCTIONAL GAP
- **Where (disable):** `app/src/main/java/com/example/server/ServerManager.kt:458` sets
  `worldAdapterEnabled = false` when building `EngineServerConfig`, overriding the data-class
  default `true` (`EngineServerConfig.kt:19`) and any user setting. Consequence:
  `BedrockJavaEngineBase.kt:226` and `:435` skip world inspection / identity verification and
  launch the raw JAR.
- **Where (dead code, confirmed no callers):**
  `WorldCompatibilityCore.finalizeProtectedVerification:167`,
  `ProtectedWorldLaunchGate:13`,
  `ImportedWorldVerificationStore.markProvisionallyLoaded:174`;
  `markVerified:215` is only reachable *through* the dead `finalizeProtectedVerification`.
  Repo-wide grep finds **no caller** for any of these, and **no code sets**
  `WORLD_VERIFIED`/`WORLD_PROVISIONALLY_LOADED`.
- **Impact:** the "protected world" verification engine is real but unreachable; imported
  worlds can never reach a fully-verified state at runtime. Only the negative transition
  (`WORLD_LOAD_FAILED` on real incompatibility, `BedrockJavaEngineBase.kt:388`) is wired.
- **Is it intentional?** Partly: git `9227872` "completely turn off world adapter by default"
  intentionally disabled it. But the UI toggle (`ServerSettingsScreen.kt:159-160`) and the
  profile field still exist, so **a user who flips the toggle gets no behavior change** — a
  dead control.
- **Simplest fix options (needs owner decision):** either (a) honor the profile flag by
  passing `worldAdapterEnabled = profile.worldAdapterEnabled` at `ServerManager.kt:458` and
  wire `finalizeProtectedVerification`/`ProtectedWorldLaunchGate` into the ONLINE transition,
  or (b) remove/hide the dead UI toggle and the unreachable verification code to stop
  advertising a feature that does nothing.

## P3 — Configuration must be supplied at build/runtime; a live project is committed in example  🟡 CONFIG/DEPENDENCY
- **Where:** secrets plugin reads `.env` with `.env.example` defaults
  (`app/build.gradle.kts:138-140`). `.env` is `.gitignore`d and **absent** in this checkout.
- **Facts:** `.env.example` contains a real Supabase URL (`https://gzbttcbelrfdmpyjjcph.supabase.co`)
  and a Supabase **publishable/anon** key, plus `MINEHOST_AI_PROXY_URL="http://localhost"`
  (placeholder). Publishable keys are public-by-design and RLS-guarded (per the file's own
  comment), so this is **not a leaked secret** — but auth/AI/marketplace/friends all depend on
  that specific Supabase project and on a real `.env` being present.
- **Impact:** a fresh clone **compiles** (example defaults) but auth/AI will not function until
  a real `.env` (or env vars / Gradle properties) is provided. Reviewers may mistakenly think
  auth is broken when it is merely unconfigured.
- **Category:** setup/reliability. `[S]` verified; `[D]` not exercised.

## P4 — Unit tests and CI are known to pass; a clean build was NOT reproduced here  🟡 UNVERIFIED-BY-ME
- A subagent draft flagged "AGP 9.1.1 / Gradle 9.3.1 unresolvable" and "no Kotlin Android
  plugin" as build blockers. **Corrected after verification:**
  - AGP `9.1.1` + Gradle `9.3.1` + compileSdk/buildTools 36 are internally consistent and
    plausible for the session date (2026-12-16); they are **not** evidence of a broken build.
  - `org.jetbrains.kotlin.android` is not listed as a plugin, yet the project uses the
    `kotlin { compilerOptions { ... } }` DSL (`app/build.gradle.kts:143-145`) and CI runs
    `:app:compileDebugKotlin`; commit `93ba3cb` (near HEAD) reports **"All regression tests now
    pass."** So the tree builds in the maintainer's environment.
- **Honest limitation:** no Gradle build/unit-test run was performed in this environment, so
  compilation is **IMPLED-OK from maintainer evidence, not independently confirmed here**.
- **Action for the owner:** confirm `./gradlew :app:assembleDebug` on a clean machine with the
  intended AGP/Gradle/Kotlin versions, purely to have first-party reproduction.

## P5 — Debug `println` noise in a fail-closed path  🟢 MINOR
- **Where:** `server/Downloader.kt:393-405` contains leftover `println("DEBUG: …")` lines
  around Paper-identity trust failures.
- **Impact:** log noise; logic is correct (they accompany `return false`). Remove before release.

## P6 — Legacy PowerNukkit is launchable via factory but hidden/disabled in UI  🟢 CONSISTENCY
- **Where:** `ServerFactory.kt:37` still maps `"bedrock_power_nukkit"` → `PowerNukkitEngine`
  and `EngineCatalog.kt:95-103` includes `POWER_NUKKIT_1_5_2`, but `TemplateRegistry.ALL_TEMPLATES`
  excludes it and the catalog marks it `available=false, deprecated`.
- **Impact:** a profile that somehow references the legacy id can still attempt to start via
  the factory. Low risk (the start path also checks `template.available`), but the surfaces
  are inconsistent. Consider gating the factory mapping too.

## P7 — `BedrockWorldMutationRule` has no implementation/callers  🟢 DEAD / UNUSED
- **Where:** `world/BedrockWorldMutationRule.kt` interface + runner — no implementers, no
  callers.
- **Impact:** dead surface; harmless but misleading in a code map. Implement or remove.

## P8 — `ServerType` lists engines with no backing factory/catalog  🟢 PARTIAL
- **Where:** `server/ServerType.kt` `PURPUR`, `FORGE`, `CROSSPLAY` — no `ServerFactory`
  mapping, no catalog entry.
- **Impact:** `createEngine` throws `error("Unsupported engine ID")` if ever selected; they are
  effectively placeholders. Keep out of the selectable list until implemented.

## P9 — World inspection is sampled, not exhaustive  🟢 BY-DESIGN CAVEAT
- **Where:** `world/BedrockWorldInspector.kt` caps blockEntity/actor record reads at 100
  (lines ~116, ~152 per subagent report).
- **Impact:** inspection/verification sees a sample; acceptable for metadata/verification, but
  not a full-world audit. Document or parameterize if exhaustive checks are ever required.

## P10 — `MainViewModel` is very large (~3065 lines)  🟢 MAINTAINABILITY
- **Where:** `app/src/main/java/com/example/MainViewModel.kt`.
- **Impact:** single orchestrator holds create/start/stop/console/worlds/plugins/backups/
  tunnels/AI/auth/friends/marketplace. Not a bug, but a change risk concentrator. Consider
  extracting per-domain coordinators **without changing behavior**.

---

## Not problems (checked, to preempt false alarms)
- **Player counts / ONLINE / logs are NOT fabricated** anywhere in the core path
  (`EnginePlayerListParser.kt:10`; RakNet/TCP probes; real `list` command).
- **Engine JAR download URLs are NOT placeholders**; `"PLACEHOLDER"` literals are rejection
  guards (`Downloader.kt:786`, `ServerManager.kt:381`).
- **PRoot is not used**; Termux is only an artifact source for ARM64 OpenJDK debs, not a
  runtime/dev dependency. No `proot` reference exists in `app/src/main/**`.
- **Version catalog parsing is fail-closed**, not permissive (`EngineVersionCatalogRepository`).