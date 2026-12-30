package fr.maman.vocal;
import android.content.Context; import android.graphics.*;
/** Le strict nécessaire d'Avatar, pour essayer LogoVue. */
final class Avatar { static final int VIVANT = 0, FIXE = 1, PLANTAGES_MAX = 2;
    static int decor(Context c) { return c.getSharedPreferences("ecran", 0).getInt("decor", 0); } static void decor(Context c, int n) { c.getSharedPreferences("ecran", 0).edit().putInt("decor", n).apply(); LogoVue.decorChoisi(c); }
    static Bitmap dessin(Context c, String f) { BitmapFactory.Options o = new BitmapFactory.Options(); o.inScaled = false; o.inPremultiplied = false; try (java.io.InputStream i = c.getAssets().open("logo/" + f)) { return BitmapFactory.decodeStream(i, null, o); } catch (Exception e) { return null; } } }
