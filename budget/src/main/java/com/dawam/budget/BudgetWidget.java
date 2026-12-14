package com.dawam.budget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import java.time.LocalDate;

/** ويدجت: المتبقي من الراتب والمسموح اليومي وزر إضافة مصروف */
public class BudgetWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context c, AppWidgetManager mgr, int[] ids) {
        RemoteViews v = build(c);
        for (int id : ids) mgr.updateAppWidget(id, v);
    }

    public static void updateAll(Context c) {
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(c);
            int[] ids = mgr.getAppWidgetIds(new ComponentName(c, BudgetWidget.class));
            if (ids.length == 0) return;
            RemoteViews v = build(c);
            for (int id : ids) mgr.updateAppWidget(id, v);
        } catch (RuntimeException ignored) {
        }
    }

    private static RemoteViews build(Context c) {
        Data d = Store.get(c);
        LocalDate today = LocalDate.now();
        Budget b = d.budget(d.cycle(today));
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        int left = b.cycle.daysLeft(today);
        v.setTextViewText(R.id.wCycle, "ميزانيتي • " + (left == 1 ? "الراتب غداً" : "باقي " + Ar.days(left) + " على الراتب"));
        v.setTextViewText(R.id.wRemaining, Money.sar(b.remaining()));
        v.setTextColor(R.id.wRemaining, c.getColor(b.remaining() < 0 ? R.color.bad
                : b.remainingRatio() < 0.15 ? R.color.warn : R.color.ok));
        v.setTextViewText(R.id.wDaily, Money.sar(b.leftToday(d.txns, today)));
        double spent = Budget.spentOn(d.txns, today);
        double[] wk = b.week(d.txns, today);
        v.setTextViewText(R.id.wToday, (spent > 0 ? "صرفت اليوم " + Money.fmt(Math.round(spent)) : "لا مصاريف اليوم")
                + " • باقي الأسبوع " + Money.fmt(Math.round(Math.max(0, wk[0] - wk[1]))));
        v.setOnClickPendingIntent(R.id.wAdd, Notifier.addExpense(c, 60));
        int[] favIds = {R.id.wFav1, R.id.wFav2, R.id.wFav3};
        v.setViewVisibility(R.id.wFavs, d.favorites.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
        for (int k = 0; k < favIds.length; k++) {
            if (k >= d.favorites.size()) {
                v.setViewVisibility(favIds[k], android.view.View.GONE);
                continue;
            }
            v.setViewVisibility(favIds[k], android.view.View.VISIBLE);
            v.setTextViewText(favIds[k], d.favorites.get(k).label());
            Intent fi = new Intent(c, ActionReceiver.class).setAction(ActionReceiver.A_FAV).putExtra(ActionReceiver.X_FAV, k);
            v.setOnClickPendingIntent(favIds[k], PendingIntent.getBroadcast(c, 70 + k, fi,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        }
        v.setOnClickPendingIntent(R.id.wRoot, Notifier.openApp(c));
        return v;
    }
}
