#!/bin/bash
# 液态玻璃演示 APK 构建脚本（纯 Java + aapt2 + d8，无 Gradle）
set -e
cd "$(dirname "$0")"
SRC=app/src/main
OUT=out
DEPS=deps
rm -rf $OUT && mkdir -p $OUT/gen/classes $OUT/dex

echo "[1/6] aapt2 compile"
aapt2 compile --dir $SRC/res -o $OUT/res.zip

echo "[2/6] aapt2 link"
aapt2 link -o $OUT/app.unaligned.apk -I $DEPS/android.jar \
  --manifest $SRC/AndroidManifest.xml --java $OUT/gen \
  --min-sdk-version 28 --target-sdk-version 34 --auto-add-overlay \
  $OUT/res.zip

echo "[3/6] javac"
javac --release 11 -nowarn -cp $DEPS/android.jar -d $OUT/gen/classes \
  $(find $SRC/java $OUT/gen -name "*.java")

echo "[4/6] d8 (r8.jar)"
java -cp $DEPS/r8.jar com.android.tools.r8.D8 --release --min-api 28 \
  --output $OUT/dex $(find $OUT/gen/classes -name "*.class")

echo "[5/6] 打包 classes.dex"
python3 - "$OUT" <<'EOF'
import sys, zipfile
out = sys.argv[1]
with zipfile.ZipFile(f'{out}/app.unaligned.apk', 'a', zipfile.ZIP_STORED) as z:
    z.write(f'{out}/dex/classes.dex', 'classes.dex')
EOF

echo "[6/6] zipalign + 签名"
zipalign -f 4 $OUT/app.unaligned.apk $OUT/app.aligned.apk
if ! apksigner sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android \
     --out $OUT/LiquidGlassDemo.apk $OUT/app.aligned.apk 2>/dev/null; then
  echo "  (旧 keystore 密码不对，生成新 keystore)"
  rm -f debug.keystore
  keytool -genkeypair -keystore debug.keystore -alias demo -keyalg RSA -keysize 2048 \
    -validity 10000 -storepass android -keypass android -dname "CN=LiquidGlass Demo" >/dev/null 2>&1
  apksigner sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android \
    --out $OUT/LiquidGlassDemo.apk $OUT/app.aligned.apk
fi
apksigner verify --print-certs $OUT/LiquidGlassDemo.apk | head -3
echo "== 完成: $OUT/LiquidGlassDemo.apk ($(du -h $OUT/LiquidGlassDemo.apk | cut -f1)) =="
