package com.shizuku.uninstaller;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.RemoteViews;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class TaskWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        for (int id : ids) {
            mgr.updateAppWidget(id, buildViews(ctx));
        }
    }

    private static RemoteViews buildViews(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE);
        long t = sp.getLong("last_time", 0);
        int ok = sp.getInt("last_ok", 0);
        int fail = sp.getInt("last_fail", 0);

        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_task);
        if (t == 0) {
            rv.setTextViewText(R.id.w_title, "ShizukuRunner");
            rv.setTextViewText(R.id.w_sub, "尚未执行过任务");
        } else {
            rv.setTextViewText(R.id.w_title, "上次执行 " +
                    new SimpleDateFormat("MM-dd HH:mm", Locale.ROOT).format(new Date(t)));
            rv.setTextViewText(R.id.w_sub, fail == 0
                    ? "✅ 成功 " + ok + " 条" : "✅" + ok + "  ❌" + fail);
        }

        Intent it = new Intent(ctx, MainActivity.class);
        it.setAction(Intent.ACTION_MAIN);
        PendingIntent pi = PendingIntent.getActivity(ctx, 0, it,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.w_root, pi);
        return rv;
    }

    // 任务执行完后由 TaskExecutor 调用，刷新桌面卡片
    public static void refreshAll(Context ctx) {
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
            int[] ids = mgr.getAppWidgetIds(new ComponentName(ctx, TaskWidgetProvider.class));
            if (ids.length == 0) return;
            RemoteViews rv = buildViews(ctx);
            for (int id : ids) mgr.updateAppWidget(id, rv);
        } catch (Exception ignored) {}
    }
}
