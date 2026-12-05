package com.shizuku.uninstaller;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import org.mozilla.javascript.BaseFunction;
import org.mozilla.javascript.JavaScriptException;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;

import rikka.shizuku.Shizuku;

public class TaskExecutor {

    // ===== 任务目录：优先用户设置的自定义目录，否则用私有目录 =====
    public static File getTaskDir(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE);
        String custom = sp.getString("task_dir", "");
        if (!custom.isEmpty()) {
            File f = new File(custom);
            if (f.exists() || f.mkdirs()) return f;
        }
        File f = new File(ctx.getExternalFilesDir(null), "tasks");
        if (!f.exists()) f.mkdirs();
        return f;
    }

    // ===== 新增：检查Shizuku是否已授权（未授权返回false，不抛异常） =====
    public static boolean isReady() {
        try {
            if (Shizuku.pingBinder() && Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED)
                return true;
        } catch (Exception ignored) {}
        return false;
    }

    public static void runAll(Context ctx, File[] tasks) {
        SharedPreferences sp = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE);
        boolean notifyOn = sp.getBoolean("notify", true);

        // ===== 新增：未授权时静默跳过，不执行、不通知，只留日志说明 =====
        if (!isReady()) {
            appendLog(ctx, new SimpleDateFormat("MM-dd HH:mm:ss", Locale.ROOT).format(new Date())
                    + " | 任务被跳过：Shizuku未授权（请先打开应用完成授权）\n"
                    + "----------------------------------------\n");
            return;
        }

        Arrays.sort(tasks);
        int ok = 0, fail = 0;
        StringBuilder log = new StringBuilder();
        String failSummary = null;

        for (File f : tasks) {
            if (!f.isFile()) continue;
            String name = f.getName().toLowerCase(Locale.ROOT);
            if (!name.endsWith(".sh") && !name.endsWith(".js")) continue;

            String content = read(f);
            long t0 = System.currentTimeMillis();
            String[] errInfo = new String[]{null};
            String[] out = new String[]{null};
            int code;
            if (name.endsWith(".sh")) {
                code = shExec(content, errInfo, out);
            } else {
                code = jsExec(ctx, f.getName(), content, errInfo, out);
            }
            long ms = System.currentTimeMillis() - t0;

            // ===== 新增：一次性任务（.once.sh / .once.js）执行成功后自动删除 =====
            if (code == 0 && (name.endsWith(".once.sh") || name.endsWith(".once.js"))) {
                f.delete();
                log.append("  （一次性任务，已自动删除）\n");
            }

            if (code == 0) {
                ok++;
            } else {
                fail++;
                if (failSummary == null) {
                    failSummary = f.getName() + (errInfo[0] == null ? "" : ": " + errInfo[0]);
                }
            }

            log.append(new SimpleDateFormat("MM-dd HH:mm:ss", Locale.ROOT).format(new Date()))
               .append(" | ").append(f.getName())
               .append(" | 返回").append(code)
               .append(String.format(Locale.ROOT, " | %.2f秒%n", ms / 1000f));

            String o = out[0] == null ? "" : out[0].trim();
            if (o.isEmpty()) {
                log.append("  [无输出]\n");
            } else {
                if (o.length() > 2000) o = o.substring(0, 2000) + "\n…(已截断)";
                log.append("  ----输出----\n").append(o).append("\n  ----结束----\n");
            }
            log.append("----------------------------------------\n");
        }

        appendLog(ctx, log.toString());
        saveLastResult(ctx, ok, fail);
        if (notifyOn && ok + fail > 0) notifyResult(ctx, ok, fail, failSummary);
        TaskWidgetProvider.refreshAll(ctx);
    }

    private static void saveLastResult(Context ctx, int ok, int fail) {
        SharedPreferences sp = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE);
        sp.edit()
          .putLong("last_time", System.currentTimeMillis())
          .putInt("last_ok", ok)
          .putInt("last_fail", fail)
          .apply();
    }

    private static int shExec(String cmd, String[] errInfo, String[] out) {
        int code = shCore(cmd, out);
        if (code != 0 && out[0] != null) {
            String e = out[0].trim();
            int nl = e.indexOf('\n');
            if (nl > 0) e = e.substring(0, nl);
            if (e.length() > 60) e = e.substring(0, 60) + "…";
            errInfo[0] = e;
        }
        return code;
    }

    private static int shCore(String cmd, String[] out) {
        Process p = null;
        try {
            p = Shizuku.newProcess(new String[]{"sh"}, null, null);
            OutputStream os = p.getOutputStream();
            os.write((cmd + "\nexit\n").getBytes());
            os.flush();
            os.close();
