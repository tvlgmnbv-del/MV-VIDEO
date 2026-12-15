package com.mvvideo.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.PowerManager;
import android.os.SystemClock;
import android.widget.RemoteViews;

/**
 * Widget do Via Láxia: ícone rodeado de luzinhas de Natal pequenas,
 * coloridas e incandescentes, piscando (alternando duas fases de cor).
 * Toque abre o aplicativo. Não mexe em vídeos, usuários nem dados.
 * Para economizar bateria, só agenda o próximo piscar com a tela ligada;
 * o updatePeriodMillis do XML religa o ciclo depois.
 */
public class ChristmasLightsWidgetProvider extends AppWidgetProvider {

    private static final String ACTION_BLINK = "com.mvvideo.app.action.BLINK_CHRISTMAS_LIGHTS";
    private static final long BLINK_MS = 900L;

    private static final int[] BULB_IDS = {
            R.id.bulb_0, R.id.bulb_1, R.id.bulb_2, R.id.bulb_3,
            R.id.bulb_4, R.id.bulb_5, R.id.bulb_6, R.id.bulb_7,
            R.id.bulb_8, R.id.bulb_9, R.id.bulb_10, R.id.bulb_11,
            R.id.bulb_12, R.id.bulb_13, R.id.bulb_14, R.id.bulb_15
    };

    private static final String[] COLORS = {
            "#FF3B30", "#FFCC00", "#34C759", "#0A84FF", "#FF375F", "#FF9500"
    };

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        int phase = (int) ((SystemClock.elapsedRealtime() / BLINK_MS) % 2);
        for (int id : appWidgetIds) {
            manager.updateAppWidget(id, buildViews(context, phase));
        }
        if (appWidgetIds.length > 0) {
            scheduleNextBlink(context);
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (ACTION_BLINK.equals(intent.getAction())) {
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            int[] ids = manager.getAppWidgetIds(
                    new ComponentName(context, ChristmasLightsWidgetProvider.class));
            if (ids.length > 0) {
                onUpdate(context, manager, ids);
            }
        }
    }

    @Override
    public void onDisabled(Context context) {
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms != null) {
            alarms.cancel(blinkPendingIntent(context));
        }
    }

    private RemoteViews buildViews(Context context, int phase) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_via_laxia);
        for (int i = 0; i < BULB_IDS.length; i++) {
            boolean bright = (i % 2 == phase);
            int color = Color.parseColor(COLORS[i % COLORS.length]);
            if (!bright) {
                color = Color.argb(70, Color.red(color), Color.green(color), Color.blue(color));
            }
            views.setTextColor(BULB_IDS[i], color);
        }
        Intent open = new Intent(context, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPending = PendingIntent.getActivity(
                context, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_root, openPending);
        views.setOnClickPendingIntent(R.id.widget_icon, openPending);
        return views;
    }

    private void scheduleNextBlink(Context context) {
        PowerManager power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        if (power != null && !power.isInteractive()) {
            return; // tela desligada: não gasta bateria piscando
        }
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) {
            return;
        }
        long trigger = SystemClock.elapsedRealtime() + BLINK_MS;
        alarms.setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP, trigger, blinkPendingIntent(context));
    }

    private PendingIntent blinkPendingIntent(Context context) {
        Intent intent = new Intent(context, ChristmasLightsWidgetProvider.class);
        intent.setAction(ACTION_BLINK);
        return PendingIntent.getBroadcast(
                context, 1, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
