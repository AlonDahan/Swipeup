# Swipeup

Swipeup is a native Android 10+ app for reviewing local photos and videos a month at a time. It has no network permission, tracking, ads, subscriptions or custom server.

## Review at your own pace

Grant media access, then choose **Backup** or **Organize**. Tap the month to see how many items are left in each month. Both modes remember their own decisions, selected month and last swipe. You can close the app mid-month or finish a small batch now and return later.

- Tap or hold a card to preview inside Swipeup. Pinch or double-tap photos to zoom. Tap a video for playback controls.
- Drag a little in either direction to compare with the next photo or video thumbnail. The next image becomes fully visible at 16% of the card width. Release before 32% or slide back to the center to cancel. The action applies to the original card only when you release past the threshold.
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

Swipe right to keep, left to mark for deletion. **Review deletion** shows thumbnails of the marked originals across all months. Uncheck any you want to keep and choose **Continue**. The next dialog shows the exact count. **No** leaves the remaining marks for later. No swipe removes a file.

After **Yes, delete**, Android 11+ asks to move the selected originals to system Trash. On Android 10, removal is permanent and Android may prompt for each file. Use caution with unbacked media. The app excludes its own destination folders from review in both modes. Decisions are independent, so removing an original in Organize may make a pending Backup approval unavailable. Check your backup first.

## Device sync

Swipeup checks accessible MediaStore entries on resume and listens for changes while in use. New or edited items enter the queue. Review history survives restarts and in-place upgrades. Clearing app data or uninstalling clears that local history. Previous approvals are preserved on cancellation.

Backup compares files of equal size using SHA-256 and caches fingerprints locally. Exact matches already in the destination folders are excluded, including files placed there outside Swipeup. Similar photos with different bytes can be reviewed separately. Organize shows distinct source files individually so you can decide what to keep. File access restrictions, edits or a rebuilt MediaStore index can affect matching. Device sync cannot inspect Google Photos for existing uploads or verify cloud backups.

## Build and test

With JDK 17, Android SDK platform 35 and build-tools 35.0.0, set ANDROID_HOME and run `bash build.sh`. The script runs scheduling and review checks, builds build/Swipeup.apk and verifies its signature. Keep the locally generated build/debug.p12 private and reuse it for in-place updates. GitHub Actions generates a new test key on every fresh runner. APKs signed with different keys cannot update each other in place.

The GitHub Actions workflow uploads the APK and runs a smoke test with synthetic media in a disposable Android 14 emulator. Do not run the emulator test against a personal device.
