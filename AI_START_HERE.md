# AI_START_HERE

Read this file before making changes to DWELLER-CAVE.

## Required reading order

1. [README.md](README.md) — project identity, current runtime baseline, and goals.
2. [Architecture audit](docs/ARCHITECTURE.md) — actual inherited implementation and known technical gaps.
3. [Subsystem map](docs/SUBSYSTEM-MAP.md) — supporting class roles and data flow.
4. [Raymond design](docs/RAYMOND-DESIGN.md) — target anatomy, collision, body physics, and obstacle-jump behavior.
5. [Forge multipart audit](docs/FORGE-MULTIPART-AUDIT.md) — verified Forge part lifecycle, damage routing, and the remaining runtime test.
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

- `Hunter` owns the primary server-side behavior state machine and custom movement.
- Production `Hunter` exposes eighteen damage-only `PartEntity` regions: skull, muzzle, bridge, neck, torso, waist and twelve appendage regions. Their broad-phase bounds are followed by server OBB selection; they do not replace the root world collider. Jaw hinge alignment, persistent arrow embedding and live client attack dispatch remain open.
- `Surface` provides a custom support-surface route graph for floors, walls, and ceilings. Route costs are keyed by both block position and attachment face, with a deterministic check for all six attachment states.
- `Pounce` handles attack lunges and selected elevated drops with both body and head/neck clearance checks; it is not a general obstacle-jump planner.
- `VoraxClient`, `Rig`, `Stride`, and `Clearance` retain the procedural renderer, gait timing, contact response, and client-side geometry fitting.
- `BehaviorProfile` defines curious, ordinary and aggressive temperaments; `SocialMemory` stores bounded player familiarity and witnessed wooden-door locations for curious individuals. Door records survive NBT save/load but do not imply ownership outside the observed placement event.
- `GlassBreaching` plans a posture-sized opening through tagged glass in horizontal and vertical travel directions. Its in-game behavior remains unverified until tested in the port target.
- `ObstacleJump` is a separate non-combat grounded hop planner used from stalking, hunting, retreat and bank locomotion phases; it must not be merged into `Pounce`.
- `TraversalGeometry` contains registry-independent door, glass-depth, and diagonal obstacle-projection helpers shared with deterministic tests.
- `BodyFrame` provides the shared six-direction coordinate basis used by the renderer. `BodyPose` now contains posture anchors, server gait/turn/impact/support-balance inputs, and mass-weighted head → neck → torso spring chains for centers and root-relative segment rotation vectors. `Hunter` synchronizes three segment centers and three orientation vectors. Each orientation converts to a normalized quaternion. The renderer blends synchronized centers over its procedural pose; client orientation interpolation/application, detailed contact constraints, production multipart hitboxes, and live client/server attack routing remain unfinished.
- `HeadMotion` has damped head-motion response; it is not a complete server-authoritative head/neck/torso chain.
- The server still uses one posture-dependent whole-entity AABB for block movement. Eighteen separate damage-only anatomical regions are selectable, but the dedicated head-only world collider and articulated physical body are not implemented.
- The sound bank contains 23 events and 35 clips. Eighteen recordings are identified as Schizo Cave Dweller material that must not be redistributed without permission.
- Existing automated verification includes atlas, tunnel-pull, sound-bank, and behavior-profile/social-memory checks. The older registry, pursuit and client harness remains tied to the previous NeoForge code and still needs a Forge 1.20.1 migration.

Source inspection does not prove that the current project builds or works in a live game. Consult the latest GitHub Actions result and record in-game verification separately.

## Non-negotiable design boundaries

- Server owns AI, navigation, movement decisions, body simulation, and damage.
- Client rendering may interpolate synchronized body state but may not decide authoritative gameplay.
- The world collider, regional damage volumes, and soft anatomical constraints are separate systems.
- The target design uses a hard head/world collider, soft neck and torso constraints, and damage-only anatomical regions. The eighteen-region server prototype is implemented, but jaw transform parity, real client selection and the separate head/world collider remain open. See `docs/FORGE-MULTIPART-AUDIT.md`.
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
