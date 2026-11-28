# 拾刻 Android 构建

本地原生 Java 工程，包名 cn.shike.focus，构建版本 0.6（6）。使用 Android SDK 37.0、Build Tools 36.0.0、Android Studio JBR 和 PowerShell 7。从仓库根目录执行以下命令。

~~~powershell
./android/build.ps1 -Sdk D:/software/Android/SDK -Jdk D:/software/AndroidStudio/jbr
$adb = 'D:/software/Android/SDK/platform-tools/adb.exe'
& $adb -s emulator-5554 install -r android/build/shike-debug.apk
& $adb -s emulator-5554 shell am start -n cn.shike.focus/.MainActivity
~~~

在首页点击时长，可选 15、25、45、60 分钟预设，也可自定义 1–180 分钟。独立验收包可通过启动参数启用「30 秒验收」。锁屏期间由系统闹钟触发结算，回到前台时也会检查是否已到时。允许通知后可点击完成通知进入记录详情。首次构建会在用户 .android 目录生成本地开发签名。详细验收路径及实际证据见[首轮验收目录](<../docs/06 首轮验收/>)。

## 独立验收安装

使用独立包名和本地数据，适合在已有专注记录的模拟器上复测。

~~~powershell
./android/build.ps1 -Sdk D:/software/Android/SDK -Jdk D:/software/AndroidStudio/jbr -Acceptance
$adb = 'D:/software/Android/SDK/platform-tools/adb.exe'
& $adb -s emulator-5554 install -r android/build/shike-acceptance.apk
& $adb -s emulator-5554 shell am start -n cn.shike.focus.acceptance/cn.shike.focus.MainActivity --ez acceptance true
~~~

在首页选择「30 秒验收」，开始后切到打卡页，熄屏并等待到时。分别在允许和拒绝通知的情况下验证本地记录和两页统计。参阅[第二轮验收记录](<../docs/07 第二轮验收/README.md>)。

复测迁移时，可用 `-RestoreTarget` 再构建 `android/build/shike-restore-target.apk`，安装后以 `cn.shike.focus.acceptance.restore/cn.shike.focus.MainActivity` 启动。源验收包与迁移目标使用同一套应用代码和不同的本地数据。参阅[第五轮设计与验收](<../docs/10 第五轮验收/README.md>)。
