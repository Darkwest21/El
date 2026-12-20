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
tapt() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb shell cat /sdcard/ui.xml > /tmp/ui.xml
  XY=$(python3 -c "
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
m=re.search(r'(?:text|content-desc)=\"'+sys.argv[1]+r'\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]',x,re.I)
print((int(m.group(1))+int(m.group(3)))//2,(int(m.group(2))+int(m.group(4)))//2) if m else print('')" "$1")
  echo "tap $1 -> $XY"; [ -n "$XY" ] && adb shell input tap $XY; }
start --ez demo true --ei look 0; shot 01_hlavni_tmavy
adb logcat -c
start --ei look 0 --es screen new; shot 02_novy_zaznam
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
start --ei look 0 --es screen med_new; sleep 1; adb shell input text "Paralen"; tapt "Jednotka část"; sleep 1; tapt "Více"; tapt "Více"; sleep 1; tapt "Opakovat a připomenout každých"; adb shell input keyevent KEYCODE_BACK; sleep 1; shot 02b_novy_lek
tapt "Uložit"; sleep 1; shot 02c_lek_ulozen
start --ei look 0 --es screen med_new; sleep 1; adb shell input text "Sirup"; adb shell input keyevent KEYCODE_BACK; sleep 1; tapt "Jednotka ml"; sleep 1; tapt "Více"; sleep 1; shot 02b2_lek_ml
tapt "Jednotka kapky"; sleep 1; shot 02b3_lek_kapky
tapt "Upravit dávku"; sleep 1; shot 02b4_davka_zadat; adb shell input text "12"; tapt "OK"; sleep 1; shot 02b5_davka_12
tapt "Uložit"; sleep 1; shot 02b6_kapky_ulozeno
start --ei look 0 --es screen med_new; sleep 2; adb shell input keyevent KEYCODE_BACK; sleep 1; tapt "Nastavená opakování"; sleep 2; shot 02c2_nastavene
tapt "💊  Paralen · 1/4"; sleep 2; shot 02c3_nastavene_uprava
adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 1
start --ei look 0 --es screen medtest; sleep 3; shot 02e_lek_zpetne
tapt "Zvuk upozornění zapnutý"; sleep 1; shot 02e1_zvuk_vypnut
sleep 3; tapt "Zvuk upozornění vypnutý"; sleep 1
start --ei look 0 --es screen med_new; sleep 2; adb shell input keyevent KEYCODE_BACK; sleep 1; tapt "Nastavená opakování"; sleep 2
XY=$(adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb shell cat /sdcard/ui.xml > /tmp/ui.xml; python3 -c "
import re
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
m=re.search(r'text=\"[^\"]*Doxyhexal[^\"]*\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]',x)
print((int(m.group(1))+int(m.group(3)))//2,(int(m.group(2))+int(m.group(4)))//2) if m else print('')")
echo "tap Doxyhexal -> $XY"; [ -n "$XY" ] && adb shell input tap $XY; sleep 2; shot 02e2_uprava_opakovani
tapt "Ukončit"; sleep 2; adb shell input keyevent KEYCODE_BACK; sleep 1; shot 02e3_po_ukonceni
adb shell cmd statusbar expand-notifications; sleep 2; shot 02f_upozorneni
adb shell cmd statusbar collapse; sleep 1
start --ei look 0; sleep 2; tapt "Další profil"; sleep 2; shot 02g_dalsi_profil
tapt "Profil"; sleep 2; shot 02d_profily
adb shell input keyevent KEYCODE_BACK
sleep 1; tapt "Předchozí profil"; sleep 2
start --ei look 0 --es screen notif; sleep 3; shot 02h_nastaveni_upozorneni
start --ei look 0 --es screen settings; sleep 1; tapt 'Synchronizace [^"]*'; sleep 2; shot 02i_sync
tapt "Ukázat kód tohoto telefonu"; sleep 2; shot 02i2_sync_kod
tapt "Hotovo"; sleep 2; tapt 'Synchronizace [^"]*'; sleep 2; shot 02i3_sync_sparovano
tapt "Zrušit spárování"; sleep 1; tapt "Zrušit spárování"; sleep 2
tapt 'Synchronizace [^"]*'; sleep 2; tapt "Zadat kód z druhého telefonu"; sleep 2; shot 02i4_sync_zadat
adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 1
adb logcat -d -b crash > screens/crash.txt
start --ei look 0 --es screen edit; shot 03_uprava_zaznamu
start --ei look 0 --es screen settings; shot 04_nastaveni
start --ei look 0 --es screen look; shot 05_vzhled_tmavy
start --ei look 2 --es screen look; shot 06_vzhled_svetly
start --ei look 2 --es screen settings; shot 06b_nastaveni_svetle
start --ei look 2; shot 07_hlavni_svetly
start --ei look 1; shot 08_hlavni_fialovy
start --ei look 0 --es screen info; shot 09_info
start --ei look 0 --es screen bug; shot 10_hlaseni_chyby
start --ei look 0 --es screen temp; shot 11_graf_teploty
tapt "Předchozí"; sleep 1; shot 11b_graf_teploty_minuly_tyden
start --ei look 0 --es screen icons; shot 12_vyber_ikonek
# presunout posledni radek nahoru dlouhym tazenim
adb shell input draganddrop 540 1500 540 500 1500 || adb shell input swipe 540 1500 540 500 2500
sleep 1; shot 12b_ikonky_presun
start --ei look 0 --ez extras true; shot 13_vsechny_ikonky
start --ei look 0 --ez night true; shot 14_nocni_rezim
start --ei look 0 --ez night true --es screen settings; shot 14b_nastaveni_nocni
start --ez night false --ez extras false --ei look 0; sleep 2
start --ei look 0 --es screen food; shot 16_graf_jidla
adb logcat -c; tapt "Další graf"; sleep 2; shot 16x_graf_dalsi_teplota
adb logcat -d | grep -iE "ActivityTaskManager|ellie|AndroidRuntime" | tail -30 || true
adb shell dumpsys activity activities | grep -iE "topResumed|ResumedActivity" | head -5 || true
tapt "Další graf"; sleep 2; shot 16y_graf_dalsi_leky
tapt "Předchozí graf"; sleep 2; adb shell input keyevent KEYCODE_BACK; sleep 1
start --ei look 0 --es screen settings; sleep 1; tapt "Grafy"; sleep 2; shot 16z_grafy_pamatuje_teplotu
adb shell input keyevent KEYCODE_BACK; sleep 1
start --ei look 2 --es screen food; sleep 1; shot 16w_graf_svetly
tapt "Měsíc"; sleep 1; shot 16b_graf_jidla_mesic
tapt "Předchozí"; sleep 1; shot 16c_graf_jidla_minuly_mesic
# import: vzorek poznamek do soukrome slozky aplikace (debug)
adb push .github/import-sample.txt /data/local/tmp/import.txt
adb shell "run-as cz.darkwest.ellie mkdir -p files"
adb shell "cat /data/local/tmp/import.txt | run-as cz.darkwest.ellie sh -c 'cat > files/import.txt'"
adb shell "run-as cz.darkwest.ellie ls -la files" 
start --ei look 0 --es screen import; sleep 2; shot 17_import_nahled
sleep 2; for k in 1 2 3; do adb shell input swipe 540 2000 540 400 500; sleep 1; done; shot 18_import_nahled_dole
# klepnout na Importovat (az se posouvani zastavi)
sleep 3
adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb shell cat /sdcard/ui.xml > /tmp/ui.xml
XY=$(python3 -c "
import re
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
m=re.search(r'text=\"Importovat [^\"]*\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]',x)
print((int(m.group(1))+int(m.group(3)))//2,(int(m.group(2))+int(m.group(4)))//2) if m else print('')")
echo "importovat -> $XY"
[ -n "$XY" ] && adb shell input tap $XY
sleep 3
adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb shell cat /sdcard/ui.xml > /tmp/ui.xml
if grep -q 'text="Importovat ' /tmp/ui.xml; then echo "import znovu"; adb shell input tap $XY; sleep 3; fi
adb shell dumpsys activity activities | grep -i "mResumedActivity\|topResumed" | head -3
shot 19_po_importu
start --ei look 0 --es screen food; shot 20_graf_jidla_po_importu
# posuvnik: tahem doleva na zari
adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb shell cat /sdcard/ui.xml > /tmp/ui.xml
TL=$(python3 -c "
import re
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
m=re.search(r'content-desc=\"Posuvník období\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]',x)
print(int(m.group(1)),int(m.group(3)),(int(m.group(2))+int(m.group(4)))//2 if m else '') if m else print('')")
echo "posuvnik -> $TL"
if [ -n "$TL" ]; then set -- $TL; adb shell input swipe $(( $2 - 40 )) $3 $(( $1 + ($2 - $1) * 45 / 100 )) $3 900; fi
sleep 1; shot 20b_posuvnik_zari
start --ei look 0 --es screen temp; shot 21_graf_teploty_po_importu
tapt "Měsíc"; sleep 1; tapt "Předchozí"; sleep 1; shot 22_teplota_minuly_mesic
tapt "Předchozí"; sleep 1; tapt "Předchozí"; sleep 1; shot 22b_teplota_zari
start --ei look 0 --es screen med; shot 23_graf_leku
tapt "Měsíc"; sleep 1; shot 23b_graf_leku_mesic
for k in 1 2 3; do tapt "Předchozí"; sleep 1; done; shot 23c_graf_leku_zari
# smazat vse: jen ukazat oba dotazy, pak "Ne"
start --ei look 0 --es screen settings; sleep 1
tapt "Smazat všechny zápisy"; sleep 1; shot 24_smazat_dotaz
tapt "Ano"; sleep 1; shot 25_smazat_opravdu
tapt "Ne"; sleep 1
start --ei look 0
# smazani tahem: najde radek "hodně" a odtahne ho doleva
adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb shell cat /sdcard/ui.xml > /tmp/ui.xml
Y=$(python3 -c "
import re
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
m=re.search(r'text=\"hodně\"[^>]*bounds=\"\[\d+,(\d+)\]\[\d+,(\d+)\]',x)
print((int(m.group(1))+int(m.group(2)))//2 if m else '')")
echo "radek hodne y=$Y"
[ -n "$Y" ] && adb shell input swipe 500 $Y 500 $Y 900
sleep 1; adb exec-out screencap -p > screens/15_smazat_podrzenim.png
adb shell input keyevent KEYCODE_BACK
adb logcat -d -b crash >> screens/crash.txt
ls -la screens
if grep -q "FATAL EXCEPTION" screens/crash.txt; then echo "APLIKACE SPADLA"; cat screens/crash.txt | head -40; exit 1; fi
