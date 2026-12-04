package com.fexed.spacecadetpinball;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.res.AssetFileDescriptor;
import android.content.res.AssetManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.RelativeLayout;
import android.widget.Toast;

import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import org.libsdl.app.SDLActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import com.fexed.spacecadetpinball.databinding.ActivityMainBinding;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.firebase.analytics.FirebaseAnalytics;

public class MainActivity extends SDLActivity {
    private static final String TAG = "MainActivity";

    private ActivityMainBinding mBinding;
    private GameControls mControls;
    private Handler plungerTimer;
    private boolean isGameReady = false;
    private boolean isPlaying = true;

    private int ballCount = 0;
    private int remainingBalls = 0;
    private BottomSheetBehavior<ConstraintLayout> bottomSheetBehavior;

    private FirebaseAnalytics firebaseAnalytics;
    private int gamesInSession = 0;

    static private MediaPlayer player;

    @SuppressLint("ClickableViewAccessibility")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        File filesDir = getFilesDir();
        copyAssets(filesDir);
        initNative(filesDir.getAbsolutePath() + "/");
        PrefsHelper.setPrefs(getSharedPreferences("com.fexed.spacecadetpinball", Context.MODE_PRIVATE));

        try {
            if (PrefsHelper.getMusic()) {
                player = new MediaPlayer();
                AssetFileDescriptor afd = getAssets().openFd("PINBALL.mp3");
                player.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                player.prepare();
                player.setLooping(true);
                player.setVolume(PrefsHelper.getVolume() / (float) 100, PrefsHelper.getVolume() / (float) 100);
                player.start();
            }
        } catch (IOException ignored) {
            player = null;
        }

        mBinding = ActivityMainBinding.inflate(getLayoutInflater(), mLayout, false);
        setUpGameLayout(mLayout, mBinding.getRoot());
        mControls = new GameControls(this, mBinding);
        mControls.setLandscape(getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE);

        bottomSheetBehavior = BottomSheetBehavior.from(mBinding.bottomsheet);
        bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN);

        // The game's keyboard controls
        sendKeyWhilePressed(mBinding.left, KeyEvent.KEYCODE_Z);
        sendKeyWhilePressed(mBinding.right, KeyEvent.KEYCODE_SLASH);
        sendKeyWhilePressed(mBinding.plunger, KeyEvent.KEYCODE_SPACE);
        sendKeyWhilePressed(mBinding.bottomPlunger, KeyEvent.KEYCODE_SPACE);
        sendKeyWhilePressed(mBinding.tiltLeft, KeyEvent.KEYCODE_X);
        sendKeyWhilePressed(mBinding.tiltRight, KeyEvent.KEYCODE_PERIOD);
        sendKeyWhilePressed(mBinding.tiltBottom, KeyEvent.KEYCODE_DPAD_UP);
        sendKeyWhilePressed(mBinding.tiltUpRight, KeyEvent.KEYCODE_DPAD_UP);

        mBinding.replay.setOnLongClickListener(view -> {
            SDLActivity.onNativeKeyDown(KeyEvent.KEYCODE_F2);
            SDLActivity.onNativeKeyUp(KeyEvent.KEYCODE_F2);
            PrefsHelper.setCheatsUsed(false);
            mControls.setCheatAlertShown(false);
            return true;
        });

        mBinding.playpause.setOnClickListener(view -> {
            if (isPlaying) {
                isPlaying = false;
                pauseNativeThread();
                if (PrefsHelper.getMusic()) player.pause();
                mBinding.playpause.setImageDrawable(getContext().getResources().getDrawable(R.drawable.play));
            } else {
                isPlaying = true;
                resumeNativeThread();
                if (PrefsHelper.getMusic()) player.start();
                mBinding.playpause.setImageDrawable(getContext().getResources().getDrawable(R.drawable.pause));

            }
        });

        mBinding.replay.setOnClickListener(view -> {
            Toast.makeText(getContext(), R.string.restartprompt, Toast.LENGTH_SHORT).show();
        });

        mBinding.settingsbtn.setOnClickListener(view -> {
            Intent i = new Intent(this, Settings.class);
            startActivity(i);
        });

        firebaseAnalytics = FirebaseAnalytics.getInstance(this);
        firebaseAnalytics.logEvent(FirebaseAnalytics.Event.APP_OPEN, null);
    }

    /**
     * Puts the on-screen controls on top of SDL's surface, in SDL's layout. Android 15+ always lays
     * apps out edge-to-edge, so both are kept inside the part of the screen that is not covered by
     * the system bars or a display cutout, with black behind those.
     */
    static void setUpGameLayout(ViewGroup sdlLayout, View controls) {
        sdlLayout.setBackgroundColor(Color.BLACK);
        SystemBarInsets.padToSafeArea(sdlLayout);
        // No CENTER_IN_PARENT rule here: RelativeLayout centers a child within its full size and
        // ignores its padding, so the controls would sit halfway between the two bars - partly
        // behind the navigation bar when it is taller than the status bar. Without any rule, a
        // MATCH_PARENT child fills exactly the padded (safe) area.
        RelativeLayout.LayoutParams layoutParams = new RelativeLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        sdlLayout.addView(controls, layoutParams);
        controls.bringToFront();
    }

    /**
     * Makes {@code control} hold down a key of the game's keyboard controls for as long as it is
     * pressed. Several controls can be held down at once, with a finger on each.
     */
    @SuppressLint("ClickableViewAccessibility") // the control still handles the touch, clicks included
    private static void sendKeyWhilePressed(View control, int keyCode) {
        control.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    SDLActivity.onNativeKeyDown(keyCode);
                    // Show the press at once, rather than after the short delay that views get
                    // within a scrollable layout (as the bottom sheet's CoordinatorLayout counts)
                    view.drawableHotspotChanged(event.getX(), event.getY());
                    view.setPressed(true);
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    SDLActivity.onNativeKeyUp(keyCode);
                    break;
                default:
                    break;
            }
            return false;
        });
    }

    private void copyAssets(File filesDir) {
        if (!new File(filesDir, "PINBALL.DAT").exists()) {
            AssetManager assetManager = getAssets();
            try {
                for (String asset : assetManager.list("")) {
                    Log.d(TAG, "Copying " + asset);
                    try (InputStream is = assetManager.open(asset)){
                        try (OutputStream os = new FileOutputStream(new File(filesDir, asset))) {
                            byte[] buffer = new byte[1024];
                            int len;
                            while ((len = is.read(buffer)) != -1) {
                                os.write(buffer, 0, len);
                            }
                        }
                    } catch (IOException e) {
                        e.printStackTrace();
                    }
                }
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    private void setFullscreen() {
        // Sticky immersive mode. The legacy View.SYSTEM_UI_FLAG_* flags no longer hide the system
        // bars for apps targeting Android 15+, so use WindowInsetsController (via AndroidX).
        Window window = getWindow();
        WindowCompat.setDecorFitsSystemWindows(window, false);
        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(window, window.getDecorView());
        controller.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        controller.hide(WindowInsetsCompat.Type.systemBars());
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        // Hide the system bars again whenever the game gets the focus back, e.g. after a dialog,
        // the notification shade or the recent apps screen.
        if (hasFocus) setFullscreen();
    }

    private final StateHelper.IStateListener mStateListener = new StateHelper.IStateListener() {
        @Override
        public void onStateChanged(int state) {
            setVolume(PrefsHelper.getVolume());
            if (player != null) player.setVolume(PrefsHelper.getVolume()/(float) 100, PrefsHelper.getVolume()/(float) 100);
            putTranslations();
            putString(26, PrefsHelper.getUsername("Player 1"));  //TODO abstract ids

            if (state == GameState.RUNNING) {
                gamesInSession++;
                runOnUiThread(() -> firebaseAnalytics.logEvent(FirebaseAnalytics.Event.LEVEL_START, null));
            }

            if (state == GameState.FINISHED) {
                runOnUiThread(() -> firebaseAnalytics.logEvent(FirebaseAnalytics.Event.LEVEL_END, null));
            }
        }

        @Override
        public void onBallInPlungerChanged(boolean isBallInPlunger) {
            if (PrefsHelper.getFullScreenPlunger()) {
                runOnUiThread(() -> mControls.setPlungerShown(isBallInPlunger));
                if (isBallInPlunger) {
                    plungerTimer = new Handler(Looper.getMainLooper());
                    plungerTimer.postDelayed(() -> runOnUiThread(() -> {
                        if (PrefsHelper.getPlungerPopup()) {
                            Toast.makeText(getContext(), R.string.plungerhint, Toast.LENGTH_LONG).show();
                        }
                        mControls.setPlungerShown(true);
                    }), 3000);
                } else {
                    if (plungerTimer != null) {
                        plungerTimer.removeCallbacksAndMessages(null);
                        plungerTimer = null;
                    }
                }
            } else {
                runOnUiThread(() -> bottomSheetBehavior.setState(BottomSheetBehavior.STATE_EXPANDED));
            }
        }

        @Override
        public void onHighScorePresented(int score) {
            if (HighScoreHandler.postHighScore(getContext(), score)) {
                runOnUiThread(() -> Toast.makeText(getContext(), getString(R.string.newhighscore, score), Toast.LENGTH_LONG).show());
                Bundle bndl = new Bundle();
                bndl.putInt(FirebaseAnalytics.Param.SCORE, score);
                runOnUiThread(() -> firebaseAnalytics.logEvent(FirebaseAnalytics.Event.POST_SCORE, bndl));
            }
        }

        @Override
        public int onHighScoreRequested() {
            return PrefsHelper.getHighScore();
        }

        @Override
        public void onStringPresented(String str, int type) {
            final String fstr = str.replace("\n", " ");
            if (type == 1) runOnUiThread(() -> mBinding.missiontxt.setText(fstr));
            else runOnUiThread(() -> mBinding.infotxt.setText(fstr));
        }

        @Override
        public void onClearText(int type) {
            if (type == 1) runOnUiThread(() -> mBinding.missiontxt.setText(""));
            else runOnUiThread(() -> mBinding.infotxt.setText(""));
        }

        @Override
        public void onScorePosted(int score) {
            String str = "" + score;
            runOnUiThread(() -> mBinding.txtscore.setText(str));
        }

        @Override
        public void onBallCountUpdated(int count) {
            ballCount = count;
            if (!PrefsHelper.getRemainingBalls()) {
                String str = getString(R.string.balls, count);
                runOnUiThread(() -> mBinding.ballstxt.setText(str));
            }
        }

        @Override
        public void onCheatsUsed() {
            PrefsHelper.setCheatsUsed(true);
            runOnUiThread(() -> mControls.setCheatAlertShown(true));
            runOnUiThread(() -> firebaseAnalytics.logEvent("cheat_used", null));
        }

        @Override
        public void onGameReady() {
            isGameReady = true;
        }

        @Override
        public void onRemainingBallsRequested(int balls) {
            remainingBalls = balls;
            if (PrefsHelper.getRemainingBalls()) {
                String str = getString(R.string.remainingballs, balls);
                runOnUiThread(() -> mBinding.ballstxt.setText(str));
            }
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        StateHelper.INSTANCE.addListener(mStateListener);
        if (PrefsHelper.getMusic()) {
            if (player == null) {
                player = new MediaPlayer();
                try {
                    AssetFileDescriptor afd = getAssets().openFd("PINBALL.mp3");
                    player.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                    player.prepare();
                    player.setLooping(true);
                    player.setVolume(PrefsHelper.getVolume()/(float) 100, PrefsHelper.getVolume()/(float) 100);
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            }

            player.start();
        }

        if (!isPlaying) pauseNativeThread();
        if (isGameReady) {
            setVolume(PrefsHelper.getVolume());
            if (player != null) player.setVolume(PrefsHelper.getVolume()/(float) 100, PrefsHelper.getVolume()/(float) 100);
        }
        PrefsHelper.setCheatsUsed(checkCheatsUsed());
        setFullscreen();
        setTiltButtons();
        setCustomFonts();
        setBallsText();
        configurePlunger();
    }

    private void setBallsText() {
        if (!PrefsHelper.getRemainingBalls()) {
            String str = getString(R.string.balls, ballCount);
            mBinding.ballstxt.setText(str);
        } else {
            String str = getString(R.string.remainingballs, remainingBalls);
            mBinding.ballstxt.setText(str);
        }
    }

    private void configurePlunger() {
        if (PrefsHelper.getShouldShowBottomPlunger()) {
            PrefsHelper.setShouldShowBottomPlunger(false);
            bottomSheetBehavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            mControls.setPlungerShown(false);
        }
    }

    private void setTiltButtons() {
        mControls.setTiltButtonsShown(PrefsHelper.getTiltButtons());
    }

    private void setCustomFonts() {
        if (PrefsHelper.getCustomFonts()) {
            mControls.setFont(ResourcesCompat.getFont(getContext(), R.font.bauhauscheavy),
                    ResourcesCompat.getColor(getResources(), R.color.purple_200, getTheme()));
        } else {
            mControls.setFont(Typeface.DEFAULT, Color.WHITE);
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        mControls.setLandscape(newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE);
    }

    @Override
    protected void onPause() {
        super.onPause();
        StateHelper.INSTANCE.removeListener(mStateListener);
        if (player != null) player.pause();
    }

    @Override
    protected void onStop() {
        Bundle bndl = new Bundle();
        bndl.putInt("games_per_session", gamesInSession);
        firebaseAnalytics.logEvent("games_per_session", bndl);
        super.onStop();
    }

    @Override
    protected String getMainFunction() {
        return "main";
    }

    @Override
    protected String[] getLibraries() {
        return new String[] {
                "SDL2",
                "SpaceCadetPinball"
        };
    }

    private void putTranslations() {
        int[] ids = getResources().getIntArray(R.array.gametexts_idxs);
        String[] texts = getResources().getStringArray(R.array.gametexts_strings);
        for (int i = 0; i < ids.length; i++) {
            putString(ids[i], texts[i]);
        }
    }

    private native void initNative(String dataPath);

    private native void setVolume(int vol);

    private native void putString(int id, String str);

    private native boolean checkCheatsUsed();
}