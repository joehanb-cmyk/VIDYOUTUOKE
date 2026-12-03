package com.vidyoutuoke.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.content.res.Configuration;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URL;
import java.net.URLEncoder;
import java.net.HttpURLConnection;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class MainActivity extends Activity {

    private final int bg = Color.rgb(12,10,38);
    private final int panel = Color.argb(150,42,48,105);
    private final int accent = Color.rgb(183,74,255);
    private final int queueGreen = Color.rgb(0,190,155);
    private final int queuedColor = Color.rgb(0,120,115);
    private final int white = Color.WHITE;
    private final int muted = Color.rgb(170,170,185);

    private AuroraBackgroundView auroraBackground;
    private EditText searchInput;
    private LinearLayout results;
    private TextView status;
    private Button searchButton;
    private Button refreshButton;
    private Button queueButton;
    private SharedPreferences prefs;
    private UiProfile uiProfile;
    private WebRemoteServer webRemoteServer;
    private boolean launchingPlayerFromRemote;
    private ImageView remoteQrImage;
    private TextView remoteUrlText;
    private String loadedRemoteQrUrl = "";

    private int dp(float value) {
        return uiProfile != null
            ? uiProfile.dp(value)
            : (int)(value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable rounded(int color,int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private TextView makeText(String value,int size,
                              int color,boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(null,Typeface.BOLD);
        return t;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        uiProfile = UiProfile.from(this);
        prefs = getSharedPreferences(
            "vidyoutuoke_settings",MODE_PRIVATE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18),dp(20),dp(18),dp(12));
        root.setBackgroundColor(Color.TRANSPARENT);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(10),dp(6),dp(8),dp(6));
        header.setBackground(GlassTheme.glassPanel(dp(16), dp(1)));

        TextView logo = makeText(
            "🎤 VIDYOUTUOKE",23,Color.rgb(225,205,255),true);

        header.addView(logo,new LinearLayout.LayoutParams(
            0,dp(45),1));

        queueButton = new Button(this);
        queueButton.setTextColor(white);
        queueButton.setTextSize(11);
        queueButton.setAllCaps(false);
        queueButton.setText("QUEUE (0)");
        queueButton.setTextColor(white);
        queueButton.setBackground(GlassTheme.neonButton(dp(10)));
        queueButton.setOnClickListener(v -> showQueueDialog());

        header.addView(queueButton,
            new LinearLayout.LayoutParams(dp(100),dp(44)));

        Button apiSettingsButton = new Button(this);
        apiSettingsButton.setText("API KEY");
        apiSettingsButton.setTextColor(white);
        apiSettingsButton.setTextSize(9);
        apiSettingsButton.setAllCaps(false);
        apiSettingsButton.setBackground(GlassTheme.glassButton(dp(10), dp(1)));
        apiSettingsButton.setOnClickListener(v ->
            ApiKeySettings.show(this, false));

        LinearLayout.LayoutParams apiParams =
            new LinearLayout.LayoutParams(dp(78),dp(44));
        apiParams.leftMargin = dp(4);
        header.addView(apiSettingsButton,apiParams);

        root.addView(header);
        updateQueueButton();

        TextView tagline = makeText(
            "YOUR SONGS. YOUR STAGE.",12,muted,true);
        tagline.setPadding(dp(5),dp(8),0,dp(2));
        root.addView(tagline);

        buildMainRemoteCard(root);

        View gap = new View(this);
        root.addView(gap,new LinearLayout.LayoutParams(1,dp(8)));

        TextView findTitle = makeText(
            "Find your next song",22,white,true);
        findTitle.setPadding(dp(5),0,0,0);
        root.addView(findTitle);

        TextView findSubtitle = makeText(
            "Search karaoke videos on YouTube",13,muted,false);
        findSubtitle.setPadding(dp(5),0,0,0);
        root.addView(findSubtitle);

        searchInput = new EditText(this);
        searchInput.setSingleLine(true);
        searchInput.setTextSize(16);
        searchInput.setTextColor(white);
        searchInput.setHintTextColor(muted);
        searchInput.setHint("Song title or artist...");
        searchInput.setPadding(dp(15),0,dp(15),0);
        searchInput.setBackground(GlassTheme.glassPanel(dp(14), dp(1)));

        LinearLayout.LayoutParams inputParams =
            new LinearLayout.LayoutParams(-1,dp(52));
        inputParams.topMargin = dp(14);
        root.addView(searchInput,inputParams);

        searchButton = new Button(this);
        searchButton.setText("SEARCH KARAOKE");
        searchButton.setTextColor(white);
        searchButton.setTextSize(14);
        searchButton.setAllCaps(false);
        searchButton.setBackground(GlassTheme.neonButton(dp(13)));

        LinearLayout.LayoutParams buttonParams =
            new LinearLayout.LayoutParams(-1,dp(48));
        buttonParams.topMargin = dp(9);
        root.addView(searchButton,buttonParams);

        refreshButton = new Button(this);
        refreshButton.setText("FORCE REFRESH FROM YOUTUBE");
        refreshButton.setTextColor(muted);
        refreshButton.setTextSize(12);
        refreshButton.setAllCaps(false);
        refreshButton.setBackground(GlassTheme.glassButton(dp(13), dp(1)));

        LinearLayout.LayoutParams refreshParams =
            new LinearLayout.LayoutParams(-1,dp(42));
        refreshParams.topMargin = dp(6);
        root.addView(refreshButton,refreshParams);

        status = makeText(
            "Ready to find your karaoke songs.",13,muted,false);

        LinearLayout.LayoutParams statusParams =
            new LinearLayout.LayoutParams(-1,-2);
        statusParams.topMargin = dp(14);
        status.setPadding(dp(12),dp(9),dp(12),dp(9));
        status.setBackground(GlassTheme.glassButton(dp(10), dp(1)));
        root.addView(status,statusParams);

        ScrollView scroll = new ScrollView(this);
        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        scroll.setBackgroundColor(Color.TRANSPARENT);
        results.setPadding(0,dp(3),0,dp(8));
        scroll.addView(results);

        LinearLayout.LayoutParams scrollParams =
            new LinearLayout.LayoutParams(-1,0,1);
        scrollParams.topMargin = dp(12);
        root.addView(scroll,scrollParams);

        searchButton.setOnClickListener(v -> {
            String query = searchInput.getText().toString().trim();

            if (query.isEmpty()) {
                Toast.makeText(this,"Enter a song or artist.",
                    Toast.LENGTH_SHORT).show();
                return;
            }

            if (getApiKey().isEmpty()) {
                ApiKeySettings.show(this, true);
                return;
            }

            searchVideos(query);
        });

        refreshButton.setOnClickListener(v -> {
            String query = searchInput.getText().toString().trim();

            if (query.isEmpty()) {
                Toast.makeText(this,"Enter a song or artist.",
                    Toast.LENGTH_SHORT).show();
                return;
            }

            if (getApiKey().isEmpty()) {
                ApiKeySettings.show(this, true);
                return;
            }

            searchVideos(query, true);
        });

        FrameLayout page = new FrameLayout(this);

        auroraBackground = new AuroraBackgroundView(this);
        page.addView(auroraBackground,
            new FrameLayout.LayoutParams(-1, -1));

        page.addView(root,
            new FrameLayout.LayoutParams(-1, -1));

        setContentView(page);
        if (uiProfile != null && uiProfile.isTelevision()) {
            GlassTheme.applyFocusToTree(root, true);
        }

        if (getApiKey().isEmpty()) {
            root.post(() -> {
                if (getApiKey().isEmpty()) {
                    ApiKeySettings.show(this, true);
                }
            });
        }
    }


    private void buildMainRemoteCard(LinearLayout root) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(10), dp(8), dp(10), dp(8));
        card.setBackground(GlassTheme.glassPanel(dp(14), dp(1)));

        remoteQrImage = new ImageView(this);
        remoteQrImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        remoteQrImage.setBackground(rounded(Color.WHITE, 8));
        remoteQrImage.setPadding(dp(4), dp(4), dp(4), dp(4));

        card.addView(remoteQrImage,
            new LinearLayout.LayoutParams(dp(100), dp(100)));

        LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        details.setPadding(dp(12), 0, 0, 0);

        TextView heading = makeText(
            "GUEST WEB REMOTE", 14, Color.rgb(225,205,255), true);
        details.addView(heading);

        TextView instruction = makeText(
            "Scan to connect your phone and reserve songs.",
            11, muted, false);
        instruction.setPadding(0, dp(5), 0, dp(5));
        details.addView(instruction);

        remoteUrlText = makeText("", 11, white, false);
        remoteUrlText.setTextIsSelectable(true);
        details.addView(remoteUrlText);

        card.addView(details, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(card, new LinearLayout.LayoutParams(-1, -2));

        loadMainRemoteQr();
    }

    private void loadMainRemoteQr() {
        if (remoteQrImage == null) return;

        String ip = WebRemoteServer.getWifiIpAddress(this);
        String remoteUrl = "http://" + ip + ":" + WebRemoteServer.PORT + "/";
        remoteUrlText.setText(remoteUrl);

        if (remoteUrl.equals(loadedRemoteQrUrl)) return;
        loadedRemoteQrUrl = remoteUrl;

        new Thread(() -> {
            HttpURLConnection connection = null;
            android.graphics.Bitmap bitmap = null;
            try {
                String endpoint =
                    "https://api.qrserver.com/v1/create-qr-code/"
                    + "?size=320x320&margin=8&data="
                    + URLEncoder.encode(remoteUrl, "UTF-8");

                connection = (HttpURLConnection)
                    new URL(endpoint).openConnection();
                connection.setConnectTimeout(8000);
                connection.setReadTimeout(12000);

                try (InputStream stream = connection.getInputStream()) {
                    bitmap = BitmapFactory.decodeStream(stream);
                }
            } catch (Exception e) {
                android.util.Log.w("VIDYOUTUOKE",
                    "Main remote QR load failed", e);
            } finally {
                if (connection != null) connection.disconnect();
            }

            final android.graphics.Bitmap result = bitmap;
            runOnUiThread(() -> {
                if (remoteQrImage != null && result != null) {
                    remoteQrImage.setImageBitmap(result);
                }
            });
        }, "VIDYOUTUOKE-MainQR").start();
    }

    private WebRemoteServer.Listener createMainRemoteListener() {
        return new WebRemoteServer.Listener() {
            @Override
            public JSONObject getState() {
                JSONObject state = new JSONObject();
                try {
                    JSONArray queue = loadQueue();
                    JSONArray displayQueue = new JSONArray();
                    displayQueue.put(JSONObject.NULL);
                    for (int i = 0; i < queue.length(); i++) {
                        displayQueue.put(queue.optJSONObject(i));
                    }
                    state.put("type", "STATE");
                    state.put("playing", false);
                    state.put("queue", displayQueue);
                    state.put("current", JSONObject.NULL);
                } catch (Exception ignored) {}
                return state;
            }

            @Override
            public JSONArray search(String query) {
                JSONArray songs = new JSONArray();
                HttpURLConnection connection = null;

                try {
                    String apiKey = getApiKey();
                    if (apiKey == null || apiKey.trim().isEmpty()) {
                        throw new Exception("Host YouTube API key is not configured.");
                    }

                    String cleanQuery = query == null ? "" : query.trim();
                    if (cleanQuery.isEmpty()) return songs;

                    String smartQuery = buildSmartQuery(cleanQuery);
                    String params =
                        "part=snippet&type=video"
                        + "&videoEmbeddable=true&maxResults=15"
                        + "&order=relevance&q="
                        + URLEncoder.encode(smartQuery, "UTF-8")
                        + "&key=" + URLEncoder.encode(apiKey, "UTF-8");

                    URL url = new URL(
                        "https://www.googleapis.com/youtube/v3/search?" + params);

                    connection = (HttpURLConnection) url.openConnection();
                    connection.setRequestMethod("GET");
                    connection.setConnectTimeout(15000);
                    connection.setReadTimeout(20000);
                    connection.setRequestProperty(
                        "X-Android-Package", "com.vidyoutuoke.app");
                    connection.setRequestProperty(
                        "X-Android-Cert",
                        "D57B7E238A186B02B51654054CE18F10FE6806F2");

                    int code = connection.getResponseCode();
                    InputStream stream = code >= 200 && code < 300
                        ? connection.getInputStream()
                        : connection.getErrorStream();

                    StringBuilder response = new StringBuilder();
                    try (BufferedReader reader = new BufferedReader(
                            new InputStreamReader(stream, "UTF-8"))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            response.append(line);
                        }
                    }

                    if (code < 200 || code >= 300) {
                        throw new Exception("YouTube search HTTP " + code);
                    }

                    JSONObject data = new JSONObject(response.toString());
                    JSONArray items = data.optJSONArray("items");

                    if (items != null) {
                        for (int i = 0; i < items.length(); i++) {
                            JSONObject item = items.optJSONObject(i);
                            if (item == null) continue;

                            JSONObject id = item.optJSONObject("id");
                            JSONObject snippet = item.optJSONObject("snippet");
                            if (id == null || snippet == null) continue;

                            String videoId = id.optString("videoId");
                            String title = snippet.optString("title");
                            String description = snippet.optString("description");
                            String channel = snippet.optString("channelTitle");

                            if (!videoId.matches("[A-Za-z0-9_-]{11}")) continue;
                            if (!hasKaraokeKeyword(title, description)) continue;

                            String thumbnail = "";
                            JSONObject thumbs = snippet.optJSONObject("thumbnails");
                            if (thumbs != null) {
                                JSONObject medium = thumbs.optJSONObject("medium");
                                if (medium != null) {
                                    thumbnail = medium.optString("url");
                                }
                            }

                            songs.put(makeSong(
                                videoId, title, channel, description, thumbnail));
                        }
                    }
                } catch (Exception e) {
                    try {
                        songs.put(new JSONObject().put(
                            "_searchError",
                            e.getMessage() == null ? "Search failed." : e.getMessage()
                        ));
                    } catch (Exception ignored) {}
                } finally {
                    if (connection != null) connection.disconnect();
                }

                return songs;
            }

            @Override
            public boolean reserve(String guestName, JSONObject song) {
                final boolean[] result = {false};
                final CountDownLatch latch = new CountDownLatch(1);

                runOnUiThread(() -> {
                    try {
                        result[0] = addToQueue(song, guestName);
                    } finally {
                        latch.countDown();
                    }
                });

                try {
                    return latch.await(10, TimeUnit.SECONDS) && result[0];
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }

            @Override
            public void control(String action) {
                runOnUiThread(() -> {
                    if (!"NEXT".equals(action) &&
                        !"PLAY_PAUSE".equals(action)) {
                        return;
                    }

                    if (launchingPlayerFromRemote) return;

                    JSONArray currentQueue = loadQueue();
                    if (currentQueue.length() == 0) {
                        Toast.makeText(
                            MainActivity.this,
                            "The queue is empty. Reserve a song first.",
                            Toast.LENGTH_SHORT
                        ).show();
                        return;
                    }

                    launchingPlayerFromRemote = true;
                    openPlayer(currentQueue);
                });
            }
        };
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        uiProfile = UiProfile.from(this, newConfig);
        // The existing view tree is retained across rotation, preserving the
        // current query, loaded results, scroll position and pending search.
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (auroraBackground != null) {
            auroraBackground.resumeAnimation();
        }
        launchingPlayerFromRemote = false;
        if (prefs != null) {
            updateQueueButton();
            webRemoteServer = WebRemoteServer.getOrCreate(
                createMainRemoteListener(), getApplicationContext()
            );
        }
    }

    @Override
    protected void onPause() {
        if (auroraBackground != null) {
            auroraBackground.pauseAnimation();
        }
        super.onPause();
    }

    private String getApiKey() {
        return prefs.getString("youtube_api_key","");
    }

    private JSONArray loadQueue() {
        try {
            return new JSONArray(
                prefs.getString("song_queue","[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private void saveQueue(JSONArray queue) {
        prefs.edit()
            .putString("song_queue",queue.toString())
            .apply();

        updateQueueButton();
    }

    private void updateQueueButton() {
        if (queueButton == null) return;
        queueButton.setText("QUEUE (" + loadQueue().length() + ")");
    }

    private boolean containsSong(JSONArray queue,String id) {
        for (int i=0;i<queue.length();i++) {
            JSONObject song = queue.optJSONObject(i);
            if (song != null &&
                id.equals(song.optString("id"))) return true;
        }
        return false;
    }

    private JSONObject makeSong(String id,String title,
                                String channel,String description,
                                String thumbnail) {
        JSONObject song = new JSONObject();
        try {
            song.put("id",id);
            song.put("title",title);
            song.put("channel",channel);
            song.put("description",description);
            song.put("thumbnail",thumbnail);
        } catch (Exception ignored) {}
        return song;
    }

    private boolean addToQueue(JSONObject song) {
        return addToQueue(song, "");
    }

    private boolean addToQueue(JSONObject song, String requestedBy) {
        if (song == null) return false;

        JSONArray queue = loadQueue();
        String id = song.optString("id");

        if (id.isEmpty() || containsSong(queue,id)) {
            Toast.makeText(this,
                "Already in queue.",Toast.LENGTH_SHORT).show();
            return false;
        }

        JSONObject queuedSong;
        try {
            queuedSong = new JSONObject(song.toString());
            if (requestedBy != null && !requestedBy.trim().isEmpty()) {
                queuedSong.put("requestedBy", requestedBy.trim());
            }
        } catch (Exception e) {
            return false;
        }

        queue.put(queuedSong);
        SongCatalog.markQueued(this, queuedSong);
        saveQueue(queue);

        Toast.makeText(this,
            requestedBy == null || requestedBy.trim().isEmpty()
                ? "Added to queue!"
                : requestedBy + " reserved a song!",
            Toast.LENGTH_SHORT).show();
        return true;
    }

    private void playNow(JSONObject selected) {
        JSONArray oldQueue = loadQueue();
        JSONArray newQueue = new JSONArray();

        newQueue.put(selected);

        String selectedId = selected.optString("id");

        for (int i=0;i<oldQueue.length();i++) {
            JSONObject item = oldQueue.optJSONObject(i);
            if (item != null &&
                !selectedId.equals(item.optString("id"))) {
                newQueue.put(item);
            }
        }

        SongCatalog.rememberSong(this, selected);
        saveQueue(newQueue);
        openPlayer(newQueue);
    }

    private void openPlayer(JSONArray queue) {
        if (queue.length() == 0) return;

        saveQueue(queue);

        Intent intent = new Intent(
            MainActivity.this,PlayerActivity.class);

        intent.putExtra("queue_json",queue.toString());
        startActivity(intent);
    }

    private void showQueueDialog() {
        JSONArray queue = loadQueue();

        if (queue.length() == 0) {
            new AlertDialog.Builder(this)
                .setTitle("Song Queue")
                .setMessage("Your queue is empty.")
                .setPositiveButton("OK",null)
                .show();
            return;
        }

        String[] names = new String[queue.length()];

        for (int i=0;i<queue.length();i++) {
            JSONObject item = queue.optJSONObject(i);
            names[i] = (i+1) + ". " +
                item.optString("title","Unknown song");
        }

        new AlertDialog.Builder(this)
            .setTitle("Song Queue (" + queue.length() + ")")
            .setItems(names,(dialog,which) -> {
                JSONArray updated = loadQueue();
                JSONArray result = new JSONArray();

                for (int i=0;i<updated.length();i++) {
                    if (i != which) {
                        result.put(updated.optJSONObject(i));
                    }
                }

                saveQueue(result);
                showQueueDialog();
            })
            .setPositiveButton("PLAY QUEUE",(dialog,which) -> {
                openPlayer(loadQueue());
            })
            .setNeutralButton("CLEAR QUEUE",(dialog,which) -> {
                new AlertDialog.Builder(this)
                    .setTitle("Clear Queue?")
                    .setMessage("Remove all queued songs?")
                    .setPositiveButton("CLEAR",(d,w) -> {
                        saveQueue(new JSONArray());
                    })
                    .setNegativeButton("CANCEL",null)
                    .show();
            })
            .setNegativeButton("CLOSE",null)
            .show();
    }

    private String buildSmartQuery(String query) {
        String q = query.trim();
        return q + " karaoke OR instrumental OR minus one OR sing along";
    }

    private boolean hasKaraokeKeyword(String title,String description) {
        String value = (title + " " + description).toLowerCase();

        return value.contains("karaoke") ||
               value.contains("instrumental") ||
               value.contains("minus one") ||
               value.contains("sing along");
    }

    private void searchVideos(String query) {
        searchVideos(query, false);
    }

    private void searchVideos(String query, boolean forceRefresh) {
        searchButton.setEnabled(false);
        searchButton.setText("SEARCHING...");
        status.setText("Checking saved songs...");
        results.removeAllViews();

        SongCatalog.rememberSearch(this, query);

        if (!forceRefresh) {
            JSONArray cached =
                SongCatalog.getCachedResults(this, query);

            if (cached != null) {
                displayResults(
                    SongCatalog.toYouTubeItems(cached),
                    query,
                    false
                );

                searchButton.setEnabled(true);
                searchButton.setText("SEARCH KARAOKE");
                return;
            }
        }

        status.setText(
            forceRefresh
                ? "Refreshing from YouTube..."
                : "Searching YouTube..."
        );

        new Thread(() -> {
            HttpURLConnection connection = null;

            try {
                String params =
                    "part=snippet&type=video" +
                    "&videoEmbeddable=true&maxResults=15" +
                    "&order=relevance&q=" +
                    URLEncoder.encode(buildSmartQuery(query),"UTF-8") +
                    "&key=" +
                    URLEncoder.encode(getApiKey(),"UTF-8");

                URL url = new URL(
                    "https://www.googleapis.com/youtube/v3/search?"
                    + params);

                connection =
                    (HttpURLConnection)url.openConnection();

                connection.setRequestMethod("GET");
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(20000);

                connection.setRequestProperty(
                    "X-Android-Package","com.vidyoutuoke.app");

                connection.setRequestProperty(
                    "X-Android-Cert",
                    "D57B7E238A186B02B51654054CE18F10FE6806F2");

                int code = connection.getResponseCode();

                InputStream stream = code >= 200 && code < 300
                    ? connection.getInputStream()
                    : connection.getErrorStream();

                BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream,"UTF-8"));

                StringBuilder response = new StringBuilder();
                String line;

                while ((line=reader.readLine()) != null) {
                    response.append(line);
                }
                reader.close();

                if (code < 200 || code >= 300) {
                    throw new Exception(
                        "HTTP " + code + ": " + response);
                }

                JSONObject data =
                    new JSONObject(response.toString());

                JSONArray items = data.optJSONArray("items");

                runOnUiThread(() ->
                    displayResults(items, query, true));

            } catch (Exception e) {
                runOnUiThread(() -> {
                    status.setText("Search failed.");
                    Toast.makeText(this,e.getMessage(),
                        Toast.LENGTH_LONG).show();
                });
            } finally {
                if (connection != null) connection.disconnect();

                runOnUiThread(() -> {
                    searchButton.setEnabled(true);
                    searchButton.setText("SEARCH KARAOKE");
                });
            }
        }).start();
    }

    private void displayResults(
            JSONArray items, String query, boolean saveToCache) {

        items = SongCatalog.mergeCatalogItems(
            this, query, items, 15);

        results.removeAllViews();

        JSONArray cachedSongs = new JSONArray();

        if (items == null || items.length() == 0) {
            if (saveToCache) {
                SongCatalog.cacheResults(this, query, cachedSongs);
            }

            status.setText("No results found.");
            return;
        }

        int count = 0;

        for (int i=0;i<items.length();i++) {
            try {
                JSONObject item = items.getJSONObject(i);
                JSONObject id = item.getJSONObject("id");
                JSONObject snippet = item.getJSONObject("snippet");

                String videoId = id.optString("videoId");
                String title = snippet.optString("title");
                String description = snippet.optString("description");
                String channel = snippet.optString("channelTitle");

                if (!videoId.matches("[A-Za-z0-9_-]{11}")) continue;
                if (!hasKaraokeKeyword(title,description)) continue;

                String thumbnail = "";
                JSONObject thumbs =
                    snippet.optJSONObject("thumbnails");

                if (thumbs != null) {
                    JSONObject medium = thumbs.optJSONObject("medium");
                    if (medium != null) {
                        thumbnail = medium.optString("url");
                    }
                }

                JSONObject song = makeSong(
                    videoId,title,channel,description,thumbnail);

                cachedSongs.put(song);
                addResult(song);
                count++;

            } catch (Exception ignored) {}
        }

        if (saveToCache) {
            SongCatalog.cacheResults(this, query, cachedSongs);
        }

        status.setText(count + " karaoke matches found.");
    }

    private void addResult(JSONObject song) {
        String id = song.optString("id");
        String title = song.optString("title");
        String channel = song.optString("channel");
        String thumbnail = song.optString("thumbnail");

        LinearLayout card = new LinearLayout(this);
        final boolean landscape =
            getResources().getConfiguration().orientation ==
                android.content.res.Configuration.ORIENTATION_LANDSCAPE;

        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(landscape ? Gravity.TOP : Gravity.CENTER_VERTICAL);
        card.setPadding(dp(9),dp(9),dp(9),dp(9));
        card.setBackground(GlassTheme.glassPanel(dp(12), dp(1)));

        LinearLayout.LayoutParams cardParams =
            new LinearLayout.LayoutParams(-1,-2);
        cardParams.bottomMargin = dp(10);

        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setBackground(rounded(Color.DKGRAY,8));

        card.addView(image,new LinearLayout.LayoutParams(
            landscape ? dp(150) : dp(105),
            landscape ? dp(100) : dp(78)));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(10),0,0,0);

        TextView name = makeText(title,13,white,true);
        name.setMaxLines(3);
        info.addView(name);

        TextView artist = makeText(channel,11,muted,false);
        info.addView(artist);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.START);

        Button play = new Button(this);
        play.setText("PLAY");
        play.setTextSize(10);
        play.setAllCaps(false);
        play.setTextColor(white);
        play.setBackground(GlassTheme.neonButton(dp(8)));

        Button add = new Button(this);
        add.setText("+ QUEUE");
        add.setTextSize(10);
        add.setAllCaps(false);
        add.setTextColor(white);
        boolean alreadyQueued = containsSong(loadQueue(), id);
        add.setText(alreadyQueued ? "QUEUED ✓" : "+ QUEUE");
        add.setBackground(rounded(
            alreadyQueued ? queuedColor : queueGreen,8));

        if (landscape) {
            // Keep action buttons compact on wide screens instead of
            // stretching them across the entire result card.
            actions.addView(play,new LinearLayout.LayoutParams(
                dp(112),dp(40)));

            LinearLayout.LayoutParams addParams =
                new LinearLayout.LayoutParams(dp(122),dp(40));
            addParams.leftMargin = dp(7);
            actions.addView(add,addParams);
        } else {
            actions.addView(play,new LinearLayout.LayoutParams(
                0,dp(38),1));

            LinearLayout.LayoutParams addParams =
                new LinearLayout.LayoutParams(0,dp(38),1);
            addParams.leftMargin = dp(5);
            actions.addView(add,addParams);
        }

        LinearLayout.LayoutParams actionParams =
            new LinearLayout.LayoutParams(-1,-2);
        actionParams.topMargin = dp(4);
        info.addView(actions,actionParams);

        LinearLayout.LayoutParams infoParams =
            new LinearLayout.LayoutParams(0,-2,1);
        if (landscape) infoParams.leftMargin = dp(12);
        card.addView(info,infoParams);

        play.setOnClickListener(v -> playNow(song));
        add.setOnClickListener(v -> {
            if (addToQueue(song)) {
                add.setText("QUEUED ✓");
                add.setBackground(rounded(queuedColor,8));
            }
        });

        results.addView(card,cardParams);

        if (!thumbnail.isEmpty()) loadThumbnail(thumbnail,image);
    }

    private void loadThumbnail(String imageUrl,ImageView image) {
        new Thread(() -> {
            try {
                InputStream stream = new URL(imageUrl).openStream();
                android.graphics.Bitmap bitmap =
                    BitmapFactory.decodeStream(stream);
                stream.close();

                if (bitmap != null) {
                    runOnUiThread(() ->
                        image.setImageBitmap(bitmap));
                }
            } catch (Exception ignored) {}
        }).start();
    }
}
