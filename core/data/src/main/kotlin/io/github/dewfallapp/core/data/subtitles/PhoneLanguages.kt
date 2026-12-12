package io.github.dewfallapp.core.data.subtitles

import android.os.LocaleList
import java.util.Locale
import javax.inject.Inject

/** The phone's languages, in the order the user put them in Android's settings. */
fun interface PhoneLanguages {
    fun languages(): List<Locale>
}

/** Reads [LocaleList.getDefault], which follows the user's language settings. */
internal class SystemPhoneLanguages @Inject constructor() : PhoneLanguages {
    override fun languages(): List<Locale> {
        val list = LocaleList.getDefault()
        return List(list.size()) { list[it] }
    }
}
