# Strict Blocker 3.0.0

Strict Blocker is a native Android app for scheduled app blocking, focus sessions and private habit progress. It uses Kotlin, Jetpack Compose, Room and DataStore, with layouts for phones and tablets.

## New Year 3.0.0

- Replaced the green-heavy interface with a plum, rose and warm-ivory theme.
- Added a new bunny-and-shield launcher mark, used across the splash screen, dashboard, tablet rail and Focus companion panel.
- Added a true native OpenGL ES 2 bunny companion on Home and Focus, with depth-tested geometry, articulated movement, idle animations, rotation and touch interactions.
- Removed the DNS controls, DNS preferences, VPN service registration, reboot startup and unused DNS tunnel implementation. Browser Guard now describes its supported on-device browser checks and their limitations honestly.
- Added a dedicated local Room profile database for the device profile, with editable display name and saved profile metadata; no remote account or central database is used.
- Added a guided first-run tour with five short steps and a replay action in Settings.
- Added a live Home focus overview with today's minutes, this week's minutes and completed-session count.
- Added an automatic streak counter based on the exact locally saved start timestamp. Completed days advance after each full 24 hours without daily check-ins.
- Redesigned the streak history graph with a visible day scale, readable axes, a current-run marker, historical reset points and 7-day, 30-day, 90-day and all-time filters.
- Corrected reset counting so multiple separately logged reset events on the same day are counted individually.
- Removed the Daily Notes section and manual daily check-in action from Progress; resets remain user-recorded.
- Added four focus presets: Pomodoro, Study Sprint, Deep Work and Quick Review.
- Added automatic focus-to-break cycles, manual break starts and custom focus/break durations.
- Added eight recent-task shortcuts that remain on-device.
- Added a local focus session journal with completed and interrupted sessions, retaining the most recent 180 records.
- Added a 30-day focus heatmap and a configurable weekly focus target alongside the daily target.
- Added session history export as CSV and insight summaries for recorded minutes, completed sessions, interruptions, average completed-session length and category totals.
- Added a 35-day personal-goal calendar showing saved run intervals and manually logged reset days. It does not infer behaviour.
- Added animated screen transitions and selected-tab motion to tablet and phone navigation.
- Replaced static bunny marks on Home and Focus with a native OpenGL ES 2 companion featuring depth-lit 3D geometry, articulated limbs, touch reactions, rotation and pinch zoom.
- Redesigned Settings around the local profile, profile storage, PIN changes, appearance controls, focus targets, backup and restore, permissions and About.
- Added progressive sign-in lockouts after repeated incorrect PIN attempts.
- Added ZIP export and restore for the local Room database and known DataStore files, including personal progress.
- Reduced accessibility-event scanning frequency by ignoring continuous scroll/content-change events and sampling text/focus events at most once every 700 ms. App-launch events remain immediate.

## Ten New Year features

1. Preset focus plans for Pomodoro, Study Sprint, Deep Work and Quick Review.
2. Automatic work/break cycles with a manual break option.
3. Custom work and break durations.
4. Recent-task shortcuts.
5. A local session history of completed and interrupted work.
6. A 30-day focus heatmap.
7. A weekly focus target in addition to the daily target.
8. A 35-day personal-goal calendar alongside the streak graph.
9. CSV export for the focus session journal.
10. Focus insights with totals, averages and category breakdowns.

## Data, privacy and sign-in

The app's core features remain local-first. App rules, schedules and blocked events are stored with Room. The device profile is stored in a separate local Room database. Preferences, focus history, recent tasks and personal progress use separate DataStore files. Focus session records and recent tasks use the existing focus DataStore file and are included in the standard ZIP backup. The local profile table stores display metadata only; the PIN verifier remains in device-local preferences.

There is **no cloud login, remote user database or cross-device sync** configured in this build. The profile database is local to one device and is not a multi-user or shared account service. No fake cloud sign-in screen is used. DNS/VPN filtering has been removed; Browser Guard only checks visible accessibility information in supported browser contexts and cannot guarantee coverage of every browser, embedded view or page. Page text is not uploaded.

Personal progress is a private, user-controlled goal tracker. The day counter advances from the exact locally stored start time; the app does not monitor device activity or automatically detect personal behaviour. The user records resets. Records remain on-device unless the user exports a backup.

## Backup and restore

Open **Settings → Backup and restore**.

- **Create backup** writes a ZIP containing the local database and supported DataStore files.
- **Import previous version data** accepts a Strict Blocker ZIP containing the supported database/preferences files.
- The restore flow checks the SQLite database before copying the supported files.
- Export a current backup before importing. Restoring replaces matching local app data. After a restore, fully close and reopen Strict Blocker so the database and preferences are reopened from disk.
- Backups can contain schedules, app choices, blocked events, focus totals, recent focus tasks and session journal records, a local profile, notes and personal progress. Store the file somewhere private.

This importer is not a general Android device-backup reader. It accepts this app's supported ZIP format and matching legacy file names. Older files with incompatible database schemas may still need a version-specific migration.

## Build and validation

Requirements: JDK 17 and Android SDK 36.

```bash
gradle :app:assembleDebug
gradle :app:testDebugUnitTest
```

CI builds the installable debug APK, verifies its Android APK signature with `apksigner`, uploads the artifact and runs JVM/Robolectric tests. A successful CI run does not replace installation and runtime testing on the Samsung tablet.

## Android limitations

Strict Blocker is a regular Android app, not a device-owner/MDM controller. Android can revoke permissions, stop background work or uninstall the app. Scheduled blocking reliability depends on Accessibility, Usage Access, overlay, exact-alarm and battery settings remaining correctly configured.

The application ID remains `com.aistudio.strictblocker.kzvwpq`. Version 3.0.0 uses versionCode 16. Updating an existing install in place still requires the same signing certificate as the installed version. The debug APK is signed with the Gradle debug key; a permanent release update requires the retained release signing bundle to be configured in repository Actions secrets.

## License

Apache License 2.0.
