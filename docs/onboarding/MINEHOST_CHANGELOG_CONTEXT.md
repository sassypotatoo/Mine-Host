# MINEHOST — CHANGELOG / DECISION CONTEXT

> Reconstructed from **git history** (154 commits, HEAD `ef8cf92`, last commit 2026-10-11) and
> cross-checked against the current code. **Confirmed** = backed by a commit and/or the code I
> read. **Assumption / unverified** = inferred from a doc pointer or commit intent but not
> proven against code — treat as a lead, not fact.

---

## CONFIRMED decisions (commit + code)

1. **Real-server, never-fake architecture.** Loading guard comments and code enforce it:
   `EnginePlayerListParser.kt:10` ("never synthesizes names"), RakNet/TCP probes,
   fail-closed catalog (`EngineVersionCatalogRepository`), fail-closed downloader
   (`Downloader.kt:713-722`). *Decision:* MineHost is a real host, not a simulator.
   Commits: `0c1d27c` (initial import) onward; philosophy cemented across c5a79f9 etc.

2. **World adapter is intentionally OFF by default — and effectively disabled.**
   Commits `9227872` "completely turn off world adapter by default", `7992af7` "complete Item 1
   World Adapter disable plan and verification". Code confirms the launch path hard-codes
   `worldAdapterEnabled = false` (`ServerManager.kt:458`). *Confirmed:* off is deliberate; the
   adapter/verification subsystem exists but is bypassed (see PROBLEMS #2).

3. **Runtime-before-engine ordering.** `36a6fb4` "deterministic runtime-before-engine ordering
   + protocol 2169 regression tests". *Confirmed:* `JvmServerEngineBase` calls
   `JavaRuntimeManager.ensureRuntimeReady` before provisioning the engine.

4. **Bedrock protocol verification failures are downgraded to warnings, not fatals.**
   `a2ebc15` "downgrade Bedrock protocol verification failures to warnings". *Confirmed:* probe
   still requires a real RakNet pong; a protocol mismatch warns rather than blocking start
   (`BedrockJavaEngineBase` ~`:896-918`).

5. **First-class Bedrock versioning.** `1a26380` "first-class Bedrock server versioning (Phase C)",
   `25fdf11` "reorder wizard VERSION before ENGINE for Bedrock first-class versioning". Shipped
   via PRs #1 and #3 (`bedrock-versioning`). *Confirmed:* version selection precedes engine in
   the wizard; catalog is version-first.

6. **Engine-start reliability hardening.** `c5a79f9` "core reliability fixes — JVM args,
   crash-loop detection, state persistence, console clear, world adapter toggle". *Confirmed:* all
   four mechanisms exist in `ServerManager`/`JvmServerEngineBase`/`ServerRunStateStore`.

7. **Download caching to avoid slow re-downloads.** `b95ee5c`/`b8747ae`/`b95ee5c` "avoid re-download
   when valid cache exists and early exit in Jar validation" (PR #2 `fix-server-downloads-slow`).
   *Confirmed:* `Downloader` has cache/early-exit + retries.

8. **Cloudburst multi-version compatibility.** `2d523c4` "improve multi-version compatibility
   validation to handle Cloudburst Nukkit properly". *Confirmed:* Cloudburst catalog entry is
   `MULTI_VERSION 1.20.70–1.26.30` with a Jenkins-snapshot URL.

9. **PM1E 4508 + Paper stable filter + Cloudburst availability.** `aa6b916`. *Confirmed:* catalog
   carries `pm1e:4508` recommended, Paper uses a dynamic stable-build filter, Cloudburst is
   available.

10. **Reverts to protect CI.** `830f086` "revert InstalledEngineVersionRepository.kt to working
    version to avoid CI failure", `dafa5cd` "revert two Phase C regressions". *Confirmed pattern:*
    the team reverts to a known-good state rather than let a broken change sit on `main`.

11. **Recent focus: Firebase Test Lab + native-launcher verification in CI.** Many HEAD-area
    commits (`c6e5b6a`, `4edd7d5`, `49b616b`, `b2f8694`, `93ba3cb`, `ef8cf92`) harden the Test Lab
    runner, APK validation, version-catalog resolution, and the `verify_native_launcher_apk.sh`
    gate. `93ba3cb` states **"All regression tests now pass."** → strong evidence the tree builds
    and tests at/near HEAD. *Confirmed:* CI is the primary verification surface; native launcher
    `libminehost_jvm_launcher.so` is a required packaged artifact.

12. **Tooling conventions:** Beats/Beast Mode v4 workflow, `/minehost-beastmode` toggle,
    push-gating, Termux shebang fixes for CI scripts, and "capability gating" for autonomous work
    (commits `955bc2e`, `d90c216`, `164148b`, etc.). *Confirmed:* a strong automated-workflow
    discipline exists (in `.claude/`, `tools/`).

---

## Architectural constraints (confirmed by code/owner rules)

- **Application-scoped process ownership.** `ServerManager` owns real processes keyed by
  profile UUID; UI selection never destroys a process (`ServerManager.kt:40-44`). Do not move
  process ownership into the ViewModel/UI.
- **ARM64 only.** `abiFilters = arm64-v8a`; native launcher ships as
  `lib/arm64-v8a/libminehost_jvm_launcher.so`. No x86/32-bit path.
- **Protected components — do not rewrite casually:** native JVM launcher, runtime
  extraction/validation/normalization, CMake config, engine download, server launch commands.
  (Owner rule + corroborated by the launcher being gated in CI.)
- **No PRoot; Termux only as an artifact source.** Code has zero `proot` references;
  Termux debs are harvested into the app's private runtime (`JavaRuntimeInstaller`). Not a dev
  or runtime dependency.
- **Fail-closed everywhere important:** catalog parsing, downloader verification, runtime
  integrity, profile transactions. Do not add a permissive fallback.
- **Config is injected, not hardcoded:** secrets plugin → BuildConfig from `.env`
  (defaults `.env.example`). Real values live outside the repo.
- **Single `:app` module.** Keep it single-module unless the owner asks otherwise.

---

## ASSUMPTIONS / UNVERIFIED (do not treat as fact)

- **"Item N" plan items** (Item 1 world-adapter disable, Item 2 Bedrock versioning, Item 5
  runtime caching) refer to a numbered work list that lives outside the commit messages (likely
  in `.claude/` Beast Mode docs). The *plans/outcomes* I verified; the full *list* I did not
  locate in-tree. **Assumption:** they came from a Beast Mode task board.
- **Existing root docs are pointers, not truth.** `IMPLEMENTATION_STATUS.md`,
  `IMPLEMENTATION_SUMMARY.md`, `PATCH_REPORT.md`, `CI_FAILURE_DIAGNOSIS.md`,
  `MineHost_MASTER_PROJECT_CONTEXT.md` (54 KB) were **not** used as evidence — some describe a
  historical state (e.g. a `PackageMineHostLauncherTask` that no longer exists; a
  gradle-wrapper validation failure already fixed). Verify any doc claim against code.
- **AGP 9.1.1 / Gradle 9.3.1 resolvability** is *assumed* fine (internally consistent for
  2026-12-16, and maintainer CI implies success) but was **not** reproduced here.
- **`main.cpp` exact `-version` behavior / `JLI_Launch` on device** — inspected statically; not
  executed. The `buildJavaCommand` display string uses a `--runtime-home/--java-major` format
  that `main.cpp` does **not** parse (it reads only env + argv) — this is a diagnostic-only
  mismatch, harmless, but worth noting before anyone wires a CLI path.
- **`kotlin.android` plugin** is not listed yet the project builds (per `93ba3cb`). I could not
  confirm the exact mechanism without running Gradle. **Assumption:** the current toolchain
  (AGP 9 / Kotlin 2.2.10 / compose plugin) provides it implicitly. Confirm in R4.

---

## Knowledge-graph precondition (from the `/graphify` instruction) — STATUS: STALE + INCOMPLETE

The existing graph in `graphify-out/` was built from an **older commit (`955bc2ee`)** and, more
importantly, is **structurally incomplete for code investigation**: analysis of `graph.json`
(683 nodes) shows **100% of source-file nodes are `.md` documents — there are ZERO `.kt` and
ZERO `.cpp` nodes.** Its "God Nodes" are document headings, not code hubs.

**Conclusion:** the existing Graphify graph **cannot answer code-level questions** (module
relationships, execution paths, code connections) — it only models the prose docs. It is both
out of date **and** wrong-shaped for this purpose. I therefore did **not** rely on it and
investigated the source directly (as the instruction required: "verify every important finding
against the actual source code"). If a code-aware graph is wanted, it must be **rebuilt to
include source files** — that is a separate, opt-in step, not something to do silently.