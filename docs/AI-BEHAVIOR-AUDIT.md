# Base AI and movement audit

**Scope:** static review of the Forge 1.20.1 branch, deterministic checks, and the six server-side GameTests in CI #102. This is not a claim that the behavior has been visually or audibly validated in a live world.

## Corrected behavior

- **Prey commitment:** a valid prey is no longer replaced by a routine 14-tick scan while Raymond is retreating, holding a stare-down, or committed to a cover/listen position. Reacquisition remains available if the current prey becomes invalid. Open stalking still permits opportunistic reconsideration.
- **Idle route dead end:** when a targetless Hunter exhausts a partial route without reaching its waypoint, it abandons that waypoint and chooses another instead of retrying the same route forever.
- **Sound resource path:** the jaw-envelope lookup accepts a bare clip stem, a Minecraft sounds/clip path, or a packaged .ogg resource path. CI checks all forms for all 35 clips.

## Open behavior decisions

### 1. Local vision and field of view

The optional Hackers & Slashers perception API is used when available. Without it, Awareness.alert() currently returns 100 for an ordinary visible player (except a crouched player in sufficiently dark conditions), while Hunter.sightLine() checks line of sight but not the Hunter's own forward viewing cone. Consequence: a standing player can be recognized immediately through a clear ray even when behind the creature or near the 62-block validity limit.

**Recommendation:** use a forward primary cone, delayed peripheral detection, and 360-degree hearing. Keep the HnS adapter optional, but give the standalone fallback its own distance, light, movement, and exposure calculation.

**Decision needed:** choose the primary and peripheral cone widths and how much movement / light should accelerate recognition.

### 2. Opportunistic prey changes during open stalking

The current correction keeps the prey stable in cover, retreat, and standoff. Outside those committed states, choose() still re-evaluates the three nearest visible/audible candidates every 14 ticks and can switch to a different player if the distance/evidence score wins.

**Recommendation:** keep one prey once an encounter has begun; permit a switch only after the original prey becomes invalid or remains without fresh sight, scent, or sound evidence for a configured interval. An alternative is to allow a nearby high-confidence threat to interrupt.

**Decision needed:** strict encounter lock or opportunistic prey switching in open stalking.

### 3. Head-led turning and body follow-through

Hunter.face() turns root/body yaw by 52% of the remaining angle per tick, capped at 13 degrees in STALK and 26 degrees in other phases, while head yaw can approach by 33 degrees per tick. The server BodyPose carries a bounded head-to-neck-to-torso inertia chain, but VoraxClient also applies render-time HeadMotion and procedural clearance/IK. The visible head can therefore have client-side motion that is not represented by the current server hit regions.

**Recommendation:** let the head take the initial turn, let the neck follow with damping, and slow body-yaw follow-through. Keep torso flex small (the current maximum angular offset is around 0.14 radians), while moving authoritative joint transforms into a shared anatomy pose.

**Decision needed:** approve the head-first turn response and the amount of torso follow-through.

### 4. Close-range pounce and aggressive-profile escalation

The stalking phase has two distinct early-escalation rules:

- An ordinary/curious Hunter that has remained in STALK for 12 ticks (0.6 seconds) and sees prey inside 6 blocks tries a spring-pounce. If no valid spring trajectory exists, it immediately calls challenge() instead of continuing the remaining watch timer.
- An aggressive Hunter with visible prey inside 25 blocks enters challenge after 10 ticks (0.5 seconds), ahead of the normal watch duration.

These may be intentional species/personality differences, but they make the watch setting less authoritative at close range.

**Recommendation:** retain an early close-range ambush for ordinary individuals, but require a stronger trigger (for example, sustained closing movement or the prey turning away) before the spring-pounce. Keep aggressive escalation, but make its range/time explicit and configurable.

**Decision needed:** should an ordinary individual attempt a near-instant close ambush, or finish most of its configured observation first? Should the aggressive profile keep its current 25-block / 10-tick escalation, or be slowed?

### 4. Wall and ceiling traversal

Surface models support cells and transitions. CI #805 / #102 proves that a route can be found from floor to wall to ceiling with the requested support face preserved. It does **not** prove that the live Hunter can physically traverse that route.

The root entity still uses posture-dependent, axis-aligned EntityDimensions (including the LOW box while crawling on a wall or ceiling). The model and BodyFrame rotate around the support normal, but the root AABB does not rotate with them. travel() and WorldCollision therefore validate a posture-sized world-axis box, not the articulated anatomy.

**Recommendation:** do not tune this with more box offsets. Move toward one server-authoritative anatomy pose and a head-led swept world collider; keep neck and torso as soft constraints, not extra hard blockers. Use exact per-part transforms for damage selection, separate from the root movement collider.

**Decision needed:** confirm the intended logical root anchor (body / centre-of-mass versus head-led anchor) before replacing the current root-collision model.

### 5. Targetless cave life

The no-prey fallback now chooses reachable dark floor waypoints and recovers from failed routes. It does not yet have a complete ambient routine: when no prey exists it mostly walks between waypoints and does not independently alternate between resting, listening, sniffing, and investigating environmental sounds.

**Recommendation:** make targetless behavior a low-priority loop: short wander, pause, head/ear scan, occasional sniff/listen, then another route. Keep it low-intensity and never fabricate a player target.

**Decision needed:** add ambient pause/listen/sniff states now or keep the current minimal waypoint behavior.

## Verification boundaries

- Six Forge GameTests passed in CI #102: multipart probe routing, the Hunter's current three proxy parts, targetless wandering, one-block jump-plan geometry, one glass block per impact, and floor/wall/ceiling route topology.
- checkSoundTiming verifies that 31 voice OGG durations match their 20 Hz jaw envelopes within one tick and that path normalization resolves all variants. Four non-vocal effects have no envelope.
- All 35 OGG resources and sounds.json are byte-identical between main and the Forge port. The attack cue mapping and draw/contact constants also match the original source. The client update hook differs: original per-entity post-tick versus Forge client-tick end. This may affect perceived synchronization, but does not establish reverse playback.
- The three production PartEntity regions remain broad HEAD / NECK / TORSO proxies. They are not final per-model-part hitboxes. Server-authoritative transforms for skull, muzzle, bridge, jaw, neck, body, waist, arms, forearms, palms, thighs, shins, and feet remain required.
- **Ragdollified:** the server bridge already reflects the API for starting, querying, and stopping player ragdolls during impacts/throws. The client bridge suppresses or removes duplicate rendered player bodies when the mod's ragdoll is active.
- **Ragdollified PR:** the current server bridge also checks the optional DownedManager hands-blocked state before allowing another grab/impact.
- **Ragdollified Amputation:** the existing hook marks the player's HEAD part as lost before the final execution death, but only when the mod is loaded and its death/player/headshot options are all enabled. It does not yet implement arbitrary limb-specific damage or amputations from ordinary strikes.
- **Simple Blood:** the client currently reflects into the external mod and emits its blood_drip particle at the lower jaw when the mod is loaded and its own global/low-health options allow it. This is not a self-contained Forge implementation. No NeoForge JAR has been inspected or embedded yet; the supplied JAR is still needed to extract only the particle assets and minimal behavior requested.
