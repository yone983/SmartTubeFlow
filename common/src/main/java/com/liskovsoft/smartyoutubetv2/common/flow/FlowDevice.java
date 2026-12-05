package com.liskovsoft.smartyoutubetv2.common.flow;

import android.os.Build;

/**
 * SmartTube Flow: device detection for Meta Quest (Horizon OS) specific tweaks.
 */
public final class FlowDevice {
    /** Intent extra set by "SmartTube Flow Theater" when it hosts us in its VR panel */
    public static final String EXTRA_THEATER = "flow_theater";
    private static Boolean sIsQuest;
    private static boolean sIsTheater;

    private FlowDevice() {
    }

    /** Meta Quest headset (pointer/hand input, every task is its own window). */
    public static boolean isQuest() {
        if (sIsQuest == null) {
            String manufacturer = Build.MANUFACTURER != null ? Build.MANUFACTURER.toLowerCase() : "";
            String model = Build.MODEL != null ? Build.MODEL.toLowerCase() : "";
            sIsQuest = manufacturer.contains("oculus") || (manufacturer.contains("meta") && model.contains("quest"))
                    || model.startsWith("quest") || "1".equals(getSystemProperty("debug.flow.quest")); // the latter: emulator tests

        }
        return sIsQuest;
    }

    /** Running inside SmartTube Flow Theater (no system BACK available). */
    public static boolean isTheater() {
        return sIsTheater;
    }

    public static void onIntent(android.content.Intent intent) {
        if (intent != null && intent.getBooleanExtra(EXTRA_THEATER, false)) {
            sIsTheater = true;
        }
    }

    private static String getSystemProperty(String key) {
        try {
            Class<?> properties = Class.forName("android.os.SystemProperties");
            return (String) properties.getMethod("get", String.class).invoke(null, key);
        } catch (Exception e) {
            return null;
        }
    }
}
