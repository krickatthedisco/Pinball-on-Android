package com.fexed.spacecadetpinball;

import android.view.View;
import android.view.ViewGroup;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/**
 * Apps targeting Android 15 or newer are always laid out edge-to-edge, i.e. behind the status
 * bar, the navigation bar and display cutouts, so screens must keep their content clear of them.
 */
final class SystemBarInsets {
    private static final int SAFE_AREA =
            WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout();

    private SystemBarInsets() {
    }

    /**
     * Pads {@code view} so that its children stay inside the safe area, while the view's own
     * background still fills the area behind the system bars.
     */
    static void padToSafeArea(View view) {
        final int left = view.getPaddingLeft();
        final int top = view.getPaddingTop();
        final int right = view.getPaddingRight();
        final int bottom = view.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(view, (v, windowInsets) -> {
            Insets safe = windowInsets.getInsets(SAFE_AREA);
            v.setPadding(left + safe.left, top + safe.top, right + safe.right, bottom + safe.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    /**
     * Keeps a screen's root view inside the safe area and above the on-screen keyboard by
     * adjusting its margins, so that scroll views can still bring the focused field into view.
     */
    static void fitRootToSafeArea(View root) {
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, windowInsets) -> {
            Insets safe = windowInsets.getInsets(SAFE_AREA | WindowInsetsCompat.Type.ime());
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                if (mlp.leftMargin != safe.left || mlp.topMargin != safe.top
                        || mlp.rightMargin != safe.right || mlp.bottomMargin != safe.bottom) {
                    mlp.setMargins(safe.left, safe.top, safe.right, safe.bottom);
                    v.setLayoutParams(mlp);
                }
            }
            return WindowInsetsCompat.CONSUMED;
        });
    }
}
