package de.andreasnoebel.stickerlink.persistence

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import de.andreasnoebel.stickerlink.libwebp.StickerEdit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private const val USER_PREFERENCES_NAME = "user_preferences"
class UserPreferencesRepository (
    private val context: Context
) {
    companion object {
        private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(USER_PREFERENCES_NAME)

        private val METADATA_PUBLISHER = stringPreferencesKey("metadata_publisher")
        private val METADATA_PUBLISHER_EMAIL = stringPreferencesKey("metadata_publisher_email")
        private val METADATA_PRIVACY_POLICY = stringPreferencesKey("metadata_privacy_policy")
        private val METADATA_LICENCE = stringPreferencesKey("metadata_licence")
        private val METADATA_PUBLISHER_WEBSITE = stringPreferencesKey("metadata_publisher_website")
        private val METADATA_STORE_LINK_IOS = stringPreferencesKey("metadata_store_link_ios")
        private val METADATA_STORE_LINK_ANDROID = stringPreferencesKey("metadata_store_link_android")
        private val USE_DEVICE_COLORS = booleanPreferencesKey("use_device_colors")
        private val THEME_MODE = stringPreferencesKey("theme_mode")
        private val DEFAULT_PADDING = intPreferencesKey("default_padding")
        private val DEFAULT_BORDER_WIDTH = intPreferencesKey("default_border_width")
        private val DEFAULT_BORDER_COLOR = intPreferencesKey("default_border_color")
        private val PACK_ORDER = stringPreferencesKey("pack_order")
        private val PINNED_PACKS = stringSetPreferencesKey("pinned_packs")
    }

    val getPublisher: Flow<String> = context.dataStore.data.map { it[METADATA_PUBLISHER] ?: "StickerLink" }
    val getPublisherEmail: Flow<String> = context.dataStore.data.map { it[METADATA_PUBLISHER_EMAIL] ?: "" }
    val getPublisherWebsite: Flow<String> = context.dataStore.data.map { it[METADATA_PUBLISHER_WEBSITE] ?: "" }
    val getPrivacyPolicy: Flow<String> = context.dataStore.data.map { it[METADATA_PRIVACY_POLICY] ?: "" }
    val getLicence: Flow<String> = context.dataStore.data.map { it[METADATA_LICENCE] ?: "" }
    val getStoreLinkAndroid: Flow<String> = context.dataStore.data.map { it[METADATA_STORE_LINK_ANDROID] ?: "" }
    val getStoreLinkIos: Flow<String> = context.dataStore.data.map { it[METADATA_STORE_LINK_IOS] ?: "" }
    val getUseDeviceColors: Flow<Boolean> = context.dataStore.data.map { it[USE_DEVICE_COLORS] ?: false }
    val getThemeMode: Flow<ThemeMode> = context.dataStore.data.map { ThemeMode.fromKey(it[THEME_MODE]) }

    /** Padding and border of new stickers. Everything else has its default value. */
    val getDefaultLook: Flow<StickerEdit> = context.dataStore.data.map {
        val borderWidth = it[DEFAULT_BORDER_WIDTH] ?: 0
        StickerEdit(
            padding = it[DEFAULT_PADDING] ?: 0,
            borderWidth = borderWidth,
            // Without a border the color must not make a difference
            borderColor = it[DEFAULT_BORDER_COLOR]?.takeIf { borderWidth > 0 } ?: StickerEdit.WHITE
        ).takeIf { look -> look.isValid } ?: StickerEdit()
    }

    val getPackOrder: Flow<PackOrder> = context.dataStore.data.map { PackOrder.fromKey(it[PACK_ORDER]) }
    val getPinnedPacks: Flow<Set<String>> = context.dataStore.data.map { it[PINNED_PACKS].orEmpty() }

    suspend fun savePublisher(publisher: String){
        context.dataStore.edit { it[METADATA_PUBLISHER] = publisher }
    }
    suspend fun savePublisherEmail(email: String) {
        context.dataStore.edit { it[METADATA_PUBLISHER_EMAIL] = email }
    }
    suspend fun savePublisherWebsite(website: String) {
        context.dataStore.edit { it[METADATA_PUBLISHER_WEBSITE] = website }
    }
    suspend fun savePrivacyPolicy(policy: String) {
        context.dataStore.edit { it[METADATA_PRIVACY_POLICY] = policy }
    }
    suspend fun saveLicense(license: String) {
        context.dataStore.edit { it[METADATA_LICENCE] = license }
    }
    suspend fun saveStoreLinkAndroid(storeLink: String) {
        context.dataStore.edit { it[METADATA_STORE_LINK_ANDROID] = storeLink }
    }
    suspend fun saveStoreLinkIos(storeLink: String) {
        context.dataStore.edit { it[METADATA_STORE_LINK_IOS] = storeLink }
    }
    suspend fun saveUseDeviceColors(useDeviceColors: Boolean) {
        context.dataStore.edit { it[USE_DEVICE_COLORS] = useDeviceColors }
    }
    suspend fun saveThemeMode(themeMode: ThemeMode) {
        context.dataStore.edit { it[THEME_MODE] = themeMode.key }
    }
    suspend fun saveDefaultLook(look: StickerEdit) {
        context.dataStore.edit {
            it[DEFAULT_PADDING] = look.padding
            it[DEFAULT_BORDER_WIDTH] = look.borderWidth
            it[DEFAULT_BORDER_COLOR] = look.borderColor
        }
    }
    suspend fun savePackOrder(order: PackOrder) {
        context.dataStore.edit { it[PACK_ORDER] = order.key }
    }
    suspend fun savePinned(identifier: String, isPinned: Boolean) {
        context.dataStore.edit {
            val pinned = it[PINNED_PACKS].orEmpty()
            it[PINNED_PACKS] = if (isPinned) pinned + identifier else pinned - identifier
        }
    }
}