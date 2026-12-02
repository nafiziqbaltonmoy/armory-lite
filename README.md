# Armory Download Manager Lite

Runs on **Android 5.0 or newer**. A smaller version of Armory Download Manager without the AI
assistant, VPN and built-in video player. It installs next to the full app.

## What is inside
- **Downloads:** up to 32 connections per file, pause and resume, queue, speed limit, Wi-Fi only.
  Keeps going with the screen off and picks up again after network changes.
- **Browser:** uses Android System WebView (the Chromium engine), with ad and tracker blocking
  and a "Media" button for direct video and audio links.
- **Live:** record HLS (.m3u8) live streams. Watching opens your own video player app.
- **Accent color:** eight choices in Settings.
- Finished files are saved in `Download/Armory` and open in your other apps.

## Android 5 notes
- On Android 6 to 9 the app asks for Storage permission so it can save into Download/Armory.
- Android 5 and 6 phones that never got system updates do not trust some newer website
  certificates (for example sites using Let's Encrypt). Such links fail with a security error.
  Updating Android System WebView from Google Play fixes the Browser tab but not plain downloads.
- Android 5 has no per-app battery setting, so nothing needs allowing there.

## Get the APK from GitHub
Use a **new** repository so it does not mix with the full version.
1. Create a new repository on github.com (tick "Add a README file").
2. **Add file > Upload files**, choose `ArmoryDownloadManagerLite.zip`, then **Commit changes**.
3. **Add file > Create new file**. Name it exactly `.github/workflows/build-apk.yml`,
   paste the contents of `build-lite-apk.yml`, then **Commit changes**.
4. Open the **Actions** tab and wait for "Build Lite APK" to finish with a green tick.
5. Open **Releases** on the repository page and download `ArmoryDownloadManagerLite.apk`.
6. Open the file on your phone and allow installing from your browser when Android asks.

If the build fails, open the failed run, tap the red step and copy the error text.

## Limits
- Download speed is capped by your connection and by the server. Extra connections help only
  when the server supports partial requests.
- Encrypted or DRM protected streams, DASH streams, HLS with separate audio or byte ranges
  cannot be recorded.
- The ad blocker works by domain. It cannot remove ads served from the same domain as the video.
- Wi-Fi and mobile data are not combined.
- This is a debug build for your own devices. Each GitHub build is signed with a new key, so
  uninstall the old version before installing a newer one (files in Download/Armory stay).

## Third party
- Optional block list downloaded in the app: StevenBlack/hosts (MIT).
