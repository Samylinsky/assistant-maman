#!/bin/bash
# journaux.sh RUN [filtre] : lit tout de suite les essais déjà finis (sans attendre la fin de tous)
gh run view $1 -R Samylinsky/assistant-maman --json jobs --jq '.jobs[]|select(.status=="completed")|select(.name|test("tel"))|"\(.databaseId) \(.name)"' > /tmp/jx.txt
while read i n; do echo "$n" | grep -qE "${2:-.}" || continue; [ -s /tmp/lg/$i.log ] || gh api repos/Samylinsky/assistant-maman/actions/jobs/$i/logs 2>/dev/null > /tmp/lg/$i.log
echo "== $n : $(grep -acE '^\S+Z +\[OK\]' /tmp/lg/$i.log) OK"; grep -aE "^\S+Z +\[(BUG|ATTENTION|NON TESTE)\]" /tmp/lg/$i.log | cut -c30-520; done < /tmp/jx.txt
