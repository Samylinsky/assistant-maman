package fr.maman.vocal;

/**
 * Les 99 noms d'Allah, dans l'ordre de la liste de Tirmidhi (3507) : Allah, puis les 98 autres. La prononciation, puis le sens.
 * Leur écriture arabe est dans l'image noms.webp, dix par ligne, dans le même ordre.
 */
final class NomsAllah {
    private NomsAllah() { }

    static final String[][] TOUS = {
            {"Allah", "Allah"}, {"Ar-Rahmân", "Le Tout-Miséricordieux"}, {"Ar-Rahîm", "Le Très-Miséricordieux"},
            {"Al-Malik", "Le Souverain absolu"}, {"Al-Qouddoûs", "Le Pur, le Saint"}, {"As-Salâm", "La Paix"},
            {"Al-Mou'min", "Celui qui rassure"}, {"Al-Mouhaymin", "Celui qui veille sur tout"}, {"Al-'Azîz", "Le Tout-Puissant"},
            {"Al-Jabbâr", "Celui qui répare les cœurs brisés"}, {"Al-Moutakabbir", "L'Immensément Grand"}, {"Al-Khâliq", "Le Créateur"},
            {"Al-Bâri'", "Celui qui donne l'existence"}, {"Al-Mousawwir", "Celui qui donne forme"}, {"Al-Ghaffâr", "Celui qui pardonne sans cesse"},
            {"Al-Qahhâr", "Celui qui domine tout"}, {"Al-Wahhâb", "Le Donateur généreux"}, {"Ar-Razzâq", "Celui qui pourvoit à tout"},
            {"Al-Fattâh", "Celui qui ouvre les portes"}, {"Al-'Alîm", "L'Omniscient"}, {"Al-Qâbid", "Celui qui retient"},
            {"Al-Bâsit", "Celui qui accorde largement"}, {"Al-Khâfid", "Celui qui abaisse"}, {"Ar-Râfi'", "Celui qui élève"},
            {"Al-Mou'izz", "Celui qui donne l'honneur"}, {"Al-Moudhill", "Celui qui humilie"}, {"As-Samî'", "Celui qui entend tout"},
            {"Al-Basîr", "Celui qui voit tout"}, {"Al-Hakam", "Le Juge"}, {"Al-'Adl", "Le Juste"},
            {"Al-Latîf", "Le Doux, le Bienveillant"}, {"Al-Khabîr", "Le Parfaitement Informé"}, {"Al-Halîm", "Le Très-Clément"},
            {"Al-'Adhîm", "L'Immense"}, {"Al-Ghafoûr", "Le Pardonneur"}, {"Ach-Chakoûr", "Le Très-Reconnaissant"},
            {"Al-'Aliyy", "Le Très-Haut"}, {"Al-Kabîr", "Le Très-Grand"}, {"Al-Hafîdh", "Le Gardien"},
            {"Al-Mouqît", "Le Nourricier"}, {"Al-Hasîb", "Celui qui tient compte de tout"}, {"Al-Jalîl", "Le Majestueux"},
            {"Al-Karîm", "Le Généreux"}, {"Ar-Raqîb", "Celui qui observe tout"}, {"Al-Moujîb", "Celui qui répond aux invocations"},
            {"Al-Wâsi'", "Le Vaste, sans limites"}, {"Al-Hakîm", "Le Sage"}, {"Al-Wadoûd", "Le Bien-Aimant"},
            {"Al-Majîd", "Le Très-Glorieux"}, {"Al-Bâ'ith", "Celui qui ressuscite"}, {"Ach-Chahîd", "Le Témoin"},
            {"Al-Haqq", "La Vérité"}, {"Al-Wakîl", "Celui à qui on se confie"}, {"Al-Qawiyy", "Le Très-Fort"},
            {"Al-Matîn", "L'Inébranlable"}, {"Al-Waliyy", "L'Allié, le Protecteur"}, {"Al-Hamîd", "Le Digne de louange"},
            {"Al-Mouhsî", "Celui qui compte toute chose"}, {"Al-Moubdi'", "Celui qui commence la création"}, {"Al-Mou'îd", "Celui qui fait revenir"},
            {"Al-Mouhyî", "Celui qui donne la vie"}, {"Al-Moumît", "Celui qui donne la mort"}, {"Al-Hayy", "Le Vivant"},
            {"Al-Qayyoûm", "Celui qui subsiste par Lui-même"}, {"Al-Wâjid", "Celui qui ne manque de rien"}, {"Al-Mâjid", "Le Noble, l'Illustre"},
            {"Al-Wâhid", "L'Unique"}, {"As-Samad", "Le Soutien universel"}, {"Al-Qâdir", "Le Capable de tout"},
            {"Al-Mouqtadir", "Celui qui a pouvoir sur tout"}, {"Al-Mouqaddim", "Celui qui met en avant"}, {"Al-Mou'akhkhir", "Celui qui met en arrière"},
            {"Al-Awwal", "Le Premier"}, {"Al-Âkhir", "Le Dernier"}, {"Adh-Dhâhir", "L'Apparent"},
            {"Al-Bâtin", "Le Caché"}, {"Al-Wâlî", "Le Maître de tout"}, {"Al-Mouta'âlî", "Le Sublime"},
            {"Al-Barr", "Le Bienfaisant"}, {"At-Tawwâb", "Celui qui accueille le repentir"}, {"Al-Mountaqim", "Celui qui punit les injustes"},
            {"Al-'Afouww", "L'Indulgent"}, {"Ar-Ra'oûf", "Le Compatissant"}, {"Mâlik-oul-Moulk", "Le Maître du Royaume"},
            {"Dhoul-Jalâli wal-Ikrâm", "Le Détenteur de majesté et d'honneur"}, {"Al-Mouqsit", "L'Équitable"}, {"Al-Jâmi'", "Le Rassembleur"},
            {"Al-Ghaniyy", "Celui qui se suffit à Lui-même"}, {"Al-Moughnî", "Celui qui enrichit"}, {"Al-Mâni'", "Celui qui empêche"},
            {"Ad-Dârr", "Celui qui peut nuire"}, {"An-Nâfi'", "Celui qui accorde le bien"}, {"An-Noûr", "La Lumière"},
            {"Al-Hâdî", "Le Guide"}, {"Al-Badî'", "Celui qui crée sans modèle"}, {"Al-Bâqî", "L'Éternel"},
            {"Al-Wârith", "L'Héritier"}, {"Ar-Rachîd", "Celui qui guide avec sagesse"}, {"As-Saboûr", "Le Très-Patient"},
    };
    /** Les Noms qui se disent ensemble (celui-ci et le suivant) : en grand, jamais l'un sans l'autre. */
    static final int[] PAIRES = {20, 22, 24, 58, 60, 70, 72, 74, 80, 88, 90};
    static boolean paire(int n) { for (int p : PAIRES) if (p == n) return true; return false; }
}
