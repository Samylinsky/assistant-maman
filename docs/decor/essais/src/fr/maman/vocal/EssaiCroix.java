package fr.maman.vocal;
/** Par-dessus une autre application : la croix est dessinée en rouge, là où elle est vraiment. */
final class EssaiCroix {
    public static void main(String[] a) throws Exception {
        int l = 1080, h = 2316; Ecran.ouvrir(l, h); int photo = 0;
        Hasard x = new Hasard(5); LogoEtat etat = new LogoEtat(); LogoScene scene = new LogoScene(5); DecorMonde M = new DecorMonde(x); M.habiter(DecorModele.TOUS[1]); DecorPeintre p = new DecorPeintre(new android.content.Context(), M.modele, x); p.automatique = false; scene.lever(); M.lieux.placer(h / (double) l, M.modele);
        boolean avant = false; double depuis = 0;
        for (int i = 0; i < 60 * 400 && photo < 5; i++) {
            etat.avancer(1 / 60f, 0, false); if (M.ardoises.occupe()) scene.patienter(4); scene.avancer(1 / 60f, etat.repos(), true, h / (float) l); M.avancer(1 / 60.0, scene, etat.repos(), true, false);
            boolean o = M.ardoises.occupe(); depuis = o && avant ? depuis + 1 / 60.0 : 0; avant = o;
            if (Math.abs(depuis - 7.5) < 1 / 120.0) { for (int k = 0; k < 4; k++) { p.image(etat, scene, M, l, h, System.nanoTime() + k * 100_000_000L); Thread.sleep(700); } java.awt.image.BufferedImage im = Ecran.lire(l, h); java.awt.Graphics2D g = im.createGraphics(); g.setColor(java.awt.Color.RED); g.setStroke(new java.awt.BasicStroke(5)); int cx = l - 38 * l / 412, cy = 74 * l / 412, r = 18 * l / 412; g.drawOval(cx - r, cy - r, 2 * r, 2 * r); javax.imageio.ImageIO.write(im, "png", new java.io.File("out/x" + ++photo + ".png")); System.out.println("photo " + photo + " à " + i / 60 + " s, Nom " + (M.ardoises.ecrit ? M.ardoises.texte.nom + 1 : 0)); }
        }
    }
}
