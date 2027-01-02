@file:OptIn(ExperimentalLayoutApi::class)

package app.rucksage.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.rucksage.RucksageApp
import app.rucksage.core.tr

enum class Tab(private val en: String, val icon: ImageVector) {
    HOME("Home", Icons.Filled.Home),
    WIKI("Library", Icons.Filled.Search),
    MAP("Map", Icons.Filled.Place),
    NATURE("Nature", LeafIcon),
    AI("AI", Icons.Filled.Face),
    ;

    val label: String get() = tr(en)
}

/** Whether the tab that contains a view is visible right now (e.g. for the back button). */
val LocalTabActive = compositionLocalOf { true }

@Composable
fun RucksageRoot() {
    val app = RucksageApp.instance
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var consented by remember { androidx.compose.runtime.mutableStateOf(Consent.accepted(ctx)) }
    if (!consented) {
        // On the first start: read the notice and agree
        ConsentScreen {
            Consent.accept(ctx)
            consented = true
        }
        return
    }
    var setup by remember { androidx.compose.runtime.mutableStateOf(!Setup.done(ctx)) }
    if (setup) {
        // already set up (update): do not ask
        if (app.nature.wanted.value != null || app.nature.installed.value) {
            Setup.finish(ctx)
            setup = false
        } else {
            SetupScreen {
                Setup.finish(ctx)
                setup = false
            }
            return
        }
    }
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tab = Tab.entries[tabIndex]
    val pendingArticle by app.pendingArticle.collectAsState()
    val openTab by app.openTab.collectAsState()

    // Visited tabs are kept so that the map and Wikipedia do not reload every time
    val visited = remember { mutableStateListOf(tab) }
    if (tab !in visited) visited += tab

    // A tap on a source in the AI chat opens the article in the «Library» tab
    LaunchedEffect(pendingArticle) {
        if (pendingArticle != null) tabIndex = Tab.WIKI.ordinal
    }
    val showFind by app.showFind.collectAsState()
    LaunchedEffect(showFind) {
        if (showFind != null) tabIndex = Tab.MAP.ordinal
    }
    LaunchedEffect(openTab) {
        openTab?.let { name ->
            Tab.entries.firstOrNull { it.name == name }?.let { tabIndex = it.ordinal }
            app.openTab.value = null
        }
    }

    // Hide the bar at the bottom while the keyboard is open, for more space
    val keyboard = WindowInsets.isImeVisible

    Scaffold(
        bottomBar = {
            if (!keyboard) {
                NavigationBar {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = t == tab,
                            onClick = { tabIndex = t.ordinal },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = { Text(t.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        // consumeWindowInsets: the bottom edge is already accounted for, so the keyboard
        // only pushes the content up by the rest (no double gap)
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            for (t in Tab.entries) {
                if (t !in visited) continue
                val active = t == tab
                Box(if (active) Modifier.fillMaxSize() else Modifier.size(0.dp).alpha(0f)) {
                    CompositionLocalProvider(LocalTabActive provides active) {
                        when (t) {
                            Tab.HOME -> HomeScreen(onOpen = { tabIndex = it.ordinal })
                            Tab.WIKI -> WikiScreen()
                            Tab.MAP -> MapScreen()
                            Tab.NATURE -> NatureScreen()
                            Tab.AI -> AiScreen()
                        }
                    }
                }
            }
        }
    }
}
