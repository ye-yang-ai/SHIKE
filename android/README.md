# 拾刻 Android 首轮构建

本地原生 Java 工程，包名 cn.shike.focus，构建版本 0.1（1）。使用 Android SDK 37.0、Build Tools 36.0.0、Android Studio JBR 和 PowerShell 7。从仓库根目录执行以下命令。

~~~powershell
./android/build.ps1 -Sdk D:/software/Android/SDK -Jdk D:/software/AndroidStudio/jbr
$adb = 'D:/software/Android/SDK/platform-tools/adb.exe'
& $adb -s emulator-5554 install -r android/build/shike-debug.apk
& $adb -s emulator-5554 shell am start -n cn.shike.focus/.MainActivity --ez acceptance true
~~~

在首页点击时长，选择「30 秒验收」。普通启动提供 25 和 45 分钟。三种时长共用同一套倒计时与本地保存逻辑。锁屏期间由单调时钟计算余量，回到前台时补做已到时的结算。首次构建会在用户 .android 目录生成本地开发签名。详细验收路径及实际证据见[首轮验收目录](<../docs/06 首轮验收/>)。
