commit 7906de656d31bed96b827c9b6b34474855e1d335
Author: Claude Code <noreply@anthropic.com>
Date:   Mon Dec 21 03:50:40 2026 +0530

    Fix CI-blocking Compose API mismatches and version catalog fixes
    
    - Fix NetworkDiscoveryScreen Chip API (AssistChip->Chip, onSelectedChange, ChipDefaults)
    - Fix EngineCatalogScreen BorderStroke/Arrangement/FilterChip APIs
    - Fix ServerConsoleScreen FilterChip onSelectedChange
    - Fix AccountScreen rememberScrollState and attribution syntax
    - Fix GoogleAuthManager generateRandomBase64Url function
    - Fix EngineCatalogScreen Arrangement import
    - Fix gradle/libs.versions.toml version catalog syntax

diff --git a/app/src/main/java/com/example/ui/screens/servers/ServerConsoleScreen.kt b/app/src/main/java/com/example/ui/screens/servers/ServerConsoleScreen.kt
index a23de40..44aa165 100644
--- a/app/src/main/java/com/example/ui/screens/servers/ServerConsoleScreen.kt
+++ b/app/src/main/java/com/example/ui/screens/servers/ServerConsoleScreen.kt
@@ -15,6 +15,7 @@ import androidx.compose.foundation.layout.size
 import androidx.compose.foundation.horizontalScroll
 import androidx.compose.foundation.rememberScrollState
 import androidx.compose.material3.FilterChipDefaults
+import androidx.compose.material3.FilterChip
 import androidx.compose.foundation.lazy.LazyColumn
 import androidx.compose.foundation.lazy.items
 import androidx.compose.foundation.lazy.rememberLazyListState
@@ -294,7 +295,7 @@ fun ServerConsoleScreen(viewModel: MainViewModel, serverId: String) {
                     listOf("list", "say ", "help", "save-all").forEach { quickCommand ->
                         FilterChip(
                             selected = command.startsWith("/$quickCommand"),
-                            onSelected = command.startsWith("/$quickCommand"),
+                            onSelectedChange = { command.startsWith("/$quickCommand") },
                             enabled = canSendCommands,
                             label = { Text("/$quickCommand") },
                             colors = FilterChipDefaults.filterChipColors(
