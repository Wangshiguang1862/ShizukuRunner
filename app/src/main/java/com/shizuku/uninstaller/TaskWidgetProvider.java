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

    // 自定义action：用于PendingIntent requestCode隔离，避免与打开主界面的Intent互相覆盖
    public static final String ACTION_RUN_TASK = "com.shizuku.uninstaller.RUN_TASK";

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

        // ===== 点卡片任意位置 = 触发执行任务（带run_task=true，静默执行） =====
        Intent run = new Intent(ctx, MainActivity.class);
        run.setAction(ACTION_RUN_TASK);
        run.putExtra("run_task", true);
        run.putExtra("source", "桌面卡片");   // ← 新增：通知标题区分来源

        // requestCode用1区别于其他PendingIntent；FLAG_CANCEL_CURRENT保证拿到的总是最新Intent
        PendingIntent pi = PendingIntent.getActivity(ctx, 1, run,
                PendingIntent.FLAG_CANCEL_CURRENT | PendingIntent.FLAG_IMMUTABLE);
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
