package android.view;
import android.content.Context; import android.graphics.SurfaceTexture;
public class TextureView extends View { public interface SurfaceTextureListener { void onSurfaceTextureAvailable(SurfaceTexture s, int l, int h); void onSurfaceTextureSizeChanged(SurfaceTexture s, int l, int h); void onSurfaceTextureUpdated(SurfaceTexture s); boolean onSurfaceTextureDestroyed(SurfaceTexture s); }
    SurfaceTextureListener e; public TextureView(Context c) { super(c); } public void setSurfaceTextureListener(SurfaceTextureListener e) { this.e = e; } }
