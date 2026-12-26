# Working on DWELLER-CAVE

The active port branch targets Minecraft Java Edition 1.20.1, Forge 47.4.28, and JDK 17. The untouched `main` branch remains the previous NeoForge 1.21.1 baseline.

The current source still uses the inherited Vorax runtime namespace: mod ID `vorax`, entity ID `vorax:vorax`, configuration name `vorax-server.toml`, and package `io.github.lexlavelock.vorax`. These identifiers are deliberately retained until a save/config/resource migration is designed. The guide below describes the current runnable baseline, not a completed rename.

## Build a JAR

From the repository root, use the included Gradle wrapper. The first build needs an internet connection to download Gradle and the development dependencies.

| Platform | Command |
| --- | --- |
| Windows PowerShell | `./gradlew.bat build` |
| Linux or macOS | `./gradlew build` |

Copy the JAR from `build/libs/` into `mods/` on both sides. Remove the previous version first. For a local development client, run the wrapper with `runClient`.

The current mod ID is `vorax`. Use `vorax:vorax` for the predator, `vorax:remains` for a carcass and `vorax:stunned` for the status effect. Resource packs can override textures and sounds under `assets/vorax/`.

## Camera and accessibility

- Set **Screen Effects** to zero in Minecraft to turn off the tremor from screams and impacts. Its strength scales with the slider and distance.
- Set **Particles** to **Minimal** to skip the extra block fragments and mouth drips.
- Lower **Hostile Creatures** to reduce the volume of the calls and footsteps. Subtitles are available for the warning sounds and attacks.
- Set `grabLookPercent` to `0` in the server configuration to keep first-person camera control during every pickup.

## Server configuration

Forge stores the server config in the world's `serverconfig/vorax-server.toml` file. On a dedicated server, edit the corresponding file inside the active world folder. Restart the world or server after changing values.

| Key | Default | Allowed | Effect |
| --- | ---: | --- | --- |
| `firstWarning` | 300 | 5–86400 | Minimum eligible seconds before a warning. The game adds up to the same amount at random. |
| `maximumSpawnY` | 40 | −64–320 | Highest Y coordinate for players and spawn positions during natural encounters. |
| `maximumHunters` | 3 | 0–16 | Loaded hunter limit per dimension. Zero turns off natural encounters. |
| `maximumBlockLight` | 7 | 0–15 | Highest block light at a potential spawn. |
| `stalkSeconds` | 18 | 3–180 | Base stalking time. Up to 12 extra seconds are added. A provocation can cut it short. |
| `shorePatienceSeconds` | 18 | 4–120 | Maximum time spent waiting at the water's edge. |
| `lostTrailSeconds` | 14 | 4–90 | Search time after the last sight, sound or scent. The hunter can take up to five more seconds to finish a route. |
| `searchBudget` | 256 | 64–768 | Limit on the number of cells examined per primary route search. Higher values can cost more server time. |
| `breakBarricades` | true | true / false | Allow strikes to break recent obstructions and closed doors. Also respects `mobGriefing` and Forge destruction hooks. |
| `grabPercent` | 27 | 0–100 | Chance of an ordinary grab when a standing attack can become one. The execution has its own conditions. |
| `grabLookPercent` | 60 | 0–100 | Chance of turning the view during a regular grab. Zero also disables the execution camera turn. |
| `feedOnZombies` | true | true / false | Allow hunting a zombie during the opening roam. |
| `impactRagdoll` | true | true / false | Allow Ragdollified to handle the tumble after a throw. |
| `curiousWeight` | 25 | 0–1000 | Natural encounter weight for calm individuals. The key name is retained for config compatibility. |
| `ordinaryWeight` | 50 | 0–1000 | Natural encounter weight for the inherited ordinary behavior. |
| `aggressiveWeight` | 25 | 0–1000 | Natural encounter weight for more reactive individuals. |

## Test an encounter

Both commands require a player with permission level 2. The old `/maw` prefix still works.

1. Enter a covered Overworld cave at or below the height limit. Use Survival with hostile spawning enabled. Leave a connected, dark passage beyond the nearest bend.
2. Run `/vorax omen`. The first warning is due on the next check. The following two and the first spawn attempt are four seconds apart.
3. Run `/vorax status` for the countdown, loaded hunters, current phase, stance and recent route information. If the game can't find a valid location after ten tries, move to a different passage.

For a direct summon use `/summon vorax:vorax ~ ~ ~12`. Leave room for the creature. This skips the warning sequence and the opening roam.

## Client-side architecture

`VoraxClient` is the thin client bootstrap: it registers renderers, installs camera/FOV listeners, initializes visual effects, and wires the client tick. The procedural Hunter renderer lives in `Skin`.

`Stride` owns travelled-distance gait phase, planted foot/hand contacts, movement response, and footsteps. `VoiceCueScheduler` owns sound instance playback, selected-clip amplitude envelopes, jaw aperture, and shout timing. `Skin` and `Tremor` read the same scheduler state rather than storing a second voice clock.

`Awareness` supplies the alert score, `VisionModel` classifies directional sight in the current support frame, and `HunterPerception` owns delayed player/wildlife recognition and per-entity exposure history. `Encounter` remains the acoustic evidence source; `Hunter` still coordinates listening, target selection and phase transitions, which are separate remaining extraction targets.

`Skin` coordinates articulated pose and clearance fitting. `SkinMotion` stores per-Hunter interpolation and appendage state; `SkinAttention` advances gaze/search/head response; `SkinPosture` updates passage, recovery, bracing and slope pose state through the shared `Clearance`; `SkinMeshes` owns atlas UV cube definitions; `SkinMeshRenderer` submits solved meshes; `SkinFaceRenderer` builds the rigid skull/face assembly; `SkinKinematics` owns segment lengths and two-link geometry. `Skin` still contains final pose orchestration and visual clearance; those remain staged refactoring targets.

## Anatomical regions and world collision

`AnatomyPose` resolves 19 primary oriented region OBBs, 15 separately tracked facial mesh components, and 12 individual claw hit shapes from the server-authored pose. A server-authoritative `AnatomyPartRegistry` also supports runtime procedural geometry, hierarchy, persistence, synchronization, and removal. The fixed primary regions and built-in mesh catalogues are not yet a universal renderer-owned model-part graph; see `docs/PROJECT-HARD-REQUIREMENTS.md`. Only four primary head-region OBBs and explicitly registered skull-descendant procedural parts may participate in hard terrain collision. The Hunter remains one root entity with no Forge `PartEntity` children.

The vanilla root AABB is only a non-authoritative engine envelope: it cannot confirm hits, block terrain or clip movement. Hunter posture selection and self movement clearance use swept head OBBs (including registered skull-descendant colliders) and head-fluid queries only. Target/player volume feasibility checks use the target's own bounds and do not turn Hunter's root AABB, torso or appendages into blockers. The culling/pick broad phase expands to cover the solved anatomy. Custom narrow-phase queries use the corresponding oriented mesh geometry. Only head geometry may block terrain; neck, torso, waist, limbs, facial details and claws remain soft for movement.

`AnatomicalArrowAttachments` stores accepted vanilla arrows by UUID, hit-part key, local offset and local direction. The client receives a synchronized entity-ID snapshot and reconstructs each arrow's transform from the current anatomy pose. Embedded arrows are non-physical and are released when Raymond is removed. `hunterRestoresAndReleasesAnatomicalArrowAttachments` now verifies NBT restoration, following an updated part transform, direction preservation, and release when the attached part is removed. Connected-client arrow rendering and chunk-reload behavior still need an in-game check.

The remaining validation boundary is the vanilla engine outside the custom head sweep: ordinary client-side targeting and attack, fluid interactions, entity tracking and pushes must still be tested in a connected multiplayer world. Do not treat the root AABB envelope as the exact collision shape, and do not reintroduce the removed multipart rig.

## Lower-muzzle drip

When Simple Blood is present and enabled, the client uses its registered drip particle through the optional reflective bridge. When it is absent or its API fails, the mod emits one sparse built-in dark-red dust particle from the transformed lower jaw. The fallback uses the particle setting and distance gates; no Simple Blood assets or classes are bundled.

## Verification

The Gradle `check` task runs as part of `build`. GitHub Actions runs the build on Windows Server 2022 with JDK 17 for pushes to `main` and `port/**`, pull requests, and manual dispatches.

- `checkAtlas` reads the skin from the finished JAR and checks coverage, tooth length, eye sockets and nail placement.
- `checkPulls` compares tunnel movement with the planted wrist across 71,680 steps, including turns, different speeds and negative coordinates.
- `checkSounds` checks the packaged event definitions, subtitle keys and sound files.
- `checkSoundTiming` scans Java gameplay sources for an emitter reference to every registered sound event, parses packaged OGG Vorbis headers and granule positions, then verifies each of the 31 voice clips against its 20 Hz `VoiceLevels` jaw envelope within one tick. Four non-vocal effects are explicitly checked to have no jaw envelope. This validates duration alignment, not audible playback direction or event scheduling; those still require an in-game check.
- `checkBehavior` checks the shared 24-shape texel-grid geometry catalog, all 19 stable anatomical region keys and their acyclic parent tree, all 46 canonical model-part identities against each solved graph's exact parent / geometry / hit / world-collision metadata, exact solved parent transforms for all 15 face components and 12 claws across every support face and posture, graph-driven face, claw and runtime procedural-part rendering from the same partially interpolated AnatomyPose used for hit queries, preserving the root-pivot conversion during client rendering, four-pad canonical parent/child index consistency, runtime additions against the same graph contract, immutable `AnatomyPose` snapshots, world-space transforms, fail-closed unresolved regions, nearest-region ray fractions, palm axis-permutation / jaw protection extents shared by SAT and clearance, oriented mesh AABB / point / segment queries, measured support contacts anchoring the same foot/palm IK endpoints used by the authoritative anatomy pose only during planted phases, with gait-phase release during swing, up-to-48-pass inverse-mass torso/neck/head joint-distance constraints with a 1e-10 convergence threshold and radial-velocity removal, candidate posture remapping that preserves spring displacement and head-OBB-only posture clearance without root/body AABB fit blockers, calm/ordinary/aggressive profile labels and stable IDs, prey reacquisition only after current prey invalidation, aggressive full-circle flank heading / rear-sector gates / bounded retry timing, calm/ordinary/aggressive corner-peek timing, orthonormal BodyFrame axes and local/world/quaternion round trips for six support directions, support-frame vector rebase and floor-to-wall pose continuity, posture-specific BodyPose anchors/bounds, bounded posture transitions, server gait phase, body/head turn inertia, mass-weighted head-to-neck-to-torso center/angular coupling, normalized segment quaternions, translation/rotation spring bounds, landing-impact compression, support-balance masks and spring recovery, six-way route-state cost isolation, pure door geometry, posture-scaled glass depth, diagonal obstacle projection, shelter-door NBT persistence and limits, profile weighting, prey-retention policy during retreat/standoff/cover, exhausted idle-wander route recovery, targetless listening/sniffing pause policy, familiarity thresholds, threat reduction, and bounded social memory. The renderer interpolates server-authored torso, neck, and head quaternions and applies them in support-frame order around their corresponding pivots on top of procedural gaze/jaw pose; `checkBehavior` covers quaternion normalization/composition, slerp midpoint, pivot rotation, and preserved segment length. It still needs visual in-game calibration, especially in tight tunnels, wall/ceiling transitions, attack poses, and clearance fallback. Its geometry checks deliberately avoid initializing Minecraft's global registries.
- `HunterGameTests` contains 31 required Forge server integration test methods, including an entity-level save/load round trip for nested procedural anatomy and paired posture-clearance checks proving that soft-body contacts do not force a crouch while actual head contacts do. They cover the 19 primary regions, 15 facial mesh components, 12 claws, runtime procedural registration/removal, nested head-collider reparent protection, registered head-collider movement/ballistic clearance, anatomy-derived pick bounds, head-only world collision, non-blocking soft torso geometry, measured 2–9-block open-gap selection, rejection of a landing surface narrower than the full entity footprint, rejection of solid and fluid-filled head trajectories, server-side two- and nine-block-gap flights, automatic obstacle-jump selection from the ordinary HUNT tick path after repeated disconnected `Surface` routes, floor/wall/ceiling traversal, cave acoustics, corner-peek occlusion, glass impact progression, wildlife acquisition and damage, targetless wandering, and anatomical arrow NBT restoration, pose-following, direction and part-removal release. The automatic HUNT test uses a Survival mock server player and an isolated GameTest batch; it does not represent a connected client chase. The suite covers blocked far-side landing and world-border rejection. `hunterResolvesServerPlayerMeleeAgainstAnatomy` verifies the server `DamageSource.playerAttack` path, exact anatomical part selection, accepted health loss, and rejection behind a solid block. The client input interceptor and connected remote-client attack round trip remain open. The unloaded-chunk fixture verifies both swept movement and ballistic clearance fail closed without forcing a chunk load. The fixed primary catalogue is not yet the final generic renderer-owned geometry registry. These server tests do not replace connected-client checks for vanilla player targeting, multiplayer tracking, visual calibration, fluid behavior or audible balance.
- `checkModMetadata` checks the packaged Forge loader metadata, rejects NeoForge metadata in the release JAR, and checks the default glass tag.

GitHub Actions runs on Windows Server 2022 / JDK 17. Before accepting a revision, verify that the run's head SHA matches the branch head and that the job passed deterministic checks, all 31 required Forge GameTest methods, and checksum recording. A previous successful run does not validate a newer commit. JAR artifact upload is gated by the repository variable `SOUND_ASSET_REDISTRIBUTION_CLEARED`; it is skipped unless the value is exactly `true`. Do not set that variable until written permission for every restricted recording is recorded or all restricted clips have been replaced and their licenses verified. Build success does not clear asset rights.

The GameTest workflow requires fresh log markers from the Forge server before checksum recording and optional, license-gated artifact upload; a build task alone is not accepted as a runtime test. The empty GameTest template and the root `pack.mcmeta` are required for the server batch to load. The head-search checks prove bounded memory and deterministic scanning around the last perceived bearing, not visual quality in the renderer.

`gapJumpPlannerAcceptsOnlyTwoThroughNineBlockOpenGaps` checks the 1 / 2 / 9 / 10 block width boundaries on excavated open gaps. `gapJumpRejectsSolidObstaclesInsteadOfTreatingThemAsPits` rejects solid obstacles, and the same test verifies a water-filled swept head path is rejected. `hunterExecutesGapJumpAcrossTwoBlockGap` and `hunterExecutesGapJumpAcrossNineBlockGap` check the server controller through launch, unsupported flight, far-side landing and recovery. `hunterAutomaticallyStartsGapJumpDuringHunt` verifies ordinary HUNT ticks select the obstacle jump only after repeated failed `Surface` routes in a two-block-gap fixture. This uses a Survival mock server player in its own test batch, not a connected multiplayer client. The tests cover blocked far-side landing and world-border rejection; a connected-client chase remains open. The dedicated unloaded-chunk test checks that neither the movement nor ballistic path loads the remote chunk. None replaces a client playtest of visual model alignment, animation quality or body feel. The floor/wall/ceiling GameTest checks both route topology and a server-side traversal scenario; it does not certify all corner transitions in a real world.

The base AI review and remaining decisions are tracked in docs/AI-BEHAVIOR-AUDIT.md. Sound timing verification proves OGG duration and jaw-envelope alignment, not audible playback direction or live impact synchronization. All 35 OGG files and sounds.json are byte-identical to the original branch; the Forge port updates Stride at client-tick end instead of the original per-entity post-tick event, so this remains an in-game verification item.

The legacy `verification/client/Check.java` harness is adapted to Forge 1.20.1 and compiled through the separate `clientCheck` source set. It is not included in the release JAR. The dedicated `runClientCheck` Gradle run launches both `vorax` and `vorax_checks` in the isolated `run-client-check/` directory; use `./gradlew.bat runClientCheck` on Windows or `./gradlew runClientCheck` elsewhere. The harness creates a disposable single-player test world and writes its `result.txt` to that run directory. Wait for the `TOTAL ... passed, ... failed` line before closing the client. A successful compile does not mean the connected-client scenarios have passed; that still requires running the test client and reviewing `run-client-check/result.txt`.

## Assets

The skin and audio are already in the source tree. The build requires no additional downloads for these assets.

- Run `java Hide.java` from the repository root to rebuild the 128 × 64 skin atlas.
- The [sound credits](src/main/resources/SOUND-CREDITS.txt) identify recordings from Schizo Cave Dweller, Pixabay and Freesound. Eighteen files are sourced from Schizo Cave Dweller 1.21.1 and are explicitly marked “Do not redistribute without permission”; CI therefore builds and tests the JAR but skips artifact upload by default.
- After replacing voice recordings, run `python jaw.py` with NumPy and SoundFile installed. It measures levels at 20 Hz and updates `VoiceLevels.java` so the jaw follows the sound.

Read [ASSET-LICENSES.md](ASSET-LICENSES.md) before redistributing the repository or any built artifact. The code is MIT; bundled media may have separate terms.
