package com.liskovsoft.smartyoutubetv2.common.flow;

import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.BasePlayerController;

import io.reactivex.disposables.Disposable;

/**
 * SmartTube Flow: shows the original stream time of an archived live stream near the seek bar.<br/>
 * time = base + position, base = stream start
 * (or end - duration when the beginning of the archive is cut, e.g. streams longer than 12h).
 */
public class FlowArchiveClockController extends BasePlayerController implements FlowArchiveClockSink.Source {
    private static final String TAG = FlowArchiveClockController.class.getSimpleName();
    private static final long CUT_THRESHOLD_MS = 60_000;
    private Disposable mFetchAction;
    private FlowWatchPageInfo mInfo;
    private String mLoadingVideoId;

    @Override
    public void onNewVideo(Video item) {
        reset();
    }

    @Override
    public void onVideoLoaded(Video video) {
        if (video == null || video.videoId == null) {
            return;
        }

        FlowDanmakuData data = FlowDanmakuData.instance(getContext());
        FlowArchiveClockSink sink = FlowArchiveClockSink.Registry.get();
        if (sink != null) {
            sink.applySettings(data);
        }

        if (!data.isArchiveClockEnabled() || video.isLive) {
            publish(null);
            return;
        }

        if (mInfo != null && video.videoId.equals(mInfo.videoId)) {
            publish(mInfo.startMs > 0 ? this : null);
            return;
        }

        if (video.videoId.equals(mLoadingVideoId) && RxHelper.isAnyActionRunning(mFetchAction)) {
            return;
        }

        RxHelper.disposeActions(mFetchAction);
        mLoadingVideoId = video.videoId;
        String videoId = video.videoId;
        mFetchAction = RxHelper.fromCallable(() -> FlowWatchPageInfo.fetch(videoId))
                .subscribe(
                        info -> {
                            if (getVideo() == null || !videoId.equals(getVideo().videoId)) {
                                return;
                            }
                            mInfo = info;
                            Log.d(TAG, "Stream start " + info.startMs + ", end " + info.endMs);
                            publish(info.startMs > 0 ? this : null);
                        },
                        error -> Log.e(TAG, "Fetch error: " + error.getMessage())
                );
    }

    /** Called when settings changed. */
    public void updateState() {
        Video video = getVideo();
        if (video != null) {
            onVideoLoaded(video);
        }
    }

    @Override
    public long getClockTimeMs() {
        if (mInfo == null || mInfo.startMs <= 0 || getPlayer() == null || getVideo() == null || getVideo().isLive) {
            return -1;
        }

        long durationMs = getPlayer().getDurationMs();
        if (durationMs <= 0 || durationMs > 7L * 24 * 3600 * 1000) { // unknown or live (infinite)
            return -1;
        }

        long base = mInfo.startMs;
        if (mInfo.endMs > 0 && (mInfo.endMs - mInfo.startMs) - durationMs > CUT_THRESHOLD_MS) {
            base = mInfo.endMs - durationMs;
        }

        return base + getPlayer().getPositionMs();
    }

    private void publish(FlowArchiveClockSink.Source source) {
        FlowArchiveClockSink sink = FlowArchiveClockSink.Registry.get();
        if (sink != null) {
            sink.setSource(source);
        }
    }

    private void reset() {
        RxHelper.disposeActions(mFetchAction);
        mLoadingVideoId = null;
        mInfo = null;
        publish(null);
    }

    @Override
    public void onFinish() {
        reset();
    }
}
