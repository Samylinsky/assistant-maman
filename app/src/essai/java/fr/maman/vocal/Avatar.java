package fr.maman.vocal;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

import java.io.InputStream;

/** Appli de test : le logo vivant, à la place du visage. Il écoute la vraie voix de l'assistante (Niveau). */
final class Avatar {
    private Avatar() { }

    /** Le logo en plein écran. calme : par-dessus une vidéo ou un appel, il travaille moins. */
    static View creer(Context c, boolean calme) {
        FrameLayout cadre = new FrameLayout(c);
        cadre.setBackgroundColor(Color.BLACK);
        cadre.addView(new LogoVue(c, calme, () -> MainActivity.ecran != null && MainActivity.ecran.discute(), () -> {
            cadre.removeAllViews();                     // la carte graphique n'a pas voulu : le logo sans mouvement
            ImageView i = new ImageView(c);
            i.setImageBitmap(dessin(c, "logo.jpg"));
            cadre.addView(i);
        }));
        return cadre;
    }

    static Bitmap dessin(Context c, String fichier) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        o.inPremultiplied = false;
        try (InputStream i = c.getAssets().open("logo/" + fichier)) { return BitmapFactory.decodeStream(i, null, o); }
        catch (Exception e) { return null; }
    }

    static String diagnostic() { return "Logo : " + LogoVue.mesure; }
}
