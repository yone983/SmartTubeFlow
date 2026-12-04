package com.liskovsoft.smartyoutubetv2.common.flow;

import androidx.annotation.Nullable;

import java.lang.ref.WeakReference;

/**
 * SmartTube Flow: bridge between {@link FlowArchiveClockController} and the clock view near the seek bar.
 */
public interface FlowArchiveClockSink {
    interface Source {
        /** Wall clock time (epoch ms) of the current playback position, or -1 if unknown. */
        long getClockTimeMs();
    }

    /** null = hide the clock */
    void setSource(@Nullable Source source);
    void applySettings(FlowDanmakuData data);

    final class Registry {
        private static WeakReference<FlowArchiveClockSink> sSink = new WeakReference<>(null);

        private Registry() {
        }

        public static void register(FlowArchiveClockSink sink) {
            sSink = new WeakReference<>(sink);
        }

        public static void unregister(FlowArchiveClockSink sink) {
            if (sSink.get() == sink) {
                sSink = new WeakReference<>(null);
            }
        }

        @Nullable
        public static FlowArchiveClockSink get() {
            return sSink.get();
        }
    }
}
