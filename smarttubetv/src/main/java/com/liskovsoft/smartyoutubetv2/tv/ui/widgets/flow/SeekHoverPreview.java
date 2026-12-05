package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.flow;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.leanback.widget.PlaybackSeekDataProvider;

import java.util.Arrays;
import java.util.Locale;

/**
 * SmartTube Flow: shows the storyboard frame and the time under a hovering pointer on the seek bar
 * (Quest controller / hand pointer, mouse). Purely visual: the playback position isn't touched.
 */
public class SeekHoverPreview implements View.OnHoverListener {
    private static final long AUTO_HIDE_MS = 4_000;

    public interface Source {
        long getDurationMs();
        @Nullable
        PlaybackSeekDataProvider getProvider();
    }

    private final View mBar;
    private final Source mSource;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Runnable mHide = this::hide;
    private PopupWindow mPopup;
    private LinearLayout mContent;
    private ImageView mImage;
    private TextView mTime;
    private int mRequestedIndex = -1;

    public SeekHoverPreview(View bar, Source source) {
        mBar = bar;
        mSource = source;
        bar.setOnHoverListener(this);
        bar.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                hide();
            }
        });
    }

    @Override
    public boolean onHover(View v, MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_HOVER_ENTER:
            case MotionEvent.ACTION_HOVER_MOVE:
                update(event.getX());
                break;
            case MotionEvent.ACTION_HOVER_EXIT:
                hide();
                break;
        }
        return false; // keep default hover handling
    }

    private void update(float x) {
        long duration = mSource.getDurationMs();
        if (duration <= 0 || mBar.getWidth() <= 0 || !mBar.isShown()) {
            hide();
            return;
        }

        ensurePopup();

        float ratio = Math.max(0f, Math.min(1f, x / mBar.getWidth()));
        long positionMs = (long) (ratio * duration);
        mTime.setText(formatTime(positionMs));
        updateImage(positionMs);

        mContent.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int width = mContent.getMeasuredWidth();
        int height = mContent.getMeasuredHeight();
        int margin = (int) (8 * mBar.getResources().getDisplayMetrics().density);
        int xOffset = (int) Math.max(0, Math.min(mBar.getWidth() - width, x - width / 2f));
        int yOffset = -(mBar.getHeight() + height + margin);

        if (mPopup.isShowing()) {
            mPopup.update(mBar, xOffset, yOffset, width, height);
        } else {
            mPopup.setWidth(width);
            mPopup.setHeight(height);
            mPopup.showAsDropDown(mBar, xOffset, yOffset);
        }

        mHandler.removeCallbacks(mHide);
        mHandler.postDelayed(mHide, AUTO_HIDE_MS);
    }

    private void updateImage(long positionMs) {
        PlaybackSeekDataProvider provider = mSource.getProvider();
        long[] positions = provider != null ? provider.getSeekPositions() : null;
        if (positions == null || positions.length == 0) {
            mImage.setVisibility(View.GONE);
            mRequestedIndex = -1;
            return;
        }

        int index = Arrays.binarySearch(positions, positionMs);
        if (index < 0) {
            index = Math.max(0, -index - 2); // frame that started before the position
        }
        index = Math.min(index, positions.length - 1);

        if (index == mRequestedIndex) {
            return;
        }
        mRequestedIndex = index;
        provider.getThumbnail(index, new PlaybackSeekDataProvider.ResultCallback() {
            @Override
            public void onThumbnailLoaded(Bitmap bitmap, int loadedIndex) {
                if (loadedIndex != mRequestedIndex || mImage == null) {
                    return;
                }
                mImage.setImageBitmap(bitmap);
                mImage.setVisibility(bitmap != null ? View.VISIBLE : View.GONE);
            }
        });
    }

    private void ensurePopup() {
        if (mPopup != null) {
            return;
        }
        Context context = mBar.getContext();
        float density = context.getResources().getDisplayMetrics().density;

        mContent = new LinearLayout(context);
        mContent.setOrientation(LinearLayout.VERTICAL);
        mContent.setGravity(Gravity.CENTER_HORIZONTAL);
        int padding = (int) (4 * density);
        mContent.setPadding(padding, padding, padding, padding);
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xCC000000);
        background.setCornerRadius(6 * density);
        mContent.setBackground(background);

        mImage = new ImageView(context);
        mImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        mImage.setVisibility(View.GONE);
        mContent.addView(mImage, new LinearLayout.LayoutParams((int) (192 * density), (int) (108 * density)));

        mTime = new TextView(context);
        mTime.setTextColor(Color.WHITE);
        mTime.setTextSize(16);
        mTime.setGravity(Gravity.CENTER);
        mContent.addView(mTime, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mPopup = new PopupWindow(mContent, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, false);
        mPopup.setTouchable(false);
        mPopup.setFocusable(false);
        mPopup.setClippingEnabled(false);
    }

    private void hide() {
        mHandler.removeCallbacks(mHide);
        mRequestedIndex = -1;
        if (mPopup != null && mPopup.isShowing()) {
            try {
                mPopup.dismiss();
            } catch (IllegalArgumentException e) {
                // window already gone
            }
        }
    }

    private static String formatTime(long ms) {
        long seconds = ms / 1000;
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long secs = seconds % 60;
        return hours > 0
                ? String.format(Locale.US, "%d:%02d:%02d", hours, minutes, secs)
                : String.format(Locale.US, "%d:%02d", minutes, secs);
    }
}
