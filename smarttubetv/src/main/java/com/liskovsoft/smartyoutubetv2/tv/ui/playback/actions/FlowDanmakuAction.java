package com.liskovsoft.smartyoutubetv2.tv.ui.playback.actions;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * SmartTube Flow: toggles the flowing comments (danmaku). Long press opens the settings.
 */
public class FlowDanmakuAction extends TwoStateAction {
    public FlowDanmakuAction(Context context) {
        super(context, R.id.action_flow_danmaku, R.drawable.action_flow_danmaku);

        String[] labels = new String[2];
        labels[INDEX_OFF] = context.getString(R.string.flow_danmaku);
        labels[INDEX_ON] = context.getString(R.string.flow_danmaku);
        setLabels(labels);
    }
}
