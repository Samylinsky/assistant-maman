#!/bin/bash
# copie l'appli en cours dans le banc d'essai et lance les essais donnés : porter.sh "message" suite1 suite2 ...
set -e
cd /home/claude/banc; M="$1"; shift
python3 /home/claude/miroir.py
cp /home/claude/assistant-maman/settings.gradle /home/claude/assistant-maman/build.gradle /home/claude/assistant-maman/gradle.properties .
printf '%s\n' "$@" > audit/suites.txt; date +%s > audit/candidat.txt
python3 -m py_compile audit/*.py; rm -rf audit/__pycache__
git add -A; git -c user.name=Claude -c user.email=noreply@anthropic.com commit -qm "$M"; git push -q origin audit 2>&1 | grep -v "^remote\|^$" | tail -2
sleep 6; gh run list -R Samylinsky/assistant-maman -b audit -L 1 --json databaseId,number,status --jq '.[0]|"\(.databaseId) essai n° \(.number) \(.status)"'
