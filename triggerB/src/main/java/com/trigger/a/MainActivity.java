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
        showSlot();
    }

    private void showSlot() {
        String slot = sp.getString("slot", "");

        new AlertDialog.Builder(this)
            .setTitle("TriggerB")
            .setMessage(slot.isEmpty()
                    ? "尚未设置槽位号，请先「换槽位」"
                    : "当前槽位号：" + slot)
            .setPositiveButton("执行", (d, w) -> {
                String s = sp.getString("slot", "");
                if (s.isEmpty()) {
                    Toast.makeText(this, "未设置槽位号", Toast.LENGTH_SHORT).show();
                    showSlot();
                } else {
                    exec(Integer.parseInt(s));
                }
            })
            .setNeutralButton("换槽位", (d, w) -> changeSlot())
            .setNegativeButton("取消", (d, w) -> finish())
            .show();
    }

    private void changeSlot() {
        final EditText input = new EditText(this);
        input.setHint("槽位号 0-49");
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText(sp.getString("slot", ""));   // 预填当前值

        new AlertDialog.Builder(this)
            .setTitle("换槽位")
            .setView(input)
            .setPositiveButton("保存", (d, w) -> {
                try {
                    int n = Integer.parseInt(input.getText().toString().trim());
                    if (n >= 0 && n <= 49) {
                        sp.edit().putString("slot", String.valueOf(n)).apply();
                        Toast.makeText(this, "已保存槽位：" + n, Toast.LENGTH_SHORT).show();
                        finish();
                    } else {
                        Toast.makeText(this, "超出范围 (0-49)", Toast.LENGTH_SHORT).show();
                    }
                } catch (NumberFormatException e) {
                    Toast.makeText(this, "无效数字", Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    private void exec(int n) {
        // ← 就是第一版的原样发送方式
        Intent it = new Intent("com.shizuku.uninstaller.RUN_TASK");
        it.setData(Uri.parse("shizuku://run?slot=" + n));
        it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(it);
        finish();
    }
}
