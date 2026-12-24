# Base AI and movement audit

**Scope:** static review of Forge 1.20.1 source, deterministic checks, and server-side GameTests. A passing CI run does not prove visual or audible behavior in a live client.

## Implemented in the current perception pass

- **Directional vision:** a 130-degree primary cone and delayed 220-degree total peripheral cone. Visual recognition always requires a clear block ray. Visual range is capped at 32 blocks. The standalone fallback now responds to block light, movement, sprinting, crouching and distance instead of assigning every ordinary visible player maximum alert.
- **Cave hearing:** hearing is separate from vision and omnidirectional. Walking uses a 22-block sound range, swimming 28, sprinting 44, block placement 48, and block breaking up to 80. Crouch movement emits no footsteps.
- **Echo route:** the sound is propagated through loaded, collision-free cells with a bounded flood search. It can travel around a connected corner but cannot cross a sealed solid divider. The resulting point is an approximate sound source, not a live player tracker.
- **Prey lock:** routine scans never replace a valid selected prey, including during open stalking, retreat, standoff, or cover/listen. Reacquisition becomes possible only after the current prey is invalid. The policy is a single explicit predicate rather than phase-specific branches.
- **Targetless movement:** low-speed cave waypoint wandering is implemented, and an unreachable waypoint is abandoned instead of being retried forever.

## Implemented behavior and remaining verification

- **Profile separation:** Calm (legacy ID 0), ordinary (ID 1), and aggressive (ID 2) keep the same renderer, texture and animation code. Profile selection is server-side policy only. Calm will not initiate attacks, including the close-range spring path, until provoked; ordinary retains its inherited close-range spring behavior; aggressive retains the explicit visible-target escalation gate (under 25 blocks after 10 phase ticks) and the earlier hunt gate (under 28 blocks after 10 phase ticks). `checkBehavior` covers the profile policies and threshold boundaries.
- **Anatomy and collision:** `AnatomyPose` retains 19 server-authored logical mesh regions, but the production Hunter has no `PartEntity` children. One composite head OBB encloses the solved skull, muzzle, bridge and jaw; the root AABB is only its broad-phase envelope. Movement and direct player/projectile hit validation use the OBB. Neck, torso and appendages are not independent hitboxes. A connected multiplayer playtest for ordinary targeting, attack, fluids and tracking is still missing.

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

The production Hunter is one root entity with one composite physical head OBB built from the solved skull, muzzle, bridge and jaw. The 19 `AnatomyPose` regions remain available for rendering and connected-body constraints only. Neck, torso, waist, arms and legs neither block terrain nor create independent damage targets. The root AABB is the broad-phase envelope; the exact movement sweep and direct melee/projectile hit checks use the OBB and reject block-occluded hits.

Accepted vanilla arrows are stored by UUID with a local region key, offset and direction, then reconstructed from the current anatomy pose on clients. NBT restoration, pose-following, direction preservation and release on parent removal have Forge GameTest coverage. Live client rendering, remote entity tracking and chunk-reload behavior still need a connected-world check.

### 6. Wall and ceiling movement

The support-surface route graph and a server-side floor/wall/ceiling traversal scenario have GameTest coverage. The physical movement check uses the single composite head OBB. A real client playtest is still needed to verify visible body contact, corner transitions, fluids, tracking and ordinary entity interactions.

## Verification boundaries

- The deterministic BehaviorCheck covers vision cone angles, movement-noise ranges, strict prey retention and existing pose / navigation geometry.
- Forge GameTest `caveEchoTravelsAroundCornerButNotThroughWall` passed in CI #130. It carves a closed chamber, leaves one deliberate opening in the divider, confirms the flood reaches that opening and listener, and confirms the solid direct-path cell is excluded. The same test seals the opening and verifies the listener is no longer reachable.
- The acoustic flood is a bounded connected-air approximation, not a full reverberation simulator. Large chambers, water transmission, multiple simultaneous sources, and whether a player can reliably break an established trail need in-game testing.
- All three visual profiles must remain identical; only AI decisions may differ.
- The 19 logical mesh-region transforms are covered by geometry and pose checks, but they are not individual hitboxes. The single head OBB has dedicated movement and direct-hit GameTests; connected remote-client targeting remains unverified.
- Ragdollified, Ragdollified PR, and Ragdollified Amputation have partial reflective integrations. Simple Blood remains optional: when its API is absent or fails, the mod emits a sparse built-in lower-muzzle particle. The fallback is implemented, but its appearance and density still need live-client visual tuning.
