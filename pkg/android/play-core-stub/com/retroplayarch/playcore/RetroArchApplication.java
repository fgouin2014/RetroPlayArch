package com.retroplayarch.playcore;

import android.app.Application;
import androidx.annotation.NonNull;
import coil.ImageLoader;
import coil.ImageLoaderFactory;

/**
 * PHOENIX: Normal flavor application entry point.
 * This version skips Google Play Core dependencies but implements our core optimizations.
 */
public class RetroArchApplication extends Application implements ImageLoaderFactory {

    private static String cachedPackageName = null;
    private static long startupTimestamp = 0;

    @Override
    public void onCreate() {
        super.onCreate();
        startupTimestamp = System.currentTimeMillis();
        cachedPackageName = super.getPackageName();
        
        // PHOENIX: Absolute Coil Lockdown. 
        coil.Coil.setImageLoader(this);
        
        android.util.Log.i("RetroArchApplication", "PHOENIX: Normal flavor init complete. Startup muzzled.");
    }

    @Override
    public String getPackageName() {
        // PHOENIX: Reduce Binder transaction frequency on Samsung (Kumiho audit)
        if (cachedPackageName != null) return cachedPackageName;
        return super.getPackageName();
    }

    @NonNull
    @Override
    public ImageLoader newImageLoader() {
        return new ImageLoader.Builder(this)
                .components(new coil.ComponentRegistry.Builder()
                        .add(new coil.decode.SvgDecoder.Factory())
                        .build())
                .networkObserverEnabled(false) // CRITICAL: Stop Coil from calling ConnectivityManager
                .crossfade(true)
                .build();
    }
    
    /**
     * PHOENIX: Global startup state check.
     */
    public static boolean isStartupMuzzled() {
        return (System.currentTimeMillis() - startupTimestamp) < 10000;
    }
}
