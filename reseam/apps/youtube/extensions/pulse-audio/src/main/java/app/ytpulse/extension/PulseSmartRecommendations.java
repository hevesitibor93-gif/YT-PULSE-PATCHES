package app.ytpulse.extension;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import app.reseam.runtime.Export;
import app.ytpulse.settings.PulseSettings;

import java.lang.reflect.Method;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import java.util.Collections;
import java.util.Comparator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Local-only watch tracker and home-feed repetition filter.
 *
 * Watched entries are stored in private SharedPreferences. No network calls are made.
 */
@Export
public final class PulseSmartRecommendations {
    private static final String PREFS_NAME = "yt_pulse_smart_recommendations";
    private static final String ENTRY_PREFIX = "v_";
    private static final long REST_PERIOD_MS = 70L * 60L * 60L * 1000L;
    private static final long ENTRY_MAX_AGE_MS = 30L * 24L * 60L * 60L * 1000L;
    // Progress callbacks are normally about once per second, but can be delayed by
    // scheduling, buffering, or background playback. Position deltas keep pause time out.
    private static final long MAX_TICK_GAP_MS = 30_000L;
    private static final long SEEK_TOLERANCE_MS = 1_200L;
    private static final int MAX_ENTRIES = 500;

    private static final Pattern VIDEO_ID_PATTERN =
            Pattern.compile("/vi(?:_webp)?/([A-Za-z0-9_-]{11})/");
    private static final Pattern VALID_ID_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{11}$");
    // YouTube channel browse IDs are embedded in many video-card protobuf payloads.
    // If no reliable channel ID is present, the card is left untouched.
    private static final Pattern CHANNEL_ID_PATTERN =
            Pattern.compile("UC[A-Za-z0-9_-]{22}");
    private static final int MAX_CARDS_PER_CHANNEL_PER_FEED = 2;
    private static final long FEED_SESSION_MS = 5L * 60L * 1000L;
    private static final Set<String> FEED_SEEN_VIDEO_IDS =
            Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
    private static final Map<String, Integer> FEED_CHANNEL_COUNTS =
            new ConcurrentHashMap<>();
    private static long feedSessionStartedMs;
    // Keep diagnostic output bounded: only the first 40 matching Home cards per app session.
    private static int diagnosticLoggedCards;

    private static String activeVideoId = "";
    private static long activeVideoDuration;
    private static long lastPositionMs = -1L;
    private static long lastTickElapsedMs;
    private static long accumulatedPlaybackMs;
    private static boolean savedForCurrentVideo;
    private static final Map<String, Method> METHOD_CACHE = new ConcurrentHashMap<>();

    private PulseSmartRecommendations() {}

    private static volatile boolean filterInstalled;

    /**
     * Registers the filter in the 20.05-20.21 legacy Litho bridge.
     * The filter is added directly to its live path trie; no existing filter array is modified.
     */
    /** Called after the main Activity has completed onCreate. */
    @Export
    public static synchronized void onMainActivityCreated() {
        android.util.Log.i("YTPULSE", "MainActivity onCreate hook reached");
        installFilter();
    }

    @Export
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static synchronized void installFilter() {
        if (filterInstalled) return;
        try {
            Class<?> lithoPatch = Class.forName(
                    "app.morphe.extension.shared.patches.components.LegacyLithoFilterPatch");
            Class<?> filterBase = Class.forName(
                    "app.morphe.extension.shared.patches.components.Filter");
            Class<?> trieClass = Class.forName(
                    "app.morphe.extension.shared.utils.StringTrieSearch");
            Class<?> contentTypeClass = Class.forName(
                    "app.morphe.extension.shared.patches.components.Filter$FilterContentType");

            Field pathTreeField = lithoPatch.getDeclaredField("pathSearchTree");
            pathTreeField.setAccessible(true);
            Object pathTree = pathTreeField.get(null);

            Field callbacksField = filterBase.getDeclaredField("pathCallbacks");
            callbacksField.setAccessible(true);
            Object filter = new PulseSmartRecommendationsFilter();
            List<?> callbacks = (List<?>) callbacksField.get(filter);

            Object pathType = Enum.valueOf((Class<? extends Enum>) contentTypeClass, "PATH");
            Method register = lithoPatch.getDeclaredMethod(
                    "filterUsingCallbacks", trieClass, filterBase, List.class, contentTypeClass);
            register.setAccessible(true);
            register.invoke(null, pathTree, filter, callbacks, pathType);

            filterInstalled = true;
            android.util.Log.i("YTPULSE", "Smart Recommendations Litho filter installed");
        } catch (Throwable error) {
            android.util.Log.w("YTPULSE",
                    "Smart Recommendations filter unavailable; feed left unchanged", error);
        }
    }

    /** Called from YouTube's existing video-time update path. */
    @Export
    public static synchronized void onVideoTime(long positionMs) {
        try {
            if (!isEnabled() || isShortsActive()) {
                resetTracker();
                return;
            }

            String videoId = invokeVideoString("getVideoId");
            long durationMs = invokeVideoLong("getVideoLength");
            boolean playing = invokeVideoBoolean("isPlayerPlaying");
            boolean live = invokeVideoBoolean("getLiveStreamState");

            if (videoId == null || !VALID_ID_PATTERN.matcher(videoId).matches() || live) {
                resetTracker();
                return;
            }

            long now = SystemClock.elapsedRealtime();
            if (!videoId.equals(activeVideoId)) {
                activeVideoId = videoId;
                activeVideoDuration = Math.max(0L, durationMs);
                lastPositionMs = positionMs;
                lastTickElapsedMs = now;
                accumulatedPlaybackMs = 0L;
                savedForCurrentVideo = false;
                return;
            }

            if (durationMs > 0L) activeVideoDuration = durationMs;

            if (!playing) {
                lastPositionMs = positionMs;
                lastTickElapsedMs = now;
                return;
            }

            if (lastTickElapsedMs > 0L && lastPositionMs >= 0L) {
                long elapsed = now - lastTickElapsedMs;
                long positionDelta = positionMs - lastPositionMs;

                // Count only time backed by real forward media progress. This avoids
                // treating a forward seek as watched time, while tolerating delayed callbacks.
                if (elapsed > 0L && elapsed <= MAX_TICK_GAP_MS && positionDelta > 0L) {
                    double speed = invokeVideoDouble("getPlaybackSpeed");
                    if (!(speed > 0.0 && speed <= 4.0)) speed = 1.0;

                    long expectedMediaProgress = Math.round(elapsed * speed);
                    boolean plausibleProgress =
                            positionDelta <= expectedMediaProgress + SEEK_TOLERANCE_MS;

                    if (plausibleProgress) {
                        long mediaWallTime = Math.round(positionDelta / speed);
                        long increment = Math.min(elapsed, mediaWallTime);
                        if (increment > 0L) {
                            accumulatedPlaybackMs += increment;
                        }
                    }
                }
            }

            lastPositionMs = positionMs;
            lastTickElapsedMs = now;

            if (!savedForCurrentVideo && accumulatedPlaybackMs >= requiredWatchTime(activeVideoDuration)) {
                savedForCurrentVideo = saveWatched(
                        activeVideoId, accumulatedPlaybackMs, activeVideoDuration
                );
            }
        } catch (Throwable ignored) {
            // Fail open: a tracking failure must never interfere with playback.
        }
    }

    /** Used by the dedicated Litho filter for full-width home-feed video cards only. */
    @Export
    public static boolean shouldHide(String path, byte[] buffer) {
        try {
            if (path == null || buffer == null
                    || !path.contains("video_lockup_with_attachment.")) {
                return false;
            }

            // Collect the exact gate and metadata results before deciding whether to filter.
            boolean enabled = isEnabled();
            String browseId = invokeRootString("getBrowseId");
            boolean homeNavigation = isHomeNavigationSelected();
            boolean playerActive = invokeRootBoolean("isPlayerActive");
            boolean searchActive = invokeRootBoolean("isSearchBarActive");
            boolean shortsActive = invokeRootBoolean("isShortsActive");
            String raw = new String(buffer, StandardCharsets.ISO_8859_1);

            Matcher matcher = VIDEO_ID_PATTERN.matcher(raw);
            String videoId = null;
            boolean watchedRecently = false;
            while (matcher.find()) {
                videoId = matcher.group(1);
                if (isInRestPeriod(videoId)) {
                    watchedRecently = true;
                    break;
                }
            }

            Matcher channelMatcher = CHANNEL_ID_PATTERN.matcher(raw);
            String channelId = channelMatcher.find() ? channelMatcher.group() : "NONE";
            boolean mixPlaylist = raw.contains("?list=RD") || raw.contains("&list=RD");
            boolean homeContext = "FEwhat_to_watch".equals(browseId)
                    && homeNavigation && !playerActive && !searchActive && !shortsActive;

            // Log only a small sample. The raw protobuf is deliberately never logged.
            synchronized (PulseSmartRecommendations.class) {
                if (diagnosticLoggedCards < 40) {
                    diagnosticLoggedCards++;
                    android.util.Log.i("YTPULSE_REC",
                            "card#" + diagnosticLoggedCards
                                    + " enabled=" + enabled
                                    + " browse=" + browseId
                                    + " homeNav=" + homeNavigation
                                    + " player=" + playerActive
                                    + " search=" + searchActive
                                    + " shorts=" + shortsActive
                                    + " videoId=" + (videoId == null ? "NONE" : videoId)
                                    + " channelId=" + channelId
                                    + " watched70h=" + watchedRecently
                                    + " mix=" + mixPlaylist
                                    + " path=" + path);
                }
            }

            if (!enabled || !homeContext || mixPlaylist) return false;
            if (watchedRecently) return true;

            // Diversify the visible Home feed by limiting how many distinct videos
            // from one identifiable channel appear in the same feed session.
            // This does not invent recommendations or alter YouTube's ranking; it
            // lets additional server-provided cards (including other artists) surface.
            if (videoId != null && !"NONE".equals(channelId)) {
                synchronized (PulseSmartRecommendations.class) {
                    long now = SystemClock.elapsedRealtime();
                    if (feedSessionStartedMs == 0L
                            || now - feedSessionStartedMs > FEED_SESSION_MS) {
                        FEED_SEEN_VIDEO_IDS.clear();
                        FEED_CHANNEL_COUNTS.clear();
                        feedSessionStartedMs = now;
                    }

                    // Litho may evaluate the same card repeatedly. Count each
                    // video only once so rerenders cannot gradually hide it.
                    if (FEED_SEEN_VIDEO_IDS.add(videoId)) {
                        int count = FEED_CHANNEL_COUNTS.getOrDefault(channelId, 0);
                        if (count >= MAX_CARDS_PER_CHANNEL_PER_FEED) {
                            android.util.Log.i("YTPULSE_REC",
                                    "hide-diversity videoId=" + videoId + " channelId=" + channelId);
                            return true;
                        }
                        FEED_CHANNEL_COUNTS.put(channelId, count + 1);
                    }
                }
            }
        } catch (Throwable error) {
            android.util.Log.w("YTPULSE_REC", "diagnostic/filter error; card left visible", error);
            // Unknown page, malformed protobuf, or unavailable preferences: do not hide.
        }
        return false;
    }

    private static long requiredWatchTime(long durationMs) {
        if (durationMs <= 0L) return 45_000L;
        if (durationMs <= 60_000L) return Math.round(durationMs * 0.80d);
        return Math.min(60_000L, Math.max(15_000L, Math.round(durationMs * 0.30d)));
    }

    private static boolean isEnabled() {
        try {
            return PulseSettings.smartRecommendationsEnabled.getValue();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isShortsActive() {
        return invokeRootBoolean("isShortsActive");
    }

    private static boolean isHomeNavigationSelected() {
        Object selected = invokeStatic(
                "app.morphe.extension.youtube.shared.NavigationBar$NavigationButton",
                "getSelectedNavigationButton"
        );
        return selected != null && "HOME".equals(selected.toString());
    }

    private static void resetTracker() {
        activeVideoId = "";
        activeVideoDuration = 0L;
        lastPositionMs = -1L;
        lastTickElapsedMs = 0L;
        accumulatedPlaybackMs = 0L;
        savedForCurrentVideo = false;
    }

    private static String invokeVideoString(String name) {
        Object value = invokeStatic("app.morphe.extension.youtube.shared.VideoInformation", name);
        return value instanceof String ? (String) value : null;
    }

    private static long invokeVideoLong(String name) {
        Object value = invokeStatic("app.morphe.extension.youtube.shared.VideoInformation", name);
        return value instanceof Number ? ((Number) value).longValue() : 0L;
    }

    private static double invokeVideoDouble(String name) {
        Object value = invokeStatic("app.morphe.extension.youtube.shared.VideoInformation", name);
        return value instanceof Number ? ((Number) value).doubleValue() : 1.0d;
    }

    private static boolean invokeVideoBoolean(String name) {
        Object value = invokeStatic("app.morphe.extension.youtube.shared.VideoInformation", name);
        return Boolean.TRUE.equals(value);
    }

    private static String invokeRootString(String name) {
        Object value = invokeStatic("app.morphe.extension.youtube.shared.RootView", name);
        return value instanceof String ? (String) value : "";
    }

    private static boolean invokeRootBoolean(String name) {
        Object value = invokeStatic("app.morphe.extension.youtube.shared.RootView", name);
        return Boolean.TRUE.equals(value);
    }

    private static Object invokeStatic(String className, String methodName) {
        try {
            String key = className + "#" + methodName;
            Method method = METHOD_CACHE.get(key);
            if (method == null) {
                Method resolved = Class.forName(className).getMethod(methodName);
                Method existing = METHOD_CACHE.putIfAbsent(key, resolved);
                method = existing == null ? resolved : existing;
            }
            return method.invoke(null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Context appContext() {
        Object value = invokeStatic("app.morphe.extension.youtube.shared.RootView", "getContext");
        if (!(value instanceof Context)) return null;
        Context context = ((Context) value).getApplicationContext();
        return context != null ? context : (Context) value;
    }

    private static SharedPreferences preferences() {
        Context context = appContext();
        return context == null ? null : context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static boolean isInRestPeriod(String videoId) {
        SharedPreferences prefs = preferences();
        if (prefs == null) return false;

        String value = prefs.getString(ENTRY_PREFIX + videoId, null);
        if (value == null) return false;

        String[] parts = value.split("\\|", -1);
        if (parts.length != 3) {
            prefs.edit().remove(ENTRY_PREFIX + videoId).apply();
            return false;
        }

        try {
            long watchedAt = Long.parseLong(parts[0]);
            long age = System.currentTimeMillis() - watchedAt;
            if (age < 0L || age >= ENTRY_MAX_AGE_MS) {
                prefs.edit().remove(ENTRY_PREFIX + videoId).apply();
                return false;
            }
            return age < REST_PERIOD_MS;
        } catch (NumberFormatException ignored) {
            prefs.edit().remove(ENTRY_PREFIX + videoId).apply();
            return false;
        }
    }

    private static boolean saveWatched(String videoId, long watchedMs, long durationMs) {
        SharedPreferences prefs = preferences();
        if (prefs == null) return false;

        long now = System.currentTimeMillis();
        String value = now + "|" + watchedMs + "|" + Math.max(0L, durationMs);
        prefs.edit().putString(ENTRY_PREFIX + videoId, value).apply();
        pruneEntries(prefs, now);
        return true;
    }

    private static void pruneEntries(SharedPreferences prefs, long now) {
        Map<String, ?> all = prefs.getAll();
        ArrayList<Map.Entry<String, Long>> entries = new ArrayList<>();
        SharedPreferences.Editor editor = prefs.edit();

        for (Map.Entry<String, ?> item : all.entrySet()) {
            if (!item.getKey().startsWith(ENTRY_PREFIX)) continue;
            if (!(item.getValue() instanceof String)) {
                editor.remove(item.getKey());
                continue;
            }

            String[] parts = ((String) item.getValue()).split("\\|", -1);
            try {
                long watchedAt = Long.parseLong(parts[0]);
                if (parts.length != 3 || watchedAt <= 0L || now - watchedAt >= ENTRY_MAX_AGE_MS) {
                    editor.remove(item.getKey());
                } else {
                    entries.add(new java.util.AbstractMap.SimpleImmutableEntry<>(item.getKey(), watchedAt));
                }
            } catch (Exception ignored) {
                editor.remove(item.getKey());
            }
        }

        if (entries.size() > MAX_ENTRIES) {
            Collections.sort(entries, Comparator.comparingLong(Map.Entry::getValue));
            int removeCount = entries.size() - MAX_ENTRIES;
            for (int i = 0; i < removeCount; i++) editor.remove(entries.get(i).getKey());
        }
        editor.apply();
    }
}
