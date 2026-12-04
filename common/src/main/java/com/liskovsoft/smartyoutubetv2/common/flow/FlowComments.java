package com.liskovsoft.smartyoutubetv2.common.flow;

import androidx.annotation.Nullable;

import java.util.List;

/**
 * SmartTube Flow: NG filtering and truncation shared by live chat and chat replay.
 */
final class FlowComments {
    private FlowComments() {
    }

    /** @return text to show, or null if the comment must be hidden */
    @Nullable
    static String toDisplayText(FlowDanmakuData data, @Nullable String message, @Nullable String authorName, @Nullable String channelId) {
        if (message == null || message.trim().isEmpty()) {
            return null;
        }

        List<String> ngUsers = data.getNgUsers();
        if (!ngUsers.isEmpty()) {
            String name = lower(authorName);
            String id = lower(channelId);
            for (String user : ngUsers) {
                if (user.equals(name) || user.equals(id) || ("@" + user).equals(name) || user.equals("@" + name)) {
                    return null;
                }
            }
        }

        List<String> ngWords = data.getNgWords();
        if (!ngWords.isEmpty()) {
            String lowerMessage = lower(message);
            for (String word : ngWords) {
                if (lowerMessage.contains(word)) {
                    return null;
                }
            }
        }

        return truncate(message.trim(), data.getMaxLength());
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
}
