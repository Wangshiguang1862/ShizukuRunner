package com.shizuku.uninstaller;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Build;

import org.mozilla.javascript.Context rhinoCtx; // 占位防误删，实际用下面全限定名
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;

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

    public static void runAll(Context ctx, File[] tasks) {
        Arrays.sort(tasks);
        int ok = 0, fail = 0;
        StringBuilder log = new StringBuilder();

        for (File f : tasks) {
            if (!f.isFile()) continue;
            String name = f.getName().toLowerCase(Locale.ROOT);
            if (!name.endsWith(".sh") && !name.endsWith(".js")) continue;

            String content = read(f);
            long t0 = System.currentTimeMillis();
            int code;
            if (name.endsWith(".sh")) {
                code = shExec(content);
            } else {
                code = jsExec(ctx, f.getName(), content);
            }
            long ms = System.currentTimeMillis() - t0;

            if (code == 0) ok++; else fail++;
            log.append(new SimpleDateFormat("MM-dd HH:mm:ss", Locale.ROOT).format(new Date()))
               .append(" | ").append(f.getName())
               .append(" | 返回").append(code)
               .append(String.format(Locale.ROOT, " | %.2f秒%n", ms / 1000f));
        }

        appendLog(ctx, log.toString());
        notifyResult(ctx, ok, fail);
    }

    // ---------- sh 渠道（与之前相同） ----------
    private static int shExec(String cmd) {
        String[] out = new String[1];
        return shCore(cmd, out);
    }

    // sh 核心：返回退出码，out[0] 带全部 stdout+stderr（供 js 调用）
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

    // ---------- js 渠道（Rhino） ----------
    private static int jsExec(Context ctx, final String fileName, String code) {
        try {
            org.mozilla.javascript.Context rc = org.mozilla.javascript.Context.enter();
            rc.setOptimizationLevel(-1); // Android 上必须关 JIT
            Scriptable scope = rc.initStandardObjects();

            // js 内置函数：sh("命令") -> 返回输出字符串
            Function shFn = new org.mozilla.javascript.BaseFunction() {
                @Override
                public Object call(org.mozilla.javascript.Context cx, Scriptable s,
                                   Scriptable thisObj, Object[] args) {
                    if (args.length < 1) return "";
                    String[] out = new String[1];
                    shCore(org.mozilla.javascript.Context.toString(args[0]), out);
                    return out[0] == null ? "" : out[0];
                }
            };
            org.mozilla.javascript.ScriptableObject.putProperty(scope, "sh", shFn);

            // js 内置函数：log("文本") -> 写一行到 task_log.txt
            Function logFn = new org.mozilla.javascript.BaseFunction() {
                @Override
                public Object call(org.mozilla.javascript.Context cx, Scriptable s,
                                   Scriptable thisObj, Object[] args) {
                    if (args.length < 1) return null;
                    StringBuilder sb = new StringBuilder();
                    sb.append(new SimpleDateFormat("MM-dd HH:mm:ss", Locale.ROOT).format(new Date()))
                      .append(" | ").append(fileName)
                      .append(" | ").append(org.mozilla.javascript.Context.toString(args[0]))
                      .append('\n');
                    appendLog(ctx, sb.toString());
                    return null;
                }
            };
            org.mozilla.javascript.ScriptableObject.putProperty(scope, "log", logFn);

            // js 内置函数：exit(码)
            final int[] exitCode = new int[]{0};
            Function exitFn = new org.mozilla.javascript.BaseFunction() {
                @Override
                public Object call(org.mozilla.javascript.Context cx, Scriptable s,
                                   Scriptable thisObj, Object[] args) {
                    exitCode[0] = args.length > 0
                            ? (int) org.mozilla.javascript.Context.toNumber(args[0]) : 0;
                    throw new org.mozilla.javascript.JavaScriptException("exit", null, 0);
                }
            };
            org.mozilla.javascript.ScriptableObject.putProperty(scope, "exit", exitFn);

            try {
                rc.evaluateString(scope, code, fileName, 1, null);
            } catch (org.mozilla.javascript.JavaScriptException je) {
                // exit() 抛出的正常退出
                if (!"exit".equals(je.getValue())) exitCode[0] = 1;
            } catch (Exception e) {
                appendLog(ctx, fileName + " | JS错误: " + e.getMessage() + "\n");
                exitCode[0] = 1;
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
            return sb.toString();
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

    private static void notifyResult(Context ctx, int ok, int fail) {
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            String id = "task";
            if (Build.VERSION.SDK_INT >= 26)
                nm.createNotificationChannel(new NotificationChannel(id, "自动任务", NotificationManager.IMPORTANCE_DEFAULT));
            String text = fail == 0
                    ? String.format(Locale.ROOT, "执行成功 %d 条", ok)
                    : String.format(Locale.ROOT, "成功%d条 失败%d条，详情见task_log.txt", ok, fail);
            Notification n = new Notification.Builder(ctx, id)
                    .setSmallIcon(android.R.drawable.ic_menu_manage)
                    .setContentTitle("ShizukuRunner 自动任务")
                    .setContentText(text)
                    .setAutoCancel(true)
                    .build();
            nm.notify(1001, n);
        } catch (Exception ignored) {}
    }
}
