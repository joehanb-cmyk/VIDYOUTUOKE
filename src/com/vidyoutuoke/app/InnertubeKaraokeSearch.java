package com.vidyoutuoke.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.Locale;

public final class InnertubeKaraokeSearch {

    private static final String SEARCH_URL =
        "https://www.youtube.com/youtubei/v1/search?prettyPrint=false";

    private static final String CLIENT_VERSION = "2.20260805.01.00";

    private InnertubeKaraokeSearch() {}

    public static JSONArray search(String query) throws Exception {
        String cleanQuery = query == null ? "" : query.trim();
        JSONArray results = new JSONArray();

        if (cleanQuery.isEmpty()) return results;

        JSONObject client = new JSONObject();
        client.put("clientName", "WEB");
        client.put("clientVersion", CLIENT_VERSION);
        client.put("hl", "en");
        client.put("gl", "PH");
        client.put("platform", "DESKTOP");

        JSONObject context = new JSONObject();
        context.put("client", client);

        JSONObject payload = new JSONObject();
        payload.put("context", context);
        payload.put("query", cleanQuery + " karaoke");
        payload.put("params", "EgIQAQ==");

        HttpURLConnection connection = null;

        try {
            connection = (HttpURLConnection)
                new URL(SEARCH_URL).openConnection();

            connection.setRequestMethod("POST");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(20000);
            connection.setDoOutput(true);

            connection.setRequestProperty(
                "Content-Type", "application/json");
            connection.setRequestProperty(
                "Accept", "application/json");
            connection.setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
                "AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/142.0.0.0 Safari/537.36");
            connection.setRequestProperty(
                "X-Youtube-Client-Name", "1");
            connection.setRequestProperty(
                "X-Youtube-Client-Version", CLIENT_VERSION);

            byte[] body = payload.toString().getBytes(
                StandardCharsets.UTF_8);

            try (OutputStream output = connection.getOutputStream()) {
                output.write(body);
                output.flush();
            }

            int code = connection.getResponseCode();

            InputStream stream = code >= 200 && code < 300
                ? connection.getInputStream()
                : connection.getErrorStream();

            if (stream == null) {
                throw new Exception("YouTube returned HTTP " + code);
            }

            StringBuilder response = new StringBuilder();

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(
                        stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }
            }

            if (code < 200 || code >= 300) {
                throw new Exception(
                    "Innertube HTTP " + code + ": " + response);
            }

            JSONObject data = new JSONObject(response.toString());

            Set<String> seen = new HashSet<>();
            collectVideos(data, results, seen, 0);

            return results;

        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static void collectVideos(
            Object node,
            JSONArray results,
            Set<String> seen,
            int depth) throws Exception {

        if (node == null || depth > 40) return;

        if (node instanceof JSONObject) {
            JSONObject object = (JSONObject) node;

            JSONObject renderer =
                object.optJSONObject("videoRenderer");

            if (renderer != null) {
                addVideo(renderer, results, seen);
            }

            java.util.Iterator<String> keys = object.keys();

            while (keys.hasNext()) {
                String key = keys.next();
                collectVideos(
                    object.opt(key), results, seen, depth + 1);
            }

        } else if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;

            for (int i = 0; i < array.length(); i++) {
                collectVideos(
                    array.opt(i), results, seen, depth + 1);
            }
        }
    }

    private static void addVideo(
            JSONObject video,
            JSONArray results,
            Set<String> seen) throws Exception {

        String videoId = video.optString("videoId", "");

        if (!videoId.matches("[A-Za-z0-9_-]{11}")) return;
        String title = text(video.optJSONObject("title"));
        String description = text(
            video.optJSONObject("descriptionSnippet"));
        String channel = text(
            video.optJSONObject("ownerText"));

        String searchable =
            (title + " " + description + " " + channel).toLowerCase(Locale.US);

        if (!(searchable.contains("karaoke") ||
              searchable.contains("instrumental") ||
              searchable.contains("minus one") ||
              searchable.contains("sing along"))) {
            return;
        }

        if (!seen.add(videoId)) return;

        String thumbnail = "";
        JSONObject thumbnails = video.optJSONObject("thumbnail");

        if (thumbnails != null) {
            JSONArray entries = thumbnails.optJSONArray("thumbnails");

            if (entries != null && entries.length() > 0) {
                JSONObject last =
                    entries.optJSONObject(entries.length() - 1);

                if (last != null) {
                    thumbnail = last.optString("url", "");
                }
            }
        }

        JSONObject id = new JSONObject();
        id.put("videoId", videoId);

        JSONObject medium = new JSONObject();
        medium.put("url", thumbnail);

        JSONObject thumbnailSet = new JSONObject();
        thumbnailSet.put("medium", medium);

        JSONObject snippet = new JSONObject();
        snippet.put("title", title);
        snippet.put("description", description);
        snippet.put("channelTitle", channel);
        snippet.put("thumbnails", thumbnailSet);

        JSONObject item = new JSONObject();
        item.put("id", id);
        item.put("snippet", snippet);

        results.put(item);
    }

    private static String text(JSONObject value) {
        if (value == null) return "";

        String simple = value.optString("simpleText", "");
        if (!simple.isEmpty()) return simple;

        JSONArray runs = value.optJSONArray("runs");
        if (runs == null) return "";

        StringBuilder result = new StringBuilder();

        for (int i = 0; i < runs.length(); i++) {
            JSONObject run = runs.optJSONObject(i);

            if (run != null) {
                result.append(run.optString("text", ""));
            }
        }

        return result.toString();
    }
}
