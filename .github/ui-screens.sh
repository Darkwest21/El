#!/bin/bash
# Nainstaluje testovaci APK a vyfoti hlavni obrazovky (tmavy i svetly motiv).
set -x
APK=app/build/outputs/apk/debug/app-debug.apk
PKG=cz.darkwest.ellie
mkdir -p screens
adb shell settings put global hide_error_dialogs 1
sleep 30
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null
adb install -r "$APK"
adb shell settings put system time_12_24 24
shot() { sleep 3; adb exec-out screencap -p > "screens/$1.png"; }
start() { adb shell am force-stop $PKG; adb shell am start -W -n $PKG/.MainActivity "$@"; }
start --ez demo true --ei look 0; shot 01_hlavni_tmavy
adb logcat -c
start --ei look 0 --es screen new; shot 02_novy_zaznam
adb logcat -d -b crash > screens/crash.txt
start --ei look 0 --es screen edit; shot 03_uprava_zaznamu
start --ei look 0 --es screen settings; shot 04_nastaveni
start --ei look 0 --es screen look; shot 05_vzhled_tmavy
start --ei look 2 --es screen look; shot 06_vzhled_svetly
start --ei look 2; shot 07_hlavni_svetly
start --ei look 1; shot 08_hlavni_fialovy
start --ei look 0 --es screen info; shot 09_info
start --ei look 0 --es screen bug; shot 10_hlaseni_chyby
start --ei look 0 --es screen temp; shot 11_graf_teploty
start --ei look 0 --es screen icons; shot 12_vyber_ikonek
start --ei look 0 --ez extras true; shot 13_vsechny_ikonky
start --ei look 0 --ez night true; shot 14_nocni_rezim
start --ez night false --ez extras false --ei look 0; sleep 2
# smazani tahem: najde radek "hodně" a odtahne ho doleva
adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb shell cat /sdcard/ui.xml > /tmp/ui.xml
Y=$(python3 -c "
import re
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
m=re.search(r'text=\"hodně\"[^>]*bounds=\"\[\d+,(\d+)\]\[\d+,(\d+)\]',x)
print((int(m.group(1))+int(m.group(2)))//2 if m else '')")
echo "radek hodne y=$Y"
[ -n "$Y" ] && adb shell input swipe 900 $Y 100 $Y 250
sleep 1; adb exec-out screencap -p > screens/15_smazano_zpet.png
adb logcat -d -b crash >> screens/crash.txt
ls -la screens
if grep -q "FATAL EXCEPTION" screens/crash.txt; then echo "APLIKACE SPADLA"; cat screens/crash.txt | head -40; exit 1; fi
