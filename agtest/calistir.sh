#!/usr/bin/env bash
set -uxo pipefail
export ANDROID_AVD_HOME=/tmp/avd; mkdir -p /tmp/avd shots
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$(ls -d "$ANDROID_HOME"/cmdline-tools/*/bin | tail -1):$PATH"
chmod +x agtest/*.sh; agtest/derle.sh a 34 /tmp/a.apk; agtest/derle.sh b 29 /tmp/b29.apk; agtest/derle.sh b 36 /tmp/b36.apk; ls -l /tmp/*.apk
kur() { sdkmanager "$2" >/dev/null; echo no | avdmanager create avd -n $1 -k "$2" --force >/dev/null; sed -i '/hw.ramSize/d' /tmp/avd/$1.avd/config.ini; echo hw.ramSize=2560 >> /tmp/avd/$1.avd/config.ini; }
kur arac "system-images;android-31;default;x86_64"; kur telefon "system-images;android-35;google_apis;x86_64"
emulator -version | head -2
A="adb -s emulator-5554"; T="adb -s emulator-5556"
emulator -avd arac -port 5554 -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect >/tmp/e1.log 2>&1 &
sleep 25
emulator -avd telefon -port 5556 -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect >/tmp/e2.log 2>&1 &
for D in "$A" "$T"; do timeout 420 bash -c "$D wait-for-device; until [ \"\$($D shell getprop sys.boot_completed | tr -d '\r')\" = 1 ]; do sleep 3; done"; $D root; sleep 4; $D wait-for-device; $D shell settings put global hide_error_dialogs 1; done
sleep 20; grep -iE 'wifi|netsim' /tmp/e1.log /tmp/e2.log | head -20
echo "##### ARAC HOTSPOT"
$A shell cmd wifi start-softap AracAP wpa2 arac12345 -b 2 || $A shell cmd wifi start-softap AracAP wpa2 arac12345; sleep 8
$A shell ip -4 addr | grep -E 'inet |^[0-9]'
$T shell svc wifi enable; for i in 1 2 3; do $T shell cmd wifi start-scan; sleep 6; done; $T shell cmd wifi list-scan-results
$T install /tmp/a.apk; $T install /tmp/b29.apk
dokun() { $T shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; $T shell cat /sdcard/u.xml > /tmp/u.xml; XY=$(python3 - "$1" <<'P'
import re,sys
s=open('/tmp/u.xml',encoding='utf-8',errors='ignore').read()
for n in re.findall(r'<node[^>]*>',s):
    if re.search('text="'+re.escape(sys.argv[1])+'"',n,re.I):
        a,b,c,d=map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n).groups());print((a+c)//2,(b+d)//2);break
P
); [ -n "$XY" ] && $T shell input tap $XY; }
dene() { # ad ssid sifre
  echo "##### SENARYO $1"; $T logcat -c
  $T shell am force-stop ag.a; $T shell cmd wifi list-networks; for i in $($T shell cmd wifi list-networks | awk 'NR>1{print $1}' | sort -u); do $T shell cmd wifi forget-network $i; done; sleep 6
  $T shell am start -n ag.a/.Main --es ssid "$2" ${3:+--es pass "$3"}; for i in 1 2 3 4 5 6; do sleep 5; dokun Connect && break; done; $T exec-out screencap -p > shots/$1.png
  sleep 15; $T logcat -d -s AGTEST; $T shell ip -4 addr show | grep -E 'wlan|p2p' ; $T shell ip rule | head -30; }
bsina() { # ip apk
  $T install -r /tmp/$2.apk >/dev/null || { $T uninstall ag.b; $T install /tmp/$2.apk; }; $T logcat -c; $T shell am force-stop ag.b; $T shell am start -n ag.b/.Main --es ip $1; sleep 6; }
bitir() { sleep 14; echo "--- $1"; $T logcat -d -s AGTEST | cut -c1-420; }
if $T shell cmd wifi list-scan-results | grep -q AracAP; then
  dene arac AracAP arac12345
  AIP=$($A shell ip -4 addr | grep -oE 'inet (192|10\.[^0]|172)[0-9.]*' | awk '{print $2}' | head -1); TIP=$($T shell ip -4 addr show | grep -A1 -E 'wlan' | grep -oE 'inet [0-9.]+' | awk '{print $2}' | tail -1); echo "arac=$AIP telefon=$TIP"
  head -c 5000000 /dev/zero > /tmp/v; $A push /tmp/v /data/local/tmp/v; $A shell "toybox nc -L -p 47400 cat /data/local/tmp/v" & 
  for v in b29 b36; do bsina $AIP $v; echo "##### ARAC -> TELEFON"; $A shell "echo ARACTAN | toybox nc -w 4 $TIP 47321"; bitir "$v arac agi"; done
fi
echo "##### yedek: sanal yonlendirici"
python3 -c "
import socket,threading
s=socket.socket();s.setsockopt(1,2,1);s.bind(('127.0.0.1',47400));s.listen(9)
while 1:
    c,_=s.accept();c.sendall(bytes(5000000));c.close()" &
dene yonlendirici AndroidWifi ""
for v in b29 b36; do bsina 10.0.2.2 $v; bitir "$v yonlendirici"; done
echo "##### BITTI"; adb devices; $A emu kill; $T emu kill
