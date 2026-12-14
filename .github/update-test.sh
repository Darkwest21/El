#!/bin/bash
# Test aktualizace: stara verze -> zapis -> nova verze -> zapis tam musi byt.
set -x
PKG=cz.darkwest.ellie
mkdir -p screens
shot() { sleep 3; adb exec-out screencap -p > "screens/$1.png"; }
# klepne na prvek podle textu nebo popisu (z uiautomator dump)
dump() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml > /tmp/ui.xml 2>/dev/null
}
find_xy() {
  python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
key=sys.argv[1]
for m in re.finditer(r'<node [^>]*>', x):
    n=m.group(0)
    if f'text="{key}"' in n or f'content-desc="{key}"' in n or f'text="{key.upper()}"' in n:
        a=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]+)"',n).group(1))))
        print((a[0]+a[2])//2,(a[1]+a[3])//2); break
PY
}
# zavre systemove dialogy "nereaguje" (ANR), ktere na emulatoru obcas vyskoci
clear_dialogs() {
  for k in 1 2 3; do
    dump
    grep -q "isn't responding\|nereaguje\|keeps stopping" /tmp/ui.xml || return 0
    xy=$(find_xy "Wait"); [ -z "$xy" ] && xy=$(find_xy "Close app")
    echo "zaviram systemovy dialog -> $xy"
    [ -n "$xy" ] && adb shell input tap $xy || adb shell input keyevent KEYCODE_BACK
    sleep 2
  done
}
tap() {
  for k in 1 2 3 4 5; do
    clear_dialogs
    dump
    b=$(find_xy "$1")
    echo "tap $1 -> $b"
    if [ -n "$b" ]; then adb shell input tap $b; return 0; fi
    sleep 3
  done
  head -c 3000 /tmp/ui.xml; echo
  return 1
}
has() { clear_dialogs; dump; grep -q "$1" /tmp/ui.xml; }

# pockat, az se system uklidni, a vypnout ANR dialogy
adb shell settings put global hide_error_dialogs 1
adb shell settings put global anr_show_background 0
sleep 30
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
clear_dialogs

adb install old.apk || exit 1
adb shell am start -W -n $PKG/.MainActivity
shot u1_stara_verze
# okno pro zapis se nekdy hned po spusteni neotevre: zkusit znovu
for k in 1 2 3; do
  sleep 3
  tap "Lahvička"; sleep 3
  has "Uložit" && break
done
adb shell input text "123ml-test"
sleep 1
tap "Uložit"; sleep 2
shot u2_stara_verze_se_zapisem
has "123ml-test" || { echo "Zapis ve stare verzi se nepodarilo pridat"; exit 1; }

adb install -r new.apk || exit 1
adb shell am start -W -n $PKG/.MainActivity
shot u3_po_aktualizaci
if has "123ml-test"; then echo "OK: zapis po aktualizaci zustal" | tee screens/vysledek.txt; else echo "CHYBA: zapis po aktualizaci zmizel" | tee screens/vysledek.txt; exit 1; fi

# druha aktualizace (nova -> nova) a restart
adb shell am force-stop $PKG
adb install -r new.apk
adb shell am start -W -n $PKG/.MainActivity
shot u4_po_druhe_aktualizaci
has "123ml-test" || { echo "CHYBA po druhe aktualizaci" | tee -a screens/vysledek.txt; exit 1; }
adb shell ls -la /sdcard/Download/Ellie/ | tee -a screens/vysledek.txt
