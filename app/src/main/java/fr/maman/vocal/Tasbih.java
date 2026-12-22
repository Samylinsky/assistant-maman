package fr.maman.vocal;

import android.content.Context;
import android.content.SharedPreferences;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Appli de test : le tasbih fait en direct par Sofia, pendant la discussion. Ici : quoi dire, combien de fois, et le comptage. */
class Tasbih {

    static final String[] NOMS = {"SubhanAllah", "Alhamdulillah", "Allahu Akbar", "Astaghfirullah", "La ilaha illallah", "Salat sur le Prophète ﷺ"};
    static final String[] TEXTES = {"سُبْحَانَ اللَّهِ", "الْحَمْدُ لِلَّهِ", "اللَّهُ أَكْبَرُ", "أَسْتَغْفِرُ اللَّهَ",
            "لَا إِلَهَ إِلَّا اللَّهُ", "اللَّهُمَّ صَلِّ وَسَلِّمْ عَلَى نَبِيِّنَا مُحَمَّدٍ"};

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("tasbih", Context.MODE_PRIVATE); }
    static int takbir(Context c) { return prefs(c).getInt("takbir", 34); }
    static void takbir(Context c, int n) { prefs(c).edit().putInt("takbir", n).commit(); }

    /** Ce que Hajja a demandé → {phrase, nombre} à la suite. nombre 0 = le nombre habituel. */
    static int[][] programme(String quoi, int nombre, int takbir) {
        String q = " " + (quoi == null ? "" : quoi.toLowerCase(java.util.Locale.ROOT)) + " ";
        int n = Math.min(Math.max(nombre, 0), 300);
        if (q.contains("staghf") || q.contains("pardon")) return new int[][]{{3, n == 0 ? 100 : n}};
        if (q.contains("ilaha")) return new int[][]{{4, n == 0 ? 100 : n}};
        if (q.contains("salat") || q.contains("prophete") || q.contains("prophète") || q.contains("salli")) return new int[][]{{5, n == 0 ? 10 : n}};
        if (q.contains("subhan") || q.contains("sobhan")) return new int[][]{{0, n == 0 ? 33 : n}};
        if (q.contains("hamd")) return new int[][]{{1, n == 0 ? 33 : n}};
        if (q.contains("akbar")) return new int[][]{{2, n == 0 ? 33 : n}};
        return new int[][]{{0, 33}, {1, 33}, {2, takbir}};
    }

    /** Combien de phrases à la fois : 3, sauf la salat (longue) : 1. */
    static int paquet(int phrase, int reste) { return Math.min(reste, phrase == 5 ? 1 : 3); }

    static String ordre(int phrase, int fois, boolean lent) {
        return "[TASBIH] Dis " + (fois == 1 ? "UNE SEULE fois" : "exactement " + fois + " fois") + ", " + (lent ? "très lentement" : "lentement") + ", voix douce et recueillie : « " + TEXTES[phrase] + " »."
                + (fois == 1 ? "" : " Laisse un vrai silence de " + (lent ? "2 à 3 secondes" : "1 à 2 secondes") + " après chaque fois, pour que Hajja le dise avec toi.")
                + " AUCUN autre mot, ne compte pas, n'utilise aucun outil.";
    }

    /** L'IA peut se tromper en comptant : on compte dans le son les phrases séparées par un silence. demande = ce qu'on lui a demandé. */
    static int compter(byte[] pcm, int demande) {
        if (demande <= 1) return 1;
        short[] s = new short[pcm.length / 2];
        ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(s);
        final int bloc = 480;                                      // 20 ms à 24 kHz
        int n = s.length / bloc;
        double[] e = new double[n];
        double max = 1;
        for (int i = 0; i < n; i++) {
            double x = 0;
            for (int k = 0; k < bloc; k++) x += (double) s[i * bloc + k] * s[i * bloc + k];
            e[i] = Math.sqrt(x / bloc);
            max = Math.max(max, e[i]);
        }
        int phrases = 0, debut = -1, dernier = -1;
        for (int i = 0; i <= n; i++) {
            boolean son = i < n && e[i] >= max * 0.04;
            if (!son && i < n) continue;
            if (debut >= 0 && (i == n || i - dernier > 17)) {       // 350 ms de silence : phrase suivante
                if (dernier - debut >= 15) phrases++;               // sinon : un souffle, un petit bruit
                debut = -1;
            }
            if (son) { if (debut < 0) debut = i; dernier = i; }
        }
        return phrases >= 2 && phrases <= 6 ? phrases : demande;    // sans silence net : on fait confiance à la demande
    }
}
