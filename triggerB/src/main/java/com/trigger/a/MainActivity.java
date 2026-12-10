package com.trigger.b;   // ← 用你仓库里的原包名

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.Toast;

public class MainActivity extends Activity {

    private SharedPreferences sp;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sp = getSharedPreferences("trigger", MODE_PRIVATE);
        showSlot();
    }

    private void showSlot() {
        String slot = sp.getString("slot", "");

        new AlertDialog.Builder(this)
                .setTitle("TriggerA")   // B 改成 TriggerB
                .setMessage(slot.isEmpty()
                        ? "尚未设置槽位号，请先换槽位"
                        : "当前槽位号：" + slot)
                // 三个按钮：换槽位 / 执行 / 取消
                .setPositiveButton("执行", (d, w) -> {
                    String s = sp.getString("slot", "");
                    if (s.isEmpty()) {
                        Toast.makeText(this, "未设置槽位号", Toast.LENGTH_SHORT).show();
                    } else {
                        exec(s);
                    }
                })
                .setNeutralButton("换槽位", (d, w) -> changeSlot())
                .setNegativeButton("取消", null)
                .show();
    }

    private void changeSlot() {
        final EditText input = new EditText(this);
        input.setHint("输入新槽位号");
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setText(sp.getString("slot", ""));   // 预填当前值

        new AlertDialog.Builder(this)
                .setTitle("换槽位")
                .setView(input)
                .setPositiveButton("保存", (d, w) -> {
                    String s = input.getText().toString().trim();
                    if (!s.isEmpty()) {
                        sp.edit().putString("slot", s).apply();
                        Toast.makeText(this, "已保存槽位：" + s, Toast.LENGTH_SHORT).show();
                    }
                    finish();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void exec(String slot) {
        // ↓↓↓ 组件名/包名用你原文件里的写法
        Intent it = new Intent();
        it.setClassName("com.uninstaller", "com.uninstaller.MainActivity");
        it.putExtra("slot", slot);
        startActivity(it);
        finish();
    }
}
