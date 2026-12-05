package com.shizuku.uninstaller;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.Switch;
import android.widget.Toast;

public class SettingsActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SharedPreferences sp = getSharedPreferences("data", 0);
        final AlertDialog dialog = new AlertDialog.Builder(this).create();
        dialog.getWindow().getAttributes().alpha = 0.85f;
        dialog.getWindow().setGravity(Gravity.BOTTOM);

        View v = View.inflate(this, R.layout.set, null);
        Switch S = v.findViewById(R.id.s);
        S.setChecked(sp.getBoolean("hide", true));
        S.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton compoundButton, boolean b) {
                sp.edit().putBoolean("hide", b).apply();
                try {
                    ((ActivityManager) getSystemService(ACTIVITY_SERVICE)).getAppTasks().get(0).setExcludeFromRecents(b);
                } catch (Exception ignored) {}
            }
        });
        Switch S1 = v.findViewById(R.id.s1);
        S1.setChecked(sp.getBoolean("20", false));
        S1.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton compoundButton, boolean b) {
                sp.edit().putBoolean("20", b).apply();
                Toast.makeText(SettingsActivity.this, "重启APP后生效", Toast.LENGTH_SHORT).show();
            }
        });
        dialog.setView(v);
        //弹窗以任何方式关闭（点完成/点外部/按返回）都直接退出本Activity，避免残留阴影
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface dialogInterface) {
                finish();
            }
        });
        dialog.show();
    }
}
