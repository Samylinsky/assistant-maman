package fr.maman.vocal;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

/**
 * Appli de test : la petite croix sur le logo, pour quelqu'un qui voit. Un simple toucher l'enlève.
 * En haut à droite ; pendant un appel, en haut à gauche (à droite, c'est le haut-parleur), et là il faut la garder 2 secondes.
 * Ce n'est qu'un dessin : les touchers sont vus par la vitre (AppuiWhatsApp).
 */
class CroixVue extends View {
    static final int GARDER_MS = 2000;
    private final float d = getResources().getDisplayMetrics().density;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private boolean gauche = false;
    private long depuis = 0;

    CroixVue(Context c) { super(c); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }

    void placer(boolean aGauche, boolean visible) {
        int v = visible ? VISIBLE : GONE;
        if (getVisibility() != v) setVisibility(v);
        if (gauche != aGauche) { gauche = aGauche; invalidate(); }
    }

    /** Centre de la croix, en largeur : à 38 dp du bord. */
    static float centreX(boolean gauche, float largeur, float d) { return gauche ? 38 * d : largeur - 38 * d; }
    static float centreY(float d) { return 74 * d; }

    /** Le doigt est sur la croix ? Une zone un peu plus large que le dessin. Pendant un appel, encore plus : là, il faut garder le doigt. */
    boolean dessus(float x, float y) {
        float z = (gauche ? 38 : 32) * d;
        return getVisibility() == VISIBLE && Math.abs(x - centreX(gauche, getWidth(), d)) < z && Math.abs(y - centreY(d)) < z;
    }

    private boolean longue = false;
    /** longue : il faut la garder, le cercle se remplit. */
    void appuyer(boolean oui, boolean longue) { depuis = oui ? SystemClock.uptimeMillis() : 0; this.longue = longue; invalidate(); }

    @Override protected void onDraw(Canvas c) {
        float x = centreX(gauche, getWidth(), d), y = centreY(d), k = depuis == 0 ? 0 : Math.min(1f, (SystemClock.uptimeMillis() - depuis) / (float) GARDER_MS), t = 7 * d;
        p.setStyle(Paint.Style.FILL);
        p.setColor(depuis == 0 ? 0x66000814 : 0xB3000814);
        c.drawCircle(x, y, 18 * d, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.4f * d);
        p.setColor(0x80E8C583);
        c.drawCircle(x, y, 18 * d, p);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(2.4f * d);
        p.setColor(depuis == 0 ? 0xD9FFFFFF : 0xFFFFFFFF);
        c.drawLine(x - t, y - t, x + t, y + t, p);
        c.drawLine(x - t, y + t, x + t, y - t, p);
        if (depuis == 0 || !longue) return;
        p.setStrokeWidth(4 * d);                        // le cercle se remplit pendant les 2 secondes
        p.setColor(0xFFFFC66B);
        r.set(x - 24 * d, y - 24 * d, x + 24 * d, y + 24 * d);
        c.drawArc(r, -90, 360 * k, false, p);
        postInvalidateOnAnimation();
    }
}
