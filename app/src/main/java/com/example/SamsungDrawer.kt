package com.example

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AppThemeMode
import com.example.viewmodel.SamsungMusicTab

enum class AppDestination(val route: String, val label: String) {
    HOME("home", "Home"),
    LIBRARY("library", "Library"),
    PLAYLISTS("playlists", "Playlists"),
    QA("qa", "QA Check")
}

@Composable
fun SamsungDrawer(
    selectedTab: SamsungMusicTab,
    trackCount: Int,
    playlistCount: Int,
    favouriteCount: Int,
    hasDemoTracks: Boolean,
    sleepTimerActive: Boolean,
    equalizerActive: Boolean,
    themeMode: AppThemeMode,
    onSelectTab: (SamsungMusicTab) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenThemePicker: () -> Unit,
    onOpenQaScreen: () -> Unit,
    onRescanLibrary: () -> Unit,
    onToggleDemoTracks: () -> Unit
) {
    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.surface,
        drawerContentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .width(304.dp)
            .testTag("samsung_drawer")
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Image(
                        painter = painterResource(R.drawable.soundbox_gold_icon_1796311016293),
                        contentDescription = stringResource(R.string.app_name),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.brand_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DrawerStatChip(label = "Songs", value = trackCount.toString(), modifier = Modifier.weight(1f))
                    DrawerStatChip(label = "Playlists", value = playlistCount.toString(), modifier = Modifier.weight(1f))
                    DrawerStatChip(label = "Favs", value = favouriteCount.toString(), modifier = Modifier.weight(1f))
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), thickness = 0.5.dp)
            Spacer(modifier = Modifier.height(10.dp))

            val itemColors = NavigationDrawerItemDefaults.colors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedIconColor = MaterialTheme.colorScheme.primary,
                selectedTextColor = MaterialTheme.colorScheme.primary,
                unselectedContainerColor = MaterialTheme.colorScheme.surface,
                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
            )

            NavigationDrawerItem(
                label = { Text("Songs") },
                selected = selectedTab == SamsungMusicTab.TRACKS,
                onClick = { onSelectTab(SamsungMusicTab.TRACKS) },
                icon = { Icon(Icons.Filled.LibraryMusic, contentDescription = null) },
                colors = itemColors,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_tracks")
            )
            NavigationDrawerItem(
                label = { Text("Playlists") },
                selected = selectedTab == SamsungMusicTab.PLAYLISTS,
                onClick = { onSelectTab(SamsungMusicTab.PLAYLISTS) },
                icon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null) },
                colors = itemColors,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_playlists")
            )
            NavigationDrawerItem(
                label = { Text("Favorites") },
                selected = selectedTab == SamsungMusicTab.FAVOURITES,
                onClick = { onSelectTab(SamsungMusicTab.FAVOURITES) },
                icon = { Icon(Icons.Filled.Favorite, contentDescription = null) },
                colors = itemColors,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_favourites")
            )
            NavigationDrawerItem(
                label = { Text("Albums") },
                selected = selectedTab == SamsungMusicTab.ALBUMS,
                onClick = { onSelectTab(SamsungMusicTab.ALBUMS) },
                icon = { Icon(Icons.Filled.Album, contentDescription = null) },
                colors = itemColors,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_albums")
            )
            NavigationDrawerItem(
                label = { Text("Folders") },
                selected = selectedTab == SamsungMusicTab.FOLDERS,
                onClick = { onSelectTab(SamsungMusicTab.FOLDERS) },
                icon = { Icon(Icons.Filled.Folder, contentDescription = null) },
                colors = itemColors,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_folders")
            )

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), thickness = 0.5.dp)
            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "SOUND & TOOLS",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
            )

            NavigationDrawerItem(
                label = {
                    Text(
                        if (equalizerActive) "Sound quality & effects (On)"
                        else stringResource(R.string.sound_quality_effects)
                    )
                },
                selected = false,
                onClick = onOpenEqualizer,
                icon = { Icon(Icons.Filled.Equalizer, contentDescription = null) },
                colors = itemColors,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_equalizer")
            )
            NavigationDrawerItem(
                label = {
                    Text(if (sleepTimerActive) "Sleep timer (Active)" else stringResource(R.string.sleep_timer))
                },
                selected = false,
                onClick = onOpenSleepTimer,
                icon = { Icon(Icons.Filled.Bedtime, contentDescription = null) },
                colors = itemColors,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_sleep_timer")
            )
            NavigationDrawerItem(
                label = { Text("Theme (${themeMode.label})") },
                selected = false,
                onClick = onOpenThemePicker,
                icon = { Icon(Icons.Filled.DarkMode, contentDescription = null) },
                colors = itemColors,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_theme_picker")
            )
            NavigationDrawerItem(
                label = { Text(stringResource(R.string.rescan_library)) },
                selected = false,
                onClick = onRescanLibrary,
                icon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                colors = itemColors,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_rescan")
            )
            NavigationDrawerItem(
                label = {
                    Text(
                        if (hasDemoTracks) "Remove offline demo tracks"
                        else stringResource(R.string.load_demo_tracks)
                    )
                },
                selected = false,
                onClick = onToggleDemoTracks,
                icon = {
                    Icon(
                        imageVector = if (hasDemoTracks) Icons.Outlined.MusicNote else Icons.Filled.Bolt,
                        contentDescription = null
                    )
                },
                colors = itemColors,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_demo_toggle")
            )
            NavigationDrawerItem(
                label = { Text("Playback QA & Stability") },
                selected = false,
                onClick = onOpenQaScreen,
                icon = { Icon(Icons.Filled.VerifiedUser, contentDescription = null) },
                colors = itemColors,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_qa")
            )
        }
    }
}

@Composable
private fun DrawerStatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(vertical = 8.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
