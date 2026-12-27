#!/usr/bin/env bash
# derle.sh a|b hedefSdk çıktı
set -euo pipefail
BT=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1); JAR=$(ls "$ANDROID_HOME"/platforms/android-*/android.jar | sort -V | tail -1)
O=$(mktemp -d); mkdir -p $O/c $O/d
cat > $O/AndroidManifest.xml <<M
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="ag.$1" android:versionCode="1">
<uses-sdk android:minSdkVersion="29" android:targetSdkVersion="$2"/>
<uses-permission android:name="android.permission.INTERNET"/><uses-permission android:name="android.permission.ACCESS_NETWORK_STATE"/>
<uses-permission android:name="android.permission.ACCESS_WIFI_STATE"/><uses-permission android:name="android.permission.CHANGE_WIFI_STATE"/><uses-permission android:name="android.permission.CHANGE_NETWORK_STATE"/>
<application android:label="ag$1"><activity android:name=".Main" android:exported="true"/></application></manifest>
M
"$BT/aapt2" link -I "$JAR" --manifest $O/AndroidManifest.xml -o $O/x.apk
javac -encoding UTF-8 -source 8 -target 8 -Xlint:none -nowarn -bootclasspath "$BT/core-lambda-stubs.jar:$JAR" -d $O/c agtest/$1/Main.java
"$BT/d8" --release --min-api 29 --lib "$JAR" --output $O/d $(find $O/c -name '*.class'); (cd $O/d; zip -q ../x.apk classes.dex)
"$BT/zipalign" -f 4 $O/x.apk $O/y.apk
[ -f /tmp/k.jks ] || keytool -genkeypair -keystore /tmp/k.jks -storepass 123456 -alias a -keyalg EC -groupname secp256r1 -dname CN=t 2>/dev/null
"$BT/apksigner" sign --ks /tmp/k.jks --ks-pass pass:123456 --out "$3" $O/y.apk
