# Base AI and movement audit

**Scope:** static review of Forge 1.20.1 source, deterministic checks, and server-side GameTests. A passing CI run does not prove visual or audible behavior in a live client.

## Implemented in the current perception pass

- **Directional vision:** a 130-degree primary cone and delayed 220-degree total peripheral cone. Visual recognition always requires a clear block ray. Visual range is capped at 32 blocks. The standalone fallback now responds to block light, movement, sprinting, crouching and distance instead of assigning every ordinary visible player maximum alert.
- **Cave hearing:** hearing is separate from vision and omnidirectional. Walking uses a 22-block sound range, swimming 28, sprinting 44, block placement 48, and block breaking up to 80. Crouch movement emits no footsteps.
- **Echo route:** the sound is propagated through loaded, collision-free cells with a bounded flood search. It can travel around a connected corner but cannot cross a sealed solid divider. The resulting point is an approximate sound source, not a live player tracker.
- **Prey lock:** routine scans never replace a valid selected prey, including during open stalking, retreat, standoff, or cover/listen. Reacquisition becomes possible only after the current prey is invalid. The policy is a single explicit predicate rather than phase-specific branches.
- **Targetless movement:** low-speed cave waypoint wandering is implemented, and an unreachable waypoint is abandoned instead of being retried forever.

## Approved behavior still to implement

### 1. Three profiles, identical appearance

- **Calm (legacy serialized ID 0):** almost friendly by large-animal standards, socially responsive, and reluctant to initiate combat. It is not harmless; it can defend itself dangerously when cornered or threatened.
- **Ordinary (ID 1):** preserves the current behavior as the compatibility baseline.
- **Aggressive (ID 2):** stalks more assertively and uses stronger cut-off tactics.

The three profiles share the same model, texture and animation set. The player-facing label for legacy profile ID 0 is now **Calm**. The enum constant `CURIOUS` and config key `curiousWeight` remain unchanged for save/config compatibility; IDs 0, 1 and 2 are not renumbered.

### 2. Aggressive stalking

The approved design is to use brief, obscured micro-appearances that make the player feel watched without revealing a stable position. Raymond should use the cave route graph/map to circle behind the player, then either use the existing twitch/freeze pose or immediately attack with a loud cue. The user will provide a separate freeze sound later. The route must stay within connected cave geometry and may not gain wall-penetrating vision.

### 3. Additional prey

The AI currently stores its prey as ServerPlayer. Villagers, cows and sheep are not yet selected as prey. This needs a broader LivingEntity target abstraction, while player-only social memory, grabs, executions, camera effects and capture state remain guarded behind ServerPlayer-specific paths.

### 4. Targetless cave life

The no-prey fallback now pauses between reachable floor waypoints: most pauses remain quiet, some trigger a 26-tick listening pose with an alternating ear/head turn, and a smaller share trigger a brief sniff cue. These pauses do not create a target or enter combat. Broader environmental investigation and natural head-direction calibration remain open.

### 5. Damage-only anatomical hitboxes and arrows

The current three production PartEntity regions are broad HEAD / NECK / TORSO proxies. They are not final hitboxes. The next system must give every major anatomical model part an authoritative damage-only volume derived from shared transforms. Those volumes must not collide with blocks, alter the root collider, or change the existing movement physics. Arrows should remain visibly embedded in the struck part and follow its transform; this is projectile presentation and damage attribution, not a new physical blocker.

### 6. Wall and ceiling movement

Surface proves route topology, not full locomotion. The root still uses a posture-sized axis-aligned AABB while the visible rig follows the support frame. Live wall/ceiling travel and the final head-led world collider remain unfinished.

## Verification boundaries

- The deterministic BehaviorCheck covers vision cone angles, movement-noise ranges, strict prey retention and existing pose / navigation geometry.
- Forge GameTest `caveEchoTravelsAroundCornerButNotThroughWall` passed in CI #130. It carves a closed chamber, leaves one deliberate opening in the divider, confirms the flood reaches that opening and listener, and confirms the solid direct-path cell is excluded. The same test seals the opening and verifies the listener is no longer reachable.
- The acoustic flood is a bounded connected-air approximation, not a full reverberation simulator. Large chambers, water transmission, multiple simultaneous sources, and whether a player can reliably break an established trail need in-game testing.
- All three visual profiles must remain identical; only AI decisions may differ.
- The current three PartEntity regions are prototypes, not final per-model-part hitboxes.
- Ragdollified, Ragdollified PR, and Ragdollified Amputation have partial reflective integrations. Simple Blood still uses the external mod's client API rather than a self-contained Forge particle implementation.
