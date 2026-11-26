# 构建说明

本项目不使用 Gradle，四个工具就能出包：`javac` → `d8` → `aapt` → `apksigner`。

## 依赖

| 工具 | 来源 |
|---|---|
| JDK 17 | `apt install openjdk-17-jdk-headless` 或任意 JDK |
| `aapt` / `apksigner` / `zipalign` | Debian/Ubuntu：`apt install aapt apksigner zipalign` |
| `android.jar` | Android SDK Platform（API 34）。也可直接下 `platform-34-ext7_r03.zip`，取其中的 `android-34/android.jar` |
| `d8.jar` | Android SDK Build-Tools 34 的 `lib/d8.jar`，也可从 `build-tools_r34-linux.zip` 里取 |

> 这两个 zip 在 `https://dl.google.com/android/repository/` 或国内镜像 `https://mirrors.cloud.tencent.com/AndroidSDK/` 都能下到。`d8.jar` 是 Java 程序，x86 的 zip 里取出来的 jar 在 arm64 机器上照样能跑。

## 出包

```bash
export ANDROID_JAR=/path/to/android.jar
export D8_JAR=/path/to/d8.jar
export KEYSTORE=~/my-release.jks        # 可选；没有就出未签名包
export KS_PASS=你的口令
export KEY_PASS=你的口令
export CODE=1 NAME=0.1.0                # 版本号

bash tools/build.sh
```

产物在 `build/ScreenTime-$NAME.apk`。

## 自己生成签名

```bash
keytool -genkeypair -keystore my-release.jks -alias screentime \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -storepass 你的口令 -keypass 你的口令 \
  -dname "CN=ScreenTime, O=Personal, C=CN"
```

**签名文件不要提交到仓库**（`.gitignore` 已经排除 `*.jks`）。同一个 keystore 才能覆盖安装旧版本。

## 手动流程（拆解 build.sh）

```bash
mkdir -p build/classes build/dex
javac --release 8 -encoding UTF-8 -cp "$ANDROID_JAR" -d build/classes $(find app/src -name '*.java')
java -cp "$D8_JAR" com.android.tools.r8.D8 --min-api 26 --lib "$ANDROID_JAR" \
     --output build/dex $(find build/classes -name '*.class')
aapt package -f -M app/AndroidManifest.xml -S app/res -I "$ANDROID_JAR" \
     -F build/base.apk --min-sdk-version 26 --target-sdk-version 33 \
     --version-code "$CODE" --version-name "$NAME"
(cd build/dex && aapt add -f ../base.apk classes.dex)
zipalign -f 4 build/base.apk build/aligned.apk
apksigner sign --ks "$KEYSTORE" --out build/ScreenTime.apk build/aligned.apk
apksigner verify build/ScreenTime.apk
```
