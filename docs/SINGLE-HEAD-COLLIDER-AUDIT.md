# Tracked anatomical hitboxes, head-only world collision and native Forge blood particles

**Target:** Minecraft 1.20.1, Forge 47.4.28, Java 17.  
**Active branch:** `port/forge-1.20.1`

## Anatomical collision

Raymond remains one normal root entity. No `PartEntity` children are registered.

Each of the 19 articulated regions in `AnatomyRegion` owns an independent oriented box derived from its solved pose: torso, waist, neck, skull, muzzle, bridge, jaw, both upper arms, forearms and palms, both thighs, shins and feet. The server pose solver supplies the centers and orientations; client rendering interpolates the same authoritative transforms.

The root entity AABB is the broad-phase envelope around all 19 region boxes. Player melee rays and projectile sweeps resolve against individual oriented boxes, and the exact region is retained for hit registration and arrow attachment. Hard block movement clips against only the four separate head-region OBBs (`SKULL`, `MUZZLE`, `BRIDGE`, `JAW`). The other 15 OBBs remain damage-only / soft pose regions and cannot block movement. Head-fluid checks use the same four head-region OBBs.

This is a 19-region articulated rig, not a polygon-mesh collider. Decorative teeth, nails and small surface details are not separate physical regions.

## Native blood droplets

Blood drops are registered by DWELLER-CAVE as its own Forge particle type, with an in-mod particle provider, sprite and particle definition. The jaw renderer spawns the native particle after recent damage while health is below the configured threshold. Forge server configuration controls enablement, health threshold, damage window and drip probability. No Simple Blood runtime lookup, reflection or NeoForge-only API is used.

## Automated verification

GameTests verify all 19 articulated regions have distinct OBBs, the root AABB envelopes the rig, ray queries resolve exact regions, hard world collision is clipped by the four separate head OBBs, and a block touching only soft torso / limb geometry does not stop movement. Jump, traversal, wildlife, glass, echo and wandering scenarios remain in the suite.

A passing server suite does not prove client visual calibration. Particle appearance and interpolation still require a real Forge client playtest.
