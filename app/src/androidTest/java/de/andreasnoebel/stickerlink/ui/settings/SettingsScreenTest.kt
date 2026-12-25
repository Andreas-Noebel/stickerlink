package de.andreasnoebel.stickerlink.ui.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.andreasnoebel.stickerlink.libwebp.StickerEdit
import de.andreasnoebel.stickerlink.persistence.LocalStorageWrapper
import de.andreasnoebel.stickerlink.persistence.ThemeMode
import de.andreasnoebel.stickerlink.persistence.UserPreferencesRepository
import de.andreasnoebel.stickerlink.ui.theme.deviceColorsAvailable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val preferences = UserPreferencesRepository(context)
    private var previousValue = false

    @Before
    fun setUp() = runBlocking {
        previousValue = preferences.getUseDeviceColors.first()
        preferences.saveUseDeviceColors(false)
    }

    @After
    fun tearDown() = runBlocking { preferences.saveUseDeviceColors(previousValue) }

    @Test
    fun deviceColorsCanBeSwitchedOnAndOff() {
        assumeTrue(deviceColorsAvailable)
        val viewModel = SettingsViewModel(preferences, LocalStorageWrapper(context))
        compose.setContent { SettingsScreen(viewModel, onNavigateBack = {}) }
        val setting = compose.onNodeWithText("Use device colors")

        setting.assertIsOff()
        setting.performClick()
        runBlocking { preferences.getUseDeviceColors.first { it } }
        compose.waitUntil(5_000) { viewModel.useDeviceColors.value }
        setting.assertIsOn()

        setting.performClick()
        compose.waitUntil(5_000) { !viewModel.useDeviceColors.value }
        setting.assertIsOff()
    }

    @Test
    fun themeCanBeChosen() {
        val previousMode = runBlocking { preferences.getThemeMode.first() }
        try {
            val viewModel = SettingsViewModel(preferences, LocalStorageWrapper(context))
            compose.setContent { SettingsScreen(viewModel, onNavigateBack = {}) }
            for ((label, mode) in listOf(
                "Dark" to ThemeMode.DARK, "Light" to ThemeMode.LIGHT, "System" to ThemeMode.SYSTEM
            )) {
                compose.onNodeWithText(label).performClick()
                compose.waitUntil(5_000) { viewModel.themeMode.value == mode }
                compose.onNodeWithText(label).assertIsSelected()
                assertEquals(mode, runBlocking { preferences.getThemeMode.first() })
            }
        } finally {
            runBlocking { preferences.saveThemeMode(previousMode) }
        }
    }

    @Test
    fun defaultAuthorCanBeChanged() {
        val previousAuthor = runBlocking { preferences.getPublisher.first() }
        try {
            val viewModel = SettingsViewModel(preferences, LocalStorageWrapper(context))
            compose.setContent { SettingsScreen(viewModel, onNavigateBack = {}) }
            compose.onNodeWithText("Author and links").performClick()
            compose.onNodeWithText("Publisher").performTextReplacement("Settings test")
            runBlocking {
                withTimeout(5_000) { preferences.getPublisher.first { it == "Settings test" } }
            }
        } finally {
            runBlocking { preferences.savePublisher(previousAuthor) }
        }
    }

    @Test
    fun defaultLookCanBeChanged() {
        val previousLook = runBlocking { preferences.getDefaultLook.first() }
        try {
            runBlocking { preferences.saveDefaultLook(StickerEdit()) }
            val viewModel = SettingsViewModel(preferences, LocalStorageWrapper(context))
            compose.setContent { SettingsScreen(viewModel, onNavigateBack = {}) }
            compose.onNodeWithText("Look of new stickers").performClick()
            compose.onNodeWithContentDescription("Padding")
                .performSemanticsAction(SemanticsActions.SetProgress) { it(30f) }
            compose.onNodeWithContentDescription("Black").performScrollTo().performClick()
            val expected = StickerEdit(
                padding = 30, borderWidth = 8, borderColor = Color.Black.toArgb()
            )
            runBlocking {
                withTimeout(5_000) { preferences.getDefaultLook.first { it == expected } }
            }
        } finally {
            runBlocking { preferences.saveDefaultLook(previousLook) }
        }
    }

    @Test
    fun everyLicenseCanBeRead() {
        compose.setContent { LicensesScreen(onNavigateBack = {}) }
        for (license in License.entries) {
            val text = context.assets.open("licenses/${license.file}")
                .bufferedReader().use { it.readText() }
            assertTrue(license.name, text.length > 500)
        }
        compose.onNodeWithText("WebP").performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Google Inc.", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }
}
