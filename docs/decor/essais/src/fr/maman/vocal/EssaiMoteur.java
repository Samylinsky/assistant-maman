package fr.maman.vocal;
import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.SurfaceTexture;
import android.opengl.EGL14;
import android.os.SystemClock;
import android.view.Choreographer;
import java.lang.reflect.Field;
import java.util.*;
import java.util.function.BooleanSupplier;
/** Le vrai moteur du logo, du démarrage à la fin, avec tous les accidents que j'imagine. */
final class EssaiMoteur {
    static int rates = 0; static long t0 = System.nanoTime();
    static void dire(String s) { System.out.printf(Locale.ROOT, "%6.1f  %s%n", (System.nanoTime() - t0) / 1e9, s); }
    static void vrai(String s, boolean b) { dire((b ? "OK    " : "RATÉ  ") + s); if (!b) rates++; }
    static boolean attendre(double s, BooleanSupplier b) throws Exception { long f = System.nanoTime() + (long) (s * 1e9); while (System.nanoTime() < f) { if (b.getAsBoolean()) return true; Thread.sleep(20); } return b.getAsBoolean(); }
    static Object champ(Object o, String n) { try { Class<?> c = o instanceof Class ? (Class<?>) o : o.getClass(); Field f = c.getDeclaredField(n); f.setAccessible(true); return f.get(o instanceof Class ? null : o); } catch (Exception e) { throw new RuntimeException(e); } }
    static Object moteur() { return champ(LogoVue.class, "actuel"); }
    static String decor() { Object p = champ(moteur(), "peintre"); return p == null ? "ancien" : ((DecorPeintre) p).modele().nom; }
    static int textures() { Object p = champ(moteur(), "peintre"); return p == null ? 0 : ((Map<?, ?>) champ(p, "T")).size(); }
    static LogoScene scene() { return (LogoScene) champ(moteur(), "scene"); }
    static void heure(int h) { Calendar u = Calendar.getInstance(TimeZone.getTimeZone("UTC")); int d = (h - u.get(Calendar.HOUR_OF_DAY) + 36) % 24 - 12; TimeZone.setDefault(new SimpleTimeZone(d * 3600000, "essai" + h)); }
    static final class Vue { final SurfaceTexture s = new SurfaceTexture(); final LogoVue v; volatile int vivant = 0, fixe = 0; Vue(Context c, boolean calme, int mode, int l, int h) { v = new LogoVue(c, calme, mode, () -> false, new LogoVue.Suite() { public void vivant() { vivant++; } public void fixe() { fixe++; } }); v.onSurfaceTextureAvailable(s, l, h); } void fin() { v.onSurfaceTextureDestroyed(s); } int images() { return s.images; } }
    static boolean avance(Vue v) throws Exception { int n = v.images(); return attendre(4, () -> v.images() > n + 3); }
    static void photo(String f) throws Exception { EGL14.montrer = (e, x) -> { EGL14.montrer = null; try { javax.imageio.ImageIO.write(Ecran.lire(e.l, e.h), "png", new java.io.File("out/" + f)); } catch (Exception q) { q.printStackTrace(); } }; attendre(3, () -> EGL14.montrer == null); }

    public static void main(String[] a) throws Exception {
        Ecran.ouvrir(16, 16); Context c = new Context(); final int M = Integer.getInteger("mode", 300);
        if ("lent".equals(a.length > 0 ? a[0] : "")) { lent(c); fin(); return; }
        heure(18); Vue v = new Vue(c, false, M, 1080, 2340);
        vrai("il démarre", attendre(15, () -> v.vivant == 1)); vrai("à 18 h : Nuit d'or", decor().equals("Nuit d'or")); vrai("aucun départ raté gardé", Context.NOMBRES.getOrDefault("logo/departsVivant", 0) == 0 && Context.NOMBRES.getOrDefault("logo/departs", 0) == 0);
        int nb = textures(); attendre(3, () -> scene().aube() >= 1); photo("m_or.png");
        heure(22); Choreographer.vite = 4; vrai("à 22 h : la Pleine lune se lève toute seule", attendre(30, () -> decor().equals("Pleine lune"))); Choreographer.vite = 1; vrai("la lumière revient", attendre(8, () -> scene().aube() >= 1)); vrai("pas une image de trop (" + nb + " puis " + textures() + ")", Math.abs(textures() - nb) <= 1); photo("m_lune.png");
        Avatar.decor(c, 4); vrai("menu : Jardin turquoise tout de suite", attendre(6, () -> decor().equals("Jardin turquoise"))); attendre(5, () -> scene().aube() >= 1); photo("m_jardin.png");
        Avatar.decor(c, 5); Thread.sleep(150); Avatar.decor(c, 3); Thread.sleep(100); Avatar.decor(c, 4); Thread.sleep(30); Avatar.decor(c, 3); vrai("menu : des choix très rapides, le dernier gagne", attendre(8, () -> decor().equals("Aube de Fajr"))); Thread.sleep(1500); vrai("et il y reste", decor().equals("Aube de Fajr") && avance(v)); attendre(5, () -> scene().aube() >= 1);
        Avatar.decor(c, 9); vrai("menu : l'ancien décor", attendre(8, () -> decor().equals("ancien"))); vrai("il dessine", avance(v)); attendre(5, () -> scene().aube() >= 1); photo("m_ancien.png");
        Avatar.decor(c, 0); vrai("menu : de nouveau selon l'heure", attendre(8, () -> decor().equals("Pleine lune"))); vrai("il dessine", avance(v)); vrai("une seule carte graphique ouverte (" + EGL14.contextes + "), une surface (" + EGL14.surfaces + ")", EGL14.contextes == 1 && EGL14.surfaces == 1);
        Vue w = new Vue(c, true, M, 1080, 2340); vrai("le voile devant une autre application : presque tout de suite", attendre(2, () -> w.images() > 0)); vrai("les deux vues dessinent", avance(v) && avance(w));
        v.v.visible(false); vrai("seulement le voile", avance(w)); int n = v.images(); Thread.sleep(400); vrai("l'écran de Nour caché ne dessine plus", v.images() == n);
        Vue x = new Vue(c, true, M, 720, 1280); vrai("une vue d'une autre forme", avance(x)); x.fin(); vrai("elle s'en va", avance(w)); w.fin(); Thread.sleep(300); vrai("plus rien ne dessine, plus de surface en trop (" + EGL14.surfaces + ")", EGL14.surfaces == 1);
        heure(6); SystemClock.plus += 3600_000; v.v.visible(true); vrai("réveil à 6 h : l'Aube se lève", attendre(6, () -> decor().equals("Aube de Fajr"))); vrai("lumière", attendre(8, () -> scene().aube() >= 1 && scene().jour >= 1)); photo("m_aube.png");
        v.v.ecran(false); Thread.sleep(200); v.v.ecran(true); vrai("écran éteint puis rallumé", avance(v));
        EGL14.pannes = 1; vrai("la surface se perd une fois : il se rattrape", avance(v) && v.fixe == 0);
        v.v.onSurfaceTextureSizeChanged(v.s, 1080, 2000); vrai("la forme change", avance(v)); v.v.onSurfaceTextureSizeChanged(v.s, 2340, 1080); vrai("téléphone couché : rien ne casse", avance(v)); v.v.onSurfaceTextureSizeChanged(v.s, 1080, 2340); vrai("debout", avance(v));
        LogoScene.appel = true; Thread.sleep(300); LogoScene.appel = false;
        AssetManager.absent = "decor/homme4.webp"; Avatar.decor(c, 4); Thread.sleep(2500); vrai("une image manque pour l'autre décor : il garde le sien, avec sa lumière", decor().equals("Aube de Fajr") && v.fixe == 0 && avance(v) && scene().aube() >= 1); AssetManager.absent = null;
        Avatar.decor(c, 2); vrai("choisi dans le menu : on réessaie tout de suite", attendre(10, () -> decor().equals("Pleine lune")));
        AssetManager.abimer = "decor/decor.frag"; Avatar.decor(c, 1); vrai("la carte graphique refuse un dessin : l'ancien décor revient", attendre(12, () -> decor().equals("ancien")) && avance(v) && v.fixe == 0); AssetManager.abimer = null;
        vrai("les compteurs de départs sont à zéro", attendre(5, () -> Context.NOMBRES.getOrDefault("logo/departsVivant", 0) == 0 && Context.NOMBRES.getOrDefault("logo/departs", 0) == 0));
        v.fin(); Thread.sleep(300); vrai("fini : aucune surface (" + EGL14.surfaces + ")", EGL14.surfaces == 0);
        Context.NOMBRES.put("logo/departsVivant", 2); Vue y = new Vue(c, false, M + 1, 1080, 2340); vrai("l'appli s'est arrêtée deux fois avec ce décor : l'ancien", attendre(10, () -> y.vivant > 0) && decor().equals("ancien"));
        Avatar.decor(c, 0); vrai("le fils le redemande dans le menu", attendre(10, () -> decor().equals("Aube de Fajr")));
        y.fin(); Thread.sleep(200);
        AssetManager.abimer = "decor/halo.frag"; Vue z = new Vue(c, false, M + 2, 1080, 2340); vrai("au démarrage, un dessin refusé : l'ancien décor, sans arrêt", attendre(12, () -> z.vivant > 0) && decor().equals("ancien") && z.fixe == 0); AssetManager.abimer = null;
        fin();
    }
    /** Un téléphone très lent : le décor s'allège, puis l'ancien revient, puis le logo sans mouvement. */
    static void lent(Context c) throws Exception {
        heure(18); Vue v = new Vue(c, false, 0, 1080, 2340); vrai("il démarre", attendre(40, () -> v.vivant > 0 || v.fixe > 0)); dire("  " + decor() + " · " + LogoVue.mesure);
        attendre(60, () -> decor().equals("ancien") || v.fixe > 0); dire("  " + decor() + " · fixe " + v.fixe + " · " + LogoVue.mesure); vrai("trop lent : l'ancien décor revient d'abord", decor().equals("ancien")); attendre(40, () -> v.fixe > 0); dire("  " + LogoVue.mesure);
    }
    static void fin() { if (android.os.Looper.grave != null) { rates++; dire("RATÉ  une erreur grave : " + android.os.Looper.grave); } System.out.println(rates == 0 ? "TOUT EST BON" : rates + " RATÉS"); System.exit(rates == 0 ? 0 : 1); }
}
