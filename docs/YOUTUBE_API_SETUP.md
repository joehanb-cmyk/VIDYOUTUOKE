# How to Create a YouTube Data API v3 Key for VIDYOUTUOKE

This guide shows how to create a Google API key and add it to VIDYOUTUOKE.

> **What this key does:** VIDYOUTUOKE uses the YouTube Data API v3 to search and retrieve public YouTube information. A standard API key is enough for public-data requests. It does not grant access to private channel data or let the app upload, edit, or delete videos. Those actions require OAuth 2.0 authorization.

## Before you start

- A Google account
- An internet connection and a web browser
- VIDYOUTUOKE installed on your Android device

## Step 1 — Open Google Cloud Console

Open [Google Cloud Console](https://console.cloud.google.com/).

Sign in with your Google account. If this is your first time, complete the initial setup requested by Google.

## Step 2 — Create a Google Cloud project

1. Open the project selector at the top of the page.
2. Choose **New Project**.
3. Enter a project name, for example **VIDYOUTUOKE YouTube API**.
4. Choose an organization or location if Google asks for one.
5. Tap **Create**.
6. Make sure the new project is selected in the top project selector.

You can also use an existing project, but a separate project makes the API key and quota easier to manage.

## Step 3 — Enable YouTube Data API v3

1. Open the [YouTube Data API v3 page in Google Cloud](https://console.cloud.google.com/apis/library/youtube.googleapis.com).
2. Confirm that the correct project is selected.
3. Tap **Enable**.
4. If the page says **Manage** instead, the API is already enabled.

## Step 4 — Create an API key

1. Open [APIs & Services → Credentials](https://console.cloud.google.com/apis/credentials).
2. Confirm that the correct project is selected.
3. Tap **Create Credentials**.
4. Select **API key**.
5. Google will display a new API key. Copy it and keep it private.

Do not post your key in screenshots, public comments, GitHub commits, or chat messages.

## Step 5 — Restrict the API key

For safety, configure the key before using it:

1. In the Credentials page, select the API key you just created.
2. Under **API restrictions**, choose **Restrict key**.
3. Select **YouTube Data API v3** only.
4. Save the changes.

If you also configure an **Application restriction**, choose **Android apps** and enter:

- Package name: `com.vidyoutuoke.app`
- SHA-1 certificate fingerprint: `D5:7B:7E:23:8A:18:6B:02:B5:16:54:05:4C:E1:8F:10:FE:68:06:F2`

These Android restriction values match the VIDYOUTUOKE app configuration in this source version. The Android restriction will only work when the installed APK is signed with the matching certificate. If you install a build signed with a different certificate, the key may be rejected. You can temporarily leave the application restriction unset while troubleshooting, but keep the **API restriction** limited to YouTube Data API v3.

## Step 6 — Add the key to VIDYOUTUOKE

1. Open **VIDYOUTUOKE**.
2. When the YouTube API setup screen appears, read the guide and continue. If the setup screen is not shown, open the app's YouTube API Key Settings.
3. Paste your copied key into **Paste YouTube API key**.
4. Tap **VALIDATE & SAVE**.
5. Wait for the confirmation: **API key validated and saved!**

The app stores the key locally on that device using Android SharedPreferences. It is not automatically uploaded to this GitHub repository.

## Step 7 — If validation fails

Check these items:

- **HTTP 403:** Confirm that YouTube Data API v3 is enabled and that the key is restricted to the correct API. Check the project's quota and Google Cloud API status.
- **HTTP 400 or 401:** Re-copy the key carefully and check that it has not been deleted or regenerated.
- **Android application restriction error:** Confirm the package name and SHA-1 fingerprint match the signing certificate of the installed APK. A different debug or release signing key can cause this restriction to fail.
- **Network error:** Check your internet connection and try again.

Google Cloud changes can take a short time to take effect. Wait a few minutes and retry if you just enabled the API or changed restrictions.

## Important notes

- Google applies quotas and usage limits to YouTube Data API requests. Check the [YouTube API quota documentation](https://developers.google.com/youtube/v3/determine_quota_cost) for current limits and request costs.
- Creating an API key does not bypass YouTube's quota or policies.
- Never commit your personal API key to GitHub.
- For private YouTube account data or actions that modify YouTube content, an OAuth 2.0 flow is required; an API key alone is not enough.

## Official Google references

- [YouTube Data API overview](https://developers.google.com/youtube/data/getting-started)
- [YouTube API authorization](https://developers.google.com/youtube/data/guides/authentication)
- [Create and restrict API keys](https://cloud.google.com/docs/authentication/api-keys)
