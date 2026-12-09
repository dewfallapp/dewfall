package io.github.dewfallapp.core.data.userdata

import android.content.Context
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.OutputStream
import javax.inject.Inject

/**
 * Creates the picked file through ContentResolver, with no lasting permission. Mode "wt" cuts a
 * file that held more to the new length, which mode "w" may not do (ContentResolver's
 * openOutputStream).
 */
internal class ContentResolverDocumentCreator
@Inject
constructor(@ApplicationContext private val context: Context) : DocumentCreator {
    override fun create(file: String): OutputStream? =
        context.contentResolver.openOutputStream(file.toUri(), "wt")
}
