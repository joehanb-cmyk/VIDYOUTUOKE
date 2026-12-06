# VIDYOUTUOKE — Karaoke Search

VIDYOUTUOKE uses YouTube's Innertube web search endpoint to find karaoke videos.

## API Key Requirement

- No user-provided YouTube Data API v3 key is required.
- No Google Cloud project or API-key setup is needed for search.
- Search requests are sent directly from the Android app.

## How Search Works

1. The app sends a search query to YouTube's Innertube search endpoint.
2. The query is expanded with the karaoke keyword.
3. Video-only search results are requested.
4. The parser extracts video IDs, titles, channel names, descriptions, and thumbnails.
5. Karaoke-related filtering is applied.
6. Results are merged with the local song catalog and cached.

The same search engine is used by the main app and Web Remote guest search.

## Technical Details

Endpoint:

`https://www.youtube.com/youtubei/v1/search`

The implementation currently uses the WEB client identity and video-only search parameters.

## Important Limitations

Innertube is an unofficial internal YouTube interface, not a supported public API.

- YouTube may change the endpoint, request format, or client requirements.
- Requests may be throttled, blocked, or temporarily unavailable.
- An internet connection is required.
- Search availability is not guaranteed.
- No API-key quota from the YouTube Data API v3 is used by this search implementation.

## Playback

This search migration does not replace the existing YouTube IFrame playback engine.

Search and playback are separate components. Playback behavior will be evaluated independently.

## Troubleshooting

If search fails:

1. Check the device's internet connection.
2. Retry the search.
3. Check whether YouTube has changed or restricted its Innertube endpoint.
4. Review the Android logcat output for the Innertube HTTP response code or parsing error.
