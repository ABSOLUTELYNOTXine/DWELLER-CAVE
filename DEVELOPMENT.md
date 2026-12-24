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

`Skin` coordinates articulated pose and clearance fitting. `SkinMotion` stores per-Hunter interpolation and appendage state; `SkinAttention` advances gaze/search/head response; `SkinPosture` updates passage, recovery, bracing and slope pose state through the shared `Clearance`; `SkinMeshes` owns atlas UV cube definitions; `SkinMeshRenderer` submits solved meshes; `SkinFaceRenderer` builds the rigid skull/face assembly; `SkinKinematics` owns segment lengths and two-link geometry. `Skin` still contains final pose orchestration and visual clearance; those remain staged refactoring targets.

## Anatomical regions and world collision

The production Hunter exposes 19 cached `HunterPart` children; `HunterPart.java` owns their Forge `PartEntity` behavior while `Hunter` owns their stable region order and lifetime. The shared server-authored `AnatomyPose` resolves skull, muzzle, bridge, jaw, neck, torso, waist, both arms and both legs from the same support-frame body pose. Each child AABB is broad-phase only; the server resolves the nearest hit against the oriented region geometry and rejects block-occluded rays. Accepted vanilla Arrow hits save the arrow UUID, selected region, local offset and local direction with the Hunter. The synchronized entity-ID snapshot lets clients reconstruct the current region-relative transform; attached arrows are non-physical and are released when the parent is removed. Forge GameTest #449 covers NBT restoration, pose-following, direction and release.

`Hunter.travel()` uses `AnatomyCollision` to sweep SKULL / MUZZLE / BRIDGE and move the logical root through the longest safe prefix. NECK, TORSO, WAIST, JAW and appendages are not hard block colliders. The root entity remains non-pickable, non-pushable and unaffected by fluid pushes; the 19 anatomical children are also non-pushable and are not saved independently.

**Important remaining boundary:** the posture-sized root AABB still participates in posture-fit clearance checks, some liquid checks and vanilla engine queries outside the custom movement step. The active branch therefore has a head-only hard movement sweep, but it is not yet a globally head-only entity collider. Do not claim that every root-AABB consumer has been removed until fluids, entity tracking, navigation, pushes and dedicated-server multiplayer are validated.

The separate `/summon vorax:multipart_probe ~ ~ ~` entity remains as an isolated Forge API diagnostic. Toggle F3+B to inspect its three diagnostic child hitboxes, then inspect its parent:

```mcfunction
/data get entity @e[type=vorax:multipart_probe,sort=nearest,limit=1] ForgeData
```

The production Hunter's own 19-region path is covered by server GameTests for part registration, stable IDs, broad-phase queries, oriented narrow-phase selection, block occlusion, representative packet-target resolution, exactly-once parent damage and head-only movement clipping. The deterministic geometry test and GameTest coverage now exercise all 19 region transforms across six support directions and four rest postures.

A real connected remote client is still needed to validate tracking updates, render-time target selection, the complete player attack path, visual hit placement and movement interpolation. See [the Forge multipart audit](docs/FORGE-MULTIPART-AUDIT.md).

## Verification

The Gradle `check` task runs as part of `build`. GitHub Actions runs the build on Windows Server 2022 with JDK 17 for pushes to `main` and `port/**`, pull requests, and manual dispatches.

- `checkAtlas` reads the skin from the finished JAR and checks coverage, tooth length, eye sockets and nail placement.
- `checkPulls` compares tunnel movement with the planted wrist across 71,680 steps, including turns, different speeds and negative coordinates.
- `checkSounds` checks the packaged event definitions, subtitle keys and sound files.
- `checkSoundTiming` parses packaged OGG Vorbis headers and granule positions, then verifies each of the 31 voice clips against its 20 Hz `VoiceLevels` jaw envelope within one tick. Four non-vocal effects are explicitly checked to have no jaw envelope. This validates duration alignment, not audible playback direction or event scheduling; those still require an in-game check.
- `checkBehavior` checks the shared 23-mesh texel-grid geometry catalog, all 19 stable anatomical region keys and their acyclic parent tree, immutable `AnatomyPose` snapshots, world-space transforms, fail-closed unresolved regions, nearest-region ray fractions, palm axis-permutation / jaw protection extents shared by SAT and clearance, oriented mesh AABB / point / segment queries, calm/ordinary/aggressive profile labels and stable IDs, prey reacquisition only after current prey invalidation, aggressive full-circle flank heading / rear-sector gates / bounded retry timing, calm/ordinary/aggressive corner-peek timing, orthonormal BodyFrame axes and local/world/quaternion round trips for six support directions, support-frame vector rebase and floor-to-wall pose continuity, posture-specific BodyPose anchors/bounds, bounded posture transitions, server gait phase, body/head turn inertia, mass-weighted head-to-neck-to-torso center/angular coupling, normalized segment quaternions, translation/rotation spring bounds, landing-impact compression, support-balance masks and spring recovery, six-way route-state cost isolation, pure door geometry, posture-scaled glass depth, diagonal obstacle projection, shelter-door NBT persistence and limits, profile weighting, prey-retention policy during retreat/standoff/cover, exhausted idle-wander route recovery, targetless listening/sniffing pause policy, familiarity thresholds, threat reduction, and bounded social memory. The renderer interpolates server-authored torso, neck, and head quaternions and applies them in support-frame order around their corresponding pivots on top of procedural gaze/jaw pose; `checkBehavior` covers quaternion normalization/composition, slerp midpoint, pivot rotation, and preserved segment length. It still needs visual in-game calibration, especially in tight tunnels, wall/ceiling transitions, attack poses, and clearance fallback. Its geometry checks deliberately avoid initializing Minecraft's global registries.
- `MultipartProbeGameTests` covers server-side registration, ID lookup, AABB selection, exactly-once damage delegation, parent-removal cleanup, `ServerboundInteractPacket` round-trips, all 19 production `AnatomyPose` regions, nearest-region ray selection through `Hunter.pickAnatomyRegion()`, block occlusion, head-only movement clipping, support-frame transforms across six faces and four rest postures, region-relative Arrow NBT / transform / release, connected flank routing through a deliberate cave opening, and `Corner` occlusion integrity. CI #75 first proved the isolated probe; later runs integrated the 19-region production Hunter path. CI #791 covered probe registration, production Hunter part pose-following and damage routing, targetless movement, obstacle-jump geometry, and staged glass impacts. CI #805 added floor/wall/ceiling route topology; CI #130 added the closed-chamber cave-echo route proof; CI #263 passed the nine-test baseline. CI #449 and #450 pass all 16 required Forge GameTests, including wildlife acquisition, targetless movement, floor/wall/ceiling traversal, anatomy, Arrow attachment and the isolated corner checks. The test log markers are mandatory before checksum and artifact upload. These are server-side tests; they do not exercise a live client connection, the complete `Player.attack` path, live client ray selection, visual micro-appearance quality, or every non-travel root-AABB consumer.
- `checkModMetadata` checks the packaged Forge loader metadata, rejects NeoForge metadata in the release JAR, and checks the default glass tag.

Successful GitHub Actions runs upload a test JAR as `dweller-cave-forge-1.20.1` for 14 days. The latest fully validated test run is [CI #450](https://github.com/ABSOLUTELYNOTXine/DWELLER-CAVE/actions/runs/51628422760): Windows Server 2022 / JDK 17, all deterministic checks, all 16 required Forge GameTests, checksum recording and artifact upload passed. This is a test build, not a distributable release. Live client tracking, complete multiplayer attack targeting, visual calibration, every non-travel root-AABB consumer and audible playback direction still need in-game or multiplayer verification. Third-party audio redistribution rights are separately documented in `ASSET-LICENSES.md`; a successful CI artifact does not clear those rights.

CI runs #59, #62, #65, and #66 reported success and uploaded JARs, but their job logs show that `runGameTestServer` never started the mod: registry loading failed with `Invalid UUID string: vorax:stunned`, followed by `Failed to start the minecraft server`. Those artifacts remain false positives and must not be treated as validated. The UUID was corrected and the GameTest workflow was hardened with a fresh-log marker gate. CI #75 was the first accepted runtime run. CI #615 extends it: Forge started three GameTests, logged `hunterPartsFollowBodyPoseAndRouteDamage`, `multipartProbeRegistersAndRoutesDamage`, and `hunterWandersWithoutPrey`, then reported `All 3 required tests passed` before uploading the artifact. The root `pack.mcmeta` is required for the mod data pack (including the `empty` GameTest structure) to load. The new `HeadSearch` deterministic checks prove the remembered yaw/pitch remains bounded and that search offsets sweep around the last bearing; they do not prove visual quality in the actual renderer. Run #61's pose checks and #58's mass-weighted simulation checks remain ordinary deterministic coverage, not proof of a fully playable release.

The one-block GameTest proves the planner's candidate arc and per-segment swept collision checks; it does not yet prove that the full Hunter controller launches, follows, lands and recovers from the arc in a live world. The floor/wall/ceiling GameTest proves the Surface graph only, not the controller's ability to hold contact or the root collider's ability to pass a corner.

The base AI review and remaining decisions are tracked in docs/AI-BEHAVIOR-AUDIT.md. Sound timing verification proves OGG duration and jaw-envelope alignment, not audible playback direction or live impact synchronization. All 35 OGG files and sounds.json are byte-identical to the original branch; the Forge port updates Stride at client-tick end instead of the original per-entity post-tick event, so this remains an in-game verification item.

The separate `verification/client/Check.java` harness is still tied to the older NeoForge source and is not part of the Forge 1.20.1 build. Port those tests before using them; do not compile the old harness against the Forge development classpath.

## Assets

The skin and audio are already in the source tree. The build requires no additional downloads for these assets.

- Run `java Hide.java` from the repository root to rebuild the 128 × 64 skin atlas.
- The [sound credits](src/main/resources/SOUND-CREDITS.txt) identify recordings from Schizo Cave Dweller, Pixabay and Freesound.
- After replacing voice recordings, run `python jaw.py` with NumPy and SoundFile installed. It measures levels at 20 Hz and updates `VoiceLevels.java` so the jaw follows the sound.

Read [ASSET-LICENSES.md](ASSET-LICENSES.md) before redistributing the repository or any built artifact. The code is MIT; bundled media may have separate terms.
