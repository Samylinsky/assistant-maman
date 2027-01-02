package fr.maman.vocal;

import static fr.maman.vocal.Hasard.*;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import android.os.Build;
import android.os.SystemClock;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * « Nour vivante » : le dessin de La Mecque, de la mer, du ciel et des 99 noms d'Allah autour du logo (demande de son fils, 30 décembre 2026).
 * Le même dessin que la page « Nour vivante ». Tout se passe dans le fil du moteur (LogoVue) ; seules les images se lisent dans un fil à part.
 */
final class DecorPeintre {
    private static final int ETOILES = 1100, GRAINS = 650, POUSSIERES = 300, NOMS_COTE = 1600;
    private static final String[] COMMUNS = {"logo/anneau.jpg", "logo/centre.jpg", "logo/relief.png", "logo/zones.png", "logo/nom.png", "logo/onde.jpg", "logo/mots.png", "logo/vagues.png",
            "decor/details.png", "decor/noms.webp", "decor/poisson.png", "decor/voilier.webp", "decor/kiosque.webp", "decor/lanterne.webp", "decor/colombe.webp"};
    private static final String[] LEURS = {"fond", "mecque", "lampes", "foule", "priere", "balcon", "homme"};

    /** Un programme de la carte graphique, et la place de ses réglages. */
    private static final class Prog { int p; final HashMap<String, Integer> u = new HashMap<>(); }

    private final Context app;
    private final HashMap<String, Prog> P = new HashMap<>();
    private final HashMap<String, Integer> T = new HashMap<>();
    private final List<String> siennes = new ArrayList<>();                            // les images de ce décor-ci seulement
    private DecorModele m;
    private final int triangle, carre, grains, etoiles, poussiere, lettres, hasards, rubans, vif, nbLettres, nbRubans;
    private final float[] points = new float[7000 * 6], reflets = new float[8], H = new float[12], place = new float[4];
    private FloatBuffer envoi = tas(points.length);
    private final ByteBuffer histoire = ByteBuffer.allocateDirect(64);

    private int portraitVu = 0;                        // la photo montrée en ce moment (Portrait.version)
    private float photo = 0;                           // 2 : une image déjà complète
    private float[] visage = new float[4];
    private final Lettres lettresOr;
    private int toile = 0, toileL = 0, toileH = 0;     // le ciel, La Mecque et la mer : dessinés à part, 30 fois par seconde au plus
    private long toileA = 0;

    /** dernier : les nombres au hasard des étoiles et de la poussière. */
    DecorPeintre(Context app, DecorModele modele, Hasard hasard) throws Exception {
        this.app = app;
        Livraison images = new Livraison(app, noms(COMMUNS, modele));
        try {
            GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1);
            programme("pose", "logo/logo.vert", "logo/pose.frag", "p", "r decor", "");
            programme("ciel", "decor/ciel.vert", "logo/ciel.frag", "s", "r incl t m vue mot tait", "");
            programme("message", "logo/message.vert", "logo/ciel.frag", "c s", "r incl t tm vue", "");
            programme("lueur", "logo/lueur.vert", "logo/lueur.frag", "p", "r incl tm vue mots", "");
            programme("ruban", "logo/ruban.vert", "logo/ruban.frag", "q g", "", "");
            programme("poudre", "logo/poudre.vert", "logo/poudre.frag", "q g", "r", "");
            programme("logo", "logo/logo.vert", "logo/logo.frag", "p", "r t rot hp a l p f ond m anneau centre relief zones nom onde hist photo entier face", "");
            programme("grains", "logo/points.vert", "logo/points.frag", "s", "r t fl a l p entier", "");
            programme("mot", "logo/mot.vert", "logo/mot.frag", "p", "", "");
            programme("paillettes", "logo/paillettes.vert", "logo/paillettes.frag", "c g", "", "");
            programme("halo", "decor/halo.vert", "decor/halo.frag", "q g", "r t rot a l p m v0 v1 v2 entier", "");
            programme("appel", "decor/carre.vert", "decor/appel.frag", "p", "r place angle t ad jour", "");
            programme("apparition", "decor/carre.vert", "decor/apparition.frag", "p", "r place angle t vie genre fin", "");
            programme("poisson", "decor/carre.vert", "decor/poisson.frag", "p", "r place angle t nage force teinte sens vagues poisson", "");
            programme("nageur", "decor/carre.vert", "decor/nageur.frag", "p", "r place angle t nage force genre sens vagues dessin", "");
            programme("baleine", "decor/baleine.vert", "decor/baleine.frag", "q g", "r t eau force m ombre miroir sens dore ciel baleine relief vagues", "");
            programme("gouttes", "decor/gouttes.vert", "decor/gouttes.frag", "q g", "r", "");
            programme("poussiere", "decor/poussiere.vert", "decor/poussiere.frag", "s", "r incl t m vue", "");
            programme("ardoise", "decor/ardoise.vert", "decor/ardoise.frag", "q g h", "r t m cor email noms", "");
            programme("lueurnom", "decor/carre.vert", "decor/lueur_nom.frag", "p", "r place angle t force cor", "");
            programme("nom", "decor/carre.vert", "decor/nom.frag", "p", "r place angle cor cel force taille noms", "");
            programme("texte", "decor/carre.vert", "decor/texte.frag", "p", "r place angle force texte", "");
            programme("image", "decor/carre.vert", "decor/image.frag", "p", "r place angle t force bouge fond bas dessin vagues", "");
            programme("lanterne", "decor/carre.vert", "decor/lanterne.frag", "p", "r place angle t force h dessin", "");
            programme("colombe", "decor/colombe.vert", "decor/colombe.frag", "q g", "r teinte dessin", "");

            triangle = tampon(new float[]{-1, -1, 3, -1, -1, 3});
            carre = tampon(new float[]{0, 0, 1, 0, 0, 1, 1, 1});
            float[] g = auHasard(hasard, ETOILES);
            g[0] = -1f;                                // la première : la grande étoile
            lettresOr = new Lettres(P.get("mot").p, P.get("paillettes").p, carre);
            etoiles = tampon(g);
            grains = tampon(auHasard(hasard, GRAINS));
            poussiere = tampon(auHasard(hasard, POUSSIERES));
            float[] f = message();
            nbLettres = f.length / 4;
            lettres = tampon(f);
            hasards = tampon(auHasard(hasard, nbLettres));
            f = halo();
            nbRubans = f.length / 5;
            rubans = tampon(f);
            int[] b = new int[1];
            GLES20.glGenBuffers(1, b, 0);
            vif = b[0];
            GLES20.glGenFramebuffers(1, b, 0);
            toile = b[0];
            GLES20.glEnableVertexAttribArray(0);

            T.put("hist", texture(false));
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, 64, 1, 0, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, ByteBuffer.allocateDirect(64));
            T.put("toile", texture(false));
            T.put("texte", texture(false));
            for (int i = 0; i < images.nb; i++) recevoir(images.attendre(), T);
        } finally { images.arreter(); }
        habiller(modele);
        int er = GLES20.glGetError();
        if (er != GLES20.GL_NO_ERROR) throw new Exception("dessin " + er);
    }

    DecorModele modele() { return m; }

    // ------------------------------------------------------------------ un autre décor
    private Livraison enRoute = null;
    private DecorModele prochain = null;
    private final HashMap<String, Integer> neuves = new HashMap<>();
    private int recues = 0;

    /** Un autre décor est demandé : ses images se lisent dans un fil à part. null : finalement non, on garde celui-ci. */
    void demander(DecorModele voulu) {
        oublier();
        if (voulu == null) return;
        prochain = voulu;
        enRoute = new Livraison(app, noms(new String[0], voulu));
    }
    DecorModele prochain() { return prochain; }
    /** Une image de plus est arrivée, une à la fois : le dessin n'attend pas. Vrai quand elles sont toutes là. */
    boolean pret() throws Exception {
        if (prochain == null) return false;
        if (recues < enRoute.nb) {
            Object[] x = enRoute.voir();
            if (x != null) { recevoir(x, neuves); recues++; }
        }
        return recues >= enRoute.nb;
    }
    /** Tout est noir autour du logo : l'autre décor prend la place. */
    void installer() throws Exception {
        for (String n : siennes) supprimer(T.remove(n));
        T.putAll(neuves);
        neuves.clear();
        DecorModele nouveau = prochain;
        oublier();
        habiller(nouveau);
    }
    private void oublier() {
        if (enRoute != null) enRoute.arreter();
        enRoute = null;
        prochain = null;
        recues = 0;
        for (int t : neuves.values()) supprimer(t);
        neuves.clear();
    }
    private static void supprimer(Integer t) { if (t != null) GLES20.glDeleteTextures(1, new int[]{t}, 0); }

    /** Le moteur s'arrête : plus rien ne se lit. Les images partent avec la carte graphique. */
    void fermer() {
        if (enRoute != null) enRoute.arreter();
        ecriture = null;
    }

    /** Les images d'un décor, nommées par leur fichier. */
    private static String[] noms(String[] avant, DecorModele m) {
        List<String> l = new ArrayList<>(java.util.Arrays.asList(avant));
        for (String x : LEURS) l.add("decor/" + x + m.n + ("fond".equals(x) ? ".jpg" : "lampes".equals(x) ? ".png" : ".webp"));
        for (String x : m.images) {
            l.add("decor/" + x + ".webp");
            if ("baleine".equals(x) || "dauphin".equals(x)) l.add("decor/relief_" + x + ".webp");
        }
        return l.toArray(new String[0]);
    }
    /** decor/fond3.jpg devient « fond » : chaque dessin retrouve l'image de son décor. */
    private static String court(String fichier) { return fichier.substring(fichier.indexOf('/') + 1, fichier.lastIndexOf('.')).replaceAll("[0-9]", ""); }

    /** Les programmes qui changent avec le décor. */
    private void habiller(DecorModele nouveau) throws Exception {
        m = nouveau;
        siennes.clear();
        for (String x : noms(new String[0], m)) siennes.add(court(x));
        String tete = m.entete();
        programme("decor", "logo/logo.vert", "decor/decor.frag", "p", "r t a l p m ond incl c1 c2 aube jour or_ mot lieu bal bald balf fond details vagues mecque lampes lune", tete);
        programme("pelerin", "decor/pelerin.vert", "decor/pelerin.frag", "q g", "r incl lieu m jour foule priere lampes", tete);
        programme("kiosque", "decor/kiosque.vert", "decor/kiosque.frag", "p", "r incl lieu t m jour cote kiosque vagues", tete);
        programme("balcon", "decor/muezzin.vert", "decor/balcon.frag", "p", "r incl place t m jour la bas balcon vagues", tete);
        programme("muezzin", "decor/muezzin.vert", "decor/muezzin.frag", "p", "r incl place t m jour la tete homme", tete);
        toileA = 0;
    }

    // ------------------------------------------------------------------ une image, du fond jusque tout près de nous
    void image(LogoEtat s, LogoScene c, DecorMonde M, LettresOr or, int l, int h, long ns) throws Exception {
        final DecorLieux L = M.lieux;
        L.placer(h / (double) l, m);
        final float e = (float) L.e, vue = c.etoiles();
        final DecorVie.Eau.Cercle E1 = M.eau.cercles[1 - M.eau.tour], E2 = M.eau.cercles[M.eau.tour];
        // 1. le ciel, La Mecque et la mer
        float k = (Math.min(l, h) > 1080 ? 1080f / Math.min(l, h) : 0.85f) * echelle();
        int dl = Math.max(2, Math.round(l * k)), dh = Math.max(2, Math.round(h * k));
        if (dl != toileL || dh != toileH) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, T.get("toile"));
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, dl, dh, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, toile);
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, T.get("toile"), 0);
            int et = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER);
            if (et != GLES20.GL_FRAMEBUFFER_COMPLETE) throw new Exception("toile " + et);
            toileL = dl;
            toileH = dh;
            toileA = 0;
            passer = 2;
        }
        if (toileA == 0 || ns - toileA >= 28_000_000L || c.aube() < 1f) {
            toileA = ns;
            long debut = System.nanoTime();
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, toile);
            GLES20.glViewport(0, 0, dl, dh);
            GLES20.glDisable(GLES20.GL_BLEND);
            c.reflets(reflets, e);
            avec("decor");
            u("r", dl, dh);
            u("t", c.t);
            voix(s);
            u("m", s.moyenne);
            GLES20.glUniform4fv(ou("ond"), 1, s.syllabes, 0);
            u("incl", c.inclX, c.inclY);
            GLES20.glUniform4fv(ou("c1"), 1, reflets, 0);
            GLES20.glUniform4fv(ou("c2"), 1, reflets, 4);
            u("aube", c.aube());
            u("jour", c.jour);
            u("or_", c.pluie());
            u("mot", c.mot());
            lieu(M);
            u("bal", E1.x, E2.x, E1.age, E2.age);
            u("bald", E1.d, E2.d);
            u("balf", E1.f, E2.f);
            image("fond", "fond");
            image("details", "details");
            image("vagues", "vagues");
            image("mecque", "mecque");
            image("lampes", "lampes");
            if (m.n == 2) image("lune", "lune");
            plein();
            GLES20.glFinish();
            mesurer((System.nanoTime() - debut) / 1e6f);
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glViewport(0, 0, l, h);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        GLES20.glDisable(GLES20.GL_BLEND);
        avec("pose");
        u("r", l, h);
        image("decor", "toile");
        plein();
        GLES20.glEnable(GLES20.GL_BLEND);

        // 2. le ciel : étoiles, apparitions, mots, comètes qui passent derrière Nour
        lumiere();
        if (vue > 0f) {
            avec("ciel");
            u("r", l, h);
            u("incl", c.inclX, c.inclY);
            u("t", c.t);
            u("m", s.moyenne);
            u("vue", vue);
            u("mot", c.mot());
            u("tait", M.ardoises.tait);
            semis(etoiles, ETOILES);
            double haut = 0.45 * L.e - 0.47;
            for (DecorVie.Apparitions.Apparition a : M.apparitions.liste) {
                double y = a.y < 0.8 ? a.y * haut + 0.015 : a.y * haut + 0.05, dr = 0.010 * Math.sin(c.t * 0.13 + a.h * 9);
                avec("apparition");
                carre(l, h, a.x + dr + c.inclX * 0.02, y + dr * 0.6 + c.inclY * 0.01, a.c, a.c, a.genre < 1 ? -0.35 : 0);
                u("t", c.t);
                u("vie", a.vie);
                u("genre", a.genre);
                u("fin", 1.1 / (a.c * l));
                carreau();
            }
            if (c.message >= 0f) {
                avec("lueur");
                u("r", l, h);
                u("incl", c.inclX, c.inclY);
                u("tm", c.message);
                u("vue", vue);
                image("mots", "mots");
                carreau();
            }
            cometes(c, false, e, l, h);
        }

        final double jour = (c.aube() < 1f ? doux(0.55, 1, c.aube()) : 1) * c.jour;
        if (jour > 0) { terre(s, c, M, l, h, jour); mer(s, c, M, l, h, jour); pres(s, c, M, l, h, jour); }

        // 5. le logo : exactement comme avant ; au milieu, la photo si la famille en a choisi une
        if (Portrait.version(app) != portraitVu) { portraitVu = Portrait.version(app); photo = LogoVue.interieur(app, T.get("centre"), T.get("relief"), T.get("zones")); visage = Portrait.visage(app); lettresOr.lire(app, or); }
        couvrir();
        avec("logo");
        u("photo", Math.min(1f, photo));
        u("entier", photo > 1.5f ? 1 : 0);
        GLES20.glUniform4fv(ou("face"), 1, visage, 0);
        for (String x : new String[]{"anneau", "centre", "relief", "zones", "nom", "onde", "hist"}) image(x, x);      // la voix en dernier : son unité reste active
        histoire.clear();
        histoire.put(s.histoire).position(0);
        GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, 64, 1, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, histoire);
        u("r", l, h);
        u("t", s.t);
        u("rot", s.angle);
        u("hp", s.phase);
        voix(s);
        u("m", s.moyenne);
        u("f", s.fusion);
        GLES20.glUniform4fv(ou("ond"), 1, s.syllabes, 0);
        plein();
        GLES20.glBlendFuncSeparate(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_COLOR, GLES20.GL_ZERO, GLES20.GL_ONE);       // les rubans s'ajoutent sans jamais brûler
        for (int i = 0; i < 12; i++) H[i] = (s.histoire[Math.min(63, Math.round(i * 4.2f))] & 0xff) / 255f;
        avec("halo");
        u("r", l, h);
        u("t", s.t);
        u("rot", s.halo);
        u("entier", photo > 1.5f ? 1 : 0);
        voix(s);
        u("m", s.moyenne);
        for (int i = 0; i < 3; i++) GLES20.glUniform4fv(ou("v" + i), 1, H, 4 * i);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, rubans);
        GLES20.glVertexAttribPointer(0, 4, GLES20.GL_FLOAT, false, 20, 0);
        GLES20.glEnableVertexAttribArray(1);
        GLES20.glVertexAttribPointer(1, 1, GLES20.GL_FLOAT, false, 20, 16);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, nbRubans);
        GLES20.glDisableVertexAttribArray(1);
        lumiere();
        avec("grains");
        u("r", l, h);
        u("t", s.t);
        u("fl", s.courant);
        voix(s);
        u("entier", photo > 1.5f ? 1 : 0);
        semis(grains, GRAINS);
        if (photo > 1.5f) lettresOr.dessiner(or, s, l, h);      // « نور », « Nour », le prénom, ou la phrase : en paillettes d'or

        if (vue > 0f) {
            noms(s, c, M, l, h, vue);
            // 6. devant tout : poussière d'or, message, comètes qui tournent autour de Nour
            avec("poussiere");
            u("r", l, h);
            u("incl", c.inclX, c.inclY);
            u("t", c.t);
            u("m", s.moyenne);
            u("vue", vue);
            semis(poussiere, POUSSIERES);
            avec("message");
            u("r", l, h);
            u("incl", c.inclX, c.inclY);
            u("t", c.t);
            u("tm", c.message >= 0f ? c.message : -9f);
            u("vue", vue);
            GLES20.glEnableVertexAttribArray(1);
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, hasards);
            GLES20.glVertexAttribPointer(1, 4, GLES20.GL_FLOAT, false, 0, 0);
            semis(lettres, nbLettres);
            GLES20.glDisableVertexAttribArray(1);
            cometes(c, true, e, l, h);
        }
    }

    /** 3. le tawaf (ou la prière), le petit minaret du fond, les colombes. */
    private void terre(LogoEtat s, LogoScene c, DecorMonde M, int l, int h, double jour) {
        couvrir();
        int n = M.tawaf.points(M.lieux, c.inclX, c.inclY);
        avec("pelerin");
        u("r", l, h);
        u("incl", c.inclX, c.inclY);
        lieu(M);
        u("m", s.moyenne);
        u("jour", jour);
        image("foule", "foule");
        image("priere", "priere");
        image("lampes", "lampes");
        mouvant(M.tawaf.table, n, DecorTawaf.CHAMPS, GLES20.GL_POINTS);
        if (m.kiosque >= 0) {
            avec("kiosque");
            u("r", l, h);
            u("incl", c.inclX, c.inclY);
            lieu(M);
            u("t", c.t);
            u("m", s.moyenne);
            u("jour", jour);
            u("cote", m.kiosque);
            image("kiosque", "kiosque");
            image("vagues", "vagues");
            carreau();
        }
        n = M.colombes.points(M.lieux);
        if (n > 0) {
            avec("colombe");
            u("r", l, h);
            u("teinte", m.blanc);
            image("dessin", "colombe");
            mouvantSous(M.colombes.table, n, DecorVie.Colombes.CHAMPS, GLES20.GL_TRIANGLES, jour, 5);
        }
    }

    /** 4. la mer : le voilier, les poissons de lumière, ceux qui passent, ceux qui sautent, l'eau. */
    private void mer(LogoEtat s, LogoScene c, DecorMonde M, int l, int h, double jour) {
        final DecorLieux L = M.lieux;
        if (M.voilier.t < DecorVie.Voilier.DUREE) {
            double k = M.voilier.t / DecorVie.Voilier.DUREE, x = M.voilier.s > 0 ? -0.12 + 1.24 * k : 1.12 - 1.24 * k, y = L.hy * L.e + L.mer * 0.135 + 0.0016 * Math.sin(c.t * 1.1), w = 0.060 * L.ks;
            avec("image");
            carre(l, h, x, y - w * 0.80, w * M.voilier.s, w, 0.03 * Math.sin(c.t * 0.9));
            dessin(c, jour, 0, 2, "voilier");
        }
        for (DecorVie.Poissons.Poisson f : M.poissons.grands) {
            double pr = 0.40 + 0.75 * f.y, t2 = 0.062 * pr * f.taille, y = L.hy * L.e + L.mer * f.y;
            double force = doux(0.06, 0.24, f.y) * doux(1.06, 0.9, f.y) * doux(-0.16, 0.02, f.x) * doux(1.16, 0.98, f.x) * (0.80 + 0.35 * s.moyenne) * jour;
            if (force < 0.01) continue;
            avec("poisson");
            carre(l, h, f.x, y, t2 * 1.25, t2 * 0.50, f.a * 0.6);
            u("t", c.t);
            u("nage", f.nage);
            u("force", force);
            u("teinte", f.teinte);
            u("sens", f.s);
            image("vagues", "vagues");
            image("poisson", "poisson");
            carreau();
        }
        for (DecorVie.Nageurs.Nageur f : M.nageurs.liste) {
            if (f.x < -0.35 || f.x > 1.35) continue;
            double w = f.taille * (0.55 + 0.60 * f.y);
            avec("nageur");
            carre(l, h, f.x, L.hy * L.e + L.mer * f.y, w, w * 0.70, f.a);
            u("t", c.t);
            u("nage", f.nage);
            u("force", jour * doux(-0.30, -0.02, f.x) * doux(1.30, 1.02, f.x));
            u("genre", M.nageurs.raies ? 1 : 0);
            u("sens", f.s);
            image("vagues", "vagues");
            image("dessin", M.nageurs.raies ? "raie" : "tortue");
            carreau();
        }
        lumiere();
        int n = M.poissons.lueurs(points, L, c.t);
        if (jour < 1) for (int i = 0; i < n; i++) points[6 * i + 3] *= (float) jour;
        avec("gouttes");
        u("r", l, h);
        mouvant(points, n, 6, GLES20.GL_POINTS);
        for (DecorVie.Sauteur b : M.sauteurs) if (b.vivante && b.placee) sauteur(s, b, l, h, c.t, jour);
        int q = 0;
        for (int i = 0; i < M.eau.nb; i++) {
            DecorVie.Eau.Goutte g = M.eau.gouttes[i];
            double f = g.force * Math.min(1, g.age * 12) * Math.min(1, (g.vie - g.age) * 2.2) * jour;
            if (g.genre == DecorVie.Eau.BRUME) q = goutte(q, g.x, g.y, g.taille * (1 + g.age * 1.3), f, 1, g.teinte);
            else if (g.genre == DecorVie.Eau.ETINCELLE) q = goutte(q, g.x, g.y, g.taille * 1.7, f * (0.55 + 0.45 * Math.sin(g.age * 21 + g.teinte * 50)), 2, g.teinte);
            else for (int k = 0; k < 4; k++) q = goutte(q, g.x - g.vx * 0.013 * k, g.y - g.vy * 0.013 * k, g.taille * (1.25 - 0.22 * k), f * (0.95 - 0.21 * k), 0, g.teinte);      // elle file : une petite traînée
        }
        if (q == 0) return;
        lumiere();
        avec("gouttes");
        u("r", l, h);
        mouvant(points, q / 6, 6, GLES20.GL_POINTS);
    }
    private int goutte(int q, double x, double y, double taille, double force, double genre, double teinte) {
        if (q + 6 > points.length) return q;
        points[q] = (float) x; points[q + 1] = (float) y; points[q + 2] = (float) taille; points[q + 3] = (float) force; points[q + 4] = (float) genre; points[q + 5] = (float) teinte;
        return q + 6;
    }

    /** 4 bis. au premier plan : les palmiers, le muezzin sur son balcon, les lanternes. */
    private void pres(LogoEtat s, LogoScene c, DecorMonde M, int l, int h, double jour) {
        final DecorLieux L = M.lieux;
        final float la = (float) M.muezzin.la;
        couvrir();
        if (m.palmier != null) {
            double[] o = m.palmier;
            avec("image");
            carre(l, h, o[0] * L.ks, L.yk + o[1] * L.ks, o[2] * L.ks, o[3] * L.ks, 0);
            dessin(c, jour, 1, 0.83, "palmier");
        }
        avec("balcon");
        u("r", l, h);
        u("incl", c.inclX, c.inclY);
        quatre("place", L.balcon);
        u("t", c.t);
        u("m", s.moyenne);
        u("jour", jour);
        u("la", la);
        u("bas", L.brume);
        image("balcon", "balcon");
        image("vagues", "vagues");
        carreau();
        if (la > 0f) {
            avec("muezzin");
            u("r", l, h);
            u("incl", c.inclX, c.inclY);
            quatre("place", L.homme);
            u("t", c.t);
            u("m", s.moyenne);
            u("jour", jour);
            u("la", la);
            u("tete", M.muezzin.tete);
            image("homme", "homme");
            carreau();
            lumiere();
            avec("appel");
            carre(l, h, L.homme[0] + L.homme[2] / 2, L.homme[1] + L.homme[3] * 0.18, 0.42, 0.42, 0);
            u("t", c.t);
            u("ad", la * (M.muezzin.present ? 1 : 0.4));
            u("jour", jour);
            carreau();
        }
        couvrir();
        for (DecorVie.Lanternes.Lanterne f : M.lanternes.liste) {
            double w = 0.030 + 0.050 * f.p * f.p;
            avec("lanterne");
            carre(l, h, f.x, f.y, w, w * 1.5, 0.10 * Math.sin(f.age * 0.9 + f.h * 9));
            u("t", c.t + f.h * 50);
            u("force", jour * doux(0, 3, f.age) * doux(-0.12, 0.10, f.y) * (1 - 0.86 * doux(0.50, 0.42, Math.hypot(f.x - 0.5, f.y - 0.45 * L.e))));
            u("h", f.h);
            image("dessin", "lanterne");
            carreau();
        }
    }
    /** Un dessin posé dans le décor : le voilier, les palmiers. */
    private void dessin(LogoScene c, double force, double bouge, double bas, String image) {
        u("t", c.t);
        u("force", force);
        u("bouge", bouge);
        u("fond", m.BL);
        u("bas", bas);
        image("dessin", image);
        image("vagues", "vagues");
        carreau();
    }

    /** 5 bis. les ardoises et les 99 noms d'Allah. */
    private void noms(LogoEtat s, LogoScene c, DecorMonde M, int l, int h, float vue) {
        final DecorArdoises A = M.ardoises;
        for (int i = 0; i < A.nbGrands; i++) {
            DecorArdoises.Grand G = A.grands[i];
            if (G.o <= 0) continue;
            avec("lueurnom");
            carre(l, h, G.x, G.y, G.z * 2.5, G.z * 2.5, 0);
            u("t", c.t);
            u("force", G.o * vue);
            u("cor", m.or);
            carreau();
        }
        int n = A.points();
        couvrir();
        avec("ardoise");
        u("r", l, h);
        u("t", c.t);
        u("m", s.moyenne);
        u("cor", m.or);
        u("email", m.email);
        image("noms", "noms");
        envoyer(A.table, n * DecorArdoises.CHAMPS);
        GLES20.glVertexAttribPointer(0, 4, GLES20.GL_FLOAT, false, 40, 0);
        GLES20.glEnableVertexAttribArray(1);
        GLES20.glVertexAttribPointer(1, 4, GLES20.GL_FLOAT, false, 40, 16);
        GLES20.glEnableVertexAttribArray(2);
        GLES20.glVertexAttribPointer(2, 2, GLES20.GL_FLOAT, false, 40, 32);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, n);
        GLES20.glDisableVertexAttribArray(1);
        GLES20.glDisableVertexAttribArray(2);
        // sous le grand Nom, ou au milieu du ciel pour le chapelet
        DecorArdoises.Texte t = A.texte;
        if (A.ecrit && t.o > 0.01) {
            if (t.seul) {
                avec("nom");
                carre(l, h, 0.5, t.y - t.h * 0.62, t.h * 0.80, t.h * 0.80, 0);
                u("cor", m.or);
                u("cel", t.nom % 10, t.nom / 10);
                u("force", t.o * vue);
                u("taille", t.h * 1.6 * l);
                image("noms", "noms");
                carreau();
            }
            if (ecrire(t.nom, t.nom2, t.court)) {
                avec("texte");
                carre(l, h, 0.5, t.y + (t.seul ? t.h * 0.42 : 0), t.w, t.w * 0.25, 0);
                u("force", t.o * vue);
                image("texte", "texte");
                carreau();
            }
        }
        lumiere();
    }

    private void cometes(LogoScene c, boolean devant, float e, int l, int h) {
        int n = c.ruban(points, devant, e);
        if (n == 0) return;
        avec("ruban");
        mouvant(points, n, LogoScene.CHAMPS, GLES20.GL_TRIANGLE_STRIP);
        n = c.poudre(points, devant, e);
        avec("poudre");
        u("r", l, h);
        mouvant(points, n, LogoScene.CHAMPS, GLES20.GL_POINTS);
    }

    // ------------------------------------------------------------------ la baleine et les dauphins : une bande souple qui suit leur dos
    private void sauteur(LogoEtat s, DecorVie.Sauteur b, int l, int h, float t, double jour) {
        double force = doux(-0.62, -0.30, b.tau) * doux(1.72, 1.35, b.tau) * jour, bat = 0.5 + 0.5 * Math.sin(b.tau * 5.2 - 0.6);
        double[] F = b.aile;
        couvrir();
        int n = bande(b, true);
        corps(s, b, l, h, t, force, b.sens, 0, 1, n);
        n = nageoire(b, F[0], F[1] + 0.032, 0.75 + 0.75 * bat, 0.92);
        corps(s, b, l, h, t, force, -b.sens, 1, 0, n);
        n = bande(b, false);
        corps(s, b, l, h, t, force, b.sens, 0, 0, n);
        n = nageoire(b, F[0], F[1], 0.55 + 0.95 * bat, 1.0);
        corps(s, b, l, h, t, force, -b.sens, 0, 0, n);
    }
    private void corps(LogoEtat s, DecorVie.Sauteur b, int l, int h, float t, double force, double sens, int ombre, int miroir, int n) {
        avec("baleine");
        u("r", l, h);
        u("t", t);
        u("eau", b.surf);
        u("m", s.moyenne);
        u("sens", sens);
        u("dore", m.O);
        u("ciel", m.T);
        u("force", force);
        u("ombre", ombre);
        u("miroir", miroir);
        image("baleine", b.image);
        image("relief", "relief_" + b.image);
        image("vagues", "vagues");
        mouvant(points, n, 6, GLES20.GL_TRIANGLE_STRIP);
    }
    private int bande(DecorVie.Sauteur b, boolean retourne) {
        int n = 0;
        for (double[] p : b.dos) for (int c = -1; c <= 1; c += 2) {
            double z = 0.165 * c, nx = -p[3] * b.sens, ny = p[2] * b.sens, X = p[0] + nx * z * b.lonM, Y = p[1] - ny * z * b.lonM;       // travers : le dos est toujours en haut
            n = sommet(n, X, retourne ? 2 * b.surf - Y : Y, (1.18 - p[4]) / 1.20, (0.165 - z) / 0.48, p[2], retourne ? -p[3] : p[3]);
        }
        return n / 6;
    }
    /** La nageoire s'ouvre et bat, attachée au flanc. */
    private int nageoire(DecorVie.Sauteur b, double q0, double z0, double an, double ech) {
        double[] p = b.dos[(int) Math.round((q0 + 0.02) / 1.20 * DecorVie.Sauteur.DOS)], F = b.aile;
        double nx = -p[3] * b.sens, ny = p[2] * b.sens, X = p[0] + nx * z0 * b.lonM, Y = -(p[1] - ny * z0 * b.lonM);
        double c = Math.cos(an), k = Math.sin(an), fx = -c * p[2] - k * nx, fy = -c * p[3] - k * ny, wx = k * p[2] - c * nx, wy = k * p[3] - c * ny;
        int n = 0;
        for (int i = 0; i <= 4; i++) for (int w = -1; w <= 1; w += 2) {
            double u = i / 4.0, lg = (u * F[2] - 0.015) * b.lonM * ech, la = w * F[3] * b.lonM * ech, pl = -0.05 * u * u * b.lonM;       // elle plie un peu
            n = sommet(n, X + fx * lg + wx * (la + pl), -(Y + fy * lg + wy * (la + pl)), (1.18 - F[5] - u * F[2]) / 1.20, (0.165 + F[4] - w * F[3]) / 0.48, -fx, -fy);
        }
        return n / 6;
    }
    private int sommet(int n, double a, double b, double c, double d, double e, double f) {
        points[n] = (float) a; points[n + 1] = (float) b; points[n + 2] = (float) c; points[n + 3] = (float) d; points[n + 4] = (float) e; points[n + 5] = (float) f;
        return n + 6;
    }

    // ------------------------------------------------------------------ le décor s'allège avant le logo, si la carte graphique peine
    private static final float[] ECHELLES = {1f, 0.84f, 0.70f, 0.58f};
    /** En millisecondes : le temps permis pour le ciel, La Mecque et la mer. */
    static final float PERMIS = 5.5f;
    private int niveau = 0, passer = 2, mesures = 0, montees = 0, bons = 0;
    private float somme = 0f, moyenne = 0f;
    private long monteeA = 0;
    boolean automatique = true;
    /** Moins de 1 quand il y a peu d'images par seconde : la carte graphique tourne au ralenti, son temps compte moins. */
    float part = 1f;
    private float echelle() { return ECHELLES[niveau]; }
    float moyenne() { return moyenne; }
    int largeur() { return toileL; }
    private void mesurer(float ms) {
        if (!automatique) return;
        if (passer > 0) { passer--; return; }
        somme += ms * part;
        if (++mesures < 12) return;
        moyenne = somme / mesures;
        somme = 0f;
        mesures = 0;
        if (moyenne > PERMIS && niveau < ECHELLES.length - 1) { niveau++; bons = 0; return; }
        float plus = niveau > 0 ? ECHELLES[niveau - 1] / ECHELLES[niveau] : 9f;
        bons = moyenne * plus * plus < PERMIS * 0.6f ? bons + 1 : 0;
        long ici = SystemClock.elapsedRealtime();
        if (ici - monteeA > 10 * 60_000L) montees = 0;
        if (bons >= 20 && montees < 3) { bons = 0; montees++; niveau--; monteeA = ici; }      // longtemps très à l'aise : un cran plus fin
    }

    // ------------------------------------------------------------------ la prononciation et le sens d'un Nom (ou des deux Noms d'une paire), écrits une fois dans une image
    private int ecrits = -1;
    private volatile Object[] ecriture = null;         // la clé, puis l'image quand elle est prête
    private Typeface lettre, grasse;

    /** Vrai : le texte est prêt. Il s'écrit dans un fil à part, sans gêner le dessin. */
    private boolean ecrire(int n, int n2, boolean court) {
        int cle = n * 400 + (n2 + 1) * 2 + (court ? 1 : 0);
        if (ecrits == cle) return true;
        Object[] x = ecriture;
        if (x != null && (int) x[0] == cle) {
            if (x[1] == null) return false;
            Bitmap b = (Bitmap) x[1];
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, T.get("texte"));
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0);
            b.recycle();
            ecriture = null;
            ecrits = cle;
            return true;
        }
        if (x != null && x[1] == null) return false;                                      // le texte d'avant n'est pas fini
        ecriture = new Object[]{cle, null};
        fil(() -> { Bitmap b = page(n, n2, court); Object[] y = ecriture; if (y != null && (int) y[0] == cle) ecriture = new Object[]{cle, b}; }, "ecrireNom");
        return false;
    }
    private Bitmap page(int n, int n2, boolean court) {
        if (lettre == null) {
            lettre = Typeface.createFromAsset(app.getAssets(), "decor/ReemKufi-Regular.ttf");
            grasse = Typeface.createFromAsset(app.getAssets(), "decor/ReemKufi-Medium.ttf");
        }
        Bitmap b = Bitmap.createBitmap(1024, 256, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        final int or = Color.rgb(255, 217, 143), blanc = Color.rgb(255, 244, 220), pale = Color.rgb(232, 201, 138);
        String dit = NomsAllah.TOUS[n][0], sens = NomsAllah.TOUS[n][1];
        if (n2 < 0) {
            boolean deux = !sens.equals(dit);
            ligne(c, dit, 512, 62, 92, or, grasse, 980);
            if (deux) ligne(c, sens, 512, 152, 62, blanc, lettre, 980);
            if (!court) ligne(c, n + 1 + " / 99", 512, deux ? 222 : 150, 40, pale, lettre, 980);
            return b;
        }
        for (int i = 0; i < 2; i++) {                  // de droite à gauche, comme les Noms
            int k = i == 0 ? n : n2, x = i == 0 ? 773 : 251;
            ligne(c, NomsAllah.TOUS[k][0], x, 66, 66, or, grasse, 490);
            ligne(c, NomsAllah.TOUS[k][1], x, 132, 44, blanc, lettre, 490);
            ligne(c, k + 1 + " / 99", x, 186, 32, pale, lettre, 490);
        }
        return b;
    }
    private static void ligne(Canvas c, String s, float x, float y, float taille, int couleur, Typeface f, float max) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        p.setTypeface(f);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(taille);
        if (Build.VERSION.SDK_INT >= 29) p.setWordSpacing(taille * 0.10f);
        float l = p.measureText(s);
        if (l > max) p.setTextSize((float) Math.floor(taille * max / l));
        Paint.FontMetrics m = p.getFontMetrics();
        p.setColor(couleur);
        p.setShadowLayer(13f, 0f, 0f, Color.argb(242, 0, 10, 16));
        float bas = y - (m.ascent + m.descent) / 2f;
        c.drawText(s, x, bas, p);
        c.drawText(s, x, bas, p);
    }

    // ------------------------------------------------------------------ les images, lues dans un fil à part : trois d'avance au plus, pour ne pas remplir la mémoire
    private static final class Livraison {
        final int nb;
        private final ArrayBlockingQueue<Object[]> file = new ArrayBlockingQueue<>(3);
        private volatile boolean fini = false;

        Livraison(Context app, String[] fichiers) {
            nb = fichiers.length;
            fil(() -> {
                for (String f : fichiers) {
                    Object x;
                    try { x = lire(app, f); if (x == null) x = new Exception(f); } catch (Throwable e) { x = e; }
                    Object[] colis = {f, x};
                    try { while (!fini && !file.offer(colis, 200, TimeUnit.MILLISECONDS)) ; } catch (InterruptedException e) { return; }
                    if (fini) return;
                }
            }, "imagesDecor");
        }
        Object[] voir() { return file.poll(); }
        Object[] attendre() throws Exception {
            Object[] x = file.poll(15, TimeUnit.SECONDS);
            if (x == null) throw new Exception("images trop longues à lire");
            return x;
        }
        void arreter() {
            fini = true;
            for (Object[] x; (x = file.poll()) != null; ) if (x[1] instanceof Bitmap) ((Bitmap) x[1]).recycle();
        }
        private static Bitmap lire(Context app, String fichier) throws Exception {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inScaled = false;
            o.inPreferredConfig = Bitmap.Config.ARGB_8888;
            o.inPremultiplied = !fichier.startsWith("logo/");         // les images du logo gardent leurs quatre nombres intacts, comme avant
            try (InputStream i = app.getAssets().open(fichier)) { return BitmapFactory.decodeStream(i, null, o); }
        }
    }
    private static void fil(Runnable r, String nom) {
        Thread t = new Thread(r, nom);
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        t.start();
    }

    private void recevoir(Object[] colis, HashMap<String, Integer> ou) throws Exception {
        if (colis[1] instanceof Throwable) throw new Exception(colis[0] + " " + ((Throwable) colis[1]).getMessage());
        String nom = court((String) colis[0]);
        Bitmap b = (Bitmap) colis[1];
        int t = texture("vagues".equals(nom));
        ou.put(nom, t);
        if ("noms".equals(nom)) gris(b); else GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0);
        b.recycle();
        if ("vagues".equals(nom)) GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D);
    }
    /** Les 99 noms n'ont pas de couleur : un seul nombre par point, quatre fois moins de mémoire. */
    private static void gris(Bitmap b) throws Exception {
        int l = b.getWidth(), h = b.getHeight(), pas = 100;
        if (l != NOMS_COTE || h != NOMS_COTE) throw new Exception("noms " + l + " x " + h);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, l, h, 0, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, null);
        int[] p = new int[l * pas];
        byte[] o = new byte[l * pas];
        ByteBuffer d = ByteBuffer.allocateDirect(o.length);
        for (int y = 0; y < h; y += pas) {
            b.getPixels(p, 0, l, 0, y, l, pas);
            for (int i = 0; i < p.length; i++) o[i] = (byte) (p[i] >> 16);
            d.clear();
            d.put(o).position(0);
            GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, y, l, pas, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, d);
        }
    }

    // ------------------------------------------------------------------ les outils
    private Prog en;                                   // le programme en cours
    private int unite = 0;
    private void avec(String n) { en = P.get(n); unite = 0; GLES20.glUseProgram(en.p); }
    private int ou(String n) { Integer i = en.u.get(n); return i == null ? -1 : i; }
    private void u(String n, double x) { GLES20.glUniform1f(ou(n), (float) x); }
    private void u(String n, double x, double y) { GLES20.glUniform2f(ou(n), (float) x, (float) y); }
    private void u(String n, double x, double y, double z, double w) { GLES20.glUniform4f(ou(n), (float) x, (float) y, (float) z, (float) w); }
    private void u(String n, float[] c) { GLES20.glUniform3f(ou(n), c[0], c[1], c[2]); }
    private void quatre(String n, double[] c) { u(n, c[0], c[1], c[2], c[3]); }
    private void voix(LogoEtat s) { u("a", s.voix); u("l", s.ecoute); u("p", s.parole); }
    private void lieu(DecorMonde M) { u("lieu", M.lieux.yk, M.lieux.ks, M.lieux.hy, M.muezzin.la); }
    private void image(String n, String texture) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unite);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, T.get(texture));
        GLES20.glUniform1i(ou(n), unite++);
    }
    /** Un carré posé dans l'image : centre et demi-taille (en largeurs d'écran), angle. */
    private void carre(int l, int h, double x, double y, double dl, double dh, double angle) { u("r", l, h); u("place", x, y, dl, dh); u("angle", angle); }

    private void plein() { GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, triangle); GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, 0); GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3); }
    private void carreau() { GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, carre); GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, 0); GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4); }
    private void semis(int b, int n) { GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, b); GLES20.glVertexAttribPointer(0, 4, GLES20.GL_FLOAT, false, 0, 0); GLES20.glDrawArrays(GLES20.GL_POINTS, 0, n); }
    private void envoyer(float[] d, int n) {
        if (envoi.capacity() < n) envoi = tas(n);
        envoi.clear();
        envoi.put(d, 0, n).position(0);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vif);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, n * 4, envoi, GLES20.GL_STREAM_DRAW);
    }
    /** Des points qui changent à chaque image : quatre champs, puis le reste. */
    private void mouvant(float[] d, int n, int champs, int genre) {
        if (n == 0) return;
        envoyer(d, n * champs);
        GLES20.glVertexAttribPointer(0, 4, GLES20.GL_FLOAT, false, champs * 4, 0);
        GLES20.glEnableVertexAttribArray(1);
        GLES20.glVertexAttribPointer(1, champs - 4, GLES20.GL_FLOAT, false, champs * 4, 16);
        GLES20.glDrawArrays(genre, 0, n);
        GLES20.glDisableVertexAttribArray(1);
    }
    /** Pareil, mais le champ donné baisse avec la lumière du réveil. */
    private void mouvantSous(float[] d, int n, int champs, int genre, double jour, int champ) {
        if (jour < 1) for (int i = 0; i < n; i++) d[i * champs + champ] *= (float) jour;
        mouvant(d, n, champs, genre);
    }
    private static void lumiere() { GLES20.glBlendFuncSeparate(GLES20.GL_ONE, GLES20.GL_ONE, GLES20.GL_ZERO, GLES20.GL_ONE); }
    private static void couvrir() { GLES20.glBlendFuncSeparate(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ZERO, GLES20.GL_ONE); }

    private static FloatBuffer tas(int n) { return ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer(); }
    private static float[] auHasard(Hasard h, int n) { float[] g = new float[n * 4]; for (int i = 0; i < g.length; i++) g[i] = (float) h.x(); return g; }
    private static int tampon(float[] f) {
        int[] b = new int[1];
        GLES20.glGenBuffers(1, b, 0);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, b[0]);
        FloatBuffer d = tas(f.length);
        d.put(f).position(0);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, f.length * 4, d, GLES20.GL_STATIC_DRAW);
        return b[0];
    }

    /** Les rubans du halo : neuf familles de fils, leurs voiles, et les petites comètes du dedans. */
    private static float[] halo() {
        ArrayList<float[]> v = new ArrayList<>();
        for (int f = 0; f < 9; f++) bande(v, f, 0.5f, 1, 168);
        for (int f = 0; f < 9; f++) for (int j = 0; j < 6; j++) bande(v, f, j / 5f, 0, 168);
        for (int f = 0; f < 4; f++) bande(v, f, 0, 2, 40);
        float[] r = new float[v.size() * 5];
        for (int i = 0; i < v.size(); i++) System.arraycopy(v.get(i), 0, r, 5 * i, 5);
        return r;
    }
    private static void bande(ArrayList<float[]> v, int f, float fil, int genre, int n) {
        for (int i = 0; i <= n; i++) for (int c = -1; c <= 1; c += 2) {
            float[] s = {i / (float) n, c, f, fil, genre};
            if (i == 0 && c < 0 && !v.isEmpty()) { v.add(v.get(v.size() - 1)); v.add(s); }      // on relie au ruban d'avant sans rien dessiner
            v.add(s);
        }
    }

    /** La place de chaque étoile dans les mots « Maman je t'aime » : x, y, force, coeur. */
    private float[] message() throws Exception {
        byte[] o = lire(app, "logo/message.bin");
        float[] f = new float[o.length / 2];
        for (int i = 0; i < f.length; i++) f[i] = ((o[2 * i] & 0xff) << 8 | o[2 * i + 1] & 0xff) / 65535f * (i % 4 == 1 ? 0.25f : 1f);
        return f;
    }

    private static int texture(boolean repete) {
        int[] t = new int[1];
        GLES20.glGenTextures(1, t, 0);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t[0]);
        int bord = repete ? GLES20.GL_REPEAT : GLES20.GL_CLAMP_TO_EDGE;
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, bord);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, bord);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, repete ? GLES20.GL_LINEAR_MIPMAP_LINEAR : GLES20.GL_LINEAR);
        return t[0];
    }

    private void programme(String nom, String v, String f, String attributs, String noms, String tete) throws Exception {
        Prog x = new Prog();
        int a = code(GLES20.GL_VERTEX_SHADER, v, tete), b = code(GLES20.GL_FRAGMENT_SHADER, f, tete);
        x.p = GLES20.glCreateProgram();
        GLES20.glAttachShader(x.p, a);
        GLES20.glAttachShader(x.p, b);
        String[] l = attributs.split(" ");
        for (int i = 0; i < l.length; i++) GLES20.glBindAttribLocation(x.p, i, l[i]);
        GLES20.glLinkProgram(x.p);
        GLES20.glDeleteShader(a);                      // ils partiront avec le programme
        GLES20.glDeleteShader(b);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(x.p, GLES20.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) throw new Exception(v + " " + f + " " + GLES20.glGetProgramInfoLog(x.p));
        for (String n : noms.split(" ")) if (!n.isEmpty()) x.u.put(n, GLES20.glGetUniformLocation(x.p, n));
        Prog avant = P.put(nom, x);
        if (avant != null) GLES20.glDeleteProgram(avant.p);
    }
    private int code(int genre, String fichier, String tete) throws Exception {
        int s = GLES20.glCreateShader(genre);
        GLES20.glShaderSource(s, tete + sansAccents(new String(lire(app, fichier), "UTF-8")));
        GLES20.glCompileShader(s);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) throw new Exception(fichier + " " + GLES20.glGetShaderInfoLog(s));
        return s;
    }
    /** Certaines cartes graphiques refusent les accents, même dans les commentaires. */
    private static String sansAccents(String s) { return s.replaceAll("//[^\n]*", "").replaceAll("[^\\x00-\\x7F]", ""); }

    private static byte[] lire(Context app, String fichier) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try (InputStream i = app.getAssets().open(fichier)) {
            byte[] b = new byte[8192];
            for (int n; (n = i.read(b)) > 0; ) o.write(b, 0, n);
        }
        return o.toByteArray();
    }
}
