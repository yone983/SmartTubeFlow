package com.liskovsoft.smartyoutubetv2.common.flow;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * SmartTube Flow: settings of the flowing comments (danmaku).<br/>
 * Defaults follow the "Flow Youtube Chat" userscript.
 */
public class FlowDanmakuData {
    private static final String PREFS_NAME = "flow_danmaku_prefs";

    public static final int AUTHOR_NORMAL = 0;
    public static final int AUTHOR_MEMBER = 1;
    public static final int AUTHOR_MODERATOR = 2;
    public static final int AUTHOR_OWNER = 3;

    public static final int DEFAULT_COLOR_NORMAL = 0xFFFFFFFF;
    public static final int DEFAULT_COLOR_MEMBER = 0xFF9FFFFF;
    public static final int DEFAULT_COLOR_MODERATOR = 0xFFC564FF;
    public static final int DEFAULT_COLOR_OWNER = 0xFFFFD600;

    @SuppressLint("StaticFieldLeak")
    private static FlowDanmakuData sInstance;
    private final SharedPreferences mPrefs;

    private FlowDanmakuData(Context context) {
        mPrefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static FlowDanmakuData instance(Context context) {
        if (sInstance == null) {
            sInstance = new FlowDanmakuData(context);
        }
        return sInstance;
    }

    // ---- Generic accessors ----

    private boolean getBool(String key, boolean def) { return mPrefs.getBoolean(key, def); }
    private void putBool(String key, boolean value) { mPrefs.edit().putBoolean(key, value).apply(); }
    private int getInt(String key, int def) { return mPrefs.getInt(key, def); }
    private void putInt(String key, int value) { mPrefs.edit().putInt(key, value).apply(); }
    private String getString(String key) { return mPrefs.getString(key, ""); }
    private void putString(String key, String value) { mPrefs.edit().putString(key, value).apply(); }

    // ---- Settings ----

    public boolean isEnabled() { return getBool("enabled", true); }
    public void setEnabled(boolean enabled) { putBool("enabled", enabled); }

    /** 0..100 % */
    public int getOpacityPercent() { return getInt("opacity", 80); }
    public void setOpacityPercent(int value) { putInt("opacity", value); }

    /** Font size, % of the lane height (lane = display range / lane count). */
    public int getFontSizePercent() { return getInt("font_size", 80); }
    public void setFontSizePercent(int value) { putInt("font_size", value); }

    /** Number of lanes (rows). */
    public int getLaneCount() { return getInt("lane_count", 12); }
    public void setLaneCount(int value) { putInt("lane_count", value); }

    public boolean isBold() { return getBool("bold", true); }
    public void setBold(boolean bold) { putBool("bold", bold); }

    /** Same scale as Flow Youtube Chat: 18 = one comment crosses the screen in ~5.3s. */
    public int getSpeed() { return getInt("speed", 18); }
    public void setSpeed(int value) { putInt("speed", value); }

    public int getMaxCount() { return getInt("max_count", 40); }
    public void setMaxCount(int value) { putInt("max_count", value); }

    public int getMaxLength() { return getInt("max_length", 100); }
    public void setMaxLength(int value) { putInt("max_length", value); }

    /** Display range: top edge, % of the screen height. */
    public int getRangeTopPercent() { return getInt("range_top", 0); }
    public void setRangeTopPercent(int value) { putInt("range_top", value); }

    /** Display range: bottom edge, % of the screen height. */
    public int getRangeBottomPercent() { return getInt("range_bottom", 100); }
    public void setRangeBottomPercent(int value) { putInt("range_bottom", value); }

    public int getColor(int authorType) {
        switch (authorType) {
            case AUTHOR_OWNER: return getInt("color_owner", DEFAULT_COLOR_OWNER);
            case AUTHOR_MODERATOR: return getInt("color_moderator", DEFAULT_COLOR_MODERATOR);
            case AUTHOR_MEMBER: return getInt("color_member", DEFAULT_COLOR_MEMBER);
            default: return getInt("color_normal", DEFAULT_COLOR_NORMAL);
        }
    }

    public void setColor(int authorType, int color) {
        switch (authorType) {
            case AUTHOR_OWNER: putInt("color_owner", color); break;
            case AUTHOR_MODERATOR: putInt("color_moderator", color); break;
            case AUTHOR_MEMBER: putInt("color_member", color); break;
            default: putInt("color_normal", color); break;
        }
    }

    /** NG words, comma or line separated. A comment containing any of them is hidden (case-insensitive). */
    public List<String> getNgWords() { return splitLines(getString("ng_words")); }
    public String getNgWordsRaw() { return getString("ng_words"); }
    public void setNgWordsRaw(String value) { putString("ng_words", value); }

    /** NG users (author name or channel id), comma or line separated. Exact match, case-insensitive. */
    public List<String> getNgUsers() { return splitLines(getString("ng_users")); }
    public String getNgUsersRaw() { return getString("ng_users"); }
    public void setNgUsersRaw(String value) { putString("ng_users", value); }

    public void addNgUser(String user) {
        if (user == null || user.trim().isEmpty()) {
            return;
        }
        String raw = getNgUsersRaw();
        setNgUsersRaw(raw.isEmpty() ? user.trim() : raw + "\n" + user.trim());
    }

    // ---- Stream time (archives) ----

    public boolean isArchiveClockEnabled() { return getBool("archive_clock", true); }
    public void setArchiveClockEnabled(boolean enabled) { putBool("archive_clock", enabled); }

    /** 0..360 */
    public int getArchiveClockHue() { return getInt("archive_clock_hue", 0); }
    public void setArchiveClockHue(int value) { putInt("archive_clock_hue", value); }

    /** 0..100, 0 = white */
    public int getArchiveClockSaturation() { return getInt("archive_clock_saturation", 0); }
    public void setArchiveClockSaturation(int value) { putInt("archive_clock_saturation", value); }

    /**
     * java.text.SimpleDateFormat pattern, e.g. "yyyy/MM/dd(E) HH:mm:ss".<br/>
     * Empty = automatic: "M/d(E) HH:mm:ss", with "yyyy/" in front when the year is not the current one.
     */
    public String getArchiveClockFormat() { return getString("archive_clock_format"); }
    public void setArchiveClockFormat(String pattern) { putString("archive_clock_format", pattern != null ? pattern : ""); }

    private static List<String> splitLines(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return Collections.emptyList();
        }
        List<String> result = new ArrayList<>();
        for (String line : raw.split("[,\\r\\n、，]")) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty()) {
                result.add(trimmed.toLowerCase());
            }
        }
        return result;
    }
}
