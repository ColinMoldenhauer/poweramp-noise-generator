#!/bin/sh
# Needs (Ubuntu/Debian): default-jdk aapt apksigner zipalign dalvik-exchange android-sdk-platform-23
set -e
cd "$(dirname "$0")"
JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf build && mkdir -p build/stubs build/classes build/gen
# VERSION_NAME / VERSION_CODE (set by CI from the tag) override the manifest values
cp AndroidManifest.xml build/AndroidManifest.xml
[ -z "$VERSION_NAME" ] || sed -i "s/android:versionName=\"[^\"]*\"/android:versionName=\"$VERSION_NAME\"/" build/AndroidManifest.xml
[ -z "$VERSION_CODE" ] || sed -i "s/android:versionCode=\"[^\"]*\"/android:versionCode=\"$VERSION_CODE\"/" build/AndroidManifest.xml
aapt package -f -m -M build/AndroidManifest.xml -S res -I "$JAR" -J build/gen
javac -nowarn --release 8 -cp "$JAR" -d build/stubs stubs/android/os/*.java
javac -nowarn --release 8 -cp "build/stubs:$JAR" -d build/classes src/at/colin/noise/*.java build/gen/at/colin/noise/R.java
dalvik-exchange --dex --min-sdk-version=26 --output=build/classes.dex build/classes
aapt package -f -M build/AndroidManifest.xml -S res -A assets -I "$JAR" --min-sdk-version 26 --target-sdk-version 34 -0 arsc -F build/unsigned.apk
(cd build && aapt add unsigned.apk classes.dex >/dev/null)
zipalign -f 4 build/unsigned.apk build/aligned.apk
[ -f debug.keystore ] || keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
  -alias debug -keyalg RSA -keysize 2048 -validity 10000 -dname CN=debug
apksigner sign --ks debug.keystore --ks-pass pass:android --out noise-generator.apk build/aligned.apk
