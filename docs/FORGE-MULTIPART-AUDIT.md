# Forge 1.20.1 multipart entity API audit

**Target:** Minecraft 1.20.1, Forge 47.4.28, Java 17.  
**Status:** The isolated multipart probe and the production Hunter's three-region proxy integration are runtime-verified on the pinned Forge 47.4.28 / Java 17 target. CI run [#154](https://github.com/ABSOLUTELYNOTXine/DWELLER-CAVE/actions/runs/51422424777), commit `91e3f0b7e1d3043ec38e0d02d69aa781c59180e6`, passed all seven required Forge GameTests. The production test verifies three cached HEAD / NECK / TORSO child parts, unique and resolvable child IDs, parent tracking bounds, independent AABB lookup, packet target round-trips, exactly-once parent damage delegation, cleanup when the parent is removed, and the nearest-region ray result through `Hunter.pickAnatomyRegion()`. The test runs the shared immutable `AnatomyPose` across six support directions and four postures, and confirms unresolved limb regions fail closed. The JAR checksum and artifact upload also completed. These are server-side tests. Live client tracking, real client ray selection, network packet-handler dispatch, the complete `Player.attack` path, and per-mesh anatomical hit regions remain unverified.  
**Source snapshot inspected:** MinecraftForge `1.20.x`, commit `9bdb05a3ccdf1a2c849013fe3dac646d47083f37`. The pinned Forge build remains the final compatibility check.

## Parent entity contract

Forge extends Minecraft entities through `IForgeEntity`:

- `isMultipartEntity()` returns `true` for a multipart parent.
- `getParts()` returns the cached `PartEntity<?>[]`.
- Child parts are not saved or independently tracked. The parent owns their lifetime, positions, and client/server counterpart arrangement.
- The parent moves the child parts on both logical sides.

This fits Raymond as one real `Hunter` entity with child regions for head, neck, and torso. It does not require three separately spawned or saved mobs.

## World registration and queries

The Forge 1.20.x source patches show:

- `ServerLevel` maintains an ID-indexed part map. Its entity-added callback inserts the parent's parts; its removal callback removes them.
- The server avoids ticking each `PartEntity` as an independent entity.
- `ClientLevel` maintains its own part map. Parent tracking start inserts the parts, and tracking end removes them.
- `IForgeLevel#getPartEntities()` exposes the parts in the level.
- `Level` AABB queries consider both parts returned by a multipart parent and the level's part collection. The second path matters when a part overlaps the query but its parent bounds do not.
- `IForgeLevel` exposes `increaseMaxEntityRadius(double)`; the prototype must set an adequate query radius for the actual part layout instead of assuming the default is sufficient.

## Selection and damage routing

The Forge patch to `Player.attack(Entity)` first invokes `hurt(...)` on the selected `PartEntity`. The Forge debug `PartEntityTest` demonstrates the region-preserving route: the part's `hurt(DamageSource, float)` delegates to its parent exactly once. Later in `Player.attack`, Forge resolves the part's parent for post-hit weapon durability/enchantment handling; that later lookup does not replace the initial part damage target.

The intended route is:

1. Client ray selection returns one child part.
2. The interaction packet carries that part's entity ID.
3. Server resolution returns the matching child part.
4. The part delegates damage once to the parent.
5. The parent applies the authoritative region identifier and decides damage effects.

**Runtime-verified by CI #75:** for HEAD, NECK, and TORSO, the test constructs `ServerboundInteractPacket.createAttackPacket(part, false)`, writes it to a `FriendlyByteBuf`, reconstructs the packet, calls `getTarget(ServerLevel)`, and asserts reference equality with the original child part. The actual server log contains the unique completion marker after all assertions, and CI rejects the run if that marker is absent.

**Still open:** this test does not run a real network connection, `ServerGamePacketListenerImpl` dispatch, client ray selection, or `Player.attack`. A dedicated-server/client test must still verify that the client actually selects the intended child part and that the complete attack path applies damage to the parent exactly once.

## Part construction and packet IDs

This repository now includes a separate `vorax:multipart_probe` test entity based on the Forge debug example. It has HEAD, NECK, and TORSO parts and records `LastPartHit` / `PartHitCount` in the parent Forge persistent data. The probe does not modify the production `Hunter`.

Forge's debug `PartEntityTest` uses this pattern:

- Construct and cache child objects in the parent constructor.
- Return the same array from `getParts()`.
- Make parts pickable.
- Override `hurt` to delegate to the parent.
- Override `is(Entity)` so the part recognizes itself and its parent.
- Return `false` from `shouldBeSaved()`.
- Do not spawn child packets independently; the example's `getAddEntityPacket()` throws `UnsupportedOperationException`.
- Override the parent's `recreateFromPacket(ClientboundAddEntityPacket)` and assign child IDs using the same `i + packet.getId()` pattern as the Forge 1.20.x debug example.

This is a reference pattern, not proof that Raymond's exact pose and multiplayer lifecycle already work. The pinned Forge 47.4.28 child-ID scheme is now exercised by the isolated probe GameTest; production `Hunter` integration and live client tracking remain separate acceptance tests.

## Raymond implementation boundary

The runtime still has one posture-sized root `Hunter` AABB for ordinary entity/world collision. The production entity now exposes three cached child parts: HEAD, NECK, and TORSO. Their server-authored centers come from `BodyPose`; neck and head centers apply the shared parent-to-child rotations used by the procedural renderer. CI #130 verifies their registration, ID resolution, AABB query participation, packet target lookup, exactly-once parent damage routing, and parent-removal cleanup.

This is not the final anatomy system. The three child AABBs are coarse axis-aligned proxies, not fitted hit volumes for the visible meshes. The shared 23-mesh geometry catalog and 19-region parent hierarchy are defined. An immutable `AnatomyPose` snapshot now carries the three solved TORSO / NECK / SKULL anchors, with resolved parent-pivot centers, local and world orientations, oriented bounds, point containment, and nearest finite-segment region selection. The client interpolation path and server multipart placement consume the same local anchors and segment orientations; the server test exercises the `Hunter.pickAnatomyRegion()` wrapper. The remaining 16 logical regions do not yet have per-tick transforms. Limb IK, client clearance corrections, gaze/jaw secondary motion, actual client target selection, and the complete server damage-validation path are still open. The root AABB is also still separate from any future head-only world collider.

The remaining order is:

1. Move the remaining limb, jaw, muzzle, bridge, and waist transforms into the shared pose using actual procedural IK and clearance outputs.
2. Make the renderer consume those exact transforms while keeping cosmetic-only animation separate and bounded.
3. Derive per-mesh broad-phase bounds and transformed narrow-phase selection from the complete pose, not from the three current proxy regions.
4. Connect client ray selection and server hit validation through the stable region IDs without making parts block movement or save independently.
5. Verify client tracking, the complete Player.attack path, and multiplayer latency on a dedicated server/client.

Multipart parts are for hit selection. They are **not** a replacement for the world-block collider, soft body constraints, or a server-authoritative head sweep.

## Probe test procedure

1. In a Forge 1.20.1 world, run `/summon vorax:multipart_probe ~ ~ ~`.
2. Toggle F3+B and confirm the three child boxes are distinct and follow the parent.
3. Attack head, neck, and torso separately.
4. Run `/data get entity @e[type=vorax:multipart_probe,sort=nearest,limit=1] ForgeData`.
5. Inspect the four `Multipart*Id` fields to record the server-side IDs. Then confirm `LastPartHit` matches the selected region and `PartHitCount` increments exactly once per accepted hit. CI additionally round-trips `ServerboundInteractPacket` for every part and verifies `getTarget(ServerLevel)` returns that exact child object. The in-game attack still validates client ray selection and complete packet-handler / `Player.attack` behavior.
6. Repeat with a dedicated server and remote client to verify server target-ID resolution.

CI #75 successfully executed the GameTest and proved server-side registration, AABB lookup, child-ID packet target resolution, exactly-once parent damage delegation, and parent-removal cleanup for the isolated probe. Record live dedicated-server/client results separately; they are not covered by this GameTest.

## Required acceptance tests

- Parent add/remove registers and unregisters every part on the server.
- Client parent tracking adds/removes the same part IDs.
- Parent unload, reload, death, discard, and chunk-border transitions leave no stale entries.
- AABB queries find a part even when the parent root bounds do not overlap the query.
- Head, neck, and torso are selectable independently while standing, crouching, turning, climbing, and jumping.
- A serverbound attack resolves the correct child ID and causes exactly one parent damage call with the correct region.
- Parent-root interaction still works and does not double-apply a child hit.
- Parts do not block players, push entities, affect pathfinding, or collide with blocks.
- No child is independently saved, spawned, or ticked.
- Tracking and interpolation remain correct in multiplayer at different latencies.

Until these checks pass, regional damage remains a design target rather than a completed gameplay feature.

## Source references

- [Forge `IForgeEntity`](https://github.com/MinecraftForge/MinecraftForge/blob/9bdb05a3ccdf1a2c849013fe3dac646d47083f37/src/main/java/net/minecraftforge/common/extensions/IForgeEntity.java)
- [Forge `IForgeLevel`](https://github.com/MinecraftForge/MinecraftForge/blob/9bdb05a3ccdf1a2c849013fe3dac646d47083f37/src/main/java/net/minecraftforge/common/extensions/IForgeLevel.java)
- [Forge `PartEntity`](https://github.com/MinecraftForge/MinecraftForge/blob/9bdb05a3ccdf1a2c849013fe3dac646d47083f37/src/main/java/net/minecraftforge/entity/PartEntity.java)
- [Forge multipart debug example](https://github.com/MinecraftForge/MinecraftForge/blob/9bdb05a3ccdf1a2c849013fe3dac646d47083f37/src/test_old/java/net/minecraftforge/debug/entity/PartEntityTest.java)
- [Server-side part registration](https://github.com/MinecraftForge/MinecraftForge/blob/9bdb05a3ccdf1a2c849013fe3dac646d47083f37/patches/minecraft/net/minecraft/server/level/ServerLevel.java.patch)
- [Client-side part tracking](https://github.com/MinecraftForge/MinecraftForge/blob/9bdb05a3ccdf1a2c849013fe3dac646d47083f37/patches/minecraft/net/minecraft/client/multiplayer/ClientLevel.java.patch)
- [Level part selection queries](https://github.com/MinecraftForge/MinecraftForge/blob/9bdb05a3ccdf1a2c849013fe3dac646d47083f37/patches/minecraft/net/minecraft/world/level/Level.java.patch)
- [Player attack redirection](https://github.com/MinecraftForge/MinecraftForge/blob/9bdb05a3ccdf1a2c849013fe3dac646d47083f37/patches/minecraft/net/minecraft/world/entity/player/Player.java.patch)
