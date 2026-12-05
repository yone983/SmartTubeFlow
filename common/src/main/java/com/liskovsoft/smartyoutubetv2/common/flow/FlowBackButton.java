package com.liskovsoft.smartyoutubetv2.common.flow;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * SmartTube Flow: small on-screen BACK button.<br/>
 * Inside "SmartTube Flow Theater" (Quest VR) the system bar can't send BACK to our panel,
 * so without this a menu or the player could never be left.
 */
public final class FlowBackButton {
    private static final String TAG_BUTTON = "flow_back_button";

    private FlowBackButton() {
    }

    public static void attachIfNeeded(Activity activity) {
        if (!FlowDevice.isTheater()) {
            return;
        }

        ViewGroup content = activity.findViewById(android.R.id.content);
        if (content == null || content.findViewWithTag(TAG_BUTTON) != null) {
            return;
        }

        float density = activity.getResources().getDisplayMetrics().density;
        int size = (int) (40 * density);
        int margin = (int) (8 * density);

        TextView button = new TextView(activity);
        button.setTag(TAG_BUTTON);
        button.setText("←");
        button.setTextSize(22);
        button.setTextColor(Color.WHITE);
        button.setGravity(Gravity.CENTER);
        button.setAlpha(0.75f);
        GradientDrawable background = new GradientDrawable();
        background.setShape(GradientDrawable.OVAL);
        background.setColor(0xAA000000);
        background.setStroke((int) (1.5f * density), 0x88FFFFFF);
        button.setBackground(background);
        button.setFocusable(false); // keep D-pad focus logic of the screens untouched
        button.setOnClickListener(v -> activity.onBackPressed());

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(size, size, Gravity.TOP | Gravity.START);
        params.setMargins(margin, margin, margin, margin);
        content.addView(button, params);
        button.bringToFront();
    }

    /** Keep the button above views added later (e.g. player overlays). */
    public static void bringToFront(Activity activity) {
        ViewGroup content = activity.findViewById(android.R.id.content);
        View button = content != null ? content.findViewWithTag(TAG_BUTTON) : null;
        if (button != null) {
            button.bringToFront();
        }
    }
}
