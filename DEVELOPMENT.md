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
| `curiousWeight` | 25 | 0–1000 | Natural encounter weight for curious individuals. |
| `ordinaryWeight` | 50 | 0–1000 | Natural encounter weight for the inherited ordinary behavior. |
| `aggressiveWeight` | 25 | 0–1000 | Natural encounter weight for more reactive individuals. |

## Test an encounter

Both commands require a player with permission level 2. The old `/maw` prefix still works.

1. Enter a covered Overworld cave at or below the height limit. Use Survival with hostile spawning enabled. Leave a connected, dark passage beyond the nearest bend.
2. Run `/vorax omen`. The first warning is due on the next check. The following two and the first spawn attempt are four seconds apart.
3. Run `/vorax status` for the countdown, loaded hunters, current phase, stance and recent route information. If the game can't find a valid location after ten tries, move to a different passage.

For a direct summon use `/summon vorax:vorax ~ ~ ~12`. Leave room for the creature. This skips the warning sequence and the opening roam.

## Legacy multipart regression fixture

The current branch retains an older production `PartEntity` prototype and the separate `vorax:multipart_probe` test entity. These are historical Forge API coverage, not the accepted final anatomy geometry. Their existence and passing tests do not mean the model-derived, non-colliding geometry requirement is complete.

The production child-entity implementation is not the target design and must not be used as a template for further anatomy work. The root world collider, articulated body motion, and model geometry remain separate concerns. The old fixture is retained only while its regression value is being reviewed.

## Verification

The Gradle `check` task runs as part of `build`. GitHub Actions runs the build on Windows Server 2022 with JDK 17 for pushes to `main` and `port/**`, pull requests, and manual dispatches.

- `checkAtlas` reads the skin from the finished JAR and checks coverage, tooth length, eye sockets and nail placement.
- `checkPulls` compares tunnel movement with the planted wrist across 71,680 steps, including turns, different speeds and negative coordinates.
- `checkSounds` checks the packaged event definitions, subtitle keys and sound files.
- `checkSoundTiming` parses packaged OGG Vorbis headers and granule positions, then verifies each of the 31 voice clips against its 20 Hz `VoiceLevels` jaw envelope within one tick. Four non-vocal effects are explicitly checked to have no jaw envelope. This validates duration alignment, not audible playback direction or event scheduling; those still require an in-game check.
- `checkBehavior` checks six-face BodyFrame transforms and support rebasing; central mass-weighted head/neck/torso coupling; deterministic two-bone IK including mirrored poles and degenerate inputs; the legacy anatomy-region catalogue; support-frame 3D vision/elevation limits; aggressive rear-flank heading/candidate/scoring rules; movement-noise ranges; prey retention; route geometry; glass/door rules; social memory and idle-wander recovery. These deterministic checks deliberately avoid initializing Minecraft's global registries. They do not certify the accepted final model geometry.
- `MultipartProbeGameTests` still exercises the legacy Forge multipart prototype. It is historical API regression coverage only and does not certify the accepted final anatomy geometry.
- `checkModMetadata` checks the packaged Forge loader metadata, rejects NeoForge metadata in the release JAR, and checks the default glass tag.

Successful GitHub Actions runs upload the built JAR as `dweller-cave-forge-1.20.1` for 14 days. The latest fully validated artifact is from [CI run #336](https://github.com/ABSOLUTELYNOTXine/DWELLER-CAVE/actions/runs/51573051321), artifact [17763331127](https://github.com/ABSOLUTELYNOTXine/DWELLER-CAVE/actions/runs/51573051321/artifacts/17763331127). Commit `473c85f` passed the Windows/JDK 17 build, Gradle verification, all 14 required Forge GameTests, checksum generation, and artifact upload. The ZIP is 1,609,894 bytes; its contained JAR is 1,627,446 bytes with SHA-256 `9c48bd4ea8a62719207f162b5b03c88798ec0f21d449572696a71ce483e5482b`. This remains a test build, not a release. CI #336 verifies floor/wall/ceiling traversal, obstacle jumping, wildlife gaze, continuous head OBB collision against Minecraft block shapes, longest-safe-prefix clipping, and non-colliding torso geometry in the actual `Hunter.travel` movement path. The entity's broad posture bounds remain for non-block APIs; the root is made non-physical only during the already head-clipped movement call and restored in a `finally` block. Live client mesh alignment, dynamic jaw pose, multiplayer synchronization, live projectile behavior, arrow attachment, fluid/entity-query behavior around the logical root, and audible playback direction remain unverified.

Several intermediate movement runs exposed and resolved real defects: supported ceiling goals were projected back to the floor, server root dimensions did not refresh because the 1.20.1 `getDimensions(Pose)` override was misspelled, close-range wildlife gaze dropped when its bearing became undefined, and head-only movement initially preselected support faces too early. CI #336 is the current fully passing baseline: all 14 required Forge GameTests passed, including floor/wall/ceiling traversal, obstacle jumping, wildlife acquisition, head-only world collision against real block shapes, partial translation clipping, and torso-only non-clipping. `Hunter.travel` now uses that clip and temporarily bypasses the broad root AABB for the `Entity.move` call, restoring the prior physics flag immediately. This verifies server-side block movement, not every entity, fluid, client, or multiplayer interaction.

CI runs #59, #62, #65, and #66 reported success and uploaded JARs, but their job logs show that `runGameTestServer` never started the mod: registry loading failed with `Invalid UUID string: vorax:stunned`, followed by `Failed to start the minecraft server`. Those artifacts remain false positives and must not be treated as validated. The UUID was corrected and the GameTest workflow was hardened with a fresh-log marker gate. CI #75 was the first accepted runtime run. CI #615 extends it: Forge started three GameTests, logged `hunterPartsFollowBodyPoseAndRouteDamage`, `multipartProbeRegistersAndRoutesDamage`, and `hunterWandersWithoutPrey`, then reported `All 3 required tests passed` before uploading the artifact. The root `pack.mcmeta` is required for the mod data pack (including the `empty` GameTest structure) to load. The new `HeadSearch` deterministic checks prove the remembered yaw/pitch remains bounded and that search offsets sweep around the last bearing; they do not prove visual quality in the actual renderer. Run #61's pose checks and #58's mass-weighted simulation checks remain ordinary deterministic coverage, not proof of a fully playable release.

CI #336 is the current green run of the 14-test Forge suite with runtime head-only movement. The Hunter traversed floor → east wall → ceiling, with compact posture dimensions on the wall, and reached the ceiling destination. The obstacle-jump controller launched, followed its swept trajectory, landed beyond the barrier, and reached its route destination before autonomous wandering resumed. Wildlife and legacy regression tests also passed. `AnatomyGeometry` provides 15-axis OBB-vs-AABB overlap and conservative continuous translation/rotation sweeps; `AnatomyPose` exposes only skull, muzzle, and bridge as hard head geometry; `AnatomyCollision` queries actual block collision shapes and world-border/loaded-chunk boundaries, then clips root displacement to the longest safe prefix. `Hunter.travel` applies that clipped displacement while temporarily bypassing the broad root AABB for the `Entity.move` call and restoring the prior physics flag immediately. Server-side head-only block movement is now verified. Client mesh alignment, multiplayer synchronization, fluid/entity-query behavior, arrow attachment, dynamic jaw pose, and audible playback direction remain open.

The base AI review and remaining decisions are tracked in docs/AI-BEHAVIOR-AUDIT.md. Sound timing verification proves OGG duration and jaw-envelope alignment, not audible playback direction or live impact synchronization. All 35 OGG files and sounds.json are byte-identical to the original branch; the Forge port updates Stride at client-tick end instead of the original per-entity post-tick event, so this remains an in-game verification item.

The separate `verification/client/Check.java` harness is still tied to the older NeoForge source and is not part of the Forge 1.20.1 build. Port those tests before using them; do not compile the old harness against the Forge development classpath.

## Assets

The skin and audio are already in the source tree. The build requires no additional downloads for these assets.

- Run `java Hide.java` from the repository root to rebuild the 128 × 64 skin atlas.
- The [sound credits](src/main/resources/SOUND-CREDITS.txt) identify recordings from Schizo Cave Dweller, Pixabay and Freesound.
- After replacing voice recordings, run `python jaw.py` with NumPy and SoundFile installed. It measures levels at 20 Hz and updates `VoiceLevels.java` so the jaw follows the sound.

Read [ASSET-LICENSES.md](ASSET-LICENSES.md) before redistributing the repository or any built artifact. The code is MIT; bundled media may have separate terms.
