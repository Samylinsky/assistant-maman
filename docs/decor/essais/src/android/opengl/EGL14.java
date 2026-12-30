package android.opengl;
import android.graphics.SurfaceTexture;
public class EGL14 {
    public static final int EGL_DEFAULT_DISPLAY = 0, EGL_RENDERABLE_TYPE = 1, EGL_OPENGL_ES2_BIT = 4, EGL_SURFACE_TYPE = 2, EGL_WINDOW_BIT = 4, EGL_RED_SIZE = 3, EGL_GREEN_SIZE = 4, EGL_BLUE_SIZE = 5, EGL_ALPHA_SIZE = 6, EGL_NONE = 7, EGL_CONTEXT_CLIENT_VERSION = 8, EGL_WIDTH = 0x3057, EGL_HEIGHT = 0x3056;
    public static final EGLDisplay EGL_NO_DISPLAY = new EGLDisplay(); public static final EGLContext EGL_NO_CONTEXT = new EGLContext(0); public static final EGLSurface EGL_NO_SURFACE = new EGLSurface(0, 0, 0, null);
    static final EGLDisplay UN = new EGLDisplay();
    static native long contexte(); static native long surface(int l, int h); static native boolean courant(long s, long c); static native void detruireSurface(long s); static native void detruireContexte(long c); static native void lacher();
    public static int surfaces = 0, contextes = 0; public static volatile java.util.function.BiConsumer<EGLSurface, Integer> montrer; public static volatile int pannes = 0;
    public static EGLDisplay eglGetDisplay(int d) { return UN; }
    public static boolean eglInitialize(EGLDisplay d, int[] a, int i, int[] b, int j) { return true; }
    public static boolean eglChooseConfig(EGLDisplay d, int[] a, int i, EGLConfig[] c, int j, int n, int[] nb, int k) { c[0] = new EGLConfig(); nb[0] = 1; return true; }
    public static EGLContext eglCreateContext(EGLDisplay d, EGLConfig c, EGLContext p, int[] a, int i) { contextes++; return new EGLContext(contexte()); }
    public static EGLSurface eglCreateWindowSurface(EGLDisplay d, EGLConfig c, Object s, int[] a, int i) { SurfaceTexture t = (SurfaceTexture) s; if (t.finie) return EGL_NO_SURFACE; if (t.prise) throw new IllegalStateException("surface déjà prise"); surfaces++; t.prise = true; return new EGLSurface(surface(t.l, t.h), t.l, t.h, t); }
    public static boolean eglMakeCurrent(EGLDisplay d, EGLSurface a, EGLSurface b, EGLContext c) { if (pannes > 0 && a.s != 0) { pannes--; return false; } return courant(a.s, c.c); }
    public static boolean eglSwapBuffers(EGLDisplay d, EGLSurface a) { int e = GLES20.glGetError(); if (e != 0) System.out.println("ERREUR DE DESSIN " + e); if (montrer != null) montrer.accept(a, 0); a.t.images++; return !a.t.finie; }
    public static boolean eglQuerySurface(EGLDisplay d, EGLSurface a, int q, int[] r, int i) { r[i] = q == EGL_WIDTH ? a.l : a.h; return true; }
    public static boolean eglDestroySurface(EGLDisplay d, EGLSurface a) { surfaces--; a.t.prise = false; detruireSurface(a.s); return true; }
    public static boolean eglDestroyContext(EGLDisplay d, EGLContext c) { contextes--; detruireContexte(c.c); return true; }
    public static boolean eglReleaseThread() { lacher(); return true; }
}
