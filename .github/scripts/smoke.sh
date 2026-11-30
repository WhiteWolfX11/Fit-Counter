#!/usr/bin/env bash
# Instaluje APK, ładuje dane demo i robi zrzuty głównych ekranów. Kończy się błędem, gdy aplikacja się wywali.
set -u
mkdir -p screens
adb install -r FitCounter.apk
adb logcat -c
PKG=com.fitcounter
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
shot "product/1" "" 04-product-package
shot "product/2" "" 05-product-given
shot "log?productId=0" "" 06-log
shot meals "" 07-meals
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
