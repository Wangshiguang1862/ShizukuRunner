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

    // ===== 任务目录：优先用户设置的自定义目录；无效时自动回退默认目录并写日志 =====
    public static File getTaskDir(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE);
        String custom = sp.getString("task_dir", "").trim();
        File def = new File(ctx.getExternalFilesDir(null), "tasks");
        if (!def.exists()) def.mkdirs();

        if (!custom.isEmpty()) {
            File f = new File(custom);
            if (f.isDirectory()) return f;
            appendLog(ctx, new SimpleDateFormat("MM-dd HH:mm:ss", Locale.ROOT)
                    .format(new Date()) + " | 自定义任务目录无效，回退默认: " + custom + "\n");
        }
        return def;
    }

    // ===== 统一的脚本列表入口：所有调用方都用这个，绝不返回null =====
    public static File[] listTasks(Context ctx) {
        File dir = getTaskDir(ctx);
        File[] fs = dir.listFiles();
        if (fs == null) fs = new File[0];
        Arrays.sort(fs);
        return fs;
    }

    // ===== 检查Shizuku是否已授权（未授权返回false，不抛异常） =====
    public static boolean isReady() {
        try {
            if (Shizuku.pingBinder() && Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED)
                return true;
        } catch (Exception ignored) {}
        return false;
    }

    public static void runAll(Context ctx, File[] tasks) {
        runAll(ctx, tasks, "手动");
    }

    public static void runAll(Context ctx, File[] tasks, String source) {
        SharedPreferences sp = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE);
        boolean notifyOn = sp.getBoolean("notify", true);
        boolean silent = sp.getBoolean("silent", true);

        // ===== 未授权时静默跳过：静默模式不弹Toast，只留日志 =====
        if (!isReady()) {
            if (!silent) android.widget.Toast.makeText(ctx,
                    "任务被跳过: Shizuku未就绪",
                    android.widget.Toast.LENGTH_SHORT).show();
            appendLog(ctx, new SimpleDateFormat("MM-dd HH:mm:ss", Locale.ROOT)
                    .format(new Date()) + " | 任务被跳过: Shizuku未就绪\n");
            return;
        }

        Arrays.sort(tasks);
        int ok = 0, fail = 0;
        java.util.ArrayList<String> results = new java.util.ArrayList<>();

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

            // ===== 一次性任务（.once.sh / .once.js）执行成功后自动删除 =====
            if (code == 0 && (name.endsWith(".once.sh") || name.endsWith(".once.js"))) {
                f.delete();
                log.append("  （一次性任务，已自动删除）\n");
            }

            if (code == 0) {
                ok++;
                results.add("✅ " + f.getName() + "（" + String.format(Locale.ROOT, "%.1f秒", ms / 1000f) + "）");
            } else {
                fail++;
                results.add("❌ " + f.getName() + (errInfo[0] == null ? "" : "：" + errInfo[0]));
                if (failSummary == null) {
                    failSummary = f.getName() + (errInfo[0] == null ? "" : ": " + errInfo[0]);
                }
            }


            log.append(new SimpleDateFormat("MM-dd HH:mm:ss", Locale.ROOT).format(new Date()))
               .append(" | ").append(f.getName())
               .append(" | 返回").append(code)
               .append(String.format(Locale.ROOT, " | %.2f秒%n", ms / 1000f));

            // ===== 命令输出写入日志（最多20000字），空输出则标注 =====
            String o = out[0] == null ? "" : out[0].trim();
            if (o.isEmpty()) {
                log.append("  [无输出]\n");
            } else {
                if (o.length() > 20000) o = o.substring(0, 20000) + "\n…(已截断)";
                log.append("  ----输出----\n").append(o).append("\n  ----结束----\n");
            }
            log.append("----------------------------------------\n");
        }

        appendLog(ctx, "===== 触发来源: " + source + " =====\n" + log.toString());

        saveLastResult(ctx, ok, fail);
        if (notifyOn && ok + fail > 0) notifyResult(ctx, ok, fail, failSummary, results, source);

        TaskWidgetProvider.refreshAll(ctx);
    }

    /**
     * 按条件执行任务：
     *  - taskName 非空 → 只执行文件名（去扩展名）等于它的脚本
     *  - 否则 autoOnly=true → 只执行文件名以 auto_ 开头的脚本
     *  - 否则 → 全部执行
     * 内部复用 runAll 的核心逻辑。空列表只写日志，不弹任何界面。
     */
    public static void runSelected(Context ctx, File[] tasks, String taskName, boolean autoOnly) {
        runSelected(ctx, tasks, taskName, autoOnly, "手动");
    }

    public static void runSelected(Context ctx, File[] tasks, String taskName, boolean autoOnly, String source) {
        java.util.ArrayList<File> list = new java.util.ArrayList<>();
        if (tasks != null) {
            for (File f : tasks) {
                if (!f.isFile()) continue;
                String n = f.getName().toLowerCase(Locale.ROOT);
                if (!n.endsWith(".sh") && !n.endsWith(".js")) continue;
                if (taskName != null && !taskName.isEmpty()) {
                    String base = f.getName();
                    int dot = base.lastIndexOf('.');
                    if (dot > 0) base = base.substring(0, dot);
                    if (!base.equalsIgnoreCase(taskName)) continue;
                } else if (autoOnly && !f.getName().startsWith("auto_")) {
                    continue;
                }
                list.add(f);
            }
        }
        if (list.isEmpty()) {
            appendLog(ctx, new SimpleDateFormat("MM-dd HH:mm:ss", Locale.ROOT)
                    .format(new Date()) + " | 没有匹配的任务脚本（目录: "
                    + getTaskDir(ctx).getAbsolutePath() + "）\n");
            return;
        }
        runAll(ctx, list.toArray(new File[0]), source);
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
            StringBuilder sb = new StringBuilder();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            while ((line = r.readLine()) != null) sb.append(line).append('\n');
            BufferedReader er = new BufferedReader(new InputStreamReader(p.getErrorStream()));
            while ((line = er.readLine()) != null) sb.append(line).append('\n');
            p.waitFor();
            if (out != null) out[0] = sb.toString();
            return p.exitValue();
        } catch (Exception e) {
            if (out != null) out[0] = "ERR:" + e.getMessage();
            return -1;
        } finally {
            if (p != null) {
                try {
                    if (Build.VERSION.SDK_INT >= 26) p.destroyForcibly();
                    else p.destroy();
                } catch (Exception ignored) {}
            }
        }
    }

    private static int jsExec(Context ctx, final String fileName, String code, String[] errInfo, String[] out) {
        try {
            org.mozilla.javascript.Context rc = org.mozilla.javascript.Context.enter();
            rc.setOptimizationLevel(-1);
            Scriptable scope = rc.initStandardObjects();

            ScriptableObject.putProperty(scope, "sh", new BaseFunction() {
                @Override
                public Object call(org.mozilla.javascript.Context cx, Scriptable s, Scriptable thisObj, Object[] args) {
                    if (args.length < 1) return "";
                    String[] o = new String[1];
                    shCore(org.mozilla.javascript.Context.toString(args[0]), o);
                    return o[0] == null ? "" : o[0];
                }
            });

            ScriptableObject.putProperty(scope, "log", new BaseFunction() {
                @Override
                public Object call(org.mozilla.javascript.Context cx, Scriptable s, Scriptable thisObj, Object[] args) {
                    if (args.length < 1) return null;
                    StringBuilder sb = new StringBuilder();
                    sb.append(new SimpleDateFormat("MM-dd HH:mm:ss", Locale.ROOT).format(new Date()))
                      .append(" | ").append(fileName)
                      .append(" | ").append(org.mozilla.javascript.Context.toString(args[0]))
                      .append('\n');
                    appendLog(ctx, sb.toString());
                    return null;
                }
            });

            // ===== toast函数，JS里可弹提示 =====
            ScriptableObject.putProperty(scope, "toast", new BaseFunction() {
                @Override
                public Object call(org.mozilla.javascript.Context cx, Scriptable s, Scriptable thisObj, Object[] args) {
                    if (args.length < 1) return null;
                    final String msg = org.mozilla.javascript.Context.toString(args[0]);
                    new Handler(Looper.getMainLooper()).post(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                android.widget.Toast.makeText(ctx.getApplicationContext(), msg, android.widget.Toast.LENGTH_SHORT).show();
                            } catch (Exception ignored) {}
                        }
                    });
                    return null;
                }
            });

            final int[] exitCode = new int[]{0};
            ScriptableObject.putProperty(scope, "exit", new BaseFunction() {
                @Override
                public Object call(org.mozilla.javascript.Context cx, Scriptable s, Scriptable thisObj, Object[] args) {
                    exitCode[0] = args.length > 0 ? (int) org.mozilla.javascript.Context.toNumber(args[0]) : 0;
                    throw new JavaScriptException("exit", null, 0);
                }
            });

            try {
                String result = org.mozilla.javascript.Context.toString(
                        rc.evaluateString(scope, code, fileName, 1, null));
                if (out != null) out[0] = result;
            } catch (JavaScriptException je) {
                if (!"exit".equals(je.getValue())) {
                    exitCode[0] = 1;
                    errInfo[0] = "第" + je.lineNumber() + "行: " + je.getMessage();
                }
            } catch (Exception e) {
                appendLog(ctx, fileName + " | JS错误: " + e.getMessage() + "\n");
                exitCode[0] = 1;
                errInfo[0] = e.getMessage();
            }
            return exitCode[0];
        } finally {
            org.mozilla.javascript.Context.exit();
        }
    }

    private static String read(File f) {
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f)));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) sb.append(line).append('\n');
            r.close();
            String s = sb.toString();
            if (s.length() > 0 && s.charAt(0) == '\uFEFF') s = s.substring(1);
            return s;
        } catch (Exception e) {
            return "";
        }
    }

    private static void appendLog(Context ctx, String s) {
        try {
            File dir = ctx.getExternalFilesDir(null);
            if (dir == null) return;
            FileOutputStream fos = new FileOutputStream(new File(dir, "task_log.txt"), true);
            fos.write(s.getBytes());
            fos.close();
        } catch (Exception ignored) {}
    }

    private static void notifyResult(Context ctx, int ok, int fail, String failSummary,
                                     java.util.ArrayList<String> results, String source) {
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            String id = "task";
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(new NotificationChannel(id, "自动任务", NotificationManager.IMPORTANCE_DEFAULT));
            }
            String text;
            if (fail == 0) {
                text = String.format(Locale.ROOT, "执行成功 %d 条", ok);
            } else {
                text = String.format(Locale.ROOT, "成功%d条 失败%d条", ok, fail);
                if (failSummary != null) text += " | " + failSummary;
            }

            StringBuilder big = new StringBuilder(text).append('\n');
            int shown = Math.min(results.size(), 10);
            for (int i = 0; i < shown; i++) big.append(results.get(i)).append('\n');
            if (results.size() > 10) big.append("…其余 ").append(results.size() - 10).append(" 条见 task_log.txt");

            Notification n = new Notification.Builder(ctx, id)
                    .setSmallIcon(android.R.drawable.ic_menu_manage)
                    .setContentTitle(source)
                    .setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(big.toString()))
                    .setAutoCancel(true)
                    .build();
            nm.notify(1001, n);
        } catch (Exception ignored) {}
    }

}
