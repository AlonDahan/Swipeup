# Swipeup

Swipeup is a native Android 10+ app for reviewing local photos and videos a month at a time. It has no network permission, tracking, ads, subscriptions or custom server.

## Review at your own pace

New sessions open in **Organize**. Tap **Backup** whenever you want to select files for backup. Returning from preview or rotating the screen keeps your active mode.

Use the **left arrow** for an earlier month and the **right arrow** for a later one. Navigation skips months without eligible media, includes completed months and stops at either end. Tap the month name to jump directly to any month and see how many items are left. Both modes remember their own decisions, selected month and last swipe. You can close the app mid-month or finish a small batch now and return later.

- Tap or hold a card to preview inside Swipeup. Pinch or double-tap photos to zoom. Tap a video for playback controls.
- Drag a little in either direction to compare with the next photo or video thumbnail. The current card stays full-size under your finger, revealing the next item underneath as you drag. Release before 32% or slide back to the center to cancel. The action applies to the original card only when you release past the threshold.
- **Undo** reverses the latest available swipe in the current mode. It cannot reverse file operations.
- **Settings** includes media access, the monthly reminder and manual device folder sync. Grant access to all photos and videos for the most complete duplicate detection. Allow notifications for reminders at 19:00 local time on the last day of each month. Android may delay delivery without Alarms & reminders access or while force stopped.

## Backup

Swipe left to skip and right to approve. **Back up approved** collects pending approvals from all months in batches of up to 500. Keep the app open while it processes the batch.

| Choice | What happens on the device |
| --- | --- |
| Copy | Leaves the source in place and writes a separate copy to the primary storage. |
| Move | Asks Android for permission when required and relocates the original on the same storage volume. It remains in MediaStore for gallery apps. Its old folder and location change. If the move fails the app does not fall back to copying or deleting. |
| Cancel | Keeps approvals for later without changing files. |

Photos go to Pictures/Swipeup and videos to Movies/Swipeup. In [Google Photos device folder settings](https://support.google.com/photos/answer/6193313), select Swipeup under Back up device folders. Verify upload status in Google Photos. Google Photos controls the account, storage quota and upload timing. Automatic camera backup may upload items you skipped. For strict manual selection keep automatic backup off, select the Swipeup items in Google Photos and tap Back up now.

## Organize

Swipe right to keep, left to mark for deletion. **Review deletion** shows thumbnails of the marked originals across all months. Uncheck any you want to keep. The red button shows the selected count and confirms deletion for that group. **Cancel** leaves the marks for later. No swipe removes a file.

Android 11+ moves selected files to system Trash. On Android 10, removal is permanent and Android may prompt for each file. On Android 12 or newer, open **Settings → Media management → Open settings** and grant special access once to reduce repeated system prompts. The same screen lets you turn it off. The operating system can still require confirmation. Swipeup always requires a final tap in the review screen.

## Optional cleanup after Copy

**Settings → Delete originals after Copy** is off by default. Turn it on to review one cleanup prompt per batch of newly copied photos. The app checks the saved bytes before offering removal and rechecks both files after confirmation. **Keep originals** or dismissing the dialog leaves the originals in place. Android 11+ uses Trash. Android 10 deletion is permanent. No videos, existing duplicates, skipped items, failed copies or Move operations are included. The Swipeup folders themselves are excluded from Organize. Local verification does not confirm an upload to Google Photos.

## Device sync

Swipeup checks accessible MediaStore entries on resume and listens for changes while in use. New or edited items enter the queue. Review history survives restarts and in-place upgrades. Clearing app data or uninstalling clears that local history. Previous approvals are preserved on cancellation.

Backup compares files of equal size using SHA-256 and caches fingerprints locally. Exact matches already in the destination folders are excluded, including files placed there outside Swipeup. Similar photos with different bytes can be reviewed separately. Organize shows distinct source files individually so you can decide what to keep. File access restrictions, edits or a rebuilt MediaStore index can affect matching. Device sync cannot inspect Google Photos for existing uploads or verify cloud backups.

## Build and test

With JDK 17, Android SDK platform 35 and build-tools 35.0.0, set ANDROID_HOME and run `bash build.sh`. The script runs scheduling and review checks, builds build/Swipeup.apk and verifies its signature. Keep the locally generated build/debug.p12 private and reuse it for in-place updates. GitHub Actions generates a new test key on every fresh runner. APKs signed with different keys cannot update each other in place.

The GitHub Actions workflow uploads the APK and runs a smoke test with synthetic media in a disposable Android 14 emulator. Do not run the emulator test against a personal device.
