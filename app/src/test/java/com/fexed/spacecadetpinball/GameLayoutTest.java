package com.fexed.spacecadetpinball;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.RelativeLayout;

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
 * Lays out the real game screen - SDL's layout with the on-screen controls of activity_main.xml, set
 * up as MainActivity does - under the window insets that a phone reports. Checks that the game and
 * the controls stay clear of the system bars and display cutouts (Android 15+ always lays apps out
 * behind those), and that the buttons are big and placed around the game as intended.
 *
 * <p>Each case is also rendered to {@code app/build/test-snapshots/}, with a stand-in for the table
 * where the game draws it and the system bars and camera cutout drawn on top, for visual review.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// The layout code under test works the same on all the API levels that the app supports
@Config(sdk = 33, qualifiers = GameLayoutTest.PHONE)
public class GameLayoutTest {
    // A 1080 x 2520 px phone, like the one in the bug report...
    static final String PHONE = "w494dp-h1152dp-port-350dpi";
    private static final String PHONE_LANDSCAPE = "w1152dp-h494dp-land-350dpi";
    // ...or the same at a higher density (bigger text and buttons)
    private static final String PHONE_420DPI = "w411dp-h960dp-port-420dpi";
    // A 1080 x 1920 px (16:9) phone, where the table leaves little room for the buttons
    private static final String PHONE_16_9 = "w360dp-h640dp-port-480dpi";

    @Test
    public void portrait_threeButtonNavigation_barsShown() throws IOException {
        Screen screen = layOut("portrait-3-button-nav-bars-shown", 1080, 2520,
                dp(0, 24, 0, 0), dp(0, 0, 0, 48), dp(0, 24, 0, 0), true, false);
        checkPortrait(screen, true);
    }

    @Test
    public void portrait_gestureNavigation_barsShown() throws IOException {
        Screen screen = layOut("portrait-gesture-nav-bars-shown", 1080, 2520,
                dp(0, 24, 0, 0), dp(0, 0, 0, 24), dp(0, 24, 0, 0), true, false);
        checkPortrait(screen, true);
    }

    @Test
    public void portrait_immersive() throws IOException {
        // Hidden bars report no insets; a camera cutout still does
        Screen screen = layOut("portrait-immersive", 1080, 2520,
                Insets.NONE, Insets.NONE, dp(0, 24, 0, 0), true, false);
        checkPortrait(screen, true);
    }

    @Test
    @Config(qualifiers = PHONE_420DPI)
    public void portrait_immersive_420dpi() throws IOException {
        Screen screen = layOut("portrait-immersive-420dpi", 1080, 2520,
                Insets.NONE, Insets.NONE, dp(0, 24, 0, 0), true, false);
        checkPortrait(screen, true);
    }

    @Test
    public void portrait_immersive_ballInPlungerLane() throws IOException {
        Screen screen = layOut("portrait-immersive-plunger", 1080, 2520,
                Insets.NONE, Insets.NONE, dp(0, 24, 0, 0), true, true);
        checkPortrait(screen, true);
    }

    @Test
    public void portrait_immersive_tiltButtonsOff() throws IOException {
        Screen screen = layOut("portrait-immersive-no-tilt-buttons", 1080, 2520,
                Insets.NONE, Insets.NONE, dp(0, 24, 0, 0), false, false);
        checkPortrait(screen, true);
    }

    @Test
    @Config(qualifiers = PHONE_16_9)
    public void portrait_immersive_shortScreen() throws IOException {
        // Not enough room below the table: the buttons keep their least size, over the table
        Screen screen = layOut("portrait-immersive-16-9", 1080, 1920,
                Insets.NONE, Insets.NONE, Insets.NONE, true, false);
        checkPortrait(screen, false);
    }

    @Test
    @Config(qualifiers = PHONE_LANDSCAPE)
    public void landscape_threeButtonNavigation_barsShown() throws IOException {
        // Camera on the left, 3-button navigation bar on the right
        Screen screen = layOut("landscape-3-button-nav-bars-shown", 2520, 1080,
                dp(0, 24, 0, 0), dp(0, 0, 48, 0), dp(24, 0, 0, 0), true, false);
        checkLandscape(screen);
    }

    @Test
    @Config(qualifiers = PHONE_LANDSCAPE)
    public void landscape_immersive() throws IOException {
        Screen screen = layOut("landscape-immersive", 2520, 1080,
                Insets.NONE, Insets.NONE, dp(24, 0, 0, 0), true, false);
        checkLandscape(screen);
    }

    @Test
    @Config(qualifiers = PHONE_LANDSCAPE)
    public void landscape_immersive_ballInPlungerLane() throws IOException {
        Screen screen = layOut("landscape-immersive-plunger", 2520, 1080,
                Insets.NONE, Insets.NONE, dp(24, 0, 0, 0), true, true);
        checkLandscape(screen);
    }

    @Test
    public void rotatingBackToPortrait_restoresThePortraitLayout() throws IOException {
        Screen screen = layOut("portrait-after-rotation", 1080, 2520,
                Insets.NONE, Insets.NONE, dp(0, 24, 0, 0), true, false, true);
        checkPortrait(screen, true);
    }

    // ---------------------------------------------------------------------------------------------

    /** The game screen, laid out. All rects are in the coordinates of the screen. */
    private static final class Screen {
        String name;
        Context context;
        RelativeLayout sdlLayout;
        FakeSdlSurface sdlSurface;
        ActivityMainBinding views;
        Rect visible;
        boolean tiltButtons;
        boolean plunger;
        final List<String> problems = new ArrayList<>();

        Rect rect(View view) {
            Rect rect = new Rect(0, 0, view.getWidth(), view.getHeight());
            sdlLayout.offsetDescendantRectToMyCoords(view, rect);
            return rect;
        }

        String name(View view) {
            return context.getResources().getResourceEntryName(view.getId());
        }

        void expect(boolean condition, String problem) {
            if (!condition) problems.add(problem);
        }

        void assertNoProblems() {
            assertTrue(name + ":\n  " + String.join("\n  ", problems), problems.isEmpty());
        }
    }

    private Screen layOut(String name, int width, int height, Insets statusBar,
                          Insets navigationBar, Insets cutout, boolean tiltButtons,
                          boolean plunger) throws IOException {
        return layOut(name, width, height, statusBar, navigationBar, cutout, tiltButtons, plunger,
                false);
    }

    private Screen layOut(String name, int width, int height, Insets statusBar,
                          Insets navigationBar, Insets cutout, boolean tiltButtons,
                          boolean plunger, boolean rotateFirst) throws IOException {
        Screen screen = new Screen();
        screen.name = name;
        screen.tiltButtons = tiltButtons;
        screen.plunger = plunger;
        screen.context = new ContextThemeWrapper(
                ApplicationProvider.getApplicationContext(), R.style.Theme_SpaceCadetPinball);
        Context context = screen.context;
        boolean landscape = width > height;

        // What SDLActivity.onCreate() builds: a RelativeLayout holding SDL's surface
        screen.sdlLayout = new RelativeLayout(context);
        screen.sdlSurface = new FakeSdlSurface(context);
        screen.sdlLayout.addView(screen.sdlSurface);

        // What MainActivity.onCreate() and onResume() add on top of it, with the default settings
        screen.views = ActivityMainBinding.inflate(LayoutInflater.from(context), screen.sdlLayout, false);
        MainActivity.setUpGameLayout(screen.sdlLayout, screen.views.getRoot());
        GameControls controls = new GameControls(context, screen.views);
        if (rotateFirst) {
            controls.setLandscape(!landscape);
        }
        controls.setLandscape(landscape);
        BottomSheetBehavior.from(screen.views.bottomsheet).setState(BottomSheetBehavior.STATE_HIDDEN);
        controls.setTiltButtonsShown(tiltButtons);
        controls.setPlungerShown(plunger);
        controls.setFont(ResourcesCompat.getFont(context, R.font.bauhauscheavy),
                ResourcesCompat.getColor(context.getResources(), R.color.purple_200, context.getTheme()));
        // The texts shown at the start of a game
        screen.views.infotxt.setText("Player 1");
        screen.views.missiontxt.setText("Awaiting Deployment");
        screen.views.txtscore.setText("0");
        screen.views.ballstxt.setText(context.getString(R.string.balls, 1));

        // The window insets that the system dispatches, then a layout pass at the screen's size
        WindowInsetsCompat insets = new WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), statusBar)
                .setInsets(WindowInsetsCompat.Type.navigationBars(), navigationBar)
                .setInsets(WindowInsetsCompat.Type.displayCutout(), cutout)
                .build();
        ViewCompat.dispatchApplyWindowInsets(screen.sdlLayout, insets);
        screen.sdlLayout.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
        screen.sdlLayout.layout(0, 0, width, height);
        saveSnapshot(screen, width, height, statusBar, navigationBar, cutout);

        Insets covered = Insets.max(Insets.max(statusBar, navigationBar), cutout);
        screen.visible = new Rect(covered.left, covered.top, width - covered.right, height - covered.bottom);
        checkCommon(screen);
        return screen;
    }

    /** Checks that apply to both orientations. */
    private void checkCommon(Screen s) {
        ActivityMainBinding v = s.views;
        // The game and its controls fill the part of the screen that is not covered
        s.expect(s.rect(s.sdlSurface).equals(s.visible), "SDL surface is at "
                + s.rect(s.sdlSurface).toShortString() + ", expected " + s.visible.toShortString());
        s.expect(s.rect(v.getRoot()).equals(s.visible), "controls are at "
                + s.rect(v.getRoot()).toShortString() + ", expected " + s.visible.toShortString());
        // The layout knows where the game draws its picture
        Rect picture = s.sdlSurface.picture();
        picture.offset(s.rect(s.sdlSurface).left, s.rect(s.sdlSurface).top);
        Rect gameArea = s.rect(v.gameArea);
        s.expect(Math.abs(gameArea.left - picture.left) <= 2 && Math.abs(gameArea.top - picture.top) <= 2
                        && Math.abs(gameArea.bottom - picture.bottom) <= 2
                        && Math.abs(Math.min(gameArea.right, s.visible.right) - Math.min(picture.right, s.visible.right)) <= 2,
                "gameArea " + gameArea.toShortString() + " is not where the game draws: " + picture.toShortString());

        // Everything that is shown is on the screen, clear of the bars and cutouts
        View[] shown = {v.left, v.right, v.tiltLeft, v.tiltBottom, v.tiltUpRight, v.tiltRight,
                v.plunger, v.replay, v.playpause, v.settingsbtn, v.txtscore, v.ballstxt, v.infotxt,
                v.missiontxt};
        for (View view : shown) {
            if (view.getVisibility() != View.VISIBLE) continue;
            Rect rect = s.rect(view);
            s.expect(!rect.isEmpty(), s.name(view) + " has no size: " + rect.toShortString());
            s.expect(s.visible.contains(rect), s.name(view) + " " + rect.toShortString()
                    + " is not inside the visible area " + s.visible.toShortString());
        }
        // No button covers another (but the plunger covers the flipper buttons on purpose)
        View[] buttons = {v.left, v.right, v.tiltLeft, v.tiltBottom, v.tiltUpRight, v.tiltRight,
                v.replay, v.playpause, v.settingsbtn};
        for (int i = 0; i < buttons.length; i++) {
            for (int j = i + 1; j < buttons.length; j++) {
                if (buttons[i].getVisibility() != View.VISIBLE || buttons[j].getVisibility() != View.VISIBLE) continue;
                s.expect(!Rect.intersects(s.rect(buttons[i]), s.rect(buttons[j])),
                        s.name(buttons[i]) + " and " + s.name(buttons[j]) + " overlap");
            }
        }
        s.expect(v.plunger.getVisibility() == (s.plunger ? View.VISIBLE : View.INVISIBLE),
                "plunger visibility is " + v.plunger.getVisibility());
        int tilt = s.tiltButtons ? View.VISIBLE : View.GONE;
        s.expect(v.tiltLeft.getVisibility() == tilt && v.tiltBottom.getVisibility() == tilt
                && v.tiltRight.getVisibility() == tilt, "tilt buttons visibility");
    }

    private void checkPortrait(Screen s, boolean roomBelowTable) {
        ActivityMainBinding v = s.views;
        Rect game = s.rect(v.gameArea);
        Rect left = s.rect(v.left);
        Rect right = s.rect(v.right);

        // Big flipper buttons, side by side, right below the table...
        if (roomBelowTable) {
            s.expect(left.top >= game.bottom && left.top <= game.bottom + px(16),
                    "flipper buttons " + left.toShortString() + " are not right below the table " + game.toShortString());
        } else {
            s.expect(left.top < game.bottom, "flipper buttons are expected over the bottom of the table");
        }
        s.expect(left.top == right.top && left.bottom == right.bottom && left.width() == right.width(),
                "flipper buttons " + left.toShortString() + " and " + right.toShortString() + " differ");
        int maxHeight = s.tiltButtons ? px(160) : px(224);
        s.expect(left.height() >= px(88) && left.height() <= maxHeight + 1,
                "flipper buttons are " + dp(left.height()) + "dp tall");
        s.expect(left.width() >= px(150), "flipper buttons are " + dp(left.width()) + "dp wide");
        s.expect(left.right < right.left, "left is not left of right");

        // ...the tilt buttons in a row below them...
        if (s.tiltButtons) {
            for (View tilt : new View[]{v.tiltLeft, v.tiltBottom, v.tiltRight}) {
                Rect rect = s.rect(tilt);
                s.expect(rect.top >= left.bottom, s.name(tilt) + " is not below the flipper buttons");
                s.expect(rect.height() == px(56) && rect.width() >= px(96),
                        s.name(tilt) + " is " + dp(rect.width()) + " x " + dp(rect.height()) + "dp");
            }
            s.expect(s.rect(v.tiltLeft).right < s.rect(v.tiltBottom).left
                    && s.rect(v.tiltBottom).right < s.rect(v.tiltRight).left, "tilt buttons are not in a row");
        }
        s.expect(v.tiltUpRight.getVisibility() == View.GONE, "tilt_up_right is shown in portrait");

        // ...and the score above the table
        for (View text : new View[]{v.txtscore, v.ballstxt}) {
            s.expect(text.getVisibility() == View.VISIBLE && s.rect(text).bottom <= game.top,
                    s.name(text) + " is not above the table");
        }

        // While the ball is in the plunger lane, the plunger covers both flipper buttons
        if (s.plunger) {
            Rect both = new Rect(left);
            both.union(right);
            s.expect(s.rect(v.plunger).equals(both), "plunger " + s.rect(v.plunger).toShortString()
                    + " does not cover the flipper buttons " + both.toShortString());
        }
        s.assertNoProblems();
    }

    private void checkLandscape(Screen s) {
        ActivityMainBinding v = s.views;
        Rect game = s.rect(v.gameArea);
        Rect left = s.rect(v.left);
        Rect right = s.rect(v.right);

        // The flipper buttons fill the columns left and right of the game...
        s.expect(left.right <= game.left && right.left >= game.right,
                "flipper buttons " + left.toShortString() + " and " + right.toShortString()
                        + " are not either side of the game " + game.toShortString());
        s.expect(left.width() >= px(120) && right.width() >= px(120) && left.height() >= px(150)
                        && right.height() >= px(150),
                "flipper buttons are " + dp(left.width()) + " x " + dp(left.height()) + "dp and "
                        + dp(right.width()) + " x " + dp(right.height()) + "dp");
        s.expect(left.top == right.top, "flipper buttons are not level");
        s.expect(left.top >= s.rect(v.playpause).bottom, "left flipper button is not below the pause button");

        // ...with two tilt buttons below each
        View[][] columns = {{v.tiltLeft, v.tiltBottom}, {v.tiltUpRight, v.tiltRight}};
        Rect[] flippers = {left, right};
        for (int c = 0; c < 2; c++) {
            for (View tilt : columns[c]) {
                Rect rect = s.rect(tilt);
                s.expect(tilt.getVisibility() == View.VISIBLE, s.name(tilt) + " is not shown");
                s.expect(rect.top >= flippers[c].bottom && rect.left >= flippers[c].left
                                && rect.right <= flippers[c].right,
                        s.name(tilt) + " " + rect.toShortString() + " is not below its flipper button");
            }
        }

        // The game shows the score itself
        for (View text : new View[]{v.infotxt, v.missiontxt, v.txtscore, v.ballstxt}) {
            s.expect(text.getVisibility() == View.GONE, s.name(text) + " is shown in landscape");
        }

        // The plunger lane is on the right: the plunger covers the right flipper button
        if (s.plunger) {
            s.expect(s.rect(v.plunger).equals(right), "plunger " + s.rect(v.plunger).toShortString()
                    + " does not cover the right flipper button " + right.toShortString());
        }
        s.assertNoProblems();
    }

    // ---------------------------------------------------------------------------------------------

    /**
     * Stands in for SDL's surface, and draws a stand-in for the game's picture where the game draws
     * it. The game scales its 600 x 416 picture (the table, then the score panel) to fit the surface
     * and centres it (fullscrn::window_size_changed()). In portrait, SDLSurface has it render 1.65
     * times as wide as the surface, so that the table fills the width.
     */
    private static final class FakeSdlSurface extends View {
        FakeSdlSurface(Context context) {
            super(context);
        }

        /** Where the game draws its whole picture, in this view's coordinates (maybe beyond it). */
        Rect picture() {
            int width = getWidth();
            int height = getHeight();
            if (width < height) {
                width = (int) Math.floor(width * 1.65);
            }
            float scale = Math.min(width / 600f, height / 416f);
            int offsetX = (int) Math.floor((width - 600 * scale) / 2);
            int offsetY = (int) Math.floor((height - 416 * scale) / 2);
            return new Rect(offsetX, offsetY, width - offsetX, height - offsetY);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawColor(Color.BLACK);
            Rect picture = picture();
            // The table is about the left 375 of the 600 pixels of the picture
            Rect table = new Rect(picture.left, picture.top,
                    picture.left + Math.round(picture.width() * 375 / 600f), picture.bottom);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setColor(0xFF1B2A6B);
            canvas.drawRect(table, paint);
            paint.setColor(0xFF2B2B2B);
            canvas.drawRect(table.right, picture.top, picture.right, picture.bottom, paint);
            // The game's own flippers, near the bottom of the table
            paint.setColor(0xFFC0C0C0);
            paint.setStrokeWidth(table.width() * 0.025f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            float y = table.top + table.height() * 0.87f;
            canvas.drawLine(table.left + table.width() * 0.30f, y - table.height() * 0.03f,
                    table.left + table.width() * 0.44f, y, paint);
            canvas.drawLine(table.left + table.width() * 0.66f, y - table.height() * 0.03f,
                    table.left + table.width() * 0.52f, y, paint);
            paint.setColor(0xFF8090C0);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(table.width() * 0.05f);
            canvas.drawText("table (drawn by the game)", table.centerX(),
                    table.top + table.height() * 0.4f, paint);
            if (picture.right > table.right && table.right < getWidth()) {
                canvas.drawText("score panel", (table.right + Math.min(picture.right, getWidth())) / 2f,
                        table.top + table.height() * 0.4f, paint);
            }
        }
    }

    private static int px(int dp) {
        return Math.round(dp * ApplicationProvider.getApplicationContext()
                .getResources().getDisplayMetrics().density);
    }

    private static int dp(int px) {
        return Math.round(px / ApplicationProvider.getApplicationContext()
                .getResources().getDisplayMetrics().density);
    }

    private static Insets dp(int left, int top, int right, int bottom) {
        return Insets.of(px(left), px(top), px(right), px(bottom));
    }

    /** Renders the screen, then the system bars (translucent) and the camera cutout on top. */
    private static void saveSnapshot(Screen screen, int width, int height, Insets statusBar,
                                     Insets navigationBar, Insets cutout) throws IOException {
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        screen.sdlLayout.draw(canvas);

        Paint bar = new Paint();
        bar.setColor(0xC0505050);
        canvas.drawRect(0, 0, width, statusBar.top, bar);
        canvas.drawRect(0, height - navigationBar.bottom, width, height, bar);
        canvas.drawRect(width - navigationBar.right, 0, width, height, bar);
        Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
        label.setColor(Color.WHITE);
        label.setTextSize(px(14));
        label.setTextAlign(Paint.Align.CENTER);
        if (statusBar.top > 0) {
            canvas.drawText("status bar", width / 4f, statusBar.top * 0.7f, label);
        }
        if (navigationBar.bottom > 0) {
            canvas.drawText(navigationBar.bottom >= px(48) ? "<      O      []" : "______",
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
        try (FileOutputStream out = new FileOutputStream(new File(dir, screen.name + ".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }
}
