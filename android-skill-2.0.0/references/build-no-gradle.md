# 无 Gradle 构建流水线（手机/受限环境实录）

> 在 proot Ubuntu（无 Android SDK、无 Gradle）里从零打出可安装 APK 的完整流程与依赖获取实录。所有 URL 与"通/不通"结论均为 2026-12 实测。

## 1. 工具清单（本机需有）

| 工具 | 用途 | 获取 |
|---|---|---|
| `aapt2` | 资源编译 + 链接（出未签名 APK + R.java） | Ubuntu `apt install aapt`（含 aapt/aapt2） |
| `javac` (JDK 17) | 编译 Java | `apt install openjdk-17-jdk` |
| **`D8`**（r8.jar 内） | .class → classes.dex | 见 §2 |
| `zipalign` | 4 字节对齐 | 同 aapt 包 |
| `apksigner` | v2 签名 | `apt install apksigner` |
| `keytool` | 签名 keystore | JDK 自带 |

## 2. 两个依赖 jar（一次下载，重放利用）

### android.jar（编译框架 + aapt2 链接资源）★ 必须是"真 SDK"版

| 来源 | 结果 |
|---|---|
| `raw.githubusercontent.com/Sable/android-platforms/master/android-34/android.jar`（~26M，**含 resources.arsc + 全部类**） | ✅ 唯一好使的直连源（经镜像） |
| 镜像加速：`https://ghproxy.net/raw.githubusercontent.com/...` | ✅ 实测最快（26M 约 3 分钟） |
| `gh-proxy.com`、`ghfast.top`、`bgithub.xyz` | ⚠️ 通但慢/失败 |
| **Robolectric** `org.robolectric:android-all:15-robolectric-14663667`（aliyun central，147M） | ⚠️ **只能给 javac 用**；它缺 manifest 属性定义，**aapt2 link -I 会报"attribute not found"** |
| 腾讯云 `mirrors.cloud.tencent.com/AndroidSDK/platform-34_r0x.zip` | ❌ 404 |

> 教训：**aapt2 的 `-I` 必须吃带 `resources.arsc` 且含 `attrs_manifest` 的真 SDK jar**。robolectric 里有 resources.arsc 也没有用（缺 manifest attr 定义）。
> 验收命令：`unzip -l android.jar | grep RuntimeShader` 与 `aapt2 link -I android.jar --manifest 最小manifest`。

### r8.jar（内含 D8 主类）

```bash
curl -fSL -o r8.jar \
  https://maven.aliyun.com/repository/google/com/android/tools/r8/8.5.35/r8-8.5.35.jar   # 16M，aliyun 谷歌镜像 ✅
# 备选: https://dl.google.com/android/maven2/com/android/tools/r8/8.5.35/r8-8.5.35.jar（直连不通）
```

## 3. 六步流水线（`app/build.sh` 已实现）

```bash
# 1) 资源编译
aapt2 compile --dir app/src/main/res -o out/res.zip
# 2) 链接（出未签名 apk + R.java）
aapt2 link -o out/app.unaligned.apk -I deps/android.jar \
  --manifest app/src/main/AndroidManifest.xml --java out/gen \
  --min-sdk-version 28 --target-sdk-version 34 --auto-add-overlay out/res.zip
# 3) 编译（用真 SDK jar 或 robolectric jar 都行）
javac --release 11 -nowarn -cp deps/android.jar -d out/gen/classes \
  $(find app/src/main/java out/gen -name "*.java")
# 4) dex
java -cp deps/r8.jar com.android.tools.r8.D8 --release --min-api 28 \
  --output out/dex $(find out/gen/classes -name "*.class")
# 5) 塞回 classes.dex（STORED 存储）
python3 -c "import zipfile;zipfile.ZipFile('out/app.unaligned.apk','a',zipfile.ZIP_STORED).write('out/dex/classes.dex','classes.dex')"
# 6) 对齐 + 签名
zipalign -f 4 out/app.unaligned.apk out/app.aligned.apk
apksigner sign --ks app/debug.keystore --ks-pass pass:android --key-pass pass:android \
  --out out/LiquidGlassDemo.apk out/app.aligned.apk
```

## 4. 常见报错速查

| 报错 | 原因 | 解法 |
|---|---|---|
| `attribute android:minSdkVersion not found`（链接期一大片） | `-I` 用了 robolectric jar（无 manifest 属性定义） | 换真 SDK android.jar（§2） |
| `incompatible parameter types in lambda` | lambda 参数个数与函数式接口不符 | 对齐接口方法签名 |
| D8 无输出/报 duplicate | classes 重复传入 | `find` 去重，或先清 out |
| `zipalign` 后 `INSTALL_PARSE_FAILED_NO_CERTIFICATES` | 忘了签名或对齐在签名后 | 顺序：对齐 → 签名 |
| 覆盖安装失败 `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | 签名变了 | 卸载旧版再装（同 keystore 则可直接覆盖） |
| 磁盘 ENOSPC | proot 根分区小 | `apt-get clean`；别把依赖放 /tmp 与引擎缓存混居 |

## 5. 版本约定（demo 的选择）

- `minSdk 28`：覆盖 Android 9+；折射 API 33，运行时守卫降级。
- `targetSdk 34`：aapt2 link 指定，不装 platform 34 SDK（jar 即 SDK）。
- `--release 11`：D8 完整支持；lambda 自动脱糖。
- 图标：demo 用自带的 mipmap（可整体替换你的）。
