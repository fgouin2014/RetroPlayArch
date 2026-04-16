package com.retroplayarch.playcore;

import com.google.android.play.core.splitcompat.SplitCompatApplication;
import coil.Coil;
import coil.ImageLoader;
import coil.ImageLoaderFactory;
import coil.decode.SvgDecoder;
import org.jetbrains.annotations.NotNull;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkRequest;
import android.os.Build;
import android.util.Log;

/**
 * Custom Application class for RetroPlayArch.
 * Overrides Coil's image loader to disable the network observer,
 * which silences "Kumiho: getPackageName" spam from Samsung system services.
 */
public class RetroArchApplication extends SplitCompatApplication implements ImageLoaderFactory {
    private String cachedPackageName;

    private boolean isMuzzled = true;
    private static long startupTimestamp = 0;

    @Override
    public void onCreate() {
        startupTimestamp = System.currentTimeMillis();
        super.onCreate();
        // PHOENIX: Explicitly lock-in our ImageLoader to MUTEE "Kumiho: getPackageName" spam.
        Coil.setImageLoader(this);
        
        // Release muzzle after 10 seconds (enough for startup sequence)
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            isMuzzled = false;
            Log.i("RetroArchApplication", "Connectivity muzzle released.");
        }, 10000);
    }

    @Override
    public String getPackageName() {
        // PHOENIX: Caching getPackageName is the single most effective way to stop Kumiho
        // from saturating the logcat when system services audit our process.
        if (cachedPackageName == null) {
            cachedPackageName = super.getPackageName();
        }
        return cachedPackageName;
    }

    /**
     * PHOENIX: Extreme Muzzling Strategy.
        // PHOENIX: Drastically reduces Binder overhead on Samsung devices
        if (cachedPackageName != null) return cachedPackageName;
        return super.getPackageName();
    @NonNull
    @Override
    public ImageLoader newImageLoader() {
        return new ImageLoader.Builder(this)
                .components(new coil.ComponentRegistry.Builder()
                        .add(new coil.decode.SvgDecoder.Factory())
                        .build())
                .networkObserverEnabled(false) // CRITICAL: Stop Coil from calling ConnectivityManager (Kumiho spam source)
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
