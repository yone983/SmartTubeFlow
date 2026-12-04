package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.flow;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.liskovsoft.smartyoutubetv2.common.flow.FlowDanmakuData;
import com.liskovsoft.smartyoutubetv2.common.flow.FlowDanmakuSink;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * SmartTube Flow: transparent overlay that draws flowing comments (danmaku) on a single Canvas.<br/>
 * No child views, no layout passes: one {@link #onDraw(Canvas)} per frame, and only while something moves.
 */
public class DanmakuView extends View implements FlowDanmakuSink {
    /** Base time for a comment to cross the screen at speed 15 (Flow Youtube Chat: 6400ms * 15 / speed). */
    private static final float BASE_DURATION_MS = 6400f * 15f;
    /** Chat arrives in batches every few seconds. Spread every batch over this time. */
    private static final long SPREAD_MS = 2500;
    /** Gap between comments in one lane, relative to the font size. */
    private static final float MIN_SPACING = 0.5f;

    private static class Comment {
        String text;
        int color;
        float width;
        int lane;
        /** 0 = right edge, 1 = fully gone at the left */
        float progress;
    }

    private final List<Comment> mActive = new ArrayList<>();
    private final ArrayDeque<Comment> mPending = new ArrayDeque<>();
    private final Paint mFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean mPlaying = true;
    private boolean mSmoothing = true;
    private float mSpeed = 1f;
    private long mLastFrameMs;
    private long mLastReleaseMs;

    // Settings
    private boolean mEnabled = true;
    private int mAlpha = 204;
    private int mFontSizePercent = 80;
    private int mLaneCount = 12;
    private boolean mBold = true;
    private int mFlowSpeed = 18;
    private int mMaxCount = 40;
    private int mRangeTopPercent = 0;
    private int mRangeBottomPercent = 100;

    // Derived from the view size
    private float mFontPx;
    private float mLaneHeight;
    private float mTop;

    public DanmakuView(Context context) {
        super(context);
        init();
    }

    public DanmakuView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public DanmakuView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setFocusable(false);
        setClickable(false);
        setWillNotDraw(false);
        mStrokePaint.setStyle(Paint.Style.STROKE);
        mStrokePaint.setStrokeJoin(Paint.Join.ROUND);
        mStrokePaint.setColor(Color.BLACK);
        if (!isInEditMode()) {
            applySettings(FlowDanmakuData.instance(getContext()));
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        Registry.register(this);
    }

    @Override
    protected void onDetachedFromWindow() {
        Registry.unregister(this);
        clear();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        updateMetrics();
    }

    // ---- FlowDanmakuSink ----

    @Override
    public void addComment(String text, int color) {
        if (!mEnabled || text == null || text.isEmpty()) {
            return;
        }

        Comment comment = new Comment();
        comment.text = text;
        comment.color = color;
        mPending.addLast(comment);

        // Too far behind: drop the oldest ones
        while (mPending.size() > mMaxCount) {
            mPending.pollFirst();
        }

        kick();
    }

    @Override
    public void clear() {
        mActive.clear();
        mPending.clear();
        invalidate();
    }

    @Override
    public void setPlaying(boolean playing) {
        if (mPlaying != playing) {
            mPlaying = playing;
            kick();
        }
    }

    @Override
    public void setSmoothing(boolean smoothing) {
        mSmoothing = smoothing;
    }

    @Override
    public void setSpeed(float speed) {
        mSpeed = speed > 0 ? speed : 1f;
    }

    @Override
    public void applySettings(FlowDanmakuData data) {
        mEnabled = data.isEnabled();
        mAlpha = Math.round(clamp(data.getOpacityPercent(), 0, 100) * 2.55f);
        mFontSizePercent = clamp(data.getFontSizePercent(), 10, 200);
        mLaneCount = clamp(data.getLaneCount(), 1, 50);
        mBold = data.isBold();
        mFlowSpeed = clamp(data.getSpeed(), 1, 100);
        mMaxCount = clamp(data.getMaxCount(), 1, 500);
        mRangeTopPercent = clamp(data.getRangeTopPercent(), 0, 99);
        mRangeBottomPercent = clamp(data.getRangeBottomPercent(), mRangeTopPercent + 1, 100);

        Typeface typeface = mBold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT;
        mFillPaint.setTypeface(typeface);
        mStrokePaint.setTypeface(typeface);

        if (!mEnabled) {
            clear();
        }

        updateMetrics();
        // Old comments keep their measured width; new font applies to new comments
        for (Comment comment : mActive) {
            comment.width = mFillPaint.measureText(comment.text);
            comment.lane = Math.min(comment.lane, mLaneCount - 1);
        }
        invalidate();
    }

    // ---- Internals ----

    private void updateMetrics() {
        int height = getHeight();
        if (height <= 0) {
            return;
        }
        float rangeTop = height * mRangeTopPercent / 100f;
        float rangeBottom = height * mRangeBottomPercent / 100f;
        mTop = rangeTop;
        mLaneHeight = (rangeBottom - rangeTop) / mLaneCount;
        mFontPx = Math.max(8f, mLaneHeight * mFontSizePercent / 100f);
        mFillPaint.setTextSize(mFontPx);
        mStrokePaint.setTextSize(mFontPx);
        mStrokePaint.setStrokeWidth(Math.max(2f, mFontPx * 0.09f));
    }

    private float getDurationMs() {
        return BASE_DURATION_MS / mFlowSpeed;
    }

    /** Make sure the next frame is drawn. */
    private void kick() {
        if (mLastFrameMs == 0) {
            mLastFrameMs = SystemClock.uptimeMillis();
        }
        postInvalidateOnAnimation();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        long now = SystemClock.uptimeMillis();
        long elapsed = mLastFrameMs == 0 ? 0 : now - mLastFrameMs;
        mLastFrameMs = now;
        // Long gap (e.g. app was in background): don't jump
        if (elapsed > 200) {
            elapsed = 16;
        }

        int width = getWidth();
        if (width <= 0 || mLaneHeight <= 0) {
            return;
        }

        if (mPlaying) {
            float delta = elapsed * mSpeed / getDurationMs();
            for (int i = mActive.size() - 1; i >= 0; i--) {
                Comment comment = mActive.get(i);
                comment.progress += delta;
                if (comment.progress >= 1f) {
                    mActive.remove(i);
                }
            }
            releasePending(now, width);
        }

        for (Comment comment : mActive) {
            float x = width - (width + comment.width) * comment.progress;
            float baseline = mTop + mLaneHeight * comment.lane + (mLaneHeight + mFontPx) / 2f - mFontPx * 0.1f;
            mStrokePaint.setAlpha(mAlpha);
            canvas.drawText(comment.text, x, baseline, mStrokePaint);
            mFillPaint.setColor(comment.color);
            mFillPaint.setAlpha(mAlpha);
            canvas.drawText(comment.text, x, baseline, mFillPaint);
        }

        if (mPlaying && (!mActive.isEmpty() || !mPending.isEmpty())) {
            postInvalidateOnAnimation();
        } else {
            mLastFrameMs = 0;
        }
    }

    /** Move queued comments onto the screen, evenly spread over time. */
    private void releasePending(long now, int width) {
        if (mPending.isEmpty()) {
            return;
        }

        long interval = mSmoothing ? SPREAD_MS / Math.max(1, mPending.size()) : 0;
        if (now - mLastReleaseMs < interval) {
            return;
        }
        mLastReleaseMs = now;

        Comment comment = mPending.pollFirst();
        comment.width = mFillPaint.measureText(comment.text);
        comment.progress = 0f;
        comment.lane = findLane(comment, width);

        if (mActive.size() >= mMaxCount) {
            removeOldest();
        }
        mActive.add(comment);
    }

    private void removeOldest() {
        int oldest = -1;
        float maxProgress = -1f;
        for (int i = 0; i < mActive.size(); i++) {
            if (mActive.get(i).progress > maxProgress) {
                maxProgress = mActive.get(i).progress;
                oldest = i;
            }
        }
        if (oldest >= 0) {
            mActive.remove(oldest);
        }
    }

    /**
     * Pick the top-most lane where the new comment neither touches the last comment of that lane now,
     * nor catches up with it before that one leaves the screen (longer comments move faster).
     * If every lane is busy, use the lane whose last comment is the furthest ahead.
     */
    private int findLane(Comment comment, int width) {
        Comment[] lastInLane = new Comment[mLaneCount];
        for (Comment other : mActive) {
            if (other.lane < mLaneCount) {
                Comment last = lastInLane[other.lane];
                if (last == null || other.progress < last.progress) {
                    lastInLane[other.lane] = other;
                }
            }
        }

        float gap = mFontPx * MIN_SPACING;
        int bestLane = 0;
        float bestScore = -Float.MAX_VALUE;

        for (int lane = 0; lane < mLaneCount; lane++) {
            Comment last = lastInLane[lane];
            if (last == null) {
                return lane;
            }

            // Space between the tail of the last comment and the right edge
            float lastX = width - (width + last.width) * last.progress;
            float tailSpace = width - (lastX + last.width) - gap;

            // Where is the head of the new comment when the last one has fully left?
            float remaining = 1f - last.progress; // fraction of duration
            float newHeadX = width - (width + comment.width) * remaining;

            if (tailSpace >= 0 && newHeadX >= 0) {
                return lane;
            }

            float score = Math.min(tailSpace, newHeadX);
            if (score > bestScore) {
                bestScore = score;
                bestLane = lane;
            }
        }

        return bestLane;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
