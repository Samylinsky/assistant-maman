package fr.maman.vocal;
import java.lang.reflect.Method;
/** Des moments choisis, dessinés par le vrai code. usage : fichier modèle largeur hauteur moment */
final class EssaiScenes {
    public static void main(String[] a) throws Exception {
        Ecran.ouvrir(16, 16);
        for (String z : a) {
            String[] q = z.split(":"); int n = Integer.parseInt(q[1]), l = Integer.parseInt(q[2]), h = Integer.parseInt(q[3]); String moment = q[4];
            Ecran.ouvrir(l, h); Hasard x = new Hasard(77 + n); LogoEtat etat = new LogoEtat(); LogoScene scene = new LogoScene(5); DecorMonde M = new DecorMonde(x); M.habiter(DecorModele.TOUS[n - 1]);
            DecorPeintre p = new DecorPeintre(new android.content.Context(), M.modele, x); p.automatique = false; scene.lever(); M.lieux.placer(h / (double) l, M.modele); double fin = 8; boolean parle = false; float jour = 1;
            if (moment.startsWith("lever")) fin = Double.parseDouble(moment.substring(5));
            double[] t = {0};
            Runnable pas = () -> { boolean pa = PARLE[0]; etat.avancer(1 / 60f, pa ? (float) Math.max(0, 0.55 + 0.45 * Math.sin(etat.t * 9)) : 0, false); if (M.ardoises.occupe()) scene.patienter(4); scene.avancer(1 / 60f, etat.repos(), false, h / (float) l); M.avancer(1 / 60.0, scene, etat.repos(), false, false); t[0] += 1 / 60.0; };
            PARLE[0] = false;
            if (!moment.startsWith("lever")) {
                for (int i = 0; i < 300; i++) pas.run();
                if (moment.equals("parle")) { PARLE[0] = true; for (int i = 0; i < 200; i++) pas.run(); }
                if (moment.equals("message")) { scene.patienter(0); while (scene.message < 0) { M.ardoises.rentrer(); pas.run(); } while (scene.message < 8.6f) pas.run(); }
                if (moment.equals("tour")) { while (scene.message < 0) { M.ardoises.rentrer(); pas.run(); } while (scene.message < 10.2f) pas.run(); }
                if (moment.startsWith("saut")) { M.lancer(n == 2 || n == 4 ? DecorModele.DAUPHINS : DecorModele.MAMAN, scene); double f = t[0] + Double.parseDouble(moment.substring(4)); while (t[0] < f) pas.run(); }
                if (moment.equals("etoiles")) { M.lancer(DecorModele.ETOILES, scene); for (int i = 0; i < 170; i++) pas.run(); }
                if (moment.equals("priere")) { M.tawaf.prier(); while (M.tawaf.mode != DecorTawaf.PRIERE || M.tawaf.t < 15) pas.run(); }
                if (moment.equals("colombes")) { M.lancer(DecorModele.COLOMBES, scene); for (int i = 0; i < 480; i++) pas.run(); }
                if (moment.equals("nageurs")) { M.nageurs.lancer(); for (int i = 0; i < 520; i++) pas.run(); }
                if (moment.equals("mur") || moment.equals("arche") || moment.equals("rosace") || moment.equals("chapelet") || moment.equals("paire")) { M.ardoises.rentrer(); if (moment.equals("paire")) { EssaiDecor.mettre(M.ardoises, "nom", 20); } M.ardoises.jouer(moment.equals("mur") ? 6 : moment.equals("arche") ? 4 : moment.equals("rosace") ? 5 : moment.equals("paire") ? 0 : 3, M.lieux.haut); for (int i = 0; i < 700; i++) pas.run(); }
                if (moment.equals("reveil")) { scene.reveil(30); M.reveil(); for (int i = 0; i < 20; i++) pas.run(); }
            } else while (t[0] < fin) pas.run();
            for (int i = 0; i < 4; i++) { p.image(etat, scene, M, l, h, System.nanoTime() + i * 100_000_000L); Thread.sleep(moment.equals("paire") ? 1200 : 80); }
            int e = android.opengl.GLES20.glGetError(); if (e != 0) System.out.println("ERREUR DE DESSIN " + e);
            javax.imageio.ImageIO.write(Ecran.lire(l, h), "png", new java.io.File("out/" + q[0] + ".png")); System.out.println(z + " " + (M.ardoises.ecrit ? M.ardoises.texte.nom + 1 : 0));
        }
    }
    static final boolean[] PARLE = {false};
}
