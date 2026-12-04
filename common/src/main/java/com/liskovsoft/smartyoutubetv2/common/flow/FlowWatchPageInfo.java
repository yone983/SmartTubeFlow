package com.liskovsoft.smartyoutubetv2.common.flow;

import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.mylogger.Log;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Calendar;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SmartTube Flow: data that SmartTube's own (TV client) metadata doesn't have, read from the web watch page.<br/>
 * Currently: live broadcast start/end time, chat replay continuation.
 */
public class FlowWatchPageInfo {
    private static final String TAG = FlowWatchPageInfo.class.getSimpleName();
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static final Pattern BROADCAST_DETAILS = Pattern.compile("\"liveBroadcastDetails\":\\{([^}]*)\\}");
    private static final Pattern START = Pattern.compile("\"startTimestamp\":\"([^\"]+)\"");
    private static final Pattern END = Pattern.compile("\"endTimestamp\":\"([^\"]+)\"");
    private static final Pattern CHAT_CONTINUATION = Pattern.compile("\"liveChatRenderer\":\\{\"continuations\":\\[\\{\"reloadContinuationData\":\\{\"continuation\":\"([^\"]+)\"");
    private static final Pattern CLIENT_VERSION = Pattern.compile("\"INNERTUBE_CONTEXT_CLIENT_VERSION\":\"([^\"]+)\"");
    private static final Pattern TIMESTAMP = Pattern.compile("(\\d{4})-(\\d{2})-(\\d{2})T(\\d{2}):(\\d{2}):(\\d{2})(?:\\.\\d+)?(Z|[+-]\\d{2}:?\\d{2})?");

    public final String videoId;
    /** epoch ms, 0 if unknown */
    public final long startMs;
    /** epoch ms, 0 if unknown (e.g. still live) */
    public final long endMs;
    /** Chat replay continuation of an archive (null when there is no replay) */
    @Nullable
    public final String chatReplayContinuation;
    /** WEB client version, needed for the chat replay API */
    @Nullable
    public final String clientVersion;

    private static FlowWatchPageInfo sCached;

    private FlowWatchPageInfo(String videoId, long startMs, long endMs, String chatReplayContinuation, String clientVersion) {
        this.videoId = videoId;
        this.startMs = startMs;
        this.endMs = endMs;
        this.chatReplayContinuation = chatReplayContinuation;
        this.clientVersion = clientVersion;
    }

    /**
     * Blocking network call. Never returns null; fields are 0/null when unknown.<br/>
     * The last result is cached, so several controllers can ask for the same video.
     */
    public static synchronized FlowWatchPageInfo fetch(String videoId) {
        if (sCached != null && sCached.videoId.equals(videoId)) {
            return sCached;
        }
        String html = download("https://www.youtube.com/watch?v=" + videoId + "&hl=en&bpctr=9999999999&has_verified=1");
        FlowWatchPageInfo info = parse(videoId, html);
        if (html != null) {
            sCached = info;
        }
        return info;
    }

    static FlowWatchPageInfo parse(String videoId, @Nullable String html) {
        long start = 0;
        long end = 0;
        String continuation = null;
        String clientVersion = null;

        if (html != null) {
            Matcher chat = CHAT_CONTINUATION.matcher(html);
            // Live chat keys look like "0ofMy...", replays like "op2w..."
            if (chat.find() && !chat.group(1).startsWith("0ofMy")) {
                continuation = unescapeJson(chat.group(1));
            }
            Matcher version = CLIENT_VERSION.matcher(html);
            if (version.find()) {
                clientVersion = version.group(1);
            }

            Matcher details = BROADCAST_DETAILS.matcher(html);
            if (details.find()) {
                String json = details.group(1);
                Matcher startMatcher = START.matcher(json);
                if (startMatcher.find()) {
                    start = parseTimestamp(startMatcher.group(1));
                }
                Matcher endMatcher = END.matcher(json);
                if (endMatcher.find()) {
                    end = parseTimestamp(endMatcher.group(1));
                }
            }
        }

        return new FlowWatchPageInfo(videoId, start, end, continuation, clientVersion);
    }

    /** Decodes backslash-u escapes (e.g. "%3D" is sometimes written escaped) used inside the page's JSON. */
    private static String unescapeJson(String value) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' && i + 5 < value.length() && value.charAt(i + 1) == 'u') {
                result.append((char) Integer.parseInt(value.substring(i + 2, i + 6), 16));
                i += 5;
            } else {
                result.append(c);
            }
        }
        return result.toString();
    }

    /** "2024-11-29T13:02:03+00:00" → epoch ms (0 on error). Works on old Android (no 'X' pattern). */
    static long parseTimestamp(String timestamp) {
        Matcher m = TIMESTAMP.matcher(timestamp);
        if (!m.find()) {
            return 0;
        }
        Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        calendar.clear();
        calendar.set(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)) - 1, Integer.parseInt(m.group(3)),
                Integer.parseInt(m.group(4)), Integer.parseInt(m.group(5)), Integer.parseInt(m.group(6)));
        long result = calendar.getTimeInMillis();

        String zone = m.group(7);
        if (zone != null && !zone.equals("Z")) {
            String digits = zone.substring(1).replace(":", "");
            int hours = Integer.parseInt(digits.substring(0, 2));
            int minutes = Integer.parseInt(digits.substring(2, 4));
            long offsetMs = (hours * 60L + minutes) * 60_000L;
            result -= zone.charAt(0) == '+' ? offsetMs : -offsetMs;
        }
        return result;
    }

    @Nullable
    private static String download(String url) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(15_000);
            connection.setRequestProperty("User-Agent", USER_AGENT);
            connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
            connection.setRequestProperty("Cookie", "CONSENT=YES+cb; SOCS=CAI");

            if (connection.getResponseCode() != 200) {
                Log.e(TAG, "Watch page: HTTP " + connection.getResponseCode());
                return null;
            }

            InputStream input = connection.getInputStream();
            ByteArrayOutputStream output = new ByteArrayOutputStream(512 * 1024);
            byte[] buffer = new byte[16 * 1024];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            input.close();
            return output.toString("UTF-8");
        } catch (Exception e) {
            Log.e(TAG, "Watch page: " + e.getMessage());
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
