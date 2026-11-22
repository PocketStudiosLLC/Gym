package com.gymapp.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews
import com.gymapp.R
import com.gymapp.data.SavedKind

/** Home-screen widget with "+ Water" and "+ Food" buttons that open [QuickAddActivity]. */
class FoodWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.food_widget).apply {
            setOnClickPendingIntent(R.id.widget_add_water, pending(context, SavedKind.DRINK, requestCode = 1))
            setOnClickPendingIntent(R.id.widget_add_food, pending(context, SavedKind.FOOD, requestCode = 2))
        }
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    private fun pending(context: Context, kind: SavedKind, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context,
            requestCode,
            QuickAddActivity.intent(context, kind),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
