package de.andreasnoebel.stickerlink.persistence

/** @property key is saved in the settings and must not be changed */
enum class PackOrder(val key: String) {
    OLDEST_FIRST("oldest"), NEWEST_FIRST("newest"), NAME("name");

    companion object {
        fun fromKey(key: String?) = entries.find { it.key == key } ?: OLDEST_FIRST
    }
}
