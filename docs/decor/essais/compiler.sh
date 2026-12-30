#!/bin/bash
# compile le vrai code de l'appli avec les faux morceaux d'Android
S=${1:-/home/claude/samylinsky/assistant-maman/app/src}; cd /home/claude/gl; mkdir -p cls
javac -nowarn -d cls $(find src -name "*.java") $S/essai/java/fr/maman/vocal/DecorPeintre.java $S/essai/java/fr/maman/vocal/LogoVue.java $S/main/java/fr/maman/vocal/{DecorModele,DecorLieux,DecorTawaf,DecorArdoises,DecorVie,DecorMonde,Hasard,NomsAllah,LogoScene,LogoEtat,LogoRythme,Niveau}.java 2>&1 | grep -v "^Picked\|^Note"
