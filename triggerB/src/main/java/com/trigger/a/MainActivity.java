package com.trigger.b;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.Toast;

public class MainActivity extends Activity {

    private android.content.SharedPreferences sp;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        sp = getSharedPreferences("trigger", MODE_PRIVATE);

        String slot = sp.getString("slot", "");
        if (slot.isEmpty()) {
            askSlot();                      // 首次使用才弹框
        } else {
            exec(Integer.parseInt(slot));   // 日常：静默直通
        }
    }

    private void askSlot() {
        final EditText input = new EditText(this);
        input.setHint("槽位号 0-49");
        input.setInputType(InputType.TYPE_CLASS_NUMBER);

        new AlertDialog.Builder(this)
            .setTitle("TriggerB — 首次设置槽位")
            .setView(input)
            .setPositiveButton("保存", (d, w) -> {
                try {
                    int n = Integer.parseInt(input.getText().toString().trim());
                    if (n >= 0 && n <= 49) {
                        sp.edit().putString("slot", String.valueOf(n)).apply();
                        Toast.makeText(this, "已保存，点图标即静默执行", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, "超出范围 (0-49)", Toast.LENGTH_SHORT).show();
                    }
                } catch (NumberFormatException e) {
                    Toast.makeText(this, "无效数字", Toast.LENGTH_SHORT).show();
                }
                finish();
            })
            .setNegativeButton("取消", (d, w) -> finish())
            .show();
    }

    private void exec(int n) {
        Intent it = new Intent("com.shizuku.uninstaller.RUN_TASK");
        it.setData(Uri.parse("shizuku://run?slot=" + n));
        it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(it);
        finish();
    }
}
