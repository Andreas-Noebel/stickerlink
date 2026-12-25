package de.andreasnoebel.stickerlink.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.andreasnoebel.stickerlink.libwebp.StickerEdit
import de.andreasnoebel.stickerlink.persistence.LocalStorageWrapper
import de.andreasnoebel.stickerlink.persistence.ThemeMode
import de.andreasnoebel.stickerlink.persistence.UserPreferencesRepository
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val localStorageWrapper: LocalStorageWrapper
) :
    ViewModel() {

    private val _publisher = MutableStateFlow("")
    private val _email = MutableStateFlow("")
    private val _publisherWebsite = MutableStateFlow("")
    private val _privacyWebsite = MutableStateFlow("")
    private val _licenseWebsite = MutableStateFlow("")
    private val _iosStoreSite = MutableStateFlow("")
    private val _androidStoreSite = MutableStateFlow("")
    private val _cacheSize = MutableStateFlow(0L)

    val publisher = _publisher.asStateFlow()
    val email = _email.asStateFlow()
    val publisherWebsite = _publisherWebsite.asStateFlow()
    val privacyWebsite = _privacyWebsite.asStateFlow()
    val licenseWebsite = _licenseWebsite.asStateFlow()
    val iosStoreSite = _iosStoreSite.asStateFlow()
    val androidStoreSite = _androidStoreSite.asStateFlow()

    val cacheSize = _cacheSize.asStateFlow()

    private val _originalsSize = MutableStateFlow(0L)
    val originalsSize = _originalsSize.asStateFlow()

    private val _defaultLook = MutableStateFlow(StickerEdit())

    /** Padding and border of new stickers */
    val defaultLook = _defaultLook.asStateFlow()
    private val defaultLookMutex = Mutex()

    val useDeviceColors = userPreferencesRepository.getUseDeviceColors
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val themeMode = userPreferencesRepository.getThemeMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    init {
        fetchSettings()
    }

    private fun fetchSettings() {
        viewModelScope.launch(Dispatchers.IO) {
            _publisher.update { userPreferencesRepository.getPublisher.first() }
            _email.value = userPreferencesRepository.getPublisherEmail.first()
            _publisherWebsite.value = userPreferencesRepository.getPublisherWebsite.first()
            _privacyWebsite.value = userPreferencesRepository.getPrivacyPolicy.first()
            _licenseWebsite.value = userPreferencesRepository.getLicence.first()
            _iosStoreSite.value = userPreferencesRepository.getStoreLinkIos.first()
            _androidStoreSite.value = userPreferencesRepository.getStoreLinkAndroid.first()
            _defaultLook.value = userPreferencesRepository.getDefaultLook.first()
            _originalsSize.value = localStorageWrapper.getOriginalsSizeInBytes()
            _cacheSize.value = localStorageWrapper.getCacheSizeInBytes()
        }
    }

    fun updatePublisher(value: String) {
        _publisher.update { value }
        viewModelScope.launch(Dispatchers.IO) { userPreferencesRepository.savePublisher(value) }
    }

    fun updateEmail(value: String) {
        _email.value = value
        viewModelScope.launch(Dispatchers.IO) { userPreferencesRepository.savePublisherEmail(value) }
    }

    fun updatePublisherWebsite(value: String) {
        _publisherWebsite.value = value
        viewModelScope.launch(Dispatchers.IO) { userPreferencesRepository.savePublisherWebsite(value) }
    }

    fun updatePrivacy(value: String) {
        _privacyWebsite.value = value
        viewModelScope.launch(Dispatchers.IO) { userPreferencesRepository.savePrivacyPolicy(value) }
    }

    fun updateLicense(value: String) {
        _licenseWebsite.value = value
        viewModelScope.launch(Dispatchers.IO) { userPreferencesRepository.saveLicense(value) }
    }

    fun updateIosStoreLink(value: String) {
        _iosStoreSite.value = value
        viewModelScope.launch(Dispatchers.IO) { userPreferencesRepository.saveStoreLinkIos(value) }
    }

    fun updateAndroidStoreLink(value: String) {
        _androidStoreSite.value = value
        viewModelScope.launch(Dispatchers.IO) { userPreferencesRepository.saveStoreLinkAndroid(value) }
    }

    fun updateUseDeviceColors(value: Boolean) {
        viewModelScope.launch(Dispatchers.IO) { userPreferencesRepository.saveUseDeviceColors(value) }
    }

    fun updateDefaultLook(value: StickerEdit) {
        _defaultLook.value = value
        viewModelScope.launch(Dispatchers.IO) {
            // A slider changes quickly. The newest value has to be the one that is saved last.
            defaultLookMutex.withLock {
                userPreferencesRepository.saveDefaultLook(_defaultLook.value)
            }
        }
    }

    fun updateThemeMode(value: ThemeMode) {
        viewModelScope.launch(Dispatchers.IO) { userPreferencesRepository.saveThemeMode(value) }
    }

    fun clearCache() {
        viewModelScope.launch(Dispatchers.IO) {
            localStorageWrapper.clearCacheDir()
            _cacheSize.value = localStorageWrapper.getCacheSizeInBytes()
        }
    }


}