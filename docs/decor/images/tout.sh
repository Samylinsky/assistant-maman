cd /home/claude/ap/b
python3 kiosque.py 1 1400 160 > k1.log 2>&1
python3 kiosque.py 0 1400 160 > k0.log 2>&1
python3 mecque.py masque 1664 24 > mm.log 2>&1
python3 mecque.py distance 1664 12 > md.log 2>&1
python3 mecque.py beau 1664 170 > mb.log 2>&1
python3 foule.py 1536 56 > f.log 2>&1
echo fini > fini.txt
