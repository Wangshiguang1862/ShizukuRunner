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
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        final EditText input = new EditText(this);
        input.setHint("槽位号 0-49");
        input.setInputType(InputType.TYPE_CLASS_NUMBER);

        new AlertDialog.Builder(this)
            .setTitle("TriggerA — 执行槽位")
            .setMessage("输入槽位号，runner 将执行对应命令")
            .setView(input)
            .setPositiveButton("执行", (d, w) -> {
                try {
                    int n = Integer.parseInt(input.getText().toString().trim());
                    if (n >= 0 && n <= 49) {
                        Intent it = new Intent("com.shizuku.uninstaller.RUN_TASK");
                        it.setData(Uri.parse("shizuku://run?slot=" + n));
                        it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(it);
                    } else {
                        Toast.makeText(this, "超出范围 (0-49)", Toast.LENGTH_SHORT).show();
                    }
                } catch (NumberFormatException e) {
                    Toast.makeText(this, "无效数字", Toast.LENGTH_SHORT).show();
                }
                finish();
            })
            .setNegativeButton("取消", (d, w) -> finish())
            .setOnCancelListener(d -> finish())
            .show();
    }
}
