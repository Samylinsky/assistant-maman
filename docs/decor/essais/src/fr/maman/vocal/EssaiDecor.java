package fr.maman.vocal;
import java.lang.reflect.Field;
/** Le vrai code de l'appli, dessiné ici. usage : modèle secondes[,secondes…] sortie largeur hauteur [page] */
final class EssaiDecor {
    static void mettre(Object o, String n, Object v) throws Exception { Field f = o.getClass().getDeclaredField(n); f.setAccessible(true); f.set(o, v); }
    static Object lire(Object o, String n) throws Exception { Field f = o.getClass().getDeclaredField(n); f.setAccessible(true); return f.get(o); }
    public static void main(String[] a) throws Exception {
        int n = Integer.parseInt(a[0]), l = Integer.parseInt(a[3]), h = Integer.parseInt(a[4]); boolean page = a.length > 5;
        System.out.println(Ecran.ouvrir(l, h));
        Hasard x = new Hasard(11); for (int i = 0; i < 360; i++) x.x();      // comme la page : les grains des comètes d'abord
        LogoEtat etat = new LogoEtat(); LogoScene scene = new LogoScene(1); DecorMonde M = new DecorMonde(x); M.habiter(DecorModele.TOUS[n - 1]);
        long t0 = System.nanoTime(); DecorPeintre p = new DecorPeintre(new android.content.Context(), M.modele, x); p.automatique = false; System.out.println("prêt en " + (System.nanoTime() - t0) / 1000000 + " ms");
        scene.lever(); if (page) { mettre(scene, "attenteComete", 1e9f); mettre(scene, "attenteMessage", 1e9f); }
        double fait = 0; long calcul = 0; int pas = 0;
        for (String q : a[1].split(",")) {
            double vers = Double.parseDouble(q); int k = (int) Math.round((vers - fait) * 60); fait = vers;
            M.lieux.placer(h / (double) l, M.modele);
            for (int i = 0; i < k; i++) { long d = System.nanoTime(); etat.avancer(1 / 60f, niveau(etat.t), false); if (M.ardoises.occupe()) scene.patienter(4); scene.avancer(1 / 60f, etat.repos(), false, h / (float) l); M.avancer(1 / 60.0, scene, etat.repos(), false, false); calcul += System.nanoTime() - d; pas++; }
            for (int i = 0; i < 40; i++) { p.image(etat, scene, M, l, h, System.nanoTime() + i * 100_000_000L); Thread.sleep(i < 2 ? 120 : 1); if (i > 2) break; }
            android.opengl.GLES20.glFinish(); int e = android.opengl.GLES20.glGetError(); if (e != 0) System.out.println("ERREUR DE DESSIN " + e);
            javax.imageio.ImageIO.write(Ecran.lire(l, h), "png", new java.io.File(a[2].replace("%", q)));
        }
        System.out.println("calcul : " + calcul / pas / 1000 + " µs par image, " + M.tawaf.gens.length + " personnes, premier " + M.tawaf.gens[0].a + " tour de la mer " + M.eau.nb);
    }
    static float niveau(float t) { return PARLE == 0 ? 0 : (t % 6) > PARLE ? (float) Math.max(0, 0.5 + 0.5 * Math.sin(t * 7)) : 0; }
    static final int PARLE = Integer.getInteger("parle", 0);
}
