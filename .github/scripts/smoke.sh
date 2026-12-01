#!/usr/bin/env bash
# Instaluje APK, ładuje dane demo i robi zrzuty głównych ekranów. Kończy się błędem, gdy aplikacja się wywali.
set -u
mkdir -p screens
PKG=com.fitcounter
# 1) Test migracji: stara wersja z main + dane demo, potem aktualizacja do nowej
if curl -sfL -o old.apk https://github.com/WhiteWolfX11/Fit-Counter/releases/download/latest/FitCounter.apk; then
  adb install old.apk
  adb shell am start -W -n $PKG/.MainActivity --ez seed_demo true --es start_route home > /dev/null
  sleep 8
  adb shell am force-stop $PKG
fi
if ! adb install -r FitCounter.apk 2>&1 | tee install.log; then :; fi
if grep -q "INSTALL_FAILED_UPDATE_INCOMPATIBLE" install.log; then
  # Jednorazowo przy zmianie klucza podpisu: stara wersja ma inny podpis, więc test aktualizacji pomijamy.
  echo "::warning::Stary APK ma inny podpis – pomijam test aktualizacji"
  adb uninstall $PKG; adb install FitCounter.apk
fi
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity --es start_route home > /dev/null
sleep 8
adb exec-out screencap -p > screens/00-after-upgrade.png
adb logcat -d > screens/logcat-upgrade.txt
if grep -q "FATAL EXCEPTION" screens/logcat-upgrade.txt; then
  echo "::error::Awaria po aktualizacji (migracja bazy?)"; grep -A 30 "FATAL EXCEPTION" screens/logcat-upgrade.txt; exit 1
fi
# 2) Czysta instalacja z nowymi danymi demo
adb shell pm clear $PKG
adb logcat -c
shot() {
  adb shell am start -S -W -n $PKG/.MainActivity --es start_route "$1" $2 > /dev/null
  sleep 7
  adb exec-out screencap -p > "screens/$3.png"
}
shot home "--ez seed_demo true" 01-home
sleep 3
shot home "" 01-home
adb shell input swipe 160 560 160 100 600; sleep 2; adb exec-out screencap -p > screens/02-home-scrolled.png
shot products "" 03-products
adb shell input tap 240 190; sleep 2; adb exec-out screencap -p > screens/03b-products-base.png
shot "product/1" "" 04-product-package
adb shell input swipe 160 560 160 60 600; sleep 1; adb shell input swipe 160 560 160 60 600; sleep 2; adb exec-out screencap -p > screens/04b-product-rating.png
shot "product/6" "" 04c-product-chocolate
adb shell input swipe 160 560 160 60 600; sleep 1; adb shell input swipe 160 560 160 60 600; sleep 2; adb exec-out screencap -p > screens/04d-chocolate-rating.png
shot "product/2" "" 05-product-given
shot "product/7" "" 05b-product-pieces
shot "product/8" "" 05c-product-byweight
shot suggest "" 05d-suggest
shot chef "" 05e-chef
shot history "" 15-history
shot "log?productId=0" "" 06-log
shot meals "" 07-meals
adb shell input tap 240 155; sleep 2; adb exec-out screencap -p > screens/07b-meals-ready.png
shot "runMeal/1" "" 08-meal-run
shot suggest "" 09-suggest
shot stats "" 10-stats
adb shell input swipe 160 560 160 100 600; sleep 2; adb exec-out screencap -p > screens/11-stats-scrolled.png
shot goals "" 12-goals
shot "editProduct?id=1&barcode=" "" 13-edit-product
adb shell input swipe 160 560 160 60 600; sleep 1; adb shell input swipe 160 560 160 60 600; sleep 2; adb exec-out screencap -p > screens/14-edit-product-scrolled.png
adb logcat -d > screens/logcat.txt
if grep -q "FATAL EXCEPTION" screens/logcat.txt; then
  echo "::error::Aplikacja się wywaliła – zobacz logcat"
  grep -A 30 "FATAL EXCEPTION" screens/logcat.txt
  exit 1
fi
echo "OK – brak awarii"
