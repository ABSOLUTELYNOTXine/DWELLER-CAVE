# Base AI and movement audit

**Scope:** static review of Forge 1.20.1 source, deterministic checks, and server-side GameTests. A passing CI run does not prove visual or audible behavior in a live client.

## Implemented in the current perception pass

- **Directional vision:** `VisionModel` supplies a 130-degree primary cone and delayed 220-degree total peripheral cone; `HunterPerception` owns delayed player/wildlife recognition and per-entity exposure state. A 15-tick player window and 12-tick wildlife window reset after longer sight interruptions and have deterministic `checkBehavior` coverage. Visual recognition always requires a clear block ray. Visual range is capped at 32 blocks. The standalone fallback now responds to block light, movement, sprinting, crouching and distance instead of assigning every ordinary visible player maximum alert.
- **Cave hearing:** hearing is separate from vision and omnidirectional. Walking uses a 22-block sound range, swimming 28, sprinting 44, block placement 48, and block breaking up to 80. Crouch movement emits no footsteps.
- **Echo route:** the sound is propagated through loaded, collision-free cells with a bounded flood search. It can travel around a connected corner but cannot cross a sealed solid divider. The resulting point is an approximate sound source, not a live player tracker.
- **Prey lock:** routine scans never replace a valid selected prey, including during open stalking, retreat, standoff, or cover/listen. Reacquisition becomes possible only after the current prey is invalid. The policy is a single explicit predicate rather than phase-specific branches.
- **Targetless movement:** low-speed cave waypoint wandering is implemented, and an unreachable waypoint is abandoned instead of being retried forever.

## Implemented behavior and remaining verification

- **Profile separation:** Calm (legacy ID 0), ordinary (ID 1), and aggressive (ID 2) keep the same renderer, texture and animation code. Profile selection is server-side policy only. Calm will not initiate attacks, including the close-range spring path, until provoked; ordinary retains its inherited close-range spring behavior; aggressive retains the explicit visible-target escalation gate (under 25 blocks after 10 phase ticks) and the earlier hunt gate (under 28 blocks after 10 phase ticks). `checkBehavior` covers the profile policies and threshold boundaries.
- **Anatomy and collision:** `AnatomyPose` provides 19 primary server-authored region OBBs, 15 built-in facial component hit shapes, 12 individual claw hit shapes, and snapshots of registered procedural parts. The Hunter has no `PartEntity` children. Melee/projectile picking resolves the nearest exact part geometry, including all 15 facial components and 12 claws through the same global ray resolver; built-in facial cutout/eye layers use shared render-catalog metadata to win over overlapping enclosing head surfaces. Hard block movement uses only four primary head OBBs plus explicitly registered skull-descendant procedural colliders. The ordinary root AABB is non-authoritative; expanded culling/pick bounds cover the solved anatomy. A connected multiplayer playtest for ordinary targeting, attack, fluids and tracking is still missing.

## Approved behavior still to implement

### 1. Three profiles, identical appearance

- **Calm (legacy serialized ID 0):** almost friendly by large-animal standards, socially responsive, and reluctant to initiate combat. It is not harmless; it can defend itself dangerously when cornered or threatened.
- **Ordinary (ID 1):** preserves the current behavior as the compatibility baseline.
- **Aggressive (ID 2):** stalks more assertively and uses stronger cut-off tactics.

The three profiles share the same model, texture and animation set. The player-facing label for legacy profile ID 0 is now **Calm**. The enum constant `CURIOUS` and config key `curiousWeight` remain unchanged for save/config compatibility; IDs 0, 1 and 2 are not renumbered.

### 2. Aggressive stalking

The implementation now samples a uniform full circle while the aggressive profile has a visible prey, scores rear-facing positions, and validates only the three highest-scoring candidates with the cave `Surface` route graph. An unreachable or sealed candidate is never committed. A successful route is held for up to 160 ticks, replanned when the visible player moves more than three blocks, and abandoned if sight is lost for more than 24 ticks. The route uses only the last confirmed player position and does not gain wall-penetrating perception.

On reaching the rear 120-degree sector, Raymond searches for an occluded `Corner` and uses the existing `PEEK` pose rather than introducing a second renderer. Aggressive peeks prepare in 6-9 ticks, expose for 22-30 ticks, and react after three consecutive mutual eye-contact ticks by retracting and entering the existing `ROAR → HUNT` path. If the player does not notice the peek, Raymond hides again and waits 28 ticks so the head can retract before retrying. Calm and ordinary retain the original corner-observation timing. `checkBehavior` covers the rear-sector gate, full-circle sampling and timing policies. Forge GameTests verify connected flank routing through a deliberate opening, rejection of a sealed divider, and rejection of corners with a broken return wall or blocked eye pocket.

The aggressive micro-peek now holds still for six ticks after three consecutive mutual eye-contact ticks, plays the registered throat-rattle event as a separate positional cue, then retracts and enters the existing challenge path. Deterministic checks cover the one-shot trigger and its profile / timing gates. Live client visibility, actual player attention, posture, sound overlap, and visual timing of the micro-appearance still need in-game verification.

### 3. Additional prey

A separate wildlife path now selects adult villagers, cows and sheep in dark, covered cave space. It uses the support-frame directional vision cone, unobstructed voxel rays and reachable support-surface routes. One animal remains committed until it becomes invalid or stays unseen beyond bounded memory. Ordinary and aggressive profiles use a timed bite through normal LivingEntity damage; the curious profile approaches and observes without attacking. Player selection remains higher priority, and wildlife never enters the ServerPlayer target field, social memory, grabs, executions, camera effects or capture state. Deterministic checks cover the species whitelist and damage policy; three Forge GameTests exercise acquisition, gaze and damage for cows, sheep and villagers.

### 4. Targetless cave life

The no-prey fallback now pauses between reachable floor waypoints: most pauses remain quiet, some trigger a 26-tick listening pose with an alternating ear/head turn, and a smaller share trigger a brief sniff cue. These pauses do not create a target or enter combat. Broader environmental investigation and natural head-direction calibration remain open.

### 5. Single head collider and embedded arrows

The production Hunter is one root entity with 19 primary region OBBs, 15 independently addressable facial mesh parts, 12 claw parts, and a server-authoritative registry for runtime procedural geometry. Direct melee/projectile validation uses exact part intersections and rejects block-occluded hits. Hard terrain collision and fluid movement checks use only the four separate primary head-region OBBs plus explicitly registered skull-descendant colliders; neck, torso, waist, limbs, facial details and claws remain soft. The root AABB is not an authoritative collider or hit shape.

Accepted vanilla arrows are stored by UUID with a local part key, offset and direction, then reconstructed from the current anatomy pose on clients. Forge GameTest `hunterRestoresAndReleasesAnatomicalArrowAttachments` verifies NBT restoration, pose-following after a part transform changes, direction preservation and release when the attached part is removed. Live client rendering, owner removal through a connected world, remote entity tracking and chunk-reload behavior still need an in-game check.

### 6. Wall and ceiling movement

The support-surface route graph and a server-side floor/wall/ceiling traversal scenario have GameTest coverage. Physical movement checks use the four primary head-region OBBs plus registered skull-descendant colliders; damage queries cover the 19 primary regions, 15 facial components, 12 claws and registered procedural parts. A real client playtest is still needed to verify visible body contact, corner transitions, fluids, tracking and ordinary entity interactions.

## Verification boundaries

- The deterministic BehaviorCheck covers vision cone angles, movement-noise ranges, strict prey retention and existing pose / navigation geometry.
- Forge GameTest `caveEchoTravelsAroundCornerButNotThroughWall` passed in CI #130. It carves a closed chamber, leaves one deliberate opening in the divider, confirms the flood reaches that opening and listener, and confirms the solid direct-path cell is excluded. The same test seals the opening and verifies the listener is no longer reachable.
- The acoustic flood is a bounded connected-air approximation, not a full reverberation simulator. Large chambers, water transmission, multiple simultaneous sources, and whether a player can reliably break an established trail need in-game testing.
- All three visual profiles must remain identical; only AI decisions may differ.
- Geometry and ray-query checks cover all 19 primary region OBBs, the 15 facial components and the 12 claws; runtime registration/removal and expanded pick bounds also have GameTest coverage. Dedicated damage-path coverage for every individual built-in detail and connected remote-client targeting remain open. The four primary head OBBs have dedicated movement tests, including proof that soft torso contact does not block locomotion.
- Ragdollified, Ragdollified PR, and Ragdollified Amputation have partial reflective integrations. Simple Blood remains optional: when its API is absent or fails, the mod emits a sparse built-in lower-muzzle particle. The fallback is implemented, but its appearance and density still need live-client visual tuning.
