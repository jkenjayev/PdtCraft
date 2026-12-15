package uz.bellissimo.pdfcraft.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import uz.bellissimo.pdfcraft.MainActivity
import uz.bellissimo.pdfcraft.PdfCraftApp
import uz.bellissimo.pdfcraft.R
import uz.bellissimo.pdfcraft.domain.FileKind
import uz.bellissimo.pdfcraft.domain.ShelfRow
import uz.bellissimo.pdfcraft.domain.WidgetContent
import uz.bellissimo.pdfcraft.ui.home.badgeColors

/** Continue reading: the file read last, with its progress. One tap reopens it. */
class ContinueReadingWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = WidgetRenderer(context).continueReading(manager, ids)
}

/** Favourites: the starred files. */
class FavouritesWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = WidgetRenderer(context).favourites(manager, ids)
}

/** Folder or tag: the files of the one the user chose for this widget. */
class FolderWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = WidgetRenderer(context).folders(manager, ids)

    override fun onDeleted(context: Context, ids: IntArray) = (context.applicationContext as PdfCraftApp).container.widgetTargets.remove(ids)
}

/** Redraws every widget of this app; called when the library or the reading position may have changed. */
object WidgetRefresher {
    fun refreshAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val renderer = WidgetRenderer(context)
        renderer.continueReading(manager, manager.getAppWidgetIds(ComponentName(context, ContinueReadingWidget::class.java)))
        renderer.favourites(manager, manager.getAppWidgetIds(ComponentName(context, FavouritesWidget::class.java)))
        renderer.folders(manager, manager.getAppWidgetIds(ComponentName(context, FolderWidget::class.java)))
    }
}

/** Turns the widgets' content into the views the launcher shows. */
internal class WidgetRenderer(private val context: Context) {
    private val container = (context.applicationContext as PdfCraftApp).container

    fun continueReading(manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val card = WidgetContent.continueReading(container.recents.files.value)
        val views = RemoteViews(context.packageName, R.layout.widget_continue)
        if (card == null) {
            views.setTextViewText(R.id.widget_percent, "")
            views.setTextViewText(R.id.widget_name, context.getString(R.string.widget_shelf_empty))
            views.setTextViewText(R.id.widget_badge, "")
            views.setInt(R.id.widget_thumb, "setColorFilter", THUMB_IDLE)
            views.setProgressBar(R.id.widget_progress, 100, 0, false)
            views.setOnClickPendingIntent(R.id.widget_root, openApp())
        } else {
            val (paper, ink) = colors(card.kind)
            views.setTextViewText(R.id.widget_percent, context.getString(R.string.percent_read, card.percent))
            views.setTextViewText(R.id.widget_name, card.name)
            views.setTextViewText(R.id.widget_badge, card.kind.badge)
            views.setTextColor(R.id.widget_badge, ink)
            views.setInt(R.id.widget_thumb, "setColorFilter", paper)
            views.setProgressBar(R.id.widget_progress, 100, card.percent, false)
            views.setOnClickPendingIntent(R.id.widget_root, openFile(card.uri))
        }
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    fun favourites(manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val rows = WidgetContent.favourites(container.recents.files.value)
        val views = shelf(context.getString(R.string.filter_starred), STAR, rows, context.getString(R.string.widget_favs_empty))
        views.setOnClickPendingIntent(R.id.widget_title, openApp())
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    fun folders(manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id ->
            val shelf = container.widgetTargets.get(id)?.let { WidgetContent.shelf(it, container.library.library.value, container.recents.files.value) }
            val views = if (shelf == null) {
                shelf(context.getString(R.string.widget_folder_label), IDLE, emptyList(), context.getString(R.string.widget_choose))
            } else {
                shelf(shelf.title, OPAQUE or (shelf.color ?: IDLE), shelf.rows, context.getString(R.string.widget_shelf_empty))
            }
            val choose = configure(id)
            views.setOnClickPendingIntent(R.id.widget_title, choose)
            if (shelf == null) views.setOnClickPendingIntent(R.id.widget_empty, choose)
            manager.updateAppWidget(id, views)
        }
    }

    private fun shelf(title: String, dot: Int, rows: List<ShelfRow>, empty: String): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_shelf)
        views.setTextViewText(R.id.widget_title, title)
        views.setInt(R.id.widget_dot, "setColorFilter", dot)
        views.setTextViewText(R.id.widget_empty, empty)
        views.setViewVisibility(R.id.widget_empty, if (rows.isEmpty()) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.widget_rows, if (rows.isEmpty()) View.GONE else View.VISIBLE)
        SLOTS.forEachIndexed { index, slot ->
            val row = rows.getOrNull(index)
            views.setViewVisibility(slot.row, if (row == null) View.GONE else View.VISIBLE)
            if (row != null) {
                views.setTextViewText(slot.badge, row.kind.badge)
                views.setTextColor(slot.badge, colors(row.kind).second)
                views.setTextViewText(slot.name, row.name)
                views.setTextViewText(slot.percent, context.getString(R.string.percent_read, row.percent))
                views.setOnClickPendingIntent(slot.row, openFile(row.uri))
            }
        }
        return views
    }

    private fun colors(kind: FileKind): Pair<Int, Int> = badgeColors(kind).let { it.first.toArgb() to it.second.toArgb() }

    /** Opens one file in the app. The app only reads it if it still holds access to it. */
    private fun openFile(uri: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW).setData(Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(context, uri.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun openApp(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun configure(widgetId: Int): PendingIntent {
        val intent = Intent(context, WidgetConfigActivity::class.java)
            .setAction(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            .setData(Uri.parse("pdfcraft-widget:$widgetId"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(context, widgetId, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private class Slot(val row: Int, val badge: Int, val name: Int, val percent: Int)

    private companion object {
        const val OPAQUE = 0xFF000000.toInt()
        const val STAR = 0xFFF5A623.toInt()
        const val IDLE = 0xFF9AA3B5.toInt()
        const val THUMB_IDLE = 0xFFE6E7EC.toInt()
        val SLOTS = listOf(
            Slot(R.id.row1, R.id.badge1, R.id.name1, R.id.pct1),
            Slot(R.id.row2, R.id.badge2, R.id.name2, R.id.pct2),
            Slot(R.id.row3, R.id.badge3, R.id.name3, R.id.pct3),
            Slot(R.id.row4, R.id.badge4, R.id.name4, R.id.pct4),
            Slot(R.id.row5, R.id.badge5, R.id.name5, R.id.pct5),
            Slot(R.id.row6, R.id.badge6, R.id.name6, R.id.pct6),
        )
    }
}
