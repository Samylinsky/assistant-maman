package android.graphics;
public class SurfaceTexture { public volatile int l = 1, h = 1, images = 0; public volatile boolean finie = false, prise = false; public void setDefaultBufferSize(int l, int h) { this.l = l; this.h = h; } public void release() { finie = true; } }
