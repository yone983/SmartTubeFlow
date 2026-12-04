package com.liskovsoft.smartyoutubetv2.common.flow;

import android.content.Context;
import android.text.TextUtils;

import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.base.BasePresenter;
import com.liskovsoft.smartyoutubetv2.common.utils.SimpleEditDialog;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

import java.util.ArrayList;
import java.util.List;

/**
 * SmartTube Flow: settings dialog (flowing comments + stream time).
 */
public class FlowSettingsPresenter extends BasePresenter<Void> {
    private static final int[] PALETTE = {
            0xFFFFFFFF, 0xFFFFD600, 0xFFFFA000, 0xFFFF5252, 0xFFFF80AB, 0xFFC564FF,
            0xFF9FFFFF, 0xFF40C4FF, 0xFF69F0AE, 0xFFB2FF59, 0xFFBDBDBD
    };
    private final FlowDanmakuData mData;

    private interface IntSetter {
        void set(int value);
    }

    public FlowSettingsPresenter(Context context) {
        super(context);
        mData = FlowDanmakuData.instance(context);
    }

    public static FlowSettingsPresenter instance(Context context) {
        return new FlowSettingsPresenter(context);
    }

    public void show() {
        show(null);
    }

    public void show(Runnable onFinish) {
        AppDialogPresenter dialog = AppDialogPresenter.instance(getContext());

        dialog.appendSingleSwitch(UiOptionItem.from(getContext().getString(R.string.flow_danmaku_enable),
                option -> { mData.setEnabled(option.isSelected()); applyChanges(); }, mData.isEnabled()));

        appendIntCategory(dialog, R.string.flow_opacity, "%d%%",
                range(10, 100, 10), mData.getOpacityPercent(), mData::setOpacityPercent);
        appendIntCategory(dialog, R.string.flow_font_size, "%d%%",
                range(40, 150, 10), mData.getFontSizePercent(), mData::setFontSizePercent);
        appendIntCategory(dialog, R.string.flow_lane_count, "%d",
                range(6, 24, 1), mData.getLaneCount(), mData::setLaneCount);
        appendIntCategory(dialog, R.string.flow_speed, "%d",
                range(6, 40, 1), mData.getSpeed(), mData::setSpeed);
        appendIntCategory(dialog, R.string.flow_max_count, "%d",
                new int[] {10, 20, 30, 40, 50, 60, 80, 100, 150, 200}, mData.getMaxCount(), mData::setMaxCount);
        appendIntCategory(dialog, R.string.flow_max_length, "%d",
                new int[] {10, 20, 30, 40, 50, 60, 80, 100, 150, 200}, mData.getMaxLength(), mData::setMaxLength);
        appendIntCategory(dialog, R.string.flow_range_top, "%d%%",
                range(0, 50, 5), mData.getRangeTopPercent(), mData::setRangeTopPercent);
        appendIntCategory(dialog, R.string.flow_range_bottom, "%d%%",
                range(50, 100, 5), mData.getRangeBottomPercent(), mData::setRangeBottomPercent);

        List<OptionItem> misc = new ArrayList<>();
        misc.add(UiOptionItem.from(getContext().getString(R.string.flow_bold),
                option -> { mData.setBold(option.isSelected()); applyChanges(); }, mData.isBold()));
        dialog.appendCheckedCategory(getContext().getString(R.string.flow_bold), misc);

        appendColorsCategory(dialog);
        appendNgCategory(dialog);

        appendArchiveClockCategory(dialog);

        dialog.showDialog(getContext().getString(R.string.flow_settings), onFinish);
    }

    private void appendIntCategory(AppDialogPresenter dialog, int titleResId, String format, int[] values, int current, IntSetter setter) {
        List<OptionItem> options = new ArrayList<>();
        boolean found = false;
        for (int value : values) {
            found |= value == current;
        }
        for (int value : values) {
            options.add(UiOptionItem.from(String.format(format, value),
                    option -> { setter.set(value); applyChanges(); }, value == current));
        }
        if (!found) {
            options.add(0, UiOptionItem.from(String.format(format, current), option -> {}, true));
        }
        dialog.appendRadioCategory(getContext().getString(titleResId) + ": " + String.format(format, current), options);
    }

    private void appendColorsCategory(AppDialogPresenter dialog) {
        List<OptionItem> options = new ArrayList<>();
        int[][] authorTypes = {
                {R.string.flow_color_owner, FlowDanmakuData.AUTHOR_OWNER},
                {R.string.flow_color_moderator, FlowDanmakuData.AUTHOR_MODERATOR},
                {R.string.flow_color_member, FlowDanmakuData.AUTHOR_MEMBER},
                {R.string.flow_color_normal, FlowDanmakuData.AUTHOR_NORMAL},
        };

        for (int[] pair : authorTypes) {
            int authorType = pair[1];
            String title = getContext().getString(pair[0]);
            options.add(UiOptionItem.from(TextUtils.concat(colorMark(mData.getColor(authorType)), " ", title),
                    option -> showColorPicker(title, authorType)));
        }

        dialog.appendStringsCategory(getContext().getString(R.string.flow_colors), options);
    }

    private void showColorPicker(String title, int authorType) {
        AppDialogPresenter dialog = AppDialogPresenter.instance(getContext());
        List<OptionItem> options = new ArrayList<>();
        int current = mData.getColor(authorType);
        for (int color : PALETTE) {
            options.add(UiOptionItem.from(TextUtils.concat(colorMark(color), String.format(" #%06X", color & 0xFFFFFF)),
                    option -> { mData.setColor(authorType, color); applyChanges(); }, color == current));
        }
        dialog.appendRadioCategory(title, options);
        dialog.showDialog(title);
    }

    private void appendNgCategory(AppDialogPresenter dialog) {
        List<OptionItem> options = new ArrayList<>();

        options.add(UiOptionItem.from(getContext().getString(R.string.flow_ng_words) + ": " + preview(mData.getNgWordsRaw()),
                option -> SimpleEditDialog.show(getContext(), getContext().getString(R.string.flow_ng_words),
                        getContext().getString(R.string.flow_ng_words_hint), mData.getNgWordsRaw(),
                        newValue -> { mData.setNgWordsRaw(newValue); return true; })));

        options.add(UiOptionItem.from(getContext().getString(R.string.flow_ng_users) + ": " + preview(mData.getNgUsersRaw()),
                option -> SimpleEditDialog.show(getContext(), getContext().getString(R.string.flow_ng_users),
                        getContext().getString(R.string.flow_ng_users_hint), mData.getNgUsersRaw(),
                        newValue -> { mData.setNgUsersRaw(newValue); return true; })));

        dialog.appendStringsCategory(getContext().getString(R.string.flow_ng_words) + " / " + getContext().getString(R.string.flow_ng_users), options);
    }

    private void appendArchiveClockCategory(AppDialogPresenter dialog) {
        List<OptionItem> options = new ArrayList<>();

        options.add(UiOptionItem.from(getContext().getString(R.string.flow_archive_clock_enable),
                option -> { mData.setArchiveClockEnabled(option.isSelected()); applyChanges(); }, mData.isArchiveClockEnabled()));

        dialog.appendCheckedCategory(getContext().getString(R.string.flow_archive_clock), options);

        appendClockFormatCategory(dialog);

        appendIntCategory(dialog, R.string.flow_archive_clock_hue, "%d",
                range(0, 360, 15), mData.getArchiveClockHue(), mData::setArchiveClockHue);
        appendIntCategory(dialog, R.string.flow_archive_clock_saturation, "%d",
                range(0, 100, 10), mData.getArchiveClockSaturation(), mData::setArchiveClockSaturation);
    }

    private static final String[] CLOCK_PRESETS = {
            "yyyy/MM/dd(E) HH:mm:ss",
            "yyyy/M/d(E) H:mm:ss",
            "yyyy年M月d日(E) HH:mm:ss",
            "M月d日(E) HH:mm:ss",
            "yy/MM/dd HH:mm",
            "M/d HH:mm",
            "HH:mm:ss",
    };

    private void appendClockFormatCategory(AppDialogPresenter dialog) {
        String current = mData.getArchiveClockFormat();
        List<OptionItem> options = new ArrayList<>();

        options.add(UiOptionItem.from(getContext().getString(R.string.flow_archive_clock_format_auto) + "  " + sample("M/d(E) HH:mm:ss"),
                option -> { mData.setArchiveClockFormat(""); applyChanges(); }, current.isEmpty()));

        boolean isPreset = current.isEmpty();
        for (String pattern : CLOCK_PRESETS) {
            isPreset |= pattern.equals(current);
            options.add(UiOptionItem.from(sample(pattern) + "   [" + pattern + "]",
                    option -> { mData.setArchiveClockFormat(pattern); applyChanges(); }, pattern.equals(current)));
        }

        String customTitle = getContext().getString(R.string.flow_archive_clock_format_custom) + (isPreset ? "" : "  " + sample(current) + "   [" + current + "]");
        options.add(UiOptionItem.from(customTitle, option -> SimpleEditDialog.show(getContext(),
                getContext().getString(R.string.flow_archive_clock_format),
                getContext().getString(R.string.flow_archive_clock_format_hint),
                current.isEmpty() ? CLOCK_PRESETS[0] : current,
                newValue -> {
                    if (sample(newValue) == null) {
                        com.liskovsoft.sharedutils.helpers.MessageHelpers.showMessage(getContext(), R.string.flow_archive_clock_format_invalid);
                        return false;
                    }
                    mData.setArchiveClockFormat(newValue.trim());
                    applyChanges();
                    return true;
                }), !isPreset));

        String title = getContext().getString(R.string.flow_archive_clock_format) + ": "
                + (current.isEmpty() ? getContext().getString(R.string.flow_archive_clock_format_auto) : current);
        dialog.appendRadioCategory(title, options);
    }

    /** Current time formatted with the pattern, or null if the pattern is invalid. */
    private static String sample(String pattern) {
        if (pattern == null || pattern.trim().isEmpty()) {
            return null;
        }
        try {
            return new java.text.SimpleDateFormat(pattern.trim(), java.util.Locale.getDefault()).format(new java.util.Date());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String preview(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return "-";
        }
        String oneLine = raw.replace('\n', ',');
        return oneLine.length() > 30 ? oneLine.substring(0, 30) + "…" : oneLine;
    }

    private static CharSequence colorMark(int color) {
        return Utils.color("●", color);
    }

    private static int[] range(int from, int to, int step) {
        int[] result = new int[(to - from) / step + 1];
        for (int i = 0; i < result.length; i++) {
            result[i] = from + i * step;
        }
        return result;
    }

    /** Apply to the running player, if any. */
    private void applyChanges() {
        FlowArchiveClockController clockController = PlaybackPresenter.instance(getContext()).getController(FlowArchiveClockController.class);
        if (clockController != null) {
            clockController.updateState();
        }

        FlowChatReplayController replayController = PlaybackPresenter.instance(getContext()).getController(FlowChatReplayController.class);
        if (replayController != null) {
            replayController.updateState();
        }

        FlowDanmakuController controller = PlaybackPresenter.instance(getContext()).getController(FlowDanmakuController.class);
        if (controller != null) {
            controller.updateState();
        } else {
            FlowDanmakuSink sink = FlowDanmakuSink.Registry.get();
            if (sink != null) {
                sink.applySettings(mData);
            }
        }
    }
}
