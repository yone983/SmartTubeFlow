package com.liskovsoft.smartyoutubetv2.common.flow;

import android.os.Handler;
import android.os.Looper;

import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.BasePlayerController;

import java.util.ArrayDeque;

import io.reactivex.disposables.Disposable;

/**
 * SmartTube Flow: flowing comments for archived streams (chat replay), in sync with the playback position.
 */
public class FlowChatReplayController extends BasePlayerController {
    private static final String TAG = FlowChatReplayController.class.getSimpleName();
    private static final long TICK_MS = 200;
    /** Position jumps bigger than this are treated as a seek */
    private static final long SEEK_FORWARD_MS = 5_000;
    private static final long SEEK_BACKWARD_MS = 1_500;
    /** Load the next chunk when fewer than this is buffered */
    private static final long PREFETCH_MS = 20_000;

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Runnable mTick = this::tick;
    private final ArrayDeque<FlowChatReplay.Item> mBuffer = new ArrayDeque<>();

    private FlowWatchPageInfo mInfo;
    private Disposable mInfoAction;
    private Disposable mChunkAction;
    private boolean mRunning;
    private boolean mLoading;
    private int mGeneration;
    private String mNextContinuation;
    private String mSeekContinuation;
    private long mLoadedUntilMs = -1;
    private long mLastPositionMs = -1;
    private long mLastBufferedOffsetMs = -1;

    private FlowDanmakuData getData() {
        return FlowDanmakuData.instance(getContext());
    }

    @Override
    public void onNewVideo(Video item) {
        stop();
    }

    @Override
    public void onVideoLoaded(Video video) {
        if (video == null || video.videoId == null || video.isLive || !getData().isEnabled()) {
            stop();
            return;
        }

        if (mRunning && mInfo != null && video.videoId.equals(mInfo.videoId)) {
            return; // same video (e.g. quality change)
        }

        stop();
        String videoId = video.videoId;
        mInfoAction = RxHelper.fromCallable(() -> FlowWatchPageInfo.fetch(videoId))
                .subscribe(info -> {
                    if (getVideo() == null || !videoId.equals(getVideo().videoId) || info.chatReplayContinuation == null) {
                        return;
                    }
                    Log.d(TAG, "Chat replay available for " + videoId);
                    mInfo = info;
                    start();
                }, error -> Log.e(TAG, "Watch page error: " + error.getMessage()));
    }

    /** Settings or the player button changed. */
    public void updateState() {
        if (!getData().isEnabled()) {
            stop();
        } else if (!mRunning && getVideo() != null) {
            onVideoLoaded(getVideo());
        }
    }

    private void start() {
        mRunning = true;
        mGeneration++;
        mBuffer.clear();
        mLoadedUntilMs = -1;
        mLastPositionMs = -1;
        mLastBufferedOffsetMs = -1;
        mNextContinuation = null;
        mSeekContinuation = null;

        FlowDanmakuSink sink = FlowDanmakuSink.Registry.get();
        if (sink != null) {
            sink.clear();
            sink.applySettings(getData());
            sink.setSmoothing(false); // replay items already have exact timing
            if (getPlayer() != null) {
                sink.setPlaying(getPlayer().isPlaying());
                sink.setSpeed(getPlayer().getSpeed());
            }
        }

        mHandler.removeCallbacks(mTick);
        mHandler.post(mTick);
    }

    private void stop() {
        boolean wasRunning = mRunning;
        mRunning = false;
        mGeneration++;
        mHandler.removeCallbacks(mTick);
        RxHelper.disposeActions(mInfoAction, mChunkAction);
        mLoading = false;
        mBuffer.clear();
        mInfo = null;

        if (wasRunning) {
            FlowDanmakuSink sink = FlowDanmakuSink.Registry.get();
            if (sink != null) {
                sink.clear();
            }
        }
    }

    private void tick() {
        if (!mRunning || getPlayer() == null) {
            return;
        }
        if (!getData().isEnabled()) {
            stop();
            return;
        }

        long position = getPlayer().getPositionMs();
        FlowDanmakuSink sink = FlowDanmakuSink.Registry.get();

        if (mLastPositionMs >= 0 && (position < mLastPositionMs - SEEK_BACKWARD_MS || position > mLastPositionMs + SEEK_FORWARD_MS)) {
            // Seek: drop everything, reload around the new position
            mGeneration++;
            mLoading = false;
            RxHelper.disposeActions(mChunkAction);
            mBuffer.clear();
            mLoadedUntilMs = -1;
            mLastBufferedOffsetMs = -1;
            if (sink != null) {
                sink.clear();
            }
        } else if (sink != null) {
            // Emit everything up to the current position
            while (!mBuffer.isEmpty() && mBuffer.peekFirst().offsetMs <= position) {
                FlowChatReplay.Item item = mBuffer.pollFirst();
                if (mLastPositionMs < 0 || item.offsetMs > mLastPositionMs - 300) {
                    String text = FlowComments.toDisplayText(getData(), item.message, item.authorName, item.channelId);
                    if (text != null) {
                        sink.addComment(text, getData().getColor(item.authorType));
                    }
                }
            }
        }
        mLastPositionMs = position;

        if (!mLoading) {
            if (mLoadedUntilMs < 0 || position > mLoadedUntilMs + 3_000) {
                boolean isSeek = mSeekContinuation != null;
                load(isSeek ? mSeekContinuation : mInfo.chatReplayContinuation, position, isSeek);
            } else if (mLoadedUntilMs - position < PREFETCH_MS && mNextContinuation != null) {
                load(mNextContinuation, mLoadedUntilMs, false);
            }
        }

        mHandler.postDelayed(mTick, TICK_MS);
    }

    private void load(String continuation, long offsetMs, boolean isSeek) {
        if (continuation == null || mInfo == null) {
            return;
        }
        mLoading = true;
        int generation = mGeneration;
        String clientVersion = mInfo.clientVersion;
        mChunkAction = RxHelper.fromCallable(() -> FlowChatReplay.fetch(continuation, offsetMs, clientVersion))
                .subscribe(chunk -> {
                    if (generation != mGeneration) {
                        return;
                    }
                    mLoading = false;
                    onChunk(chunk);
                    // No chat at/after the seek position in this chunk: don't seek again and again
                    if (isSeek && mLoadedUntilMs < offsetMs) {
                        mLoadedUntilMs = offsetMs;
                    }
                }, error -> {
                    if (generation == mGeneration) {
                        mLoading = false;
                        mNextContinuation = null;
                    }
                    Log.e(TAG, "Chunk error: " + error.getMessage());
                });
    }

    private void onChunk(FlowChatReplay.Chunk chunk) {
        if (chunk.seekContinuation != null) {
            mSeekContinuation = chunk.seekContinuation;
        }
        mNextContinuation = chunk.nextContinuation;

        for (FlowChatReplay.Item item : chunk.items) {
            // Skip already passed and duplicated (overlapping chunks) items
            if (item.offsetMs > mLastBufferedOffsetMs && item.offsetMs >= mLastPositionMs) {
                mBuffer.addLast(item);
                mLastBufferedOffsetMs = item.offsetMs;
            }
        }

        if (chunk.lastOffsetMs >= 0) {
            mLoadedUntilMs = Math.max(mLoadedUntilMs, chunk.lastOffsetMs);
        } else if (mNextContinuation == null) {
            mLoadedUntilMs = Long.MAX_VALUE / 2; // end of the chat
        }
    }

    @Override
    public void onEngineReleased() {
        stop();
    }

    @Override
    public void onFinish() {
        stop();
    }
}
