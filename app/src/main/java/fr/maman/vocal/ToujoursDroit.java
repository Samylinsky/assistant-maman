package fr.maman.vocal;

import android.content.Context;
import android.view.Surface;
import android.view.View;
import android.widget.FrameLayout;

/**
 * Appli de test : ce qu'il contient reste toujours debout, comme le téléphone, même quand l'application derrière (la télé) couche l'écran.
 */
class ToujoursDroit extends FrameLayout {
    ToujoursDroit(Context c) { super(c); }

    /** L'angle qui remet l'image debout, selon la rotation de l'écran. */
    static int angle(int rotation) { return rotation == Surface.ROTATION_90 ? -90 : rotation == Surface.ROTATION_270 ? 90 : rotation == Surface.ROTATION_180 ? 180 : 0; }

    /** Un point de l'écran (tel qu'il est tourné, l x h) remis dans le sens du téléphone. */
    static float[] droit(float x, float y, float l, float h, int rotation) {
        switch (rotation) {
            case Surface.ROTATION_90: return new float[]{h - y, x};
            case Surface.ROTATION_270: return new float[]{y, l - x};
            case Surface.ROTATION_180: return new float[]{l - x, h - y};
            default: return new float[]{x, y};
        }
    }

    private int rotation() {
        android.view.Display d = getDisplay();
        return d == null ? Surface.ROTATION_0 : d.getRotation();
    }

    @Override protected void onMeasure(int lm, int hm) {
        int l = MeasureSpec.getSize(lm), h = MeasureSpec.getSize(hm);
        setMeasuredDimension(l, h);
        boolean couche = Math.abs(angle(rotation())) == 90;
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).measure(MeasureSpec.makeMeasureSpec(couche ? h : l, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(couche ? l : h, MeasureSpec.EXACTLY));
    }

    @Override protected void onLayout(boolean c, int g, int t, int d, int b) {
        int a = angle(rotation());
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            int l = v.getMeasuredWidth(), h = v.getMeasuredHeight(), x = (d - g - l) / 2, y = (b - t - h) / 2;
            v.layout(x, y, x + l, y + h);
            v.setPivotX(l / 2f);
            v.setPivotY(h / 2f);
            v.setRotation(a);
        }
    }
}
