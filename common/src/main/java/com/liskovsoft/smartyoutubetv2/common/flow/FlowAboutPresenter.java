package com.liskovsoft.smartyoutubetv2.common.flow;

import android.content.Context;

import com.liskovsoft.sharedutils.helpers.AppInfoHelpers;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.base.BasePresenter;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

/**
 * SmartTube Flow: "About" for the unofficial fork. No upstream support links, no update check.
 */
public class FlowAboutPresenter extends BasePresenter<Void> {
    private static final String SOURCE_URL = "https://github.com/yone983/SmartTubeFlow";
    private static final String UPSTREAM_URL = "https://github.com/yuliskov/SmartTube";

    public FlowAboutPresenter(Context context) {
        super(context);
    }

    public static FlowAboutPresenter instance(Context context) {
        return new FlowAboutPresenter(context);
    }

    public void show() {
        String title = String.format("%s %s",
                getContext().getString(R.string.app_name),
                AppInfoHelpers.getAppVersionName(getContext()));

        AppDialogPresenter dialog = AppDialogPresenter.instance(getContext());

        OptionItem notice = UiOptionItem.from(getContext().getString(R.string.flow_about_unofficial), option -> {});
        dialog.appendStringsCategory(getContext().getString(R.string.flow_about_notice_title),
                java.util.Collections.singletonList(notice));

        dialog.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.flow_about_source) + ": " + SOURCE_URL,
                option -> Utils.openLink(getContext(), SOURCE_URL)));
        dialog.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.flow_about_upstream) + ": " + UPSTREAM_URL,
                option -> Utils.openLink(getContext(), UPSTREAM_URL)));

        dialog.showDialog(title);
    }
}
