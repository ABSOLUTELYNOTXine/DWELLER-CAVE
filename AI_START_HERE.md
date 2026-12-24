# AI_START_HERE

Read this file before making changes to DWELLER-CAVE.

## Required reading order

1. [README.md](README.md) — project identity, current runtime baseline, and goals.
2. [Architecture audit](docs/ARCHITECTURE.md) — actual inherited implementation and known technical gaps.
3. [Subsystem map](docs/SUBSYSTEM-MAP.md) — supporting class roles and data flow.
4. [Raymond design](docs/RAYMOND-DESIGN.md) — target anatomy, collision, body physics, and obstacle-jump behavior.
5. [Single head collider and jump audit](docs/SINGLE-HEAD-COLLIDER-AUDIT.md) — one root OBB, landing-driven obstacle jumps, and optional Simple Blood lower-jaw drips.
6. [Behavior and environment](docs/BEHAVIOR-AND-ENVIRONMENT.md) — personalities, social memory, glass and obstruction behavior.
7. [Roadmap](docs/ROADMAP.md) — implementation order and outstanding verification.
8. [Contributing rules](CONTRIBUTING.md) — engineering and testing expectations.
9. [Asset licensing](ASSET-LICENSES.md) — third-party media restrictions.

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

- `Hunter` owns the primary server-side behavior state machine, perception, navigation and custom movement. It remains a large orchestration class and is an explicit staged-refactoring target.
- The production Hunter is one entity with one physical head collider: a composite oriented OBB enclosing the solved skull, muzzle, bridge and jaw. The root AABB is only its broad-phase envelope; exact world collision and head hit rays use the OBB. The remaining 19 anatomy transforms are procedural mesh / spring data only. There are no Forge `PartEntity` children, no multipart probe, and no per-limb or torso hitboxes.
- `Surface` provides the support-surface route graph for floors, walls and ceilings. Route state is keyed by both block position and attachment face.
- `Pounce` handles combat lunges and selected elevated drops. `ObstacleJump` is a separate ballistic controller for low obstacles 2–9 blocks ahead. It validates a supported landing and full swept head OBB path, then holds the existing procedural throw pose until actual block contact on descent. Live animation feel remains unverified.
- `GlassBreaching` plans posture-sized openings through tagged glass. Its impact progression has server GameTest coverage; visual alignment, diagonal approaches and full posture behavior still need live verification.
- `Skin` coordinates the procedural model and remains a large pose / geometry / visual-clearance module. Extracted modules include `SkinMotion`, `SkinAttention`, `SkinPosture`, `SkinKinematics`, `SkinMeshes`, `SkinMeshRenderer`, and `SkinFaceRenderer`. Keep further extraction staged and behavior-preserving.
- `BodyPose` advances bounded, damped server-side head → neck → torso center and angular spring chains in the shared six-direction `BodyFrame`. The client interpolates synchronized centers and quaternions using the same parent-pivot order. This is not yet a complete planted-limb contact solver; in-game calibration is still open.
- The physical collider is one composite head OBB, with an AABB envelope for vanilla broad-phase queries and oriented narrow-phase checks for movement and direct hit validation. Soft neck, torso, arms and legs remain pose constraints only. A dedicated client/server playtest is still required for entity targeting, pushes, fluids and tracking.
- The aggressive rear micro-peek includes a six-tick mutual-gaze freeze, a separate positional throat-rattle cue, and a challenge transition. Live visibility and audio overlap still need client playtesting.
- The sound bank contains 23 events and 35 clips. Eighteen recordings are identified as Schizo Cave Dweller material whose redistribution rights are unresolved; a successful test artifact is not automatically a distributable release.
- The Windows / JDK 17 workflow runs deterministic checks and 16 required Forge GameTests. Always inspect the latest workflow run and its job log before claiming a revision passed. Server GameTests do not prove live client rendering, remote attack routing, multiplayer tracking, or audible balance.

Source inspection does not prove that a feature works in a live game. Record automated and in-game verification separately.

## Non-negotiable design boundaries

- Server owns AI, navigation, movement decisions, body simulation, and damage.
- Client rendering may interpolate synchronized body state but may not decide authoritative gameplay.
- The physical world collider is one composite head OBB. The rest of the anatomy remains procedural pose / soft-constraint data, not independent physical or damage hitboxes. Do not reintroduce Forge multipart children or per-limb collision entities.
- Obstacle-clearing jumps must be distinct from combat pounce and elevated drop-leap behavior.
- Preserve the custom `Surface` graph unless tests demonstrate a replacement is correct.
- Trace every sound cue before reducing the sound bank. Do not redistribute third-party media without a license that permits it.
- Do not introduce temporary hacks, fake behavior, or broad rewrites that discard working systems.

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
