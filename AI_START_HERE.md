# AI_START_HERE

Read this file before making changes to DWELLER-CAVE.

## Required reading order

1. [Hard project requirements](docs/PROJECT-HARD-REQUIREMENTS.md) — non-negotiable jump, accurate-hitbox, AABB and no-workaround rules.
2. [README.md](README.md) — project identity, current runtime baseline, and goals.
3. [Architecture audit](docs/ARCHITECTURE.md) — actual inherited implementation and known technical gaps.
4. [Subsystem map](docs/SUBSYSTEM-MAP.md) — supporting class roles and data flow.
5. [Raymond design](docs/RAYMOND-DESIGN.md) — target anatomy, collision, body physics, and obstacle-jump behavior.
6. [Current anatomical-hitbox implementation audit](docs/SINGLE-HEAD-COLLIDER-AUDIT.md) — 19 damage regions, four solid head regions, landing-driven obstacle jumps, and native lower-jaw drips.
7. [Behavior and environment](docs/BEHAVIOR-AND-ENVIRONMENT.md) — personalities, social memory, glass and obstruction behavior.
8. [Roadmap](docs/ROADMAP.md) — implementation order and outstanding verification.
9. [Contributing rules](CONTRIBUTING.md) — engineering and testing expectations.
10. [Asset licensing](ASSET-LICENSES.md) — third-party media restrictions.

## Repository identity

- Repository: `ABSOLUTELYNOTXine/DWELLER-CAVE`
- Default branch: `main`
- Working creature codename: Raymond.
- The source was moved from the author's earlier Vorax codebase. This is a continuation and redevelopment, not a clean-room rewrite.
- The imported project directory has been flattened. Source files are now at repository root.

## Runtime baseline

- Active port target: Minecraft Java Edition 1.20.1.
- Active port loader: Forge 47.4.28.
- Active port Java: JDK 17.
- Working branch: `port/forge-1.20.1`.
- The untouched `main` branch remains the NeoForge 1.21.1 / JDK 21 baseline until the Forge port is reviewed and accepted.
- Legacy mod ID: `vorax`.
- Entity ID: `vorax:vorax`.
- Main entity: `io.github.lexlavelock.vorax.Hunter`.
- Renderer: `VoraxClient`.

Do not rename the mod ID, package, entity resource locations, commands, or configuration names without a migration plan for existing worlds and saved entities.

## Verified facts from source inspection

- `Hunter` owns the primary server-side behavior state machine, target selection, navigation, movement, combat and interactions. `Awareness` computes the optional/local alert score; `HunterPerception` owns delayed visual player/wildlife recognition and shared per-entity exposure history. `Hunter` remains a large orchestration class and is an explicit staged-refactoring target.
- The current fixed rig has 19 primary anatomical OBB regions. It also publishes 15 independently tracked facial mesh components and 12 independently tracked claws from shared geometry catalogues. Runtime procedural parts have a server-authoritative registry with parent transforms, independent geometry, hit flags, head-only world-collision scope, persistence, synchronization, and lifecycle removal. This is substantially beyond the old 19-region baseline, but it is not yet a fully generic renderer-owned model-part graph: the 19 primary regions and built-in mesh catalogues are still declared separately from arbitrary runtime renderer lifecycle. The approved final target remains in `docs/PROJECT-HARD-REQUIREMENTS.md`.
- `Surface` provides the support-surface route graph for floors, walls and ceilings. Route state is keyed by both block position and attachment face.
- `Pounce` handles combat lunges and selected elevated drops. `ObstacleJump` measures the unsupported interval between actual floor-support boundaries; only a strict 2–9-block gap is eligible. Distance from Raymond to a wall is not the gap width. It validates supported takeoff, a landing footprint sampled across the current entity width, and the swept head geometry, then holds the procedural throw pose until actual landing contact. Forge GameTests cover excavated 1 / 2 / 9 / 10 block gaps, solid-obstacle rejection, and two- and nine-block flights. AI selection from a live chase and client visuals still need in-game verification.
- `GlassBreaching` plans posture-sized openings through tagged glass. Its impact progression has server GameTest coverage; visual alignment, diagonal approaches and full posture behavior still need live verification.
- `Skin` coordinates the procedural model and remains a large pose / geometry / visual-clearance module. Extracted modules include `SkinMotion`, `SkinAttention`, `SkinPosture`, `SkinKinematics`, `SkinMeshes`, `SkinMeshRenderer`, and `SkinFaceRenderer`. Keep further extraction staged and behavior-preserving.
- `BodyPose` advances bounded, damped server-side head → neck → torso center and angular spring chains in the shared six-direction `BodyFrame`. An up-to-48-pass inverse-mass projection preserves the torso–neck and neck–head rest lengths and removes relative radial joint velocity; a 96-tick deterministic stress test covers floor, wall, ceiling, attack, jump, landing and changing support masks. The client interpolates synchronized centers and quaternions using the same parent-pivot order. This is not yet a complete planted-limb contact solver; in-game calibration is still open.
- World collision tests the four separate head-region OBBs only, plus explicitly registered procedural head components marked world-collidable. Damage picking tests the 19 primary regions, 15 built-in facial components, 12 claws, and registered procedural parts independently. `Hunter` movement (including retreat, stride continuation, fluids and terrain clipping) and `ObstacleJump` clearance all consume the complete `anatomyPose()` snapshot, so registered head colliders are not dropped from physical queries. Registry updates validate the complete descendant graph so a hard collider cannot be carried outside the skull by reparenting a soft ancestor. The root AABB and expanded culling/pick bounds are broad-phase bounds only; soft neck, torso, waist and limbs do not veto terrain movement. A dedicated client/server playtest is still required for ordinary targeting, attack selection, pushes, fluids, and tracking.
- The head-led turn contract is explicit: the head can track a bearing by up to 33 degrees per tick while root yaw follows 52% of the remaining angle, capped at 13 degrees in STALK and 26 degrees otherwise. This is behavior-preserving extraction into `BehaviorRules`, not a new turn response; live visual calibration remains open.
- The aggressive rear micro-peek includes a six-tick mutual-gaze freeze, a separate positional throat-rattle cue, and a challenge transition. Live visibility and audio overlap still need client playtesting.
- The sound bank contains 23 events and 35 clips. Eighteen recordings are identified as Schizo Cave Dweller material whose redistribution rights are unresolved; a successful test artifact is not automatically a distributable release.
- The Windows / JDK 17 workflow runs deterministic checks and 31 required Forge server GameTest methods. CI #660 passed on `66a176a3b28e5af3e6c5040ceee24d72cb022daf`; the job log contains 32 distinct `VORAX_GAMETEST_PASS` markers because some methods report multiple assertions. `hunterResolvesServerPlayerMeleeAgainstAnatomy` verifies the server `DamageSource.playerAttack` path, exact selected part, accepted damage, and rejection through a solid occluder. `checkSoundTiming` also verifies all 23 registered sound event IDs have gameplay-source references, exact English subtitle coverage, and all 31 voice clips match their 20 Hz jaw envelopes. JAR artifact upload is license-gated and skipped unless `SOUND_ASSET_REDISTRIBUTION_CLEARED=true` is explicitly set after clearance. Always inspect the latest workflow run and its job log before claiming a revision passed. Server GameTests do not prove live client rendering, remote-client selection, the networked `Player.attack` round-trip, multiplayer tracking, or audible balance.

Source inspection does not prove that a feature works in a live game. Record automated and in-game verification separately.

## Non-negotiable design boundaries

- Server owns AI, navigation, movement decisions, body simulation, and damage.
- Client rendering may interpolate synchronized body state but may not decide authoritative gameplay.
- Keep independent per-model-part accurate hit geometry. Only the actual head geometry may block terrain; soft body regions must never become block blockers. Model-part hitboxes must be created and removed with runtime procedural parts. Do not reintroduce Forge multipart child entities or a multipart probe.
- Obstacle-clearing jumps must be distinct from combat pounce and elevated drop-leap behavior.
- Preserve the custom `Surface` graph unless tests demonstrate a replacement is correct.
- Trace every sound cue before reducing the sound bank. Do not redistribute third-party media without a license that permits it.
- Temporary hacks, fake behavior, compatibility blocklists, placeholder hitboxes and bandaids are prohibited. Implement the correct source-of-truth system and preserve working behavior.

## Implementation and verification workflow

For a large feature, prefer one coherent end-to-end implementation followed by a consolidated bug-fixing and verification pass. Avoid leaving multiple half-integrated subsystems.

Before changing a central system:
1. inspect its callers and synchronized data;
2. identify server/client ownership;
3. add characterization coverage for existing behavior;
4. implement the change with explicit failure and recovery behavior;
5. run `.\\gradlew.bat --no-daemon build` on Windows with JDK 17;
6. test the relevant behavior in a disposable game world;
7. update the architecture, design, and roadmap documents.

The GitHub Actions workflow uses `windows-2022` and JDK 17 for the Forge 1.20.1 port branch. A passing build is necessary but not sufficient for physics, navigation, collision, or animation changes.

## Code and documentation hygiene

- Keep new classes focused and avoid expanding the `Hunter` and `VoraxClient` monoliths.
- Prefer clear methods and explicit state over opaque flags or magic recovery paths.
- Avoid adding unnecessary inline comments; document architectural decisions in Markdown.
- Update the relevant documentation in the same change as a lasting design decision.
- Never claim a test passed unless its result was actually observed.
