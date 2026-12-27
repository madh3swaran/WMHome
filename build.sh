#!/data/data/com.termux/files/usr/bin/bash
set -e
ANDROID_JAR="${ANDROID_JAR:-$PREFIX/share/aapt/android.jar}"
mkdir -p libs/arm64-v8a build/gen build/classes build/dex build/native/lib/arm64-v8a dist

aarch64-linux-android-clang++ -std=c++17 -shared -fPIC -O3 -march=armv8.1-a \
  -static-libstdc++ -Wl,-z,max-page-size=16384 \
  jni/wm_engine.cpp -o libs/arm64-v8a/libwm_engine.so -lm
cp libs/arm64-v8a/libwm_engine.so build/native/lib/arm64-v8a/

aapt2 compile --dir res -o build/res.zip
aapt2 link --manifest AndroidManifest.xml -I "$ANDROID_JAR" --java build/gen --auto-add-overlay -o build/app-unsigned.apk build/res.zip
find src build/gen -name "*.java" > build/sources.txt
javac -source 11 -target 11 -encoding UTF-8 -classpath "$ANDROID_JAR" -d build/classes @build/sources.txt
javac -source 11 -target 11 -encoding UTF-8 -d build/classes tools/ZipAlign.java
d8 --min-api 24 --lib "$ANDROID_JAR" --output build/dex $(find build/classes/com -name "*.class")
(cd build/dex && jar uf ../app-unsigned.apk classes.dex)
(cd build/native && jar uf ../app-unsigned.apk lib/arm64-v8a/libwm_engine.so)
java -cp build/classes ZipAlign build/app-unsigned.apk build/app-aligned.apk
apksigner sign --ks tools/debug.keystore --ks-pass pass:android --key-pass pass:android --ks-key-alias androiddebugkey --out dist/WMHome-Build2.apk build/app-aligned.apk
echo "Built dist/WMHome-Build2.apk"
