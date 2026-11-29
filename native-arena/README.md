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
