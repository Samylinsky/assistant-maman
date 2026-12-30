package fr.maman.vocal;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Grande tête jaune qui sourit. Quand elle écoute, elle ouvre la bouche. */
public class FaceView extends View {

    public static final int REPOS = 0, ECOUTE = 1, PARLE = 2;
    private int etat = REPOS;
    private final Paint jaune = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint noir = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trait = new Paint(Paint.ANTI_ALIAS_FLAG);

    public FaceView(Context c) {
        super(c);
        setBackgroundColor(Color.BLACK);
        jaune.setColor(Color.rgb(255, 230, 0));
        noir.setColor(Color.BLACK);
        trait.setColor(Color.BLACK);
        trait.setStyle(Paint.Style.STROKE);
        trait.setStrokeCap(Paint.Cap.ROUND);
        setContentDescription("Gardez le doigt sur l'écran pour parler");
    }

    private String info = "", entendu = "";
    private final Paint texte = new Paint(Paint.ANTI_ALIAS_FLAG);
    { texte.setColor(Color.WHITE); texte.setTextAlign(Paint.Align.CENTER); }

    /** Écran propre pour Hajja : ni texte en haut, ni texte en bas (le fils peut les remettre dans son menu). */
    private boolean textes = true;
    private String pourLeFils = "";
    private final Runnable effacer = () -> { pourLeFils = ""; invalidate(); };
    public void setTextes(boolean v) { textes = v; invalidate(); }
    /** Message utile au fils (téléchargement, test) : visible 20 secondes même quand l'écran est propre. */
    public void messageFils(String m) { messageFils(m, 20000); }
    public void messageFils(String m, long ms) {
        entendu = m; pourLeFils = m;
        removeCallbacks(effacer);
        postDelayed(effacer, ms);
        invalidate();
    }

    public void setInfo(String i) { info = i; invalidate(); }
    public void setEntendu(String e) { entendu = e; invalidate(); }

    /** Avec la vidéo de la dame derrière : on ne dessine plus la tête jaune, juste les textes. */
    private boolean sansVisage = false;
    public void setSansVisage(boolean v) {
        sansVisage = v;
        setBackgroundColor(v ? Color.TRANSPARENT : Color.BLACK);
        texte.setShadowLayer(v ? 6f : 0f, 0, 0, Color.BLACK);
        invalidate();
    }

    public void setEtat(int e) {
        etat = e;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float r = Math.min(w, h) * 0.42f;
        float cx = w / 2f, cy = h / 2f;

        if (sansVisage) {
            if (etat == ECOUTE) {          // elle écoute : cadre vert autour de l'écran
                Paint cadre = new Paint(Paint.ANTI_ALIAS_FLAG);
                cadre.setColor(Color.rgb(40, 200, 90));
                cadre.setStyle(Paint.Style.STROKE);
                cadre.setStrokeWidth(Math.min(w, h) * 0.03f);
                c.drawRect(0, 0, w, h, cadre);
            }
            if (textes) {
                texte.setTextSize(Math.min(w, h) * 0.045f);
                c.drawText(info, cx, h * 0.07f, texte);
            }
            texte.setTextSize(Math.min(w, h) * 0.055f);
            c.drawText(textes ? entendu : pourLeFils, cx, h * 0.94f, texte);
            return;
        }

        // halo quand elle écoute
        if (etat == ECOUTE) {
            Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
            halo.setColor(Color.rgb(90, 80, 0));
            c.drawCircle(cx, cy, r * 1.12f, halo);
        }
        c.drawCircle(cx, cy, r, jaune);

        // yeux
        float eyeY = cy - r * 0.25f, eyeDx = r * 0.35f;
        float eyeR = etat == ECOUTE ? r * 0.13f : r * 0.10f;
        c.drawCircle(cx - eyeDx, eyeY, eyeR, noir);
        c.drawCircle(cx + eyeDx, eyeY, eyeR, noir);

        // texte d'aide pour l'aidant (en haut et en bas)
        texte.setTextSize(Math.min(w, h) * 0.045f);
        c.drawText(info, cx, h * 0.07f, texte);
        texte.setTextSize(Math.min(w, h) * 0.055f);
        c.drawText(entendu, cx, h * 0.94f, texte);

        // bouche
        trait.setStrokeWidth(r * 0.08f);
        if (etat == ECOUTE) {
            c.drawOval(new RectF(cx - r * 0.18f, cy + r * 0.20f, cx + r * 0.18f, cy + r * 0.55f), noir);
        } else if (etat == PARLE) {
            c.drawArc(new RectF(cx - r * 0.45f, cy + r * 0.05f, cx + r * 0.45f, cy + r * 0.60f), 0, 180, true, noir);
        } else {
            c.drawArc(new RectF(cx - r * 0.50f, cy - r * 0.10f, cx + r * 0.50f, cy + r * 0.55f), 20, 140, false, trait);
        }
    }
}
