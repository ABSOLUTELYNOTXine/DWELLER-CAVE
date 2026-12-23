# Behavior and environmental interaction

## Three personalities, one species

Raymond has three individual behavior profiles. They are not separate entity types and do not use separate navigation or animation systems.

| Profile | Purpose | Main distinction |
| --- | --- | --- |
| Curious | Investigates people and their activity before deciding what to do. | Strong exploration and social interest; a sudden close approach may frighten it. |
| Ordinary | Preserves the inherited Vorax behavior. | This is the compatibility baseline. |
| Aggressive | Treats possible threats as urgent and pursues more readily. | Faster recognition and less time spent observing; retreat is uncommon unless badly weakened. |

Natural encounter weights are configurable. The initial defaults are 25 / 50 / 25 for curious, ordinary, and aggressive. A direct summon uses the ordinary profile unless entity data is supplied. The chosen profile is synchronized and saved with the entity, so unloading or restarting a world does not reroll its personality. Older saved entities without a profile load as ordinary.

All profiles continue to share the same perception, route graph, locomotion, procedural pose, collision and combat implementation. Profile-specific decisions should stay small and explicit rather than growing into three copies of the AI.

## Curious profile

A curious individual is not tame and does not obey commands. For a direct in-game comparison, summon profile IDs 0 (curious), 1 (ordinary), and 2 (aggressive) using the commands in `DEVELOPMENT.md`. It may observe a player, choose a nearby route point, approach to investigate, and watch from a short distance. Calm encounters gradually build a small, individual familiarity record keyed to the player's UUID. Threatening the creature reduces that familiarity.

Familiarity is not an ownership flag or a guaranteed friendship state. It changes the preferred observation distance and can influence later reactions. The current implementation is a foundation for longer-term social behavior, not a complete attachment system.

A curious individual also records wooden doors that a player places while the creature is within 64 blocks. The record is stored in that individual's player memory, bounded to eight doors per player, and survives save / unload. When a familiar player is behind one of those doors, the creature can stop to listen and begin a slower hand-strike sequence even during the stalking / investigation phase. During the same phase it can open wooden trapdoors and fence gates, and breach a glass obstruction when that is the selected route. A door receives the slower familiar-shelter reaction only when its owner is also familiar to that individual. Pre-existing houses built before the creature witnessed them are not automatically attributed to a player yet.

Sudden movement directly toward a nearby creature can trigger a startle response. Depending on its state, it may retreat or become defensive. A curious individual avoids the inherited execution-style bite. Its rare grab uses a short inspection pause and a low-force release, after which it tries to leave the encounter. It can still defend itself when provoked.

## Ordinary profile

The ordinary profile retains the inherited Vorax behavior as closely as possible. Its stalking, pursuit, attack timing, grab probability, memory and retreat logic remain the baseline against which future changes are compared.

Avoid changing these defaults while adding behavior to the other profiles. A shared fix to navigation or collision should affect all three consistently.

## Aggressive profile

An aggressive individual recognizes potential threats sooner, spends less time in the initial observation phase, and is more likely to continue a pursuit. It uses the existing strike and grab systems with stronger weighting. The profile does not create a separate movement system or bypass collision checks. It may still retreat when severely weakened or when the encounter becomes untenable.

## Social memory

The current memory stores a bounded set of player UUIDs with familiarity and recent interaction timestamps. It is saved in the entity's NBT. It is intentionally small and does not store private player information beyond the game UUID already associated with the interaction.

Future work can expand the model with remembered shelters, repeated encounters, player actions, and learned preferences. It must remain independent from taming, ownership, and command-following.

## Glass breaching

Glass is a weak obstruction, not a narrow doorway. The creature should make an opening large enough for the complete current body posture and then cross it.

The dedicated `GlassBreaching` planner:
1. checks that glass is the immediate route obstruction;
2. derives the opening width and height from the current body AABB;
3. scans contiguous glass layers along the travel direction, with depth derived from the current body's AABB length along that axis (bounded to a safe maximum);
4. refuses to destroy non-glass blocks or protected blocks;
5. checks that the complete body can occupy the space beyond the opening;
6. destroys only the glass blocks selected by the plan.

The default `vorax:breachable_glass` tag includes vanilla clear, tinted and stained glass plus their pane variants. Mod authors can add compatible glass blocks through the same tag. The planner handles openings along all six axis-aligned directions by using the two AABB dimensions perpendicular to travel and the body extent along travel. Its in-game behavior is not yet validated.

## Other environmental interactions

These are design requirements, not all completed features:

- Doors: implemented first pass. A running chase can shoulder-breach a closed wooden door while retaining movement momentum. A curious individual near a remembered, player-placed familiar door pauses to listen, then uses a slower hand-strike sequence. Door placement witnessed within 64 blocks is saved in that individual's social memory; the record is bounded and persists through NBT. Both halves of a door are normalized to the lower-half position. Iron doors are excluded.
- Trapdoors: implemented first pass. Wooden trapdoors are opened instead of destroyed; iron trapdoors are neither opened nor treated as ordinary barricades.
- Fence gates: implemented first pass. Closed gates are opened rather than destroyed.
- Cobwebs: the current locomotion slows while the body overlaps a cobweb instead of tearing down unrelated webs.
- Low obstacles: continue to use the existing support-surface step/climb route logic; it still needs more in-game characterization.
- Low obstacles: step or climb over them when the existing movement system can do so.
- Obstacle jumps: a separate `ObstacleJump` planner now considers a grounded hop only after the support-surface route has stalled. It requires a low, finite obstruction and a reachable, supported landing area. The jump is non-combat and has its own cooldown and failure recovery.

All destructive behavior must respect `mobGriefing`, Forge destruction hooks, block entity restrictions, and block-specific protections. The entity must not destroy surrounding wall material simply because it wants to pass through glass.

## Obstacle jump implementation

`ObstacleJump` is separate from the inherited combat `Pounce` type. It is only considered while grounded on a floor in a locomotion phase (stalking, hunting, retreating, or banking), upright, idle, and after repeated incomplete route searches. It skips doors, trapdoors, gates, cobwebs, and tagged glass so their dedicated interactions remain authoritative.

The planner checks the collision-shape height and thickness, requires room for the body before takeoff, searches nearby floor cells beyond the obstruction, and evaluates a staged vertical takeoff / horizontal crossing / landing trajectory using the tucked body bounds. For diagonal approaches, distances to the near and far faces are projected by dividing the axis displacement by the direction component, with tests for both travel signs. Each segment must stay inside loaded chunks and the world border, avoid block collision and liquid, and end above a valid support surface. A failed plan or interrupted trajectory clears the state and applies a cooldown. The action has no target damage or attack effect.

## Verification still required

A successful build is not in-game proof. Test each profile separately in a disposable Forge 1.20.1 world and check:
- that profiles, familiarity, and remembered door locations persist through save, unload and reload;
- that the ordinary profile matches the inherited behavior;
- that a calm curious encounter does not immediately turn into combat;
- that a curious individual can open a wooden trapdoor / gate or clear route-blocking glass while investigating, without entering its combat phase;
- that a sudden approach can produce both retreat and defensive reactions;
- that a curious grab releases gently and does not inherit the ordinary throw;
- that aggressive recognition does not create a wall-penetrating shortcut;
- that obstacle jumps only occur over finite low obstacles, never over gaps or through ceilings;
- that a cancelled / obstructed jump recovers without leaving the creature in an airborne action;
- that glass openings scale in both cross-section and depth with posture, clearing the whole body for floor, wall and ceiling travel directions;
- that multi-layer glass is handled without destroying stone, wood or other surrounding blocks;
- that known wooden doors get the slower inspection behavior whether the ray hits their upper or lower half, while iron doors / trapdoors remain untouched;
- that cancelled destruction events leave the world unchanged and trigger a safe retry.

Do not mark a behavior complete until its failure and cancellation paths have also been exercised in game.
