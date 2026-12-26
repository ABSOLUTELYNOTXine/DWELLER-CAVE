# Working on DWELLER-CAVE

The project targets Minecraft Java Edition 1.21.1 and NeoForge 21.1. The development build uses NeoForge 21.1.268 and JDK 21.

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

Open a single-player world, then choose **Mods → Vorax → Config** in the pause menu. NeoForge enables server settings while the world is loaded. On a dedicated server, edit the server's copy. These values apply to the whole server.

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
| `breakBarricades` | true | true / false | Allow strikes to break recent obstructions and closed doors. Also respects `mobGriefing` and NeoForge protection hooks. |
| `grabPercent` | 27 | 0–100 | Chance of an ordinary grab when a standing attack can become one. The execution has its own conditions. |
| `grabLookPercent` | 60 | 0–100 | Chance of turning the view during a regular grab. Zero also disables the execution camera turn. |
| `feedOnZombies` | true | true / false | Allow hunting a zombie during the opening roam. |
| `impactRagdoll` | true | true / false | Allow Ragdollified to handle the tumble after a throw. |

## Test an encounter

Both commands require a player with permission level 2. The old `/maw` prefix still works.

1. Enter a covered Overworld cave at or below the height limit. Use Survival with hostile spawning enabled. Leave a connected, dark passage beyond the nearest bend.
2. Run `/vorax omen`. The first warning is due on the next check. The following two and the first spawn attempt are four seconds apart.
3. Run `/vorax status` for the countdown, loaded hunters, current phase, stance and recent route information. If the game can't find a valid location after ten tries, move to a different passage.

For a direct summon use `/summon vorax:vorax ~ ~ ~12`. Leave room for the creature. This skips the warning sequence and the opening roam.

## Verification

The Gradle `check` task runs as part of `build`. The repository also includes a GitHub Actions workflow at `.github/workflows/build.yml` configured to run this build on Windows Server 2022 with JDK 21 for pushes to `main`, pull requests, and manual dispatches.

- `checkAtlas` reads the skin from the finished JAR and checks coverage, tooth length, eye sockets and nail placement.
- `checkPulls` compares tunnel movement with the planted wrist across 71,680 steps, including turns, different speeds and negative coordinates.
- `checkSurfaceStates` verifies that route costs for the same `BlockPos` remain independent across all six support faces and across separate positions.
- `checkWatchPosts` verifies observation eye anchors, ground ducking, hanging eye height, and body-profile clearance volumes.
- `checkSounds` checks the packaged event definitions, subtitle keys and sound files.
- The static event-to-emitter map is documented in [`docs/SOUND-EMITTER-MAP.md`](docs/SOUND-EMITTER-MAP.md). It does not replace live audio review.
- `checkSoundEmitters` checks that every registered `Vorax` sound supplier is referenced by production Java source outside the registration class.

Use `-Dvorax.pursuitTrial=true` for the pursuit, tunnel, ledge and encounter lifetime checks. This client trial also constructs a no-floor east-wall-to-overhead-roof route and checks that the path changes support face without a 180-degree reversal.

Run the client checks with `-Dvorax.registryTrial=true` for a short test of the mod ID, entities, stun effect, skin, translated name and sound events in Minecraft.

The optional [client checks](verification/client/Check.java) create a test world, move the player, construct rooms and close the game when finished. Use a disposable instance. `checkClientHarness` compiles the harness as part of `build` against the NeoForge development classpath and main project classes. To execute it, package the compiled classes and that directory's `META-INF` in a separate test mod, then launch it alongside the project. Results go to `result.txt` in the test instance. Add `-Dvorax.poses=true` to the JVM arguments for the pose sweep. Neither test mod nor test world ships in the regular JAR.

## Assets

The skin and audio are already in the source tree. The build requires no additional downloads for these assets.

- Run `java Hide.java` from the repository root to rebuild the 128 × 64 skin atlas.
- The [sound credits](src/main/resources/SOUND-CREDITS.txt) identify recordings from Schizo Cave Dweller, Pixabay and Freesound.
- After replacing voice recordings, run `python jaw.py` with NumPy and SoundFile installed. It measures levels at 20 Hz and updates `VoiceLevels.java` so the jaw follows the sound.

Read [ASSET-LICENSES.md](ASSET-LICENSES.md) before redistributing the repository or any built artifact. The code is MIT; bundled media may have separate terms.

- `checkHuntingTrail` verifies confirmed circular movement samples and rejects straight corridors, simple backtracking, stale clues, and long tracking gaps.

The loop interception records only actual movement footsteps. It validates a two-block obstruction, then follows a short, floor-only route to a previously observed point on the other side; it cancels if the player closes the distance, the route is blocked, or the evidence expires.

- `checkWading` verifies the supported-depth boundary for shallow-water movement. Actual fluid and collision-volume behavior still needs the disposable in-game water trial.

The pathfinder, movement sweep, and target-state decisions share one wading classifier. Water is passable only when the actual fluid height fits on a supported tread; deeper water, bubbles, hazardous floors, and unbounded fluid volumes remain blocked.

- `checkCrossings` verifies that a screened two-part path preserves each verified floor cell and rejects discontinuous shortcuts.

The 1.2 through-gap ambush scans real sight occlusion from both sides of a narrow pillar, constructs separate entrance and exit routes from validated floor cells, pauses in the screened recess, then emerges on the far side. A fresh sighting, changed target clue, lost route, or timeout cancels it.

- `checkMantle` verifies the alternating handhold phases, monotonic rise across the lip, and bounded recovery of the ledge-climb trajectory.

The server ledge climb is a separate, temporary movement state. It begins only at a verified wall-to-floor route transition with both upper and side support, owns movement until the landing is stable, and aborts if the lip or swept collision volume changes. The client ClimbPose now drives the same timestamp through torso, palms, elbows, toes, and recovery. Client scenario 39 builds a sealed wall and checks the live transition, upper-tread clearance, and resumed pursuit; it is compiled into the harness but still requires an actual client run before acceptance.

- Client harness stage 39 is the in-game ledge-mantle trial. It exercises a sealed three-block barrier and checks the mantle state, peak height, body clearance, and pursuit after the crossing. It is not considered executed merely because the harness compiles.

- `checkThrows` verifies the v1.2 wall-throw launch vector and the post-throw target-selection window. The client harness also checks the solo-player reprieve and a visible close approach that starts pursuit before the roar track ends.

- `checkEncounterClock` verifies the one-warning schedule's natural and fast arrival bounds, and the randomized initial/repeat cooldown ranges.

Natural encounter timing now uses one warning, a randomized immediate/short/normal arrival, and a randomized repeat cooldown. The selected warning also reserves its remaining echo on the spawned Hunter so it does not immediately talk over the cue.

- `checkEncounterSignals` verifies that footsteps, mining, placement, and ordinary activity sounds retain distinct semantics.

Encounter sensing now stores confirmed steps separately from the latest audible event, retains mining/placement edits as work evidence, and listens for projectile, splash, door/container, landing, eating and drinking GameEvents. These sound-driven behaviors still need an in-game client trial.

- Foraging now checks eligible zombies in a 15-block radius, retains a selected meal while replanning, validates its live route and contact, and uses a successful-meal cooldown. The feeding clock also extends its post-meal pause when a player is visibly noticed; client stage 30 asserts the witness pause.

- `Acoustics.reaches` checks direct rays, short around-corner routes, and a bounded floor route before a clue can be heard. `SignalRules` verifies freshness and selection across work, ordinary activity, and footsteps. Live propagation still needs an in-game client/server trial.

- Client `LISTEN` pose now uses the server-selected ear side and a single eased 26-tick envelope to turn the head first, counter-shift the torso, and draw the near hand inward without moving loaded contacts. Visual acceptance still requires the in-game listening trial.

- `checkWorkRhythm` verifies that three or more same-site mining impacts establish a cadence, that a missing beat triggers only one short listening window, and that stale, duplicate, distant, or irregular impacts cannot extend it indefinitely. This is deterministic server-side coverage; the delayed-footstep behavior still needs an in-game mining trial.

- `RestPose` supplies three seeded upper-body idle gestures. `checkRestPose` verifies clearance gating, finite joint outputs, and complete release when the Hunter leaves its free standing state. The final motion still needs a client-world visual check.

- `VocalTiming` now owns one voice slot with explicit cue duration and priority rules. SNATCH and THROW are separate contact events; `HunterSound` fades replaced calls and overlays the contact transient without hard-stopping the voice. `checkVocalTiming` covers the schedule, tail hand-off, contact independence and pitch bounds. The client sound mix still requires an in-game audio trial. The extra HURT recording has not been added because its local licensed source asset is absent.

- `PursuitMemory` now samples only confirmed visible positions and accepted sound/block evidence. It recognizes repeated player checks, alarm periods, observed running direction, bounded crossing intercepts and the direction of nearby block work. `checkPursuitMemory` exercises those rules deterministically; the new attack gate also waits for a genuinely unwatched interval. These changes still need a player-controlled in-game trial.

- `PursuitMemory.pressing()` and `watchful()` now affect the probability of a stare bluff and suppress scavenging while the player is actively attentive or moving. `wary()` changes cover selection, and an observed running direction biases flank placement. These decisions use witnessed samples only; final behavioral acceptance remains an in-game trial.
- `VocalTiming.reserve` now receives the remaining duration of an already-playing encounter warning, so ordinary or higher-priority calls wait until that reserved warning echo ends. `checkVocalTiming` covers the boundary at the exact end of that reservation.

- `WorkRhythm.working` now distinguishes an active, repeatedly observed mining bout from a single hit. `pacePick` validates a short side approach with loaded chunks, floor support, three-block headroom, a clear bearing and a capped ground route. It advances only during the bounded post-impact window and returns to the existing missed-beat listening pause between impacts. `screenWork` can reserve a real cover position while the work signal persists. `checkWorkRhythm` verifies the timed movement window and its work-site boundary; the approach itself still needs an in-game mining trial.
