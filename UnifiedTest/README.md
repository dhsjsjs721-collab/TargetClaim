# UnifiedTest 1.0.0 — isolated public test backend

**Do not install sandbox role in a production backend.** A different Bukkit world in the same JVM is not a security boundary: clans, inventories, economy and plugins may still share state. Use a second Paper/Purpur 26.3 Java 25 server folder and a proxy. No production files, playerdata, databases, plugin secrets, world copies or OP lists are imported.

## Setup
1. Install UnifiedTest-Gateway on the production backend, leave role `gateway`, set `main-server` and `test-server` to actual proxy backend aliases. UnifiedAuth with the isAuthenticated(UUID) API is required for gateway transitions.
2. Provision a fresh private test backend with level-name=land_test, level-type=minecraft:flat, a separate seed, separate data folder, whitelist/OP list, firewall only allowing the proxy. Configure proxy authenticated forwarding (Velocity modern forwarding or secure equivalent); do not expose offline-mode backend ports. Deny untrusted backend plugin messages and direct proxy switching that would circumvent authentication policy.
3. Install UnifiedTest-Sandbox on test backend. Change role to sandbox, sandbox.acknowledge-isolated-backend to true; confirm the world name. Never share databases, economy, clan data, inventory sync, credentials or filesystem with production. If using UnifiedAuth on the sandbox, configure an independent store and set sandbox.require-unified-auth=true. Otherwise proxy must authenticate users before joining the test backend.
4. For actual production event plugins, use separate copies/configs and independent data only. This repository does not contain the original four-hour event system or its original models. Four original **demo** models are included, not replicas.

## Commands
- /test — all authorized players; transfer from main to test. On test returns to test spawn.
- /test exit — return to main through proxy; no items, game modes or permissions transfer between independent playerdata stores.
- /gm 0|1|2|3 — self only on test, no OP or global permissions.
- /testkit — test items only.
- /testevent list, status, visit [name], start <name> — four models meteor, ruins, raid, crystal. No production rewards. Global manual cooldown, one active event at a time. Automatic rotation every four wall-clock hours while backend online and at least one player is present. Default duration 20 min. Skipped empty slots are not replayed.
- Event plots are fixed, generated at startup (17×17 each), in a fresh flat test world. Do not store builds in the demo plots. Models are generated blocks, not imported schematics.
- Install no inventory sync, cross-server permission/economy bridge, production database, shared operator list or cross-server commands on test. Ordinary players never receive OP. The gateway descriptor registers ONLY /test, so production /gm and other existing command registrations are not overridden. Sandbox jar/role mismatch fails closed.

## Verification
Build and policy tests in CI. A live proxy, independent backend directories and packet/reconnect checks are required before deployment. No server has been automatically deployed or reconfigured.

Additional test-only commands: `/testfly`, `/testheal`, `/testtime day|night`, `/testweather clear|rain|thunder`. The two jars must not be installed together on the same backend.
