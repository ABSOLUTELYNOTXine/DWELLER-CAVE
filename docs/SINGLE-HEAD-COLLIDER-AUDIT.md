# Current anatomical OBB baseline: head-only world collision and native Forge blood particles

> **Status:** This file audits the implementation that currently exists. Its fixed 19-region OBB model is not the final target. The required dynamic per-model-part accurate-hitbox registry is specified in [PROJECT-HARD-REQUIREMENTS.md](PROJECT-HARD-REQUIREMENTS.md).

**Target:** Minecraft 1.20.1, Forge 47.4.28, Java 17.  
**Active branch:** `port/forge-1.20.1`

## Anatomical collision

Raymond remains one normal root entity. No `PartEntity` children are registered.

Each of the 19 articulated regions in `AnatomyRegion` owns an independent oriented box derived from its solved pose: torso, waist, neck, skull, muzzle, bridge, jaw, both upper arms, forearms and palms, both thighs, shins and feet. The server pose solver supplies the centers and orientations; client rendering interpolates the same authoritative transforms.

The root entity AABB is a non-authoritative engine envelope around the current OBBs only. It must not confirm a hit or participate in terrain collision or movement clipping. Player melee rays and projectile sweeps resolve against individual oriented boxes, and the exact region is retained for hit registration and arrow attachment. Hard block movement clips against only the four separate head-region OBBs (`SKULL`, `MUZZLE`, `BRIDGE`, `JAW`). The other 15 OBBs remain damage-only / soft pose regions and cannot block movement. Head-fluid checks use the same four head-region OBBs.

This is only the existing 19-region cuboid OBB baseline, not a complete accurate-hitbox implementation. Decorative teeth, nails, fringe, tufts and other rendered details do not yet all have independent geometry-derived hitboxes. Runtime-created model parts do not automatically register hit geometry. These are known gaps, not approved exclusions.

## Native blood droplets

Blood drops are registered by DWELLER-CAVE as its own Forge particle type, with an in-mod particle provider, sprite and particle definition. The jaw renderer spawns the native particle after recent damage while health is below the configured threshold. Forge server configuration controls enablement, health threshold, damage window and drip probability. No Simple Blood runtime lookup, reflection or NeoForge-only API is used.

## Automated verification

GameTests verify all 19 articulated regions have distinct OBBs, the root AABB envelopes the rig, ray queries resolve exact regions, hard world collision is clipped by the four separate head OBBs, and a block touching only soft torso / limb geometry does not stop movement. Jump, traversal, wildlife, glass, echo and wandering scenarios remain in the suite.

A passing server suite does not prove client visual calibration. Particle appearance and interpolation still require a real Forge client playtest.
