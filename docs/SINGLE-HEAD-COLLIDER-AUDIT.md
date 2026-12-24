# Tracked anatomical hitbox rig and native Forge blood particles

**Target:** Minecraft 1.20.1, Forge 47.4.28, Java 17.  
**Active branch:** `port/forge-1.20.1`

## Anatomical collision

Raymond remains one normal root entity. No `PartEntity` children are registered.

Each of the 19 articulated regions in `AnatomyRegion` owns an independent oriented box derived from its solved pose: torso, waist, neck, skull, muzzle, bridge, jaw, both upper arms, forearms and palms, both thighs, shins and feet. The server pose solver supplies the centers and orientations; client rendering interpolates the same authoritative appendage snapshots.

The root entity AABB is only a broad-phase envelope around the separate region boxes. Melee rays and projectile sweeps resolve against individual oriented boxes, and the exact region is retained for hit feedback and arrow attachment. Block movement clips against the swept volumes of every tracked region, not a merged body box. Liquids retain the head-specific movement rule, evaluated against the separate skull, muzzle, bridge and jaw volumes.

This is a 19-region articulated rig, not a polygon-mesh collider. Decorative teeth, nails and small surface details are not separate physical regions.

## Native blood droplets

Blood drops are registered by DWELLER-CAVE as its own Forge particle type, with an in-mod particle provider, sprite and particle definition. The jaw renderer spawns the native particle after recent damage while health is below the configured threshold. Forge server configuration controls enablement, health threshold, damage window and drip probability. No Simple Blood runtime lookup, reflection or NeoForge-only API is used.

## Automated verification

GameTests verify every articulated region has a distinct OBB, the root AABB envelopes those volumes, rays query the exact parts, and movement is clipped by a body-part collision even when the skull itself clears the obstacle. Existing traversal, wildlife, glass, echo and wandering tests remain part of the suite.

A passing server suite does not prove client visual calibration. Particle appearance and interpolation still require a real Forge client playtest.
