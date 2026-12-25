package de.andreasnoebel.stickerlink.ui.settings

import android.app.LocaleManager
import android.content.Intent
import android.os.Build
import android.os.LocaleList
import androidx.annotation.DrawableRes
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import de.andreasnoebel.stickerlink.BuildConfig
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.persistence.ThemeMode
import de.andreasnoebel.stickerlink.ui.components.ConnectedButtons
import de.andreasnoebel.stickerlink.ui.components.rememberFullSheetState
import de.andreasnoebel.stickerlink.ui.create.components.MetadataField
import de.andreasnoebel.stickerlink.ui.theme.deviceColorsAvailable
import de.andreasnoebel.stickerlink.whatsapp.MetadataKind
import java.util.Locale

@Composable
fun SettingsScreen(
    vm: SettingsViewModel,
    onNavigateBack: () -> Unit,
    onSaveAllPacks: () -> Unit = {},
    onImportPacks: () -> Unit = {},
    onOpenLicenses: () -> Unit = {}
) {
    val cacheSize by vm.cacheSize.collectAsState()
    val useDeviceColors by vm.useDeviceColors.collectAsState()
    val themeMode by vm.themeMode.collectAsState()
    val originalsSize by vm.originalsSize.collectAsState()
    var showMetadata by rememberSaveable { mutableStateOf(false) }
    var showDefaultLook by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                scrollBehavior = scrollBehavior,
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(
                            painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            Modifier
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp)
        ) {
            SettingsGroup(
                stringResource(R.string.new_packs),
                { shapes ->
                    SettingsItem(
                        shapes = shapes,
                        icon = R.drawable.ic_person_outlined,
                        title = stringResource(R.string.setting_default_metadata),
                        description = stringResource(R.string.setting_default_metadata_description),
                        onClick = { showMetadata = true }
                    )
                },
                { shapes ->
                    SettingsItem(
                        shapes = shapes,
                        icon = R.drawable.ic_photo_size_select_large_outlined,
                        title = stringResource(R.string.default_look),
                        description = stringResource(R.string.default_look_description),
                        onClick = { showDefaultLook = true }
                    )
                }
            )

            SettingsGroup(
                stringResource(R.string.appearance),
                { shapes -> ThemeModeItem(shapes, themeMode, vm::updateThemeMode) },
                if (deviceColorsAvailable) { shapes ->
                    SegmentedListItem(
                        checked = useDeviceColors,
                        onCheckedChange = vm::updateUseDeviceColors,
                        shapes = shapes.copy(selectedShape = shapes.shape),
                        colors = unselectedColors(),
                        modifier = Modifier.semantics { role = Role.Switch },
                        leadingContent = {
                            Icon(
                                painterResource(R.drawable.ic_palette_outlined),
                                contentDescription = null
                            )
                        },
                        supportingContent = {
                            Text(stringResource(R.string.use_device_colors_description))
                        },
                        // The whole row can be tapped
                        trailingContent = {
                            Switch(checked = useDeviceColors, onCheckedChange = null)
                        }
                    ) { Text(stringResource(R.string.use_device_colors)) }
                } else null,
                // Older versions of Android only have one language for all apps
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) { shapes ->
                    LanguageItem(shapes)
                } else null
            )

            SettingsGroup(
                stringResource(R.string.backup),
                { shapes ->
                    SettingsItem(
                        shapes = shapes,
                        icon = R.drawable.ic_save_outlined,
                        title = stringResource(R.string.save_all_packs),
                        description = stringResource(R.string.save_all_packs_description),
                        onClick = onSaveAllPacks
                    )
                },
                { shapes ->
                    SettingsItem(
                        shapes = shapes,
                        icon = R.drawable.ic_file_open_outlined,
                        title = stringResource(R.string.import_packs),
                        description = stringResource(R.string.import_packs_description),
                        onClick = onImportPacks
                    )
                }
            )

            SettingsGroup(
                stringResource(R.string.storage),
                { shapes ->
                    SettingsItem(
                        shapes = shapes,
                        icon = R.drawable.ic_cached_outlined,
                        title = stringResource(R.string.cache),
                        description = stringResource(R.string.cache_size, cacheSize / (1024 * 1024))
                    ) {
                        TextButton(onClick = vm::clearCache, shapes = ButtonDefaults.shapes()) {
                            Text(stringResource(R.string.clear))
                        }
                    }
                },
                { shapes ->
                    SettingsItem(
                        shapes = shapes,
                        icon = R.drawable.ic_image_outlined,
                        title = stringResource(R.string.original_images),
                        description = stringResource(
                            R.string.original_images_size, originalsSize / (1024 * 1024)
                        )
                    )
                }
            )

            SettingsGroup(
                stringResource(R.string.about_app),
                { shapes ->
                    SettingsItem(
                        shapes = shapes,
                        icon = R.drawable.ic_code_outlined,
                        title = stringResource(R.string.source_code),
                        description = stringResource(R.string.source_code_description),
                        onClick = {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, SOURCE_CODE_URL.toUri())
                            )
                        }
                    )
                },
                { shapes ->
                    SettingsItem(
                        shapes = shapes,
                        icon = R.drawable.ic_description_outlined,
                        title = stringResource(R.string.licenses),
                        description = stringResource(R.string.licenses_description),
                        onClick = onOpenLicenses
                    )
                },
                { shapes ->
                    SettingsItem(
                        shapes = shapes,
                        icon = R.drawable.ic_info_outlined,
                        title = stringResource(R.string.version),
                        description = BuildConfig.VERSION_NAME
                    )
                }
            )
        }
    }

    if (showMetadata) MetadataSheet(vm, onDismiss = { showMetadata = false })
    if (showDefaultLook) {
        val look by vm.defaultLook.collectAsState()
        DefaultLookSheet(look, vm::updateDefaultLook, onDismiss = { showDefaultLook = false })
    }
}

private const val SOURCE_CODE_URL = "https://github.com/Andreas-Noebel/StickerLink"

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp)
            .semantics { heading() }
    )
}

/** Shows the items as connected blocks. Items that are null are not available on the device. */
@Composable
internal fun SettingsGroup(
    title: String,
    vararg items: (@Composable (ListItemShapes) -> Unit)?
) {
    SectionTitle(title)
    Column(
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        modifier = Modifier.padding(horizontal = 16.dp)
    ) {
        val available = items.filterNotNull()
        available.forEachIndexed { index, item ->
            item(ListItemDefaults.segmentedShapes(index, available.size))
        }
    }
}

@Composable
internal fun SettingsItem(
    shapes: ListItemShapes,
    @DrawableRes icon: Int,
    title: String,
    description: String,
    onClick: (() -> Unit)? = null,
    action: @Composable (() -> Unit)? = null
) {
    val leading = @Composable { Icon(painterResource(icon), contentDescription = null) }
    val supporting = @Composable { Text(description) }
    if (onClick != null) {
        SegmentedListItem(
            onClick = onClick,
            shapes = shapes,
            colors = unselectedColors(),
            leadingContent = leading,
            supportingContent = supporting,
            trailingContent = action
        ) { Text(title) }
    } else {
        SegmentedListItem(
            shapes = shapes,
            colors = unselectedColors(),
            leadingContent = leading,
            supportingContent = supporting,
            trailingContent = action
        ) { Text(title) }
    }
}

@Composable
private fun unselectedColors() = MaterialTheme.colorScheme.run {
    ListItemDefaults.segmentedColors(
        containerColor = surfaceContainer,
        selectedContainerColor = surfaceContainer,
        selectedContentColor = onSurface,
        selectedLeadingContentColor = onSurfaceVariant,
        selectedSupportingContentColor = onSurfaceVariant
    )
}

@Composable
private fun ThemeModeItem(
    shapes: ListItemShapes,
    selected: ThemeMode,
    onSelected: (ThemeMode) -> Unit
) {
    SegmentedListItem(
        shapes = shapes,
        colors = unselectedColors(),
        leadingContent = {
            Icon(painterResource(R.drawable.ic_dark_mode_outlined), contentDescription = null)
        },
        supportingContent = {
            ConnectedButtons(
                labels = ThemeMode.entries.map { stringResource(it.label) },
                selectedIndex = selected.ordinal,
                onSelected = { onSelected(ThemeMode.entries[it]) },
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    ) { Text(stringResource(R.string.theme)) }
}

private val ThemeMode.label
    get() = when (this) {
        ThemeMode.SYSTEM -> R.string.theme_system
        ThemeMode.LIGHT -> R.string.theme_light
        ThemeMode.DARK -> R.string.theme_dark
    }

/** Android saves the language and also shows it in its own settings. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun LanguageItem(shapes: ListItemShapes) {
    val localeManager = LocalContext.current.getSystemService(LocaleManager::class.java)
    // The screen is created again after a change
    val selected = localeManager.applicationLocales.takeIf { !it.isEmpty }?.get(0)?.language
    var showChoice by rememberSaveable { mutableStateOf(false) }

    @Composable
    fun name(language: String?) = if (language == null) stringResource(R.string.language_system)
    else Locale.forLanguageTag(language).run { getDisplayLanguage(this) }

    SettingsItem(
        shapes = shapes,
        icon = R.drawable.ic_language_outlined,
        title = stringResource(R.string.language),
        description = name(selected),
        onClick = { showChoice = true }
    )
    if (showChoice) AlertDialog(
        onDismissRequest = { showChoice = false },
        title = { Text(stringResource(R.string.language)) },
        text = {
            Column(Modifier.selectableGroup()) {
                for (language in listOf(null) + LANGUAGES) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(language == selected, role = Role.RadioButton) {
                                showChoice = false
                                localeManager.applicationLocales =
                                    LocaleList.forLanguageTags(language.orEmpty())
                            }
                    ) {
                        RadioButton(selected = language == selected, onClick = null)
                        Text(name(language), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { showChoice = false }, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

/** Also listed in build.gradle.kts */
private val LANGUAGES = listOf("en", "de")

/** Every change is saved immediately. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MetadataSheet(vm: SettingsViewModel, onDismiss: () -> Unit) {
    val publisher by vm.publisher.collectAsState()
    val email by vm.email.collectAsState()
    val website by vm.publisherWebsite.collectAsState()
    val privacyPolicy by vm.privacyWebsite.collectAsState()
    val license by vm.licenseWebsite.collectAsState()
    val iosStore by vm.iosStoreSite.collectAsState()
    val androidStore by vm.androidStoreSite.collectAsState()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberFullSheetState()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp)
        ) {
            Text(
                stringResource(R.string.setting_default_metadata),
                style = MaterialTheme.typography.titleLarge
            )
            MetadataField(
                stringResource(R.string.pack_metadata_publisher), publisher, MetadataKind.PUBLISHER, vm::updatePublisher
            )
            MetadataField(
                stringResource(R.string.pack_metadata_publisher_email), email, MetadataKind.EMAIL, vm::updateEmail
            )
            MetadataField(
                stringResource(R.string.pack_metadata_website), website, MetadataKind.LINK, vm::updatePublisherWebsite
            )
            MetadataField(
                stringResource(R.string.pack_metadata_policy), privacyPolicy, MetadataKind.LINK, vm::updatePrivacy
            )
            MetadataField(
                stringResource(R.string.pack_metadata_licence), license, MetadataKind.LINK, vm::updateLicense
            )
            MetadataField(
                stringResource(R.string.pack_metadata_ios_store), iosStore, MetadataKind.APP_STORE, vm::updateIosStoreLink
            )
            MetadataField(
                stringResource(R.string.pack_metadata_play_store), androidStore,
                MetadataKind.PLAY_STORE, vm::updateAndroidStoreLink
            )
        }
    }
}
