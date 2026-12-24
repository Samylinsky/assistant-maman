#!/bin/bash
# attendre.sh RUN N : attend la fin des essais (au plus 9 min 30), puis affiche les résultats
R=$1; N=$2; F=$(( $(date +%s) + ${3:-560} ))
while [ $(date +%s) -lt $F ]; do
  if git -C /home/claude/assistant-maman ls-remote origin "refs/heads/audit-resultats-$N" 2>/dev/null | grep -q audit; then python3 /home/claude/lire.py $N > /tmp/r$N.txt 2>&1; cat /tmp/r$N.txt; exit 0; fi
  S=$(gh run view $R -R Samylinsky/assistant-maman --json status --jq .status 2>/dev/null); [ "$S" = completed ] && { echo "terminé sans résultats"; exit 1; }
  sleep 12
done
gh run view $R -R Samylinsky/assistant-maman --json jobs --jq '[.jobs[]|select(.status!="completed")|.name]|join(", ")'
