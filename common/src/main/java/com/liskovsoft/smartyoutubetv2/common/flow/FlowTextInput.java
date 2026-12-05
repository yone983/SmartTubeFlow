package com.liskovsoft.smartyoutubetv2.common.flow;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;

import com.liskovsoft.smartyoutubetv2.common.R;

import java.lang.ref.WeakReference;

/**
 * SmartTube Flow: text typed in "SmartTube Flow Theater".<br/>
 * Inside the VR panel the system keyboard can't reach our text fields (we run on the theater's
 * virtual display), so the theater has its own input box and sends the text here.
 */
public final class FlowTextInput {
    public static final String ACTION_TEXT = "io.github.yone983.smarttubeflow.action.THEATER_TEXT";
    public static final String EXTRA_TEXT = "text";
    public static final String EXTRA_SUBMIT = "submit";
    /** To the theater: show/hide its input box. */
    private static final String THEATER_PACKAGE = "io.github.yone983.smarttubeflow.theater";
    private static final String ACTION_FOCUS = "io.github.yone983.smarttubeflow.theater.action.TEXT_FOCUS";
    private static Boolean sLastVisible;

    private static WeakReference<Activity> sTop = new WeakReference<>(null);
    private static boolean sRegistered;

    private FlowTextInput() {
    }

    /** Call from every screen's onResume. */
    public static void onResume(Activity activity) {
        sTop = new WeakReference<>(activity);

        if (!FlowDevice.isTheater()) {
            return;
        }

        watchFocus(activity);

        if (sRegistered) {
            return;
        }
        sRegistered = true;

        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                apply(intent.getStringExtra(EXTRA_TEXT), intent.getBooleanExtra(EXTRA_SUBMIT, false));
            }
        };
        Context app = activity.getApplicationContext();
        IntentFilter filter = new IntentFilter(ACTION_TEXT);
        if (Build.VERSION.SDK_INT >= 33) {
            app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            app.registerReceiver(receiver, filter);
        }
    }

    /** Tells the theater to show its input box while one of our text fields has the focus. */
    private static void watchFocus(Activity activity) {
        View decor = activity.getWindow().getDecorView();
        if (decor.getTag(R.id.flow_focus_watcher) == null) {
            decor.setTag(R.id.flow_focus_watcher, Boolean.TRUE);
            decor.getViewTreeObserver().addOnGlobalFocusChangeListener((oldFocus, newFocus) -> notifyFocus(activity, newFocus));
        }
        // The focus of a newly shown screen isn't set yet
        decor.postDelayed(() -> notifyFocus(activity, activity.getCurrentFocus()), 300);
    }

    private static void notifyFocus(Activity activity, View focus) {
        if (sTop.get() != activity) {
            return;
        }
        boolean visible = focus instanceof EditText && focus.isShown();
        if (sLastVisible != null && sLastVisible == visible) {
            return;
        }
        sLastVisible = visible;

        Intent intent = new Intent(ACTION_FOCUS).setPackage(THEATER_PACKAGE).putExtra("visible", visible);
        if (visible) {
            intent.putExtra(EXTRA_TEXT, ((EditText) focus).getText().toString());
        }
        android.util.Log.d("FlowTextInput", "Theater input box: " + visible);
        activity.sendBroadcast(intent);
    }

    private static void apply(String text, boolean submit) {
        Activity activity = sTop.get();
        if (activity == null || text == null) {
            return;
        }

        View focused = activity.getCurrentFocus();
        EditText edit = focused instanceof EditText ? (EditText) focused : findEditText(activity.getWindow().getDecorView());
        if (edit == null) {
            return;
        }

        edit.requestFocus();
        edit.setText(text);
        edit.setSelection(edit.getText().length());

        if (submit) {
            sLastVisible = false; // the theater hides its box after "Enter"
            int action = edit.getImeOptions() & EditorInfo.IME_MASK_ACTION;
            if (edit.getClass().getName().contains("Search")) {
                action = EditorInfo.IME_ACTION_SEARCH;
            } else if (action == EditorInfo.IME_ACTION_UNSPECIFIED || action == EditorInfo.IME_ACTION_NONE) {
                action = EditorInfo.IME_ACTION_DONE;
            }
            edit.onEditorAction(action);
        }
    }

    private static EditText findEditText(View view) {
        if (view instanceof EditText && view.isShown()) {
            return (EditText) view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                EditText result = findEditText(group.getChildAt(i));
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }
}
