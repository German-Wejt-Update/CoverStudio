#!/bin/bash
# Cover Studio — сборка APK / APK build
#
# Нужно / Requirements:
#   JDK 17+ (javac, java, keytool)
#   ANDROID_JAR  — android.jar из Android SDK, platform 34 (platforms/android-34/android.jar)
#   D8_JAR       — jar с com.android.tools.r8.D8 (r8.jar из Android SDK build-tools или jadx-*-all.jar)
#   APKTOOL_JAR  — apktool 3.0.x
#   SIGNER_JAR   — uber-apk-signer 1.3.0
#   KEYSTORE, KS_ALIAS, KS_PASS — ваш ключ подписи / your signing key (в репозиторий НЕ кладётся)
#
# Пример / Example:
#   ANDROID_JAR=~/sdk/android.jar D8_JAR=~/tools/r8.jar APKTOOL_JAR=~/tools/apktool.jar \
#   SIGNER_JAR=~/tools/uber-apk-signer.jar KEYSTORE=~/keys/coverstudio.keystore \
#   KS_ALIAS=coverstudio KS_PASS=... ./build.sh
set -e
export JAVA_TOOL_OPTIONS=
cd "$(dirname "$0")"
for v in ANDROID_JAR D8_JAR APKTOOL_JAR SIGNER_JAR KEYSTORE KS_ALIAS KS_PASS; do
  [ -n "${!v}" ] || { echo "Не задано / not set: $v (см. начало build.sh)"; exit 1; }
done

rm -rf build && mkdir -p build/stub build/cls build/dex build/signed

# заглушка android.webkit.JavascriptInterface (нет в stub-jar) / annotation stub
javac --release 8 -nowarn -cp "$ANDROID_JAR" -d build/stub stubfix/src/android/webkit/*.java

if ! javac --release 8 -nowarn -encoding UTF-8 -cp "build/stub:$ANDROID_JAR" -d build/cls src/com/coverstudio/*.java > build/javac.log 2>&1; then
  grep -v "^Picked" build/javac.log; echo "BUILD FAILED: javac errors"; exit 1
fi

JDK_HOME="${JAVA_HOME:-$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")}"
java -cp "$D8_JAR" com.android.tools.r8.D8 --release --min-api 26 --lib "$ANDROID_JAR" --lib "$JDK_HOME" \
  --output build/dex $(find build/cls -name '*.class')

java -jar "$APKTOOL_JAR" b proj -o build/unsigned.apk >/dev/null
rm -rf proj/build
(cd build/dex && zip -q ../unsigned.apk classes.dex)

java -jar "$SIGNER_JAR" -a build/unsigned.apk -o build/signed \
  --ks "$KEYSTORE" --ksAlias "$KS_ALIAS" --ksPass "$KS_PASS" --ksKeyPass "$KS_PASS" >/dev/null

VER=$(sed -n 's/.*versionName="\([^"]*\)".*/\1/p' proj/AndroidManifest.xml)
cp build/signed/*.apk "build/CoverStudio_${VER}.apk"
echo "OK: build/CoverStudio_${VER}.apk"
