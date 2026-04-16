package com.retroplayarch.browser.retroactivity;

import android.util.Log;
import android.view.PointerIcon;
import android.view.View;
import android.view.WindowManager;
import android.content.Intent;
import android.content.Context;
import android.hardware.input.InputManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import com.retroplayarch.browser.preferences.util.ConfigFile;
import com.retroplayarch.browser.preferences.util.UserPreferences;
import com.retroplayarch.browser.retroplay.util.ShortcutHelper;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import android.window.OnBackInvokedDispatcher;
import android.window.OnBackInvokedCallback;

public final class RetroActivityFuture extends RetroActivityCamera {

  // Tracks activity lifecycle state for MainMenuActivity resume detection
  public static volatile boolean isRunning = false;

  // If set to true then RetroArch will completely exit when it loses focus
  private boolean quitfocus = false;

  // Top-level window decor view
  private View mDecorView;

  // Constants used for Handler messages
  private static final int HANDLER_WHAT_TOGGLE_IMMERSIVE = 1;
  private static final int HANDLER_WHAT_TOGGLE_POINTER_CAPTURE = 2;
  private static final int HANDLER_WHAT_TOGGLE_POINTER_NVIDIA = 3;
  private static final int HANDLER_WHAT_TOGGLE_POINTER_ICON = 4;
  private static final int HANDLER_ARG_TRUE = 1;
  private static final int HANDLER_ARG_FALSE = 0;
  private static final int HANDLER_MESSAGE_DELAY_DEFAULT_MS = 300;

  // Handler used for UI events
  private final Handler mHandler = new Handler(Looper.getMainLooper()) {
    @Override
    public void handleMessage(Message msg) {
      boolean state = (msg.arg1 == HANDLER_ARG_TRUE) ? true : false;

      if (msg.what == HANDLER_WHAT_TOGGLE_IMMERSIVE) {
        attemptToggleImmersiveMode(state);
      } else if (msg.what == HANDLER_WHAT_TOGGLE_POINTER_CAPTURE) {
        attemptTogglePointerCapture(state);
      } else if (msg.what == HANDLER_WHAT_TOGGLE_POINTER_NVIDIA) {
        attemptToggleNvidiaCursorVisibility(state);
      } else if (msg.what == HANDLER_WHAT_TOGGLE_POINTER_ICON) {
        attemptTogglePointerIcon(state);
      }
    }
  };

  @Override
  public void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);

    isRunning = true;
    mDecorView = getWindow().getDecorView();

    // If QUITFOCUS parameter is provided then enable that Retroarch quits when
    // focus is lost
    quitfocus = getIntent().hasExtra("QUITFOCUS");

    if (getIntent().getBooleanExtra("QUIT_EMULATION", false)) {
        Log.i("RetroActivityFuture", "onCreate: QUIT_EMULATION requested. Finishing.");
        finish();
        return;
    }

    // CRITICAL: Android 13+ (API 33) Predictive Back Gesture
    // This callback takes precedence over onBackPressed and dispatchKeyEvent in
    // some cases.
    if (Build.VERSION.SDK_INT >= 33) {
      getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
          android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
          () -> {
            Log.i("RetroActivityFuture", "OnBackInvokedCallback (API 33+) trapped Back Gesture");
            handleBackGestureFailsafe();
          });
    }
  }

  // ... existing code ...

  private long backPressedTime = 0;
  private int backGestureCount = 0;
  private long lastBackGestureTime = 0;
  private boolean volUpPressed = false;
  private boolean volDownPressed = false;
  private long comboStartTime = 0;

  private static final long EMERGENCY_EXIT_THRESHOLD = 1500; // 1.5 seconds
  private static final long GESTURE_FAILSAFE_WINDOW = 2000; // 2 seconds
  private static final int GESTURE_FAILSAFE_COUNT = 3;

  @Override
  public boolean dispatchKeyEvent(android.view.KeyEvent event) {
    int keyCode = event.getKeyCode();
    int action = event.getAction();

    // FAILSAFE 1: Volume Up + Down Combo (1.5s)
    if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP || keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN) {
      if (action == android.view.KeyEvent.ACTION_DOWN) {
        if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP) volUpPressed = true;
        if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN) volDownPressed = true;

        if (volUpPressed && volDownPressed) {
          if (comboStartTime == 0) comboStartTime = System.currentTimeMillis();
          if (System.currentTimeMillis() - comboStartTime > EMERGENCY_EXIT_THRESHOLD) {
            Log.e("RetroActivityFuture", "EMERGENCY EXIT: Volume Combo Triggered");
            emergencyExit();
          }
        }
      } else if (action == android.view.KeyEvent.ACTION_UP) {
        if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP) volUpPressed = false;
        if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN) volDownPressed = false;
        comboStartTime = 0;
      }
      // Do NOT consume volume events, let the system handle overlay
    }

    // FAILSAFE 2: Back Button / Gesture
    if (keyCode == android.view.KeyEvent.KEYCODE_BACK) {
      if (action == android.view.KeyEvent.ACTION_DOWN) {
        if (event.getRepeatCount() == 0) {
          backPressedTime = System.currentTimeMillis();
          handleBackGestureFailsafe(); // Count button presses as gestures too
        } else {
          if (System.currentTimeMillis() - backPressedTime > EMERGENCY_EXIT_THRESHOLD) {
            Log.e("RetroActivityFuture", "EMERGENCY EXIT: Long Back Press");
            emergencyExit();
          }
        }
      } else if (action == android.view.KeyEvent.ACTION_UP) {
        backPressedTime = 0;
      }
      return true; // Always consume Back
    }
    return super.dispatchKeyEvent(event);
  }

  private void handleBackGestureFailsafe() {
    long now = System.currentTimeMillis();
    if (now - lastBackGestureTime > GESTURE_FAILSAFE_WINDOW) {
      backGestureCount = 1;
    } else {
      backGestureCount++;
    }
    lastBackGestureTime = now;

    if (backGestureCount >= GESTURE_FAILSAFE_COUNT) {
      Log.e("RetroActivityFuture", "EMERGENCY EXIT: Triple Back Gesture");
      emergencyExit();
    }
  }

  private void emergencyExit() {
    Log.w("RetroActivityFuture", "Emergency Exit triggered - Finishing activity");
    finish();
  }

  @Override
  public void onBackPressed() {
    Log.i("RetroActivityFuture", "onBackPressed blocked - Using failsafe timer");
    handleBackGestureFailsafe();
  }

  @Override
  public void onNewIntent(Intent intent) {
    super.onNewIntent(intent);

    // Extract game parameters from new intent
    String newRom = intent.getStringExtra("ROM");
    String newCore = intent.getStringExtra("LIBRETRO");
    String newState = intent.getStringExtra("SAVESTATE");
    boolean forceReload = intent.getBooleanExtra("FORCE_RELOAD", false);

    // Get current intent parameters for comparison
    Intent currentIntent = getIntent();
    String currentRom = currentIntent != null ? currentIntent.getStringExtra("ROM") : null;
    String currentCore = currentIntent != null ? currentIntent.getStringExtra("LIBRETRO") : null;
    String currentState = currentIntent != null ? currentIntent.getStringExtra("SAVESTATE") : null;
    boolean quitEmulation = intent.getBooleanExtra("QUIT_EMULATION", false);

    if (quitEmulation) {
      Log.i("RetroActivityFuture", "onNewIntent: QUIT_EMULATION requested. Finishing.");
      finish();
      return;
    }

    // Check if we're trying to launch different content OR if a reload is forced
    // PHOENIX: If it's the SAME content and SAME state, just return to it instead of killing RA.
    boolean contentChanged = (newRom != null && !newRom.equals(currentRom)) ||
                             (newCore != null && !newCore.equals(currentCore)) ||
                             (newState != null && !newState.equals(currentState));

    if (forceReload || contentChanged) {
      Log.i("RetroActivityFuture", "onNewIntent: Content changed or FORCE_RELOAD requested. Restarting.");
      // Different game content or forced reload - exit cleanly and let launcher
      // restart us
      finish();
    } else {
      Log.i("RetroActivityFuture", "onNewIntent: Same content and state, updating intent only.");
      // Same content, just update intent
      setIntent(intent);
    }
  }

  @Override
  public void onResume() {
    super.onResume();

    setSustainedPerformanceMode(sustainedPerformanceMode);

    // Check for Android UI specific parameters
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
      String refresh = getIntent().getStringExtra("REFRESH");

      // If REFRESH parameter is provided then try to set refreshrate accordingly
      if (refresh != null) {
        WindowManager.LayoutParams params = getWindow().getAttributes();
        params.preferredRefreshRate = Integer.parseInt(refresh);
        getWindow().setAttributes(params);
      }
    }

    // Checks if Android versions is above 9.0 (28) and enable the screen to write
    // over notch if the user desires
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      // PHOENIX: Prefer the override extra to avoid blocking disk I/O on UI thread
      boolean notchEnabled = getIntent().getBooleanExtra("VIDEO_NOTCH_OVERRIDE", false);
      
      // Fallback only if not provided (should be true for standard RetroArch launch)
      if (!getIntent().hasExtra("VIDEO_NOTCH_OVERRIDE")) {
          try {
              ConfigFile configFile = new ConfigFile(UserPreferences.getDefaultConfigPath(this));
              notchEnabled = configFile.getBoolean("video_notch_write_over_enable");
          } catch (Exception e) {
              Log.w("RetroActivityFuture", "Notch config check failed: " + e.getMessage());
          }
      }

      if (notchEnabled) {
          getWindow().getAttributes().layoutInDisplayCutoutMode = 
              WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
      }
    }
  }

  @Override
  public void onStop() {
    super.onStop();

    // If QUITFOCUS parameter was set then completely exit RetroArch when focus is
    // lost
    if (quitfocus)
      finish();
  }

  @Override
  public void onDestroy() {
    super.onDestroy();
    isRunning = false;
    ShortcutHelper.INSTANCE.removeStopShortcut(this);
  }

  @Override
  public void onWindowFocusChanged(boolean hasFocus) {
    super.onWindowFocusChanged(hasFocus);

    mHandlerSendUiMessage(HANDLER_WHAT_TOGGLE_IMMERSIVE, hasFocus);

    try {
      // PHOENIX: Bypass blocking I/O loop on focus changes. 
      // If we are using a fused config, we assume these settings are already handled or not needed for the wrapper.
      if (!getIntent().hasExtra("CONFIGFILE")) {
          ConfigFile configFile = new ConfigFile(UserPreferences.getDefaultConfigPath(this));
          if (configFile.keyExists("input_auto_mouse_grab") && configFile.getBoolean("input_auto_mouse_grab")) {
            inputGrabMouse(hasFocus);
          }
      }
    } catch (Exception e) {
      Log.w("RetroActivityFuture", "[onWindowFocusChanged] exception thrown: " + e.getMessage());
    }
  }

  private void mHandlerSendUiMessage(int what, boolean state) {
    int arg1 = (state ? HANDLER_ARG_TRUE : HANDLER_ARG_FALSE);
    int arg2 = -1;

    Message message = mHandler.obtainMessage(what, arg1, arg2);
    mHandler.sendMessageDelayed(message, HANDLER_MESSAGE_DELAY_DEFAULT_MS);
  }

  public void inputGrabMouse(boolean state) {
    mHandlerSendUiMessage(HANDLER_WHAT_TOGGLE_POINTER_CAPTURE, state);
    mHandlerSendUiMessage(HANDLER_WHAT_TOGGLE_POINTER_NVIDIA, state);
    mHandlerSendUiMessage(HANDLER_WHAT_TOGGLE_POINTER_ICON, state);
  }

  private void attemptToggleImmersiveMode(boolean state) {
    // Attempt to toggle "Immersive Mode" for Android 4.4 (19) and up
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
      try {
        if (state) {
          mDecorView.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
              | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
              | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
              | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
              | View.SYSTEM_UI_FLAG_FULLSCREEN
              | View.SYSTEM_UI_FLAG_LOW_PROFILE
              | View.SYSTEM_UI_FLAG_IMMERSIVE);
        } else {
          mDecorView.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
              | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
              | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }
      } catch (Exception e) {
        Log.w("RetroActivityFuture", "[attemptToggleImmersiveMode] exception thrown: " + e.getMessage());
      }
    }
  }

  private void attemptTogglePointerCapture(boolean state) {
    // Attempt requestPointerCapture for Android 8.0 (26) and up
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      try {
        if (state) {
          mDecorView.requestPointerCapture();
        } else {
          mDecorView.releasePointerCapture();
        }
      } catch (Exception e) {
        Log.w("RetroActivityFuture", "[attemptTogglePointerCapture] exception thrown: " + e.getMessage());
      }
    }
  }

  private void attemptToggleNvidiaCursorVisibility(boolean state) {
    // Attempt setCursorVisibility for Android 4.1 (16) and up
    // only works if NVIDIA Android extensions for NVIDIA Shield are available
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
      try {
        boolean cursorVisibility = !state;
        Method mInputManager_setCursorVisibility = InputManager.class.getMethod("setCursorVisibility", boolean.class);
        InputManager inputManager = (InputManager) getSystemService(Context.INPUT_SERVICE);
        mInputManager_setCursorVisibility.invoke(inputManager, cursorVisibility);
      } catch (NoSuchMethodException e) {
        // Extensions were not available so do nothing
      } catch (Exception e) {
        Log.w("RetroActivityFuture", "[attemptToggleNvidiaCursorVisibility] exception thrown: " + e.getMessage());
      }
    }
  }

  private void attemptTogglePointerIcon(boolean state) {
    // Attempt setPointerIcon for Android 7.x (24, 25) only
    // For Android 8.0+, requestPointerCapture is used
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
      try {
        if (state) {
          PointerIcon nullPointerIcon = PointerIcon.getSystemIcon(this, PointerIcon.TYPE_NULL);
          mDecorView.setPointerIcon(nullPointerIcon);
        } else {
          // Restore the pointer icon to it's default value
          mDecorView.setPointerIcon(null);
        }
      } catch (Exception e) {
        Log.w("RetroActivityFuture", "[attemptTogglePointerIcon] exception thrown: " + e.getMessage());
      }
    }
  }
}
