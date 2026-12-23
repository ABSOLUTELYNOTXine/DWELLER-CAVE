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

## Multipart probe

Use `/summon vorax:multipart_probe ~ ~ ~` in a disposable Forge 1.20.1 world. Toggle F3+B to see the three child hitboxes. Attack head, neck, and torso separately, then inspect the parent:

```mcfunction
/data get entity @e[type=vorax:multipart_probe,sort=nearest,limit=1] ForgeData
```

The `LastPartHit` marker should match the selected segment and `PartHitCount` should increase once per accepted hit. The parent `ForgeData` also records `MultipartParentId`, `MultipartHeadId`, `MultipartNeckId`, and `MultipartTorsoId` for server-side ID diagnostics. CI runs a Forge GameTest that verifies server registration/removal, child-ID resolution, AABB selection outside the parent bounds, and exactly-once damage delegation for all three parts. For every part, the test also serializes a real `ServerboundInteractPacket`, decodes it, calls `getTarget(ServerLevel)`, and checks that the exact child object is returned. This verifies the packet target resolver on Forge 47.4.28, but does not exercise a live client connection, packet-handler dispatch, client ray selection, or `Player.attack`. Repeat the visible attack test in dedicated-server multiplayer. The probe is separate from the production Hunter and is not evidence of production multipart integration.

## Verification

The Gradle `check` task runs as part of `build`. GitHub Actions runs the build on Windows Server 2022 with JDK 17 for pushes to `main` and `port/**`, pull requests, and manual dispatches.

- `checkAtlas` reads the skin from the finished JAR and checks coverage, tooth length, eye sockets and nail placement.
- `checkPulls` compares tunnel movement with the planted wrist across 71,680 steps, including turns, different speeds and negative coordinates.
- `checkSounds` checks the packaged event definitions, subtitle keys and sound files.
- `checkBehavior` checks orthonormal BodyFrame axes and local/world/quaternion round trips for six support directions, support-frame vector rebase and floor-to-wall pose continuity, posture-specific BodyPose anchors/bounds, bounded posture transitions, server gait phase, body/head turn inertia, mass-weighted head-to-neck-to-torso center/angular coupling, normalized segment quaternions, translation/rotation spring bounds, landing-impact compression, support-balance masks and spring recovery, six-way route-state cost isolation, pure door geometry, posture-scaled glass depth, diagonal obstacle projection, shelter-door NBT persistence and limits, profile weighting, legacy-profile fallback, familiarity thresholds, threat reduction, and bounded social memory. The renderer interpolates server-authored torso, neck, and head quaternions and applies them in support-frame order around their corresponding pivots on top of procedural gaze/jaw pose; `checkBehavior` covers quaternion normalization/composition, slerp midpoint, pivot rotation, and preserved segment length. It still needs visual in-game calibration, especially in tight tunnels, wall/ceiling transitions, attack poses, and clearance fallback. Its geometry checks deliberately avoid initializing Minecraft's global registries.
- `MultipartProbeGameTests` contains a Forge GameTest for server-side part registration, ID lookup, AABB selection, exactly-once damage delegation, parent-removal cleanup, and `ServerboundInteractPacket` serialization/deserialization followed by `getTarget(ServerLevel)` for HEAD, NECK, and TORSO. The CI workflow now requires the unique `VORAX_GAMETEST_PASS` marker in a freshly generated server log, checks the task exit code, and rejects known registry/startup failures. These packet assertions are not considered runtime-verified until a green CI run contains that marker. Even then, the test does not exercise a live client connection, packet-handler dispatch, client ray selection, or `Player.attack`.
- `checkModMetadata` checks the packaged Forge loader metadata, rejects NeoForge metadata in the release JAR, and checks the default glass tag.

Successful GitHub Actions runs upload the built JAR as `dweller-cave-forge-1.20.1` for 14 days. The run summary includes its SHA-256 checksum.

CI runs #59, #62, #65, and #66 reported success and uploaded JARs, but inspection of their job logs found that `runGameTestServer` never started the mod: registry loading failed with `Invalid UUID string: vorax:stunned`, followed by `Failed to start the minecraft server`. Gradle nevertheless returned success, so their GameTest steps were false positives; none of those artifacts is accepted as a validated game build, and the multipart packet assertions were not executed. The regular Windows / JDK 17 build and deterministic checks did pass. Commit `b3f986a` replaces the invalid attribute-modifier ID with a stable UUID, adds a format check, emits a unique GameTest completion marker, and makes CI reject a missing marker or startup-failure text. Do not mark the packet test runtime-verified until a subsequent run passes this guard. Run #61's deterministic pose checks and #58's mass-weighted simulation checks are ordinary `checkBehavior` coverage, not proof of a successfully booted GameTest server.

The separate `verification/client/Check.java` harness is still tied to the older NeoForge source and is not part of the Forge 1.20.1 build. Port those tests before using them; do not compile the old harness against the Forge development classpath.

## Assets

The skin and audio are already in the source tree. The build requires no additional downloads for these assets.

- Run `java Hide.java` from the repository root to rebuild the 128 × 64 skin atlas.
- The [sound credits](src/main/resources/SOUND-CREDITS.txt) identify recordings from Schizo Cave Dweller, Pixabay and Freesound.
- After replacing voice recordings, run `python jaw.py` with NumPy and SoundFile installed. It measures levels at 20 Hz and updates `VoiceLevels.java` so the jaw follows the sound.

Read [ASSET-LICENSES.md](ASSET-LICENSES.md) before redistributing the repository or any built artifact. The code is MIT; bundled media may have separate terms.
