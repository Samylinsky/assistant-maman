package fr.maman.vocal;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;

/**
 * Appli de test : l'hologramme des appels. Il va d'un coin à l'autre de l'écran, devant Sofia un peu transparente.
 *  - ça sonne : « Décroche Maman » (vert) ; pendant l'appel : « Raccroche Maman » (rouge)
 *  - pendant l'appel, trois gros boutons en bas, loin du capteur qui éteint l'écran : « Haut-parleur », « Micro », « Enlever l'image »
 * Ce n'est qu'un dessin : toucher n'importe où décroche ou raccroche, sauf en haut et en bas de l'écran pendant l'appel (voir zone).
 */
class AppelVue extends View {

    static final int RIEN = 0, SONNE = 1, APPEL = 2;
    /** Ce qu'il y a sous le doigt pendant un appel. À côté d'un bouton, rien ne se passe : on ne raccroche pas sans le vouloir. */
    static final int RACCROCHER = 0, HAUT_PARLEUR = 1, MICRO = 2, IMAGE = 3, A_COTE = 4;
    /** Un aller d'un coin à un autre. Le tour complet passe par les 4 coins. */
    static final int ALLER_MS = 2400;
    private static final int[][] COINS = {{0, 0}, {1, 1}, {1, 0}, {0, 1}};

    private final float d = getResources().getDisplayMetrics().density;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), texte = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bouton = new RectF(), boutonMicro = new RectF(), boutonImage = new RectF(), r = new RectF();
    private final Path forme = new Path();
    private final NomDore nom;                  // la personne, en lettres d'or, sous les boutons du haut
    private final Drawable combine, enceinte, micro, croix;
    private Shader fond;
    private float l, h;                         // taille de l'hologramme
    private int etat = RIEN;
    private boolean hautParleur = false, coupe = false;

    AppelVue(Context c) {
        super(c);
        nom = new NomDore(c);
        combine = c.getDrawable(R.drawable.telephone).mutate();
        enceinte = c.getDrawable(R.drawable.haut_parleur).mutate();
        micro = c.getDrawable(R.drawable.micro_coupe).mutate();
        croix = c.getDrawable(R.drawable.croix_image).mutate();
        texte.setTextAlign(Paint.Align.CENTER);
        texte.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setVisibility(GONE);
    }

    /** qui : le nom à montrer, ou null si on ne le connaît pas (encore). */
    void montrer(int nouvel, boolean hp, boolean micCoupe, String qui) {
        boolean change = nom.nom(nouvel == RIEN ? null : qui);
        if (!change && nouvel == etat && hp == hautParleur && micCoupe == coupe) return;
        etat = nouvel;
        hautParleur = hp;
        coupe = micCoupe;
        fond = null;
        setVisibility(etat == RIEN ? GONE : VISIBLE);
        invalidate();
    }

    /** Ce que fait un toucher ici, pendant un appel. */
    int zone(float x, float y) { return etat != APPEL || getWidth() == 0 ? RACCROCHER : zone(x / d, y / d, getWidth() / d, getHeight() / d); }

    /** Tout en dp. En haut : la croix à gauche, le haut-parleur à droite (leur place d'avant). En bas : les trois boutons. Entre les deux : raccrocher. */
    static int zone(float x, float y, float largeur, float hauteur) {
        if (y < HAUT) return x < 112 ? IMAGE : x > largeur / 2 ? HAUT_PARLEUR : A_COTE;
        float bas = hauteur - y;
        if (bas > BAS) return RACCROCHER;
        if (bas > BAS - 16 || bas < 20) return A_COTE;                      // juste au-dessus des boutons, et tout au bord
        if (bas < 106) return IMAGE;
        return x < largeur / 2 ? HAUT_PARLEUR : MICRO;
    }
    /** Hauteurs, en dp, où un toucher ne raccroche jamais. */
    static final int HAUT = 140, BAS = 230;
    /** Le nom : sa hauteur, en dp, juste sous la zone du haut. L'hologramme passe en dessous, jamais dessus. */
    static final int NOM = 112;
    /** Le haut du chemin de l'hologramme, en dp. */
    static int debutChemin(boolean appel, boolean avecNom) { return avecNom ? HAUT + NOM + 8 : appel ? HAUT + 12 : 56; }

    /** Où est l'hologramme : {gauche-droite, haut-bas}, de 0 à 1. Il touche les 4 coins l'un après l'autre. */
    static float[] position(long t) {
        long tour = Math.floorMod(t, 4L * ALLER_MS);
        int k = (int) (tour / ALLER_MS), s = (k + 1) % 4;
        float f = (tour % ALLER_MS) / (float) ALLER_MS;
        return new float[]{COINS[k][0] + (COINS[s][0] - COINS[k][0]) * f, COINS[k][1] + (COINS[s][1] - COINS[k][1]) * f};
    }

    @Override protected void onSizeChanged(int w, int ht, int ow, int oh) {
        l = Math.min(w * 0.66f, 300 * d);
        h = l * 0.56f;
        nom.placer(w, HAUT * d, NOM * d);
        float m = 14 * d, milieu = w / 2f;
        bouton.set(m, ht - 210 * d, milieu - m / 2, ht - 112 * d);
        boutonMicro.set(milieu + m / 2, ht - 210 * d, w - m, ht - 112 * d);
        boutonImage.set(m, ht - 98 * d, w - m, ht - 30 * d);
        forme.reset();
        forme.addRoundRect(new RectF(0, 0, l, h), 22 * d, 22 * d, Path.Direction.CW);
        fond = null;
    }

    private static int teinte(int rvb, float alpha) { return Math.max(0, Math.min(255, Math.round(alpha * 255))) << 24 | (rvb & 0xFFFFFF); }

    @Override protected void onDraw(Canvas c) {
        if (etat == RIEN || l == 0) return;
        final long t = SystemClock.uptimeMillis();
        final boolean appel = etat == APPEL;
        final int coul = appel ? 0xFF5C6C : 0x2EF2B0;
        if (appel) {
            dessinerBouton(c, bouton, enceinte, "Haut-parleur", hautParleur);
            dessinerBouton(c, boutonMicro, micro, coupe ? "Micro coupé" : "Couper le micro", coupe);
            dessinerBouton(c, boutonImage, croix, "Enlever l'image", false);
        }

        nom.dessiner(c, t);
        float haut = debutChemin(appel, !nom.vide()) * d, bas = getHeight() - h - (appel ? BAS + 12 : 56) * d, m = 20 * d;
        float[] o = position(t);
        float vit = 0.88f + 0.12f * (float) Math.sin(t / 70.0) * (float) Math.sin(t / 310.0);      // la lumière tremble un peu
        long choc = t % ALLER_MS;                                                                    // temps depuis le dernier coin
        c.save();
        c.translate(m + o[0] * (getWidth() - l - 2 * m), haut + o[1] * Math.max(0, bas - haut));

        if (choc < 420) {                       // « ting » : une onde part quand il touche un coin
            float f = choc / 420f;
            p.setShader(null); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3 * d * (1 - f) + 1);
            p.setColor(teinte(0xFFFFFF, 0.75f * (1 - f)));
            float e = 6 * d + 24 * d * f;
            r.set(-e, -e, l + e, h + e);
            c.drawRoundRect(r, 22 * d + e, 22 * d + e, p);
        }

        // la plaque de lumière
        if (fond == null) fond = new LinearGradient(0, 0, 0, h, teinte(coul, 0.46f), teinte(coul, 0.14f), Shader.TileMode.CLAMP);
        p.setStyle(Paint.Style.FILL); p.setColor(teinte(0x000000, vit)); p.setShader(fond);
        c.drawPath(forme, p);
        p.setShader(null);
        c.save();
        c.clipPath(forme);
        p.setColor(teinte(0xFFFFFF, 0.13f * vit));                                                   // lignes qui défilent
        for (float y = (t / 45f) % (6 * d); y < h; y += 6 * d) c.drawRect(0, y, l, y + 1.2f * d, p);
        float passe = (t % 2600) / 2600f * (h + 40 * d) - 20 * d;                                    // un trait plus clair qui descend
        p.setColor(teinte(0xFFFFFF, 0.16f));
        c.drawRect(0, passe, l, passe + 12 * d, p);
        c.restore();

        // les bords
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2 * d); p.setColor(teinte(coul, vit));
        r.set(0, 0, l, h);
        c.drawRoundRect(r, 22 * d, 22 * d, p);
        p.setStrokeWidth(1 * d); p.setColor(teinte(coul, 0.45f * vit));
        r.set(-6 * d, -6 * d, l + 6 * d, h + 6 * d);
        c.drawRoundRect(r, 28 * d, 28 * d, p);
        coins(c, vit);

        // le téléphone (il tremble quand ça sonne)
        float ti = h * 0.42f, cx = l / 2, cy = h * 0.34f;
        c.save();
        c.rotate(appel ? 135 : t % 1400 < 700 ? 13 * (float) Math.sin(t / 26.0) : 0, cx, cy);
        combine.setBounds((int) (cx - ti / 2), (int) (cy - ti / 2), (int) (cx + ti / 2), (int) (cy + ti / 2));
        combine.setAlpha((int) (255 * vit));
        combine.draw(c);
        c.restore();

        // les mots, avec un léger décalage de couleur
        String mots = appel ? "Raccroche Maman" : "Décroche Maman";
        texte.setTextSize(h * 0.2f);
        float large = texte.measureText(mots);
        if (large > l * 0.9f) texte.setTextSize(h * 0.2f * l * 0.9f / large);
        float y = h * 0.83f, dec = 1.6f * d;
        texte.clearShadowLayer();
        texte.setColor(teinte(0x00E5FF, 0.5f)); c.drawText(mots, cx - dec, y, texte);
        texte.setColor(teinte(0xFF3DF2, 0.4f)); c.drawText(mots, cx + dec, y, texte);
        texte.setShadowLayer(9 * d, 0, 0, teinte(coul, 1));
        texte.setColor(teinte(0xFFFFFF, vit)); c.drawText(mots, cx, y, texte);
        c.restore();
        postInvalidateDelayed(appel ? 33 : 16);                 // pendant un long appel, on économise la batterie
    }

    private void coins(Canvas c, float vit) {
        float a = 10 * d, b = 20 * d;
        p.setStrokeWidth(3.5f * d); p.setStrokeCap(Paint.Cap.ROUND); p.setColor(teinte(0xFFFFFF, 0.9f * vit));
        for (int i = 0; i < 4; i++) {
            float x = i % 2 == 0 ? -a : l + a, y = i < 2 ? -a : h + a, sx = i % 2 == 0 ? b : -b, sy = i < 2 ? b : -b;
            c.drawLine(x, y, x + sx, y, p);
            c.drawLine(x, y, x, y + sy, p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
    }

    private void dessinerBouton(Canvas c, RectF b, Drawable image, String mots, boolean allume) {
        final int jaune = 0xFFFFC83D, sombre = 0xFF2A1D00;
        p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(allume ? jaune : 0xD9201600);
        c.drawRoundRect(b, 24 * d, 24 * d, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3 * d); p.setColor(jaune);
        c.drawRoundRect(b, 24 * d, 24 * d, p);
        int coul = allume ? sombre : jaune;
        boolean large = b.width() > 3 * b.height();                          // image à gauche des mots, sinon au-dessus
        float ti = (large ? 34 : 40) * d;
        texte.clearShadowLayer();
        texte.setColor(coul);
        texte.setTextSize((large ? 22 : 19) * d);
        float place = b.width() - 16 * d, mesure = texte.measureText(mots);
        if (!large && mesure > place) texte.setTextSize(19 * d * place / mesure);
        float cx = large ? b.centerX() - texte.measureText(mots) / 2 - 8 * d : b.centerX(), cy = large ? b.centerY() : b.top + 12 * d + ti / 2;
        image.setTint(coul);
        image.setBounds((int) (cx - ti / 2), (int) (cy - ti / 2), (int) (cx + ti / 2), (int) (cy + ti / 2));
        image.draw(c);
        c.drawText(mots, large ? b.centerX() + ti / 2 : b.centerX(), large ? b.centerY() + 8 * d : b.bottom - 18 * d, texte);
    }
}
