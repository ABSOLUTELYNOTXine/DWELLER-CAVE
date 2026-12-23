# Base AI and movement audit

**Scope:** static review of Forge 1.20.1 source, deterministic checks, and server-side GameTests. A passing CI run does not prove visual or audible behavior in a live client.

## Implemented in the current perception pass

- **Directional vision:** a 130-degree primary / 220-degree peripheral horizontal sector with a ±70-degree elevation limit relative to the active support plane. The cone rotates with floor, wall and ceiling attachment; vertical directions along the support normal are not misclassified as peripheral vision. Recognition still requires block line-of-sight and visual range remains capped at 32 blocks. BehaviorCheck covers all three support orientations (CI #202).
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

The first rear-flank stage is now implemented. The aggressive profile samples positions behind the player's facing, requires each candidate to be reachable through Surface, and scores route cost, distance, block light and occlusion. The player-facing estimate blends view and compatible movement direction. The committed route is bounded by last-confirmed perception memory; it does not use a hidden player's current location as a radar. On arrival Raymond pauses briefly in LISTEN before returning to the existing challenge flow. Deterministic policy checks and the full Forge suite pass on CI #203/#204.

Still missing: obscured micro-appearances, a complete behind-the-player freeze/attack decision, natural-world tuning, and the dedicated freeze sound that the user will supply. This is a first strategy stage, not a finished aggressive personality.

### 3. Additional prey

A separate wildlife path selects adult villagers, cows and sheep in dark, covered cave space. It uses directional vision and the support-surface route graph, commits to one animal until it dies, leaves the cave or stays unseen beyond bounded memory, and bites through ordinary LivingEntity damage. Dedicated Forge GameTests cover acquisition, commitment, synchronized gaze and damage for all three species (CI #204). Player selection still has priority. Wildlife does not enter the ServerPlayer field, player-only social memory, grabs, executions, camera effects or capture state. The dedicated adult-zombie feeding detour remains separate.

### 4. Targetless cave life

The first targetless sensory loop is now implemented: route legs are separated by short LISTEN / SNIFF pauses; recent audible player events and fresh scent marks are considered without acquiring a player target; scent investigation is limited to a reachable cave route and the next waypoint is biased toward the approximate clue. Remaining work is richer non-player environmental sensing, more deliberate head/ear movement, and live-world tuning.

### 5. Damage-only anatomical hitboxes and arrows

The production Hunter now has sixteen independent PartEntity regions: HEAD, NECK, TORSO, WAIST and the upper arm, forearm, palm, thigh, shin and foot on both sides. Their broad-phase bounds come from server-authored geometry transforms, and the server selects the nearest oriented OBB before routing damage. Server two-bone IK supplies limb transforms; the same limb pose is synchronized to the renderer and fitted against cave clearance. CI #200/#204 verifies all sixteen child IDs, packet targets, bounds, damage routes and removal. Muzzle, bridge and jaw remain unresolved; central mesh alignment still needs live calibration. Arrows are not yet embedded or attached to part transforms. The damage regions remain independent of block collision and root movement.

### 6. Wall and ceiling movement

Surface proves route topology, not full locomotion. The root still uses a posture-sized axis-aligned AABB while the visible rig follows the support frame. Live wall/ceiling travel and the final head-led world collider remain unfinished.

## Verification boundaries

- The deterministic BehaviorCheck covers support-frame 3D vision and elevation limits, aggressive rear-flank heading/candidate/scoring rules, movement-noise ranges, strict prey retention, two-bone IK degeneracies and anatomy pose geometry.
- Forge GameTests verify sound reaches around an open cave corner but fails when the divider is sealed; all sixteen Hunter parts register and route damage; the targetless-wander room is clear; obstacle-jump geometry and glass impacts work; and Surface routes connect floor/wall/ceiling. Separate cave-hunt GameTests verify acquisition and ordinary damage for adult cows, sheep and villagers without entering player capture state. CI #204 passed the full required suite. Live client animation and natural-world behavior remain unverified.
- The acoustic flood is a bounded connected-air approximation, not a full reverberation simulator. Large chambers, water transmission, multiple simultaneous sources, and whether a player can reliably break an established trail need in-game testing.
- All three visual profiles must remain identical; only AI decisions may differ.
- The sixteen production PartEntity regions are an automated server-side implementation milestone, not yet live-client acceptance. Three facial submeshes and arrow embedding remain open.
- Ragdollified, Ragdollified PR, and Ragdollified Amputation have partial reflective integrations. Simple Blood still uses the external mod's client API rather than a self-contained Forge particle implementation.
