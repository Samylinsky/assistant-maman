package fr.maman.vocal;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * La photo au milieu du cercle (demande de son fils, 1er janvier 2027). Il la choisit dans le menu administrateur.
 * Elle ne quitte jamais le téléphone : rangée dans la mémoire privée de Nour, hors des sauvegardes d'Android, ni envoyée à Google ni écrite dans le journal.
 * Tout autour (anneau, ciel, mer) ne change pas. Sans photo : le logo d'avant.
 */
final class Portrait {
    private Portrait() { }

    static final int CHOISIR = 73, COMPLETE = 74;                     // la demande faite à la galerie
    /** Le cercle se dessine dans un carré de 1024, comme « logo/centre.jpg » ; son centre et son rayon visible. */
    static final int COTE = 1024, CX = 512, CY = 531, RAYON = 513;
    /** La photo doit couvrir au moins cette hauteur ; plus bas, c'est noir : il y a « Nour ». */
    static final int HAUT = 20, BAS = 800;
    private static final float YEUX = 140, YEUX_Y = 400;   // la place des yeux dans le cercle
    private static final int GRAND = 1600;

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("portrait", Context.MODE_PRIVATE); }
    private static File source(Context c) { return new File(c.getNoBackupFilesDir(), "portrait_source.jpg"); }
    private static File cercle(Context c) { return new File(c.getNoBackupFilesDir(), "portrait_cercle.jpg"); }

    private static volatile int version = -1;          // 0 : pas de photo ; change à chaque nouvelle image
    static int version(Context c) {
        if (version < 0) version = la(c) ? 1 : 0;
        return version;
    }
    static boolean la(Context c) { return entier(c) || cercle(c).length() > 0; }

    // ------------------------------------------------------------------ une image déjà complète (Nour 96) : montrée telle quelle, tout le rond
    /** Son côté une fois rangée, et le diamètre qu'elle occupe dans les unités du logo. */
    static final int ENTIER = 1200, DIAMETRE = 1018;
    private static File complete(Context c) { return new File(c.getNoBackupFilesDir(), "portrait_entier.jpg"); }
    private static File fichierMots(Context c) { return new File(c.getNoBackupFilesDir(), "portrait_mots.png"); }
    static boolean entier(Context c) { return complete(c).length() > 0; }
    /** Les lettres posées dessus : « نور », « Nour » et le prénom. */
    static Bitmap mots(Context c) { try { return BitmapFactory.decodeFile(fichierMots(c).getPath()); } catch (Throwable e) { return null; } }
    /** Son visage (centre, demi-tailles) dans les unités du logo : aucune lumière ne s'y pose. */
    static float[] visage(Context c) {
        SharedPreferences p = prefs(c);
        return new float[]{p.getFloat("fx", 0), p.getFloat("fy", -110), p.getFloat("fl", 175), p.getFloat("fh", 245)};
    }

    /** Le rond dans l'image : {gauche, haut, côté}. Coins transparents : le rond exact ; sinon le plus grand rond du milieu. */
    static float[] cadre(int[] px, int l, int h) {
        int g = l, d = -1, m = h, b = -1;
        boolean coins = (px[0] >>> 24) < 128 && (px[l - 1] >>> 24) < 128 && (px[l * (h - 1)] >>> 24) < 128 && (px[l * h - 1] >>> 24) < 128;
        if (coins) for (int y = 0, i = 0; y < h; y++) for (int x = 0; x < l; x++, i++) if ((px[i] >>> 24) > 200) { if (x < g) g = x; if (x > d) d = x; if (y < m) m = y; if (y > b) b = y; }
        if (d - g > l / 4 && b - m > h / 4) {
            float c = Math.min(d - g, b - m) + 1;
            return new float[]{(g + d + 1 - c) / 2f, (m + b + 1 - c) / 2f, c};
        }
        float c = Math.min(l, h) * 0.985f;             // coins remplis : un rien plus serré, pour ne jamais voir leur couleur au bord
        return new float[]{(l - c) / 2f, (h - c) / 2f, c};
    }
    /** Range l'image complète. Rien n'est ajouté ni changé dedans. */
    static boolean garderEntier(Context c, Bitmap photo) {
        try {
            int l = photo.getWidth(), h = photo.getHeight();
            int[] px = new int[l * h];
            photo.getPixels(px, 0, l, 0, 0, l, h);
            float[] r = cadre(px, l, h);
            Bitmap b = Bitmap.createBitmap(ENTIER, ENTIER, Bitmap.Config.ARGB_8888);
            Canvas k = new Canvas(b);
            k.drawColor(0xFF000000);
            float z = ENTIER / r[2];
            Matrix m = new Matrix();
            m.setScale(z, z);
            m.postTranslate(-r[0] * z, -r[1] * z);
            k.drawBitmap(photo, m, new Paint(Paint.FILTER_BITMAP_FLAG));
            SharedPreferences.Editor e = prefs(c).edit().clear();
            float[] v = yeux(b);
            if (v != null) {
                float u = DIAMETRE / (float) ENTIER, t = v[2] * u;
                e.putFloat("fx", v[0] * u - DIAMETRE / 2f).putFloat("fy", v[1] * u - DIAMETRE / 2f + 0.55f * t).putFloat("fl", 1.45f * t).putFloat("fh", 2.05f * t);
            }
            ecrireMots(c);
            ecrire(b, complete(c), 95);
            b.recycle();
            e.commit();
            cercle(c).delete();
            source(c).delete();
            version = Math.max(1, version(c) + 1);
            return true;
        } catch (Throwable e) { return false; }
    }
    /** Le prénom vient de changer, sous une image complète. */
    static boolean nomEntier(Context c) {
        try { ecrireMots(c); version = version(c) + 1; return true; } catch (Throwable e) { return false; }
    }
    private static void ecrireMots(Context c) throws Exception {
        Bitmap k = calque(c), b = Bitmap.createBitmap(600, 400, Bitmap.Config.ARGB_8888);
        if (k == null) throw new Exception("lettres");
        Canvas x = new Canvas(b);
        x.translate(-212, -575);                       // le bas du calque : les lettres, sans le croissant
        x.drawBitmap(k, 0, 0, new Paint(Paint.FILTER_BITMAP_FLAG));
        k.recycle();
        ecrireNom(x, nom(c), police(c), new Paint(Paint.ANTI_ALIAS_FLAG), 944);
        File t = new File(fichierMots(c).getPath() + ".tmp");
        try (FileOutputStream o = new FileOutputStream(t)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
        b.recycle();
        if (!t.renameTo(fichierMots(c))) throw new Exception("fichier");
    }

    /** L'intérieur du cercle, prêt à montrer ; null : pas de photo. */
    static Bitmap rond(Context c) {
        try {
            if (!la(c)) return null;
            if (entier(c)) return BitmapFactory.decodeFile(complete(c).getPath());
            Bitmap b = BitmapFactory.decodeFile(cercle(c).getPath());
            return b != null && b.getWidth() == COTE && b.getHeight() == COTE ? b : null;
        } catch (Throwable e) { return null; }
    }

    static String nom(Context c) { return c.getSharedPreferences("ecran", Context.MODE_PRIVATE).getString("portrait_nom", ""); }
    static void nom(Context c, String n) { c.getSharedPreferences("ecran", Context.MODE_PRIVATE).edit().putString("portrait_nom", n).apply(); }

    // ------------------------------------------------------------------ lire la photo
    /** La photo choisie, dans le bon sens, pas plus grande qu'il ne faut. null : illisible. */
    static Bitmap lire(Context c, Uri u) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                Bitmap b = android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(c.getContentResolver(), u), (d, info, s) -> {
                    d.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
                    int l = info.getSize().getWidth(), h = info.getSize().getHeight(), m = Math.max(l, h);
                    if (m > GRAND) d.setTargetSize(Math.max(1, l * GRAND / m), Math.max(1, h * GRAND / m));
                });
                return b.getConfig() == Bitmap.Config.ARGB_8888 ? b : b.copy(Bitmap.Config.ARGB_8888, false);
            }
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream i = c.getContentResolver().openInputStream(u)) { BitmapFactory.decodeStream(i, null, o); }
            o.inSampleSize = Math.max(1, Integer.highestOneBit(Math.max(1, Math.max(o.outWidth, o.outHeight) / GRAND)));
            o.inJustDecodeBounds = false;
            Bitmap b;
            try (InputStream i = c.getContentResolver().openInputStream(u)) { b = BitmapFactory.decodeStream(i, null, o); }
            if (b == null) return null;
            int sens = 0;
            try (InputStream i = c.getContentResolver().openInputStream(u)) {
                int e = i == null ? 0 : new android.media.ExifInterface(i).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 0);
                sens = e == 6 ? 90 : e == 3 ? 180 : e == 8 ? 270 : 0;
            } catch (Exception ignored) { }
            if (sens == 0) return b;
            Matrix m = new Matrix();
            m.postRotate(sens);
            return Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
        } catch (Throwable e) { return null; }
    }
    static Bitmap garde(Context c) { try { return BitmapFactory.decodeFile(source(c).getPath()); } catch (Throwable e) { return null; } }

    // ------------------------------------------------------------------ la place de la photo : {agrandissement, décalage x, décalage y}
    /** La photo couvre toujours le cercle, et ne s'agrandit pas à l'infini. */
    static float[] borner(float k, float x, float y, int l, int h) {
        float min = Math.max(COTE / (float) l, (BAS - HAUT) / (float) h);
        k = Math.max(min, Math.min(min * 12, k));
        return new float[]{k, Math.min(0, Math.max(COTE - l * k, x)), Math.min(HAUT, Math.max(BAS - h * k, y))};
    }
    /** Les yeux à leur place, d'après leur milieu et leur écart dans la photo. */
    static float[] surLesYeux(float x, float y, float ecart, int l, int h) {
        float k = borner(YEUX / ecart, 0, 0, l, h)[0];
        return borner(k, CX - x * k, YEUX_Y - y * k, l, h);
    }
    /** Cherche le visage dans le téléphone même (Android sait le faire sans internet). Pas trouvé : le milieu de la photo. */
    static float[] placer(Bitmap b) {
        final int l = b.getWidth(), h = b.getHeight();
        float[] v = yeux(b);
        if (v != null) return surLesYeux(v[0], v[1], v[2], l, h);
        float k = borner(0, 0, 0, l, h)[0];
        return borner(k, CX - l * k / 2, (HAUT + BAS) / 2f - h * k * 0.45f, l, h);
    }
    /** Le milieu des yeux et leur écart ; null : pas de visage trouvé. */
    private static float[] yeux(Bitmap b) {
        final int l = b.getWidth(), h = b.getHeight();
        try {
            float z = Math.min(1f, 800f / Math.max(l, h));
            int pl = Math.max(2, Math.round(l * z) & ~1), ph = Math.max(2, Math.round(h * z));
            Bitmap p = Bitmap.createBitmap(pl, ph, Bitmap.Config.RGB_565);
            new Canvas(p).drawBitmap(b, null, new android.graphics.Rect(0, 0, pl, ph), new Paint(Paint.FILTER_BITMAP_FLAG));
            android.media.FaceDetector.Face[] f = new android.media.FaceDetector.Face[5];
            int n = new android.media.FaceDetector(pl, ph, f.length).findFaces(p, f);
            p.recycle();
            android.media.FaceDetector.Face le = null;
            for (int i = 0; i < n; i++) if (f[i] != null && f[i].confidence() > 0.35f && (le == null || f[i].eyesDistance() > le.eyesDistance())) le = f[i];
            if (le != null && le.eyesDistance() > 4) {
                android.graphics.PointF m = new android.graphics.PointF();
                le.getMidPoint(m);
                return new float[]{m.x * l / pl, m.y * h / ph, le.eyesDistance() * l / pl};
            }
        } catch (Throwable ignored) { }
        return null;
    }
    static float[] place(Context c, Bitmap b) {
        SharedPreferences p = prefs(c);
        return p.contains("k") ? borner(p.getFloat("k", 1), p.getFloat("x", 0), p.getFloat("y", 0), b.getWidth(), b.getHeight()) : placer(b);
    }

    // ------------------------------------------------------------------ dessiner l'intérieur du cercle
    /** Le croissant, « نور » et « Nour » en or, sur un fond transparent. */
    static Bitmap calque(Context c) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        try (InputStream i = c.getAssets().open("logo/cercle.webp")) { return BitmapFactory.decodeStream(i, null, o); } catch (Exception e) { return null; }
    }
    /** Dans un carré de 1024 : la photo, l'ombre en haut, en bas et sur les bords, puis les lettres d'or. */
    static void dessiner(Canvas c, Bitmap photo, float[] place, Bitmap calque, String nom, Typeface police) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        c.drawColor(0xFF000000);
        Matrix m = new Matrix();
        m.setScale(place[0], place[0]);
        m.postTranslate(place[1], place[2]);
        c.drawBitmap(photo, m, p);
        p.setShader(new LinearGradient(0, 0, 0, COTE, new int[]{0xE6000000, 0xCC000000, 0, 0, 0xA8000000, 0xF2000000, 0xFF000000, 0xFF000000},
                new float[]{0, 60f / COTE, 250f / COTE, 560f / COTE, 690f / COTE, 800f / COTE, 860f / COTE, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, COTE, COTE, p);
        p.setShader(new RadialGradient(CX, CY, RAYON, new int[]{0, 0, 0xFF000000}, new float[]{0, 330f / RAYON, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, COTE, COTE, p);
        p.setShader(null);
        if (calque != null) c.drawBitmap(calque, 0, 0, p);
        ecrireNom(c, nom, police, p, 935);
    }
    private static void ecrireNom(Canvas c, String nom, Typeface police, Paint p, float y) {
        if (nom == null || nom.isEmpty()) return;
        p.setTypeface(police);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(66);
        float large = p.measureText(nom);
        if (large > 400) p.setTextSize(66 * 400 / large);
        float t = p.getTextSize();
        p.setColor(0xFF6B3F0C);
        c.drawText(nom, CX + 1, y + 2.5f, p);
        p.setColor(0xFFFFFFFF);
        p.setShader(new LinearGradient(0, y - t * 0.76f, 0, y + t * 0.2f, new int[]{0xFFFFF0BC, 0xFFFFD679, 0xFFE0A034, 0xFFFFDF92, 0xFFC98A2C}, new float[]{0, 0.3f, 0.55f, 0.65f, 1}, Shader.TileMode.CLAMP));
        c.drawText(nom, CX, y, p);
    }
    static Typeface police(Context c) { try { return Typeface.createFromAsset(c.getAssets(), "police/nom.ttf"); } catch (Exception e) { return Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC); } }

    // ------------------------------------------------------------------ garder
    /** Écrit tout, puis seulement change l'image montrée. neuve : la photo vient d'être choisie ; false : elle est déjà rangée. */
    static boolean garder(Context c, Bitmap photo, float[] place, boolean neuve) {
        try {
            Bitmap k = calque(c);
            if (k == null) return false;
            Bitmap b = Bitmap.createBitmap(COTE, COTE, Bitmap.Config.ARGB_8888);
            dessiner(new Canvas(b), photo, place, k, nom(c), police(c));
            if (neuve) ecrire(photo, source(c), 92);
            ecrire(b, cercle(c), 95);
            b.recycle();
            complete(c).delete();
            fichierMots(c).delete();
            prefs(c).edit().putFloat("k", place[0]).putFloat("x", place[1]).putFloat("y", place[2]).commit();
            version = Math.max(1, version(c) + 1);
            return true;
        } catch (Throwable e) { return false; }
    }
    private static void ecrire(Bitmap b, File f, int qualite) throws Exception {
        File t = new File(f.getPath() + ".tmp");
        try (FileOutputStream o = new FileOutputStream(t)) { if (!b.compress(Bitmap.CompressFormat.JPEG, qualite, o)) throw new Exception("image"); }
        if (!t.renameTo(f)) throw new Exception("fichier");
    }
    /** Le logo d'avant revient, la photo est effacée de Nour (pas de la galerie). */
    static void enlever(Context c) {
        int v = version(c);
        cercle(c).delete();
        source(c).delete();
        complete(c).delete();
        fichierMots(c).delete();
        prefs(c).edit().clear().apply();
        version = v + 1;
    }
}
