package com.liskovsoft.smartyoutubetv2.common.flow;

import androidx.annotation.Nullable;

import java.lang.ref.WeakReference;

/**
 * SmartTube Flow: bridge between {@link FlowDanmakuController} (common module) and the overlay view (tv module).
 * The view registers itself when attached to the window.
 */
public interface FlowDanmakuSink {
    /** Queue a comment. Called on the main thread. */
    void addComment(String text, int color);
    /** Remove all comments (new video, chat closed etc.). */
    void clear();
    /** Player state. Comments freeze while not playing. */
    void setPlaying(boolean playing);
    /** Playback speed multiplier (1.0 = normal). */
    void setSpeed(float speed);
    /**
     * true: live chat arrives in batches, spread them over time.<br/>
     * false: comments already have exact timing (chat replay), show them at once.
     */
    void setSmoothing(boolean smoothing);
    /** Re-read appearance settings (font size, opacity...). */
    void applySettings(FlowDanmakuData data);

    final class Registry {
        private static WeakReference<FlowDanmakuSink> sSink = new WeakReference<>(null);

        private Registry() {
        }

        public static void register(FlowDanmakuSink sink) {
            sSink = new WeakReference<>(sink);
        }

        public static void unregister(FlowDanmakuSink sink) {
            if (sSink.get() == sink) {
                sSink = new WeakReference<>(null);
            }
        }

        @Nullable
        public static FlowDanmakuSink get() {
            return sSink.get();
        }
    }
}
