package uz.bellissimo.pdfcraft.data

import android.content.SharedPreferences
import uz.bellissimo.pdfcraft.domain.WidgetTarget

/** Which folder or tag each Folder widget shows, by widget id. */
interface WidgetTargetStore {
    fun get(widgetId: Int): WidgetTarget?
    fun set(widgetId: Int, target: WidgetTarget)
    fun remove(widgetIds: IntArray)
}

class PrefsWidgetTargetStore(private val prefs: SharedPreferences) : WidgetTargetStore {
    override fun get(widgetId: Int): WidgetTarget? = WidgetTarget.decode(prefs.getString(key(widgetId), null))

    override fun set(widgetId: Int, target: WidgetTarget) = prefs.edit().putString(key(widgetId), target.encode()).apply()

    override fun remove(widgetIds: IntArray) = prefs.edit().apply { widgetIds.forEach { remove(key(it)) } }.apply()

    private fun key(widgetId: Int) = "w$widgetId"
}
