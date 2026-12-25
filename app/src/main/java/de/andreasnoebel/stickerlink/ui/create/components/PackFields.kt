package de.andreasnoebel.stickerlink.ui.create.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.ui.create.StickerCreationViewModel.Metadata
import de.andreasnoebel.stickerlink.whatsapp.MetadataKind
import kotlinx.coroutines.flow.drop

private data class MetaDataEntry(
    val label: String,
    val value: String,
    @param:DrawableRes val icon: Int,
    val kind: MetadataKind = MetadataKind.LINK,
    val onValueChanged: (String) -> Unit
)


@Composable
fun MetadataFields(metadata: Metadata, onUpdate: (Metadata) -> Unit, modifier: Modifier = Modifier) {

    val entries: List<MetaDataEntry> = listOf(
        MetaDataEntry(
            label = stringResource(R.string.pack_metadata_publisher),
            value = metadata.publisher,
            icon = R.drawable.ic_person,
            kind = MetadataKind.PUBLISHER,
            onValueChanged = {
                onUpdate(metadata.copy(publisher = it))
            }),
        MetaDataEntry(
            label = stringResource(R.string.pack_metadata_publisher_email),
            value = metadata.publisherEmail,
            icon = R.drawable.ic_email,
            kind = MetadataKind.EMAIL,
            onValueChanged = {
                onUpdate(metadata.copy(publisherEmail = it))
            }),
        MetaDataEntry(
            label = stringResource(R.string.pack_metadata_website),
            value = metadata.publisherWebsite,
            icon = R.drawable.ic_public,
            onValueChanged = {
                onUpdate(metadata.copy(publisherWebsite = it))
            }),
        MetaDataEntry(
            label = stringResource(R.string.pack_metadata_policy),
            value = metadata.privacyPolicy,
            icon = R.drawable.ic_public,
            onValueChanged = {
                onUpdate(metadata.copy(privacyPolicy = it))
            }),
        MetaDataEntry(
            label = stringResource(R.string.pack_metadata_licence),
            value = metadata.license,
            icon = R.drawable.ic_public,
            onValueChanged = {
                onUpdate(metadata.copy(license = it))
            }),
        MetaDataEntry(
            label = stringResource(R.string.pack_metadata_ios_store),
            value = metadata.iosLink,
            icon = R.drawable.ic_phone_iphone,
            kind = MetadataKind.APP_STORE,
            onValueChanged = {
                onUpdate(metadata.copy(iosLink = it))
            }),
        MetaDataEntry(
            label = stringResource(R.string.pack_metadata_play_store),
            value = metadata.androidLink,
            icon = R.drawable.ic_phone_android,
            kind = MetadataKind.PLAY_STORE,
            onValueChanged = {
                onUpdate(metadata.copy(androidLink = it))
            }),
    )

    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(R.string.info_metadata_defaults),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        entries.forEach { entry ->
            MetadataField(
                label = entry.label,
                value = entry.value,
                kind = entry.kind,
                onValueChange = entry.onValueChanged,
                icon = entry.icon
            )
        }
    }
}

/** Tells the user if WhatsApp will not get the value, but not while it is still being entered. */
@Composable
fun MetadataField(
    label: String,
    value: String,
    kind: MetadataKind,
    onValueChange: (String) -> Unit,
    @DrawableRes icon: Int? = null
) {
    var isFocused by remember { mutableStateOf(false) }
    val isInvalid = !isFocused && kind.isInvalid(value)
    val hint = when {
        isInvalid -> kind.errorMessage
        kind == MetadataKind.PUBLISHER && value.isBlank() -> R.string.metadata_no_publisher
        else -> null
    }
    OutlinedTextField(
        value = value,
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = when (kind) {
                MetadataKind.PUBLISHER -> KeyboardType.Text
                MetadataKind.EMAIL -> KeyboardType.Email
                else -> KeyboardType.Uri
            }
        ),
        label = { Text(label) },
        onValueChange = {
            onValueChange(
                if (kind == MetadataKind.PUBLISHER) it.take(MetadataKind.MAX_LENGTH) else it
            )
        },
        leadingIcon = icon?.let { { Icon(painterResource(it), contentDescription = null) } },
        isError = isInvalid,
        supportingText = hint?.let { { Text(stringResource(it)) } },
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
    )
}

private val MetadataKind.errorMessage
    get() = when (this) {
        MetadataKind.EMAIL -> R.string.metadata_invalid_email
        MetadataKind.PLAY_STORE -> R.string.metadata_invalid_play_store
        MetadataKind.APP_STORE -> R.string.metadata_invalid_app_store
        MetadataKind.PUBLISHER, MetadataKind.LINK -> R.string.metadata_invalid_link
    }

/** Looks like a title and can be edited by tapping it. */
@Composable
fun StickerPackNameField(
    name: String,
    suggestedName: String,
    onNameChanged: (String) -> Unit,
    modifier: Modifier = Modifier,
    maxLength: Int = 120
) {
    val label = stringResource(R.string.name_of_sticker_pack)
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val state = rememberTextFieldState(name)
    val currentName by rememberUpdatedState(name)
    val currentOnNameChanged by rememberUpdatedState(onNameChanged)
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.drop(1).collect {
            if (it != currentName) currentOnNameChanged(it)
        }
    }
    // While typing, the name from outside can be older than the text. Losing the focus must not
    // start this either, because the keyboard may correct the text at the same moment.
    LaunchedEffect(name) {
        if (!focused && name != state.text.toString()) state.setTextAndPlaceCursorAtEnd(name)
    }
    val style = MaterialTheme.typography.headlineSmall

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(
                if (focused) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent
            )
            // The text field itself is focused by screen readers
            .pointerInput(Unit) { detectTapGestures { focusRequester.requestFocus() } }
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        BasicTextField(
            state = state,
            inputTransformation = InputTransformation.maxLengthTrim(maxLength),
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done
            ),
            onKeyboardAction = { focusManager.clearFocus() },
            decorator = { textField ->
                Box {
                    if (state.text.isEmpty()) {
                        // While typing, the suggestion only shows what an empty name leads to
                        Text(
                            suggestedName.ifEmpty { label },
                            style = style,
                            color = if (focused || suggestedName.isEmpty()) {
                                MaterialTheme.colorScheme.outline
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1
                        )
                    }
                    textField()
                }
            },
            modifier = Modifier
                .weight(1f, fill = false)
                .width(IntrinsicSize.Max)
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = label }
        )
        if (!focused) {
            Icon(
                painterResource(R.drawable.ic_edit),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
