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

## Multipart prototype and final hitbox scope

The production Hunter exposes three broad `PartEntity` proxy regions: HEAD, NECK, and TORSO. Their centers are derived from the immutable server-authored `AnatomyPose` snapshot. Its torso/neck/skull anchors, orientations, oriented-box queries and nearest finite-segment ray result are shared by the renderer interpolation path and server multipart placement. The GameTest exercises the production `Hunter.pickAnatomyRegion()` entry point and confirms it returns the same nearest-region result as the snapshot. CI #154 verifies these queries across six support faces and all four postures, plus server registration, packet target lookup, AABB queries, pose-following, exactly-once damage routing, and parent-removal cleanup. The three child AABBs remain broad proxies, not fitted per-mesh hitboxes; the ray helper is not yet wired into the live client target-selection or server `Player.attack` validation path.

The accepted design is one server-authoritative transform per independently rendered anatomical part, shared by the client renderer and server hit selection. The final system must cover skull/head, muzzle, bridge, jaw, neck, torso/body, waist, both upper arms, forearms, palms, thighs, shins, and feet. Decorative planes or teeth may be assigned to their parent anatomy where separate hit regions do not provide useful selection. PartEntity AABBs are broad-phase selection only; transformed narrow-phase geometry must use the same pose that renders the part. Do not add arbitrary box clouds or client-authoritative hit detection.

Use `/summon vorax:multipart_probe ~ ~ ~` in a disposable Forge 1.20.1 world. Toggle F3+B to see the probe's three child hitboxes. Attack head, neck, and torso separately, then inspect the parent:

```mcfunction
/data get entity @e[type=vorax:multipart_probe,sort=nearest,limit=1] ForgeData
```

The `LastPartHit` marker should match the selected segment and `PartHitCount` should increase once per accepted hit. The parent `ForgeData` also records `MultipartParentId`, `MultipartHeadId`, `MultipartNeckId`, and `MultipartTorsoId` for server-side ID diagnostics. CI run [#75](https://github.com/ABSOLUTELYNOTXine/DWELLER-CAVE/actions/runs/51351493315) on commit `1c33d14` successfully ran one Forge GameTest: it checked server registration/removal, child-ID lookup, AABB selection outside the parent bounds, exactly-once damage delegation, and a `ServerboundInteractPacket` round-trip for HEAD, NECK, and TORSO. The server log contained the unique `VORAX_GAMETEST_PASS` marker, which the workflow requires before it records a checksum or uploads the JAR. This verifies server-side target resolution on Forge 47.4.28. It does not exercise a live client connection, packet-handler dispatch, client ray selection, the real `Player.attack` path, or production `Hunter` parts. Keep the visible attack and dedicated-server multiplayer checks open until the production parts are integrated.

## Verification

The Gradle `check` task runs as part of `build`. GitHub Actions runs the build on Windows Server 2022 with JDK 17 for pushes to `main` and `port/**`, pull requests, and manual dispatches.

- `checkAtlas` reads the skin from the finished JAR and checks coverage, tooth length, eye sockets and nail placement.
- `checkPulls` compares tunnel movement with the planted wrist across 71,680 steps, including turns, different speeds and negative coordinates.
- `checkSounds` checks the packaged event definitions, subtitle keys and sound files.
- `checkSoundTiming` parses packaged OGG Vorbis headers and granule positions, then verifies each of the 31 voice clips against its 20 Hz `VoiceLevels` jaw envelope within one tick. Four non-vocal effects are explicitly checked to have no jaw envelope. This validates duration alignment, not audible playback direction or event scheduling; those still require an in-game check.
- `checkBehavior` checks the shared 23-mesh texel-grid geometry catalog, 19 stable anatomical region keys and their acyclic parent tree, immutable three-region `AnatomyPose` snapshots across six support faces and four postures, world-space transforms, fail-closed unresolved regions, nearest-region ray fractions, palm axis-permutation / jaw protection extents shared by SAT and clearance, oriented mesh AABB / point / segment queries, calm/ordinary/aggressive profile labels and stable IDs, prey reacquisition only after current prey invalidation, aggressive full-circle flank heading / rear-sector gates / bounded retry timing, calm/ordinary/aggressive corner-peek timing, orthonormal BodyFrame axes and local/world/quaternion round trips for six support directions, support-frame vector rebase and floor-to-wall pose continuity, posture-specific BodyPose anchors/bounds, bounded posture transitions, server gait phase, body/head turn inertia, mass-weighted head-to-neck-to-torso center/angular coupling, normalized segment quaternions, translation/rotation spring bounds, landing-impact compression, support-balance masks and spring recovery, six-way route-state cost isolation, pure door geometry, posture-scaled glass depth, diagonal obstacle projection, shelter-door NBT persistence and limits, profile weighting, prey-retention policy during retreat/standoff/cover, exhausted idle-wander route recovery, targetless listening/sniffing pause policy, familiarity thresholds, threat reduction, and bounded social memory. The renderer interpolates server-authored torso, neck, and head quaternions and applies them in support-frame order around their corresponding pivots on top of procedural gaze/jaw pose; `checkBehavior` covers quaternion normalization/composition, slerp midpoint, pivot rotation, and preserved segment length. It still needs visual in-game calibration, especially in tight tunnels, wall/ceiling transitions, attack poses, and clearance fallback. Its geometry checks deliberately avoid initializing Minecraft's global registries.
- `MultipartProbeGameTests` covers server-side registration, ID lookup, AABB selection, exactly-once damage delegation, parent-removal cleanup, `ServerboundInteractPacket` round-trips, production `AnatomyPose` centers, nearest-region ray selection through `Hunter.pickAnatomyRegion()`, connected flank routing through a deliberate cave opening, and `Corner` occlusion integrity. CI #75 first proved the isolated probe; CI #615 integrated three coarse proxy regions into the production Hunter. CI #791 covered probe registration, production Hunter part pose-following and damage routing, targetless movement, obstacle-jump geometry, and staged glass impacts. CI #805 added floor/wall/ceiling route topology; CI #102 repeated the six tests after prey-retention and idle-wander recovery changes. CI #130 added the closed-chamber cave-echo route proof. CI #144 verified shared `AnatomyPose` anchors. CI #154 covered nearest-ray ordering, profile labels and prey reacquisition. CI #252 passed the compact connected/sealed flank-route test alongside floor/wall/ceiling topology. CI #263 passed all nine required Forge GameTests, including the corner test that breaks the upper return wall and blocks the eye pocket. The test log markers are mandatory before checksum and artifact upload. These are server-side tests; they do not exercise a live client connection, the complete `Player.attack` path, live client ray selection, per-mesh exact hit volumes, the visual quality of micro-appearances, or full physical Hunter traversal over a wall/ceiling route. The three production proxy regions remain a prototype and are not per-model-part hitboxes.
- `checkModMetadata` checks the packaged Forge loader metadata, rejects NeoForge metadata in the release JAR, and checks the default glass tag.

Successful GitHub Actions runs upload the built JAR as `dweller-cave-forge-1.20.1` for 14 days. The latest validated artifact is attached to [CI run #263](https://github.com/ABSOLUTELYNOTXine/DWELLER-CAVE/actions/runs/51471531775). Its artifact is 1,537,503 bytes and expires on January 7, 2027. CI #263 passed the Windows / JDK 17 build, deterministic checks, all nine required Forge GameTests, checksum recording, and artifact upload. It is a test build, not a release. Live physical wall traversal, visual head/neck/body response, accurate per-model-part hit selection, real client attack targeting, and audible playback direction still need in-game or multiplayer verification. The Hunter's three broad PartEntity regions are only a multipart prototype, not final per-model-part hitboxes.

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
