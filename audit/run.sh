#!/bin/bash
# Lancé une fois l'émulateur prêt.
export SUITE="$1" SORTIE="$PWD/sortie" CA="$PWD/ca.pem" CERT="$PWD/srv.pem" CLEF="$PWD/srv.key" PYTHONPATH="$PWD/audit"
mkdir -p "$SORTIE"
for a in apks/*.apk; do echo "$a"; adb install -r -t "$a" | tail -1; done
if [[ "$SUITE" == *@* ]]; then adb uninstall fr.maman.vocal; adb install -r -d -t "ancien/${SUITE#*@}.apk" | tail -1; fi
adb logcat -G 16M
adb push doigt /data/local/tmp/doigt >/dev/null; adb shell chmod 755 /data/local/tmp/doigt
timeout 4200 python3 audit/lancer.py "$(echo "$SUITE" | sed "s,[@#~].*,,")" 2>&1 | tee "$SORTIE/console-$SUITE.txt"
gzip -f "$SORTIE"/journal-*.txt
exit 0
