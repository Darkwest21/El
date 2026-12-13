#!/bin/bash
# Nainstaluje testovaci APK a vyfoti hlavni obrazovky (tmavy i svetly motiv).
set -x
APK=app/build/outputs/apk/debug/app-debug.apk
PKG=cz.darkwest.ellie
mkdir -p screens
adb install -r "$APK"
adb shell settings put system time_12_24 24
shot() { sleep 3; adb exec-out screencap -p > "screens/$1.png"; }
start() { adb shell am force-stop $PKG; adb shell am start -W -n $PKG/.MainActivity "$@"; }
start --ez demo true --ei look 0; shot 01_hlavni_tmavy
start --ei look 0 --es screen new; shot 02_novy_zaznam
start --ei look 0 --es screen edit; shot 03_uprava_zaznamu
start --ei look 0 --es screen settings; shot 04_nastaveni
start --ei look 0 --es screen look; shot 05_vzhled_tmavy
start --ei look 2 --es screen look; shot 06_vzhled_svetly
start --ei look 2; shot 07_hlavni_svetly
start --ei look 1; shot 08_hlavni_fialovy
start --ei look 0 --es screen info; shot 09_info
start --ei look 0 --es screen bug; shot 10_hlaseni_chyby
ls -la screens
