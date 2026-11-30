# Integrated Native Arena — hub 1.12.7

The arena is built into the hub; no separate native-arena JAR is needed or compatible. Install Carpet 26.3 and Fabric API alongside the hub. The following is the preserved Native Arena documentation; older install/version instructions refer to the standalone releases, not this merged build. The supported model IDs are 0–7. Use an unpublished local world, prepare the bot and kit, then choose a model in the Down menu. The player fights manually by default.

# Native Arena 0.3 — Minecraft Java 26.3

Independent local training opponent, NOT a client automation module. Requires Fabric Loader 0.20.1+, Fabric API 0.166.2+26.3, Java 25 and [Carpet 26.3](https://modrinth.com/mod/carpet/version/yt9oDFOj). Do not install the existing client hub for this test. Use a disposable unpublished superflat world with cheats enabled. No public-server support.

1. Create a flat enclosed training room. In chat, enable offline fake players with `/carpet allowSpawningOfflinePlayers true`.
2. In survival, look toward the arena and spawn the reserved Carpet player: `/player LOL_Arena spawn at ^ ^ ^4`. If needed, use coordinates instead of local coordinates.
3. Equip both players with unenchanted netherite sword and all four armor pieces using creative inventory or the vanilla commands below. Both offhands must be empty; no potions, food or shields. Use a fresh bot and full health. Disable natural regeneration in this disposable world (`/gamerule natural_regeneration false`; if the game version uses a different rule identifier, use command completion).
4. `/lolarena start 2` chooses Agent 2. Agents 0–3 are available. Fight manually. `/lolarena stop` stops the bot; `/player LOL_Arena kill` removes it.

Example vanilla equipment commands, run once with @s and once with LOL_Arena in place of @s:
```
/item replace entity @s weapon.mainhand with minecraft:netherite_sword
/item replace entity @s weapon.offhand with minecraft:air
/item replace entity @s armor.head with minecraft:netherite_helmet
/item replace entity @s armor.chest with minecraft:netherite_chestplate
/item replace entity @s armor.legs with minecraft:netherite_leggings
/item replace entity @s armor.feet with minecraft:netherite_boots
```

The actual server Player physics handles movement, armor, critical damage, durability and knockback. Carpet implements the fake player's inputs, with different network scheduling from a connected client. The four 187-parameter networks are the original Arena 0.2 weights, not retrained on Minecraft. Feature mapping is approximate (notably server velocity, floor height and timing); bot target selection is restricted to the single human in a private world. No client rotation or input control. This is a transfer experiment, not a demonstrated 1:1 player-client replica. No Minecraft runtime playtest or new training run is claimed. Game rules and effects are not reset automatically.

In 26.3 the previous invulnerableTime field is not the damage cooldown. The read-only LivingEntity.damageCooldownTime accessor supplies the original model feature; it does not change immunity. See https://minecraftdocs.dev/systems/entities/damage-and-death .

## 0.4 — Native data collection and offline training

Use a disposable unpublished superflat world. Disable natural regeneration, use peaceful arena conditions without hazards, no other players or mobs. Spawn `LOL_TrainA` and `LOL_TrainB` using Carpet, on flat ground 3–6 blocks apart, in survival. Switch the human to spectator. Run `/lolcollect 1000` (maximum 10000); `/lolcollect stop` stops. The existing /lolarena mode and collection are mutually exclusive. The collector equips only reserved bots with fresh unenchanted netherite kits and uses actual Minecraft physics. It resets the bots between rounds and waits 30 ticks for normal cooldowns. Rounds end at <=5 HP or 480 ticks (timeouts are draws), not death; unexpected deaths/disconnections abort the incomplete round. The original networks 2 and 3 supply actions with 12% exploration. Each transition is recorded from the native server at four-tick intervals, with terminal observations when applicable. Data are in logs/lol-native-*.jsonl; writes run on one bounded background worker. Complete queued writes can be lost on abrupt exit. No raw identifiers, no human input automation.

Train offline (Python 3 + numpy): `python train_native.py logs/lol-native-....jsonl --steps 2000 --output native_candidate.bin`. The script initializes the original network, applies minibatch DQN updates with a lagged target and reports held-out TD error on later completed rounds. It writes a candidate of 187 little-endian float32 parameters. This is an experimental offline baseline, not a guarantee of higher win rate. It does not load candidate weights automatically or update the hub. Actual native collection has not been run yet; the current setup supports integrated-world trials, not unattended dedicated server scaling. Verify arena setup and no regeneration before collecting. For high fidelity at the client packet level consider PuppetPlayers; fake-player input timing differs from a connected client.

## 0.5 — Gated Arena 0.4 opponents

The four stored opponent models match hub 1.12.5 exactly. Stage 0.4 completed 10 million *additional simulated* rounds toward a target of 100 million. Only Agent 3 passed both fixed-suite promotion and held-out promotion checks (77.20% to 83.93% held-out score); agents 0–2 retain the 0.3 weights. No native retraining is claimed. `lol_native_arena:local_opponent_v1` is a read-only Fabric object-share predicate identifying the registered bot by server identity and UUID only during an active private human-vs-bot duel. Cleared on stop, invalid environment or world shutdown; no public-server use. Collector sessions do not register. Install hub 1.12.5 optionally for existing local practice modules; start the duel with `/lolarena start 3` and use R after closing chat. Stop with `/lolarena stop`. Do not use external players as targets. Compile/test results do not certify an in-game duel.

## 0.6 — Eight opponent variants and duel reports

IDs 0–3 keep the gated models, 4–6 select experimental rejected candidates, 7 selects the former Agent 3. `/lolarena start 0` through `/lolarena start 7`. Model hashes match the published versioned browser catalog. No live downloads in Minecraft; all are bundled to allow offline, reproducible tests. On stopping a private duel, observed health decreases and mean center distance are reported; up to 2400 tick observations are saved in logs/lol-duels as CSV with a separate text summary and model hash. This is not exact hit attribution and skips missing or invalid samples. IO is bounded and asynchronous; abrupt shutdown or a full queue can lose reports. No changes to combat rules, training or client input. Actual in-game runtime not verified.

For hub 1.12.8: after spawning LOL_Arena in a disposable unpublished world, use `/lolarena prepare` to equip the bot. Both players must be in survival. Equip yourself manually. Start a model from the menu. R/U display the actual eligibility failure; Save diagnostics includes the last reason.
