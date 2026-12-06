# Device gate
Status: NOT RUN. Do not call this a production build.

- Build debug APK and verify CI receipt.
- Install on actual EMUI; confirm system SDK in UI, permission state and permission revoke behavior.
- Register consenting test Telegram/MAX conversations; known app package may differ. Test unrelated chats (must produce no event), group summaries, repeated updates (may represent same notification, not distinct messages), disabled capture, hidden previews, locked screen, reboot and EMUI battery settings.
- Verify title collisions: identical conversation titles are not unique identity. Use unique work titles or leave channel manual. No historical or outgoing message coverage.
- CallLog requires installer allowlisting and runtime permission; verify both SIMs and international number formatting. If denied, manual confirmation remains available. Do not circumvent restrictions.
- Export twice, import twice; same events idempotent, incompatible payload collision rejected. Inspect exported keys, ensure no names, phone numbers, body, notification keys or device IDs.
- Confirm explicit scheduled/completed/offer/hired stages manually. Never infer them from notifications or call duration.
- Confirm local deletion, permission revocation; exported files and staging DB require separate deletion.
- No network transfer in v1. Next stage: authenticated opt-in local sync, stable installation identity, PostgreSQL staging, exact HH join and safe retention.
