# ShizukuRunner
An android app to run any commands via Shizuku.
# 透传（已实测：启动微信）
adb shell am start -n com.shizuku.uninstaller/.Exec --es content "你的命令"

# 槽位执行（第0格，需开 allow_external_task）
adb shell am start -n com.shizuku.uninstaller/.MainActivity \
  -n com.shizuku.uninstaller/.MainActivity \
  --ei slot 0
# URI 方式：浏览器/快捷指令打开 shizukurunner://run?slot=0
