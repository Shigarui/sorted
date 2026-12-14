package com.shigarui.sorted

import com.shigarui.sorted.ui.storageIcon
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dns
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.shigarui.sorted.data.StorageType
import com.shigarui.sorted.storage.ShizukuBridge
import com.shigarui.sorted.ui.ActivityScreen
import com.shigarui.sorted.ui.FilesScreen
import com.shigarui.sorted.ui.GradientBackground
import com.shigarui.sorted.ui.ManualScreen
import com.shigarui.sorted.ui.Pal
import com.shigarui.sorted.ui.PaneState
import com.shigarui.sorted.ui.RulesScreen
import com.shigarui.sorted.ui.SettingsScreen
import com.shigarui.sorted.ui.SortedTheme
import kotlinx.coroutines.launch

enum class MainTab(val label: String, val icon: ImageVector) {
    FILES("Files", Icons.Filled.Folder),
    RULES("Rules", Icons.Filled.AutoFixHigh),
    ACTIVITY("Activity", Icons.Filled.History),
    SETTINGS("Settings", Icons.Filled.Settings),
}

class MainActivity : ComponentActivity() {
    private val notificationPermission =
        registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // Without this on Android 13+, transfer/extract progress notifications are silently hidden.
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        AppLog.i("Start", "MainActivity created (fresh=${savedInstanceState == null})")
        if (savedInstanceState == null) {
            openStartFolders()
            handleLink(intent)
        }
        setContent {
            SortedTheme(frosted = App.prefs.frosted) {
                GradientBackground {
                    Root()
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLink(intent)
    }

    /**
     * Fresh start (Sorted was closed, not just in the background): each pane opens its chosen start folder
     * (Settings → Browsing). A start folder on a drive that isn't plugged in, or a removed connection, is skipped.
     */
    private fun openStartFolders() {
        for (pane in listOf(App.leftPane, App.rightPane)) {
            val (type, path) = App.prefs.startFolder(pane.id) ?: continue
            val available = when (type) {
                StorageType.LOCAL -> java.io.File(path).isDirectory
                StorageType.REMOTE -> App.connections.get(com.shigarui.sorted.storage.RemotePaths.split(path).first) != null
                StorageType.NAS_WEBDAV -> App.prefs.nasConfigured
                StorageType.SAF -> true
            }
            if (!available) {
                AppLog.i("Start", "Start folder for pane ${pane.id + 1} isn't available: $path")
                continue
            }
            if (pane.storage != type || pane.path != path || pane.inArchive) {
                AppLog.i("Start", "Pane ${pane.id + 1} opens its start folder $path")
                pane.navigate(type, path)
            }
        }
    }

    /** Hands a `sorted://` link (deep link, app shortcut) to the UI. */
    private fun handleLink(intent: android.content.Intent?) {
        // Explicit links from older shortcuts can still target MainActivity directly.
        if (LinkActivity.pending != null) return
        if (intent?.action != android.content.Intent.ACTION_VIEW) return
        val link = DeepLink.parse(intent.dataString)
        if (link == null) {
            AppLog.w("DeepLink", "Ignored link: ${intent.dataString}")
            return
        }
        AppLog.i("DeepLink", "Handling $link")
        com.shigarui.sorted.ui.UiRequests.handle(link)
    }

    override fun onResume() {
        super.onResume()
        LinkActivity.takePending()?.let { com.shigarui.sorted.ui.UiRequests.handle(it) }
        com.shigarui.sorted.storage.SafAndroidOverrides.reloadAndPrune()
        com.shigarui.sorted.storage.BuiltInAdbManager.refreshPermissionFlags()
        com.shigarui.sorted.storage.BuiltInAdbManager.probeOrAutoConnectAsync()
        ShizukuBridge.refreshStatus()
        com.shigarui.sorted.storage.StorageVolumes.refresh(this)
        App.nas.onAppForegrounded()
        com.shigarui.sorted.storage.TransferManager.syncKeepAlive(this)
    }

    @Composable
    private fun Root() {
        val scope = rememberCoroutineScope()
        val drawerState = rememberDrawerState(DrawerValue.Closed)
        var tabName by rememberSaveable { mutableStateOf(MainTab.FILES.name) }
        val tab = MainTab.entries.firstOrNull { it.name == tabName } ?: MainTab.FILES
        fun setTab(next: MainTab) { tabName = next.name }
        var showManual by rememberSaveable { mutableStateOf(false) }

        // App-scoped panes survive rotation, fold/unfold, and any Activity recreation
        val leftPane = App.leftPane
        val rightPane = App.rightPane
        var activePaneId by rememberSaveable { mutableIntStateOf(0) }

        val bookmarks by App.repo.bookmarksFlow.collectAsState(initial = emptyList())
        val connections by App.connections.connections.collectAsState()
        val volumes by com.shigarui.sorted.storage.StorageVolumes.volumes.collectAsState()
        val pendingFailures by App.repo.failedTransfersFlow.collectAsState(initial = emptyList())

        val activePane = if (activePaneId == 0) leftPane else rightPane

        // Deep links, app shortcuts and the Quick Settings tile
        val ui = com.shigarui.sorted.ui.UiRequests
        val ctx = androidx.compose.ui.platform.LocalContext.current
        LaunchedEffect(ui.tab) {
            ui.tab?.let { name -> MainTab.entries.firstOrNull { it.name == name }?.let { showManual = false; setTab(it) } }
            ui.tab = null
        }
        LaunchedEffect(ui.focusPane) {
            ui.focusPane?.let { activePaneId = it }
            ui.focusPane = null
        }
        LaunchedEffect(ui.message) {
            ui.message?.let { com.shigarui.sorted.ui.toast(ctx, it) }
            ui.message = null
        }
        if (ui.showTrash) com.shigarui.sorted.ui.TrashDialog(onDismiss = { ui.showTrash = false })

        // Keep ScreenContent in movableContentOf so switching NavigationBar <-> NavigationRail
        // on rotation or fold/unfold moves the live UI instead of destroying it.
        val movableBody = remember {
            movableContentOf<MainTab, Boolean, Int> { curTab, isTwoPane, curActivePaneId ->
                ScreenContent(
                    tab = curTab,
                    twoPane = isTwoPane,
                    leftPane = leftPane,
                    rightPane = rightPane,
                    activePaneId = curActivePaneId,
                    onActivePaneChange = { activePaneId = it },
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onOpenManual = { showManual = true },
                )
            }
        }

        BackHandler(enabled = drawerState.isOpen) {
            scope.launch { drawerState.close() }
        }
        BackHandler(enabled = !drawerState.isOpen && showManual) {
            showManual = false
        }
        BackHandler(enabled = !drawerState.isOpen && !showManual && tab == MainTab.FILES) {
            if (!activePane.navigateUp()) {
                finish()
            }
        }

        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = drawerState.isOpen || tab != MainTab.FILES || activePaneId == 0,
            drawerContent = {
                ModalDrawerSheet(
                    drawerContainerColor = Pal.Sheet,
                    modifier = Modifier.width(300.dp),
                ) {
                    Column(
                        Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(
                                WindowInsets.systemBars.union(WindowInsets.displayCutout)
                                    .only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)
                            )
                            .padding(14.dp),
                    ) {
                        Text("Sorted", style = MaterialTheme.typography.titleLarge, color = Pal.RustLight)
                        Text("Folder tree · NAS · Auto-sort rules", style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = Color.White.copy(alpha = 0.09f))
                        Spacer(Modifier.height(10.dp))

                        Text("Storage & Bookmarks (Pane ${activePaneId + 1})", style = MaterialTheme.typography.labelMedium, color = Pal.BlueLight)
                        Spacer(Modifier.height(6.dp))
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            // Phone storage, then any USB drive / SD card plugged in right now
                            item {
                                DrawerRow(
                                    icon = Icons.Filled.Smartphone,
                                    label = "Phone storage",
                                    tint = Pal.Gold,
                                    onClick = {
                                        scope.launch { drawerState.close() }
                                        setTab(MainTab.FILES)
                                        activePane.navigate(StorageType.LOCAL, com.shigarui.sorted.storage.LocalStorage.defaultRoot())
                                    },
                                )
                            }
                            items(volumes, key = { "vol_" + it.path }) { v ->
                                DrawerRow(
                                    icon = if (v.isUsb) Icons.Filled.Usb else Icons.Filled.SdCard,
                                    label = v.label + if (v.readOnly) " (read-only)" else "",
                                    tint = Pal.Gold,
                                    onClick = {
                                        scope.launch { drawerState.close() }
                                        setTab(MainTab.FILES)
                                        activePane.navigate(StorageType.LOCAL, v.path)
                                    },
                                )
                            }
                            // NAS WebDAV root entry
                            item {
                                DrawerRow(
                                    icon = Icons.Filled.Cloud,
                                    label = if (App.prefs.nasConfigured) "NAS (WebDAV /)" else "Configure NAS in Settings",
                                    tint = Pal.BlueLight,
                                    onClick = {
                                        scope.launch { drawerState.close() }
                                        if (App.prefs.nasConfigured) {
                                            setTab(MainTab.FILES)
                                            activePane.navigate(StorageType.NAS_WEBDAV, "/")
                                        } else {
                                            setTab(MainTab.SETTINGS)
                                        }
                                    },
                                )
                            }
                            // Saved SFTP / FTP / WebDAV connections
                            items(connections, key = { "conn_" + it.id }) { c ->
                                DrawerRow(
                                    icon = Icons.Filled.Dns,
                                    label = "${c.name} (${c.protocol.label})",
                                    tint = Pal.Mint,
                                    onClick = {
                                        scope.launch { drawerState.close() }
                                        setTab(MainTab.FILES)
                                        activePane.navigate(StorageType.REMOTE, "/${c.id}")
                                    },
                                )
                            }
                            item {
                                DrawerRow(
                                    icon = Icons.Filled.Add,
                                    label = if (connections.isEmpty()) "Add SFTP / FTP / WebDAV…" else "Manage connections",
                                    tint = Pal.Silver,
                                    onClick = {
                                        scope.launch { drawerState.close() }
                                        setTab(MainTab.SETTINGS)
                                    },
                                )
                            }
                            items(bookmarks, key = { it.id }) { bm ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            scope.launch { drawerState.close() }
                                            setTab(MainTab.FILES)
                                            activePane.navigate(bm.storage, bm.path)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        storageIcon(bm.storage),
                                        null,
                                        tint = Pal.Gold,
                                        modifier = Modifier.size(19.dp),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(bm.label, color = Pal.Text, modifier = Modifier.weight(1f))
                                    if (!bm.id.startsWith("bm_")) {
                                        IconButton(
                                            onClick = { scope.launch { App.repo.deleteBookmark(bm.id) } },
                                            modifier = Modifier.size(28.dp),
                                        ) {
                                            Icon(Icons.Filled.Delete, "Remove", tint = Pal.Dim, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.09f))
                        Spacer(Modifier.height(8.dp))
                        Text("Tools & Navigation", style = MaterialTheme.typography.labelMedium, color = Pal.RustLight)
                        Spacer(Modifier.height(4.dp))
                        MainTab.entries.forEach { t ->
                            DrawerRow(
                                icon = t.icon,
                                label = if (t == MainTab.ACTIVITY && pendingFailures.isNotEmpty()) "${t.label} (${pendingFailures.size} queued)" else t.label,
                                tint = if (!showManual && tab == t) Pal.RustLight else Pal.Silver,
                                onClick = {
                                    showManual = false
                                    setTab(t)
                                    scope.launch { drawerState.close() }
                                },
                            )
                        }
                        DrawerRow(
                            icon = Icons.Filled.Delete,
                            label = "Trash",
                            tint = Pal.Silver,
                            onClick = {
                                ui.showTrash = true
                                scope.launch { drawerState.close() }
                            },
                        )
                        DrawerRow(
                            icon = Icons.AutoMirrored.Filled.MenuBook,
                            label = "User Manual & Guides",
                            tint = if (showManual) Pal.RustLight else Pal.Mint,
                            onClick = {
                                showManual = true
                                scope.launch { drawerState.close() }
                            },
                        )
                    }
                }
            },
        ) {
            // System bars + camera cutout WITHOUT ime, so IME is never applied twice on Z Fold / Android 15+
            val systemBarsAndCutout = WindowInsets.systemBars.union(WindowInsets.displayCutout)
            val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

            BoxWithConstraints(Modifier.fillMaxSize()) {
                // Galaxy Z Fold adaptive breakpoints:
                // < 600dp: bottom NavigationBar
                // >= 600dp: NavigationRail
                // >= 720dp: two-pane side-by-side dual file manager
                val wide = maxWidth >= 600.dp
                val twoPane = maxWidth >= 720.dp

                if (wide) {
                    Row(Modifier.fillMaxSize()) {
                        NavigationRail(
                            containerColor = Pal.NavBar,
                            modifier = Modifier
                                .fillMaxHeight()
                                .windowInsetsPadding(systemBarsAndCutout.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)),
                        ) {
                            MainTab.entries.forEach { t ->
                                NavigationRailItem(
                                    selected = !showManual && tab == t,
                                    onClick = { showManual = false; setTab(t) },
                                    icon = { Icon(t.icon, t.label) },
                                    label = { Text(t.label) },
                                    colors = NavigationRailItemDefaults.colors(
                                        indicatorColor = Pal.NavIndicator,
                                        selectedIconColor = Color.White,
                                        unselectedIconColor = Pal.Silver,
                                        selectedTextColor = Pal.Text,
                                        unselectedTextColor = Pal.Silver,
                                    ),
                                )
                            }
                            NavigationRailItem(
                                selected = showManual,
                                onClick = { showManual = true },
                                icon = { Icon(Icons.AutoMirrored.Filled.MenuBook, "Manual") },
                                label = { Text("Manual") },
                                colors = NavigationRailItemDefaults.colors(
                                    indicatorColor = Pal.NavIndicator,
                                    selectedIconColor = Color.White,
                                    unselectedIconColor = Pal.Mint,
                                    selectedTextColor = Pal.Text,
                                    unselectedTextColor = Pal.Silver,
                                ),
                            )
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .windowInsetsPadding(systemBarsAndCutout.only(WindowInsetsSides.Top + WindowInsetsSides.End))
                                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime).only(WindowInsetsSides.Bottom)),
                        ) {
                            if (showManual) {
                                ManualScreen(onClose = { showManual = false })
                            } else {
                                movableBody(tab, twoPane, activePaneId)
                            }
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        Box(
                            Modifier
                                .weight(1f)
                                .windowInsetsPadding(systemBarsAndCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                                .then(
                                    if (imeVisible) Modifier.windowInsetsPadding(WindowInsets.ime.only(WindowInsetsSides.Bottom))
                                    else Modifier
                                ),
                        ) {
                            if (showManual) {
                                ManualScreen(onClose = { showManual = false })
                            } else {
                                movableBody(tab, false, activePaneId)
                            }
                        }
                        // Hide bottom NavigationBar while the keyboard is open so focused text fields never get pushed off screen
                        if (!imeVisible) {
                            NavigationBar(
                                containerColor = Pal.NavBar,
                                windowInsets = WindowInsets.navigationBars.union(WindowInsets.displayCutout)
                                    .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
                            ) {
                                MainTab.entries.forEach { t ->
                                    NavigationBarItem(
                                        selected = !showManual && tab == t,
                                        onClick = { showManual = false; setTab(t) },
                                        icon = { Icon(t.icon, t.label) },
                                        label = { Text(t.label, maxLines = 1) },
                                        colors = NavigationBarItemDefaults.colors(
                                            indicatorColor = Pal.NavIndicator,
                                            selectedIconColor = Color.White,
                                            unselectedIconColor = Pal.Silver,
                                            selectedTextColor = Pal.Text,
                                            unselectedTextColor = Pal.Silver,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun ScreenContent(
        tab: MainTab,
        twoPane: Boolean,
        leftPane: PaneState,
        rightPane: PaneState,
        activePaneId: Int,
        onActivePaneChange: (Int) -> Unit,
        onOpenDrawer: () -> Unit,
        onOpenManual: () -> Unit,
    ) {
        Box(Modifier.fillMaxSize().background(Color.Transparent)) {
            when (tab) {
                MainTab.FILES -> FilesScreen(
                    twoPane = twoPane,
                    leftPane = leftPane,
                    rightPane = rightPane,
                    activePaneId = activePaneId,
                    onActivePaneChange = onActivePaneChange,
                    onOpenDrawer = onOpenDrawer,
                )
                MainTab.RULES -> RulesScreen()
                MainTab.ACTIVITY -> ActivityScreen()
                MainTab.SETTINGS -> SettingsScreen(onOpenManual = onOpenManual)
            }
        }
    }

    @Composable
    private fun DrawerRow(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 8.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(19.dp))
            Text(label, color = tint)
        }
    }
}
