#!/usr/bin/env bash
# Kullanım: emulator.sh arac|telefon  — gerçek Android'de kurar, dokunur, eşitler, görüntü alır.
set -euxo pipefail
export ANDROID_AVD_HOME=$PWD/build/avd; mkdir -p "$ANDROID_AVD_HOME"
MODE=$1; PKG=tr.muzikesitle; SHOTS=$PWD/shots; mkdir -p "$SHOTS" build/t
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$(ls -d "$ANDROID_HOME"/cmdline-tools/*/bin | tail -1):$PATH"
if [ "$MODE" = arac ]; then IMG="system-images;android-31;default;x86_64"; W=1280 H=800 D=160
else IMG="system-images;android-35;google_apis;x86_64"; W=1080 H=2340 D=420; fi
sdkmanager "$IMG" >/dev/null
echo no | avdmanager create avd -n t -k "$IMG" --force
CFG=$ANDROID_AVD_HOME/t.avd/config.ini
sed -i '/hw.lcd/d;/hw.initialOrientation/d;/hw.ramSize/d;/hw.keyboard=/d' "$CFG"
printf 'hw.lcd.width=%s\nhw.lcd.height=%s\nhw.lcd.density=%s\nhw.ramSize=3072\nhw.keyboard=yes\n' $W $H $D >> "$CFG"
emulator -avd t -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect >build/emu.log 2>&1 &
timeout 400 bash -c 'adb wait-for-device; until [ "$(adb shell getprop sys.boot_completed | tr -d "\r")" = 1 ]; do sleep 3; done'
adb shell input keyevent 82; adb shell settings put global hide_error_dialogs 1; sleep 15
javac -encoding UTF-8 -d build/t src/tr/muzikesitle/core/*.java test/tr/muzikesitle/core/*.java
trap 'adb exec-out screencap -p > "$SHOTS/$MODE-son.png" || true; adb logcat -d | grep -E "AndroidRuntime|muzikesitle" | tail -60 > "$SHOTS/$MODE-log.txt" || true; adb emu kill || true' EXIT

shot() { sleep "${2:-2}"; adb exec-out screencap -p > "$SHOTS/$MODE-$1.png"; }
tap() { # görünen metne ya da açıklamaya dokunur
  for i in ${DENEME:-1 2 3 4 5 6}; do
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
    adb shell cat /sdcard/ui.xml > build/ui.xml || true
    XY=$(python3 - "$1" <<'P'
import sys,re
try: s=open('build/ui.xml',encoding='utf-8').read()
except Exception: s=''
for n in re.findall(r'<node[^>]*>',s):
    q=sys.argv[1]; q='[^"]*'+re.escape(q[1:])+'[^"]*' if q[0]=='~' else re.escape(q)
    if any(re.search(k+'="'+q+'"',n,re.I) for k in('text','content-desc')):
        a,b,c,d=map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n).groups());print((a+c)//2,(b+d)//2);break
P
)
    if [ -n "$XY" ]; then adb shell input tap $XY; return; fi
    [ $i -ge 2 ] && adb shell input swipe $((W*3/4)) $((H*3/4)) $((W*3/4)) $((H*2/5)) 600
    sleep 2
  done
  echo "bulunamadı: $1"; return 1
}
rm -rf pc; mkdir -p "pc/Şebnem Ferah"
head -c 9000000 /dev/urandom > "pc/Şebnem Ferah/Çığlık - ığüşöç.mp3"
head -c 180000000 /dev/urandom > "pc/uzun.flac"; head -c 5000 /dev/urandom > pc/ortak.mp3; head -c 700 /dev/urandom > "pc/Şebnem Ferah/cover.jpg"; echo "[00:01.00]söz" > "pc/01 - Yıldızlar.lrc"
ses() { # dosya süre kalite parça sanatçı
  ffmpeg -v error -y -f lavfi -i "sine=frequency=440:duration=$2" -b:a "$3" -metadata title="$4" -metadata artist="$5" "$1" </dev/null; }
ses "pc/01 - Yıldızlar.mp3" 60 192k "Yıldızların Altında" "Deneme Grubu"
ses "pc/konser.mp3" 80 128k "Yıldızların Altında" "Deneme Grubu"
ses "pc/baska ad.mp3" 70 192k "Kırmızı Araba" "Deneme Grubu"
ffmpeg -v error -y -f lavfi -i sine=frequency=300:duration=50 -metadata title='Uzun Yol' -metadata artist='Deneme Grubu' 'pc/Uzun Yol.flac' </dev/null
printf '#EXTM3U\n/storage/emulated/0/Music/baska ad.mp3\nkonser.mp3\nUzun Yol.flac\n' > pc/Listem.m3u8
printf '01 - Yıldızlar.mp3\tYıldızların Altında\tDeneme Grubu\t60000\nkonser.mp3\tYıldızların Altında\tDeneme Grubu\t80000\nbaska ad.mp3\tKırmızı Araba\tDeneme Grubu\t70000\nUzun Yol.flac\tUzun Yol\tDeneme Grubu\t50000\n' > build/pc.tsv

surum() { # yerel güncelleme sunucusuna bakan deneme derlemesi: kod ad çıktı
  rm -rf build/k; mkdir -p build/k; cp -r src res AndroidManifest.xml build.sh imza.jks build/k/
  sed -i 's#https://github[^"]*#http://10.0.2.2:8000/#' build/k/src/tr/muzikesitle/Updater.java
  sed -i "s/versionCode=\"[0-9]*\"/versionCode=\"$1\"/; s/versionName=\"[^\"]*\"/versionName=\"$2\"/; s/<application/<application android:usesCleartextTraffic=\"true\"/" build/k/AndroidManifest.xml
  build/k/build.sh >/dev/null; mkdir -p "$(dirname "$3")"; cp build/k/MuzikEsitle.apk "$3"; }
surum 10 1.9 build/a.apk; surum 99 9.9 build/www/yeni.apk
printf '{"versionCode":99,"versionName":"9.9","apk":"yeni.apk","sha256":"%s","notes":"Deneme notu.","notesEn":"Test note."}' "$(sha256sum build/www/yeni.apk | cut -d' ' -f1)" > build/www/surum.json
adb install -r build/a.apk
adb shell appops set $PKG REQUEST_INSTALL_PACKAGES allow
adb shell mkdir -p /sdcard/Music/Rock /sdcard/Music/Türkçe /sdcard/Download
if [ "$MODE" = arac ]; then
  head -c 777 /dev/urandom > build/ortak.mp3; adb push build/ortak.mp3 /sdcard/Music/ortak.mp3
  head -c 555 /dev/urandom > build/arac.mp3; adb push build/arac.mp3 /sdcard/Music/Rock/arac.mp3
  ses "build/Deneme Grubu - Yildizlarin Altinda.mp3" 60 96k "" ""; adb push "build/Deneme Grubu - Yildizlarin Altinda.mp3" /sdcard/Music/Rock/
  ses build/yol.mp3 50 96k "Uzun Yol" "Deneme Grubu"; adb push build/yol.mp3 /sdcard/Music/Rock/
  ses build/k.m4a 70 96k "Kırmızı Araba" "Deneme Grubu"; adb push build/k.m4a /sdcard/Download/k.m4a
  adb shell content call --method scan_volume --uri content://media --arg external_primary; sleep 5
  adb shell content query --uri content://media/external/audio/media --projection _data:title:artist:duration || true
  adb shell svc wifi enable; sleep 8; adb shell ip route; adb shell dumpsys connectivity | grep -i 'WIFI' | head -3 || true
  adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n $PKG/.MainActivity; shot 1-cihaz 4
  tap "Car head unit"; shot 2-izin 3
  tap Continue; shot 2-izin2 3; tap Allow; shot 3-klasor 4
  tap "Parent folder"; shot 4-ust
  tap Music; tap "Select this folder"; shot 5-bekliyor 4
  tap Settings; shot 5-ayarlar; tap Back
  java -cp build/t tr.muzikesitle.core.Cli serve pc build/pc.tsv > build/serve.txt & S=$!
  sleep 6; shot 6-onizleme; cat build/serve.txt; tap "~Copy 5 songs"
  for i in $(seq 1 12); do shot 6-kopya-$i 0; done
  timeout 180 tail --pid=$S -f /dev/null; cat build/serve.txt; grep -q 'bitti 3 2 2 0 3' build/serve.txt; grep -q 'onay bekleniyor' build/serve.txt
  shot 7-bitti 3
  rm -rf got; adb pull /sdcard/Music got
  cmp "pc/uzun.flac" got/uzun.flac; cmp "pc/Şebnem Ferah/Çığlık - ığüşöç.mp3" "got/Şebnem Ferah/Çığlık - ığüşöç.mp3"
  cmp pc/konser.mp3 got/konser.mp3
  cmp build/ortak.mp3 got/ortak.mp3; cmp build/arac.mp3 got/Rock/arac.mp3
  find got -type f; test ! -e got/.muzikesitle
  test "$(find got -type f -not -path '*/.*' | wc -l)" = 10
  cmp "pc/Uzun Yol.flac" "got/Rock/Uzun Yol.flac"; test ! -e got/Rock/yol.mp3; test -e "got/Rock/01 - Yıldızlar.lrc"; test ! -e "got/Rock/Deneme Grubu - Yildizlarin Altinda.mp3"
  cat got/Listem.m3u8; grep -qx "Rock/Uzun Yol.flac" got/Listem.m3u8; grep -qx "/storage/emulated/0/Download/k.m4a" got/Listem.m3u8
else
  adb push pc/. /sdcard/Music/; adb shell content call --method scan_volume --uri content://media --arg external_primary; sleep 5; adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n $PKG/.MainActivity; shot 1-cihaz 4
  tap Phone; shot 2-izin 3
  tap Continue; shot 2-izin2 3; tap Allow; shot 2-izin3 3; DENEME="1 1 1" tap Allow; shot 3-klasor 3
  tap "Select this folder"; shot 4-hazir 4
  tap SYNC; shot 5-bekliyor 3; adb shell cmd statusbar expand-notifications; shot 5-bildirim 3; adb shell cmd statusbar collapse; sleep 1
  adb forward tcp:47321 tcp:47321; rm -rf car; mkdir car; cp pc/ortak.mp3 car/
  java -cp build/t tr.muzikesitle.core.Cli pull car > build/pull.txt & S=$!
  for i in 1 2 3 4 5 6; do shot 6-gonder-$i 0; done
  wait $S; cat build/pull.txt; grep -q 'bitti 6 0 1 0 3' build/pull.txt; grep -qx 'baska ad.mp3' car/Listem.m3u8
  diff -r -x Listem.m3u8 pc car; shot 7-bitti 3
fi
python3 -m http.server 8000 -d build/www >/dev/null 2>&1 & sleep 1
if [ "$MODE" = telefon ]; then
  tap Settings; shot 8-ayarlar; tap "High quality"; tap "Recent syncs"; tap "~added"; shot 8-gecmis; tap Back
  tap Language; shot 9-dil; tap Türkçe; shot 9-dil-tr 3; tap Geri; shot 9-ayarlar; tap Geri; shot 9-ev 3
  adb root; sleep 4; adb shell cmd wifi start-softap Deneme wpa2 deneme1234 || true
  sleep 8; adb shell dumpsys activity broadcasts | grep -A3 'WIFI_AP_STATE_CHANGED' | head -8 || true; shot 9-hotspot-acik; adb shell cmd wifi stop-softap || true; shot 9-hotspot-kapali 6
else
  tap Settings; tap Language; shot 9-dil; tap Türkçe; shot 9-dil-tr 3; tap Geri; shot 9-ayarlar; tap Geri; shot 9-ev 3
  adb shell svc wifi disable; shot 9-wifi-kapali 5; adb shell svc wifi enable; shot 9-wifi-acik 12
fi
tap Ayarlar; tap "Uygulama güncellemeleri"; shot 9-guncelleme 4
tap "İndir ve kur"; shot 9-kurulum 6
DENEME="1 1 1 1" tap Update
sleep 12; adb shell dumpsys package $PKG | grep -m1 versionCode | tee build/v.txt; grep -q versionCode=99 build/v.txt
adb shell input keyevent HOME; sleep 2; adb shell input swipe $((W/2)) $((H*4/5)) $((W/2)) $((H/5)) 300; shot 9-simge 3
echo "EMULATOR TAMAM: $MODE"
