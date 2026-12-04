package com.liskovsoft.smartyoutubetv2.common.flow;

import android.os.SystemClock;

import com.liskovsoft.mediaserviceinterfaces.LiveChatService;
import com.liskovsoft.mediaserviceinterfaces.data.ChatItem;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.BasePlayerController;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerUI;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;

import java.util.List;

import io.reactivex.disposables.Disposable;

/**
 * SmartTube Flow: flowing comments (danmaku) over the player.<br/>
 * Independent from {@link com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.ChatController}
 * (the side chat panel): it opens its own chat subscription.
 */
public class FlowDanmakuController extends BasePlayerController {
    private static final String TAG = FlowDanmakuController.class.getSimpleName();
    /** The first chat response contains old messages. Skip them (like the web player does). */
    private static final long SKIP_BACKLOG_MS = 700;
    private LiveChatService mChatService;
    private Disposable mChatAction;
    private String mLiveChatKey;
    private long mFirstItemTimeMs;

    @Override
    public void onInit() {
        mChatService = YouTubeServiceManager.instance().getLiveChatService();
    }

    private FlowDanmakuData getData() {
        return FlowDanmakuData.instance(getContext());
    }

    @Override
    public void onNewVideo(Video item) {
        close();
        mLiveChatKey = null;
    }

    @Override
    public void onMetadata(MediaItemMetadata metadata) {
        mLiveChatKey = metadata != null ? metadata.getLiveChatKey() : null;
        updateState();
    }

    /** Open or close the chat subscription depending on the settings. */
    public void updateState() {
        FlowDanmakuSink sink = FlowDanmakuSink.Registry.get();
        if (sink != null) {
            sink.applySettings(getData());
        }

        if (getData().isEnabled() && mLiveChatKey != null) {
            open();
        } else {
            close();
        }

        if (getPlayer() != null) {
            getPlayer().setButtonState(R.id.action_flow_danmaku, getData().isEnabled() ? PlayerUI.BUTTON_ON : PlayerUI.BUTTON_OFF);
        }
    }

    @Override
    public void onButtonClicked(int buttonId, int buttonState) {
        if (buttonId != R.id.action_flow_danmaku) {
            return;
        }

        boolean enabled = buttonState != PlayerUI.BUTTON_ON;
        getData().setEnabled(enabled);
        updateState();

        String message = getContext().getString(enabled ? R.string.flow_danmaku_on : R.string.flow_danmaku_off);
        if (enabled && mLiveChatKey == null) {
            message += "\n" + getContext().getString(R.string.flow_danmaku_no_chat);
        }
        MessageHelpers.showMessage(getContext(), message);
    }

    @Override
    public void onButtonLongClicked(int buttonId, int buttonState) {
        if (buttonId == R.id.action_flow_danmaku) {
            FlowSettingsPresenter.instance(getContext()).show();
        }
    }

    public boolean isLiveChatAvailable() {
        return mLiveChatKey != null;
    }

    private void open() {
        if (RxHelper.isAnyActionRunning(mChatAction) || mChatService == null) {
            return;
        }

        FlowDanmakuSink sink = FlowDanmakuSink.Registry.get();
        if (sink != null) {
            sink.clear();
            syncPlayerState(sink);
        }

        mFirstItemTimeMs = 0;
        mChatAction = mChatService.openLiveChatObserve(mLiveChatKey)
                .subscribe(
                        this::onChatItem,
                        error -> Log.e(TAG, "Danmaku chat error: " + error.getMessage()),
                        () -> Log.d(TAG, "Danmaku chat closed")
                );
    }

    private void close() {
        RxHelper.disposeActions(mChatAction);
        mChatAction = null;

        FlowDanmakuSink sink = FlowDanmakuSink.Registry.get();
        if (sink != null) {
            sink.clear();
        }
    }

    private void onChatItem(ChatItem chatItem) {
        long now = SystemClock.uptimeMillis();
        if (mFirstItemTimeMs == 0) {
            mFirstItemTimeMs = now;
        }
        if (now - mFirstItemTimeMs < SKIP_BACKLOG_MS) {
            return;
        }

        FlowDanmakuSink sink = FlowDanmakuSink.Registry.get();
        if (sink == null || chatItem == null) {
            return;
        }

        String message = chatItem.getMessage();
        if (message == null || message.trim().isEmpty() || isBanned(chatItem)) {
            return;
        }

        FlowDanmakuData data = getData();
        sink.addComment(truncate(message.trim(), data.getMaxLength()), data.getColor(chatItem.getAuthorType()));
    }

    private boolean isBanned(ChatItem chatItem) {
        FlowDanmakuData data = getData();

        List<String> ngUsers = data.getNgUsers();
        if (!ngUsers.isEmpty()) {
            String name = lower(chatItem.getAuthorName());
            String channelId = lower(chatItem.getAuthorChannelId());
            for (String user : ngUsers) {
                if (user.equals(name) || user.equals(channelId) || ("@" + user).equals(name) || user.equals("@" + name)) {
                    return true;
                }
            }
        }

        List<String> ngWords = data.getNgWords();
        if (!ngWords.isEmpty()) {
            String message = lower(chatItem.getMessage());
            for (String word : ngWords) {
                if (message.contains(word)) {
                    return true;
                }
            }
        }

        return false;
    }

    private static String lower(String value) {
        return value != null ? value.toLowerCase() : "";
    }

    private static String truncate(String text, int maxLength) {
        if (maxLength <= 0 || text.codePointCount(0, text.length()) <= maxLength) {
            return text;
        }
        int end = text.offsetByCodePoints(0, maxLength);
        return text.substring(0, end) + "…";
    }

    private void syncPlayerState(FlowDanmakuSink sink) {
        if (getPlayer() != null) {
            sink.setPlaying(getPlayer().isPlaying());
            sink.setSpeed(getPlayer().getSpeed());
        }
    }

    // ---- Player state ----

    @Override
    public void onPlay() {
        FlowDanmakuSink sink = FlowDanmakuSink.Registry.get();
        if (sink != null) {
            sink.setPlaying(true);
        }
    }

    @Override
    public void onPause() {
        FlowDanmakuSink sink = FlowDanmakuSink.Registry.get();
        if (sink != null) {
            sink.setPlaying(false);
        }
    }

    @Override
    public void onPlayEnd() {
        onPause();
    }

    @Override
    public void onSpeedChanged(float speed) {
        FlowDanmakuSink sink = FlowDanmakuSink.Registry.get();
        if (sink != null) {
            sink.setSpeed(speed);
        }
    }

    /** Periodic sync, in case some play/pause event was missed. */
    @Override
    public void onTickle() {
        if (mChatAction == null) {
            return;
        }
        FlowDanmakuSink sink = FlowDanmakuSink.Registry.get();
        if (sink != null) {
            syncPlayerState(sink);
        }
    }

    @Override
    public void onEngineReleased() {
        close();
    }

    @Override
    public void onFinish() {
        close();
    }
}
