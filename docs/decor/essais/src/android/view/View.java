package android.view;
import android.content.Context;
public class View { public static final int VISIBLE = 0, GONE = 8, SCREEN_STATE_OFF = 0, IMPORTANT_FOR_ACCESSIBILITY_NO = 2; final Context c; public View(Context c) { this.c = c; } public Context getContext() { return c; } public void setImportantForAccessibility(int x) { } public Display getDisplay() { return null; }
    protected void onAttachedToWindow() { } protected void onWindowVisibilityChanged(int v) { } public void onScreenStateChanged(int e) { } public void visible(boolean oui) { onWindowVisibilityChanged(oui ? VISIBLE : GONE); } public void ecran(boolean oui) { onScreenStateChanged(oui ? 1 : SCREEN_STATE_OFF); } }
