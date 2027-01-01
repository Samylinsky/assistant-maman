package fr.maman.vocal;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.util.Random;

/**
 * Le nom de la personne pendant un appel (Samy, 1er janvier 2027) : en lettres d'or, comme « Nour » dans le logo, avec des éclats de diamant.
 * Les lettres sont dessinées une seule fois dans une image ; à chaque instant on n'ajoute que la lumière : un reflet qui passe et quelques étoiles.
 * Ce n'est qu'un dessin : aucun toucher, aucune parole.
 */
final class NomDore {
    /** Le nom arrive de gauche à droite, dans une poussière d'or. */
    static final int ARRIVE_MS = 1300;
    private static final int REFLET_MS = 4200, ETOILES = 11, GRAINS = 34;

    private final float d;
    private final Typeface police;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), lumiere = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path branche = new Path();
    private final Matrix m = new Matrix();
    private String nom = "";
    private int large = 0;
    private float haut = 0, place = 0;
    private Bitmap or = null, forme = null;              // les lettres finies ; leur forme seule, pour le reflet
    private Shader reflet, halo;
    private final float[] ex = new float[ETOILES], ey = new float[ETOILES], et = new float[ETOILES];
    private final float[] gx = new float[GRAINS], gy = new float[GRAINS], gv = new float[GRAINS];
    private float gauche, droite, basLettres;            // où sont les lettres, dans l'image
    private long debut = 0;

    NomDore(Context c) {
        this(c.getResources().getDisplayMetrics().density, police(c));
    }
    NomDore(float densite, Typeface t) { d = densite; police = t; }
    private static Typeface police(Context c) {
        try { return Typeface.createFromAsset(c.getAssets(), "police/nom.ttf"); } catch (Exception e) { return Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC); }
    }

    /** Vrai si le nom a changé. null ou vide : rien. */
    boolean nom(String n) {
        n = n == null ? "" : n.trim().replaceAll("\\s+", " ");
        if (n.equals(nom)) return false;
        nom = n;
        or = forme = null;
        debut = 0;
        return true;
    }
    boolean vide() { return nom.isEmpty(); }

    /** La bande où il se dessine : de « haut », sur « place » de hauteur, toute la largeur. */
    void placer(int largeur, float haut, float place) {
        if (largeur == large && haut == this.haut && place == this.place) return;
        large = largeur;
        this.haut = haut;
        this.place = place;
        or = forme = null;
    }

    /** En une ligne si les lettres restent grandes, sinon en deux, coupé là où c'est le plus équilibré. */
    static String[] lignes(String nom, java.util.function.ToDoubleFunction<String> mesure, double placeUneLigne) {
        if (nom.indexOf(' ') < 0 || mesure.applyAsDouble(nom) <= placeUneLigne) return new String[]{nom};
        int mieux = -1;
        double min = Double.MAX_VALUE;
        for (int i = nom.indexOf(' '); i > 0; i = nom.indexOf(' ', i + 1)) {
            double l = Math.max(mesure.applyAsDouble(nom.substring(0, i)), mesure.applyAsDouble(nom.substring(i + 1)));
            if (l < min) { min = l; mieux = i; }
        }
        return new String[]{nom.substring(0, mieux), nom.substring(mieux + 1)};
    }

    private void preparer() {
        final int l = large, h = Math.round(place);
        final Paint t = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        t.setTypeface(police);
        t.setFontFeatureSettings("'lnum'");                     // des chiffres tous à la même hauteur
        t.setTextAlign(Paint.Align.CENTER);
        final float libre = l - 48 * d, ornement = 20 * d;
        t.setTextSize(100);
        final String[] x = lignes(nom, s -> t.measureText(s), libre * 100 / (40 * d));          // au moins 40 dp de haut, sinon deux lignes
        float w = 1;
        for (String s : x) w = Math.max(w, t.measureText(s));
        final float taille = Math.min(100 * libre / w, (x.length == 1 ? 62 : 42) * d);
        t.setTextSize(taille);
        final float pas = taille * 1.04f, bloc = pas * (x.length - 1);
        final float premiere = (h - ornement - bloc) / 2 + taille * 0.33f;                         // ligne de base de la première
        final float sommet = premiere - taille * 0.80f, pied = premiere + bloc + taille * 0.08f;

        forme = Bitmap.createBitmap(l, h, Bitmap.Config.ALPHA_8);
        Canvas cf = new Canvas(forme);
        t.setColor(0xFF000000);
        for (int i = 0; i < x.length; i++) cf.drawText(x[i], l / 2f, premiere + i * pas, t);

        Bitmap b = Bitmap.createBitmap(l, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        // un voile sombre et doux derrière : on le lit même devant une étoile ou l'anneau
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        q.setMaskFilter(new BlurMaskFilter(16 * d, BlurMaskFilter.Blur.NORMAL));
        q.setColor(0xB0000A10);
        ecrire(c, x, l / 2f, premiere, pas, t, q);
        // la lueur chaude
        q.setMaskFilter(new BlurMaskFilter(11 * d, BlurMaskFilter.Blur.NORMAL));
        q.setColor(0x96FFA62B);
        ecrire(c, x, l / 2f, premiere, pas, t, q);
        q.setMaskFilter(new BlurMaskFilter(3.2f * d, BlurMaskFilter.Blur.NORMAL));
        q.setColor(0x70FFD27A);
        ecrire(c, x, l / 2f, premiere, pas, t, q);
        // l'épaisseur du métal : le dessous sombre, l'arête claire au-dessus
        q.setMaskFilter(null);
        q.setColor(0xFF4A2A06);
        ecrire(c, x, l / 2f + 0.9f * d, premiere + 1.9f * d, pas, t, q);
        q.setColor(0xFF9A6418);
        ecrire(c, x, l / 2f + 0.45f * d, premiere + 1f * d, pas, t, q);
        q.setColor(0xFFFFF9E2);
        ecrire(c, x, l / 2f - 0.5f * d, premiere - 0.8f * d, pas, t, q);
        // l'or poli, ligne par ligne
        for (int i = 0; i < x.length; i++) {
            float base = premiere + i * pas;
            q.setColor(0xFFFFFFFF);
            q.setShader(new LinearGradient(0, base - taille * 0.76f, 0, base + taille * 0.16f,
                    new int[]{0xFFFFF3C4, 0xFFFFDC85, 0xFFEDB445, 0xFFB87820, 0xFFFFE9A6, 0xFFF3BF55, 0xFFC98A2C, 0xFF9C6117},
                    new float[]{0f, 0.20f, 0.42f, 0.54f, 0.58f, 0.74f, 0.90f, 1f}, Shader.TileMode.CLAMP));
            ecrire(c, new String[]{x[i]}, l / 2f, base, 0, t, q);
        }
        q.setShader(null);
        // les facettes du diamant, seulement dans les lettres
        facettes(c, l, sommet, pied);

        int[] bords = bords(forme, l, h);
        gauche = bords[0]; droite = bords[1]; basLettres = bords[2];
        ornement(c, l / 2f, Math.min(h - 9 * d, basLettres + 15 * d), Math.min((droite - gauche) * 0.42f, 120 * d));
        etoiles(l, h);
        int clair = 0xFFFFFFFF, rien = 0x00FFFFFF;
        reflet = new LinearGradient(0, 0, 70 * d, 26 * d, new int[]{rien, 0x66FFF6DA, clair, 0x66E6FBFF, rien}, new float[]{0, 0.38f, 0.5f, 0.62f, 1}, Shader.TileMode.CLAMP);
        halo = new RadialGradient(0, 0, 1, new int[]{0xFFFFFFFF, 0x9CFFF1C8, 0x30BFF4FF, 0x00FFFFFF}, new float[]{0, 0.18f, 0.45f, 1}, Shader.TileMode.CLAMP);
        or = b;
    }

    private static void ecrire(Canvas c, String[] x, float milieu, float y, float pas, Paint lettres, Paint q) {
        q.setTypeface(lettres.getTypeface());
        q.setFontFeatureSettings(lettres.getFontFeatureSettings());
        q.setTextSize(lettres.getTextSize());
        q.setTextAlign(Paint.Align.CENTER);
        q.setSubpixelText(true);
        for (int i = 0; i < x.length; i++) c.drawText(x[i], milieu, y + i * pas, q);
    }

    /** De petits triangles clairs et sombres, comme une pierre taillée. Toujours les mêmes pour un même nom. */
    private void facettes(Canvas c, int l, float sommet, float pied) {
        Bitmap f = Bitmap.createBitmap(l, forme.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas cf = new Canvas(f);
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        Random r = new Random(nom.hashCode());
        float pas = 4.5f * d;
        Path tri = new Path();
        for (float y = sommet - pas; y < pied + taillePlus(); y += pas) for (float x = 0; x < l; x += pas) for (int k = 0; k < 2; k++) {
            float v = r.nextFloat();
            int a = (int) (v < 0.10f ? 60 : v < 0.40f ? 20 : 0);
            boolean sombre = r.nextFloat() < 0.35f;
            if (a == 0) continue;
            q.setColor(a << 24 | (sombre ? 0x7A4608 : v < 0.06f ? 0xDDFBFF : 0xFFFFFF));
            tri.reset();
            tri.moveTo(x + (k == 0 ? 0 : pas), y + (k == 0 ? 0 : pas));
            tri.lineTo(x + pas, y);
            tri.lineTo(x, y + pas);
            tri.close();
            cf.drawPath(tri, q);
        }
        Paint garder = new Paint();
        garder.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        cf.drawBitmap(forme, 0, 0, garder);
        c.drawBitmap(f, 0, 0, null);
        f.recycle();
    }
    private float taillePlus() { return 20 * d; }

    private static int[] bords(Bitmap f, int l, int h) {
        int g = l, dr = 0, b = 0;
        int[] ligne = new int[l];
        for (int y = 0; y < h; y += 2) {
            f.getPixels(ligne, 0, l, 0, y, l, 1);
            for (int x = 0; x < l; x += 2) if (ligne[x] >>> 24 > 128) { if (x < g) g = x; if (x > dr) dr = x; b = y; }
        }
        return g > dr ? new int[]{l / 3, l * 2 / 3, h / 2} : new int[]{g, dr, b};
    }

    /** Un fil d'or très fin, avec un petit diamant au milieu. */
    private void ornement(Canvas c, float x, float y, float demi) {
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        q.setStrokeWidth(1.3f * d);
        float vide = 13 * d;
        q.setShader(new LinearGradient(x - demi, 0, x - vide, 0, 0x00F3BF55, 0xFFFFE2A0, Shader.TileMode.CLAMP));
        c.drawLine(x - demi, y, x - vide, y, q);
        q.setShader(new LinearGradient(x + vide, 0, x + demi, 0, 0xFFFFE2A0, 0x00F3BF55, Shader.TileMode.CLAMP));
        c.drawLine(x + vide, y, x + demi, y, q);
        q.setShader(null);
        q.setMaskFilter(new BlurMaskFilter(6 * d, BlurMaskFilter.Blur.NORMAL));
        q.setColor(0x8CBFF4FF);
        c.drawCircle(x, y, 6 * d, q);
        q.setMaskFilter(null);
        float a = 7.5f * d, b = 7 * d, t = 3.6f * d, e = 2.6f * d;      // table en haut, pointe en bas
        float[][] s = {{x - t, y - b * 0.75f}, {x + t, y - b * 0.75f}, {x + a, y - e * 0.55f}, {x, y + b}, {x - a, y - e * 0.55f}};
        int[] teintes = {0xFFF7FEFF, 0xFFBFEAF6, 0xFF7FC6DB, 0xFFE2F9FF, 0xFFFFFFFF};
        Path f = new Path();
        float mx = x, my = y - e * 0.55f;
        for (int i = 0; i < 5; i++) {
            float[] u = s[i], v = s[(i + 1) % 5];
            f.reset();
            f.moveTo(mx, my); f.lineTo(u[0], u[1]); f.lineTo(v[0], v[1]); f.close();
            q.setColor(teintes[i]);
            c.drawPath(f, q);
        }
    }

    /** Les étoiles se posent sur le haut des lettres, bien réparties ; les grains d'or flottent autour. */
    private void etoiles(int l, int h) {
        Random r = new Random(nom.hashCode() * 31L + 7);
        int[] col = new int[h];
        for (int i = 0; i < ETOILES; i++) {
            ex[i] = (gauche + droite) / 2; ey[i] = h / 2f;
            for (int essai = 0; essai < 12; essai++) {
                int x = Math.max(0, Math.min(l - 1, Math.round(gauche + (droite - gauche) * (i + r.nextFloat()) / ETOILES)));
                forme.getPixels(col, 0, 1, x, 0, 1, h);
                int depart = h > 0 && r.nextBoolean() ? 0 : h / 3, y = depart;
                while (y < h && col[y] >>> 24 < 128) y++;
                if (y < h) { ex[i] = x; ey[i] = y + 1.5f * d; break; }
            }
            et[i] = r.nextFloat();
        }
        for (int i = 0; i < GRAINS; i++) {
            gx[i] = gauche - 12 * d + (droite - gauche + 24 * d) * r.nextFloat();
            gy[i] = h * (0.06f + 0.84f * r.nextFloat());
            gv[i] = r.nextFloat();
        }
    }

    void dessiner(Canvas c, long t) {
        if (nom.isEmpty() || large == 0) return;
        if (or == null) try { preparer(); } catch (Throwable e) { nom = ""; or = null; return; }      // plus de mémoire : l'appel passe avant le dessin
        if (debut == 0) debut = t;
        long age = t - debut;
        float f = Math.min(1f, age / (float) ARRIVE_MS);
        f = 1 - (1 - f) * (1 - f);
        final float h = or.getHeight(), front = gauche - 30 * d + (droite - gauche + 80 * d) * f;
        c.save();
        c.translate(0, haut);
        c.save();
        if (f < 1) c.clipRect(0, 0, front, h);
        p.setShader(null);
        p.setAlpha(255);
        c.drawBitmap(or, 0, 0, p);
        // le reflet qui traverse l'or
        float trajet = droite - gauche + 260 * d, ou = gauche - 130 * d + trajet * ((age % REFLET_MS) / (float) REFLET_MS) * 1.6f;
        if (age > ARRIVE_MS * 0.6f && ou < droite + 130 * d) {
            m.setTranslate(ou, 0);
            reflet.setLocalMatrix(m);
            lumiere.setShader(reflet);
            lumiere.setAlpha(235);
            c.drawBitmap(forme, 0, 0, lumiere);
        }
        c.restore();
        // la poussière d'or
        p.setShader(null);
        for (int i = 0; i < GRAINS; i++) {
            float v = (float) Math.sin(t / (620.0 + 700 * gv[i]) + gv[i] * 40);
            if (v < 0 || gx[i] > front) continue;
            p.setColor(((int) (150 * v) << 24) | (i % 5 == 0 ? 0xD8FBFF : 0xFFD98A));
            c.drawCircle(gx[i], gy[i] - 5 * d * v, (0.5f + 0.8f * gv[i]) * d, p);
        }
        // les éclats de diamant, l'un après l'autre
        for (int i = 0; i < ETOILES; i++) {
            if (ex[i] > front) continue;
            float k = ((t / (2300f + 900 * et[i])) + et[i] * 7 + i * 0.37f) % 1f;
            if (k > 0.24f) continue;
            float v = (float) Math.sin(Math.PI * k / 0.24f);
            etoile(c, ex[i], ey[i], (9 + 12 * et[i]) * d * v, v, 40 * (k - 0.12f));
        }
        if (f < 1) etoile(c, front, h * 0.42f, 30 * d * (float) Math.sin(Math.PI * Math.max(0.02f, f)), 1, 0);      // la lumière qui écrit le nom
        c.restore();
    }

    private void etoile(Canvas c, float x, float y, float r, float force, float angle) {
        if (r < 1) return;
        c.save();
        c.translate(x, y);
        c.rotate(angle);
        m.setScale(r * 0.55f, r * 0.55f);
        halo.setLocalMatrix(m);
        lumiere.setShader(halo);
        lumiere.setAlpha((int) (150 * force));
        c.drawCircle(0, 0, r * 0.55f, lumiere);
        lumiere.setShader(null);
        lumiere.setColor(0xFFFFFFFF);
        lumiere.setAlpha((int) (255 * force));
        branche.reset();
        float e = r * 0.028f;
        branche.moveTo(0, -r);
        branche.cubicTo(e, -e, e, -e, r, 0); branche.cubicTo(e, e, e, e, 0, r); branche.cubicTo(-e, e, -e, e, -r, 0); branche.cubicTo(-e, -e, -e, -e, 0, -r);
        branche.close();
        c.drawPath(branche, lumiere);
        c.restore();
    }
}
