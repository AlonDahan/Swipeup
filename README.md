# Swipeup

Swipeup is a native Android 10+ app for organizing and staging local photos and videos. It does not have Internet permission. There are no ads, accounts, subscriptions or custom servers. Google Photos and your browser open only on request.

## Install or update

Download the APK from [Releases](https://github.com/AlonDahan/Swipeup/releases/latest). **Settings → Check for updates** opens that page. Update in place to retain your local history. Android requires a matching signing certificate. The public release certificate matches the direct 1.6 download. A temporary CI test build may have a different signature. Do not uninstall to work around a signature mismatch without preserving your history first.

## Review at your own pace

Each new session opens in **Organize**. **Backup** remembers its own progress and month. Left and right month arrows move earlier and later through available months, including completed ones. Tap the month for the year grid, then the year to jump to another year. **Newest** (left) and **Oldest** (right) jump straight to the newest or oldest undecided item in the current mode and filter. These shortcuts set the order within months for that mode and keep previous decisions. When everything is complete they open the corresponding end of the calendar. The last decision automatically opens the next later unfinished month in the current mode and filter. A banner names both months. If only earlier months remain, the most recent of those opens. Reviewing a completed month manually keeps it open. Use **Undo** to go back and reverse your last decision.

- In **Organize**, swipe right to keep or left to mark for deletion. **Backup** uses right to approve and left to skip. Drag slightly to compare with the next card. Release before 32% of the card width to cancel.
- **Undo** reverses up to 20 recent choices per mode, including across months and restarts. File operations are not undoable here.
- Tap a card to preview it. Photo cards and previews decode the source file at display size. Pinch or double-tap to zoom. **1:1** displays one source pixel per screen pixel in preview and comparison. Pan to inspect the original detail. The app reads the visible area again when zooming. Tap a video for playback controls. If there are multiple unreviewed photos within ten seconds of the current photo, **Compare** or long-press to view up to eight. Tap the numbers to cycle through pairs, then pan or zoom either photo to adjust both. This groups by timestamp, not by face or image recognition. Choosing one keeps or approves just that photo. Others remain undecided.
- **New** shows unreviewed files first seen since the previous session, including files captured long ago. The first scan establishes a baseline. Newly granted access or edited items may count as new. **All months** exits the filter.
- After completing an Organize month, **Review kept for backup** opens eligible kept items for that month. No automatic backup. Existing copies, duplicates and previously decided items stay out of the queue.
- The primary button operates on the displayed month. A separate **Review all** link includes the other months in the current filter. Batches contain at most 500 items. Review the scope, count and size before confirming. If an item is both marked and approved, choose which pending action to retain. A further confirmation is still required.

## Deletion

The small trophy in **Organize** tracks photo marks across months and restarts until you finish a deletion. A successful **Review deletion → Delete** starts a fresh round at **0 / 6** with the bronze trophy. Existing Keep decisions and pending marks outside the batch stay in place. Canceling, an incomplete batch, or cleaning up after Copy never starts a new round. Each completed left swipe or **Mark** counts immediately. At a milestone a gradient banner centered above **Undo** shows **Well done!** first, then flips in place to show **Next goal** and your target. The 5.5-second banner stays anchored while you swipe. When Android animations are disabled the two faces appear in sequence without rotation. A short confetti burst respects the Android animations setting. Choose and preview **Lagoon**, **Midnight** or **Pearl** under **Settings → Goal banner**. Undo and keeping a photo marked in the current round reduce the count without rerolling the target. Videos and Backup decisions do not count.

Targets start at 6 and 21. The next increment is drawn once at each milestone. Bronze uses 6–15 below 150 marks, silver uses 15–30 from 150, and gold uses 30–50 from 300. The last target is capped at 500. The target stays in place until reached or the round ends.

**Top score** appears at 500 pending items, with a crystal-colored trophy. The limit includes both photos and videos across all accessible months and filters. Swipe right, undo or tap **Limit reached · Review all** to review the entire queue. Further left swipes and Mark taps leave the active card in place. A larger selection carried over from an older version stays pending and is reviewed in groups of up to 500. Nothing is deleted automatically.

**Review deletion** shows the count and size of the selected files. Tap a thumbnail for a preview, uncheck to keep, or go back to leave all marks pending. **Delete permanently removes the selected local files.** Tapping it submits the selection directly to Android. The system can skip its prompt if media management permission is granted. There is no second app confirmation or Trash option in Organize. The optional cleanup after a verified backup copy remains separate and uses Android Trash on Android 11+.

On Android 12+, **Settings → Media management → Open settings** can reduce repeated permission prompts. Android may still request access in some cases. The final in-app confirmation always remains.

## Local folders and cloud uploads

| Choice | Device behavior |
| --- | --- |
| Copy | Write a separate file to primary storage. Check available space before copying, with a 16 MiB reserve. |
| Move | Relocate the original on the same storage volume. The gallery location changes and one local file remains. There is no copy-and-delete fallback. |
| Cancel | Leave pending approvals for later. |

Photos go to Pictures/Swipeup and videos to Movies/Swipeup. Enable the Swipeup folders in [Google Photos device folder settings](https://support.google.com/photos/answer/6193313). Check upload status there. Camera backup may also upload skipped items. A verified local copy does not establish that Google Photos uploaded it. Google Photos controls the account, quota and upload timing. For strict manual selection, keep automatic backup off and use Back up now on the selected items.

- **Settings → Local copies & Google Photos** reports missing local matches for previously exported sources still present and accessible on this device. Review a source to requeue it. A new approval and confirmation are required. It cannot recover missing originals, moved files no longer present, or remote files. Grant complete media access for reliable matching.
- **Delete originals after Copy** defaults to off. When enabled, it checks newly copied photos and prompts per batch. It rechecks both files before cleanup. Videos, skipped files, old duplicates and Move operations are excluded. The Swipeup folders are excluded from Organize.
- **Last operation** records progress on device, including failed, interrupted and unconfirmed items. After an interruption the app reconciles accessible files and offers another review of matching pending choices. There is no automatic replay of deletion, cleanup or movement. A system dialog may already have completed a change before the app could record it. Check your gallery in that case.

## Progress, performance and privacy

**Settings → Transfer decisions** uses Android's document picker. Export saves a private text file with content fingerprints, sizes and Keep, Skip or pending backup choices. Store it securely. Import hashes accessible files with matching sizes and offers to merge unique matches without overwriting existing decisions. It does not transfer media, deletion marks, cloud status, history stacks or executed operations. File contents must match byte for byte. Large videos can take time to verify.

A swipe updates the current month's queue and pending count. Android 11+ refreshes reconcile accessible MediaStore IDs and generations, loading full metadata only for new or changed rows. Android 10 and explicit **Sync device folders** perform a full metadata scan. Backup checks collision groups by SHA-256 and compares against accessible destination files. A fresh check runs before file operations. Every photo copy is read back and checked against the source digest before publication. Google Photos controls the upload quality separately. Similar images with different bytes remain distinct. Organize shows each source file separately.

Allow notifications for the last day of each month at 19:00 local time. Android can delay reminders without exact alarm access or while the app is force stopped.

## Build and verification

With JDK 17, Android SDK platform 35 and build-tools 35.0.0, set ANDROID_HOME and run `bash build.sh`. The script runs unit tests, builds build/Swipeup.apk and verifies the signature. Keep the private signing key outside version control. The gitignored local test keystore is created automatically when missing. A newly generated key cannot replace the established release identity.

Push builds upload **Swipeup-test** using a disposable runner key. A disposable Android 14 emulator tests upgrading a 1.9.2 fixture signed with the same runner key, then exercises the review flow with synthetic media. Never run the emulator script on a personal device. Only the release APK is intended for long-lived installs.

Release builds are signed in a trusted workspace. Run `bash verify-update.sh path/to/Swipeup-version.apk` to verify the pinned certificate, package ID, version and alignment before publication. The release workflow checks the published APK again and uploads the verified **Swipeup-update** artifact. No signing key is sent to GitHub.
