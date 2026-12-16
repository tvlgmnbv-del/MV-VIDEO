#!/bin/bash
set -e
ROOT=~/workspace/central-build
SRC=~/workspace/apoio
SDK=$ROOT/android-sdk; BT=$SDK/build-tools/35.0.0
ANDROID_JAR=$SDK/platforms/android-35/android.jar
WORK=~/workspace/apoio/build
rm -rf "$WORK"; mkdir -p "$WORK"/{gen,classes,dex,compiled}
"$BT/aapt2" compile --dir "$SRC/src/main/res" -o "$WORK/compiled/res.zip"
sed 's|<manifest |<manifest package="com.vialaxia.apoio" |' "$SRC/src/main/AndroidManifest.xml" > "$WORK/AndroidManifest.xml"
"$BT/aapt2" link -I "$ANDROID_JAR" --manifest "$WORK/AndroidManifest.xml" -R "$WORK/compiled/res.zip" --auto-add-overlay --java "$WORK/gen" --min-sdk-version 24 --target-sdk-version 35 --version-code 1 --version-name 1.0.0 -o "$WORK/unsigned.apk"
find "$SRC/src/main/java" -name "*.java" > "$WORK/sources.txt"
find "$WORK/gen" -name "*.java" >> "$WORK/sources.txt"
javac -encoding UTF-8 -source 17 -target 17 -cp "$ANDROID_JAR" -d "$WORK/classes" @"$WORK/sources.txt"
cd "$WORK/classes" && jar --create --file "$WORK/app.jar" . && cd "$WORK"
java -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --release --min-api 24 --lib "$ANDROID_JAR" --output "$WORK/dex" "$WORK/app.jar"
python3 - "$WORK/unsigned.apk" "$WORK/dex" <<'PY'
import sys, zipfile, os, glob
with zipfile.ZipFile(sys.argv[1], "a", zipfile.ZIP_DEFLATED) as z:
    for d in sorted(glob.glob(os.path.join(sys.argv[2], "classes*.dex"))):
        z.write(d, os.path.basename(d))
PY
"$BT/zipalign" -f 4 "$WORK/unsigned.apk" "$WORK/aligned.apk"
mkdir -p ~/workspace/your_files
"$BT/apksigner" sign --ks "$ROOT/debug.keystore" --ks-pass pass:android --key-pass pass:android --out ~/workspace/your_files/apoio.apk "$WORK/aligned.apk"
"$BT/apksigner" verify --verbose ~/workspace/your_files/apoio.apk
"$BT/aapt2" dump badging ~/workspace/your_files/apoio.apk
ls -lh ~/workspace/your_files/apoio.apk; sha256sum ~/workspace/your_files/apoio.apk
echo BUILD_OK
