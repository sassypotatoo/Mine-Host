# Anvil UI 1:1 Parity Tracker

**Branch:** `anvil-port`
**Baseline commit:** `200bde1434b88a5fa4b0a943e608b6eb65a2935a`
**Primary evidence:** `anvil-decode/res/` (269 layouts, 746 drawables, values/values-night styles & colors, navigation graph, menus, fonts), `anvil-re-notes/inventory/ui-server-screens.md`, `anvil-re-notes/inventory/ui-onboarding-profile-widget.md`, `anvil-re-notes/05-ui-nav-settings-widget.md`, `anvil-re-notes/inventory/assets-and-licensing.md`, `anvil-analysis/jadx/`, `anvil-porting-plan/ANVIL-MC-TO-MINEHOST-DIRECT-PORTING-PLAN.md`.

## Status legend

| Code | Meaning |
|---|---|
| `DONE` | Implemented + wired + automated tests + CI verified + visual evidence |
| `IMPLEMENTED` | Anvil layout/component implemented and wired; visual parity still unverified |
| `PARTIAL` | Existing MineHost screen exists; Anvil recreation incomplete |
| `EXISTING` | MineHost screen exists with real wiring; pending Anvil recreation |
| `NOT_STARTED` | No equivalent / not yet implemented |
| `UNAVAILABLE` | Backend/provider intentionally unavailable; UI must represent honestly |
| Visual evidence | `UNVERIFIED` until real device/emulator screenshot comparison exists |
| Tests | `—` = no direct automated test; `JVM` = existing Robolectric/JUnit coverage |

## Recovered design tokens

| Token | Light | Dark | Evidence |
|---|---|---|---|
| background | `#F4F3EF` | `#141414` | `values/colors.xml`, `values-night/colors.xml` |
| card | `#FFFFFF` | `#1C1C1C` | same |
| cardElevated / cardTinted | `#F7F6F3` / `#F6F5F2` | `#262626` / `#262626` | same |
| border / button | `#E2E0DA` / `#F4F3EF` | `#2E2E2E` / `#1C1C1C` | same |
| primary / secondary text | `#131411` / `#5C5B57` | `#FFFFFF` / `#B3B3B3` | same |
| accent / highlight | `#43CC6D` / `#43CC6D` | `#43CC6D` / `#6BE590` | same |
| danger / warn | `#F87171` / `#D97706` | `#FF5252` / `#FB923C` | same + Theme.ArmMC |
| skeleton base / shimmer | `#E4E1DB` / `#F3F1EC` | `#2E2E2E` / `#3A3A3A` | Theme.ArmMC |
| setup accents | green `#4ADE80`, blue `#60A5FA`, orange `#FB923C`, purple `#A855F7`, red `#F87171` | same | `colors.xml` |
| Status | green `#27C93F`, online `#13EC13`, offline `#94A3B8`, red `#FF5F56`, yellow `#FFBD2E` | same | `colors.xml` |
| Fonts | Space Grotesk regular/bold; Noto Sans Bold | same | `res/font/`, `assets/licenses/ofl_*.txt` |
| Top toolbar | 80dp min height, start 25dp, end 20dp, title 20sp bold Space Grotesk | same | `app_bar_main.xml` |
| Primary button | 56dp, 16sp bold, colorBackground text on colorAccent, 28dp radius | same | `Widget.ArmMC.Button.Primary` |
| Google button | 56dp, card bg, 1dp border, 28dp radius | same | `Widget.ArmMC.Button.Google` |
| Card | 16dp radius, 0 elevation, 1dp border, card bg | same | `item_server_card.xml`, `fragment_servers.xml` |
| Floating bottom nav | card bg pill radius 24dp, margin 12dp, padding 10dp vertical / 4dp horizontal, center FAB 42dp accent radius 44dp | same | `bg_floating_nav_pill.xml`, `bg_center_nav_button.xml` |
| Bottom sheet | top corners 24dp, background colorBackground, elevation 0 | same | styles/values-night |
| Icon button | 43dp, card bg, 1dp border, 15dp radius | same | `bg_icon_button.xml` |
| Icon container green | 10dp radius, highlight bg, sizes 30/38/44dp | same | `bg_icon_container_green.xml` |

## Batch 1 implementation status

Batch 1 implements: Anvil fonts/licenses, semantic light/dark tokens (`AnvilTokens.kt`), Anvil typography (`Type.kt`), theme wrapper (`Theme.kt`), recovered navigation/action vector drawables under `res/drawable/anvil_*.xml`, reusable Anvil component library, and floating pill shell. Dashboard recreation follows in Batch 2. Visual parity is **UNVERIFIED** because this environment has no device/emulator screenshot comparison pipeline; CI verifies compilation/tests only.

## Batch 2 implementation status

Batch 2 recreates the Anvil dashboard (`fragment_servers.xml`), server card (`item_server_card.xml`), and server action sheet (`sheet_server_actions.xml`) using Batch 1 tokens/components plus recovered drawables (`anvil_ic_{add_circle,bench_cpu,bench_tps,memory,moon,open_in_new,person,share_nodes,trash}.xml`, `anvil_yt_thumb.jpg`). Commit `a4d7e5fe4a5ccf62bd08edaf743b5544bdb8965b`; GitHub Actions run `52020799780` concluded **success**. Dashboard keeps real `MainViewModel` server state/actions; unavailable metrics render `-`; tutorial URL and SERVER IP pill geometry are documented differences. Visual parity remains **UNVERIFIED** (CI compile/test only; no device screenshot pipeline).

**Batch 3 CI evidence:** commit `679d127e0964c66be3a8fd0ec7b8171600b2f54e`, GitHub Actions run `52025097485` = **success** (unit/regression tests, offline fixture tests, debug APK assembly, native launcher verification, upload all green).

## Batch 3 implementation status

Batch 3 recreates the Anvil setup-type chooser (`fragment_setup_type.xml`, `item_setup_type_phone_transfer.xml`) as `ui/servercreation/SetupTypeScreen.kt`, adds recovered icons (`anvil_ic_{gamemode,history,smartphone,timer}.xml`), routes `setup_type`, `server/create/full`, `server/create/gamemode`, and points Dashboard empty-state create plus the floating-nav Add button at setup type. Guided/Gamemode/Full/Backup/PhoneTransfer/Benchmark use existing real screens; Modpack shows an honest unavailable Toast because no modpack creation backend/flow exists. Visual parity remains **UNVERIFIED** (CI compile/test only; no device screenshot pipeline).

## Batch 4 implementation status

Batch 4 recreates the Anvil Quick Setup flow (`fragment_quick_setup.xml`, `page_quick_setup_edition.xml`, `item_software_choice.xml`/`item_version_choice.xml` styling, `view_offline_risk_callout.xml` copy) as `ui/servercreation/QuickSetupScreen.kt` + `ui/servercreation/QuickSetupPages.kt`, and the gamemode chooser (`fragment_gamemode_selection.xml`) as `GamemodeSelectionScreen`. Recovered icons added under `res/drawable/anvil_ic_*` (edition, software, gamemode, settings, seed, shield, moon, wifi, info, warning, check/edit/stack/network etc.). Routes `ServerCreation` and `ServerGamemodeCreation` now use Quick Setup; old `CreateServerWizardScreen` remains unwired (kept for reference/tests). Quick Setup persists new draft fields (`onlineMode`, `whitelistEnabled`, `whitelistEntries`, `pregenEnabled`, `pregenRadius`, `idleSleepMinutes`) through `ServerProfileRepository`/backend. Visual parity remains **UNVERIFIED** (CI compile/test only; no device screenshot pipeline).

**Batch 4 CI evidence:** implementation commit `40e5b948bf556e025aaf38b0962d73d7b5e377c5` (run `52029780853` = failure: `ServerProfileB5FieldsTest.b5FieldsDefaultWhenAbsent` expected null `pregenRadius`), fixed by commit `7abdc3c82723e1334a0f50c4fcee0567855ff961` (`ServerCreationDraft.pregenRadius: Int? = null`; Quick Setup passes its explicit 500 MB default), GitHub Actions run `52030471020` = **success** (unit/regression tests 842/842, offline fixture tests, debug APK assembly, native launcher verification, upload all green).

## Batch 5 implementation status

Batch 5 recreates the Anvil live console (`fragment_logs.xml`, `log_item.xml`, `item_command_chip.xml`, `item_filter_pill.xml`, `popup_console_history.xml`, `item_console_history.xml`) as `ui/console/AnvilConsole.kt` plus `server/logs/{ConsoleLogModel,ConsoleHistoryStore,LogShareUploader}.kt`, shared by `ServerConsoleScreen` (server-detail Console tab) and `ConsoleTabScreen` (bottom-nav Logs). Recovered behaviour: "— LIVE OUTPUT —" header with search/share actions, dashed divider, expandable find bar with match count and level pills (All/Info/Warnings/Errors/Debug with counts, `%.1fk` formatting, DEBUG hidden when empty unless selected), quick command chips (fill input only; `/stop` styled danger without confirm dialog), player/history suggestion chips, level-coloured log rows (INFO/WARN/ERROR/DEBUG icons + colors + tinted containers) with click-to-copy and accent search highlight, empty/filtered states with clear-filters, jump-to-latest pill, command history popup/clear (SharedPreferences `console_history`, JSON array, max 50), command input row with `/` prefix, history button and send-button alpha, honest "Server not running" Toast, and real mclo.gs upload (`POST https://api.mclo.gs/1/log`, recovered `{content,source,metadata[{key,value,label,visible}]}` schema, 15s timeouts, real failure messages, `dialog_share_logs` result dialog with copy-to-clipboard).

Recovered console/dialog components added in `ui/components/AnvilDialogs.kt`: `AnvilConfirmDialog`, `AnvilTextInputDialog`, `AnvilDeleteItemDialog`, `AnvilHoldDeleteDialog` (1.2s hold-to-fill danger pill) and `AnvilShareLogsDialog`. `ServerMoreScreen` now guards Delete Server with `AnvilHoldDeleteDialog` before calling its existing real delete callback. Backend-blocked/recovered-only dialogs (`dialog_server_busy` subscription/upgrade, `dialog_startup_failure` AI diagnosis/Discord, `dialog_process_killed` settings deep-link, `dialog_alpha_warning` unlock gating) remain unwired rather than faked.

**Documented differences:** MineHost stores raw engine output messages, so row timestamps are shown only when the line embeds a leading `HH:mm:ss` (never fabricated; blank otherwise). An optional MineHost clear/export action row opens an Anvil-styled "Clear and Export Logs" dialog preserving existing `UI_ONLY` / `UI_AND_FILE` / redacted ZIP export backend behaviour; `ConsoleTabScreen` exposes clear and embeds the shared console in an expandable 380dp panel. No visual comparison pipeline exists, so visual parity remains **UNVERIFIED**.

**Batch 5 CI evidence:** implementation commit `ac23c696ad26b1c0bd7c2720f5b2ed06512f109d` (run `52033174604` = failure: nested `LV1/*` opened an unclosed KDoc comment in `AnvilConsole.kt`; six copied drawables referenced Anvil-only resource names), fixed by commit `627028158525cb4b4933d6609d294d69edcac3c2` (run `52033580101` = failure: two wrong new test expectations, 856/858 passed), final fix commit `f1fb25a211471a1ba262a6f06b239b5955413198` — GitHub Actions run `52034161308` = **success** (unit/regression tests 858/858 including new `ConsoleLogModelTest`, `ConsoleHistoryStoreTest`, `LogShareUploaderTest`; offline fixture tests; debug APK assembly; native launcher verification; upload all green).

## Batch 6 implementation status

Batch 6 recreates the Anvil file manager, file preview, and file sheets/dialogs from `fragment_files.xml`, `item_file.xml`, `item_file_action_row.xml`, `item_file_quick_action.xml`, `item_filter_pill.xml`, `view_browse_filters.xml`, `fragment_file_preview.xml`, `sheet_file_actions.xml`, `sheet_file_list.xml`, `sheet_file_move.xml`, `dialog_file_conflict.xml`, `dialog_text_input.xml`, `dialog_delete_item.xml`, `dialog_confirm.xml`:

- `FileManagerScreen` (`ui/screens/files/`): Anvil top bar (root route), 48dp pill search with `Search files…`, select/add icon buttons, real folder breadcrumb, sort pills (Name/Newest/Largest persisted in prefs `files_browser` key `"sort"`), recursive search `All subfolders` pill, selection bar (Copy/Cut/Move to…/Zip/Export/Delete/Select all), status cards (running/sleeping, honest indeterminate job card, paste card, undo card), `FileRow` genre icons with recovered colors, overflow action sheet, details sheet with real recursive size/file-count measurement, add sheet (Upload files/Upload a folder/New folder/New text file), full-height move sheet with real subfolder navigation and same-parent/self/descendant guards, conflict dialog (Replace/Skip/Stop), server-jar delete warning, input/delete/clear dialogs, real import/export/share/extract/compress/delete/clipboard/undo/preview routing, and honest failures.
- `FilePreviewScreen`: Anvil chrome with loading/error/empty/success states, syntax-coloured text/log preview, find/search with match navigation, gzip-log tail support, edit + real save, share, discard-changes dialog, image/binary handling, and truncated-preview editing refusal.
- Recovered `file` `FilePresentation`/`FileTextSearch` helpers with JVM tests (`FilePresentationTest`, `FileTextSearchTest`, extended `FilePreviewTest`); `LocalServerDataService` adds bounded `.log.gz` tail preview (512KB text limit); `MainViewModel` adds real `listSubfolders`, `measureServerFile`, `extractZipToNewFolder`, `savePreviewText`; 16 recovered `anvil_ic_*` drawables added.

**Documented differences / backend limits:** PC/phone transfer and `Restore as world` remain unwired (no recursive copy backend / protected `WorldManagerV2` worlds layout); per-file job progress/cancel and `Open with…` direct intent absent (honest indeterminate job card, no cancel); conflict Merge/Keep-both/apply-all unsupported by backend (Skip/Replace/Stop only; backend applies policy to whole batch); `.gz` non-log extract and JSON pretty-print absent; move list rows show names only (`listSubfolders` returns no metadata); selection bar has no Share action because recovered UI has none (legacy multi-share omitted); `TextOverflow.MiddleEllipsis` unavailable in current Compose BOM (uses `Ellipsis`); `extractZipToNewFolder` reuses an existing folder where Anvil dedupes; root Files adds `AnvilTopBar` (recovered `fragment_files` has no top bar, shell supplies it); `fragment_file` item shows MineHost names/relative metadata. Visual parity remains **UNVERIFIED** (CI compile/test only; no device screenshot pipeline).

**Batch 6 CI evidence:** implementation commit `081622b91005692674c03a49ab0ba97019085592` (run `52047449524` = failure: single test `FilePresentationTest.countsPrefixAndSubtitleUseRecoveredSeparator` expected `sub/` but recursive search prefix from root is `sub/deep/`), fixed by test commit `e25b358332a536634028abce23775453573de233`, GitHub Actions run `52048069260` = **success** (unit/regression tests all passing, offline fixture tests, debug APK assembly, native launcher verification, upload all green).

## Screen matrix — launch, onboarding, account, profile

| Anvil screen/component | Evidence | MineHost screen/component | Status | Interaction wiring | Backend dependency | Tests | CI / commit | Visual evidence | Remaining differences |
|---|---|---|---|---|---|---|---|---|---|
| `splash_screen_view.xml` + Splash | layout | Native launch theme / MainActivity | NOT_STARTED | launch only | none | — | pending | UNVERIFIED | Anvil splash view not recreated |
| `fragment_onboarding.xml` | layout, inventory §1 | none (tutorial replay routes to creation) | NOT_STARTED | — | local preference | — | pending | UNVERIFIED | Anvil onboarding pages, premium page, pager indicators missing |
| `fragment_login.xml` | layout, inventory §2 | `ui/screens/profile/AccountScreen` (partial) | PARTIAL | existing auth manager | external account/OAuth | JVM (existing account tests) | pending | UNVERIFIED | Anvil visual hierarchy, login button styles not recreated |
| `fragment_sign_up.xml` | layout, inventory §3 | Account/SignUp flow partial | PARTIAL | auth manager UI | external account | — | pending | UNVERIFIED | Anvil signup fields/layout missing |
| `fragment_link_account.xml` | layout, inventory §4 | none | NOT_STARTED | — | account linking backend | — | pending | UNVERIFIED | Missing |
| `fragment_profile.xml` | layout, inventory §5 | `ui/screens/profile/ProfileScreen` | EXISTING | navigate settings/account/notifications/FAQ | account/local prefs | — | pending | UNVERIFIED | Anvil profile card, rows, manage-subscription styling pending |
| `fragment_subscription.xml` | layout, inventory §6 | none (Billing route dead) | NOT_STARTED | — | entitlement/billing external | — | pending | UNVERIFIED | Anvil subscription/entitlement UI not recreated; do not fake state |
| `fragment_change_subdomain.xml` | layout, inventory §7 | none | NOT_STARTED | — | remote subdomain service | — | pending | UNVERIFIED | Missing |
| `fragment_claim_address.xml` + `dialog_claim_*` | layouts, inventory §8 | none | NOT_STARTED | — | remote address claim | — | pending | UNVERIFIED | Missing; dialogs confirm/success/address lookup |
| `fragment_faq.xml` + `item_faq.xml` | layouts, inventory §9 | `FaqLicensesScreen` | PARTIAL | static content | local assets | — | pending | UNVERIFIED | Anvil FAQ accordion styling/pills pending |
| `fragment_licenses.xml` + `item_license.xml` | layouts, inventory §10 | `FaqLicensesScreen` | PARTIAL | static license content | local assets | — | pending | UNVERIFIED | Anvil license list rows pending |
| `dialog_theme_selector.xml` | layout | theme now follows system; no selector | NOT_STARTED | — | local preference | — | pending | UNVERIFIED | Theme selector dialog missing |
| `dialog_language_selector.xml` | layout | none | NOT_STARTED | — | local preference | — | pending | UNVERIFIED | Missing |
| `screen_app_update_required.xml`, `sheet_app_update.xml`, `view_app_update_progress.xml` | layouts | none | NOT_STARTED | — | update distribution | — | pending | UNVERIFIED | Missing/out of current backend scope |
| `offline_ads_dialog.xml`, `dialog_anonymous_logout.xml`, `dialog_referral.xml`, `dialog_referral`/`view_referral_code_entry` | layouts | referral deep link handled; no UI | PARTIAL | deep link capture exists | referral backend | JVM existing | pending | UNVERIFIED | Anvil referral dialog/entry UI missing |

## Screen matrix — shell, dashboard, server creation

| Anvil screen/component | Evidence | MineHost screen/component | Status | Interaction wiring | Backend dependency | Tests | CI / commit | Visual evidence | Remaining differences |
|---|---|---|---|---|---|---|---|---|---|
| `activity_main.xml`, `app_bar_main.xml`, `content_main.xml` | layouts, nav XML | `MainActivity`, `MineHostNavHost` | IMPLEMENTED (Batch 1) | NavHost routes preserved | local | JVM existing | Batch 1 | UNVERIFIED | Floating pill bar implemented; status bar edge-to-edge appearance still needs device verification |
| `menu/bottom_nav_menu.xml` + floating pill | menu, drawables | `AnvilFloatingBottomBar` | IMPLEMENTED (Batch 1) | Servers→Dashboard, Logs→Console, Add→Creation, Files→Files, Profile→Profile | local | — | Batch 1 | UNVERIFIED | Marketplace/AI root tabs no longer in bottom bar; routes remain reachable from existing entry points (audit pending) |
| `fragment_servers.xml` + `item_server_card.xml` + `sheet_server_actions.xml` | layouts/styles/strings/drawables, inventory §1 | `DashboardScreen`, `DashboardServerCard` | IMPLEMENTED (Batch 2) | Real start/stop/wake/delete/open/files/settings/map/select wired via MainViewModel; IP copy/share live only while ONLINE; More sheet runs map/delete (delete disabled while blocking/busy) | server engine/runtime for live status/stats/address; tutorial external URL unresolved; share depends on installed apps | JVM existing | `a4d7e5f` / CI `52020799780` success | UNVERIFIED | Top bar, empty hero/create/tutorial/batch banner, 16dp card, status dot, icon+name+engine, compat chips, orange SERVER IP pill, 3-col live stats, sleep hint/wake, blocking reason, 43dp action row + icon buttons, More bottom sheet recreated. Tutorial card click shows honest unavailable Toast because YouTube URL was not recovered; unavailable metrics render `-`; legacy `CreateServerCard.kt` removed (unused). Device screenshot comparison unavailable. |
| `fragment_setup_type.xml` + `item_setup_type_phone_transfer.xml` | layout/strings/drawables | `SetupTypeScreen` | IMPLEMENTED (Batch 3 + Batch 4 routing) | Guided→QuickSetup; Gamemode→GamemodeSelectionScreen→QuickSetup(gamemode); Full setup→new profile form; Restore backup→BackupManager; From another phone→PhoneTransfer; Benchmark→Benchmark; Modpack shows honest unavailable Toast (no modpack backend/flow) | local + engine catalog + backup/transfer/benchmark routes; Modpack/Modrinth modpack flow absent | JVM existing | 52025097485 @ 679d127 = success; 52030471020 @ 7abdc3c = success (Batch 4) | UNVERIFIED | Top bar `Create Server`, 1dp divider, 26sp title, guided accent-bordered card with 44dp green icon/Recommended pill/chevron, template card rows (Modpacks/Gamemode), More options card rows (Full setup/Restore backup/Phone transfer/Benchmark), 68dp inset dividers recreated. Guided/Gamemode now land on the recovered Quick Setup flow. Modal transitions/toolbar integration and modpack template flow remain different/unavailable. |
| `fragment_create_server.xml` | layout | `CreateServerWizardScreen` (unwired), `ServerCreationScreen` | EXISTING | real creation wired on full setup/edit | engine catalog/downloader | JVM existing | pending | UNVERIFIED | Anvil quick setup is the primary create flow (Batch 4); full-setup form and legacy wizard step pills/styles still pending |
| `fragment_quick_setup.xml` + `page_quick_setup_edition.xml` | layouts, strings, smali page order | `QuickSetupScreen`, `QuickSetupPages` | IMPLEMENTED (Batch 4) | 9 recovered pages in flipper order Name/Edition/Software/Version/RAM/Settings/Add-ons/Connect/Summary; step-group pills Basics/Software/Settings/Launch; back steps pages then exits; Next/Start server/Setup server footer button with arrow; edition cards map EVERYONE→Java+Geyser, JAVA→Java, BEDROCK→Bedrock; engine lists map real catalog with unsupported NeoForge/Forge/Purpur disabled; Paper version list loads live from Paper MC API with loading/error/empty/retry; non-Paper versions from engine catalog; RAM slider 0.5–12GB (512MB steps), presets, device RAM warning, available-memory note, performanceMode; Settings world gamemode/difficulty/flat-type selectors, validated custom seed, online-mode switch + offline risk callout + whitelist add/remove, skins option only when offline+supported, idle sleep timeout; Add-ons Geyser/map/pregen toggles with honest unsupported states, pregen radius 250–1500 and real `ChunkyPregenSupport.totalChunks` count; Connect local selected, regional tunnels disabled/honest Toast; Summary taps navigate back to rows; Java final EULA switch + minecraft.net/eula link; create calls real `CreateServerWizardViewModel.createServer(mainViewModel)`; manual engine JAR SHA-256 flow only when catalog requires manual verification. | real engine catalog + Paper API + Downloader + MainViewModel creation/backend; Geyser/Floodgate/squaremap/SkinsRestorer installs on first start; BentoBox/gamemode addon JARs must be placed manually (no auto-download); regional tunnels unavailable; performance mods auto-install absent | JVM existing | 52030471020 @ 7abdc3c = success | UNVERIFIED | Optimized Fabric is honest config tuning only (no performance mods); gamemode shows honest BentoBox manual-JAR disclosure; Modpack Quick Setup page excluded (no backend/route); gamemode/levelType conflated so Flat forces Survival; pregen shows chunk count instead of fabricated time/space estimate; tutorial tour not ported into Quick Setup (profile replay now opens Quick Setup); step-pill active/done styling approximated with AnvilChip; footer fade/confetti not recreated; visual comparison unavailable. |
| `dialog_setup_permissions.xml`, `dialog_setup_problem.xml`, `dialog_mc_version_picker.xml`, `dialog_custom_jar_info.xml`, `dialog_change_jar_warning.xml`, `dialog_server_jar_update.xml` | layouts | wizard/version partial | PARTIAL | existing version/engine flows | storage/network | — | pending | UNVERIFIED | Anvil dialogs pending |
| `fragment_gamemode_selection.xml` | layout, inventory §7 | `GamemodeSelectionScreen` | IMPLEMENTED (Batch 4) | SkyBlock `bskyblock`, OneBlock `aoneblock`, AcidIsland `acidisland`, CaveBlock `caveblock` rows open Quick Setup in gamemode mode with Paper preselected and `draft.gamemodeType` set; back returns to Setup type | local + BentoBox setup only if addon JAR placed manually after start | — | 52030471020 @ 7abdc3c = success (compile/wiring; no direct unit test) | UNVERIFIED | Honest BentoBox/addon manual-install disclosure replaces Anvil auto-download claim; custom gamemode icons reused from recovered vector assets; visual comparison unavailable. |
| `item_server_template.xml`, `item_software_choice.xml`, `item_version_choice.xml`, `item_installed_addon.xml` | layouts | wizard/version/plugin screens | PARTIAL | existing flows | engine catalog | — | pending | UNVERIFIED | Item styling pending |

## Screen matrix — server detail, console, management

| Anvil screen/component | Evidence | MineHost screen/component | Status | Interaction wiring | Backend dependency | Tests | CI / commit | Visual evidence | Remaining differences |
|---|---|---|---|---|---|---|---|---|---|
| `fragment_server_detail` (Anvil server shell/detail) | inventory §1 | `ServerDetailScreen`, `ServerDetailHeader` | EXISTING | real actions wired | runtime | JVM existing | pending | UNVERIFIED | Anvil top bar/cards/tabs pending |
| `fragment_logs.xml` + `log_item.xml` + `item_console_history.xml` + `popup_console_history.xml` + `item_command_chip.xml` + `item_filter_pill.xml` | layouts, smali | `AnvilConsole`, `ServerConsoleScreen`, `ConsoleTabScreen` | IMPLEMENTED (Batch 5) | live logs/player suggestions from real state; command send via `MainViewModel.sendCommand` with honest Server-not-running Toast; chips fill input only; click-to-copy; search + level pills + counts; history popup/clear persisted; jump-to-latest; real mclo.gs share upload + copy dialog; MineHost clear/export extension preserves existing log backend | server process + mclo.gs network; timestamps only when embedded in engine line | JVM new `ConsoleLogModelTest`, `ConsoleHistoryStoreTest`, `LogShareUploaderTest` | 52034161308 @ f1fb25a = success | UNVERIFIED | Timestamp blank for raw lines without embedded time; clear/export row is a documented MineHost extension; visual comparison unavailable |
| `dialog_confirm.xml`, `dialog_text_input.xml`, `dialog_delete_item.xml`, `dialog_delete_server.xml`, `dialog_share_logs.xml` | layouts, strings, drawables | `AnvilDialogs.kt` (`AnvilConfirmDialog`, `AnvilTextInputDialog`, `AnvilDeleteItemDialog`, `AnvilHoldDeleteDialog`, `AnvilShareLogsDialog`) | IMPLEMENTED (Batch 5) | share dialog wired to real mclo.gs result; delete-server hold dialog wired in `ServerMoreScreen`; confirm/text-input/delete-item reusable (wired as later screens adopt them) | local state + mclo.gs network | covered via `LogShareUploaderTest` for share parsing; no visual test | 52034161308 @ f1fb25a = success | UNVERIFIED | Reusable dialog primitives; existing legacy MineHost ConfirmationDialog surfaces elsewhere remain until their screens are recreated |
| `dialog_server_busy.xml`, `dialog_startup_failure.xml`, `dialog_process_killed.xml`, `dialog_alpha_warning.xml` | layouts, strings | none (not faked) | UNAVAILABLE / NOT_STARTED | — | subscription/premium upgrade, AI diagnosis + Discord backend, device-runtime settings deep-link, alpha build gating | — | pending | UNVERIFIED | Recovered styling/strings documented in `anvil-re-notes`; not wired because required backends/runtime context are absent rather than showing fake results |

## Screen matrix — files, worlds, backups, transfer

| Anvil screen/component | Evidence | MineHost screen/component | Status | Interaction wiring | Backend dependency | Tests | CI / commit | Visual evidence | Remaining differences |
|---|---|---|---|---|---|---|---|---|---|
| `fragment_files.xml`, `item_file.xml`, `item_file_action_row.xml`, `item_file_quick_action.xml`, `item_filter_pill.xml`, `view_browse_filters.xml` | layouts | `FileManagerScreen`, `FileManagerComponents`, `FilePresentation` | IMPLEMENTED (Batch 6) | real browsing, search, sort persistence, selection, import/export/share/extract/zip/delete/clear, clipboard paste, undo, add/move/details/action sheets, real backend calls with honest failures | local server storage; PC transfer/Restore-as-world backend absent | JVM new `FilePresentationTest`, `FileTextSearchTest` | 52048069260 @ e25b358 = success | UNVERIFIED | Merge/Keep-both conflict policies, per-file progress/cancel, direct Open with, metadata in move rows, JSON pretty-print, `.gz` non-log extract, selection Share differ/unavailable; root AnvilTopBar added; visual comparison unavailable |
| `fragment_file_preview.xml` | layout | `FilePreviewScreen` | IMPLEMENTED (Batch 6) | real preview incl. gzip-log tail, search, copy, edit+save, share, image/binary/truncated states | local storage | JVM extended `FilePreviewTest` (gzip tail, limits) | 52048069260 @ e25b358 = success | UNVERIFIED | `MiddleEllipsis` unavailable; visual comparison unavailable |
| `sheet_file_actions.xml`, `sheet_file_list.xml`, `sheet_file_move.xml`, `dialog_file_conflict.xml`, `dialog_image_crop.xml` | layouts | `FileManagerComponents` sheets/dialogs, `AnvilDialogs` | IMPLEMENTED (Batch 6) | action/add/move/details/conflict/input/delete/clear wired to real file operations | local storage | covered via presentation tests; no visual test | 52048069260 @ e25b358 = success | UNVERIFIED | `sheet_file_list`/crop not reached by current flows; conflict Merge/Keep-both omitted; move dropdown hidden on root; full-height move sheet non-scrolling per recovered layout; visual comparison unavailable |
| `fragment_backups.xml`, `card_backup_group.xml`, `item_backup_row.xml`, `item_backup_name_input.xml`, `item_backup_first_checkbox.xml`, `sheet_backup_actions.xml`, `sheet_backup_targets.xml`, `dialog_world_backup.xml`, `dialog_world_import.xml`, `dialog_drive_backup.xml`, `sheet_storage.xml` | layouts | `BackupManagerScreen` | EXISTING | real backup/restore | local storage/optional remote | JVM existing | pending | UNVERIFIED | Anvil backup cards/sheets pending |
| `fragment_phone_transfer.xml`, `sheet_pc_transfer.xml`, `item_transfer_stat.xml`, `sheet_connection_help.xml`, `page_conn_help_*`, `item_connection_help_choice.xml`, `view_conn_help_*`, `view_connection_help_finding.xml` | layouts | `PhoneTransferScreen` partial | PARTIAL | existing transfer partial | local network/remote | — | pending | UNVERIFIED | Anvil transfer/connection help UI pending |

## Screen matrix — worlds, map, plugins, versions, marketplace

| Anvil screen/component | Evidence | MineHost screen/component | Status | Interaction wiring | Backend dependency | Tests | CI / commit | Visual evidence | Remaining differences |
|---|---|---|---|---|---|---|---|---|---|
| `fragment_map_viewer.xml`, `view_pregen_map.xml` | layouts, inventory §8 | `WorldManagerScreen`, `ServerMapViewerScreen` | EXISTING | real world/map viewer | world files | — | pending | UNVERIFIED | Anvil map chrome/pregen map pending |
| `fragment_mods` / installed addons, `item_installed_addon.xml`, `item_modrinth_mod.xml`, `item_modpack_choice.xml`, `item_mod_dependency.xml`, `item_cancel_reason.xml`, `theme_selector` | layouts | `PluginManagerScreen`, `MarketplaceScreen`, `VersionManagerScreen` | EXISTING | real marketplace/plugin/version flows | Modrinth/network | JVM existing | pending | UNVERIFIED | Anvil plugin/mod cards/chips pending |
| `sheet_addon_actions.xml`, `dialog_mod_dependencies.xml`, `sheet_version_picker.xml` | layouts | plugin/version partial | PARTIAL | real actions | network/catalog | — | pending | UNVERIFIED | Sheets pending |
| `view_dashboard_preview.xml`, `view_invite_card.xml`, `sheet_web_dashboard.xml`, `item_web_dashboard_feature.xml` | layouts | none / partial | NOT_STARTED | — | web dashboard service | — | pending | UNVERIFIED | Missing; backend dependency must remain honestly unavailable |

## Screen matrix — whitelist, players, scheduled tasks, motd, network, performance, benchmark

| Anvil screen/component | Evidence | MineHost screen/component | Status | Interaction wiring | Backend dependency | Tests | CI / commit | Visual evidence | Remaining differences |
|---|---|---|---|---|---|---|---|---|---|
| `item_whitelist_player.xml`, `item_player_row.xml`, `item_player_stat.xml`, `dialog_players.xml`, `dialog_player_actions.xml`, `dialog_player_picker.xml`, `dialog_whitelist_player_lookup.xml` | layouts, inventory §§3-4 | console/player surfaces partial | PARTIAL | existing player flows | server process/whitelist | — | pending | UNVERIFIED | Anvil dialogs/items pending |
| `item_scheduled_task.xml`, `sheet_scheduled_task.xml` | layouts, inventory §4 | none | NOT_STARTED | — | scheduler backend | — | pending | UNVERIFIED | Missing |
| `dialog_motd_builder.xml`, `view_motd_editor.xml` | layouts | server edit partial | PARTIAL | existing settings | local config | — | pending | UNVERIFIED | Anvil MOTD builder pending |
| `dialog_tunnel_region.xml`, `dialog_tunnel_extend.xml`, `dialog_tunnel_disconnect_help.xml`, `dialog_tunnel_reward.xml`, `sheet_manage_subscription.xml` | layouts | `ServerNetworkAccessScreen` partial | PARTIAL | existing network UI | tunnel/subscription service | — | pending | UNVERIFIED | Anvil tunnel sheets pending |
| `sheet_performance.xml`, `item_performance_stat.xml`, `item_performance_tile.xml` | layouts | `PerformanceMonitorScreen` | EXISTING | real metrics | runtime | JVM existing | pending | UNVERIFIED | Anvil performance sheet/tiles pending |
| `fragment_benchmark_intro.xml`, `fragment_benchmark_progress.xml`, `fragment_benchmark_result.xml`, `item_benchmark_step.xml`, `item_benchmark_metric.xml`, `item_benchmark_ladder.xml`, `item_benchmark_leaderboard.xml` | layouts, inventory §9-11 | `BenchmarkResultScreen` partial | PARTIAL | existing benchmark entry | runtime | — | pending | UNVERIFIED | Anvil benchmark flow pending |
| `fragment_server_settings` items: `item_server_settings_section.xml`, `item_startup_hint.xml`, `item_promo_count_box.xml`, `view_trial_timeline.xml`, `view_offline_risk_callout.xml`, `view_confirm_checkbox.xml` | layouts | `ServerCreationScreen` edit / settings partial | PARTIAL | existing settings | local config | — | pending | UNVERIFIED | Anvil settings sections pending |

## Dialogs, sheets, menus inventory (all recovered layouts)

**Dialogs:** `dialog_alpha_warning`, `dialog_anonymous_logout`, `dialog_change_jar_warning`, `dialog_claim_address_confirm`, `dialog_claim_confirm`, `dialog_claim_success`, `dialog_confirm`, `dialog_custom_jar_info`, `dialog_delete_item`, `dialog_delete_server`, `dialog_drive_backup`, `dialog_file_conflict`, `dialog_image_crop`, `dialog_language_selector`, `dialog_mc_version_picker`, `dialog_mod_dependencies`, `dialog_motd_builder`, `dialog_player_actions`, `dialog_player_picker`, `dialog_players`, `dialog_process_killed`, `dialog_pumpkin_info`, `dialog_referral`, `dialog_server_busy`, `dialog_server_jar_update`, `dialog_server_share`, `dialog_setup_permissions`, `dialog_setup_problem`, `dialog_share_logs`, `dialog_startup_failure`, `dialog_text_input`, `dialog_theme_selector`, `dialog_tunnel_disconnect_help`, `dialog_tunnel_extend`, `dialog_tunnel_region`, `dialog_tunnel_reward`, `dialog_whitelist_player_lookup`, `dialog_world_backup`, `dialog_world_import`, `fingerprint_dialog_layout`, `offline_ads_dialog`.

**Bottom sheets:** `sheet_addon_actions`, `sheet_app_update`, `sheet_backup_actions`, `sheet_backup_targets`, `sheet_black_friday`, `sheet_changelog`, `sheet_connection_help`, `sheet_feedback`, `sheet_file_actions`, `sheet_file_list`, `sheet_file_move`, `sheet_manage_subscription`, `sheet_pc_transfer`, `sheet_performance`, `sheet_scheduled_task`, `sheet_server_actions`, `sheet_storage`, `sheet_trusted_computers`, `sheet_version_picker`, `sheet_web_dashboard`.

**Sheets/dialogs status:** reusable `AnvilBottomSheet` and `AnvilDialog` components are in Batch 1; per-dialog content recreation proceeds with each screen batch. All currently `PARTIAL`/`NOT_STARTED`, visual `UNVERIFIED`. **Shared differences:** Material3 dialogs/sheets use recovered 24dp top-radius background and Anvil typography; exact per-dialog dimensions not yet individually measured.

## Custom views & reusable components inventory

| Anvil component | Evidence | MineHost component | Status | Notes / remaining differences |
|---|---|---|---|---|
| `AiCardBorderView` | inventory §components, existing | `ui/components/AiCardBorderView.kt` | EXISTING | Existing implementation retained |
| `BlockTrackView` | inventory §§16 | none | NOT_STARTED | Block tracker custom draw pending |
| `BoundedScrollView` | inventory §17 | existing `BoundedScrollView.kt` | EXISTING | Existing retained |
| `FadeTopRecyclerView` | inventory §18 | existing `FadeTopRecyclerView.kt` | EXISTING | Compose replacement pending |
| `GridBackdropView` | inventory §19 | existing `GridBackdropView.kt` + `AnvilBackdrop` | IMPLEMENTED | Tokenized version added |
| `HaloFrameLayout` | inventory §20 | existing `HaloFrameLayout.kt` | EXISTING | Existing retained |
| `HistoryChartView` | inventory §21 | `MiniLineChart` existing | EXISTING | Anvil draw parity pending |
| `SegmentedProgressView` | inventory §22 | existing `SegmentedProgressView.kt` | EXISTING | Existing retained |
| `WrapContentViewFlipper` | inventory §23 | none | NOT_STARTED | Pending |
| `TutorialOverlayView`, `SpotlightScrimView` | inventory §§11-12 | none | NOT_STARTED | Tutorial replay currently routes to creation; pending |
| `ServerWidgetProvider`, `ServerWidgetConfigureActivity`, `ServerTileService` | inventory §§13-15 | existing Android widget classes | EXISTING | Anvil widget visuals pending |
| `ConfettiView` | inventory | existing `ConfettiView.kt` | EXISTING | Existing retained |
| `CropImageView`, `CropGeometry` | recovered | existing | EXISTING | Existing retained |
| `AnvilCard` | `item_server_card`, `bg_card_stat_panel` | `AnvilComponents.kt` | IMPLEMENTED (Batch 1) | 16dp radius, 0 elevation, 1dp border |
| `AnvilPrimaryButton` / `AnvilSecondaryButton` / `AnvilGoogleButton` | `Widget.ArmMC.Button.*` | `AnvilComponents.kt` | IMPLEMENTED (Batch 1) | 56dp pill, Space Grotesk bold 16sp |
| `AnvilIconButton` | `bg_icon_button` | `AnvilComponents.kt` | IMPLEMENTED (Batch 1) | 43dp / 15dp radius / 1dp border |
| `AnvilIconContainer` | `bg_icon_container_green`, `bg_icon_tile_tintable` | `AnvilComponents.kt` | IMPLEMENTED (Batch 1) | 10dp radius, 30/38/44dp |
| `AnvilChip` / `AnvilSectionLabel` | `bg_chip_green`, `bg_wizard_step_pill` | `AnvilComponents.kt` | IMPLEMENTED (Batch 1) | Pill radius 50% / label 12sp tracking .06em |
| `AnvilCardRow` | `fragment_setup_type.xml` rows | `AnvilComponents.kt` | IMPLEMENTED (Batch 1) | 38dp icon, 15sp title, 12sp subtitle, 16dp chevron |
| `AnvilTopBar` | `app_bar_main.xml` | `AnvilComponents.kt` | IMPLEMENTED (Batch 1) | 80dp, start 25/end 20, 20sp title |
| `AnvilFloatingBottomBar` | `activity_main.xml` | `AnvilComponents.kt` | IMPLEMENTED (Batch 1) | 24dp pill, center 42dp FAB, no labels per XML visibility gone |
| `AnvilDialog` / `AnvilBottomSheet` | styles | `AnvilComponents.kt` | IMPLEMENTED (Batch 1) | Reusable wrappers; per-dialog content pending |
| `AnvilTextInput` | form screens | `AnvilComponents.kt` | IMPLEMENTED (Batch 1) | Anvil outline/focus tokens |
| `AnvilSwitch` | settings | `AnvilComponents.kt` | IMPLEMENTED (Batch 1) | Accent/on accent |
| `AnvilSkeleton` | `skeleton_*` | `AnvilComponents.kt` | IMPLEMENTED (Batch 1) | Recovered base/shimmer colors |
| `AnvilEmptyState` / `AnvilStatusDot` / `AnvilBannerCard` | `fragment_servers.xml` banners | `AnvilComponents.kt` | IMPLEMENTED (Batch 1) | Wired banners/state surfaces pending per screen |
| `AnvilBackdrop` | `bg_glow_blob`, `GridBackdropView` | `AnvilComponents.kt` | IMPLEMENTED (Batch 1) | Radial glow + grid |

## Complete recovered layout inventory

**Activities/shell:** `activity_main`, `activity_widget_configure`, `splash_screen_view`, `screen_app_update_required`, `fingerprint_dialog_layout`, `admob_empty_layout`.

**Fragments (all):** `fragment_backups`, `fragment_benchmark_intro`, `fragment_benchmark_progress`, `fragment_benchmark_result`, `fragment_change_subdomain`, `fragment_claim_address`, `fragment_create_server`, `fragment_faq`, `fragment_file_preview`, `fragment_files`, `fragment_gamemode_selection`, `fragment_licenses`, `fragment_link_account`, `fragment_login`, `fragment_logs`, `fragment_map_viewer`, `fragment_onboarding`, `fragment_phone_transfer`, `fragment_profile`, `fragment_quick_setup`, `fragment_servers`, `fragment_setup_type`, `fragment_sign_up`, `fragment_subscription`.

**Items:** `item_backup_first_checkbox`, `item_backup_name_input`, `item_backup_row`, `item_benchmark_ladder`, `item_benchmark_leaderboard`, `item_benchmark_metric`, `item_benchmark_step`, `item_cancel_reason`, `item_changelog_header`, `item_changelog_row`, `item_command_chip`, `item_connection_help_choice`, `item_console_history`, `item_faq_footer`, `item_faq`, `item_file_action_row`, `item_file_quick_action`, `item_file`, `item_filter_pill`, `item_installed_addon`, `item_license`, `item_mod_dependency`, `item_modpack_choice`, `item_modrinth_mod`, `item_onboarding_page1`, `item_onboarding_page2`, `item_onboarding_page3`, `item_onboarding_page_premium`, `item_performance_stat`, `item_performance_tile`, `item_player_row`, `item_player_stat`, `item_promo_count_box`, `item_scheduled_task`, `item_server_card`, `item_server_settings_section`, `item_server_template`, `item_setup_type_phone_transfer`, `item_software_choice`, `item_startup_hint`, `item_transfer_stat`, `item_trusted_computer`, `item_version_choice`, `item_web_dashboard_feature`, `item_whitelist_player`, `log_item`, `nav_header_main`.

**Views/widgets:** `view_app_update_progress`, `view_browse_filters`, `view_confirm_checkbox`, `view_connection_help_finding`, `view_conn_help_choice_card`, `view_conn_help_field`, `view_dashboard_preview`, `view_invite_card`, `view_motd_editor`, `view_offline_risk_callout`, `view_pregen_map`, `view_promo_countdown_hero`, `view_promo_coupon`, `view_referral_code_entry`, `view_server_icon_choices`, `view_trial_timeline`, `view_tutorial_ip_legend`, `view_tutorial_overlay`, `widget_server_medium`, `widget_server_small`, `page_conn_help_address`, `page_conn_help_discord`, `page_conn_help_question`, `page_conn_help_result`, `page_quick_setup_edition`, `card_backup_group`, `card_voice_chat`, `popup_console_history`, `spinner_item`, `spinner_dropdown_item`.

**Menus/navigation:** `menu/bottom_nav_menu.xml`, `menu/activity_main_drawer.xml`, `menu/main.xml`, `navigation/mobile_navigation.xml`.

## Known baseline discrepancies / dependencies

- Visual parity for every screen is `UNVERIFIED` until device/emulator screenshot comparison evidence exists; CI is compile/test evidence only.
- No local JDK/Gradle/adb in this workspace; all compilation/tests occur via GitHub Actions.
- Protected systems (native JVM launcher, CMake config, runtime extraction, downloader, `WorldManagerV2`, package identity, launch commands, `assets/arm-mrp.jar.enc`, `libarmor.so`) remain untouched.
- Backend-blocked/Deferred features keep UI unavailable rather than faking success: F08 Pumpkin (GPLv3/absent), F07/F63 arm-mrp/libarmor, F66 LiveKit, F03/F55/F96 deferred. Subscription/billing, tunnel, remote dashboard, account linking depend on external services; any UI created for them must state unavailability.
- Dead/orphan routes/docs to audit in later cleanup batch: `Billing`, `NetworkDiscovery`, duplicate mapviewer wrapper, legacy server route, orphan UI entry points; do not remove until usage audit is complete.
- Marketplace/AI global routes were previously bottom tabs and are no longer in the Anvil bottom bar; their entry points must be audited when implementing profile/server-management batches.
