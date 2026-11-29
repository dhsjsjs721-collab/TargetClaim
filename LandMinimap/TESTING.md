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

## 0.6.0 additions
- Client self-test also checks compressed region round-trip, corruption non-overwrite, and strict legacy surface migration.
- CI builds and tests the updated UnifiedAntiESP and UnifiedAuth modules. Actual server packet captures and live GPU backend tests remain required.
- Capture stale actions before a clan/world switch; replay them after rotation and verify rejection. Check invisible/spectator/vanished allies and absence of private traffic before auth. Check opt-out and consent expiry during view, and packet lengths at 1600 terrain cells.
- Compare GPU and CPU modes on GL/Vulkan. Verify native marker depth and camera projection, hot resource reload, disconnect/reconnect, and map cache I/O failure recovery. Record FPS, p95 frame time, heap, disk usage, bandwidth and tick time against 0.5.0 under identical workload.

- Bridge self-test validates session stability, clan/world isolation, leave/rejoin and reconnect rotation. Use /landmapstats reset before each server benchmark; the reported KiB/s covers only successfully sent LandMinimap payloads, not transport overhead.

## 0.7.0 UI checks
- Pure Java layout checks cover 84 viewport/sidebar combinations and scroll bounds. Test in Minecraft at GUI scale 1–4, narrow window, 16:9 and ultrawide; exercise collapse/expand, map drag and cursor-anchored zoom, search, Cyrillic labels, new marker placement, deletion confirmation, keyboard and panel scrolling.
- Verify HUD corners with boss bars, subtitles, chat, scoreboard and hotbar. Check map labels and GPU fallback at 60+ markers, team selection including other dimensions, and private data disappearing after auth/scope expiry. UI automation and screenshots are not supplied by headless CI.

## 0.8.0 navigation acceptance
- Exercise drag with/without inertia; wheel around a fixed pixel; rapidly alternate zoom directions and mouse positions; follow yourself and a visible ally, switch dimensions or remove ally access; verify map closes on scope change. Test back/forward after layer and coordinate jumps, close/reopen, distance ruler and offscreen indicators. Check shared request rate (>=550 ms) and exact viewport after settling. Compare p95 frame time in stationary and moving maps; no live benchmark is available in CI.
