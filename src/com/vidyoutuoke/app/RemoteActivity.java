package com.vidyoutuoke.app;

import android.app.Activity;
import android.os.Bundle;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.*;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.net.InetSocketAddress;

public class RemoteActivity extends Activity {

    private EditText ipInput, portInput, pinInput, searchInput;
    private TextView status, currentSong, queueStatus;
    private LinearLayout results, queueList, historyList;
    private LinearLayout suggestions;
    private Button queueToggleButton;
    private boolean queueExpanded = false;
    private String lastRecommendationKey = "";
    private JSONArray currentQueue = new JSONArray();
    private JSONArray sessionHistory = new JSONArray();
    private JSONArray lastSearchResults;
    private Runnable suggestionTask;
    private Button connectButton;
    private LinearLayout connectionPanel;
    private UiProfile uiProfile;

    private volatile boolean connected = false;
    private volatile PrintWriter writer;
    private Socket socket;

    private final Handler handler =
        new Handler(Looper.getMainLooper());

    private final int bg = Color.rgb(12,10,38);
    private final int panel = Color.argb(150,42,48,105);
    private final int accent = Color.rgb(183,74,255);
    private final int queueGreen = Color.rgb(0,190,155);
    private final int queuedColor = Color.rgb(0,120,115);
    private final int white = Color.WHITE;
    private final int muted = Color.rgb(190,190,220);

    private int dp(int value) {
        return uiProfile != null
            ? uiProfile.dp(value)
            : (int)(value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable rounded(int color,int radius) {
        GradientDrawable d = new GradientDrawable();
        if (color == accent) return GlassTheme.neonButton(dp(radius));
        if (color == bg) return GlassTheme.glassButton(dp(radius), dp(1));
        return GlassTheme.glassPanel(dp(radius), dp(1));
    }

    private TextView text(String value,int size,int color,
                          boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(null,Typeface.BOLD);
        return t;
    }

    private Button button(String value,int color) {
        Button b = new Button(this);
        b.setText(value);
        b.setTextColor(white);
        b.setTextSize(12);
        b.setAllCaps(false);
        if (color == accent) b.setBackground(GlassTheme.neonButton(dp(9)));
        else if (color == queueGreen || color == queuedColor) {
            GradientDrawable green = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[] {Color.rgb(0,135,130), Color.rgb(0,195,155)});
            green.setCornerRadius(dp(9));
            green.setStroke(1, Color.argb(180,170,255,230));
            b.setBackground(green);
        } else b.setBackground(GlassTheme.glassButton(dp(9), dp(1)));
        return b;
    }

    private EditText input(String hint) {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setTextSize(15);
        e.setTextColor(white);
        e.setHintTextColor(muted);
        e.setHint(hint);
        e.setPadding(dp(12),0,dp(12),0);
        e.setBackground(GlassTheme.glassPanel(dp(9), dp(1)));
        return e;
    }

    private void space(LinearLayout parent,int height) {
        parent.addView(new android.view.View(this),
            new LinearLayout.LayoutParams(1,dp(height)));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        uiProfile = UiProfile.from(this);
        buildInterface();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        uiProfile = UiProfile.from(this, newConfig);
        // Keep the socket reader/writer and paired Host session alive. The
        // retained ScrollView naturally remeasures for the new window size.
    }

    private void buildInterface() {
        ScrollView scroll = new ScrollView(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16),dp(16),dp(16),dp(18));
        root.setBackground(GlassTheme.background());

        scroll.addView(root);
        setContentView(scroll);
        if (uiProfile != null && uiProfile.isTelevision()) {
            GlassTheme.applyFocusToTree(root, true);
        }

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView logo = text("🎤 VIDYOUTUOKE",22,Color.rgb(225,205,255),true);
        header.addView(logo,new LinearLayout.LayoutParams(0,dp(45),1));

        Button back = button("BACK",panel);
        back.setOnClickListener(v -> finish());
        header.addView(back,new LinearLayout.LayoutParams(dp(75),dp(42)));

        root.addView(header);

        root.addView(text("REMOTE MODE",13,muted,true));
        space(root,12);

        connectionPanel = new LinearLayout(this);
        connectionPanel.setOrientation(LinearLayout.VERTICAL);
        connectionPanel.setPadding(dp(12),dp(12),dp(12),dp(12));
        connectionPanel.setBackground(GlassTheme.glassPanel(dp(14), dp(1)));
        connectionPanel.setTag("connection_panel");
        root.addView(connectionPanel);

        connectionPanel.addView(text("CONNECT TO HOST",15,white,true));

        ipInput = input("Host IP address");
        ipInput.setText("192.168.254.200");
        addInput(connectionPanel,ipInput);

        portInput = input("Port");
        portInput.setText("8765");
        addInput(connectionPanel,portInput);

        pinInput = input("6-digit pairing PIN");
        pinInput.setInputType(2);
        addInput(connectionPanel,pinInput);

        connectButton = button("CONNECT",accent);
        connectButton.setOnClickListener(v -> connectToHost());
        space(connectionPanel,8);
        connectionPanel.addView(connectButton);

        status = text("NOT CONNECTED",12,muted,true);
        status.setGravity(Gravity.CENTER);
        status.setBackground(GlassTheme.glassButton(dp(10), dp(1)));
        status.setPadding(dp(10),dp(8),dp(10),dp(8));
        space(root,8);
        root.addView(status);

        Button controllerButton = button("OPEN REMOTE CONTROL",accent);
        controllerButton.setOnClickListener(v -> showRemoteController());
        space(root,12);
        root.addView(controllerButton);

        space(root,16);
        root.addView(text("NOW PLAYING",13,accent,true));
        currentSong = text("No song playing",17,white,true);
        currentSong.setPadding(0,dp(7),0,dp(10));
        root.addView(currentSong);

        queueToggleButton = button("SONGS IN QUEUE  •  0  ▾",queueGreen);
        queueToggleButton.setOnClickListener(v -> {
            queueExpanded = !queueExpanded;
            queueList.setVisibility(queueExpanded
                ? android.view.View.VISIBLE : android.view.View.GONE);
            updateQueueToggle();
        });
        space(root,8);
        root.addView(queueToggleButton);

        queueStatus = text("Queue is empty",11,muted,false);
        root.addView(queueStatus);
        queueList = new LinearLayout(this);
        queueList.setOrientation(LinearLayout.VERTICAL);
        queueList.setVisibility(android.view.View.GONE);
        root.addView(queueList);

        space(root,18);
        root.addView(text("YOUTUBE SEARCH",14,accent,true));
        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchInput = input("Song title or artist...");
        LinearLayout.LayoutParams searchInputParams =
            new LinearLayout.LayoutParams(0,dp(48),1);
        searchRow.addView(searchInput,searchInputParams);
        Button searchButton = button("SEARCH",accent);
        LinearLayout.LayoutParams searchButtonParams =
            new LinearLayout.LayoutParams(dp(92),dp(48));
        searchButtonParams.leftMargin = dp(7);
        searchRow.addView(searchButton,searchButtonParams);
        root.addView(searchRow);

        suggestions = new LinearLayout(this);
        suggestions.setOrientation(LinearLayout.VERTICAL);
        root.addView(suggestions);
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count) {
                if (suggestionTask != null) handler.removeCallbacks(suggestionTask);
                suggestions.removeAllViews();
                String query = s.toString().trim();
                if (query.length() < 2 || !connected) return;
                suggestionTask = () -> {
                    if (!connected || searchInput == null ||
                        !query.equals(searchInput.getText().toString().trim())) return;
                    try {
                        JSONObject request = new JSONObject();
                        request.put("type","SUGGEST");
                        request.put("query",query);
                        send(request);
                    } catch (Exception ignored) {}
                };
                handler.postDelayed(suggestionTask,300);
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        searchButton.setOnClickListener(v -> {
            String query = searchInput.getText().toString().trim();
            if (query.isEmpty()) {
                Toast.makeText(this,"Enter a song or artist.",Toast.LENGTH_SHORT).show();
                return;
            }
            requestRemoteSearch(query);
        });

        space(root,16);
        LinearLayout recommendationHeader = new LinearLayout(this);
        recommendationHeader.setGravity(Gravity.CENTER_VERTICAL);
        recommendationHeader.addView(text("SMART SUGGESTED SONGS",14,accent,true),
            new LinearLayout.LayoutParams(0,-2,1));
        Button refreshRecommendations = button("REFRESH",panel);
        refreshRecommendations.setOnClickListener(v -> requestRecommendations());
        recommendationHeader.addView(refreshRecommendations,
            new LinearLayout.LayoutParams(dp(92),dp(38)));
        root.addView(recommendationHeader);
        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        root.addView(results);
        results.addView(text("Suggestions will appear based on the current and queued songs.",11,muted,false));

        space(root,16);
        root.addView(text("SONGS SUNG THIS SESSION",13,accent,true));
        historyList = new LinearLayout(this);
        historyList.setOrientation(LinearLayout.VERTICAL);
        root.addView(historyList);
        renderHistory(new JSONArray());

        if (connected) {
            connectionPanel.setVisibility(android.view.View.GONE);
        }
    }

    private void showRemoteController() {
        LinearLayout panelRoot = new LinearLayout(this);
        panelRoot.setOrientation(LinearLayout.VERTICAL);
        panelRoot.setPadding(dp(14),dp(12),dp(14),dp(16));
        panelRoot.setBackground(GlassTheme.background());

        panelRoot.setPadding(dp(16),dp(16),dp(16),dp(16));
        panelRoot.addView(text("PLAYBACK CONTROLS",14,accent,true));
        space(panelRoot,8);
        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);

        Button previous = button("PREVIOUS",panel);
        previous.setOnClickListener(v -> sendCommand("PREVIOUS"));
        Button play = button("PLAY / PAUSE",accent);
        play.setOnClickListener(v -> sendCommand("PLAY_PAUSE"));
        Button next = button("NEXT",panel);
        next.setOnClickListener(v -> sendCommand("NEXT"));

        LinearLayout.LayoutParams cp =
            new LinearLayout.LayoutParams(0,dp(46),1);
        cp.setMargins(dp(2),0,dp(2),0);
        controls.addView(previous,cp);
        controls.addView(play,cp);
        controls.addView(next,cp);
        panelRoot.addView(controls);

        Button clear = button("CLEAR UPCOMING",panel);
        clear.setOnClickListener(v ->
            new android.app.AlertDialog.Builder(this)
                .setTitle("Clear upcoming songs?")
                .setMessage("Remove all upcoming songs from the Host?")
                .setNegativeButton("CANCEL",null)
                .setPositiveButton("CLEAR",(d,w) -> sendCommand("CLEAR_QUEUE"))
                .show());
        space(panelRoot,12);
        panelRoot.addView(clear);

        Button disconnect = button("DISCONNECT",panel);
        disconnect.setOnClickListener(v -> disconnectFromHost());
        space(panelRoot,8);
        panelRoot.addView(disconnect);

        new android.app.AlertDialog.Builder(this)
            .setTitle("REMOTE CONTROL")
            .setView(panelRoot)
            .setNegativeButton("CLOSE",null)
            .show();
    }

    private void addInput(LinearLayout root,EditText input) {
        LinearLayout.LayoutParams p =
            new LinearLayout.LayoutParams(-1,dp(47));
        p.topMargin = dp(7);
        root.addView(input,p);
    }

    private void connectToHost() {
        if (connected) return;

        String host = ipInput.getText().toString().trim();
        String pin = pinInput.getText().toString().trim();

        int port;

        try {
            port = Integer.parseInt(
                portInput.getText().toString().trim());
        } catch (Exception e) {
            status.setText("INVALID PORT");
            return;
        }

        if (host.isEmpty() || !pin.matches("\\d{6}") ||
            port < 1 || port > 65535) {
            status.setText("CHECK IP, PORT AND PIN");
            return;
        }

        connectButton.setEnabled(false);
        status.setText("CONNECTING...");

        new Thread(() -> {
            Socket candidate = new Socket();

            try {
                candidate.connect(
                    new InetSocketAddress(host,port),7000);
                candidate.setKeepAlive(true);

                PrintWriter out = new PrintWriter(
                    candidate.getOutputStream(),true);

                BufferedReader in = new BufferedReader(
                    new InputStreamReader(
                        candidate.getInputStream(),"UTF-8"));

                JSONObject pair = new JSONObject();
                pair.put("type","PAIR");
                pair.put("pin",pin);
                out.println(pair.toString());

                String response = in.readLine();

                if (response == null) {
                    throw new Exception("Host disconnected");
                }

                JSONObject answer = new JSONObject(response);

                if (!answer.optBoolean("success",false)) {
                    throw new Exception("Pairing rejected. Check PIN.");
                }

                socket = candidate;
                writer = out;
                connected = true;

                // Request the current song and queue immediately after pairing.
                JSONObject stateRequest = new JSONObject();
                stateRequest.put("type","STATE_REQUEST");
                out.println(stateRequest.toString());

                handler.post(() -> {
                    connectButton.setEnabled(true);
                    connectButton.setText("CONNECTED");
                    connectionPanel.setVisibility(android.view.View.GONE);
                    status.setText("CONNECTED TO HOST");
                    status.setTextColor(Color.GREEN);
                });

                String line;

                while (connected &&
                       (line = in.readLine()) != null) {
                    try {
                        JSONObject message = new JSONObject(line);
                        handler.post(() -> handleMessage(message));
                    } catch (Exception ignored) {
                    }
                }

                if (connected) {
                    handler.post(() -> {
                        disconnectFromHost();
                        status.setText("HOST DISCONNECTED");
                    });
                }

            } catch (Exception e) {
                try {
                    candidate.close();
                } catch (Exception ignored) {
                }

                handler.post(() -> {
                    connectButton.setEnabled(true);
                    status.setText("CONNECTION FAILED: " +
                        e.getMessage());
                });
            }
        },"VIDYOUTUOKE-Remote").start();
    }

    private void handleMessage(JSONObject message) {
        String type = message.optString("type");

        if ("STATE".equals(type)) {
            JSONObject current = message.optJSONObject("current");
            JSONArray receivedQueue = message.optJSONArray("queue");
            int receivedCount = receivedQueue == null
                ? 0 : receivedQueue.length();

            currentSong.setText(current == null
                ? "No song playing"
                : current.optString("title","Unknown song"));

            currentQueue = receivedQueue == null ? new JSONArray() : receivedQueue;
            sessionHistory = message.optJSONArray("history") == null
                ? new JSONArray() : message.optJSONArray("history");
            renderQueue(currentQueue);
            renderHistory(sessionHistory);
            if (lastSearchResults != null) renderSearchResults(lastSearchResults);
            updateQueueToggle();
            String recommendationKey =
                (current == null ? "" : current.optString("id")) + "|" +
                (receivedQueue == null || receivedQueue.length() < 2
                    ? "" : receivedQueue.optJSONObject(1).optString("id"));
            if (connected && !recommendationKey.equals(lastRecommendationKey)) {
                lastRecommendationKey = recommendationKey;
                requestRecommendations();
            }
            status.setText("STATE RECEIVED: " + receivedCount + " songs");
        }


        if ("SUGGESTIONS".equals(type)) {
            String query = message.optString("query");

            if (searchInput != null &&
                query.equals(searchInput.getText().toString().trim())) {
                renderSuggestions(message);
            }
        }

        if ("SEARCH_RESULTS".equals(type)) {
            renderSearchResults(message.optJSONArray("items"));
            status.setText(message.optString("message","Search complete."));
        }

        if ("SEARCH_ERROR".equals(type)) {
            status.setText(message.optString("message",
                "Search failed."));
        }
    }


    private void requestRemoteSearch(String query) {
        if (suggestionTask != null) {
            handler.removeCallbacks(suggestionTask);
        }

        if (suggestions != null) {
            suggestions.removeAllViews();
        }

        try {
            JSONObject request = new JSONObject();
            request.put("type", "SEARCH");
            request.put("query", query);
            send(request);
            status.setText("SEARCHING ON HOST...");
        } catch (Exception e) {
            String detail = e.getClass().getSimpleName()
                + " | " + String.valueOf(e.getMessage());
            status.setText("REMOTE SEARCH ERROR: " + detail);
            android.util.Log.e("VIDYOUTUOKE",
                "Remote search request failed", e);
        }
    }

    private void renderSuggestions(JSONObject data) {
        if (suggestions == null) return;

        suggestions.removeAllViews();

        JSONArray songs = data.optJSONArray("songs");
        JSONArray queries = data.optJSONArray("queries");

        if (songs != null && songs.length() > 0) {
            suggestions.addView(
                text("MATCHING SONGS", 11, accent, true));

            for (int i = 0; i < songs.length(); i++) {
                JSONObject song = songs.optJSONObject(i);
                if (song == null) continue;

                String title = song.optString("title", "Unknown song");
                String channel = song.optString("channel", "");
                String selected = title;

                TextView item = text(
                    title + (channel.isEmpty() ? "" : "\n" + channel),
                    12, white, false);

                item.setPadding(dp(10), dp(9), dp(10), dp(9));
                item.setBackground(GlassTheme.glassButton(dp(8), dp(1)));
                item.setOnClickListener(v -> {
                    searchInput.setText(selected);
                    searchInput.setSelection(
                        searchInput.getText().length());
                    requestRemoteSearch(selected);
                });

                LinearLayout.LayoutParams p =
                    new LinearLayout.LayoutParams(-1, -2);
                p.topMargin = dp(4);
                suggestions.addView(item, p);
            }
        }

        if (queries != null && queries.length() > 0) {
            suggestions.addView(
                text("RECENT SEARCHES", 11, accent, true));

            for (int i = 0; i < queries.length(); i++) {
                String selected = queries.optString(i);
                if (selected.trim().isEmpty()) continue;

                TextView item = text(
                    "⌕  " + selected, 12, white, false);

                item.setPadding(dp(10), dp(9), dp(10), dp(9));
                item.setBackground(rounded(panel, 7));
                item.setOnClickListener(v -> {
                    searchInput.setText(selected);
                    searchInput.setSelection(
                        searchInput.getText().length());
                    requestRemoteSearch(selected);
                });

                LinearLayout.LayoutParams p =
                    new LinearLayout.LayoutParams(-1, -2);
                p.topMargin = dp(4);
                suggestions.addView(item, p);
            }
        }
    }

    private void renderHistory(JSONArray history) {
        if (historyList == null) return;

        historyList.removeAllViews();
        int count = history == null ? 0 : history.length();

        if (count == 0) {
            historyList.addView(
                text("No songs sung yet",12,muted,false));
            return;
        }

        for (int i = 0; i < count; i++) {
            JSONObject song = history.optJSONObject(i);
            if (song == null) continue;

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(10),dp(8),dp(10),dp(8));
            row.setBackground(GlassTheme.glassPanel(dp(9), dp(1)));
            row.addView(text(
                (i + 1) + ". " + song.optString("title","Unknown song"),
                12,white,true));

            String channel = song.optString("channel","");
            if (!channel.isEmpty()) {
                row.addView(text(channel,10,muted,false));
            }

            LinearLayout.LayoutParams p =
                new LinearLayout.LayoutParams(-1,-2);
            p.bottomMargin = dp(5);
            historyList.addView(row,p);
        }
    }

    private void renderQueue(JSONArray queue) {
        queueList.removeAllViews();

        int count = queue == null ? 0 : queue.length();

        queueStatus.setText(count + " songs in queue");
        updateQueueToggle();

        if (count == 0) {
            queueList.addView(
                text("No songs in queue",12,muted,false));
            return;
        }

        for (int i = 0; i < count; i++) {
            JSONObject song = queue.optJSONObject(i);
            if (song == null) continue;

            final int index = i;

            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8),dp(5),dp(5),dp(5));
            row.setBackground(rounded(panel,8));

            String title = (i + 1) + ". "
                + song.optString("title","Unknown song");

            if (i == 0) {
                title += "  (CURRENT)";
            }

            TextView name = text(title,12,white,true);
            row.addView(name,
                new LinearLayout.LayoutParams(0,dp(44),1));

            if (i > 0) {
                Button remove = button("REMOVE",panel);
                remove.setTextSize(9);
                remove.setOnClickListener(v -> {
                    try {
                        JSONObject request = new JSONObject();
                        request.put("type","REMOVE");
                        request.put("index",index);
                        send(request);
                    } catch (Exception ignored) {
                    }
                });

                row.addView(remove,
                    new LinearLayout.LayoutParams(dp(76),dp(38)));
            }

            LinearLayout.LayoutParams rp =
                new LinearLayout.LayoutParams(-1,-2);
            rp.bottomMargin = dp(5);
            queueList.addView(row,rp);
        }
    }

    private void updateQueueToggle() {
        if (queueToggleButton == null) return;
        int count = currentQueue == null ? 0 : currentQueue.length();
        queueToggleButton.setText("SONGS IN QUEUE  •  " + count +
            (queueExpanded ? "  ▴" : "  ▾"));
    }

    private void requestRecommendations() {
        if (!connected) return;
        try {
            JSONObject request = new JSONObject();
            request.put("type","RECOMMEND");
            send(request);
            if (results != null && results.getChildCount() == 0) {
                results.addView(text("Finding songs related to your session...",11,muted,false));
            }
        } catch (Exception ignored) {}
    }

    private boolean containsSongId(JSONArray songs, String id) {
        if (songs == null || id == null || id.isEmpty()) return false;
        for (int i = 0; i < songs.length(); i++) {
            JSONObject item = songs.optJSONObject(i);
            if (item != null && id.equals(item.optString("id"))) return true;
        }
        return false;
    }

    private void renderSearchResults(JSONArray items) {
        lastSearchResults = items;
        results.removeAllViews();

        if (items == null || items.length() == 0) {
            results.addView(
                text("No karaoke results found.",12,muted,false));
            return;
        }

        for (int i=0;i<items.length();i++) {
            JSONObject song = items.optJSONObject(i);
            if (song == null) continue;

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(9),dp(8),dp(9),dp(8));
            card.setBackground(GlassTheme.glassPanel(dp(12), dp(1)));

            TextView title = text(
                song.optString("title"),13,white,true);
            title.setMaxLines(2);
            card.addView(title);

            card.addView(text(
                song.optString("channel"),10,muted,false));

            String songId = song.optString("id");
            if (containsSongId(sessionHistory, songId)) {
                TextView sung = text("✓ ALREADY SUNG THIS SESSION",10,
                    Color.rgb(255,205,90),true);
                sung.setPadding(0,dp(5),0,dp(2));
                card.addView(sung);
            }

            LinearLayout actions = new LinearLayout(this);
            actions.setGravity(Gravity.CENTER);

            Button play = button("PLAY NOW",accent);
            play.setOnClickListener(v ->
                sendSongCommand("PLAY_NOW",song));

            boolean alreadyQueued = containsSongId(currentQueue, songId);
            Button reserve = button(
                alreadyQueued ? "QUEUED ✓" : "RESERVE",
                alreadyQueued ? queuedColor : queueGreen);
            reserve.setOnClickListener(v -> {
                if (!containsSongId(currentQueue, songId)) {
                    sendSongCommand("RESERVE",song);
                }
            });

            LinearLayout.LayoutParams bp =
                new LinearLayout.LayoutParams(0,dp(40),1);
            bp.setMargins(dp(3),dp(5),dp(3),0);

            actions.addView(play,bp);
            actions.addView(reserve,bp);
            card.addView(actions);

            LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(-1,-2);
            cardParams.bottomMargin = dp(7);
            results.addView(card,cardParams);
        }
    }

    private void sendSongCommand(String type,JSONObject song) {
        try {
            JSONObject request = new JSONObject();
            request.put("type",type);
            request.put("song",song);
            send(request);
        } catch (Exception ignored) {
        }
    }

    private void sendCommand(String type) {
        try {
            JSONObject request = new JSONObject();
            request.put("type",type);
            send(request);
        } catch (Exception ignored) {
        }
    }

    private void send(JSONObject message) {
        final PrintWriter out = writer;

        if (!connected || out == null) {
            runOnUiThread(() -> status.setText("CONNECT TO HOST FIRST"));
            return;
        }

        final String data = message.toString();

        new Thread(() -> {
            synchronized (out) {
                out.println(data);

                if (out.checkError()) {
                    runOnUiThread(() ->
                        status.setText("SEND FAILED: Check Host connection.")
                    );
                }
            }
        }, "Remote-Send").start();
    }

    private void disconnectFromHost() {
        connected = false;
        writer = null;

        try {
            if (socket != null) socket.close();
        } catch (Exception ignored) {
        }

        socket = null;

        // Do not leave a previous host session visible after disconnect.
        renderHistory(new JSONArray());
        currentQueue = new JSONArray();
        sessionHistory = new JSONArray();
        lastRecommendationKey = "";
        if (queueList != null) queueList.removeAllViews();
        updateQueueToggle();

        if (connectButton != null) {
            connectButton.setEnabled(true);
            connectButton.setText("CONNECT");
        }
        if (connectionPanel != null) {
            connectionPanel.setVisibility(android.view.View.VISIBLE);
        }

        if (status != null) {
            status.setText("NOT CONNECTED");
            status.setTextColor(muted);
        }
    }

    @Override
    protected void onDestroy() {
        disconnectFromHost();
        super.onDestroy();
    }
}
