package de.andreasnoebel.stickerlink

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.andreasnoebel.stickerlink.persistence.ThemeMode
import de.andreasnoebel.stickerlink.persistence.UserPreferencesRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class MainViewModel @Inject constructor(
    preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    data class Appearance(val themeMode: ThemeMode, val useDeviceColors: Boolean)

    /** Null until the settings have been read */
    val appearance: StateFlow<Appearance?> = combine(
        preferencesRepository.getThemeMode, preferencesRepository.getUseDeviceColors, ::Appearance
    ).stateIn(viewModelScope, SharingStarted.Eagerly, null)
}
