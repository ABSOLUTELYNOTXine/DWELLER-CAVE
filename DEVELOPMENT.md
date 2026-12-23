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

## Multipart prototype and final hitbox scope

The production Hunter exposes eighteen cached `PartEntity` regions: HEAD, MUZZLE, BRIDGE, NECK, TORSO, WAIST, and both sides of the upper arms, forearms, palms, thighs, shins and feet. Every child uses a mesh-derived broad-phase AABB; the server's oriented-OBB narrow phase selects the nearest anatomical region before routing the accepted hit to the parent. The children remain separate from block collision, entity pushing, independent saving and independent mob behavior.

Direct player melee follows Forge's native `Player.attack` path. Because a `PartEntity` is not a `LivingEntity`, one `CriticalHitEvent` listener restores vanilla fall-critical eligibility for Hunter child targets. It respects the vanilla full-charge/falling conditions, preserves explicit mod DENY/ALLOW results and custom multipliers, and lets `Player.attack` apply the modifier once. The child resolver forwards the already calculated amount; it does not apply enchantments or critical multipliers again. The Windows/JDK 17 GameTest calls the actual `Player.attack` method and verifies an ordinary fully charged hit plus a falling critical at 1.5x exactly once.

Arrow and non-arrow Projectile sources are resolved against their swept movement segment and the nearest transformed region. The Forge GameTests exercise the standard swept AABB query and the server OBB resolver for Arrow and Snowball damage sources. This is server-side resolver coverage; it is not yet a live projectile-tick collision test in a connected client world.

The twelve appendage transforms are solved on the server with shared two-bone kinematics, fitted through cave clearance, and synchronized for client interpolation. Muzzle and bridge have independent transforms and hit regions. The animated lower jaw remains grouped with HEAD because its gape/hinge is still client-derived and is not yet part of the shared server pose. Central head/neck/trunk rendering still needs live alignment calibration. Arrow embedding, client ray selection, actual network packet-handler dispatch, and dedicated multiplayer attack routing remain unverified. CI run [#224](https://github.com/ABSOLUTELYNOTXine/DWELLER-CAVE/actions/runs/51457930955), commit `c5b985c`, passed all eleven required Forge GameTests on Windows/JDK 17 and uploaded artifact [17716440627](https://github.com/ABSOLUTELYNOTXine/DWELLER-CAVE/actions/runs/51457930955/artifacts/17716440627).

Use `/summon vorax:multipart_probe ~ ~ ~` in a disposable Forge 1.20.1 world. Toggle F3+B to see the probe's three child hitboxes. Attack head, neck, and torso separately, then inspect the parent:

```mcfunction
/data get entity @e[type=vorax:multipart_probe,sort=nearest,limit=1] ForgeData
```

The `LastPartHit` marker should match the selected segment and `PartHitCount` should increase once per accepted hit. The parent `ForgeData` also records `MultipartParentId`, `MultipartHeadId`, `MultipartNeckId`, and `MultipartTorsoId` for server-side ID diagnostics. CI run [#204](https://github.com/ABSOLUTELYNOTXine/DWELLER-CAVE/actions/runs/51440004864) on commit `f77a1b6` passed the production sixteen-region Hunter GameTest. It verifies all child IDs, server registration, packet target resolution, conservative OBB envelopes, nearest-region ray selection, exactly-once damage routing for all sixteen parts, and parent-removal cleanup. The isolated three-part `MultipartProbe` remains as a separate Forge API regression test. This is server-side GameTest coverage, not a live client connection: client tracking/interpolation under latency, packet-handler dispatch, full `Player.attack`, and dedicated multiplayer remain open.

## Verification

The Gradle `check` task runs as part of `build`. GitHub Actions runs the build on Windows Server 2022 with JDK 17 for pushes to `main` and `port/**`, pull requests, and manual dispatches.

- `checkAtlas` reads the skin from the finished JAR and checks coverage, tooth length, eye sockets and nail placement.
- `checkPulls` compares tunnel movement with the planted wrist across 71,680 steps, including turns, different speeds and negative coordinates.
- `checkSounds` checks the packaged event definitions, subtitle keys and sound files.
- `checkSoundTiming` parses packaged OGG Vorbis headers and granule positions, then verifies each of the 31 voice clips against its 20 Hz `VoiceLevels` jaw envelope within one tick. Four non-vocal effects are explicitly checked to have no jaw envelope. This validates duration alignment, not audible playback direction or event scheduling; those still require an in-game check.
- `checkBehavior` checks six-face BodyFrame transforms and support rebasing; central mass-weighted head/neck/torso coupling; deterministic two-bone IK including mirrored poles and degenerate inputs; eighteen solved anatomy regions; support-frame 3D vision/elevation limits; aggressive rear-flank heading/candidate/scoring rules; movement-noise ranges; prey retention; route geometry; glass/door rules; social memory and idle-wander recovery. These deterministic checks deliberately avoid initializing Minecraft's global registries. They do not prove live rendered-vs-OBB alignment.
- `MultipartProbeGameTests` covers the isolated probe and production Hunter: eighteen independent parts, unique IDs, simulated packet target-ID lookup, OBB envelopes, nearest-hit ray selection, exactly-once parent damage routing, Arrow/Snowball swept-segment region selection, native `Player.attack` damage and a fully charged falling critical applied once, plus child cleanup. The full eleven-test suite also covers adult cow/sheep/villager hunts, targetless wandering, one-block obstacle-jump geometry, one-glass-block-per-impact, floor/wall/ceiling Surface topology, and cave echo around an open corner but not through a sealed divider. CI [#224](https://github.com/ABSOLUTELYNOTXine/DWELLER-CAVE/actions/runs/51457930955) passed all eleven required markers on Windows/JDK 17 and uploaded artifact [17716440627](https://github.com/ABSOLUTELYNOTXine/DWELLER-CAVE/actions/runs/51457930955/artifacts/17716440627). These are server-side GameTests. They do not prove live client tracking, the actual network packet-handler path, client ray selection, live projectile collision, physical wall/ceiling traversal, or exact rendered-vs-OBB alignment.
- `checkModMetadata` checks the packaged Forge loader metadata, rejects NeoForge metadata in the release JAR, and checks the default glass tag.

Successful GitHub Actions runs upload the built JAR as `dweller-cave-forge-1.20.1` for 14 days. The latest validated artifact is attached to [CI run #224](https://github.com/ABSOLUTELYNOTXine/DWELLER-CAVE/actions/runs/51457930955), artifact [17716440627](https://github.com/ABSOLUTELYNOTXine/DWELLER-CAVE/actions/runs/51457930955/artifacts/17716440627). It includes the eighteen-region production multipart pass, server OBB selection, native melee/critical forwarding, Arrow/Snowball swept-region tests, synchronized limb transforms, support-frame vision, wildlife prey coverage, targetless wandering, obstacle-jump geometry, glass breaching and cave sound propagation. It remains a test build, not a release. Live physical wall traversal, central mesh alignment, dynamic jaw hitbox, client multiplayer attack routing, live projectile collision, arrow embedding and audible playback direction remain unverified.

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
