package io.github.z1d0v.kawahari.service

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import io.github.z1d0v.kawahari.core.model.AppLanguage
import java.util.Locale

/**
 * Zero-dependency per-app locale switcher supporting Android 10 (API 29) through Android 15 (API 35)
 * across all 8 Kawahari languages including distinct European (`pt-PT`) and Brazilian (`pt-BR`) Portuguese.
 */
object LocaleHelper {

    private const val PREFS_NAME = "kawahari_prefs"
    private const val KEY_APP_LANGUAGE = "appLanguage"

    fun loadSavedLanguage(context: Context): AppLanguage {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return AppLanguage.fromTag(sp.getString(KEY_APP_LANGUAGE, ""))
    }

    fun wrapContext(base: Context): Context {
        val saved = loadSavedLanguage(base)
        if (saved == AppLanguage.SYSTEM) return base
        val targetLocale = saved.toLocale()
        Locale.setDefault(targetLocale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(targetLocale)
        config.setLocales(LocaleList(targetLocale))
        return base.createConfigurationContext(config)
    }

    fun applyLanguage(activity: Activity, language: AppLanguage) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val lm = activity.getSystemService(LocaleManager::class.java)
            if (lm != null) {
                val list = if (language == AppLanguage.SYSTEM) {
                    LocaleList.getEmptyLocaleList()
                } else {
                    LocaleList.forLanguageTags(language.tag)
                }
                lm.applicationLocales = list
                return
            }
        }
        // Android 10-12: recreate activity so attachBaseContext() re-applies the updated locale
        activity.recreate()
    }
}
