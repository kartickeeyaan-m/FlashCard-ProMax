package com.github.jvsena42.loopky.ui.nav

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.jvsena42.loopky.data.pubky.PrivateRecordStore
import com.github.jvsena42.loopky.data.repository.*
import com.github.jvsena42.loopky.data.repository.impl.*
import com.github.jvsena42.loopky.data.storage.DeckCacheStore
import com.github.jvsena42.loopky.data.storage.PendingReviewStore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Only used on the root library UI, with study/editor navigation disabled during exchange. */
internal object PrivateSyncCoordinator {
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf("Not paired")
        private set
    var generation by mutableStateOf(0)
        private set

    suspend fun exchange(store: PrivateRecordStore, srs: SrsRepository, journal: PendingReviewStore,
                         cache: DeckCacheStore, decks: DeckRepository, cards: CardRepository,
                         settings: SettingsRepository, address: String, key: String): Boolean {
        if (busy) return false
        busy = true
        try {
            // Finish both apply and cache invalidation even if Android backgrounds the UI.
            return withContext(NonCancellable) {
                srs.flush().getOrThrow()
                val changed = store.syncWithLaptop(address, key)
                if (changed) {
                    journal.save(emptyList())
                    cache.clear()
                    (cards as CardRepositoryImpl).invalidatePrivateSync()
                    (srs as SrsRepositoryImpl).invalidatePrivateSync()
                    (settings as SettingsRepositoryImpl).invalidatePrivateSync()
                    (decks as DeckRepositoryImpl).invalidatePrivateSync()
                    generation++
                }
                message = "Synced with laptop"
                true
            }
        } catch (e: Exception) {
            message = "Sync paused: ${e.message ?: "Laptop unavailable"}"
            return false
        } finally { busy = false }
    }
}
