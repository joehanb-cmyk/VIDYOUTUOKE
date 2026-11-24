package com.vidyoutuoke.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.graphics.Color;
import android.text.InputType;
import android.text.Html;
import android.text.method.LinkMovementMethod;
import android.view.View;
import android.widget.*;

import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

public class ApiKeySettings {

    private static final String PREFS = "vidyoutuoke_settings";
    private static final String KEY = "youtube_api_key";
    private static final String PACKAGE = "com.vidyoutuoke.app";
    private static final String CERT =
        "D5:7B:7E:23:8A:18:6B:02:B5:16:54:05:4C:E1:8F:10:FE:68:06:F2";

    private static final String CONSOLE =
        "https://console.cloud.google.com/";
    private static final String ENABLE =
        "https://console.cloud.google.com/apis/library/youtube.googleapis.com";
    private static final String CREDENTIALS =
        "https://console.cloud.google.com/apis/credentials";

    public static String getKey(Activity a) {
        return a.getSharedPreferences(PREFS, Activity.MODE_PRIVATE)
            .getString(KEY, "");
    }

    private static void open(Activity a, String url) {
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Toast.makeText(a, "Unable to open browser.",
                Toast.LENGTH_SHORT).show();
        }
    }

    public static void showGuide(Activity a) {
        showGuide(a, null);
    }

    private static void showGuide(Activity a, Runnable onContinue) {
        String guideHtml =
            "<b>STEP 1 — Open Google Cloud Console</b><br>" +
            "Open Google Cloud Console and sign in with your Google account.<br>" +
            "<a href='" + CONSOLE + "'>" + CONSOLE + "</a><br><br>" +

            "<b>STEP 2 — Enable YouTube Data API v3</b><br>" +
            "Open the YouTube Data API v3 page and enable it for your project.<br>" +
            "<a href='" + ENABLE + "'>" + ENABLE + "</a><br><br>" +

            "<b>STEP 3 — Create and restrict your API key</b><br>" +
            "Open Credentials, select CREATE CREDENTIALS, then choose API key. " +
            "After Google creates your key, open its settings and restrict it " +
            "to YouTube Data API v3, then press Save.<br>" +
            "<a href='" + CREDENTIALS + "'>" + CREDENTIALS + "</a><br><br>" +

            "<b>STEP 4 — Enter your API key in VIDYOUTUOKE</b><br>" +
            "Copy your API key, return to VIDYOUTUOKE, paste it into API Key " +
            "Settings, then tap VALIDATE &amp; SAVE. Test it by searching " +
            "for a karaoke song.";

        TextView guideText = new TextView(a);
        guideText.setText(Html.fromHtml(guideHtml, Html.FROM_HTML_MODE_LEGACY));
        guideText.setTextColor(Color.WHITE);
        guideText.setTextSize(15);
        guideText.setMovementMethod(LinkMovementMethod.getInstance());
        int pad = (int)(18 * a.getResources()
            .getDisplayMetrics().density);
        guideText.setPadding(pad, pad, pad, pad);

        ScrollView scroll = new ScrollView(a);
        scroll.setBackgroundColor(Color.TRANSPARENT);
        scroll.addView(guideText);

        AlertDialog dialog = new AlertDialog.Builder(a)
            .setTitle("YouTube API Key Setup")
            .setView(scroll)
            .setPositiveButton(onContinue == null ? "DONE" : "CONTINUE",
                (d, w) -> {
                    if (onContinue != null && !a.isFinishing()) {
                        onContinue.run();
                    }
                })
            .show();
    }

    public static void show(Activity a, boolean mandatory) {
        if (mandatory) {
            showGuide(a, () -> showKeyEntry(a, true));
        } else {
            showKeyEntry(a, false);
        }
    }

    private static void showKeyEntry(Activity a, boolean mandatory) {
        SharedPreferences prefs =
            a.getSharedPreferences(PREFS, Activity.MODE_PRIVATE);

        LinearLayout layout = new LinearLayout(a);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(16 * a.getResources()
            .getDisplayMetrics().density);
        layout.setPadding(pad,pad,pad,pad);
        layout.setBackground(GlassTheme.glassPanel(pad, Math.max(1, pad / 18)));

        TextView info = new TextView(a);
        info.setText(
            "Enter your YouTube Data API v3 key.\n" +
            "The key is stored only on this device.");
        info.setTextColor(Color.WHITE);
        layout.addView(info);

        EditText input = new EditText(a);
        input.setSingleLine(true);
        input.setHint("Paste YouTube API key");
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.LTGRAY);
        input.setBackground(GlassTheme.glassButton(pad / 2, Math.max(1, pad / 18)));
        input.setInputType(
            InputType.TYPE_CLASS_TEXT |
            InputType.TYPE_TEXT_VARIATION_PASSWORD);

        String old = prefs.getString(KEY, "");
        if (!old.isEmpty()) input.setText(old);
        layout.addView(input);

        CheckBox reveal = new CheckBox(a);
        reveal.setText("Show API key");
        reveal.setTextColor(Color.WHITE);
        reveal.setOnCheckedChangeListener((b, checked) -> {
            input.setInputType(InputType.TYPE_CLASS_TEXT |
                (checked ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                         : InputType.TYPE_TEXT_VARIATION_PASSWORD));
            input.setSelection(input.getText().length());
        });
        layout.addView(reveal);

        Button guide = new Button(a);
        guide.setText("HOW TO GET A YOUTUBE API KEY");
        guide.setAllCaps(false);
        guide.setTextColor(Color.WHITE);
        guide.setBackground(GlassTheme.glassButton(pad / 2, Math.max(1, pad / 18)));
        guide.setOnClickListener(v -> showGuide(a));
        layout.addView(guide);

        AlertDialog dialog = new AlertDialog.Builder(a)
            .setTitle("YouTube API Key Settings")
            .setView(layout)
            .setPositiveButton("VALIDATE & SAVE", null)
            .setNegativeButton(mandatory ? " " : "CANCEL", null)
            .setNeutralButton(old.isEmpty() ? " " : "REMOVE KEY", null)
            .create();

        if (mandatory) dialog.setCancelable(false);

        dialog.setOnShowListener(ignored -> {
            Button save = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            Button cancel = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
            Button remove = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);

            if (mandatory) {
                cancel.setVisibility(View.GONE);
            } else {
                cancel.setOnClickListener(v -> dialog.dismiss());
            }

            if (old.isEmpty()) {
                remove.setVisibility(View.GONE);
            } else {
                remove.setOnClickListener(v -> {
                    prefs.edit().remove(KEY).apply();
                    Toast.makeText(a, "API key removed.",
                        Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                });
            }

            save.setOnClickListener(v -> {
                String value = input.getText().toString().trim();

                if (value.isEmpty()) {
                    input.setError("API key is required.");
                    return;
                }

                save.setEnabled(false);
                save.setText("VALIDATING...");

                new Thread(() -> {
                    boolean valid = false;
                    String error = "Unable to validate API key.";

                    HttpURLConnection connection = null;
                    try {
                        String encoded = URLEncoder.encode(value, "UTF-8");
                        URL url = new URL(
                            "https://www.googleapis.com/youtube/v3/" +
                            "i18nLanguages?part=snippet&hl=en&key=" +
                            encoded);

                        connection =
                            (HttpURLConnection)url.openConnection();
                        connection.setRequestMethod("GET");
                        connection.setConnectTimeout(12000);
                        connection.setReadTimeout(12000);
                        connection.setRequestProperty(
                            "X-Android-Package", PACKAGE);
                        connection.setRequestProperty(
                            "X-Android-Cert", CERT.replace(":", ""));

                        int code = connection.getResponseCode();
                        valid = (code >= 200 && code < 300);

                        if (!valid) {
                            error = "Google rejected the key (HTTP " +
                                code + "). Check API restrictions and " +
                                "YouTube Data API v3.";
                        }
                    } catch (Exception e) {
                        error = "Network error. Check your internet " +
                            "connection and try again.";
                    } finally {
                        if (connection != null) connection.disconnect();
                    }

                    final boolean result = valid;
                    final String message = error;

                    if (!a.isFinishing()) {
                        a.runOnUiThread(() -> {
                            if (a.isFinishing()) return;

                            if (result) {
                                prefs.edit().putString(KEY, value).apply();
                                Toast.makeText(a,
                                    "API key validated and saved!",
                                    Toast.LENGTH_LONG).show();
                                dialog.dismiss();
                            } else {
                                save.setEnabled(true);
                                save.setText("VALIDATE & SAVE");
                                new AlertDialog.Builder(a)
                                    .setTitle("API Key Validation Failed")
                                    .setMessage(message)
                                    .setPositiveButton("OK", null)
                                    .show();
                            }
                        });
                    }
                }).start();
            });
        });

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                GlassTheme.glassPanel(pad, Math.max(1, pad / 18)));
        }
    }
}
