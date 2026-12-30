package android.content;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
public class Context { public static final int MODE_PRIVATE = 0; public static final String POWER_SERVICE = "power", SENSOR_SERVICE = "sensor"; public static final Map<String, Integer> NOMBRES = new ConcurrentHashMap<>();
    public android.content.res.AssetManager getAssets() { return new android.content.res.AssetManager(); } public Context getApplicationContext() { return this; } public Object getSystemService(String n) { return null; }
    public SharedPreferences getSharedPreferences(String f, int m) { return new SharedPreferences() { public int getInt(String k, int d) { return NOMBRES.getOrDefault(f + "/" + k, d); } public Editor edit() { return new Editor() { public Editor putInt(String k, int v) { NOMBRES.put(f + "/" + k, v); return this; } public boolean commit() { return true; } public void apply() { } }; } }; } }
