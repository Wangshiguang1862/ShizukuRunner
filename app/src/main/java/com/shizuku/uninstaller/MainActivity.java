package com.shizuku.uninstaller;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.Service;
import android.app.UiModeManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Bundle;
import android.text.Html;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.view.animation.LayoutAnimationController;
import android.view.animation.LinearInterpolator;
import android.view.animation.TranslateAnimation;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;

import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {

    boolean b, c;
    Button B, C;
    int m;
    ListView d, e;
    EditText e1;
    ImageView iv;
    SharedPreferences sp;
    //shizuku监听授权结果
    private final Shizuku.OnRequestPermissionResultListener RL = this::onRequestPermissionResult;


    private void onRequestPermissionResult(int i, int i1) {
        check();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // ===== 任务分流：仅当 Intent 携带 run_task=true 时才静默执行（桌面卡片/快捷方式触发） =====
        if (handleRunIntent(getIntent())) {
            return; // 已作为任务触发处理，直接结束，不进主界面
        }
        // ===== 分流结束，以下原代码一行未动 =====

        //根据系统深色模式自动切换软件的深色/亮色主题
        if (((UiModeManager) getSystemService(Service.UI_MODE_SERVICE)).getNightMode() == UiModeManager.MODE_NIGHT_NO)
            setTheme(android.R.style.Theme_DeviceDefault_Light_Dialog);
        // 安卓13+申请通知权限（用字符串常量，兼容低compileSdk）
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                        != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }

        sp = getSharedPreferences("data", 0);
        //如果是初次开启，则展示help界面
        if (sp.getBoolean("first", true)) {
            showHelp();
            sp.edit().putBoolean("first", false).apply();
        }
        //读取用户设置“是否隐藏后台”，并进行隐藏后台
        ((ActivityManager) getSystemService(Service.ACTIVITY_SERVICE)).getAppTasks().get(0).setExcludeFromRecents(sp.getBoolean("hide", true));
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.activity_main);

        //限定一下横屏时的窗口宽度,让其不铺满屏幕。否则太丑
        if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE)
            getWindow().getAttributes().width = (getWindowManager().getDefaultDisplay().getHeight());


        B = findViewById(R.id.b);
        C = findViewById(R.id.c);
        iv = findViewById(R.id.iv);

        //设置小猫图案的长按事件为展示帮助界面
        iv.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View view) {
                showHelp();
                return false;
            }
        });

        //shizuku返回授权结果时将执行RL函数
        Shizuku.addRequestPermissionResultListener(RL);

        //m用于保存shizuku状态显示按钮的初始颜色（int类型哦），为的是适配安卓12的莫奈取色，方便以后恢复颜色时用
        m = B.getCurrentTextColor();

        //检查Shizuk是否运行，并申请Shizuku权限
        check();
        d = findViewById(R.id.list);
        e = findViewById(R.id.lista);

        //为两列listView适配每个item的具体样式和总item数
        initlist();
        //右上角退出按钮（按钮在 activity_main.xml 标题栏里）
        findViewById(R.id.tv_exit).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("退出")
                        .setMessage("确定退出应用？")
                        .setPositiveButton("退出", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface di, int w) {
                                finishAffinity();
                            }
                        })
                        .setNegativeButton("取消", null)
                        .show();
            }
        });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        
        // singleTask模式下app已在后台时，卡片/快捷方式触发走这里而非onCreate
        setIntent(intent); // 防止getIntent()拿到旧Intent
        if (handleRunIntent(intent)) return;
    }

    /**
     * 统一处理任务触发（onCreate冷启动 / onNewIntent热启动共用）。
     * 返回 true 表示本次启动应结束Activity，调用方直接return。
     *
     * 触发规则：
     *  - 带参数的触发（快捷方式/widget/外部Intent，run_task=true 或 action=RUN_TASK）：
     *      无论静默开关状态，强制执行（可带 task_name 指定脚本）。
     *  - 无参数调起（智慧空间/点图标）：
     *      看"静默执行"开关：开→静默执行 auto_ 前缀脚本并退出；关→进主界面。
     *      静默执行时无论有没有脚本都走 TaskExecutor（空列表只写日志不弹界面）。
     */
    
     private boolean handleRunIntent(Intent intent) {
        boolean forced = false;      // 是否强制执行（带参数触发）
        String taskName = null;      // 指定执行的脚本名
        String slotCmd = null;       // 槽位模式下取出的命令（转发Exec）
        if (intent != null) {
            if (intent.getExtras() != null) {
                Object rv = intent.getExtras().get("run_task");
                forced = rv instanceof Boolean ? (Boolean) rv
                        : rv != null && Boolean.parseBoolean(rv.toString());
                Object tn = intent.getExtras().get("task_name");
                if (tn != null) taskName = tn.toString();
                Object sl = intent.getExtras().get("slot");
                if (sl != null) {
                    try {
                        int idx = Integer.parseInt(sl.toString().trim());
                        if (idx >= 0 && idx <= 49) {
                            SharedPreferences sp2 = getSharedPreferences(String.valueOf(idx), 0);
                            String c = sp2.getString("content", null);
                            if (c != null && c.length() > 0) {
                                slotCmd = sp2.getBoolean("shell", false)
                                        ? "whoami|grep root &> /dev/null && echo '提示:已将root降权至shell' 1>&2;"
                                          + getApplicationInfo().nativeLibraryDir + "/libchid.so 2000 " + c
                                          + " || " + c
                                        : c;
                                forced = true;
                            }
                        }
                    } catch (NumberFormatException ignored) {}
                }
            }
            if (!forced && "com.shizuku.uninstaller.RUN_TASK".equals(intent.getAction())) {
                Uri d = intent.getData();
                boolean validUri = d != null && "run".equals(d.getHost());
                if (d == null || validUri) {
                    forced = true;
                    if (d != null) {
                        taskName = d.getQueryParameter("name");
                        String sl = d.getQueryParameter("slot");
                        if (sl != null) {
                            try {
                                int idx = Integer.parseInt(sl.trim());
                                if (idx >= 0 && idx <= 49) {
                                    SharedPreferences sp2 = getSharedPreferences(String.valueOf(idx), 0);
                                    String c = sp2.getString("content", null);
                                    if (c != null && c.length() > 0) {
                                        slotCmd = sp2.getBoolean("shell", false)
                                                ? "whoami|grep root &> /dev/null && echo '提示:已将root降权至shell' 1>&2;"
                                                  + getApplicationInfo().nativeLibraryDir + "/libchid.so 2000 " + c
                                                  + " || " + c
                                                : c;
                                    }
                                }
                            } catch (NumberFormatException ignored) {}
                        }
                    }
                }
            }
        }

        // ===== 第一步：Shizuku 授权检查，优先于一切静默逻辑 =====
        // 未授权（或binder未连接）→ 一律回主界面，让 onCreate 里的授权流程正常跑
        boolean granted = false;
        try {

    /**
     * 统一处理任务触发（onCreate冷启动 / onNewIntent热启动共用）。
     * 返回 true 表示本次启动应结束Activity，调用方直接return。
     *
     * 触发规则：
     *  - 外部调起（action=RUN_TASK）：必须开启"允许外部任务"开关，否则一律静默退出；
     *      带 slot → 只执行该槽位（越界/空槽位 → 静默退出，绝不执行任何任务）；
     *      带 name → 只执行指定脚本；
     *      不带参数 → 不执行任何任务，静默退出（run-all 仅限内部入口）。
     *  - 内部触发（extras run_task=true / 无参数调起）：行为不变，
     *      无参数时看"静默执行"开关：开→执行 auto_ 前缀脚本并退出；关→进主界面。
     */
    private boolean handleRunIntent(Intent intent) {
        boolean forced = false;      // 是否强制执行（带参数触发）
        String taskName = null;      // 指定执行的脚本名
        String slotCmd = null;       // 槽位模式下取出的命令（转发Exec）
        boolean isExternal = intent != null
                && "com.shizuku.uninstaller.RUN_TASK".equals(intent.getAction());

        if (intent != null) {
            if (intent.getExtras() != null) {
                Object rv = intent.getExtras().get("run_task");
                forced = rv instanceof Boolean ? (Boolean) rv
                        : rv != null && Boolean.parseBoolean(rv.toString());
                Object tn = intent.getExtras().get("task_name");
                if (tn != null) taskName = tn.toString();
                Object sl = intent.getExtras().get("slot");
                if (sl != null) {
                    try {
                        int idx = Integer.parseInt(sl.toString().trim());
                        if (idx >= 0 && idx <= 49) {
                            SharedPreferences sp2 = getSharedPreferences(String.valueOf(idx), 0);
                            String c = sp2.getString("content", null);
                            if (c != null && c.length() > 0) {
                                slotCmd = sp2.getBoolean("shell", false)
                                        ? "whoami|grep root &> /dev/null && echo '提示:已将root降权至shell' 1>&2;"
                                          + getApplicationInfo().nativeLibraryDir + "/libchid.so 2000 " + c
                                          + " || " + c
                                        : c;
                                forced = true;
                            }
                        }
                    } catch (NumberFormatException ignored) {}
                }
            }
            if (isExternal) {
                Uri d = intent.getData();
                boolean validUri = d != null && "run".equals(d.getHost());
                if (d == null || validUri) {
                    forced = true;
                    if (d != null) {
                        taskName = d.getQueryParameter("name");
                        String sl = d.getQueryParameter("slot");
                        if (sl != null) {
                            boolean slotOk = false;   // 【修复①】跟踪槽位是否有效
                            try {
                                int idx = Integer.parseInt(sl.trim());
                                if (idx >= 0 && idx <= 49) {
                                    SharedPreferences sp2 = getSharedPreferences(String.valueOf(idx), 0);
                                    String c = sp2.getString("content", null);
                                    if (c != null && c.length() > 0) {
                                        slotCmd = sp2.getBoolean("shell", false)
                                                ? "whoami|grep root &> /dev/null && echo '提示:已将root降权至shell' 1>&2;"
                                                  + getApplicationInfo().nativeLibraryDir + "/libchid.so 2000 " + c
                                                  + " || " + c
                                                : c;
                                        slotOk = true;
                                    }
                                }
                            } catch (NumberFormatException ignored) {}
                            if (!slotOk) {            // 【修复①】带了slot但越界/空 → 静默退出
                                finish();
                                return true;
                            }
                        }
                    }
                }
            }
        }

        // ===== 第一步：Shizuku 授权检查，优先于一切静默逻辑 =====
        boolean granted = false;
        try {
            if (Shizuku.pingBinder()) {
                granted = Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
            }
        } catch (Throwable ignored) {}
        if (!granted) {
            try {
                if (Shizuku.pingBinder()) Shizuku.requestPermission(0);
            } catch (Throwable ignored) {}
            return false;
        }

        // ===== 【修复②】外部调起安全开关：关 → 一律静默退出，不再降级 =====
        if (isExternal) {
            boolean allow = getSharedPreferences("settings", MODE_PRIVATE)
                    .getBoolean("allow_external_task", false);
            if (!allow) {
                finish();
                return true;
            }
        }

        // ===== 槽位模式：命令直接转发给 Exec，结束本Activity =====
        if (slotCmd != null) {
            startActivity(new Intent(this, Exec.class)
            .putExtra("content", slotCmd)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));

            finish();
            return true;
        }

        // ===== 【修复③】外部调起走到这里仍未指定有效任务 → 拒绝 run-all 兜底 =====
        if (isExternal) {
            finish();
            return true;
        }

        // ===== 第二步：静默开关（仅内部入口会到这里）=====
        SharedPreferences ssp = getSharedPreferences("settings", MODE_PRIVATE);
        boolean silent = ssp.getBoolean("silent", true);
        if (!forced && !silent) return false;

        // ===== 第三步：静默执行 =====
        final File[] tasks = TaskExecutor.listTasks(this);
        final String fname = taskName;
        final boolean autoOnly = !forced;
        final String src0 = intent == null ? null : intent.getStringExtra("source");
        final String fSrc = (src0 == null || src0.isEmpty()) ? "外部调起" : src0;

        new Thread(new Runnable() {
            @Override
            public void run() {
                TaskExecutor.runSelected(MainActivity.this, tasks, fname, autoOnly, fSrc);
            }
        }).start();
        finish();
        return true;
    }

    private void showHelp() {
        //展示帮助界面
        View v = LayoutInflater.from(MainActivity.this).inflate(R.layout.help, null);
        ((TextView) v.findViewById(R.id.t3)).setText(Html.fromHtml("&nbsp;&nbsp;本应用<u><b><big>不会</big></b></u>收集您的任何信息，且完全不包含任何联网功能。继续使用则代表您同意上述隐私政策。<br>&nbsp;&nbsp;使用本应用需要您的设备已安装并激活Shizuku。<br>&nbsp;&nbsp;在后续的使用中，您可以<u><b><big>长按</big></b></u>主界面标题上的猫猫图案(如下图所示)来打开此帮助界面。"));
        ((TextView) v.findViewById(R.id.t4)).setText(Html.fromHtml("&nbsp;&nbsp;--点击编辑某个栏目；长按复制该栏目中保存的命令。<br><br>&nbsp;&nbsp;--<u><b><big>单击</big></b></u>标题上的猫猫图案来切换APP为一次性运行命令的模式。<br><br>&nbsp;&nbsp;--点击主界面标题上的两个显示Shizuku状态的按钮中的任意一个，均可<u><b><big>刷新Shiuzku状态</big></b></u>。当然，关闭再打开本APP也是不错的刷新方法。<br><br>&nbsp;&nbsp;--如果您设备上的Shizuku服务是由root权限启动的，那么本APP在执行命令时也将具有root权限。假如您不希望<u><b><big>以如此高的权限执行命令</big></b></u>(大材小用)，您可以勾选命令编辑界面的“将root权限降至Shell”来让APP仅使用Shell权限执行命令。<br><br>&nbsp;&nbsp;--您可以点击本界面下方的设置按钮探索更多功能哦！"));
        new AlertDialog.Builder(MainActivity.this)
                .setTitle("使用帮助")
                .setView(v)
                .setNegativeButton("OK", null)
                .setNeutralButton("设置", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialogInterface, int i) {
                                        startActivity(new Intent(MainActivity.this, SettingsActivity.class));
                    }
                })
                .create().show();

    }

    private void check() {

        //本函数用于检查shizuku状态，b代表shizuk是否运行，c代表shizuku是否授权
        b = true;
        c = false;
        try {
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED)
                Shizuku.requestPermission(0);
            else c = true;
        } catch (Exception e) {
            if (checkSelfPermission("moe.shizuku.manager.permission.API_V23") == PackageManager.PERMISSION_GRANTED)
                c = true;
            if (e.getClass() == IllegalStateException.class) {
                b = false;
                Toast.makeText(this, "Shizuku未运行", Toast.LENGTH_SHORT).show();
            }
        }
        B.setText(b ? "Shizuku\n已运行" : "Shizuku\n未运行");
        B.setTextColor(b ? m : 0x77ff0000);
        C.setText(c ? "Shizuku\n已授权" : "Shizuku\n未授权");
        C.setTextColor(c ? m : 0x77ff0000);
    }

    @Override
    protected void onDestroy() {
        //在APP退出时，取消注册Shizuku授权结果监听，这是Shizuku的要求
        Shizuku.removeRequestPermissionResultListener(RL);
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        //在点击返回键时直接退出APP，因为APP比较轻量，没必要双击返回退出或者设置什么退出限制
        finish();
    }

    public void ch(View view) {
        //本函数绑定了主界面两个显示Shizuk状态的按钮的点击事件
        check();
    }

    public void ex(View view) {
        //单击猫猫头像的点击事件，让list变不可见，让EditText可见。

        flipAnimation(view);
        d.setVisibility(View.INVISIBLE);
        e.setVisibility(View.INVISIBLE);
        d.setAdapter(new adapter(this, new int[]{}));
        e.setAdapter(new adapter(this, new int[]{}));
        findViewById(R.id.l1).setVisibility(View.VISIBLE);
        e1 = findViewById(R.id.e);
        e1.setEnabled(true);
        e1.requestFocus();
        e1.postDelayed(new Runnable() {
            @Override
            public void run() {
                ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(e1, 0);
            }
        }, 200);
        e1.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    exe(v);
                }
                return false;
            }
        });
        e1.setOnKeyListener(new View.OnKeyListener() {
            @Override
            public boolean onKey(View view, int i, KeyEvent keyEvent) {
                if (keyEvent.getKeyCode() == KeyEvent.KEYCODE_ENTER && keyEvent.getAction() == KeyEvent.ACTION_DOWN)
                    exe(view);
                return false;
            }
        });

        view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                flipAnimation(view);
                d.setVisibility(View.VISIBLE);
                e.setVisibility(View.VISIBLE);
                e1.setEnabled(false);
                initlist();
                findViewById(R.id.l1).setVisibility(View.GONE);
                view.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        ex(view);
                    }
                });
            }
        });
    }


    private void flipAnimation(View view) {
        //flipAnimation是一个轻量级的翻转动画，很有趣哦
        ObjectAnimator a2 = ObjectAnimator.ofFloat(view, "rotationY", 90f, 0f);
        a2.setDuration(300).setInterpolator(new LinearInterpolator());
        a2.start();

    }


    public void exe(View view) {

        //EditText右边的执行按钮，点击后的事件
        if (e1.getText().length() > 0)
            startActivity(new Intent(this, Exec.class).putExtra("content", e1.getText().toString()));
    }


    public void initlist() {
        //根据用户设置，选择展示10个格子或者更多格子
        int[] e1 = sp.getBoolean("20", false) ? new int[]{5, 6, 7, 8, 9, 15, 16, 17, 18, 19, 25, 26, 27, 28, 29, 35, 36, 37, 38, 39, 45, 46, 47, 48, 49} : new int[]{5, 6, 7, 8, 9};
        int[] d1 = sp.getBoolean("20", false) ? new int[]{0, 1, 2, 3, 4, 10, 11, 12, 13, 14, 20, 21, 22, 23, 24, 30, 31, 32, 33, 34, 40, 41, 42, 43, 44} : new int[]{0, 1, 2, 3, 4};
        e.setAdapter(new adapter(this, e1));
        d.setAdapter(new adapter(this, d1));

        //加一点动画，非常的丝滑~~
        TranslateAnimation animation = new TranslateAnimation(-50f, 0f, -30f, 0f);
        animation.setDuration(500);
        LayoutAnimationController controller = new LayoutAnimationController(animation, 0.1f);
        controller.setOrder(LayoutAnimationController.ORDER_NORMAL);
        d.setLayoutAnimation(controller);
        animation = new TranslateAnimation(50f, 0f, -30f, 0f);
        animation.setDuration(500);
        controller = new LayoutAnimationController(animation, 0.1f);
        e.setLayoutAnimation(controller);
    }
}
