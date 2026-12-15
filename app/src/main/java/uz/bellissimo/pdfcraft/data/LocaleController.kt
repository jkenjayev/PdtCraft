package uz.bellissimo.pdfcraft.data

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import uz.bellissimo.pdfcraft.domain.AppLanguage
import java.util.Locale

/** Applies the app language. Android 13+ has a system service for it; older versions need a wrapped context. */
interface LocaleController {
    /** Makes [language] the app language, restarting [activity] when the platform needs it. */
    fun apply(language: AppLanguage, activity: Activity)

    /** The context an activity should use so that resources follow [language] (no-op on Android 13+). */
    fun wrap(base: Context, language: AppLanguage): Context
}

class AndroidLocaleController : LocaleController {

    override fun apply(language: AppLanguage, activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val locales = language.tag?.let { LocaleList.forLanguageTags(it) } ?: LocaleList.getEmptyLocaleList()
            // MainActivity handles locale changes itself (manifest configChanges), so the screen
            // switches language in place instead of restarting with open sheets flashing.
            activity.getSystemService(LocaleManager::class.java).applicationLocales = locales
        } else {
            activity.recreate()
        }
    }

    override fun wrap(base: Context, language: AppLanguage): Context {
        val tag = language.tag
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU || tag == null) return base
        val configuration = Configuration(base.resources.configuration)
        configuration.setLocale(Locale.forLanguageTag(tag))
        return base.createConfigurationContext(configuration)
    }
}
