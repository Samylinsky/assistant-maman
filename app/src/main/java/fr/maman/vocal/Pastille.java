package fr.maman.vocal;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.SweepGradient;
import android.view.View;

/** Appli de test : le petit rond Nour, posé sur l'application quand quelqu'un qui voit a enlevé le logo. Un toucher le remet. */
class Pastille extends View {
    static final int TAILLE_DP = 46;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), anneau = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.Path lune = new android.graphics.Path();

    Pastille(Context c) {
        super(c);
        setContentDescription("Remettre Nour");
        setAlpha(0.88f);
        anneau.setStyle(Paint.Style.STROKE);
    }

    @Override protected void onSizeChanged(int l, int h, int ol, int oh) {
        anneau.setShader(new SweepGradient(l / 2f, h / 2f, new int[]{0xFFFFC66B, 0xFF1FD6CF, 0xFFFFC66B, 0xFF12A86B, 0xFFFFC66B}, null));
        anneau.setStrokeWidth(l * 0.075f);
        lune.reset();
        lune.addCircle(l * 0.48f, h * 0.5f, l * 0.22f, android.graphics.Path.Direction.CW);
        android.graphics.Path creux = new android.graphics.Path();
        creux.addCircle(l * 0.575f, h * 0.46f, l * 0.185f, android.graphics.Path.Direction.CW);
        lune.op(creux, android.graphics.Path.Op.DIFFERENCE);
    }

    @Override protected void onDraw(Canvas c) {
        float l = getWidth(), h = getHeight();
        p.setColor(0xE6000000);
        c.drawCircle(l / 2, h / 2, l * 0.46f, p);
        c.drawCircle(l / 2, h / 2, l * 0.42f, anneau);
        p.setColor(0xFFFFD48A);
        c.drawPath(lune, p);
        c.drawCircle(l * 0.635f, h * 0.40f, l * 0.035f, p);
    }
}
