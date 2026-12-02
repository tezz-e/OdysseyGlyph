# Google Play Closed Testing & Release Notes

## App Identity
- **Application ID:** `com.tezze.glyphodyssey` (configured in `android/app/build.gradle`)
- **Current Live Closed Testing Release:** `versionCode 7` (`2.1.0`) on **Closed testing - Alpha** (Play Console shows release `4 (2.1.0)`)
- **Latest Tagged GitHub Release:** `v2.1.1` (`versionCode 8`) — includes the `IMPORT VIDEO` button fix below (ready to upload AAB to Play Console as an update during the 14-day test)
- **Target Device:** Nothing Phone (3) (`minSdk 33`, Android 13+)

## Closed Testing Setup (Google Groups)
- **Google Group URL:** https://groups.google.com/g/glyph-odyssey
- **Google Group Email (in Play Console → Closed testing - Alpha → Testers):** `glyph-odyssey@googlegroups.com`
- **Group Privacy Settings:**
  - *Who can search for group:* `Anyone on the web`
  - *Who can join group:* `Anyone can join` (self-serve, no manual approval needed)
- **Feedback Email:** `tezze.dev@gmail.com`

### Tester Invite Template
```text
How to join (use the same Google account as your Play Store):

1. Join the Google Group first:
https://groups.google.com/g/glyph-odyssey

2. Opt-in on the web ("Become a tester"):
https://play.google.com/apps/testing/com.tezze.glyphodyssey

3. Download from Google Play:
https://play.google.com/store/apps/details?id=com.tezze.glyphodyssey

(Note: If Play Store says "not available", please double-check that you joined the Google Group in step 1 with the exact same Gmail account.)
```

## Production Access Requirements (Personal Developer Account)
- At least **12 testers** opted in and installed continuously for **14 days** (aim for 15–20+ as a buffer).
- Testers should open and use the app periodically during the 14 days and share feedback.
- Ship at least one update based on tester feedback before clicking **Apply for production**.

## Changes in `v2.1.1` (`versionCode 8`) — Tagged on GitHub, Pending Play Console Upload
- **Fixed `IMPORT VIDEO` button text wrapping/clipping on smaller screens (`android/app/src/main/res/layout/activity_main.xml`):**
  - Updated `btnSelectVideo` (`IMPORT VIDEO`) and `btnVaultMain` (`PRESETS`) from fixed `layout_height="44dp"` to `layout_height="wrap_content"` + `minHeight="44dp"`, added `maxLines="1"` + `ellipsize="end"`, and added `autoSizeTextType="uniform"` (`9sp`–`12sp`) on `btnSelectVideo` so the label scales cleanly on narrower viewports or larger font settings instead of wrapping and clipping.
