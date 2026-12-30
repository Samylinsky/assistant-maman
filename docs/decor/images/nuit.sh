cd /home/claude/ap/b
for m in 1 2 3 4 5; do python3 grand.py $m balcon 1400 140 > l_g$m.log 2>&1; python3 grand.py $m homme 1200 100 >> l_g$m.log 2>&1; done
for m in 2 3 4 5; do python3 mecque.py masque 1664 24 $m > l_m$m.log 2>&1; python3 mecque.py distance 1664 12 $m >> l_m$m.log 2>&1; done
python3 foule.py 1536 44 1 priere > l_f.log 2>&1
for m in 2 3 4 5; do python3 mecque.py beau 1664 150 $m >> l_m$m.log 2>&1; python3 foule.py 1536 44 $m marche >> l_f.log 2>&1; python3 foule.py 1536 44 $m priere >> l_f.log 2>&1; done
echo fini > nuit.txt
