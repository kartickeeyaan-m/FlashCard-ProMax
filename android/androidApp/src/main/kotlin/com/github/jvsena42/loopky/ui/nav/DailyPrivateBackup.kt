package com.github.jvsena42.loopky.ui.nav

import android.content.Context
import com.github.jvsena42.loopky.data.pubky.PrivateRecordStore
import com.github.jvsena42.loopky.data.repository.SrsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.time.LocalDate

internal object DailyPrivateBackup {
    private val lock = Mutex()
    fun files(context: Context): List<File> = File(context.filesDir, "automatic-backups")
        .listFiles()?.filter { it.isFile && it.name.matches(Regex("""backup-\d{4}-\d{2}-\d{2}\.zip""")) }
        ?.sortedByDescending { it.name }.orEmpty()
    suspend fun createIfDue(context: Context, store: PrivateRecordStore, srs: SrsRepository) = lock.withLock {
        withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, "automatic-backups").apply { mkdirs() }
            val file = File(dir, "backup-${LocalDate.now()}.zip")
            if (!file.exists()) {
                val temp = File(dir, "backup.tmp")
                try {
                    srs.flush().getOrThrow()
                    temp.outputStream().use { store.exportBackup(it) }
                    check(temp.renameTo(file)) { "Backup could not be saved" }
                    files(context).drop(7).forEach { it.delete() }
                } finally { temp.delete() }
            }
            Unit
        }
    }
}
