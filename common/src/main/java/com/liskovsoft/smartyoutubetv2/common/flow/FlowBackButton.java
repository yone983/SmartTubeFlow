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
 * so without this a menu or the player could never be left.<br/>
 * Hidden till the pointer comes near the top left corner (or the corner is tapped once).
 */
public final class FlowBackButton {
    private static final String TAG_BUTTON = "flow_back_button";
    private static final float SHOWN_ALPHA = 0.85f;
    /** Pointer this close to the corner shows the button */
    private static final int REVEAL_AREA_DP = 96;
    private static final long HIDE_DELAY_MS = 2_000;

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
        button.setAlpha(0f);
        GradientDrawable background = new GradientDrawable();
        background.setShape(GradientDrawable.OVAL);
        background.setColor(0xAA000000);
        background.setStroke((int) (1.5f * density), 0x88FFFFFF);
        button.setBackground(background);
        button.setFocusable(false); // keep D-pad focus logic of the screens untouched
        button.setOnClickListener(v -> {
            if (v.getAlpha() < SHOWN_ALPHA / 2) {
                show(v); // first tap on the hidden button only shows it
            } else {
                activity.onBackPressed();
            }
        });
        button.setOnHoverListener((v, event) -> {
            show(v);
            return false;
        });

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(size, size, Gravity.TOP | Gravity.START);
        params.setMargins(margin, margin, margin, margin);
        content.addView(button, params);
        button.bringToFront();
    }

    /** Hover events of the activity: show the button while the pointer is near the corner. */
    public static void onPointer(Activity activity, android.view.MotionEvent event) {
        if (!FlowDevice.isTheater()) {
            return;
        }
        int action = event.getActionMasked();
        if (action != android.view.MotionEvent.ACTION_HOVER_MOVE && action != android.view.MotionEvent.ACTION_HOVER_ENTER) {
            return;
        }
        ViewGroup content = activity.findViewById(android.R.id.content);
        View button = content != null ? content.findViewWithTag(TAG_BUTTON) : null;
        if (button == null) {
            return;
        }
        float area = REVEAL_AREA_DP * activity.getResources().getDisplayMetrics().density;
        boolean rtl = content.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        float x = rtl ? content.getWidth() - event.getX() : event.getX();
        if (x <= area && event.getY() <= area) {
            show(button);
        }
    }

    private static void show(View button) {
        button.removeCallbacks(HIDE);
        if (button.getAlpha() < SHOWN_ALPHA) {
            button.animate().alpha(SHOWN_ALPHA).setDuration(120).start();
        }
        button.postDelayed(HIDE, HIDE_DELAY_MS);
        sLastShown = new java.lang.ref.WeakReference<>(button);
    }

    private static java.lang.ref.WeakReference<View> sLastShown = new java.lang.ref.WeakReference<>(null);

    private static final Runnable HIDE = () -> {
        View button = sLastShown.get();
        if (button != null) {
            button.animate().alpha(0f).setDuration(250).start();
        }
    };

    /** Keep the button above views added later (e.g. player overlays). */
    public static void bringToFront(Activity activity) {
        ViewGroup content = activity.findViewById(android.R.id.content);
        View button = content != null ? content.findViewWithTag(TAG_BUTTON) : null;
        if (button != null) {
            button.bringToFront();
        }
    }
}
