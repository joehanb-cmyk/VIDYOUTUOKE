# VIDYOUTUOKE

VIDYOUTUOKE is an Android application built using Java and a custom APK build workflow in Termux.

## Package
`com.vidyoutuoke.app`

## Source Files
- MainActivity.java
- PlayerActivity.java
- RemoteServer.java
- RemoteActivity.java
- SongCatalog.java
- ApiKeySettings.java

## Build Environment
- Termux
- OpenJDK 21
- Android SDK Platform 35
- D8
- AAPT2
- zipalign
- apksigner

## API Configuration
The application accepts a YouTube Data API v3 key through its settings interface. The key is stored locally using Android SharedPreferences.

**New to API setup?** Follow the [step-by-step YouTube Data API v3 key guide](docs/YOUTUBE_API_SETUP.md).

Never commit API keys, signing keystores, passwords or tokens.

## Security
Signing keystores and generated APK files are intentionally excluded from this repository.

## Project Status
Source snapshot prepared from the existing Termux project.
