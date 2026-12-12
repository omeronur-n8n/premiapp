package com.omer.premiapp

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews

/** Ana ekran widget'ı: aylık toplam (TL), bütçe ve yaklaşan 3 ödeme. */
class SubsWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, manager: AppWidgetManager, ids: IntArray) {
        Fx.init(ctx)
        val views = build(ctx)
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    companion object {
        private val rows = listOf(
            listOf(R.id.row0, R.id.name0, R.id.when0, R.id.amount0),
            listOf(R.id.row1, R.id.name1, R.id.when1, R.id.amount1),
            listOf(R.id.row2, R.id.name2, R.id.when2, R.id.amount2),
        )

        fun updateAll(ctx: Context) {
            val m = AppWidgetManager.getInstance(ctx)
            val ids = m.getAppWidgetIds(ComponentName(ctx, SubsWidget::class.java))
            if (ids.isEmpty()) return
            Fx.init(ctx)
            val views = build(ctx)
            ids.forEach { m.updateAppWidget(it, views) }
        }

        private fun build(ctx: Context): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget_subs)
            val subs = LocalStore.load(ctx).sortedBy { it.nextPayment() }
            val total = Money.monthlyTotalTry(subs, Fx.rates.value)
            v.setTextViewText(R.id.total, Money.format(total.monthly, "TRY"))
            val budget = Session.budget(ctx)
            v.setTextViewText(R.id.budget, if (budget > 0) "Bütçe ${Money.format(budget, "TRY")}" else "")
            v.setTextColor(R.id.total, if (budget > 0 && total.monthly > budget) 0xFFFF8A80.toInt() else 0xFFF4F5FA.toInt())
            v.setViewVisibility(R.id.empty, if (subs.isEmpty()) View.VISIBLE else View.GONE)
            rows.forEachIndexed { i, (row, name, whenId, amount) ->
                val s = subs.getOrNull(i)
                if (s == null) {
                    v.setViewVisibility(row, View.GONE)
                } else {
                    v.setViewVisibility(row, View.VISIBLE)
                    v.setTextViewText(name, s.name)
                    v.setTextViewText(whenId, daysLeftText(s.daysLeft()))
                    v.setTextViewText(amount, Money.format(s.amount, s.currency))
                }
            }
            val open = PendingIntent.getActivity(
                ctx, 2, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            v.setOnClickPendingIntent(R.id.root, open)
            return v
        }
    }
}
