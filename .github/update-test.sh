#!/bin/bash
# Test aktualizace: stara verze -> zapis -> nova verze -> zapis tam musi byt.
set -x
PKG=cz.darkwest.ellie
mkdir -p screens
shot() { sleep 3; adb exec-out screencap -p > "screens/$1.png"; }
# klepne na prvek podle textu nebo popisu (z uiautomator dump)
tap() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null
  adb shell cat /sdcard/ui.xml > /tmp/ui.xml
  b=$(python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8').read()
key=sys.argv[1]
for m in re.finditer(r'<node [^>]*>', x):
    n=m.group(0)
    if f'text="{key}"' in n or f'content-desc="{key}"' in n or f'text="{key.upper()}"' in n:
        a=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]+)"',n).group(1))))
        print((a[0]+a[2])//2,(a[1]+a[3])//2); break
PY
)
  echo "tap $1 -> $b"
  [ -n "$b" ] && adb shell input tap $b
}
has() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb shell cat /sdcard/ui.xml | grep -q "$1"; }

adb install old.apk || exit 1
adb shell am start -W -n $PKG/.MainActivity
shot u1_stara_verze
tap "Lahvička"; sleep 2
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
