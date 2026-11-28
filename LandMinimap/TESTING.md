# 0.5.0 validation
CI builds with Java 25 and runs the client geometry/cache smoke test. It also builds UnifiedAuth with the public authentication contract. This is not a live-server certification.
## Staging acceptance checklist (not executed by CI)
- Install updated UnifiedAuth, enabled UnifiedAntiESP, MinecraftUnified and Bridge; verify no packets before password + PIN and on dependency disable.
- Check two different clans, hidden players, team departure/rejoin, dimension changes and reconnect; capture packets and verify no foreign data.
- Deny, grant, revoke inventory consent; check expiry, death, disconnect, viewer/owner clan changes.
- Verify circle/square, zoom under cursor, drag, map scale, markers, claim labels, death history and voice activity.
- Verify surface/cave independence, negative coordinates, unknown tiles, ore anonymization, existing cache and markers backup.
- Measure client FPS/frame time, disk and memory, server tick duration and bytes per player with representative exploration. No performance numbers are claimed yet.
- A legacy 0.4.1 surface cache may contain previously scanned cells; archive it for a strict new exploration session. Never silently delete existing user files.
