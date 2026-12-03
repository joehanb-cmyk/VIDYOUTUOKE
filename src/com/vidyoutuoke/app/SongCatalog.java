package com.vidyoutuoke.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Iterator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class SongCatalog {

    private static final Object LOCK = new Object();

    private static final String PREFS = "vidyoutuoke_settings";

    private static final String CATALOG = "song_catalog";
    private static final String CACHE = "search_cache";
    private static final String SEARCH_HISTORY = "search_history";
    private static final String PLAY_HISTORY = "play_history";
    private static final String SESSION_HISTORY = "session_play_history";
    private static final String DAILY_PLAY_HISTORY = "daily_play_history";
    private static final String DAILY_PLAY_DATE = "daily_play_date";

    private static final long CACHE_TTL = 24L * 60L * 60L * 1000L;

    private static final int MAX_SONGS = 500;
    private static final int MAX_CACHE = 100;
    private static final int MAX_HISTORY = 100;

    private SongCatalog() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String normalize(String value) {
        if (value == null) return "";
        return value.trim().toLowerCase().replaceAll("\\s+", " ");
    }

    private static JSONArray readArray(
            SharedPreferences p, String key) {

        try {
            return new JSONArray(p.getString(key, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private static JSONObject readObject(
            SharedPreferences p, String key) {

        try {
            return new JSONObject(p.getString(key, "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private static JSONObject findSong(JSONArray songs, String id) {
        for (int i = 0; i < songs.length(); i++) {
            JSONObject song = songs.optJSONObject(i);

            if (song != null && id.equals(song.optString("id"))) {
                return song;
            }
        }

        return null;
    }

    private static JSONObject cleanSong(JSONObject source) {
        if (source == null) return null;

        String id = source.optString("id", "");

        if (!id.matches("[A-Za-z0-9_-]{11}")) {
            return null;
        }

        JSONObject song = new JSONObject();

        try {
            song.put("id", id);
            song.put("title", source.optString("title", ""));
            song.put("channel", source.optString("channel", ""));
            song.put("description", source.optString("description", ""));
            song.put("thumbnail", source.optString("thumbnail", ""));
        } catch (Exception ignored) {
            return null;
        }

        return song;
    }

    public static void rememberSong(Context context, JSONObject source) {
        if (context == null) return;

        JSONObject song = cleanSong(source);
        if (song == null) return;

        synchronized (LOCK) {
            SharedPreferences p = prefs(context);
            JSONArray old = readArray(p, CATALOG);

            String id = song.optString("id");
            JSONObject existing = findSong(old, id);

            long now = System.currentTimeMillis();

            try {
                if (existing != null) {
                    if (song.optString("title").isEmpty()) {
                        song.put("title", existing.optString("title"));
                    }

                    if (song.optString("channel").isEmpty()) {
                        song.put("channel", existing.optString("channel"));
                    }

                    if (song.optString("description").isEmpty()) {
                        song.put("description", existing.optString("description"));
                    }

                    if (song.optString("thumbnail").isEmpty()) {
                        song.put("thumbnail", existing.optString("thumbnail"));
                    }

                    song.put("addedAt", existing.optLong("addedAt", now));
                    song.put("queuedAt", existing.optLong("queuedAt", 0));
                    song.put("playedAt", existing.optLong("playedAt", 0));
                    song.put("queueCount", existing.optInt("queueCount", 0));
                    song.put("playCount", existing.optInt("playCount", 0));
                } else {
                    song.put("addedAt", now);
                    song.put("queuedAt", 0);
                    song.put("playedAt", 0);
                    song.put("queueCount", 0);
                    song.put("playCount", 0);
                }

                song.put("updatedAt", now);

                JSONArray updated = new JSONArray();

                for (int i = 0; i < old.length(); i++) {
                    JSONObject item = old.optJSONObject(i);

                    if (item != null && !id.equals(item.optString("id"))) {
                        updated.put(item);
                    }
                }

                updated.put(song);

                while (updated.length() > MAX_SONGS) {
                    updated = removeFirst(updated);
                }

                p.edit().putString(CATALOG, updated.toString()).apply();

            } catch (Exception ignored) {
            }
        }
    }

    private static JSONArray removeFirst(JSONArray source) {
        JSONArray result = new JSONArray();

        for (int i = 1; i < source.length(); i++) {
            result.put(source.opt(i));
        }

        return result;
    }

    public static void rememberSearch(Context context, String query) {
        if (context == null) return;

        String normalized = normalize(query);
        if (normalized.isEmpty()) return;

        synchronized (LOCK) {
            SharedPreferences p = prefs(context);
            JSONArray old = readArray(p, SEARCH_HISTORY);
            JSONArray updated = new JSONArray();

            try {
                JSONObject entry = new JSONObject();
                entry.put("query", query.trim());
                entry.put("timestamp", System.currentTimeMillis());
                updated.put(entry);

                for (int i = 0; i < old.length(); i++) {
                    JSONObject item = old.optJSONObject(i);

                    if (item == null) continue;

                    if (!normalized.equals(
                            normalize(item.optString("query")))) {
                        updated.put(item);
                    }
                }

                while (updated.length() > MAX_HISTORY) {
                    updated = removeFirst(updated);
                }

                p.edit().putString(
                    SEARCH_HISTORY, updated.toString()
                ).apply();

            } catch (Exception ignored) {
            }
        }
    }

    public static void cacheResults(
            Context context, String query, JSONArray songs) {

        if (context == null || songs == null) return;

        String key = normalize(query);
        if (key.isEmpty()) return;

        synchronized (LOCK) {
            SharedPreferences p = prefs(context);
            JSONArray ids = new JSONArray();

            for (int i = 0; i < songs.length(); i++) {
                JSONObject song = cleanSong(songs.optJSONObject(i));

                if (song == null) continue;

                rememberSong(context, song);
                ids.put(song.optString("id"));
            }

            JSONObject cache = readObject(p, CACHE);

            try {
                JSONObject entry = new JSONObject();
                entry.put("query", query.trim());
                entry.put("timestamp", System.currentTimeMillis());
                entry.put("ids", ids);

                cache.put(key, entry);

                JSONArray cacheKeys = new JSONArray();
                Iterator<String> keys = cache.keys();

                while (keys.hasNext()) {
                    cacheKeys.put(keys.next());
                }

                int removeCount = cache.length() - MAX_CACHE;

                for (int i = 0; i < removeCount; i++) {
                    cache.remove(cacheKeys.optString(i));
                }

                p.edit().putString(CACHE, cache.toString()).apply();

            } catch (Exception ignored) {
            }
        }
    }

    public static JSONArray getCachedResults(
            Context context, String query) {

        if (context == null) return null;

        String key = normalize(query);
        if (key.isEmpty()) return null;

        synchronized (LOCK) {
            SharedPreferences p = prefs(context);
            JSONObject cache = readObject(p, CACHE);
            JSONObject entry = cache.optJSONObject(key);

            if (entry == null) return null;

            long timestamp = entry.optLong("timestamp", 0);
            long age = System.currentTimeMillis() - timestamp;

            if (timestamp <= 0 || age < 0 || age > CACHE_TTL) {
                return null;
            }

            JSONArray ids = entry.optJSONArray("ids");
            JSONArray catalog = readArray(p, CATALOG);
            JSONArray results = new JSONArray();

            if (ids == null) return results;

            for (int i = 0; i < ids.length(); i++) {
                JSONObject song = findSong(catalog, ids.optString(i));

                if (song != null) {
                    results.put(song);
                }
            }

            return results;
        }
    }

    // Merge saved catalog songs before fresh YouTube search items.
    public static JSONArray mergeCatalogItems(
            Context context, String query,
            JSONArray youtubeItems, int limit) {

        JSONArray merged = new JSONArray();
        java.util.HashSet<String> seen =
            new java.util.HashSet<>();

        JSONArray local = searchCatalog(context, query, limit);
        JSONArray localItems = toYouTubeItems(local);

        for (int i = 0; i < localItems.length(); i++) {
            JSONObject item = localItems.optJSONObject(i);
            JSONObject id = item == null ? null : item.optJSONObject("id");
            String videoId = id == null ? "" : id.optString("videoId");

            if (videoId.matches("[A-Za-z0-9_-]{11}") &&
                seen.add(videoId)) {
                merged.put(item);
            }
        }

        if (youtubeItems != null) {
            for (int i = 0; i < youtubeItems.length(); i++) {
                JSONObject item = youtubeItems.optJSONObject(i);
                JSONObject id = item == null ? null : item.optJSONObject("id");
                String videoId = id == null ? "" : id.optString("videoId");

                if (videoId.matches("[A-Za-z0-9_-]{11}") &&
                    seen.add(videoId)) {
                    merged.put(item);
                }
            }
        }

        return merged;
    }

    // Same merge behavior for Remote's simplified song objects.
    public static JSONArray mergeCatalogSongs(
            Context context, String query,
            JSONArray incoming, int limit) {

        JSONArray merged = new JSONArray();
        java.util.HashSet<String> seen =
            new java.util.HashSet<>();

        JSONArray local = searchCatalog(context, query, limit);

        for (int i = 0; i < local.length(); i++) {
            JSONObject song = local.optJSONObject(i);
            if (song == null) continue;

            String id = song.optString("id");
            if (id.matches("[A-Za-z0-9_-]{11}") && seen.add(id)) {
                merged.put(song);
            }
        }

        if (incoming != null) {
            for (int i = 0; i < incoming.length(); i++) {
                JSONObject song = incoming.optJSONObject(i);
                if (song == null) continue;

                String id = song.optString("id");
                if (id.matches("[A-Za-z0-9_-]{11}") && seen.add(id)) {
                    merged.put(song);
                }
            }
        }

        return merged;
    }


    public static JSONObject getSearchSuggestions(
            Context context, String query, int limit) {

        JSONObject response = new JSONObject();
        JSONArray songs = searchCatalog(context, query, limit);
        JSONArray queries = new JSONArray();

        String normalized = normalize(query);

        if (context != null && !normalized.isEmpty()) {
            String[] terms = normalized.split(" ");

            synchronized (LOCK) {
                JSONArray history =
                    readArray(prefs(context), SEARCH_HISTORY);

                for (int i = 0;
                     i < history.length() && queries.length() < 5;
                     i++) {

                    JSONObject entry = history.optJSONObject(i);
                    if (entry == null) continue;

                    String original = entry.optString("query", "");
                    String candidate = normalize(original);

                    boolean matches = true;

                    for (String term : terms) {
                        if (!candidate.contains(term)) {
                            matches = false;
                            break;
                        }
                    }

                    if (matches && !original.trim().isEmpty()) {
                        queries.put(original);
                    }
                }
            }
        }

        try {
            response.put("query", query == null ? "" : query.trim());
            response.put("songs", songs);
            response.put("queries", queries);
        } catch (Exception ignored) {
        }

        return response;
    }

    public static JSONArray searchCatalog(
            Context context, String query, int limit) {

        JSONArray results = new JSONArray();

        if (context == null) return results;

        String normalized = normalize(query);
        if (normalized.isEmpty()) return results;

        String[] terms = normalized.split(" ");

        synchronized (LOCK) {
            JSONArray catalog = readArray(prefs(context), CATALOG);

            for (int i = catalog.length() - 1;
                 i >= 0 && results.length() < limit; i--) {

                JSONObject song = catalog.optJSONObject(i);
                if (song == null) continue;

                String searchable = normalize(
                    song.optString("title") + " " +
                    song.optString("channel")
                );

                boolean matches = true;

                for (String term : terms) {
                    if (!searchable.contains(term)) {
                        matches = false;
                        break;
                    }
                }

                if (matches) {
                    results.put(song);
                }
            }
        }

        return results;
    }

    private static void updateEvent(
            Context context, JSONObject source, String event) {

        if (context == null) return;

        JSONObject song = cleanSong(source);
        if (song == null) return;

        rememberSong(context, song);

        synchronized (LOCK) {
            SharedPreferences p = prefs(context);
            JSONArray old = readArray(p, CATALOG);
            JSONArray updated = new JSONArray();

            String id = song.optString("id");
            long now = System.currentTimeMillis();

            for (int i = 0; i < old.length(); i++) {
                JSONObject item = old.optJSONObject(i);

                if (item == null) continue;

                if (id.equals(item.optString("id"))) {
                    try {
                        if ("queued".equals(event)) {
                            item.put("queuedAt", now);
                            item.put("queueCount",
                                item.optInt("queueCount", 0) + 1);
                        } else if ("played".equals(event)) {
                            item.put("playedAt", now);
                            item.put("playCount",
                                item.optInt("playCount", 0) + 1);
                        }
                    } catch (Exception ignored) {
                    }
                }

                updated.put(item);
            }

            p.edit().putString(CATALOG, updated.toString()).apply();
        }
    }

    public static void markQueued(Context context, JSONObject song) {
        updateEvent(context, song, "queued");
    }

    public static void startSession(Context context) {
        if (context == null) return;
        synchronized (LOCK) {
            prefs(context).edit().putString(SESSION_HISTORY, "[]").apply();
        }
    }

    public static void clearSessionHistory(Context context) {
        if (context == null) return;
        synchronized (LOCK) {
            prefs(context).edit().putString(SESSION_HISTORY, "[]").apply();
        }
    }

    public static JSONArray getSessionHistory(Context context) {
        if (context == null) return new JSONArray();
        synchronized (LOCK) {
            return readArray(prefs(context), SESSION_HISTORY);
        }
    }

    private static void markSessionPlayed(Context context, JSONObject song) {
        JSONObject clean = cleanSong(song);
        if (context == null || clean == null) return;

        synchronized (LOCK) {
            SharedPreferences p = prefs(context);
            JSONArray history = readArray(p, SESSION_HISTORY);
            String id = clean.optString("id");
            if (findSong(history, id) != null) return;

            try {
                clean.put("timestamp", System.currentTimeMillis());
                history.put(clean);
                while (history.length() > MAX_HISTORY) {
                    history = removeFirst(history);
                }
                p.edit().putString(SESSION_HISTORY, history.toString()).apply();
            } catch (Exception ignored) {
            }
        }
    }

    public static void markPlayed(Context context, JSONObject song) {
        if (context == null) return;

        JSONObject clean = cleanSong(song);
        if (clean == null) return;

        updateEvent(context, clean, "played");
        markSessionPlayed(context, clean);
        recordDailyPlayed(context, clean);

        synchronized (LOCK) {
            SharedPreferences p = prefs(context);
            JSONArray old = readArray(p, PLAY_HISTORY);
            JSONArray updated = new JSONArray();

            try {
                JSONObject entry = new JSONObject(clean.toString());
                entry.put("timestamp", System.currentTimeMillis());
                updated.put(entry);

                for (int i = 0; i < old.length(); i++) {
                    JSONObject item = old.optJSONObject(i);
                    if (item != null) updated.put(item);
                }

                while (updated.length() > MAX_HISTORY) {
                    updated = removeFirst(updated);
                }

                p.edit().putString(
                    PLAY_HISTORY, updated.toString()
                ).apply();

            } catch (Exception ignored) {
            }
        }
    }

    private static String todayKey() {
        return new SimpleDateFormat(
            "yyyy-MM-dd", Locale.getDefault()
        ).format(new Date());
    }

    private static void recordDailyPlayed(
            Context context, JSONObject song) {

        if (context == null || song == null) return;

        String id = song.optString("id", "");
        if (!id.matches("[A-Za-z0-9_-]{11}")) return;

        synchronized (LOCK) {
            SharedPreferences p = prefs(context);
            String today = todayKey();
            String savedDate = p.getString(DAILY_PLAY_DATE, "");

            JSONArray history = savedDate.equals(today)
                ? readArray(p, DAILY_PLAY_HISTORY)
                : new JSONArray();

            boolean alreadyRecorded = false;
            for (int i = 0; i < history.length(); i++) {
                if (id.equals(history.optString(i, ""))) {
                    alreadyRecorded = true;
                    break;
                }
            }

            if (!alreadyRecorded) {
                history.put(id);
            }

            p.edit()
                .putString(DAILY_PLAY_DATE, today)
                .putString(DAILY_PLAY_HISTORY, history.toString())
                .apply();
        }
    }

    public static JSONArray getRandomSuggestions(
            Context context, int limit) {

        JSONArray results = new JSONArray();
        if (context == null || limit <= 0) return results;

        synchronized (LOCK) {
            SharedPreferences p = prefs(context);
            String today = todayKey();

            String savedDate = p.getString(DAILY_PLAY_DATE, "");
            JSONArray daily = savedDate.equals(today)
                ? readArray(p, DAILY_PLAY_HISTORY)
                : new JSONArray();

            Set<String> playedIds = new HashSet<>();

            for (int i = 0; i < daily.length(); i++) {
                String id = daily.optString(i, "");
                if (!id.isEmpty()) playedIds.add(id);
            }

            if (!savedDate.equals(today)) {
                p.edit()
                    .putString(DAILY_PLAY_DATE, today)
                    .putString(DAILY_PLAY_HISTORY, "[]")
                    .apply();
            }

            JSONArray catalog = readArray(p, CATALOG);
            ArrayList<JSONObject> candidates = new ArrayList<>();

            for (int i = 0; i < catalog.length(); i++) {
                JSONObject song = catalog.optJSONObject(i);
                if (song == null) continue;

                String id = song.optString("id", "");

                if (!id.matches("[A-Za-z0-9_-]{11}")) continue;
                if (playedIds.contains(id)) continue;

                JSONObject clean = cleanSong(song);
                if (clean != null) candidates.add(clean);
            }

            // If every catalog song was played today, still show
            // catalog recommendations instead of an empty suggestions panel.
            if (candidates.isEmpty()) {
                for (int i = 0; i < catalog.length(); i++) {
                    JSONObject song = catalog.optJSONObject(i);
                    JSONObject clean = cleanSong(song);
                    if (clean != null) candidates.add(clean);
                }
            }

            Collections.shuffle(candidates);

            for (int i = 0; i < candidates.size()
                    && results.length() < limit; i++) {
                results.put(candidates.get(i));
            }
        }

        return results;
    }

    public static JSONArray toYouTubeItems(JSONArray songs) {
        JSONArray items = new JSONArray();

        if (songs == null) return items;

        for (int i = 0; i < songs.length(); i++) {
            JSONObject song = songs.optJSONObject(i);
            if (song == null) continue;

            try {
                JSONObject id = new JSONObject();
                id.put("videoId", song.optString("id", ""));

                JSONObject medium = new JSONObject();
                medium.put("url", song.optString("thumbnail", ""));

                JSONObject thumbnails = new JSONObject();
                thumbnails.put("medium", medium);

                JSONObject snippet = new JSONObject();
                snippet.put("title", song.optString("title", ""));
                snippet.put("description", song.optString("description", ""));
                snippet.put("channelTitle", song.optString("channel", ""));
                snippet.put("thumbnails", thumbnails);

                JSONObject item = new JSONObject();
                item.put("id", id);
                item.put("snippet", snippet);

                items.put(item);
            } catch (Exception ignored) {
            }
        }

        return items;
    }

}
