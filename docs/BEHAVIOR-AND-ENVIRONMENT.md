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

The serialized profile ID remains 0 so old worlds keep their saved personality. The Java enum and configuration key still use the legacy name `CURIOUS` / `curiousWeight` for compatibility; the player-facing behavior name will be migrated separately. The current implementation provides familiarity, observation, investigation, startle/retreat behavior, and a provocation gate on both normal attacks and the close-range spring path. Natural observation distance, door reactions, grab/release behavior, and profile differences still need in-game tuning.

For a direct in-game comparison, use profile IDs 0 (calm), 1 (ordinary), and 2 (aggressive) with the commands in `DEVELOPMENT.md`.

Familiarity is not an ownership flag or a guaranteed friendship state. It changes the preferred observation distance and can influence later reactions. The current implementation is a foundation for longer-term social behavior, not a complete attachment system.

A curious individual also records wooden doors that a player places while the creature is within 64 blocks. The record is stored in that individual's player memory, bounded to eight doors per player, and survives save / unload. When a familiar player is behind one of those doors, the creature can stop to listen and begin a slower hand-strike sequence even during the stalking / investigation phase. During the same phase it can open wooden trapdoors and fence gates, and breach a glass obstruction when that is the selected route. A door receives the slower familiar-shelter reaction only when its owner is also familiar to that individual. Pre-existing houses built before the creature witnessed them are not automatically attributed to a player yet.

Sudden movement directly toward a nearby creature can trigger a startle response. Depending on its state, it may retreat or become defensive. A curious individual avoids the inherited execution-style bite. Its rare grab uses a short inspection pause and a low-force release, after which it tries to leave the encounter. It can still defend itself when provoked.

## Ordinary profile

The ordinary profile retains the inherited Vorax behavior as closely as possible. Its stalking, pursuit, attack timing, grab probability, memory and retreat logic remain the baseline against which future changes are compared.

Avoid changing these defaults while adding behavior to the other profiles. A shared fix to navigation or collision should affect all three consistently.

## Aggressive profile

An aggressive individual recognizes threats sooner and uses more assertive pursuit tactics. Its implemented stalk uses the cave route graph to seek occluded positions in the player's rear sector, then performs brief obscured micro-peeks through the existing procedural pose. It keeps the same directional vision and cave-acoustics rules as the other profiles. If noticed, the aggressive micro-peek holds still for six ticks after three consecutive mutual eye-contact ticks, plays the registered throat-rattle event as a separate positional cue, then retracts into the established challenge/roar path. Live visual timing and audio overlap remain open verification requirements. It may use dead ends and route pressure to cut off escape paths without gaining wall-penetrating vision or bypassing evidence rules.

Rear-flank selection and the obscured micro-peek flow are implemented and covered by server GameTests for reachable flank routes, sealed dividers, and broken or blocked corner geometry. The six-tick mutual-gaze freeze and separate positional throat-rattle cue are implemented and covered by policy checks. Live visual timing, sound overlap and client playback still need a playtest.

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

- Doors: staged wooden-door mining and familiar-shelter inspection are implemented. A curious individual near a remembered, player-placed familiar door pauses to listen, then uses a slower six-strike sequence. Door placement witnessed within 64 blocks is saved in that individual's social memory; the record is bounded and persists through NBT. Both halves of a door are normalized to the lower-half position. Iron doors are excluded. **The requested running shoulder-breach is not yet connected:** `Skin` contains a `SHOULDER` pose, but the server currently never enters the `SHOULDER` action; ordinary doors still use the `POUND` / work-point strike path.
- Trapdoors: implemented first pass. Wooden trapdoors are opened instead of destroyed; iron trapdoors are neither opened nor treated as ordinary barricades.
- Fence gates: implemented first pass. Closed gates are opened rather than destroyed.
- Cobwebs: the current locomotion slows while the body overlaps a cobweb instead of tearing down unrelated webs.
- Low obstacles: continue to use the existing support-surface step/climb route logic; it still needs more in-game characterization.
- Low obstacles: step or climb over them when the existing movement system can do so.
- Obstacle jumps: a separate `ObstacleJump` planner considers a grounded, non-combat hop when the direct route to the destination is blocked by a finite low obstruction 2–9 blocks ahead and a supported landing can be found. It remains separate from combat `Pounce` and uses its own cooldown and landing recovery. The current walk path attempts this direct-obstruction check before its next support-route refresh, so this is not restricted to a failed `Surface` route.

All destructive behavior must respect `mobGriefing`, Forge destruction hooks, block entity restrictions, and block-specific protections. The entity must not destroy surrounding wall material simply because it wants to pass through glass.

## Obstacle jump implementation

`ObstacleJump` is separate from the inherited combat `Pounce` type. It is only considered while grounded on a floor in a locomotion phase (stalking, hunting, retreating, or banking), upright and idle, when a finite direct-path obstruction is detected. It skips doors, trapdoors, gates, cobwebs, and tagged glass so their dedicated interactions remain authoritative.

The planner checks collision-shape height and thickness, requires room for the head before takeoff, searches nearby floor cells beyond the obstruction, and evaluates a staged vertical takeoff / horizontal crossing / landing trajectory using the four separate head-region OBBs. For diagonal approaches, distances to the near and far faces are projected by dividing the axis displacement by the direction component, with tests for both travel signs. Each segment must stay inside loaded chunks and the world border, avoid block collision and liquid, and end above a valid support surface. A failed plan or interrupted trajectory clears the state and applies a cooldown. The action has no target damage or attack effect.

## Wildlife prey

When no player target is committed, Raymond can investigate adult villagers, cows, and sheep in dark, covered cave space. The dedicated wildlife path shares the current support-frame sight cone and cave route graph, rejects blocked sight lines, and commits to one eligible animal until it dies, becomes invalid, or remains unseen beyond bounded memory. Curious individuals approach and observe; ordinary and aggressive individuals use a timed bite that applies normal LivingEntity damage. Wildlife does not enter player capture, social-memory, or execution state. The separate zombie-feeding behavior remains unchanged.

## Additional approved behavior requirements

- The three profiles share the exact same model, texture, and animation set. Only server-side decision-making differs.
- Once a prey is selected, routine scans must not silently switch it to another player. The lock ends when the target becomes invalid or its evidence expires.
- Keep wildlife prey separate from the ServerPlayer target field: adult villagers, cows, and sheep use dark-cave eligibility, support-frame vision, reachable surface routes, bounded target commitment, and profile-specific observe / bite behavior. Wildlife never enters player-only grabs, social memory, or execution state.
- Targetless wandering should alternate short movement with pauses, head/ear scanning, listening, and sniffing.
- Keep 19 independent damage-only anatomical OBBs, one for each major model region. Only the four separate head-region OBBs may collide with blocks; neck, torso, waist and limbs must never alter world movement physics.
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
