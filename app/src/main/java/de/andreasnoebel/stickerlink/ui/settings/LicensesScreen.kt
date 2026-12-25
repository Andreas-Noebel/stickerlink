package de.andreasnoebel.stickerlink.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.ui.components.FullSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** @property file in the assets, contains the whole text */
enum class License(val component: String, val licenseName: String, val file: String) {
    BANGERS("Bangers", OPEN_FONT, "font-bangers.txt"),
    COURIER_PRIME("Courier Prime", OPEN_FONT, "font-courierprime.txt"),
    PATRICK_HAND("Patrick Hand", OPEN_FONT, "font-patrickhand.txt"),
    WEBP("WebP", BSD, "webp.txt"),
    OPUS("Opus", BSD, "opus.txt"),
    WHATSAPP("WhatsApp Stickers", BSD, "whatsapp-stickers.txt"),
    PROTOBUF("Protocol Buffers", BSD, "protobuf.txt"),
    JETPACK("Android Jetpack, Jetpack Compose, Material Components", APACHE, "apache-2.0.txt"),
    KOTLIN("Kotlin, kotlinx.coroutines, kotlinx.serialization", APACHE, "apache-2.0.txt"),
    HILT("Dagger, Hilt, Guava", APACHE, "apache-2.0.txt"),
    COIL("Coil, Accompanist, OkHttp, Okio", APACHE, "apache-2.0.txt"),
    APOLLO("Apollo Kotlin", MIT, "apollo-kotlin.txt"),
    UUID("uuid", MIT, "uuid.txt"),
    CHECKER("Checker Framework qualifiers", MIT, "checker-qual.txt");

    val isFont get() = licenseName == OPEN_FONT
}

private const val OPEN_FONT = "SIL Open Font License 1.1"
private const val APACHE = "Apache License 2.0"
private const val MIT = "MIT License"
private const val BSD = "BSD 3-Clause License"

/** Lists the fonts and libraries that are part of the app. */
@Composable
fun LicensesScreen(onNavigateBack: () -> Unit) {
    var shownLicense by rememberSaveable { mutableStateOf<License?>(null) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                scrollBehavior = scrollBehavior,
                title = { Text(stringResource(R.string.licenses)) },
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
            val (fonts, libraries) = License.entries.partition { it.isFont }
            LicenseGroup(stringResource(R.string.fonts), fonts) { shownLicense = it }
            LicenseGroup(stringResource(R.string.libraries), libraries) { shownLicense = it }
        }
    }

    shownLicense?.let { license ->
        FullSheet(license.component, onDismiss = { shownLicense = null }) {
            SelectionContainer {
                Text(
                    licenseText(license),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }
    }
}

@Composable
private fun LicenseGroup(title: String, licenses: List<License>, onClick: (License) -> Unit) {
    SettingsGroup(
        title,
        *licenses.map<License, @Composable (ListItemShapes) -> Unit> { license ->
            { shapes ->
                SettingsItem(
                    shapes = shapes,
                    icon = R.drawable.ic_description_outlined,
                    title = license.component,
                    description = license.licenseName,
                    onClick = { onClick(license) }
                )
            }
        }.toTypedArray()
    )
}

@Composable
private fun licenseText(license: License): String {
    val assets = LocalContext.current.assets
    val text by produceState("", license) {
        value = withContext(Dispatchers.IO) {
            assets.open("licenses/${license.file}").bufferedReader().use { it.readText() }
                .withoutLineBreaksInParagraphs()
        }
    }
    return text
}

/** Like "*", "--", "1.", "1)" or "(a)" */
private val LIST_ITEM = Regex("""\*|-|\d+[.)]|\([a-z]\)""")

/** The texts are made for wide screens. On a phone every second line would be very short. */
internal fun String.withoutLineBreaksInParagraphs(): String {
    val result = StringBuilder()
    var previous = ""
    for (line in trim('\n').lines().map { it.trim() }) {
        // Short lines are headings or the end of a paragraph
        val continues = previous.length > 50 && previous.any { it.isLetter() }
                && line.isNotEmpty() && !LIST_ITEM.matchesAt(line, 0)
        if (result.isNotEmpty()) result.append(if (continues) ' ' else '\n')
        result.append(line)
        previous = line
    }
    return result.toString()
}
