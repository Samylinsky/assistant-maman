package fr.maman.vocal;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

/** Le cercle comme il sera, pour bien placer la photo : un doigt la déplace, deux doigts l'agrandissent. */
@SuppressLint("ViewConstructor")
final class PortraitVue extends View {
    private final Bitmap photo, calque;
    private final String nom;
    private final Typeface police;
    private final Path rond = new Path();
    private final ScaleGestureDetector pince;
    private float x, y;
    private int doigt = -1;
    float[] place;

    PortraitVue(Context c, Bitmap photo, float[] place) {
        super(c);
        this.photo = photo;
        this.place = place;
        calque = Portrait.calque(c);
        nom = Portrait.nom(c);
        police = Portrait.police(c);
        setContentDescription("La photo dans le cercle");
        rond.addCircle(Portrait.CX, Portrait.CY, Portrait.RAYON - 8, Path.Direction.CW);
        pince = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) {
                float[] p = PortraitVue.this.place;
                float k = Portrait.borner(p[0] * d.getScaleFactor(), 0, 0, photo.getWidth(), photo.getHeight())[0], f = k / p[0], fx = d.getFocusX() / z(), fy = d.getFocusY() / z();
                bouger(k, fx - (fx - p[1]) * f, fy - (fy - p[2]) * f);
                return true;
            }
        });
    }
    private float z() { return Math.max(1, getWidth()) / (float) Portrait.COTE; }
    private void bouger(float k, float dx, float dy) { place = Portrait.borner(k, dx, dy, photo.getWidth(), photo.getHeight()); invalidate(); }

    @Override protected void onMeasure(int l, int h) {
        int c = MeasureSpec.getSize(l);
        if (MeasureSpec.getMode(h) != MeasureSpec.UNSPECIFIED) c = Math.min(c, MeasureSpec.getSize(h));
        setMeasuredDimension(c, c);
    }
    @Override protected void onDraw(Canvas c) {
        c.save();
        c.scale(z(), z());
        c.clipPath(rond);
        Portrait.dessiner(c, photo, place, calque, nom, police);
        c.restore();
    }
    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent e) {
        pince.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                doigt = e.getPointerId(0); x = e.getX(); y = e.getY();
                return true;
            case MotionEvent.ACTION_POINTER_UP: {          // un doigt se lève : on suit celui qui reste, sans saut
                int i = e.getActionIndex() == 0 ? 1 : 0;
                doigt = e.getPointerId(i); x = e.getX(i); y = e.getY(i);
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                int i = e.findPointerIndex(doigt);
                if (i < 0) return true;
                float nx = e.getX(i), ny = e.getY(i);
                if (!pince.isInProgress() && e.getPointerCount() == 1) bouger(place[0], place[1] + (nx - x) / z(), place[2] + (ny - y) / z());
                x = nx; y = ny;
                return true;
            }
            default: return true;
        }
    }
}
