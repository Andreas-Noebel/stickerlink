package de.andreasnoebel.stickerlink.di

import android.app.Application
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import de.andreasnoebel.stickerlink.api.APIManager
import de.andreasnoebel.stickerlink.api.StickerLinkApiManager
import de.andreasnoebel.stickerlink.api.seventv.SevenTVClient
import de.andreasnoebel.stickerlink.libwebp.NativeWebPConverter
import de.andreasnoebel.stickerlink.libwebp.WebPConverter
import de.andreasnoebel.stickerlink.persistence.LocalStorageWrapper
import de.andreasnoebel.stickerlink.persistence.StickerPackManager
import de.andreasnoebel.stickerlink.persistence.UserPreferencesRepository
import de.andreasnoebel.stickerlink.persistence.room.AppDatabase
import de.andreasnoebel.stickerlink.persistence.room.StickerPackDAO
import de.andreasnoebel.stickerlink.whatsapp.InstalledWhatsAppStatus
import de.andreasnoebel.stickerlink.whatsapp.WhatsAppStatus
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun createDatabase(app: Application): AppDatabase {
        return Room.databaseBuilder(app, AppDatabase::class.java, "database-name").build()
    }

    @Provides
    @Singleton
    fun createApiManager(): APIManager {
        return StickerLinkApiManager()
    }

    @Provides
    @Singleton
    fun getSevenTvClient(apiManager: APIManager): SevenTVClient {
        return apiManager.getSevenTvClient()
    }

    @Provides
    @Singleton
    fun getStickerPackDAO(database: AppDatabase): StickerPackDAO {
        return database.stickerPackDao()
    }


    @Provides
    @Singleton
    fun createWebPConverter(): WebPConverter {
        return NativeWebPConverter()
    }

    @Provides
    @Singleton
    fun createUserPreferencesRepository(app: Application): UserPreferencesRepository {
        return UserPreferencesRepository(app)
    }

    @Provides
    @Singleton
    fun createLocalStorageWrapper(app: Application): LocalStorageWrapper {
        return LocalStorageWrapper(app)
    }

    @Provides
    @Singleton
    fun createWhatsAppStatus(app: Application): WhatsAppStatus {
        return InstalledWhatsAppStatus(app)
    }

    @Provides
    @Singleton
    fun createStickerPackManager(
        localStorageWrapper: LocalStorageWrapper,
        appDatabase: AppDatabase,
        app: Application
    ): StickerPackManager {
        return StickerPackManager(localStorageWrapper, appDatabase, app)
    }

}