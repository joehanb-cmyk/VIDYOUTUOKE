package com.vidyoutuoke.app;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.content.res.Configuration;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.View;
import android.view.Gravity;
import android.view.WindowManager;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.JavascriptInterface;
import android.widget.*;
import android.text.InputType;
import android.graphics.drawable.GradientDrawable;
import android.widget.FrameLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URL;
import java.net.URLEncoder;
import java.net.HttpURLConnection;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;

public class PlayerActivity extends Activity {

    private LinearLayout root, drawerPanel, queueList, screen;
    private LinearLayout suggestionsContainer, suggestionsList;
    private LinearLayout playerHeader, playbackControls;
    private View drawerHandle;
    private WebView webView;
    private FrameLayout playerContainer;

    private TextView nowPlaying, queueStatus, searchStatus;
    private Button playPauseButton, searchButton, refreshSearchButton;
    private EditText searchInput;
    private Button remoteButton;
    private WebRemoteServer webRemoteServer;
    private DjSoundbox djSoundbox;
    private LinearLayout nextSongOverlay, nextSongDetails;
    private TextView nextSongTitle, nextSongSinger, nextSongRequester;
    private ImageView fullscreenQrImage;
    private UiProfile uiProfile;

    private JSONArray queue;

    private WebChromeClient chromeClient;
    private View fullscreenView;
    private WebChromeClient.CustomViewCallback fullscreenCallback;

    private boolean isPlaying = false;
    private boolean playerReady = false;
    private boolean changingTrack = false;
    private String lastRecordedVideoId = "";
    private boolean showingSearchResults = false;
    private boolean playWhenReady = false;
    private boolean karaokeFullscreen = false;

    // Song introduction countdown and UI
    private Handler introductionHandler = new Handler(Looper.getMainLooper());
    private Runnable introductionRunnable;

    // Introduction screen views
    private FrameLayout introductionFrame;
    private TextView songTitleText;
    private TextView artistNameText;
    private ImageView thumbnailImage;
    private TextView requesterText;
    private TextView countdownText;

    // Reuse the QR image between song introductions.
    private static volatile Bitmap cachedIntroQrBitmap;
    private static volatile String cachedIntroQrUrl = "";

    private final int bg = Color.rgb(12,10,38);
    private final int panel = Color.argb(150,42,48,105);
    private final int white = Color.WHITE;
    private final int accent = Color.rgb(183,74,255);
    private final int muted = Color.rgb(190,190,220);

    private int dp(int value) {
        return uiProfile != null
            ? uiProfile.dp(value)
            : (int)(value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView makeText(
        String value,int size,int color,boolean bold) {

        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);

        if (bold) t.setTypeface(null,Typeface.BOLD);

        return t;
    }

    private GradientDrawable rounded(int color,int radius) {
        GradientDrawable d = new GradientDrawable();
        if (color == accent) return GlassTheme.neonButton(dp(radius));
        if (color == bg) return GlassTheme.glassButton(dp(radius), dp(1));
        return GlassTheme.glassPanel(dp(radius), dp(1));
    }

    private SharedPreferences prefs() {
        return getSharedPreferences(
            "vidyoutuoke_settings",MODE_PRIVATE);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        uiProfile = UiProfile.from(this);

        // SharedPreferences is the live queue source of truth. The Intent extra
        // is only a fallback for older launch paths; it may be stale after the
        // queue has changed while the Player is active.
        queue = loadSavedQueue();
        if (queue.length() == 0) {
            try {
                queue = new JSONArray(
                    getIntent().getStringExtra("queue_json"));
            } catch (Exception e) {
                queue = new JSONArray();
            }
        }

        if (queue.length() == 0) {
            finish();
            return;
        }

        // Do not erase session history if Android recreates this Activity.
        if (savedInstanceState == null) {
            SongCatalog.startSession(this);
        }

        getWindow().addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        buildInterface();
        djSoundbox = new DjSoundbox(this);
        playWhenReady = true;
        enterKaraokeFullscreen();
        startWebRemoteServer();
        saveQueue();

        JSONObject first = queue.optJSONObject(0);

        if (first != null) {
            loadPlayer(first.optString("id"));
        }

        renderQueue();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        uiProfile = UiProfile.from(this, newConfig);

        // Keep the same WebView and Web Remote server alive.
        // Only update the drawer's measured width when it is already open.
        if (drawerPanel != null && drawerPanel.getVisibility() == View.VISIBLE) {
            screen.post(() -> {
                if (screen == null || drawerPanel == null) return;
                int width = screen.getWidth();
                if (width > 0) setDrawerWidth(Math.min(
                    (int)(width * 0.65f), Math.max(dp(220), (int)(width * 0.38f))));
            });
        }
    }

    private void updateNextSongOverlay() {
        if (nextSongDetails == null) return;

        JSONObject current = queue != null && queue.length() > 0
            ? queue.optJSONObject(0) : null;

        if (current == null) {
            nextSongDetails.setVisibility(View.GONE);
            return;
        }

        String title = current.optString("title", "Karaoke").trim();
        String singer = current.optString("channel", "").trim();
        String requester = current.optString("requestedBy", "Host").trim();

        nextSongTitle.setText(title.isEmpty() ? "Karaoke" : title);

        nextSongSinger.setText(singer);
        nextSongSinger.setVisibility(
            singer.isEmpty() ? View.GONE : View.VISIBLE);

        nextSongRequester.setText(
            "REQUESTED BY: " +
            (requester.isEmpty() ? "HOST" : requester));

        nextSongDetails.setVisibility(View.VISIBLE);
    }

    private void buildNextSongOverlay(FrameLayout frame, boolean visible) {
        nextSongOverlay = new LinearLayout(this);
        nextSongOverlay.setOrientation(LinearLayout.HORIZONTAL);
        nextSongOverlay.setGravity(Gravity.CENTER_VERTICAL);
        nextSongOverlay.setPadding(dp(14), dp(10), dp(14), dp(10));
        nextSongOverlay.setClickable(false);
        nextSongOverlay.setFocusable(false);
        nextSongOverlay.setElevation(dp(12));

        GradientDrawable glassBackground = new GradientDrawable();
        glassBackground.setShape(GradientDrawable.RECTANGLE);
        glassBackground.setColor(Color.argb(165, 8, 10, 18));
        glassBackground.setCornerRadius(dp(14));
        glassBackground.setStroke(dp(1), Color.argb(100, 220, 220, 255));
        nextSongOverlay.setBackground(glassBackground);

        nextSongDetails = new LinearLayout(this);
        nextSongDetails.setOrientation(LinearLayout.VERTICAL);
        nextSongDetails.setGravity(Gravity.CENTER_VERTICAL);

        TextView nextHeader = makeText(
            "NOW PLAYING", 11, Color.rgb(205, 185, 255), true);
        nextSongDetails.addView(nextHeader,
            new LinearLayout.LayoutParams(-1, -2));

        nextSongTitle = makeText(
            "Waiting for song...", 15, Color.WHITE, true);
        nextSongTitle.setMaxLines(2);
        nextSongDetails.addView(nextSongTitle,
            new LinearLayout.LayoutParams(-1, -2));

        nextSongSinger = makeText(
            "", 12, Color.rgb(220, 215, 240), false);
        nextSongSinger.setMaxLines(1);
        nextSongDetails.addView(nextSongSinger,
            new LinearLayout.LayoutParams(-1, -2));

        nextSongRequester = makeText(
            "REQUESTED BY: HOST", 13, Color.rgb(57, 255, 20), true);
        nextSongRequester.setMaxLines(1);
        nextSongRequester.setShadowLayer(
            dp(9), 0, 0, Color.rgb(0, 255, 45));
        nextSongRequester.setLayerType(View.LAYER_TYPE_SOFTWARE, null);

        LinearLayout.LayoutParams requesterParams =
            new LinearLayout.LayoutParams(-1, -2);
        requesterParams.topMargin = dp(3);
        nextSongDetails.addView(nextSongRequester, requesterParams);

        LinearLayout.LayoutParams detailsParams =
            new LinearLayout.LayoutParams(0, -2, 1f);
        detailsParams.rightMargin = dp(12);
        nextSongOverlay.addView(nextSongDetails, detailsParams);

        LinearLayout qrColumn = new LinearLayout(this);
        qrColumn.setOrientation(LinearLayout.VERTICAL);
        qrColumn.setGravity(Gravity.CENTER);

        fullscreenQrImage = new ImageView(this);
        fullscreenQrImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        fullscreenQrImage.setBackgroundColor(Color.WHITE);
        fullscreenQrImage.setPadding(dp(3), dp(3), dp(3), dp(3));

        qrColumn.addView(fullscreenQrImage,
            new LinearLayout.LayoutParams(dp(76), dp(76)));

        TextView qrCaption = makeText(
            "SCAN TO JOIN", 8, Color.WHITE, true);
        qrCaption.setGravity(Gravity.CENTER);

        LinearLayout.LayoutParams captionParams =
            new LinearLayout.LayoutParams(-1, -2);
        captionParams.topMargin = dp(3);
        qrColumn.addView(qrCaption, captionParams);

        nextSongOverlay.addView(qrColumn,
            new LinearLayout.LayoutParams(dp(88), -2));

        FrameLayout.LayoutParams overlayParams =
            new FrameLayout.LayoutParams(
                -1, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        overlayParams.setMargins(dp(18), dp(18), dp(18), 0);

        frame.addView(nextSongOverlay, overlayParams);
        nextSongOverlay.setVisibility(visible ? View.VISIBLE : View.GONE);

        updateNextSongOverlay();
        loadFullscreenRemoteQr(fullscreenQrImage);
    }

    private void loadFullscreenRemoteQr(ImageView target) {
        final String guestUrl = "http://"
            + WebRemoteServer.getWifiIpAddress(this)
            + ":" + WebRemoteServer.PORT + "/";

        Bitmap cachedQr = guestUrl.equals(cachedIntroQrUrl)
            ? cachedIntroQrBitmap : null;

        if (cachedQr != null) {
            target.setImageBitmap(cachedQr);
            return;
        }

        new Thread(() -> {
            HttpURLConnection connection = null;
            Bitmap bitmap = null;

            try {
                String endpoint =
                    "https://api.qrserver.com/v1/create-qr-code/"
                    + "?size=480x480&margin=8&data="
                    + URLEncoder.encode(guestUrl, "UTF-8");

                connection = (HttpURLConnection)
                    new URL(endpoint).openConnection();
                connection.setConnectTimeout(8000);
                connection.setReadTimeout(10000);

                try (InputStream stream = connection.getInputStream()) {
                    bitmap = BitmapFactory.decodeStream(stream);
                }
            } catch (Exception e) {
                android.util.Log.w(
                    "VIDYOUTUOKE", "Fullscreen QR load failed", e);
            } finally {
                if (connection != null) connection.disconnect();
            }

            final Bitmap result = bitmap;

            if (result != null) {
                cachedIntroQrUrl = guestUrl;
                cachedIntroQrBitmap = result;
            }

            runOnUiThread(() -> {
                if (fullscreenQrImage != target || target.getParent() == null) {
                    return;
                }

                if (result != null) {
                    target.setImageBitmap(result);
                }
            });
        }, "VIDYOUTUOKE-FullscreenQR").start();
    }

    private void applyImmersiveSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_FULLSCREEN |
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY |
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN |
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        );
    }

    private void enterKaraokeFullscreen() {
        if (karaokeFullscreen) return;
        karaokeFullscreen = true;
        if (nextSongOverlay != null) nextSongOverlay.setVisibility(View.VISIBLE);
        if (drawerPanel != null) drawerPanel.setVisibility(View.GONE);
        if (drawerHandle != null) drawerHandle.setVisibility(View.GONE);
        if (playerHeader != null) playerHeader.setVisibility(View.GONE);
        if (nowPlaying != null) nowPlaying.setVisibility(View.GONE);
        if (playbackControls != null) playbackControls.setVisibility(View.GONE);
        if (root != null) {
            root.setPadding(0,0,0,0);
            root.setBackgroundColor(Color.BLACK);
        }
        applyImmersiveSystemUi();
    }

    private void exitKaraokeFullscreen() {
        if (!karaokeFullscreen) return;
        karaokeFullscreen = false;
        if (nextSongOverlay != null) nextSongOverlay.setVisibility(View.GONE);
        if (playerHeader != null) playerHeader.setVisibility(View.VISIBLE);
        if (nowPlaying != null) nowPlaying.setVisibility(View.VISIBLE);
        if (playbackControls != null) playbackControls.setVisibility(View.VISIBLE);
        if (root != null) {
            root.setPadding(dp(12),dp(10),dp(12),dp(8));
            root.setBackground(GlassTheme.background());
        }
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_VISIBLE);
    }

    /**
     * Shows a professional videoke-style introduction screen for the given song.
     * Displays song title, artist, thumbnail, requester name, and a 5-second countdown.
     * Automatic playback begins when the countdown finishes.
     * Only one introduction screen at a time; calling this again cancels any pending.
     */
    private void showSongIntroduction(JSONObject song) {
        cancelSongIntroduction();

        final FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(Color.BLACK);
        introductionFrame = frame;

        try {
            String videoId = song.optString("id", "");
            String title = song.optString("title", "Unknown song");
            String artist = song.optString("channel", "");
            String requestedBy = song.optString("requestedBy", "").trim();

            android.util.DisplayMetrics metrics =
                getResources().getDisplayMetrics();
            float density = metrics.density > 0
                ? metrics.density : 1f;
            int widthDp = Math.round(metrics.widthPixels / density);
            int heightDp = Math.round(metrics.heightPixels / density);

            int thumbWidthDp = Math.max(180,
                Math.min(560, Math.min(
                    Math.round(widthDp * 0.78f),
                    Math.round(heightDp * 0.56f))));
            int thumbHeightDp = Math.round(thumbWidthDp * 9f / 16f);

            int qrSizeDp = Math.max(132,
                Math.min(280, Math.min(
                    Math.round(widthDp * 0.38f),
                    Math.round(heightDp * 0.25f))));

            int requesterSize = Math.max(22,
                Math.min(32, Math.round(widthDp / 30f)));

            LinearLayout content = new LinearLayout(this);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setGravity(Gravity.CENTER);
            content.setPadding(dp(20), dp(12), dp(20), dp(12));

            FrameLayout.LayoutParams contentParams =
                new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER);
            frame.addView(content, contentParams);

            songTitleText = new TextView(this);
            songTitleText.setText(title);
            songTitleText.setTextSize(30);
            songTitleText.setTextColor(Color.WHITE);
            songTitleText.setTypeface(null, Typeface.BOLD);
            songTitleText.setGravity(Gravity.CENTER);
            songTitleText.setMaxLines(2);
            content.addView(songTitleText,
                new LinearLayout.LayoutParams(-1, -2));

            artistNameText = new TextView(this);
            artistNameText.setText(
                artist.isEmpty() ? "ARTIST" : artist);
            artistNameText.setTextSize(18);
            artistNameText.setTextColor(Color.rgb(225, 205, 255));
            artistNameText.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams artistParams =
                new LinearLayout.LayoutParams(-1, -2);
            artistParams.topMargin = dp(5);
            content.addView(artistNameText, artistParams);

            thumbnailImage = new ImageView(this);
            thumbnailImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumbnailImage.setBackgroundColor(Color.DKGRAY);
            LinearLayout.LayoutParams thumbParams =
                new LinearLayout.LayoutParams(
                    dp(thumbWidthDp), dp(thumbHeightDp));
            thumbParams.topMargin = dp(12);
            content.addView(thumbnailImage, thumbParams);

            requesterText = new TextView(this);
            requesterText.setText(requestedBy.isEmpty()
                ? "LOCAL REQUEST"
                : "SONG REQUESTED BY\n" + requestedBy);
            requesterText.setTextSize(requesterSize);
            requesterText.setTextColor(Color.rgb(57, 255, 20));
            requesterText.setTypeface(null, Typeface.BOLD);
            requesterText.setGravity(Gravity.CENTER);
            requesterText.setShadowLayer(
                dp(12), 0, 0, Color.rgb(0, 255, 45));
            requesterText.setLayerType(
                View.LAYER_TYPE_SOFTWARE, null);
            requesterText.setPadding(0, dp(10), 0, 0);
            content.addView(requesterText,
                new LinearLayout.LayoutParams(-1, -2));

            TextView qrLabel = new TextView(this);
            qrLabel.setText("SCAN TO JOIN THE QUEUE");
            qrLabel.setTextSize(11);
            qrLabel.setTextColor(Color.WHITE);
            qrLabel.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams qrLabelParams =
                new LinearLayout.LayoutParams(-1, -2);
            qrLabelParams.topMargin = dp(8);
            content.addView(qrLabel, qrLabelParams);

            ImageView qrImage = new ImageView(this);
            qrImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
            qrImage.setBackgroundColor(Color.WHITE);
            qrImage.setPadding(dp(4), dp(4), dp(4), dp(4));
            LinearLayout.LayoutParams qrParams =
                new LinearLayout.LayoutParams(
                    dp(qrSizeDp), dp(qrSizeDp));
            qrParams.topMargin = dp(4);
            content.addView(qrImage, qrParams);

            countdownText = new TextView(this);
            countdownText.setText("10");
            countdownText.setTextSize(54);
            countdownText.setTextColor(Color.rgb(236, 226, 255));
            countdownText.setTypeface(null, Typeface.BOLD);
            countdownText.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams countParams =
                new LinearLayout.LayoutParams(-1, -2);
            countParams.topMargin = dp(2);
            content.addView(countdownText, countParams);

            setContentView(frame);
            applyImmersiveSystemUi();

            // Load the YouTube thumbnail without blocking the UI.
            if (videoId.matches("[A-Za-z0-9_-]{11}")) {
                final ImageView target = thumbnailImage;
                final String imageUrl =
                    "https://i.ytimg.com/vi/" + videoId + "/mqdefault.jpg";

                new Thread(() -> {
                    HttpURLConnection connection = null;
                    Bitmap bitmap = null;
                    try {
                        connection = (HttpURLConnection)
                            new URL(imageUrl).openConnection();
                        connection.setConnectTimeout(8000);
                        connection.setReadTimeout(8000);
                        try (InputStream stream = connection.getInputStream()) {
                            bitmap = BitmapFactory.decodeStream(stream);
                        }
                    } catch (Exception e) {
                        android.util.Log.w("VIDYOUTUOKE",
                            "Intro thumbnail load failed", e);
                    } finally {
                        if (connection != null) connection.disconnect();
                    }

                    final Bitmap result = bitmap;
                    if (result != null) {
                        runOnUiThread(() -> {
                            if (introductionFrame == frame
                                && thumbnailImage == target) {
                                target.setImageBitmap(result);
                            }
                        });
                    }
                }, "VIDYOUTUOKE-IntroThumbnail").start();
            }

            // Generate or reuse the Web Remote QR code.
            final String guestUrl = "http://"
                + WebRemoteServer.getWifiIpAddress(this)
                + ":" + WebRemoteServer.PORT + "/";

            Bitmap cachedQr = null;
            if (guestUrl.equals(cachedIntroQrUrl)) {
                cachedQr = cachedIntroQrBitmap;
            }

            if (cachedQr != null) {
                qrImage.setImageBitmap(cachedQr);
            } else {
                new Thread(() -> {
                    HttpURLConnection connection = null;
                    Bitmap bitmap = null;
                    try {
                        String endpoint =
                            "https://api.qrserver.com/v1/create-qr-code/"
                            + "?size=480x480&margin=8&data="
                            + URLEncoder.encode(guestUrl, "UTF-8");

                        connection = (HttpURLConnection)
                            new URL(endpoint).openConnection();
                        connection.setConnectTimeout(8000);
                        connection.setReadTimeout(10000);

                        try (InputStream stream =
                                connection.getInputStream()) {
                            bitmap = BitmapFactory.decodeStream(stream);
                        }
                    } catch (Exception e) {
                        android.util.Log.w("VIDYOUTUOKE",
                            "Intro QR load failed", e);
                    } finally {
                        if (connection != null) connection.disconnect();
                    }

                    final Bitmap result = bitmap;

                    if (result != null) {
                        cachedIntroQrUrl = guestUrl;
                        cachedIntroQrBitmap = result;
                    }

                    runOnUiThread(() -> {
                        if (introductionFrame != frame) return;

                        if (result != null) {
                            qrImage.setImageBitmap(result);
                        } else {
                            qrLabel.setText(
                                "QR UNAVAILABLE - OPEN REMOTE MENU");
                        }
                    });
                }, "VIDYOUTUOKE-IntroQR").start();
            }

            // Exactly ten seconds from the moment the intro is displayed.
            final int[] remaining = {10};
            introductionRunnable = new Runnable() {
                @Override
                public void run() {
                    if (introductionFrame != frame) return;

                    remaining[0]--;
                    if (remaining[0] <= 0) {
                        proceedToPlay();
                        return;
                    }

                    countdownText.setText(
                        String.valueOf(remaining[0]));
                    introductionHandler.postDelayed(this, 1000);
                }
            };
            introductionHandler.postDelayed(introductionRunnable, 1000);

        } catch (Exception e) {
            android.util.Log.e("VIDYOUTUOKE",
                "Song introduction failed", e);
            proceedToPlay();
        }
    }

    /**
     * Proceeds to play the currently queued song, loading the YouTube player.
     * Called automatically after the 5-second countdown finishes.
     */
    private void showIdleSuggestions() {
        // Close YouTube's separate custom fullscreen view first.
        if (fullscreenView != null && chromeClient != null) {
            chromeClient.onHideCustomView();
        }

        if (karaokeFullscreen) exitKaraokeFullscreen();

        if (playerContainer != null) {
            playerContainer.setVisibility(View.GONE);
        }
        if (playbackControls != null) {
            playbackControls.setVisibility(View.GONE);
        }
        if (suggestionsContainer != null) {
            suggestionsContainer.setVisibility(View.VISIBLE);
        }

        if (nowPlaying != null) {
            nowPlaying.setText("QUEUE EMPTY — CHOOSE A SONG");
        }

        if (suggestionsList == null) return;
        suggestionsList.removeAllViews();

        JSONArray suggestions =
            SongCatalog.getRandomSuggestions(this, 15);

        if (suggestions.length() == 0) {
            TextView empty = makeText(
                "No songs saved in your catalog yet.",
                14, muted, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(12), dp(24), dp(12), dp(24));
            suggestionsList.addView(empty);

            Button search = new Button(this);
            search.setText("SEARCH YOUTUBE");
            search.setAllCaps(false);
            search.setTextColor(white);
            search.setBackground(GlassTheme.neonButton(dp(10)));
            search.setOnClickListener(v -> showDrawer());

            suggestionsList.addView(search,
                new LinearLayout.LayoutParams(-1, dp(48)));
            return;
        }

        for (int i = 0; i < suggestions.length(); i++) {
            JSONObject song = suggestions.optJSONObject(i);
            if (song == null) continue;

            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(7), dp(7), dp(7), dp(7));
            row.setBackground(rounded(panel, 9));

            LinearLayout.LayoutParams rowParams =
                new LinearLayout.LayoutParams(-1, -2);
            rowParams.bottomMargin = dp(7);

            ImageView thumbnail = new ImageView(this);
            thumbnail.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumbnail.setBackground(rounded(bg, 6));

            row.addView(thumbnail,
                new LinearLayout.LayoutParams(dp(112), dp(68)));
            loadThumbnail(thumbnail, song.optString("id"));

            LinearLayout details = new LinearLayout(this);
            details.setOrientation(LinearLayout.VERTICAL);
            details.setPadding(dp(9), 0, dp(5), 0);

            TextView title = makeText(
                song.optString("title", "Unknown song"),
                12, white, true);
            title.setMaxLines(2);
            details.addView(title);

            TextView channel = makeText(
                song.optString("channel", ""),
                10, muted, false);
            channel.setMaxLines(1);
            details.addView(channel);

            row.addView(details,
                new LinearLayout.LayoutParams(0, -2, 1));

            Button play = new Button(this);
            play.setText("PLAY");
            play.setAllCaps(false);
            play.setTextSize(10);
            play.setTextColor(white);
            play.setBackground(GlassTheme.neonButton(dp(9)));
            play.setOnClickListener(v -> playNow(song));

            row.addView(play,
                new LinearLayout.LayoutParams(dp(70), dp(42)));

            suggestionsList.addView(row, rowParams);
        }
    }

    private void hideIdleSuggestions() {
        if (suggestionsContainer != null) {
            suggestionsContainer.setVisibility(View.GONE);
        }
        if (playerContainer != null) {
            playerContainer.setVisibility(View.VISIBLE);
        }
        if (playbackControls != null) {
            playbackControls.setVisibility(View.VISIBLE);
        }
    }

    private void proceedToPlay() {
        cancelSongIntroduction();

        if (queue == null || queue.length() == 0) {
            changingTrack = false;
            showIdleSuggestions();
            return;
        }

        JSONObject current = queue.optJSONObject(0);
        String id = current == null ? "" : current.optString("id", "");

        if (!id.matches("[A-Za-z0-9_-]{11}")) {
            changingTrack = false;
            playNext();
            return;
        }

        hideIdleSuggestions();

        nowPlaying.setText(
            "NOW PLAYING: " + current.optString("title", "Karaoke"));

        if (playerReady) {
            webView.evaluateJavascript(
                "loadNext(" + JSONObject.quote(id) + ");",
                null);
        } else {
            playWhenReady = true;
            loadPlayer(id);
        }

        enterKaraokeFullscreen();
        changingTrack = false;
    }

    /**
     * Cancels any pending song introduction countdown and removes the introduction screen.
     * Safe to call from any thread; uses runOnUiThread for view operations.
     */
    private void cancelSongIntroduction() {
        if (introductionHandler != null && introductionRunnable != null) {
            introductionHandler.removeCallbacks(introductionRunnable);
        }
        if (introductionFrame != null) {
            try {
                if (introductionFrame.getParent() != null) {
                    // Restore to previous content view (the screen layout)
                    setContentView(screen);
                }
            } catch (Exception e) {
                android.util.Log.w("VIDYOUTUOKE", "Failed to restore content view", e);
            }
            introductionFrame = null;
        }
        // Clear references
        songTitleText = null;
        artistNameText = null;
        thumbnailImage = null;
        requesterText = null;
        countdownText = null;
    }

    private void buildInterface() {

        screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.HORIZONTAL);
        screen.setBackground(GlassTheme.background());

        // MAIN PLAYER
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12),dp(10),dp(12),dp(8));
        root.setBackground(GlassTheme.background());

        // Header
        playerHeader = new LinearLayout(this);
        LinearLayout header = playerHeader;
        header.setGravity(Gravity.CENTER_VERTICAL);

        Button back = new Button(this);
        back.setText("BACK");
        back.setAllCaps(false);
        back.setTextSize(10);
        back.setBackground(GlassTheme.glassButton(dp(10), dp(1)));
        back.setTextColor(white);
        back.setOnClickListener(v -> finish());

        header.addView(back,
            new LinearLayout.LayoutParams(dp(68),dp(40)));

        TextView logo = makeText(
            "🎤 VIDYOUTUOKE",19,Color.rgb(225,205,255),true);
        logo.setGravity(Gravity.CENTER);

        header.addView(logo,
            new LinearLayout.LayoutParams(0,dp(40),1));

        Button openDrawer = new Button(this);
        openDrawer.setText("+");
        openDrawer.setTextSize(24);
        openDrawer.setTextColor(white);
        openDrawer.setAllCaps(false);
        openDrawer.setBackground(GlassTheme.neonButton(dp(12)));
        openDrawer.setOnClickListener(v -> showDrawer());

        header.addView(openDrawer,
            new LinearLayout.LayoutParams(dp(54),dp(42)));

        remoteButton = new Button(this);
        remoteButton.setText("REMOTE");
        remoteButton.setAllCaps(false);
        remoteButton.setTextSize(9);
        remoteButton.setBackground(GlassTheme.glassButton(dp(10), dp(1)));
        remoteButton.setTextColor(white);
        remoteButton.setOnClickListener(v -> showRemoteDialog());

        LinearLayout.LayoutParams remoteParams =
            new LinearLayout.LayoutParams(dp(76),dp(42));
        remoteParams.leftMargin = dp(5);
        header.addView(remoteButton, remoteParams);

        root.addView(header);

        // Now playing
        nowPlaying = makeText(
            "NOW PLAYING",14,white,true);

        LinearLayout.LayoutParams titleParams =
            new LinearLayout.LayoutParams(-1,-2);
        titleParams.topMargin = dp(5);
        titleParams.bottomMargin = dp(5);

        root.addView(nowPlaying,titleParams);

        // Idle song suggestions panel
        suggestionsContainer = new LinearLayout(this);
        suggestionsContainer.setOrientation(LinearLayout.VERTICAL);
        suggestionsContainer.setPadding(dp(8), dp(8), dp(8), dp(8));
        suggestionsContainer.setBackground(rounded(bg, 10));

        LinearLayout suggestionsHeader = new LinearLayout(this);
        suggestionsHeader.setGravity(Gravity.CENTER_VERTICAL);

        TextView suggestionsTitle = makeText(
            "🎵 SUGGESTED SONGS", 17, white, true);
        suggestionsHeader.addView(suggestionsTitle,
            new LinearLayout.LayoutParams(0, -2, 1));

        Button refreshSuggestions = new Button(this);
        refreshSuggestions.setText("REFRESH");
        refreshSuggestions.setAllCaps(false);
        refreshSuggestions.setTextSize(10);
        refreshSuggestions.setTextColor(white);
        refreshSuggestions.setBackground(
            GlassTheme.glassButton(dp(9), dp(1)));
        refreshSuggestions.setOnClickListener(
            v -> showIdleSuggestions());

        suggestionsHeader.addView(refreshSuggestions,
            new LinearLayout.LayoutParams(dp(94), dp(40)));

        suggestionsContainer.addView(suggestionsHeader);

        ScrollView suggestionsScroll = new ScrollView(this);
        suggestionsList = new LinearLayout(this);
        suggestionsList.setOrientation(LinearLayout.VERTICAL);
        suggestionsScroll.addView(suggestionsList);

        suggestionsContainer.addView(suggestionsScroll,
            new LinearLayout.LayoutParams(-1, 0, 1));

        suggestionsContainer.setVisibility(View.GONE);
        root.addView(suggestionsContainer,
            new LinearLayout.LayoutParams(-1, 0, 1));

        // YouTube WebView
        webView = new WebView(this);
        webView.setBackgroundColor(Color.BLACK);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setSupportMultipleWindows(false);

        webView.setWebViewClient(new WebViewClient());

        webView.addJavascriptInterface(
            new PlayerBridge(),"AndroidBridge");

        chromeClient = new WebChromeClient() {

            @Override
            public void onShowCustomView(
                View view,CustomViewCallback callback) {

                if (fullscreenView != null) {
                    callback.onCustomViewHidden();
                    return;
                }

                fullscreenView = view;
                fullscreenCallback = callback;

                FrameLayout frame = new FrameLayout(
                    PlayerActivity.this);

                frame.addView(view,
                    new FrameLayout.LayoutParams(-1,-1));

                buildNextSongOverlay(frame, true);

                frame.setBackgroundColor(Color.BLACK);
                setContentView(frame);

                // Use the exact same immersive flags as Queue playback.
                // The YouTube custom-view callback replaces the Activity's
                // content view, so re-apply the full edge-to-edge flags here.
                applyImmersiveSystemUi();

                // Re-apply after the new fullscreen view is attached. This
                // avoids stale system-bar insets on some Android builds.
                frame.post(() -> applyImmersiveSystemUi());
            }

            @Override
            public void onHideCustomView() {
                if (fullscreenView == null) return;

                fullscreenView = null;
                fullscreenQrImage = null;
                nextSongOverlay = null;
                nextSongDetails = null;
                nextSongTitle = null;
                nextSongSinger = null;
                nextSongRequester = null;
                setContentView(screen);
                buildNextSongOverlay(playerContainer, karaokeFullscreen);

                if (karaokeFullscreen) {
                    applyImmersiveSystemUi();
                } else {
                    getWindow().getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_VISIBLE);
                }

                if (fullscreenCallback != null) {
                    fullscreenCallback.onCustomViewHidden();
                    fullscreenCallback = null;
                }
            }
        };

        webView.setWebChromeClient(chromeClient);

        playerContainer = new FrameLayout(this);
        playerContainer.setBackgroundColor(Color.BLACK);
        playerContainer.addView(webView,
            new FrameLayout.LayoutParams(-1, -1));

        buildNextSongOverlay(playerContainer, false);

        root.addView(playerContainer,
            new LinearLayout.LayoutParams(-1, 0, 1));

        // Playback controls
        playbackControls = new LinearLayout(this);
        LinearLayout controls = playbackControls;
        controls.setGravity(Gravity.CENTER);
        controls.setPadding(0,dp(4),0,dp(4));

        Button previous = new Button(this);
        previous.setText("PREVIOUS");
        previous.setAllCaps(false);
        previous.setTextSize(10);
        previous.setTextColor(white);
        previous.setBackground(GlassTheme.glassButton(dp(10), dp(1)));
        previous.setOnClickListener(v -> playPrevious());

        playPauseButton = new Button(this);
        playPauseButton.setText("PLAY");
        playPauseButton.setTextColor(white);
        playPauseButton.setAllCaps(false);
        playPauseButton.setTextSize(14);
        playPauseButton.setBackground(GlassTheme.neonButton(dp(12)));
        playPauseButton.setOnClickListener(v -> togglePlayback());

        Button next = new Button(this);
        next.setText("PLAY NEXT");
        next.setAllCaps(false);
        next.setTextSize(10);
        next.setTextColor(white);
        next.setBackground(GlassTheme.glassButton(dp(10), dp(1)));
        next.setOnClickListener(v -> playNext());

        controls.addView(previous,
            new LinearLayout.LayoutParams(0,dp(46),1));

        LinearLayout.LayoutParams playParams =
            new LinearLayout.LayoutParams(0,dp(46),1.2f);
        playParams.leftMargin = dp(5);
        playParams.rightMargin = dp(5);

        controls.addView(playPauseButton,playParams);

        controls.addView(next,
            new LinearLayout.LayoutParams(0,dp(46),1));

        root.addView(controls);

        // Main screen
        screen.addView(root,new LinearLayout.LayoutParams(
            0,-1,1));

        // Draggable divider between player and drawer
        TextView grip = makeText("⋮",24,muted,true);
        grip.setGravity(Gravity.CENTER);
        grip.setBackground(rounded(panel,8));

        drawerHandle = grip;
        drawerHandle.setVisibility(View.GONE);

        drawerHandle.setOnTouchListener((v,event) -> {
            if (event.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                return true;
            }

            if (event.getAction() == android.view.MotionEvent.ACTION_MOVE) {
                int[] location = new int[2];
                screen.getLocationOnScreen(location);

                int totalWidth = screen.getWidth();
                int localX = (int)(event.getRawX() - location[0]);

                int desiredWidth =
                    totalWidth - localX - dp(8);

                int minWidth = (int)(totalWidth * 0.28f);
                int maxWidth = (int)(totalWidth * 0.65f);

                desiredWidth = Math.max(minWidth,
                    Math.min(maxWidth,desiredWidth));

                setDrawerWidth(desiredWidth);
                return true;
            }

            return true;
        });

        // LEFT DRAWER
        drawerPanel = new LinearLayout(this);
        drawerPanel.setOrientation(LinearLayout.VERTICAL);
        drawerPanel.setPadding(
            dp(12),dp(12),dp(12),dp(12));
        drawerPanel.setBackground(GlassTheme.glassPanel(dp(16), dp(1)));
        drawerPanel.setElevation(dp(18));
        drawerPanel.setVisibility(View.GONE);

        // Drawer header
        LinearLayout drawerHeader = new LinearLayout(this);
        drawerHeader.setGravity(Gravity.CENTER_VERTICAL);

        TextView drawerTitle = makeText(
            "QUEUE & SEARCH",16,white,true);

        drawerHeader.addView(drawerTitle,
            new LinearLayout.LayoutParams(0,dp(42),1));

        Button close = new Button(this);
        close.setText("X");
        close.setTextColor(white);
        close.setAllCaps(false);
        close.setBackground(GlassTheme.glassButton(dp(9), dp(1)));
        close.setOnClickListener(v -> hideDrawer());

        drawerHeader.addView(close,
            new LinearLayout.LayoutParams(dp(48),dp(42)));

        drawerPanel.addView(drawerHeader);

        // Search field
        searchInput = new EditText(this);
        searchInput.setSingleLine(true);
        searchInput.setTextColor(white);
        searchInput.setHintTextColor(muted);
        searchInput.setHint("Search karaoke song...");
        searchInput.setTextSize(14);
        searchInput.setInputType(
            InputType.TYPE_CLASS_TEXT);
        searchInput.setImeOptions(
            EditorInfo.IME_ACTION_SEARCH);
        searchInput.setPadding(
            dp(12),0,dp(12),0);
        searchInput.setBackground(GlassTheme.glassPanel(dp(10), dp(1)));

        LinearLayout.LayoutParams inputParams =
            new LinearLayout.LayoutParams(-1,dp(48));
        inputParams.topMargin = dp(8);

        drawerPanel.addView(searchInput,inputParams);

        // Enter key starts search
        searchInput.setOnEditorActionListener(
            (v,actionId,event) -> {

                boolean enter =
                    actionId == EditorInfo.IME_ACTION_SEARCH ||
                    (event != null &&
                     event.getKeyCode() == KeyEvent.KEYCODE_ENTER &&
                     event.getAction() == KeyEvent.ACTION_DOWN);

                if (enter) {
                    String q = searchInput.getText()
                        .toString().trim();

                    if (!q.isEmpty()) {
                        hideKeyboard();
                        searchVideos(q);
                    }

                    return true;
                }

                return false;
            });

        searchButton = new Button(this);
        searchButton.setText("SEARCH");
        searchButton.setAllCaps(false);
        searchButton.setTextSize(11);
        searchButton.setBackground(GlassTheme.neonButton(dp(10)));
        searchButton.setTextColor(white);
        searchButton.setOnClickListener(v -> {
            String q = searchInput.getText()
                .toString().trim();

            if (!q.isEmpty()) {
                hideKeyboard();
                searchVideos(q);
            }
        });

        drawerPanel.addView(searchButton,
            new LinearLayout.LayoutParams(-1,dp(42)));

        refreshSearchButton = new Button(this);
        refreshSearchButton.setText("FORCE REFRESH FROM YOUTUBE");
        refreshSearchButton.setAllCaps(false);
        refreshSearchButton.setTextSize(10);
        refreshSearchButton.setTextColor(muted);
        refreshSearchButton.setBackground(GlassTheme.glassButton(dp(9), dp(1)));

        drawerPanel.addView(refreshSearchButton,
            new LinearLayout.LayoutParams(-1,dp(38)));

        refreshSearchButton.setOnClickListener(v -> {
            String q = searchInput.getText().toString().trim();
            if (!q.isEmpty()) {
                hideKeyboard();
                searchVideos(q, true);
            }
        });

        // List heading and return button
        LinearLayout listHeader = new LinearLayout(this);
        listHeader.setGravity(Gravity.CENTER_VERTICAL);

        queueStatus = makeText(
            "UP NEXT",13,white,true);

        listHeader.addView(queueStatus,
            new LinearLayout.LayoutParams(0,dp(42),1));

        Button backToQueue = new Button(this);
        backToQueue.setText("BACK TO QUEUE");
        backToQueue.setAllCaps(false);
        backToQueue.setTextSize(9);
        backToQueue.setBackground(GlassTheme.glassButton(dp(9), dp(1)));
        backToQueue.setTextColor(white);
        backToQueue.setOnClickListener(v -> {
            showingSearchResults = false;
            renderQueue();
        });

        listHeader.addView(backToQueue,
            new LinearLayout.LayoutParams(-2,dp(38)));

        drawerPanel.addView(listHeader);

        searchStatus = makeText(
            "",11,muted,false);
        drawerPanel.addView(searchStatus);

        // Shared list area: queue OR search results
        ScrollView scroll = new ScrollView(this);

        queueList = new LinearLayout(this);
        queueList.setOrientation(LinearLayout.VERTICAL);

        scroll.addView(queueList);

        drawerPanel.addView(scroll,
            new LinearLayout.LayoutParams(-1,0,1));

        LinearLayout.LayoutParams handleParams =
            new LinearLayout.LayoutParams(dp(16),-1);

        screen.addView(drawerHandle,handleParams);

        LinearLayout.LayoutParams drawerParams =
            new LinearLayout.LayoutParams(0,-1);

        screen.addView(drawerPanel,drawerParams);
        setContentView(screen);
        if (uiProfile != null && uiProfile.isTelevision()) {
            GlassTheme.applyFocusToTree(screen, true);
        }
    }

    private void showDrawer() {
        drawerPanel.setVisibility(View.VISIBLE);
        drawerHandle.setVisibility(View.VISIBLE);

        int totalWidth = screen.getWidth();

        if (totalWidth <= 0) {
            totalWidth =
                getResources().getDisplayMetrics().widthPixels;
        }

        setDrawerWidth((int)(totalWidth * 0.38f));

        if (!showingSearchResults) {
            renderQueue();
        }
    }

    private void setDrawerWidth(int width) {
        LinearLayout.LayoutParams params =
            (LinearLayout.LayoutParams)drawerPanel.getLayoutParams();

        params.width = width;
        drawerPanel.setLayoutParams(params);
        screen.requestLayout();
    }

    private void hideDrawer() {
        LinearLayout.LayoutParams params =
            (LinearLayout.LayoutParams)drawerPanel.getLayoutParams();

        params.width = 0;
        drawerPanel.setLayoutParams(params);

        drawerPanel.setVisibility(View.GONE);
        drawerHandle.setVisibility(View.GONE);

        screen.requestLayout();
        hideKeyboard();
    }

    private void hideKeyboard() {
        try {
            InputMethodManager imm =
                (InputMethodManager)getSystemService(
                    Context.INPUT_METHOD_SERVICE);

            imm.hideSoftInputFromWindow(
                searchInput.getWindowToken(),0);
        } catch (Exception ignored) {}
    }

    // LOCAL WI-FI REMOTE SERVER

    private void startWebRemoteServer() {
        webRemoteServer = WebRemoteServer.getOrCreate(new WebRemoteServer.Listener() {
            @Override
            public JSONObject getState() {
                JSONObject state = new JSONObject();
                try {
                    JSONArray snapshot = new JSONArray(queue == null ? "[]" : queue.toString());
                    state.put("type", "STATE");
                    state.put("playing", isPlaying);
                    state.put("queue", snapshot);
                    state.put("current", snapshot.length() > 0 ? snapshot.optJSONObject(0) : JSONObject.NULL);
                } catch (Exception ignored) {}
                return state;
            }

            @Override
            public JSONArray search(String query) {
                final JSONArray[] result = {new JSONArray()};
                final boolean[] completed = {false};
                final Object lock = new Object();
                searchSmartSongs(query, new SmartSearchCallback() {
                    @Override public void onResults(JSONArray songs) {
                        synchronized (lock) {
                            result[0] = songs == null ? new JSONArray() : songs;
                            completed[0] = true;
                            lock.notifyAll();
                        }
                    }
                    @Override public void onError(String message) {
                        synchronized (lock) {
                            try {
                                result[0] = new JSONArray().put(
                                    new JSONObject().put("_searchError", message));
                            } catch (Exception ignored) {}
                            completed[0] = true;
                            lock.notifyAll();
                        }
                    }
                });
                synchronized (lock) {
                    try {
                        long deadline = System.currentTimeMillis() + 25000;
                        while (!completed[0]) {
                            long remaining = deadline - System.currentTimeMillis();
                            if (remaining <= 0) break;
                            lock.wait(remaining);
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
                return result[0];
            }

            @Override
            public boolean reserve(String guestName, JSONObject song) {
                final boolean[] result = {false};
                final Object lock = new Object();
                runOnUiThread(() -> {
                    result[0] = addSongToQueue(song, guestName);
                    synchronized (lock) { lock.notifyAll(); }
                });
                synchronized (lock) {
                    try { lock.wait(5000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                }
                return result[0];
            }

            @Override
            public void control(String action) {
                runOnUiThread(() -> {
                    if ("NEXT".equals(action)) playNext();
                    else if ("PLAY_PAUSE".equals(action)) togglePlayback();
                });
            }

            @Override
            public boolean playSound(String guestName, String soundId, float volume) {
                DjSoundbox box = djSoundbox;
                return box != null && box.play(soundId, volume);
            }
        });
        webRemoteServer.start();
    }

    private void showRemoteDialog() {
        String ip = WebRemoteServer.getWifiIpAddress(this);
        String remoteUrl = "http://" + ip + ":" + WebRemoteServer.PORT + "/";
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(10), dp(18), dp(4));
        content.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView heading = makeText(
            "SCAN TO OPEN WEB REMOTE", 14, white, true);
        heading.setGravity(Gravity.CENTER);
        content.addView(heading, new LinearLayout.LayoutParams(-1, -2));

        ImageView qrImage = new ImageView(this);
        qrImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        qrImage.setBackground(GlassTheme.glassPanel(dp(12), dp(1)));
        qrImage.setPadding(dp(8), dp(8), dp(8), dp(8));
        LinearLayout.LayoutParams qrParams =
            new LinearLayout.LayoutParams(dp(236), dp(236));
        qrParams.topMargin = dp(12);
        qrParams.bottomMargin = dp(10);
        content.addView(qrImage, qrParams);

        TextView urlText = makeText(remoteUrl, 12, Color.rgb(220,210,255), false);
        urlText.setGravity(Gravity.CENTER);
        urlText.setTextIsSelectable(true);
        content.addView(urlText, new LinearLayout.LayoutParams(-1, -2));

        TextView instructions = makeText(
            "Guest scans the QR, enters a display name, then taps JOIN SESSION.\n"
            + "Up to 10 guests · same Wi-Fi network",
            11, muted, false);
        instructions.setGravity(Gravity.CENTER);
        instructions.setPadding(0, dp(10), 0, dp(8));
        content.addView(instructions, new LinearLayout.LayoutParams(-1, -2));

        android.app.AlertDialog dialog =
            new android.app.AlertDialog.Builder(this)
                .setTitle("VIDYOUTUOKE REMOTE")
                .setView(content)
                .setPositiveButton("CLOSE", null)
                .setNeutralButton("COPY LINK", (d, which) -> {
                    android.content.ClipboardManager clipboard =
                        (android.content.ClipboardManager)
                            getSystemService(Context.CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(
                            android.content.ClipData.newPlainText(
                                "VIDYOUTUOKE Web Remote", remoteUrl));
                        Toast.makeText(this, "Remote link copied.",
                            Toast.LENGTH_SHORT).show();
                    }
                })
                .create();
        dialog.show();

        // Generate the QR image off the UI thread. Only the local Web Remote
        // address is sent to the QR image service; no guest or API credentials.
        new Thread(() -> {
            HttpURLConnection connection = null;
            Bitmap bitmap = null;
            try {
                String qrEndpoint =
                    "https://api.qrserver.com/v1/create-qr-code/?size=320x320&margin=10&data="
                    + URLEncoder.encode(remoteUrl, "UTF-8");
                connection = (HttpURLConnection)
                    new URL(qrEndpoint).openConnection();
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(15000);
                connection.setRequestMethod("GET");
                try (InputStream stream = connection.getInputStream()) {
                    bitmap = BitmapFactory.decodeStream(stream);
                }
            } catch (Exception e) {
                android.util.Log.w("VIDYOUTUOKE", "QR generation failed", e);
            } finally {
                if (connection != null) connection.disconnect();
            }
            final Bitmap qr = bitmap;
            runOnUiThread(() -> {
                if (qr != null && dialog.isShowing()) {
                    qrImage.setImageBitmap(qr);
                } else if (dialog.isShowing()) {
                    instructions.setText(
                        "QR could not load. Connect to the same Wi-Fi and open the link above.\n"
                        + "Up to 10 guests · same Wi-Fi network");
                }
            });
        }, "VIDYOUTUOKE-QR").start();
    }

    private interface SmartSearchCallback {
        void onResults(JSONArray songs);
        void onError(String message);
    }

    // Shared smart search engine for Web Remote guests.
    // All YouTube API requests are made by the Host; the API key never leaves it.
    private void searchSmartSongs(String query, SmartSearchCallback callback) {
        String cleanQuery = query == null ? "" : query.trim();
        if (cleanQuery.isEmpty()) {
            callback.onResults(new JSONArray());
            return;
        }

        SongCatalog.rememberSearch(this, cleanQuery);

        JSONArray cached = SongCatalog.getCachedResults(this, cleanQuery);
        if (cached != null) {
            callback.onResults(SongCatalog.mergeCatalogSongs(
                this, cleanQuery, cached, 15));
            return;
        }

        String apiKey = prefs().getString("youtube_api_key", "");
        if (apiKey.isEmpty()) {
            JSONArray local = SongCatalog.searchCatalog(this, cleanQuery, 15);
            if (local.length() > 0) callback.onResults(local);
            else callback.onError("YouTube API key is missing on Host. Add it in Host Settings.");
            return;
        }

        new Thread(() -> {
            HttpURLConnection connection = null;
            try {
                String smartQuery = cleanQuery
                    + " karaoke OR instrumental OR minus one OR sing along";
                String params = "part=snippet&type=video"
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
                BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream, "UTF-8"));
                StringBuilder response = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) response.append(line);
                reader.close();

                if (code < 200 || code >= 300) {
                    throw new Exception("YouTube HTTP " + code + ": " + response);
                }

                JSONObject data = new JSONObject(response.toString());
                JSONArray items = data.optJSONArray("items");
                JSONArray matches = new JSONArray();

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

                        String thumbnailUrl = "";
                        JSONObject thumbs = snippet.optJSONObject("thumbnails");
                        if (thumbs != null) {
                            JSONObject medium = thumbs.optJSONObject("medium");
                            if (medium != null) thumbnailUrl = medium.optString("url");
                        }

                        JSONObject song = new JSONObject();
                        song.put("id", videoId);
                        song.put("title", title);
                        song.put("channel", channel);
                        song.put("description", description);
                        song.put("thumbnail", thumbnailUrl);
                        matches.put(song);
                    }
                }

                matches = SongCatalog.mergeCatalogSongs(
                    this, cleanQuery, matches, 15);
                SongCatalog.cacheResults(this, cleanQuery, matches);
                callback.onResults(matches);
            } catch (Exception e) {
                String detail = e.getMessage();
                if (detail == null || detail.trim().isEmpty()) {
                    detail = "No exception message available";
                }
                callback.onError("Search failed (" +
                    e.getClass().getSimpleName() + "): " + detail);
            } finally {
                if (connection != null) connection.disconnect();
            }
        }, "VIDYOUTUOKE-SmartSearch").start();
    }

    // YOUTUBE PLAYER
    private void loadPlayer(String videoId) {
        if (videoId == null ||
            !videoId.matches("[A-Za-z0-9_-]{11}")) return;

        JSONObject current = queue.optJSONObject(0);

        if (current != null) {
            nowPlaying.setText(
                "NOW PLAYING: " +
                current.optString("title","Karaoke"));
        }

        playerReady = false;
        isPlaying = false;
        updatePlayButton();

        String html =
            "<!DOCTYPE html><html><head>" +
            "<meta name='viewport' content='width=device-width," +
            "initial-scale=1,maximum-scale=1,user-scalable=no'>" +
            "<style>" +
            "html,body{margin:0;padding:0;width:100%;" +
            "height:100%;background:#000;overflow:hidden;}" +
            "#player{position:absolute;inset:0;width:100%;" +
            "height:100%;}" +
            "</style></head><body>" +
            "<div id='player'></div>" +
            "<script>" +
            "var tag=document.createElement('script');" +
            "tag.src='https://www.youtube.com/iframe_api';" +
            "document.head.appendChild(tag);" +
            "var player;" +
            "function onYouTubeIframeAPIReady(){" +
            "player=new YT.Player('player',{" +
            "height:'100%',width:'100%'," +
            "videoId:'" + videoId + "'," +
            "playerVars:{autoplay:1,controls:1,fs:1," +
            "playsinline:1,rel:0,enablejsapi:1," +
            "origin:'https://com.vidyoutuoke.app'}," +
            "events:{" +
            "'onReady':function(e){" +
            "AndroidBridge.onPlayerReady();" +
            "}," +
            "'onStateChange':function(e){" +
            "AndroidBridge.onPlayerStateChanged(e.data);" +
            "if(e.data===0){" +
            "AndroidBridge.onVideoEnded();" +
            "}" +
            "}" +
            "}" +
            "});}" +
            "function playCurrent(){if(player)player.playVideo();}" +
            "function pauseCurrent(){if(player)player.pauseVideo();}" +
            "function loadNext(id){if(player)player.loadVideoById(id);}" +
            "</script></body></html>";

        webView.loadDataWithBaseURL(
            "https://com.vidyoutuoke.app/",
            html,"text/html","UTF-8",null);
    }

    public class PlayerBridge {

        @JavascriptInterface
        public void onPlayerReady() {
            runOnUiThread(() -> {
                playerReady = true;
                updatePlayButton();

                if (playWhenReady) {
                    playWhenReady = false;
                    webView.evaluateJavascript("playCurrent();",null);
                }
            });
        }

        @JavascriptInterface
        public void onPlayerStateChanged(int state) {
            runOnUiThread(() -> {
                if (state == 1) {
                    isPlaying = true;

                    JSONObject current =
                        queue == null ? null : queue.optJSONObject(0);

                    if (current != null) {
                        String videoId = current.optString("id");

                        if (videoId.matches("[A-Za-z0-9_-]{11}") &&
                            !videoId.equals(lastRecordedVideoId)) {
                            SongCatalog.markPlayed(
                                PlayerActivity.this, current);
                            lastRecordedVideoId = videoId;
                        }
                    }
                }
                if (state == 2 || state == 0) isPlaying = false;
                updatePlayButton();

            });
        }

        @JavascriptInterface
        public void onVideoEnded() {
            runOnUiThread(() -> playNext());
        }
    }

    private void updatePlayButton() {
        if (playPauseButton == null) return;
        playPauseButton.setText(isPlaying ? "PAUSE" : "PLAY");
    }

    private void togglePlayback() {
        if (!playerReady) {
            Toast.makeText(this,
                "Player is still loading.",
                Toast.LENGTH_SHORT).show();
            return;
        }

        if (isPlaying) {
            webView.evaluateJavascript("pauseCurrent();",null);
        } else {
            webView.evaluateJavascript("playCurrent();",null);
        }
    }

    private void playPrevious() {
        Toast.makeText(this,
            "Use YouTube seek controls to replay the current song.",
            Toast.LENGTH_SHORT).show();
    }

    private void playNext() {
        if (changingTrack) return;
        changingTrack = true;

        if (queue == null) queue = new JSONArray();

        // Remove the song that just finished.
        if (queue.length() > 0) queue.remove(0);

        // Skip invalid queue entries safely.
        while (queue.length() > 0) {
            JSONObject candidate = queue.optJSONObject(0);
            String candidateId = candidate == null
                ? "" : candidate.optString("id", "");

            if (candidateId.matches("[A-Za-z0-9_-]{11}")) break;
            queue.remove(0);
        }

        updateNextSongOverlay();
        saveQueue();

        if (queue.length() == 0) {
            nowPlaying.setText("QUEUE FINISHED");
            queueList.removeAllViews();
            queueStatus.setText("NO MORE SONGS");
            isPlaying = false;
            updatePlayButton();
            showingSearchResults = false;
            changingTrack = false;
            SongCatalog.clearSessionHistory(this);
            showIdleSuggestions();
            return;
        }

        JSONObject next = queue.optJSONObject(0);
        nowPlaying.setText(
            "UP NEXT: " + next.optString("title", "Karaoke"));

        if (!showingSearchResults) renderQueue();

        // Start the next queued song immediately.
        proceedToPlay();
    }



    private void clearUpcoming() {
        if (queue.length() <= 1) {
            Toast.makeText(this,
                "No upcoming songs.",
                Toast.LENGTH_SHORT).show();
            return;
        }

        JSONObject current = queue.optJSONObject(0);
        JSONArray updated = new JSONArray();
        updated.put(current);

        queue = updated;
        updateNextSongOverlay();
        saveQueue();

        if (!showingSearchResults) renderQueue();

    }


    // Load YouTube thumbnail without using Data API quota
    private void loadThumbnail(ImageView target,String videoId) {
        if (videoId == null ||
            !videoId.matches("[A-Za-z0-9_-]{11}")) return;

        String imageUrl =
            "https://i.ytimg.com/vi/" + videoId + "/mqdefault.jpg";

        target.setTag(imageUrl);

        new Thread(() -> {
            HttpURLConnection connection = null;
            Bitmap bitmap = null;

            try {
                URL url = new URL(imageUrl);
                connection = (HttpURLConnection)url.openConnection();
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(12000);
                connection.setRequestMethod("GET");

                try (InputStream stream = connection.getInputStream()) {
                    bitmap = BitmapFactory.decodeStream(stream);
                }
            } catch (Exception ignored) {
            } finally {
                if (connection != null) connection.disconnect();
            }

            final Bitmap result = bitmap;

            if (result != null) {
                runOnUiThread(() -> {
                    if (imageUrl.equals(target.getTag())) {
                        target.setImageBitmap(result);
                    }
                });
            }
        }).start();
    }

    // Immediately replace current song while preserving upcoming songs
    private void playNow(JSONObject song) {
        String id = song.optString("id");

        if (!id.matches("[A-Za-z0-9_-]{11}")) return;

        if (changingTrack) return;
        changingTrack = true;

        JSONArray saved = loadSavedQueue();
        JSONArray updated = new JSONArray();

        // Selected song becomes the new current song
        updated.put(song);

        // Remove old current song, preserve other upcoming songs
        for (int i=1;i<saved.length();i++) {
            JSONObject item = saved.optJSONObject(i);

            if (item == null) continue;
            if (id.equals(item.optString("id"))) continue;

            updated.put(item);
        }

        queue = updated;
        hideIdleSuggestions();
        updateNextSongOverlay();
        SongCatalog.rememberSong(this, song);
        saveQueue();

        nowPlaying.setText(
            "NOW PLAYING: " + song.optString("title"));

        if (playerReady) {
            webView.evaluateJavascript(
                "loadNext(" + JSONObject.quote(id) + ");",
                null);
        } else {
            playWhenReady = true;
            loadPlayer(id);
        }

        enterKaraokeFullscreen();

        if (!showingSearchResults) renderQueue();

        Toast.makeText(this,
            "Playing now!",
            Toast.LENGTH_SHORT).show();

        changingTrack = false;
    }

    private void renderQueue() {
        updateNextSongOverlay();
        showingSearchResults = false;
        queueList.removeAllViews();

        int upcoming = Math.max(0,queue.length()-1);
        queueStatus.setText("UP NEXT (" + upcoming + ")");
        searchStatus.setText("Your upcoming songs");

        for (int i=1;i<queue.length();i++) {
            final int index = i;
            JSONObject item = queue.optJSONObject(i);

            if (item == null) continue;

            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(6),dp(5),dp(5),dp(5));
            row.setBackground(rounded(bg,8));

            ImageView thumbnail = new ImageView(this);
            thumbnail.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumbnail.setBackground(rounded(panel,6));

            row.addView(thumbnail,
                new LinearLayout.LayoutParams(dp(76),dp(48)));

            loadThumbnail(thumbnail,item.optString("id"));

            TextView name = makeText(
                item.optString("title"),11,white,true);
            name.setMaxLines(2);
            name.setPadding(dp(7),0,dp(3),0);

            row.addView(name,
                new LinearLayout.LayoutParams(0,dp(48),1));

            Button remove = new Button(this);
            remove.setText("REMOVE");
            remove.setAllCaps(false);
            remove.setTextSize(8);

            remove.setOnClickListener(v -> {
                JSONArray updated = new JSONArray();

                for (int j=0;j<queue.length();j++) {
                    if (j != index) {
                        updated.put(queue.optJSONObject(j));
                    }
                }

                queue = updated;
                saveQueue();
                renderQueue();

            });

            row.addView(remove,
                new LinearLayout.LayoutParams(dp(72),dp(38)));

            LinearLayout.LayoutParams rowParams =
                new LinearLayout.LayoutParams(-1,-2);
            rowParams.bottomMargin = dp(5);

            queueList.addView(row,rowParams);
        }
    }

    private void saveQueue() {
        prefs().edit()
            .putString("song_queue",queue.toString())
            .apply();
    }

    // YOUTUBE SEARCH
    private void searchVideos(String query) {
        searchVideos(query, false);
    }

    private void searchVideos(String query, boolean forceRefresh) {
        String cleanQuery = query == null ? "" : query.trim();
        if (cleanQuery.isEmpty()) return;

        showingSearchResults = true;
        queueList.removeAllViews();
        queueStatus.setText("SEARCH RESULTS");
        searchStatus.setText("Checking saved songs...");

        searchButton.setEnabled(false);
        searchButton.setText("SEARCHING...");
        if (refreshSearchButton != null) {
            refreshSearchButton.setEnabled(false);
        }

        SongCatalog.rememberSearch(this, cleanQuery);

        if (!forceRefresh) {
            JSONArray cached =
                SongCatalog.getCachedResults(this, cleanQuery);

            if (cached != null) {
                displaySearchResults(
                    SongCatalog.toYouTubeItems(cached),
                    cleanQuery,
                    false
                );

                searchButton.setEnabled(true);
                searchButton.setText("SEARCH");
                if (refreshSearchButton != null) {
                    refreshSearchButton.setEnabled(true);
                }
                return;
            }
        }

        String apiKey = prefs().getString("youtube_api_key","");

        if (apiKey.isEmpty()) {
            searchStatus.setText("YouTube API key is missing.");
            searchButton.setEnabled(true);
            searchButton.setText("SEARCH");
            if (refreshSearchButton != null) {
                refreshSearchButton.setEnabled(true);
            }
            return;
        }

        searchStatus.setText(
            forceRefresh
                ? "Refreshing from YouTube..."
                : "Searching YouTube..."
        );

        new Thread(() -> {
            HttpURLConnection connection = null;

            try {
                String smartQuery =
                    cleanQuery +
                    " karaoke OR instrumental OR minus one OR sing along";

                String params =
                    "part=snippet&type=video" +
                    "&videoEmbeddable=true&maxResults=15" +
                    "&order=relevance&q=" +
                    URLEncoder.encode(smartQuery,"UTF-8") +
                    "&key=" +
                    URLEncoder.encode(apiKey,"UTF-8");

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
                    displaySearchResults(items, cleanQuery, true));

            } catch (Exception e) {
                runOnUiThread(() ->
                    searchStatus.setText(
                        "Search failed: " + e.getMessage()));
            } finally {
                if (connection != null) connection.disconnect();

                runOnUiThread(() -> {
                    searchButton.setEnabled(true);
                    searchButton.setText("SEARCH");
                    if (refreshSearchButton != null) {
                        refreshSearchButton.setEnabled(true);
                    }
                });
            }
        }).start();
    }

    private boolean hasKaraokeKeyword(
        String title,String description) {

        String value =
            (title + " " + description).toLowerCase();

        return value.contains("karaoke") ||
               value.contains("instrumental") ||
               value.contains("minus one") ||
               value.contains("sing along");
    }

    private void displaySearchResults(
            JSONArray items, String query, boolean saveToCache) {

        items = SongCatalog.mergeCatalogItems(
            this, query, items, 15);

        queueList.removeAllViews();

        JSONArray cachedSongs = new JSONArray();

        if (items == null || items.length() == 0) {
            if (saveToCache) {
                SongCatalog.cacheResults(this, query, cachedSongs);
            }
            searchStatus.setText("No results found.");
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
                String description =
                    snippet.optString("description");
                String channel =
                    snippet.optString("channelTitle");

                if (!videoId.matches("[A-Za-z0-9_-]{11}")) {
                    continue;
                }

                if (!hasKaraokeKeyword(title,description)) {
                    continue;
                }

                String thumbnailUrl = "";
                JSONObject thumbs = snippet.optJSONObject("thumbnails");

                if (thumbs != null) {
                    JSONObject medium = thumbs.optJSONObject("medium");
                    if (medium != null) {
                        thumbnailUrl = medium.optString("url");
                    }
                }

                JSONObject song = new JSONObject();
                song.put("id",videoId);
                song.put("title",title);
                song.put("channel",channel);
                song.put("description",description);
                song.put("thumbnail",thumbnailUrl);

                cachedSongs.put(song);
                addSearchResult(song);
                count++;

            } catch (Exception ignored) {
            }
        }

        if (saveToCache) {
            SongCatalog.cacheResults(this, query, cachedSongs);
        }

        searchStatus.setText(
            count + " karaoke matches found.");
    }

    private void addSearchResult(JSONObject song) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(7),dp(7),dp(7),dp(7));
        card.setBackground(rounded(bg,9));

        ImageView thumbnail = new ImageView(this);
        thumbnail.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumbnail.setBackground(rounded(panel,6));

        card.addView(thumbnail,
            new LinearLayout.LayoutParams(-1,dp(88)));

        loadThumbnail(thumbnail,song.optString("id"));

        TextView title = makeText(
            song.optString("title"),12,white,true);
        title.setMaxLines(2);

        LinearLayout.LayoutParams titleParams =
            new LinearLayout.LayoutParams(-1,-2);
        titleParams.topMargin = dp(5);
        card.addView(title,titleParams);

        TextView channel = makeText(
            song.optString("channel"),10,muted,false);
        card.addView(channel);

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER);
        actions.setOrientation(LinearLayout.HORIZONTAL);

        Button play = new Button(this);
        play.setText("PLAY NOW");
        play.setAllCaps(false);
        play.setTextSize(9);
        play.setTextColor(white);
        play.setTextColor(white);
        play.setBackground(GlassTheme.neonButton(dp(8)));

        play.setOnClickListener(v -> playNow(song));

        Button reserve = new Button(this);
        reserve.setText("RESERVE");
        reserve.setAllCaps(false);
        reserve.setTextSize(9);
        reserve.setTextColor(white);
        reserve.setTextColor(white);
        reserve.setBackground(GlassTheme.glassButton(dp(8), dp(1)));

        reserve.setOnClickListener(v -> {
            boolean added = addSongToQueue(song);

            if (added) {
                reserve.setText("RESERVED");
                reserve.setEnabled(false);
            }
        });

        LinearLayout.LayoutParams actionParams =
            new LinearLayout.LayoutParams(0,dp(38),1);
        actionParams.leftMargin = dp(2);
        actionParams.rightMargin = dp(2);

        actions.addView(play,actionParams);
        actions.addView(reserve,actionParams);

        LinearLayout.LayoutParams actionsParams =
            new LinearLayout.LayoutParams(-1,-2);
        actionsParams.topMargin = dp(5);

        card.addView(actions,actionsParams);

        LinearLayout.LayoutParams cardParams =
            new LinearLayout.LayoutParams(-1,-2);
        cardParams.bottomMargin = dp(7);

        queueList.addView(card,cardParams);
    }



    private boolean addSongToQueue(JSONObject song) {
        return addSongToQueue(song, "");
    }

    private boolean addSongToQueue(JSONObject song, String requestedBy) {
        JSONArray updated = loadSavedQueue();
        boolean wasEmpty = updated.length() == 0;

        String id = song.optString("id");

        for (int i=0;i<updated.length();i++) {
            JSONObject existing = updated.optJSONObject(i);

            if (existing != null &&
                id.equals(existing.optString("id"))) {

                Toast.makeText(this,
                    "Song already in queue.",
                    Toast.LENGTH_SHORT).show();
                return false;
            }
        }

        try {
            JSONObject queuedSong = new JSONObject(song.toString());
            if (requestedBy != null && !requestedBy.trim().isEmpty()) {
                queuedSong.put("requestedBy", requestedBy.trim());
            }
            updated.put(queuedSong);
        } catch (Exception e) {
            updated.put(song);
        }
        queue = updated;
        updateNextSongOverlay();

        SongCatalog.markQueued(this, song);
        saveQueue();

        // Start immediately if a reservation arrives while idle.
        if (wasEmpty) {
            showingSearchResults = false;
            proceedToPlay();
        } else if (!showingSearchResults) {
            renderQueue();
        }

        Toast.makeText(this,
            "Added to queue!",
            Toast.LENGTH_SHORT).show();

        return true;
    }

    private JSONArray loadSavedQueue() {
        try {
            return new JSONArray(
                prefs().getString("song_queue","[]"));
        } catch (Exception e) {
            return queue == null ? new JSONArray() : queue;
        }
    }

    @Override
    public void onBackPressed() {
        if (fullscreenView != null) {
            chromeClient.onHideCustomView();
        } else if (karaokeFullscreen) {
            exitKaraokeFullscreen();
        } else if (drawerPanel != null &&
                   drawerPanel.getVisibility() == View.VISIBLE) {
            hideDrawer();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        // Configuration changes handled in the manifest do not recreate this
        // Activity. If another configuration does recreate it, do not treat
        // that lifecycle transition as the end of the karaoke session.
        if (!isChangingConfigurations()) {
            SongCatalog.clearSessionHistory(this);
        }

        if (webRemoteServer != null) {
            webRemoteServer.setListener(null);
            webRemoteServer = null;
        }

        if (djSoundbox != null) {
            djSoundbox.release();
            djSoundbox = null;
        }

        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
            webView = null;
        }

        getWindow().clearFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        super.onDestroy();
    }
}
