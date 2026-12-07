package com.shizuku.uninstaller;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.widget.CompoundButton;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.EditText;
import android.view.View;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;

public class SettingsActivity extends Activity {

    private EditText mEtDir;
    private SharedPreferences mSp;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        final SharedPreferences sp = getSharedPreferences("settings", MODE_PRIVATE);

        Switch swSilent = findViewById(R.id.sw_silent);
        Switch swNotify = findViewById(R.id.sw_notify);
        Switch swHide = findViewById(R.id.sw_hide);
        Switch sw50 = findViewById(R.id.sw_50);
        Switch swExt = findViewById(R.id.sw_ext);

        TextView tvViewLog = findViewById(R.id.tv_view_log);
        TextView tvClearLog = findViewById(R.id.tv_clear_log);
        TextView tvLogInfo = findViewById(R.id.tv_log_info);

        swSilent.setChecked(sp.getBoolean("silent", true));
        swNotify.setChecked(sp.getBoolean("notify", true));
        swExt.setChecked(sp.getBoolean("allow_external_task", false));

        // ===== 任务目录（退出设置页时在 onPause 保存）=====
        mSp = sp;
        mEtDir = findViewById(R.id.et_task_dir);
        mEtDir.setText(sp.getString("task_dir", ""));

        swSilent.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean v) {
                sp.edit().putBoolean("silent", v).apply();
            }
        });
        
        swNotify.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean v) {
                sp.edit().putBoolean("notify", v).apply();
            }
        });
        
        swExt.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
        
        @Override
        public void onCheckedChanged(CompoundButton b, boolean v) {
        sp.edit().putBoolean("allow_external_task", v).apply();
    }
});

        // ===== 旧版迁移的两个开关：存在 "data" SP，与 MainActivity 保持一致 =====
        final SharedPreferences dsp = getSharedPreferences("data", MODE_PRIVATE);

        swHide.setChecked(dsp.getBoolean("hide", true));
        swHide.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean v) {
                dsp.edit().putBoolean("hide", v).apply();
                try {
                    getSystemService(ActivityManager.class)
                            .getAppTasks().get(0).setExcludeFromRecents(v);
                } catch (Exception ignored) {}
            }
        });

        sw50.setChecked(dsp.getBoolean("20", false));
        sw50.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean v) {
                dsp.edit().putBoolean("20", v).apply();
                Toast.makeText(SettingsActivity.this, "重启APP后生效", Toast.LENGTH_SHORT).show();
            }
        });

        // ===== 日志：查看 / 清空 =====
        final File log = new File(getExternalFilesDir(null), "task_log.txt");
        updateLogInfo(tvLogInfo, log);

        tvViewLog.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
                if (!log.exists()) {
                    Toast.makeText(SettingsActivity.this, "暂无日志", Toast.LENGTH_SHORT).show();
                    return;
                }
                Uri uri = FileProvider.getUriForFile(SettingsActivity.this,
                        getPackageName() + ".fileprovider", log);
                Intent it = new Intent(Intent.ACTION_VIEW);
                it.setDataAndType(uri, "text/plain");
                it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(Intent.createChooser(it, "查看日志"));
            }
        });

        tvClearLog.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
                try {
                    new FileOutputStream(log).close();
                    updateLogInfo(tvLogInfo, log);
                    Toast.makeText(SettingsActivity.this, "日志已清空", Toast.LENGTH_SHORT).show();
                } catch (Exception ignored) {}
            }
        });
    }
    
    @Override
    protected void onPause() {
        super.onPause();
        if (mEtDir != null && mSp != null) {
        String d = mEtDir.getText().toString().trim();
        String old = mSp.getString("task_dir", "");
        if (!d.equals(old)) {
            mSp.edit().putString("task_dir", d).apply();
            Toast.makeText(this,
                d.isEmpty() ? "已恢复默认目录" : "任务目录已保存：" + d,
                Toast.LENGTH_SHORT).show();
        }
    }
}

    private void updateLogInfo(TextView tv, File log) {
        if (log.exists()) {
            tv.setText("task_log.txt · " + (log.length() / 1024) + " KB");
        } else {
            tv.setText("暂无日志");
        }
    }
}
