package com.fexed.spacecadetpinball;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RelativeLayout;
import android.widget.TextView;

import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.test.core.app.ApplicationProvider;

import com.fexed.spacecadetpinball.databinding.ActivityMainBinding;
import com.google.android.material.bottomsheet.BottomSheetBehavior;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Lays out the real game screen - SDL's layout with the on-screen controls of activity_main.xml,
 * as set up by {@link MainActivity#setUpGameLayout} - under the window insets that a phone reports,
 * and checks that the game and every control stay inside the part of the screen that is not covered
 * by the system bars or a display cutout. Android 15+ always lays apps out behind those.
 *
 * <p>Each case is also rendered to {@code app/build/test-snapshots/}, with the system bars and
 * the camera cutout drawn on top, for visual review.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36, qualifiers = "w494dp-h1152dp-port-350dpi")
public class GameLayoutTest {
    private static final String LANDSCAPE = "w1152dp-h494dp-land-350dpi";
    // A 1080 x 2520 px phone at 350 dpi, like the one in the bug report
    private static final int SHORT_SIDE = 1080;
    private static final int LONG_SIDE = 2520;

    @Test
    public void portrait_threeButtonNavigation_barsShown() throws IOException {
        check("portrait-3-button-nav-bars-shown", false,
                Insets.of(0, dp(24), 0, 0), Insets.of(0, 0, 0, dp(48)), Insets.of(0, dp(24), 0, 0));
    }

    @Test
    public void portrait_gestureNavigation_barsShown() throws IOException {
        check("portrait-gesture-nav-bars-shown", false,
                Insets.of(0, dp(24), 0, 0), Insets.of(0, 0, 0, dp(24)), Insets.of(0, dp(24), 0, 0));
    }

    @Test
    public void portrait_immersive_barsHidden() throws IOException {
        // Hidden bars report no insets; a camera cutout still does
        check("portrait-immersive", false, Insets.NONE, Insets.NONE, Insets.of(0, dp(24), 0, 0));
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    public void landscape_threeButtonNavigation_barsShown() throws IOException {
        // Camera on the left, 3-button navigation bar on the right
        check("landscape-3-button-nav-bars-shown", true,
                Insets.of(0, dp(24), 0, 0), Insets.of(0, 0, dp(48), 0), Insets.of(dp(24), 0, 0, 0));
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    public void landscape_immersive_barsHidden() throws IOException {
        check("landscape-immersive", true, Insets.NONE, Insets.NONE, Insets.of(dp(24), 0, 0, 0));
    }

    private void check(String name, boolean landscape, Insets statusBar, Insets navigationBar,
                       Insets cutout) throws IOException {
        Context context = new ContextThemeWrapper(
                ApplicationProvider.getApplicationContext(), R.style.Theme_SpaceCadetPinball);
        int width = landscape ? LONG_SIDE : SHORT_SIDE;
        int height = landscape ? SHORT_SIDE : LONG_SIDE;

        // What SDLActivity.onCreate() builds: a RelativeLayout holding SDL's surface
        RelativeLayout sdlLayout = new RelativeLayout(context);
        View sdlSurface = new View(context); // stand-in for SDLSurface, same default layout params
        sdlSurface.setBackgroundColor(0xFF1B2A6B);
        sdlLayout.addView(sdlSurface);

        // What MainActivity.onCreate() adds on top of it
        ActivityMainBinding controls =
                ActivityMainBinding.inflate(LayoutInflater.from(context), sdlLayout, false);
        MainActivity.setUpGameLayout(sdlLayout, controls.getRoot());
        BottomSheetBehavior.from(controls.bottomsheet).setState(BottomSheetBehavior.STATE_HIDDEN);
        showGameTexts(context, controls, landscape);

        // The window insets the system dispatches, then a layout pass at the screen size
        WindowInsetsCompat insets = new WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), statusBar)
                .setInsets(WindowInsetsCompat.Type.navigationBars(), navigationBar)
                .setInsets(WindowInsetsCompat.Type.displayCutout(), cutout)
                .build();
        ViewCompat.dispatchApplyWindowInsets(sdlLayout, insets);
        sdlLayout.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
        sdlLayout.layout(0, 0, width, height);
        saveSnapshot(name, sdlLayout, width, height, statusBar, navigationBar, cutout);

        Insets covered = Insets.max(Insets.max(statusBar, navigationBar), cutout);
        Rect visible = new Rect(covered.left, covered.top, width - covered.right, height - covered.bottom);
        List<String> problems = new ArrayList<>();
        expectSame(problems, "SDL surface", rectIn(sdlLayout, sdlSurface), visible);
        expectSame(problems, "controls overlay", rectIn(sdlLayout, controls.getRoot()), visible);
        View[] buttonsAndTexts = {controls.left, controls.right, controls.tiltLeft, controls.tiltRight,
                controls.tiltBottom, controls.replay, controls.playpause, controls.settingsbtn,
                controls.txtscore, controls.ballstxt, controls.infotxt, controls.missiontxt};
        for (View view : buttonsAndTexts) {
            if (view.getVisibility() != View.VISIBLE) continue;
            String id = context.getResources().getResourceEntryName(view.getId());
            Rect rect = rectIn(sdlLayout, view);
            if (rect.isEmpty()) {
                problems.add(id + " has no size: " + rect.toShortString());
            } else if (!visible.contains(rect)) {
                problems.add(id + " " + rect.toShortString() + " is not inside the visible area "
                        + visible.toShortString());
            }
        }
        assertTrue(name + ":\n  " + String.join("\n  ", problems), problems.isEmpty());
    }

    /** The texts and (default) fonts shown at the start of a game, as in the bug report. */
    private static void showGameTexts(Context context, ActivityMainBinding controls, boolean landscape) {
        controls.infotxt.setText("Player 1");
        controls.missiontxt.setText("Awaiting Deployment");
        controls.txtscore.setText("0");
        controls.ballstxt.setText("Ball 1");
        Typeface font = ResourcesCompat.getFont(context, R.font.bauhauscheavy);
        int purple = ResourcesCompat.getColor(context.getResources(), R.color.purple_200, context.getTheme());
        for (TextView text : new TextView[]{controls.infotxt, controls.missiontxt, controls.txtscore,
                controls.ballstxt, controls.tiltLeft, controls.tiltRight, controls.tiltBottom,
                controls.left, controls.right}) {
            text.setTypeface(font);
            text.setTextColor(purple);
        }
        if (landscape) { // as MainActivity.onConfigurationChanged() does
            controls.infotxt.setVisibility(View.GONE);
            controls.missiontxt.setVisibility(View.GONE);
            controls.txtscore.setVisibility(View.GONE);
            controls.ballstxt.setVisibility(View.GONE);
        }
    }

    private static void expectSame(List<String> problems, String what, Rect actual, Rect expected) {
        if (!actual.equals(expected)) {
            problems.add(what + " is at " + actual.toShortString() + ", expected the visible area "
                    + expected.toShortString());
        }
    }

    private static Rect rectIn(ViewGroup root, View view) {
        Rect rect = new Rect(0, 0, view.getWidth(), view.getHeight());
        root.offsetDescendantRectToMyCoords(view, rect);
        return rect;
    }

    private static int dp(int dp) {
        return Math.round(dp * ApplicationProvider.getApplicationContext()
                .getResources().getDisplayMetrics().density);
    }

    /** Renders the layout, then the system bars (translucent) and camera cutout on top of it. */
    private static void saveSnapshot(String name, View root, int width, int height, Insets statusBar,
                                     Insets navigationBar, Insets cutout) throws IOException {
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        root.draw(canvas);

        Paint bar = new Paint();
        bar.setColor(0xC0505050);
        canvas.drawRect(0, 0, width, statusBar.top, bar);
        canvas.drawRect(0, height - navigationBar.bottom, width, height, bar);
        canvas.drawRect(width - navigationBar.right, 0, width, height, bar);
        Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
        label.setColor(Color.WHITE);
        label.setTextSize(dp(14));
        label.setTextAlign(Paint.Align.CENTER);
        if (statusBar.top > 0) {
            canvas.drawText("status bar", width / 4f, statusBar.top * 0.7f, label);
        }
        if (navigationBar.bottom > 0) {
            canvas.drawText(navigationBar.bottom >= dp(48) ? "<      O      []" : "______",
                    width / 2f, height - navigationBar.bottom * 0.35f, label);
        }
        if (navigationBar.right > 0) {
            canvas.save();
            canvas.rotate(-90, width - navigationBar.right / 2f, height / 2f);
            canvas.drawText("<      O      []", width - navigationBar.right / 2f, height / 2f, label);
            canvas.restore();
        }
        Paint camera = new Paint(Paint.ANTI_ALIAS_FLAG);
        camera.setColor(0xFF303030);
        if (cutout.top > 0) {
            canvas.drawCircle(width / 2f, cutout.top / 2f, cutout.top / 3f, camera);
        }
        if (cutout.left > 0) {
            canvas.drawCircle(cutout.left / 2f, height / 2f, cutout.left / 3f, camera);
        }

        File dir = new File("build/test-snapshots");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("cannot create " + dir.getAbsolutePath());
        }
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }
}
