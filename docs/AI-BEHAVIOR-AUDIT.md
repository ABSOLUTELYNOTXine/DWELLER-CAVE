# Base AI and movement audit

**Scope:** static review of Forge 1.20.1 source, deterministic checks, and server-side GameTests. A passing CI run does not prove visual or audible behavior in a live client.

## Implemented in the current perception pass

- **Directional vision:** a 130-degree primary cone and delayed 220-degree total peripheral cone. Visual recognition always requires a clear block ray. Visual range is capped at 32 blocks. The standalone fallback now responds to block light, movement, sprinting, crouching and distance instead of assigning every ordinary visible player maximum alert.
- **Cave hearing:** hearing is separate from vision and omnidirectional. Walking uses a 22-block sound range, swimming 28, sprinting 44, block placement 48, and block breaking up to 80. Crouch movement emits no footsteps.
- **Echo route:** the sound is propagated through loaded, collision-free cells with a bounded flood search. It can travel around a connected corner but cannot cross a sealed solid divider. The resulting point is an approximate sound source, not a live player tracker.
- **Prey lock:** routine scans no longer replace a valid selected prey. Reacquisition happens only after the existing evidence / wait-for-prey lifecycle releases the old target.
- **Targetless movement and senses:** low-speed cave waypoint wandering abandons unreachable destinations. Between route legs, the Hunter samples recent audible events and fresh scent records connected by a traversable cave route; it pauses to listen or sniff and biases its next waypoint toward the approximate clue. These clues do not assign a combat target or resolve a player entity.

## Approved behavior still to implement

### 1. Three profiles, identical appearance

- **Calm (legacy serialized ID 0):** almost friendly by large-animal standards, socially responsive, and reluctant to initiate combat. It is not harmless; it can defend itself dangerously when cornered or threatened.
- **Ordinary (ID 1):** preserves the current behavior as the compatibility baseline.
- **Aggressive (ID 2):** stalks more assertively and uses stronger cut-off tactics.

The three profiles must share the exact same model, texture and animation set. The current enum/configuration still carries the legacy CURIOUS / curiousWeight identifiers for compatibility; a player-facing rename should not renumber saved profile IDs or discard existing server configs.

### 2. Aggressive stalking

The approved design is to use brief, obscured micro-appearances that make the player feel watched without revealing a stable position. Raymond should use the cave route graph/map to circle behind the player, then either use the existing twitch/freeze pose or immediately attack with a loud cue. The user will provide a separate freeze sound later. The route must stay within connected cave geometry and may not gain wall-penetrating vision.

### 3. Additional prey

A separate wildlife path selects adult villagers, cows and sheep in dark, covered cave space. It uses directional vision and the support-surface route graph, commits to one animal until it dies, leaves the cave or stays unseen beyond bounded memory, and bites through ordinary LivingEntity damage. Forge GameTests exercise acquisition, commitment, synchronized gaze and damage independently for all three species (CI #133/#next). Player selection still has priority. Wildlife does not enter the ServerPlayer field, player-only social memory, grabs, executions, camera effects or capture state. The dedicated adult-zombie feeding detour remains separate.

### 4. Targetless cave life

The first targetless sensory loop is now implemented: route legs are separated by short LISTEN / SNIFF pauses; recent audible player events and fresh scent marks are considered without acquiring a player target; scent investigation is limited to a reachable cave route and the next waypoint is biased toward the approximate clue. Remaining work is richer non-player environmental sensing, more deliberate head/ear movement, and live-world tuning.

### 5. Damage-only anatomical hitboxes and arrows

The current three production PartEntity regions are broad HEAD / NECK / TORSO proxies. They are not final hitboxes. The next system must give every major anatomical model part an authoritative damage-only volume derived from shared transforms. Those volumes must not collide with blocks, alter the root collider, or change the existing movement physics. Arrows should remain visibly embedded in the struck part and follow its transform; this is projectile presentation and damage attribution, not a new physical blocker.

### 6. Wall and ceiling movement

Surface proves route topology, not full locomotion. The root still uses a posture-sized axis-aligned AABB while the visible rig follows the support frame. Live wall/ceiling travel and the final head-led world collider remain unfinished.

## Verification boundaries

- The deterministic BehaviorCheck covers vision cone angles, movement-noise ranges, strict prey retention and existing pose / navigation geometry.
- Forge GameTests verify sound reaches around an open cave corner but fails when the divider is sealed (CI #133). Separate cave-hunt GameTests verify that an ordinary Hunter acquires and damages an adult cow, sheep and villager while keeping wildlife out of the player-only target/capture path (CI #133 for cow; next CI validates the expanded species matrix). Live client animation and natural-world behavior remain unverified.
- The acoustic flood is a bounded connected-air approximation, not a full reverberation simulator. Large chambers, water transmission, multiple simultaneous sources, and whether a player can reliably break an established trail need in-game testing.
- All three visual profiles must remain identical; only AI decisions may differ.
- The current three PartEntity regions are prototypes, not final per-model-part hitboxes.
- Ragdollified, Ragdollified PR, and Ragdollified Amputation have partial reflective integrations. Simple Blood still uses the external mod's client API rather than a self-contained Forge particle implementation.
