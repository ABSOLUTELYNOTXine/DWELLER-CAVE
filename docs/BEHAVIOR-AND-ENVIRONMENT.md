# Behavior and environmental interaction

## Three personalities, one species

Raymond has three individual behavior profiles. They are not separate entity types and do not use separate navigation or animation systems.

| Profile | Purpose | Main distinction |
| --- | --- | --- |
| Calm (legacy profile ID 0) | Almost friendly and socially curious; reluctant to start combat. | Usually observes or withdraws, but can still defend itself dangerously when cornered or threatened. |
| Ordinary | Preserves the inherited Vorax behavior. | This is the compatibility baseline. |
| Aggressive | Treats possible threats as urgent and pursues more readily. | Faster recognition and less time spent observing; retreat is uncommon unless badly weakened. |

Natural encounter weights are configurable. The initial defaults are 25 / 50 / 25 for curious, ordinary, and aggressive. A direct summon uses the ordinary profile unless entity data is supplied. The chosen profile is synchronized and saved with the entity, so unloading or restarting a world does not reroll its personality. Older saved entities without a profile load as ordinary.

All profiles continue to share the same perception, route graph, locomotion, procedural pose, collision and combat implementation. Profile-specific decisions should stay small and explicit rather than growing into three copies of the AI.

## Calm profile (legacy ID 0)

The first profile is being redefined as calm rather than merely curious. It should be almost friendly by large-animal standards: curious, socially responsive, and reluctant to initiate combat. It is not tame, harmless, or safe to touch. If cornered, startled, or repeatedly threatened, it can still defend itself with severe consequences.

The serialized profile ID remains 0 so old worlds keep their saved personality. The Java enum and configuration key still use the legacy name `CURIOUS` / `curiousWeight` for compatibility; the player-facing behavior name will be migrated separately. The current implementation already provides familiarity, observation, investigation and startle/retreat behavior, but the complete calm profile still needs tuning and testing.

For a direct in-game comparison, use profile IDs 0 (calm), 1 (ordinary), and 2 (aggressive) with the commands in `DEVELOPMENT.md`.

Familiarity is not an ownership flag or a guaranteed friendship state. It changes the preferred observation distance and can influence later reactions. The current implementation is a foundation for longer-term social behavior, not a complete attachment system.

A curious individual also records wooden doors that a player places while the creature is within 64 blocks. The record is stored in that individual's player memory, bounded to eight doors per player, and survives save / unload. When a familiar player is behind one of those doors, the creature can stop to listen and begin a slower hand-strike sequence even during the stalking / investigation phase. During the same phase it can open wooden trapdoors and fence gates, and breach a glass obstruction when that is the selected route. A door receives the slower familiar-shelter reaction only when its owner is also familiar to that individual. Pre-existing houses built before the creature witnessed them are not automatically attributed to a player yet.

Sudden movement directly toward a nearby creature can trigger a startle response. Depending on its state, it may retreat or become defensive. A curious individual avoids the inherited execution-style bite. Its rare grab uses a short inspection pause and a low-force release, after which it tries to leave the encounter. It can still defend itself when provoked.

## Ordinary profile

The ordinary profile retains the inherited Vorax behavior as closely as possible. Its stalking, pursuit, attack timing, grab probability, memory and retreat logic remain the baseline against which future changes are compared.

Avoid changing these defaults while adding behavior to the other profiles. A shared fix to navigation or collision should affect all three consistently.

## Aggressive profile

An aggressive individual recognizes threats sooner and uses more assertive pursuit tactics. It should still stalk, but its stalking is much harder for the player to notice: brief, obscured micro-appearances should make the player feel watched without giving away a clear position. It should use the cave route graph to circle behind the player, then choose between the existing twitch/freeze pose or an immediate loud attack. It may use dead ends and route pressure to cut off escape paths. The separate sound for a freeze is not specified yet and must remain an open input until its recording is supplied. It must never gain wall-penetrating vision or ignore acoustic/visual evidence rules.

These stalking, flank, and freeze decisions are approved design requirements, not yet implemented.

## Vision and cave acoustics

Visual recognition is directional and always requires an unobstructed block ray. The primary cone is 130 degrees wide; the delayed peripheral cone extends to 220 degrees total. Visual recognition is capped at 32 blocks. Hearing is separate and omnidirectional: walking footsteps have a short range (22 blocks), sprinting is louder (44), swimming movement has its own range (28), block placement is louder (48), and block breaking can carry up to 80 blocks.

A noise is an approximate acoustic point, not live knowledge of the player's current position. Its bounded propagation field follows connected, collision-free cave cells: it can bend around a connected corner but cannot cross a sealed solid divider. The sound cue turns attention toward the source; the Hunter then follows the last heard position and searches. Crouched movement emits no footsteps, allowing a player who has broken line of sight to withdraw quietly. Breaking or placing blocks still makes noise even while crouched.

The current acoustic field is a bounded cave-connectivity approximation, not a full reverberation or wave-physics simulation. In-game tuning is still required for large chambers, doors, fluids, and multiple simultaneous sound sources.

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

## Wildlife prey

When there is no committed player target, the ordinary and aggressive profiles can select adult villagers, cows and sheep that are visible in a dark, covered cave. Selection is directional and requires an unobstructed voxel ray plus a reachable support-surface route. The chosen animal remains committed while it is valid; routine scans do not switch to a more convenient animal. A short jaw wind-up then deals normal mob damage through the LivingEntity damage pipeline. The curious profile approaches and observes rather than attacking. Player prey always takes priority and continues through the existing ServerPlayer-only pursuit, social memory and capture code. The zombie remains detour is intentionally unchanged.

## Targetless cave investigation

When there is no player target, the Hunter now alternates short, reachable cave-wander routes with sensory pauses. During a pause it checks recent acoustic events first, then fresh scent marks from nearby players. Acoustic clues use the existing cave-propagation field; scent clues are accepted only when a bounded support-surface route connects the Hunter to the mark. Either cue is only an approximate investigation point: it can bias the next waypoint but cannot set the prey field, create a gaze lock, or start a player attack. With no usable clue, the creature performs a brief directional listen or sniff before resuming its route.

This is a first server-side sensory loop, not a complete cave ecology. Non-player sound and scent sources, richer head/ear scan control, and live-world behavior still need validation.

## Additional approved behavior requirements

- The three profiles share the exact same model, texture, and animation set. Only server-side decision-making differs.
- Once a prey is selected, routine scans must not silently switch it to another player. The lock ends when the target becomes invalid or its evidence expires.
- Add villagers, cows, and sheep as prey candidates. Generalize the target reference beyond ServerPlayer while keeping player-only grabs, social memory, and execution behavior separate.
- Targetless wandering now alternates short movement with LISTEN / SNIFF pauses. Recent acoustic events and fresh scent records on connected cave routes can bias the next waypoint, without creating a player target. More environmental signals and live-world tuning remain.
- Add a damage-only hit volume for every major anatomical model part. It must not collide with blocks or alter existing movement physics.
- Keep arrows embedded visually in the struck part and make them follow that part's authoritative transform; do not turn arrow embedding into a physical blocker.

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
