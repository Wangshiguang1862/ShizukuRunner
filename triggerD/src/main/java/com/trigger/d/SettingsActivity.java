package com.trigger.d;   // B 改成 com.trigger.b

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.Toast;

public class SettingsActivity extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        android.content.SharedPreferences sp =
                getSharedPreferences("trigger", MODE_PRIVATE);
        boolean first = sp.getString("slot", "").isEmpty();

        final EditText input = new EditText(this);
        input.setHint("槽位号 0-49");
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText(sp.getString("slot", ""));

        new AlertDialog.Builder(this)
            .setTitle(first ? "TriggerD — 首次设置槽位" : "TriggerD — 换槽位")  // B 改 TriggerB
            .setView(input)
            .setPositiveButton("保存", (d, w) -> {
                try {
                    int n = Integer.parseInt(input.getText().toString().trim());
                    if (n >= 0 && n <= 49) {
                        sp.edit().putString("slot", String.valueOf(n)).apply();
                        Toast.makeText(this, "已保存槽位：" + n, Toast.LENGTH_SHORT).show();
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
}
