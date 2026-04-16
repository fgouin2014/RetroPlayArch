package com.retroplayarch.browser.preferences.util;

import java.io.File;
import java.io.IOException;

import android.annotation.TargetApi;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;
import android.preference.PreferenceManager;
import android.content.pm.PackageManager.NameNotFoundException;
import android.util.Log;

/**
 * Utility class for retrieving, saving, or loading preferences.
 */
public final class UserPreferences {
	// Logging tag.
	private static final String TAG = "UserPreferences";
	public static final String KEY_WEB_SERVER_ENABLED = "web_server_enabled";

	// Disallow explicit instantiation.
	private UserPreferences() {
	}

	/**
	 * Retrieves the path to the default location of the libretro config.
	 * 
	 * @param ctx the current {@link Context}
	 * 
	 * @return the path to the default location of the libretro config.
	 */
	public static String getDefaultConfigPath(Context ctx) {
		// Internal/External storage dirs.
		final String internal = ctx.getFilesDir().getAbsolutePath();
		String external = null;

		// Get the App's external storage folder
		final String state = android.os.Environment.getExternalStorageState();
		if (android.os.Environment.MEDIA_MOUNTED.equals(state)) {
			File extsd = ctx.getExternalFilesDir(null);
			external = extsd.getAbsolutePath();
		}
		
		final String storagePath = android.os.Environment.getExternalStorageDirectory().getAbsolutePath();

		// Native library directory and data directory for this front-end.
		final String dataDir = ctx.getApplicationInfo().dataDir;
		final String coreDir = dataDir + "/cores/";

		// Get libretro name and path
		final SharedPreferences prefs = getPreferences(ctx);
		final String libretro_path = prefs.getString("libretro_path", coreDir);

		// Check if global config is being used. Return true upon failure.
		final boolean globalConfigEnabled = prefs.getBoolean("global_config_enable", true);

		String append_path;
		// If we aren't using the global config.
		if (!globalConfigEnabled && !libretro_path.equals(coreDir)) {
			String sanitized_name = sanitizeLibretroPath(libretro_path);
			append_path = File.separator + sanitized_name + ".cfg";
		} else // Using global config.
		{
			append_path = File.separator + "retroarch.cfg";
		}

		// PHOENIX: Priority path resolution for Scoped Storage compatibility
		// 1. /retroplayarch/retroarch.cfg (Preferred/Custom)
		String retroPlayPath = storagePath + "/retroplayarch/retroarch.cfg";
		if (new File(retroPlayPath).exists()) return retroPlayPath;
		
		// 2. /retroarch.cfg (Standard Root)
		String standardRootPath = storagePath + "/retroarch.cfg";
		if (new File(standardRootPath).exists()) return standardRootPath;

		// 3. App Private External Storage
		if (external != null) {
			String confPath = external + append_path;
			if (new File(confPath).exists())
				return confPath;
		}

		// 4. App Private Internal Storage
		String internalConfPath = ctx.getFilesDir() + append_path;
		if (new File(internalConfPath).exists())
			return internalConfPath;

		// 5. Legacy SD Card
		if (new File("/mnt/extsd/retroarch.cfg").exists())
			return "/mnt/extsd/retroarch.cfg";

		// Config file does not exist. Create empty one.

		// emergency fallback
		String new_path = "/mnt/sd" + append_path;

		if (external != null)
			new_path = external + append_path;
		else if (internal != null)
			new_path = internal + append_path;
		else if (dataDir != null)
			new_path = dataDir + append_path;

		try {
			new File(new_path).createNewFile();
		} catch (IOException e) {
			Log.e(TAG, "Failed to create config file to: " + new_path);
		}
		return new_path;
	}

	/**
	 * Updates the libretro configuration file
	 * with new values if version has changed.
	 * 
	 * @param ctx the current {@link Context}.
	 */
	public static void updateConfigFile(Context ctx) {
		String path = getDefaultConfigPath(ctx);
		java.util.Map<String, String> updates = new java.util.HashMap<String, String>();

		final String dataDir = ctx.getApplicationInfo().dataDir;
		final String coreDir = dataDir + "/cores/";
		final String dstPath = dataDir;
		final String dstPathSubdir = "assets";

		final SharedPreferences prefs = getPreferences(ctx);

		updates.put("libretro_directory", coreDir);

		// --- INTERNAL PATHS (Private but faster/safer for system assets) ---
		// Branding / Critical Paths for RetroPlayArch to function separate from
		// RetroArch (LPL Decoupling Phase 2)
		String storagePath = android.os.Environment.getExternalStorageDirectory().getAbsolutePath();

		// Ensure critical internal directories exist
		File infoDir = new File(dataDir + "/info");
		if (!infoDir.exists()) infoDir.mkdirs();
		File dbDir = new File(dataDir + "/database/rdb");
		if (!dbDir.exists()) dbDir.mkdirs();

		updates.put("libretro_info_path", infoDir.getAbsolutePath());
		updates.put("content_database_path", dbDir.getAbsolutePath());
		updates.put("cheat_database_path", dataDir + "/cheats");
		updates.put("assets_directory", dataDir + "/assets");
		updates.put("overlay_directory", dataDir + "/overlays");
		updates.put("video_shader_dir", dataDir + "/shaders/shaders_glsl");
		updates.put("video_filter_dir", dataDir + "/filters/video");
		updates.put("audio_filter_dir", dataDir + "/filters/audio");
		updates.put("joypad_autoconfig_dir", dataDir + "/autoconfig");

		// --- SHARED PATHS (Configured by user or defaults to RetroArch standard) ---
		// PHOENIX: Restoring forced overrides to ensure RetroArch UI operates
		// seamlessly on Phoenix directories and paths
		
		// Safe Fallback for Thumbnails (Internal if External is missing/locked)
		String thumbPath = storagePath + "/retroplayarch/thumbnails";
		if (!new File(storagePath).canWrite() && !new File(thumbPath).exists()) {
			thumbPath = dataDir + "/thumbnails";
			new File(thumbPath).mkdirs();
		}

		updates.put("thumbnails_directory", thumbPath);
		updates.put("savestate_directory", storagePath + "/retroplayarch/states");
		updates.put("savefile_directory", storagePath + "/retroplayarch/saves");
		updates.put("playlist_directory", storagePath + "/retroplayarch/playlists");
		updates.put("content_favorites_path", storagePath + "/retroplayarch/playlists/builtin/content_favorites.lpl");
		updates.put("content_history_path", storagePath + "/retroplayarch/playlists/content_history.lpl");
		updates.put("screenshot_directory", storagePath + "/retroplayarch/screenshots");
		updates.put("rgui_browser_directory", storagePath + "/retroplayarch");
		updates.put("system_directory", storagePath + "/retroplayarch/system"); // Bios folder
		updates.put("config_directory", storagePath + "/retroplayarch/config");

		// --- BUILDBOT CONNECTIVITY ---
		String arch = "arm64-v8a";
		if (android.os.Build.SUPPORTED_ABIS.length > 0) {
			String abi = android.os.Build.SUPPORTED_ABIS[0];
			if (abi.contains("arm64"))
				arch = "arm64-v8a";
			else if (abi.contains("armeabi"))
				arch = "armeabi-v7a";
			else if (abi.contains("x86_64"))
				arch = "x86_64";
			else if (abi.contains("x86"))
				arch = "x86";
		}

		updates.put("core_updater_buildbot_cores_url",
				"https://buildbot.libretro.com/nightly/android/latest/" + arch + "/");
		updates.put("core_updater_buildbot_assets_url", "https://buildbot.libretro.com/assets/");
		updates.put("core_updater_show_experimental_cores", "false");

		// CLEANUP: Removed forced overrides for Audio, Input, Cheats, and Save Sorting.
		// The user manages these via retroarch.cfg or the RGUI.

		// SAFETY: The Native Code steals the Back Button input before Java can trap it,
		// likely causing a crash/exit.
		// We MUST inject this setting to neutralize the Native "Exit" command.
		updates.put("input_exit_emulator_btn", "nul");
		// Also ensure there is SOME way to open the menu, otherwise the user is
		// trapped. "0" = None, "1" = L1+R1+Start+Select
		// Let's set it to "0" (None) to respect user choice, but at least Exit is dead.
		// updates.put("input_menu_toggle_gamepad_combo", "0");

		try {
			int version = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionCode;

			// We still need to read current version to decide if we exit
			ConfigFile currentConfig = new ConfigFile(path);
			int last_version = currentConfig.keyExists("bundle_assets_extract_last_version")
					? currentConfig.getInt("bundle_assets_extract_last_version")
					: 0;

			if (version != last_version) {
				updates.put("bundle_assets_src_path", ctx.getApplicationInfo().sourceDir);
				updates.put("bundle_assets_dst_path", dstPath);
				updates.put("bundle_assets_dst_path_subdir", dstPathSubdir);
				updates.put("bundle_assets_extract_version_current", String.valueOf(version));
				updates.put("bundle_assets_extract_last_version", String.valueOf(version));
			}
		} catch (NameNotFoundException ignored) {
		}

		if (Build.VERSION.SDK_INT >= 17 && prefs.getBoolean("audio_latency_auto", true)) {
			int bufferSize = getLowLatencyBufferSize(ctx);
			if (bufferSize != -1) {
				updates.put("audio_block_frames", String.valueOf(bufferSize));
			}
		}

		try {
			// PHOENIX: Advanced Dirty-Check to prevent "onCoreSettingsChange" relaunch loop.
			// If significant values (buffer, version, critical paths) already match, SKIP the write.
			ConfigFile currentConfig = new ConfigFile(path);
			boolean needsUpdate = false;
			for (java.util.Map.Entry<String, String> entry : updates.entrySet()) {
				if (!currentConfig.keyExists(entry.getKey()) || 
					!currentConfig.getString(entry.getKey()).replace("\"", "").equals(entry.getValue().replace("\"", ""))) {
					needsUpdate = true;
					break;
				}
			}

			if (needsUpdate) {
				Log.i(TAG, "Writing config surgically to: " + path);
				ConfigFile.writeSurgically(path, updates);
				// PHOENIX: Clean main config after structural update
				com.retroplayarch.browser.retroplay.ConfigFileHelper.INSTANCE.cleanMainConfig(ctx);
			} else {
				Log.d(TAG, "Config is already up-to-date. Skipping write to avoid relaunch.");
			}

		} catch (IOException e) {
			Log.e(TAG, "Failed to surgically save config file to: " + path);
		}
	}

	private static void readbackString(ConfigFile cfg, SharedPreferences.Editor edit, String key) {
		if (cfg.keyExists(key))
			edit.putString(key, cfg.getString(key));
		else
			edit.remove(key);
	}

	private static void readbackBool(ConfigFile cfg, SharedPreferences.Editor edit, String key) {
		if (cfg.keyExists(key))
			edit.putBoolean(key, cfg.getBoolean(key));
		else
			edit.remove(key);
	}

	private static void readbackDouble(ConfigFile cfg, SharedPreferences.Editor edit, String key) {
		if (cfg.keyExists(key))
			edit.putFloat(key, (float) cfg.getDouble(key));
		else
			edit.remove(key);
	}

	/*
	 * private static void readbackFloat(ConfigFile cfg, SharedPreferences.Editor
	 * edit, String key)
	 * {
	 * if (cfg.keyExists(key))
	 * edit.putFloat(key, cfg.getFloat(key));
	 * else
	 * edit.remove(key);
	 * }
	 */

	/**
	 * private static void readbackInt(ConfigFile cfg, SharedPreferences.Editor
	 * edit, String key)
	 * {
	 * if (cfg.keyExists(key))
	 * edit.putInt(key, cfg.getInt(key));
	 * else
	 * edit.remove(key);
	 * }
	 */

	/**
	 * Sanitizes a libretro core path.
	 * 
	 * @param path The path to the libretro core.
	 * 
	 * @return the sanitized libretro path.
	 */
	private static String sanitizeLibretroPath(String path) {
		String sanitized_name = path.substring(
				path.lastIndexOf('/') + 1,
				path.lastIndexOf('.'));
		sanitized_name = sanitized_name.replace("neon", "");
		sanitized_name = sanitized_name.replace("libretro_", "");

		return sanitized_name;
	}

	/**
	 * Gets a {@link SharedPreferences} instance containing current settings.
	 * 
	 * @param ctx the current {@link Context}.
	 * 
	 * @return A SharedPreference instance containing current settings.
	 */
	public static SharedPreferences getPreferences(Context ctx) {
		return PreferenceManager.getDefaultSharedPreferences(ctx);
	}

	/**
	 * Gets the optimal sampling rate for low-latency audio playback.
	 * 
	 * @param ctx the current {@link Context}.
	 * 
	 * @return the optimal sampling rate for low-latency audio playback in Hz.
	 */
	@TargetApi(17)
	private static int getLowLatencyOptimalSamplingRate(Context ctx) {
		AudioManager manager = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
		String value = manager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE);

		if (value == null || value.isEmpty()) {
			return -1;
		}

		return Integer.parseInt(value);
	}

	/**
	 * Gets the optimal buffer size for low-latency audio playback.
	 * 
	 * @param ctx the current {@link Context}.
	 * 
	 * @return the optimal output buffer size in decimal PCM frames.
	 */
	@TargetApi(17)
	private static int getLowLatencyBufferSize(Context ctx) {
		AudioManager manager = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
		String value = manager.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER);

		if (value == null || value.isEmpty()) {
			return -1;
		}

		int buffersize = Integer.parseInt(value);
		Log.i(TAG, "Queried ideal buffer size (frames): " + buffersize);
		return buffersize;
	}

	/**
	 * Gets the optimal audio sampling rate.
	 * <p>
	 * On Android 4.2+ devices this will retrieve the optimal low-latency sampling
	 * rate,
	 * since Android 4.2 adds support for low latency audio in general.
	 * <p>
	 * On other devices, it simply returns the regular optimal sampling rate
	 * as returned by the hardware.
	 * 
	 * @param ctx The current {@link Context}.
	 * 
	 * @return the optimal audio sampling rate in Hz.
	 */
	private static int getOptimalSamplingRate(Context ctx) {
		int ret;
		if (Build.VERSION.SDK_INT >= 17)
			ret = getLowLatencyOptimalSamplingRate(ctx);
		else
			ret = AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC);

		Log.i(TAG, "Using sampling rate: " + ret + " Hz");
		return ret;
	}

	/**
	 * Dumps the current configuration file to external storage for user inspection.
	 * 
	 * @param ctx the current {@link Context}.
	 * @return A status message indicating success or failure.
	 */
	public static String dumpConfigToExternal(Context ctx) {
		String sourcePath = getDefaultConfigPath(ctx);
		File sourceFile = new File(sourcePath);

		if (!sourceFile.exists()) {
			return "Error: Config file not found at " + sourcePath;
		}

		String destPath = android.os.Environment.getExternalStorageDirectory().getAbsolutePath()
				+ "/retroplayarch/retroarch-dump.cfg";
		File destFile = new File(destPath);

		// Ensure parent dir exists
		destFile.getParentFile().mkdirs();

		java.io.InputStream in = null;
		java.io.OutputStream out = null;

		try {
			in = new java.io.FileInputStream(sourceFile);
			out = new java.io.FileOutputStream(destFile);

			byte[] buffer = new byte[1024];
			int read;
			while ((read = in.read(buffer)) != -1) {
				out.write(buffer, 0, read);
			}
			return "Success! Saved to:\n" + destPath;

		} catch (IOException e) {
			Log.e(TAG, "Failed to dump config", e);
			return "Error Copying: " + e.getMessage();
		} finally {
			if (in != null) {
				try {
					in.close();
				} catch (IOException e) {
				}
			}
			if (out != null) {
				try {
					out.close();
				} catch (IOException e) {
				}
			}
		}
	}
}
