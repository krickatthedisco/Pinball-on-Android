package com.fexed.spacecadetpinball;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.ColorInt;
import androidx.constraintlayout.widget.ConstraintSet;

import com.fexed.spacecadetpinball.databinding.ActivityMainBinding;
import com.google.android.material.button.MaterialButton;

/**
 * The on-screen controls of the game screen (activity_main.xml): arranges them for portrait or
 * landscape, and shows the ones that depend on the settings or on the game.
 *
 * <p>In portrait, the flipper buttons are right below the table, the tilt buttons below them and
 * the score above the table. In landscape, where the game shows its own score panel, the buttons
 * are in two columns, left and right of the game.
 *
 * <p>The game screen handles rotation itself, so both arrangements apply to the same views: the
 * landscape one comes from activity_main_land_constraints.xml.
 */
final class GameControls {
    private final ActivityMainBinding views;
    private final ConstraintSet portraitConstraints = new ConstraintSet();
    private final ConstraintSet landscapeConstraints = new ConstraintSet();

    private boolean landscape = false;
    private boolean tiltButtonsShown = true;
    private boolean plungerShown = false;
    private boolean cheatAlertShown = false;

    GameControls(Context context, ActivityMainBinding views) {
        this.views = views;
        portraitConstraints.clone(views.controls); // as inflated from activity_main.xml
        landscapeConstraints.clone(context, R.layout.activity_main_land_constraints);
        updateVisibility();
    }

    void setLandscape(boolean landscape) {
        this.landscape = landscape;
        (landscape ? landscapeConstraints : portraitConstraints).applyTo(views.controls);
        updateVisibility(); // applying constraints also resets the views' visibility
    }

    void setTiltButtonsShown(boolean shown) {
        tiltButtonsShown = shown;
        updateVisibility();
    }

    /** Shows the plunger button over the flipper buttons, while the ball waits to be launched. */
    void setPlungerShown(boolean shown) {
        plungerShown = shown;
        updateVisibility();
    }

    void setCheatAlertShown(boolean shown) {
        cheatAlertShown = shown;
        updateVisibility();
    }

    /** Sets the font and the color of the texts and of the buttons' labels. */
    void setFont(Typeface font, @ColorInt int color) {
        for (TextView text : new TextView[]{views.infotxt, views.missiontxt, views.txtscore,
                views.ballstxt, views.left, views.right, views.tiltLeft, views.tiltBottom,
                views.tiltUpRight, views.tiltRight, views.bottomPlunger}) {
            text.setTypeface(font);
            text.setTextColor(color);
        }
        ColorStateList iconColor = ColorStateList.valueOf(color);
        for (MaterialButton tilt : new MaterialButton[]{views.tiltLeft, views.tiltBottom,
                views.tiltUpRight, views.tiltRight}) {
            tilt.setIconTint(iconColor);
        }
        views.plunger.setTypeface(font); // keeps its own color
    }

    private void updateVisibility() {
        int texts = landscape ? View.GONE : View.VISIBLE;
        views.infotxt.setVisibility(texts);
        views.missiontxt.setVisibility(texts);
        views.txtscore.setVisibility(texts);
        views.ballstxt.setVisibility(texts);

        int tilt = tiltButtonsShown ? View.VISIBLE : View.GONE;
        views.tiltLeft.setVisibility(tilt);
        views.tiltBottom.setVisibility(tilt);
        views.tiltRight.setVisibility(tilt);
        views.tiltUpRight.setVisibility(landscape ? tilt : View.GONE); // for the right hand

        views.plunger.setVisibility(plungerShown ? View.VISIBLE : View.INVISIBLE);
        views.cheatAlert.setVisibility(cheatAlertShown ? View.VISIBLE : View.INVISIBLE);
    }
}
