# SLIM-MOBILE — diagnostic v1

Personal job-search event collector for Huawei EMUI / Android. Explicit opt-in; no background upload, no message text, no audio, no IMEI, no contacts permission. The app records metadata only for user-registered recruitment conversations or phone numbers. Use only on your own device with permission; do not use for monitoring other people.

## Build
JDK 17, Android SDK 35, Gradle 8.9: `gradle :app:assembleDebug :app:testDebugUnitTest`. APK: app/build/outputs/apk/debug/app-debug.apk. CI publishes a debug artifact (not release signing). The app has no INTERNET permission.

## Device test
1. Install the APK and open. Register a work contact: local case ID (e.g. JOB-001), exact conversation title or international phone number, and source. Do not enter personal contacts. For MAX verify the actual installed package (default ru.oneme.app); the notification diagnostic displays known candidate packages only.
2. Enable notification access using the visible button in the app, then start capture. Telegram/MAX notifications are matched by exact registered title, using only the conversation title or notification title. Group summaries are excluded. Test with a consenting contact; muted or hidden notifications may not appear. No history or outgoing messages can be inferred.
3. For calls, request READ_CALL_LOG and press Import last 24h. Android may refuse this restricted permission; manually confirm stages instead. Call imports record only registered phone number matches, never raw number in event export. No recording or contact lookup. Calls alone are not interviews.
4. EMUI: Phone Manager > App launch > Manage manually > enable auto-launch, secondary launch and run in background if desired. Check capture after screen lock and reboot. Use stop capture or revoke notification access at any time.
5. Export JSON through Android document picker. Copy to SlimNet privately. Run `python server/ingest.py import events.json --db slim-mobile.sqlite3`, then `python server/ingest.py report --db slim-mobile.sqlite3`. Run `python -m unittest discover -s server -v` for backend tests. Link case IDs to actual HH vacancy IDs locally, never in Git. `python server/ingest.py link JOB-001 123456 --db slim-mobile.sqlite3` (example IDs only).

## Acceptance
Source MVP only until CI and physical Huawei tests pass. No automatic network sync, PostgreSQL write or modification of HH-DATA yet. SQLite staging and explicit export reduce the initial privacy and connectivity risk. See docs/acceptance.md.

## 0.2 diagnostics
Contact list and opt-out per contact; manual stages must match a registered channel. Russian domestic phone numbers normalize to +7. Import strict JSON. To report a half-open date interval: `python server/ingest.py window START_EPOCH_MS END_EPOCH_MS --db slim-mobile.sqlite3`. This reports events, cases and deduplicated linked vacancies, not independently verified interview sessions. No automatic transfer. Debug signing may differ between CI runs; do not uninstall a populated app without a private export.
