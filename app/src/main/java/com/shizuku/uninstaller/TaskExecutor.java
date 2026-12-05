package com.shizuku.uninstaller;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Build;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;

import rikka.shizuku.Shizuku;

public class TaskExecutor {

    //执行tasks目录下的全部脚本，按文件名排序，单条失败不中断，脚本永不删除
    public static void runAll(Context ctx, File[] tasks) {
        Arrays.sort(tasks);
        int ok = 0, fail = 0;
        StringBuilder log = new StringBuilder();

        for (File f : tasks) {
            if (!f.isFile()) continue;
            String name = f.getName().toLowerCase(Locale.ROOT);
            if (!name.endsWith(".sh") && !name.endsWith(".js")) continue; //其他文件忽略

            String content = read(f);
            long t0 = System.currentTimeMillis();
            int code;
            if (name.endsWith(".sh")) {
                code = shExec(content);
            } else {
                code = 2; //js渠道第二期接Rhino，先记"暂不支持"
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

    //sh渠道：与原Exec.java相同的执行方式
    private static int shExec(String cmd) {
        Process p = null;
        try {
            p = Shizuku.newProcess(new String[]{"sh"}, null, null);
            OutputStream out = p.getOutputStream();
            out.write((cmd + "\nexit\n").getBytes());
            out.flush();
            out.close();
            p.waitFor();
            return p.exitValue();
        } catch (Exception e) {
            return -1; //Shizuku未运行/未授权等
        } finally {
            if (p != null) {
                try {
                    if (Build.VERSION.SDK_INT >= 26) p.destroyForcibly();
                    else p.destroy();
                } catch (Exception ignored) {}
            }
        }
    }

    private static String read(File f) {
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(Files.newInputStream(f.toPath())));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) sb.append(line).append('\n');
            r.close();
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    //日志追加到 files/task_log.txt
    private static void appendLog(Context ctx, String s) {
        try {
            File dir = ctx.getExternalFilesDir(null);
            if (dir == null) return;
            File logFile = new File(dir, "task_log.txt");
            Files.write(logFile.toPath(), s.getBytes(),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Exception ignored) {}
    }

    //汇总通知：无任务不会调到这里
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
