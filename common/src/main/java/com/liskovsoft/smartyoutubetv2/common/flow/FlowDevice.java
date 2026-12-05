package com.liskovsoft.smartyoutubetv2.common.flow;

import android.os.Build;

/**
 * SmartTube Flow: device detection for Meta Quest (Horizon OS) specific tweaks.
 */
public final class FlowDevice {
    private static Boolean sIsQuest;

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

    private static String getSystemProperty(String key) {
        try {
            Class<?> properties = Class.forName("android.os.SystemProperties");
            return (String) properties.getMethod("get", String.class).invoke(null, key);
        } catch (Exception e) {
            return null;
        }
    }
}
