package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.flow;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;

import com.liskovsoft.smartyoutubetv2.common.flow.FlowArchiveClockSink;
import com.liskovsoft.smartyoutubetv2.common.flow.FlowDanmakuData;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * SmartTube Flow: original stream time of an archive, e.g. "11/29(日) 22:02:03".<br/>
 * Lives inside the player controls, so it is visible only while the controls are shown.
 */
public class ArchiveClockView extends AppCompatTextView implements FlowArchiveClockSink {
    private static final long UPDATE_MS = 250;
    private Source mSource;
    /** null = automatic format */
    private SimpleDateFormat mCustomFormat;
    private final Calendar mCalendar = Calendar.getInstance();
    private final Runnable mUpdate = this::update;

    public ArchiveClockView(Context context) {
        super(context);
        init();
    }

    public ArchiveClockView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public ArchiveClockView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setFocusable(false);
        setVisibility(View.GONE);
        if (!isInEditMode()) {
            applySettings(FlowDanmakuData.instance(getContext()));
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        Registry.register(this);
        scheduleUpdate();
    }

    @Override
    protected void onDetachedFromWindow() {
        Registry.unregister(this);
        removeCallbacks(mUpdate);
        super.onDetachedFromWindow();
    }

    @Override
    public void setSource(@Nullable Source source) {
        mSource = source;
        update();
    }

    @Override
    public void applySettings(FlowDanmakuData data) {
        int saturation = Math.max(0, Math.min(100, data.getArchiveClockSaturation()));
        int hue = Math.max(0, Math.min(360, data.getArchiveClockHue())) % 360;
        // HSL(hue, s%, 100 - 0.35 * s %)
        float lightness = (100f - 0.35f * saturation) / 100f;
        setTextColor(ColorUtils.HSLToColor(new float[] {hue, saturation / 100f, lightness}));
        String pattern = data.getArchiveClockFormat();
        mCustomFormat = null;
        if (pattern != null && !pattern.trim().isEmpty()) {
            try {
                mCustomFormat = new SimpleDateFormat(pattern, Locale.getDefault()); // device time zone
            } catch (IllegalArgumentException e) {
                mCustomFormat = null; // invalid pattern: fall back to automatic
            }
        }
        if (!data.isArchiveClockEnabled()) {
            mSource = null;
        }
        update();
    }

    private void update() {
        removeCallbacks(mUpdate);

        // Controls hidden: don't touch the text (avoids layout passes), just check later
        if (mSource != null && !isParentShown()) {
            if (ViewCompat.isAttachedToWindow(this)) {
                postDelayed(mUpdate, 1_000);
            }
            return;
        }

        long timeMs = mSource != null ? mSource.getClockTimeMs() : -1;
        if (timeMs <= 0) {
            if (getVisibility() != View.GONE) {
                setVisibility(View.GONE);
            }
            if (mSource != null) {
                scheduleUpdate(); // duration may be unknown yet
            }
            return;
        }

        String text = format(timeMs);
        if (!text.contentEquals(getText())) {
            setText(text);
        }
        if (getVisibility() != View.VISIBLE) {
            setVisibility(View.VISIBLE);
        }
        scheduleUpdate();
    }

    private void scheduleUpdate() {
        if (mSource != null && ViewCompat.isAttachedToWindow(this)) {
            postDelayed(mUpdate, UPDATE_MS);
        }
    }

    private boolean isParentShown() {
        return getParent() instanceof View && ((View) getParent()).isShown();
    }

    private String format(long timeMs) {
        if (mCustomFormat != null) {
            return mCustomFormat.format(new Date(timeMs));
        }

        int currentYear = Calendar.getInstance().get(Calendar.YEAR);
        mCalendar.setTimeInMillis(timeMs); // device time zone
        int year = mCalendar.get(Calendar.YEAR);
        String weekday = mCalendar.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.SHORT, Locale.getDefault());
        String date = String.format(Locale.US, "%d/%d(%s) %02d:%02d:%02d",
                mCalendar.get(Calendar.MONTH) + 1, mCalendar.get(Calendar.DAY_OF_MONTH), weekday,
                mCalendar.get(Calendar.HOUR_OF_DAY), mCalendar.get(Calendar.MINUTE), mCalendar.get(Calendar.SECOND));
        return year != currentYear ? year + "/" + date : date;
    }
}
