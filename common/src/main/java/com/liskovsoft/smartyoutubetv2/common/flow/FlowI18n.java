package com.liskovsoft.smartyoutubetv2.common.flow;

import android.content.Context;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * SmartTube Flow: Japanese for labels that upstream hard-codes in English (not in string resources).
 */
public final class FlowI18n {
    private static final Map<String, String> JA = new HashMap<>();

    static {
        JA.put("OK -> ", "決定 → ");
        JA.put("Play/Pause -> OK", "再生/一時停止 → 決定");
        JA.put("DPAD RIGHT/LEFT -> Volume Up/Down", "十字キー左右 → 音量の上げ下げ");
        JA.put("DPAD UP/DOWN -> Volume Up/Down", "十字キー上下 → 音量の上げ下げ");
        JA.put("DPAD UP/DOWN -> Speed Up/Down", "十字キー上下 → 速度の上げ下げ");
        JA.put("Numbers 3/1 -> Speed Up/Down", "数字キー 3/1 → 速度の上げ下げ");
        JA.put("Next/Previous -> Fast Forward/Rewind", "次へ/前へ → 早送り/巻き戻し");
        JA.put("Next/Previous -> Speed Up/Down", "次へ/前へ → 速度の上げ下げ");
        JA.put("Fast Forward/Rewind -> Next/Previous", "早送り/巻き戻し → 次へ/前へ");
        JA.put("Fast Forward/Rewind -> Speed Up/Down", "早送り/巻き戻し → 速度の上げ下げ");
        JA.put("Fast Forward/Rewind -> Speed Toggle", "早送り/巻き戻し → 速度の切り替え");
        JA.put("S -> Speed Toggle", "S キー → 速度の切り替え");
        JA.put("Page Up/Down -> Next/Previous", "Page Up/Down → 次へ/前へ");
        JA.put("Page Up/Down -> Like/Dislike", "Page Up/Down → 高評価/低評価");
        JA.put("Page Up/Down -> Speed Up/Down", "Page Up/Down → 速度の上げ下げ");
        JA.put("Page Up/Down -> Speed Down/Up", "Page Up/Down → 速度の下げ上げ");
        JA.put("Channel Up/Down -> Volume Up/Down", "チャンネル上下 → 音量の上げ下げ");
        JA.put("Channel Up/Down -> Next/Previous", "チャンネル上下 → 次へ/前へ");
        JA.put("Channel Up/Down -> Like/Dislike", "チャンネル上下 → 高評価/低評価");
        JA.put("Channel Up/Down -> Speed Up/Down", "チャンネル上下 → 速度の上げ下げ");
        JA.put("Channel Up/Down -> Speed Toggle", "チャンネル上下 → 速度の切り替え");
        JA.put("Channel Up/Down -> Search", "チャンネル上下 → 検索");
        JA.put("Unlock more subtitles", "字幕の言語を増やす");
    }

    private FlowI18n() {
    }

    public static String tr(Context context, String english) {
        Locale locale = context != null ? context.getResources().getConfiguration().locale : Locale.getDefault();
        if (locale != null && "ja".equals(locale.getLanguage())) {
            String ja = JA.get(english);
            if (ja != null) {
                return ja;
            }
        }
        return english;
    }
}
