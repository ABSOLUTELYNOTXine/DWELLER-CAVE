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

### 5. Legacy multipart prototype (not accepted final geometry)

The branch retains the earlier eighteen-child `PartEntity` implementation and server-side OBB checks. The relevant Forge GameTests pass, but they validate that legacy implementation only. They do not establish the approved model-derived, non-colliding anatomy geometry. The old child-entity path is not the accepted design and must not be treated as release-complete.

Server-side physical wall / ceiling traversal is now verified by the end-to-end locomotion GameTest in CI #280. That test also confirms the root dimensions shrink to the low posture on the wall. Live client presentation and the final separation between model geometry and world collision remain open. The dynamic body pose and its renderer synchronization can continue to be improved independently of the legacy multipart prototype.

### 6. Wall and ceiling movement

The live server controller traverses floor → wall → ceiling and reaches the ceiling waypoint in CI #343; the root posture dimensions shrink on the wall. The one-block obstacle-jump controller completes takeoff, its swept arc, landing, and route recovery. `AnatomyGeometry` supplies 15-axis SAT overlap and conservative continuous OBB sweeps through translation and rotation; `AnatomyPose` limits hard collision to skull, muzzle, and bridge; `AnatomyCollision` maps that swept geometry against actual block `VoxelShape`s with world-border and loaded-chunk checks, then clips proposed translation to its longest safe prefix. `Hunter.travel` uses the clip and disables the broad root collider only for the already-clipped `Entity.move` operation, restoring it immediately. All 14 Forge GameTests pass on CI #343, including a direct assertion that `noPhysics` and root dimensions are restored after movement. This verifies server-side block movement with head-only hard collision. Live client rendering, multiplayer synchronization, and root behavior in fluid/entity-query/teleport flows remain unfinished.

## Verification boundaries

- The deterministic BehaviorCheck covers support-frame 3D vision and elevation limits, aggressive rear-flank heading/candidate/scoring rules, movement-noise ranges, strict prey retention, two-bone IK degeneracies and anatomy pose geometry. It verifies the oriented anatomy SAT narrow phase, continuous translation/rotation sweeps, skull-only hard-collider membership, and non-colliding neck/torso links. Forge GameTests #343 cover the runtime world-shape query, longest-safe-prefix clipping, the actual head-limited root move, torso-only non-clipping, immediate restoration of noPhysics/root dimensions, and floor/wall/ceiling and obstacle-jump traversal.
- Forge GameTests verify sound reaches around an open cave corner but fails when the divider is sealed; the earlier multipart prototype's children register under that legacy implementation; the targetless-wander room is clear; obstacle-jump geometry and glass impacts work; and Surface routes connect floor/wall/ceiling. CI #204 passed that historical suite. The multipart checks do not validate the accepted final model geometry. Live client animation and natural-world behavior remain unverified.
- The acoustic flood is a bounded connected-air approximation, not a full reverberation simulator. Large chambers, water transmission, multiple simultaneous sources, and whether a player can reliably break an established trail need in-game testing.
- All three visual profiles must remain identical; only AI decisions may differ.
- The sixteen production PartEntity regions are an automated server-side implementation milestone, not yet live-client acceptance. Three facial submeshes and arrow embedding remain open.
- Ragdollified, Ragdollified PR, and Ragdollified Amputation have partial reflective integrations. Simple Blood still uses the external mod's client API rather than a self-contained Forge particle implementation.
