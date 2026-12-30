cd /home/claude/ap/b
python3 grand.py 4 homme 1200 100 > l_g4b.log 2>&1
python3 grand.py 5 balcon 1400 140 > l_g5b.log 2>&1; python3 grand.py 5 homme 1200 100 >> l_g5b.log 2>&1
echo fini > nuit3.txt
