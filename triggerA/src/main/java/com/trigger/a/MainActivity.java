package com.trigger.a;   // B 改成 com.trigger.b

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

public class MainActivity extends Activity {

    private android.content.SharedPreferences sp;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        overridePendingTransition(0, 0);   // 关闭进入动画
        sp = getSharedPreferences("trigger", MODE_PRIVATE);

        String slot = sp.getString("slot", "");
        if (slot.isEmpty()) {
            // 首次：转跳设置页去录槽位（NoDisplay 自己不能弹框）
            startActivity(new Intent(this, SettingsActivity.class));
        } else {
            Intent it = new Intent("com.shizuku.uninstaller.RUN_TASK");
            it.setData(Uri.parse("shizuku://run?slot=" + Integer.parseInt(slot)));
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(it);
        }
        finish();
        overridePendingTransition(0, 0);   // ← 新加：关退出动画
    }
}
