package io.github.dewfallapp.core.data.storage

import io.github.dewfallapp.core.model.StorageLimit
import kotlinx.coroutines.flow.Flow

/**
 * The storage limit, kept on the phone in the settings store. See the settings and downloads specs
 * in openspec/ and ADR 0013. The limit is user data under ADR 0007, so never log it.
 */
interface StorageLimitRepository {
    /**
     * The limit, for the screens: the default, 10 GB, until the user chooses one, and while the
     * settings can't be read, so a screen always has a limit to show. It emits again when the user
     * chooses another, and when the settings can be read again. Only an IOException, which is how
     * the settings store reports a read it can't do, counts as unreadable: any other exception is
     * thrown to the collector.
     */
    val limit: Flow<StorageLimit>

    /**
     * The limit, for the download engine: as [limit], but null while the settings can't be read, so
     * the downloads the app starts by itself wait instead of passing a limit the user may have
     * lowered. It goes on after a failed read, so a later read or change still reaches it. Only an
     * IOException, which is how the settings store reports a read it can't do, counts as
     * unreadable: any other exception is thrown to the collector.
     */
    val limitForDownloads: Flow<StorageLimit?>

    /**
     * Saves [limit]. The write runs in the app-wide scope, so it finishes after its caller is
     * cancelled. A write that fails is logged and not thrown: the limit then stays as the phone
     * holds it.
     */
    suspend fun set(limit: StorageLimit)
}
