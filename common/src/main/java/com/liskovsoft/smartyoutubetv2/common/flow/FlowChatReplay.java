package com.liskovsoft.smartyoutubetv2.common.flow;

import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.mylogger.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/**
 * SmartTube Flow: chat replay of archived streams (web API "get_live_chat_replay").<br/>
 * One request returns a chunk of messages (usually ~100) with their video offsets, plus
 * a continuation for the next chunk and a "seek" continuation to jump to any position.
 */
public class FlowChatReplay {
    private static final String TAG = FlowChatReplay.class.getSimpleName();
    private static final String URL_REPLAY = "https://www.youtube.com/youtubei/v1/live_chat/get_live_chat_replay?prettyPrint=false";
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static final String DEFAULT_CLIENT_VERSION = "2.20261203.03.00";

    public static class Item {
        public long offsetMs;
        public String message;
        public String authorName;
        public String channelId;
        public int authorType;
    }

    public static class Chunk {
        public final List<Item> items = new ArrayList<>();
        @Nullable public String nextContinuation;
        @Nullable public String seekContinuation;
        /** Offset of the last action in the chunk (also non-text ones), -1 if empty */
        public long lastOffsetMs = -1;
    }

    /** Blocking network call. Returns null on error. */
    @Nullable
    public static Chunk fetch(String continuation, long playerOffsetMs, @Nullable String clientVersion) {
        try {
            JSONObject body = new JSONObject();
            JSONObject client = new JSONObject();
            client.put("clientName", "WEB");
            client.put("clientVersion", clientVersion != null ? clientVersion : DEFAULT_CLIENT_VERSION);
            client.put("hl", "ja");
            body.put("context", new JSONObject().put("client", client));
            body.put("continuation", continuation);
            body.put("currentPlayerState", new JSONObject().put("playerOffsetMs", String.valueOf(Math.max(0, playerOffsetMs))));

            String response = post(body.toString());
            return response != null ? parse(response) : null;
        } catch (Exception e) {
            Log.e(TAG, "Replay fetch: " + e.getMessage());
            return null;
        }
    }

    static Chunk parse(String response) throws Exception {
        Chunk chunk = new Chunk();
        JSONObject continuation = new JSONObject(response)
                .optJSONObject("continuationContents");
        JSONObject liveChat = continuation != null ? continuation.optJSONObject("liveChatContinuation") : null;
        if (liveChat == null) {
            return chunk;
        }

        JSONArray continuations = liveChat.optJSONArray("continuations");
        if (continuations != null) {
            for (int i = 0; i < continuations.length(); i++) {
                JSONObject item = continuations.optJSONObject(i);
                if (item == null) continue;
                JSONObject next = item.optJSONObject("liveChatReplayContinuationData");
                if (next != null) chunk.nextContinuation = next.optString("continuation", null);
                JSONObject seek = item.optJSONObject("playerSeekContinuationData");
                if (seek != null) chunk.seekContinuation = seek.optString("continuation", null);
            }
        }

        JSONArray actions = liveChat.optJSONArray("actions");
        if (actions == null) {
            return chunk;
        }

        for (int i = 0; i < actions.length(); i++) {
            JSONObject replay = actions.optJSONObject(i) != null ? actions.optJSONObject(i).optJSONObject("replayChatItemAction") : null;
            if (replay == null) continue;
            long offset = Long.parseLong(replay.optString("videoOffsetTimeMsec", "0"));
            chunk.lastOffsetMs = Math.max(chunk.lastOffsetMs, offset);

            JSONArray inner = replay.optJSONArray("actions");
            if (inner == null) continue;
            for (int j = 0; j < inner.length(); j++) {
                JSONObject add = inner.optJSONObject(j) != null ? inner.optJSONObject(j).optJSONObject("addChatItemAction") : null;
                JSONObject entry = add != null ? add.optJSONObject("item") : null;
                if (entry == null) continue;
                JSONObject renderer = entry.optJSONObject("liveChatTextMessageRenderer");
                if (renderer == null) renderer = entry.optJSONObject("liveChatPaidMessageRenderer");
                if (renderer == null) continue;

                Item result = new Item();
                result.offsetMs = offset;
                result.message = runsToText(renderer.optJSONObject("message"));
                result.authorName = runsToText(renderer.optJSONObject("authorName"));
                result.channelId = renderer.optString("authorExternalChannelId", null);
                result.authorType = authorType(renderer.optJSONArray("authorBadges"));
                if (result.message != null && !result.message.isEmpty()) {
                    chunk.items.add(result);
                }
            }
        }

        return chunk;
    }

    private static String runsToText(@Nullable JSONObject text) {
        if (text == null) return null;
        if (text.has("simpleText")) return text.optString("simpleText");
        JSONArray runs = text.optJSONArray("runs");
        if (runs == null) return null;
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < runs.length(); i++) {
            JSONObject run = runs.optJSONObject(i);
            if (run == null) continue;
            if (run.has("text")) {
                builder.append(run.optString("text"));
            } else if (run.has("emoji")) {
                JSONObject emoji = run.optJSONObject("emoji");
                // Custom (channel) emoji are images: skip them. Standard emoji: use the character.
                if (emoji != null && !emoji.optBoolean("isCustomEmoji", false)) {
                    builder.append(emoji.optString("emojiId", ""));
                }
            }
        }
        return builder.toString();
    }

    private static int authorType(@Nullable JSONArray badges) {
        int result = FlowDanmakuData.AUTHOR_NORMAL;
        if (badges == null) return result;
        for (int i = 0; i < badges.length(); i++) {
            JSONObject badge = badges.optJSONObject(i);
            JSONObject renderer = badge != null ? badge.optJSONObject("liveChatAuthorBadgeRenderer") : null;
            if (renderer == null) continue;
            JSONObject icon = renderer.optJSONObject("icon");
            String iconType = icon != null ? icon.optString("iconType", "") : "";
            int type;
            if ("OWNER".equals(iconType)) type = FlowDanmakuData.AUTHOR_OWNER;
            else if ("MODERATOR".equals(iconType)) type = FlowDanmakuData.AUTHOR_MODERATOR;
            else if (renderer.has("customThumbnail")) type = FlowDanmakuData.AUTHOR_MEMBER;
            else type = FlowDanmakuData.AUTHOR_NORMAL;
            result = Math.max(result, type);
        }
        return result;
    }

    @Nullable
    private static String post(String body) throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(URL_REPLAY).openConnection();
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(15_000);
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("User-Agent", USER_AGENT);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Accept-Language", "ja,en;q=0.8");
            OutputStream output = connection.getOutputStream();
            output.write(body.getBytes("UTF-8"));
            output.close();

            if (connection.getResponseCode() != 200) {
                Log.e(TAG, "Replay: HTTP " + connection.getResponseCode());
                return null;
            }

            InputStream input = connection.getInputStream();
            ByteArrayOutputStream result = new ByteArrayOutputStream(256 * 1024);
            byte[] buffer = new byte[16 * 1024];
            int read;
            while ((read = input.read(buffer)) != -1) {
                result.write(buffer, 0, read);
            }
            input.close();
            return result.toString("UTF-8");
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
