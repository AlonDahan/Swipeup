# Swipeup

Native Android 10+ photo and video review. No network permission, tracking, ads, subscriptions or custom server.

1. Install Swipeup.apk and grant media access. Choose a month. Tap or hold a card to preview inside Swipeup. Pinch or double-tap a photo to zoom, or tap a video for playback controls. Back returns to the same card without deciding. Swipe left to skip or right to approve. Undo the latest decision before exporting.
2. Tap **Copy approved** to export pending approvals across months. Keep the app open. Originals stay untouched. The confirmation estimates extra space before duplicate checks. This uses additional local space in Pictures/Swipeup and Movies/Swipeup.
3. In [Google Photos device folder settings](https://support.google.com/photos/answer/6193313), enable Backup and select Swipeup under Back up device folders. Check both pictures and videos. Google Photos controls upload, account quota and timing. Verify cloud status there before relying on any backup.

Camera backup can be automatic when Google Photos Backup is enabled. Disable other sources where possible. If your camera folder cannot be excluded, move its contents yourself to an unbacked folder before enabling Backup or keep automatic backup off and manually select the Swipeup folder contents in Photos and tap Back up now. Skipping never affects existing cloud items.

Each unique SHA-256 content digest gets one deterministic export name. Keep exported files in place. Local history survives restarts but clearing data or uninstalling resets it. Swipeup cannot inspect Google Photos for preexisting uploads or guarantee cloud deduplication.

Allow notifications for month-end reminders. Android can delay delivery without Alarms & reminders special access or while force stopped.

## Build
With JDK 17, Android SDK platform 35 and build-tools 35.0.0, set ANDROID_HOME and run bash build.sh. The local signing key is generated once in build/ and should be kept private. Actions creates a fresh test key on each runner. Switching keys requires uninstalling and loses progress. For updates use the same local key.
