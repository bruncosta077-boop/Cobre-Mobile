#!/usr/bin/env bash
# Roda os testes no aparelho ou emulador conectado e traz as telas e a memória usada.
set -uo pipefail
adb install -r -g app/build/outputs/apk/direct/debug/*.apk
adb install -r -g app/build/outputs/apk/androidTest/direct/debug/*.apk
adb logcat -c
mkdir -p telas
adb shell am instrument -w app.cobre.mobile.test/androidx.test.runner.AndroidJUnitRunner | tee telas/resultado.txt
adb shell dumpsys meminfo app.cobre.mobile | grep -E "TOTAL PSS|TOTAL:|Graphics|Java Heap|Native Heap" || true
adb pull /sdcard/Android/data/app.cobre.mobile/files/telas telas/ || true
adb logcat -d -s COBRE-TESTE AndroidRuntime:E | tail -80
grep -qE "^OK \(" telas/resultado.txt
