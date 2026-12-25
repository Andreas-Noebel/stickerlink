package de.andreasnoebel.stickerlink.persistence

/** @property key is saved in the settings and must not be changed */
enum class ThemeMode(val key: String) {
    SYSTEM("system"), LIGHT("light"), DARK("dark");

    companion object {
        fun fromKey(key: String?) = entries.find { it.key == key } ?: SYSTEM
    }
}
