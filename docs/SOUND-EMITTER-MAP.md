# Sound emitter map

**Scope:** static source audit of the default `main` branch, Minecraft 1.21.1 / NeoForge 21.1.268. This document maps registered sound-event IDs to the code paths that emit them. It does not claim that the clips sound appropriate, are mixed correctly, play correctly in multiplayer, or have cleared redistribution rights.

The current `sounds.json` contains 23 event IDs and 35 clip references. `Vorax.java` registers the event suppliers. `Stride` translates synchronized voice cues into local client sound instances, while `Encounter` emits the encounter-warning events and `Hunter` owns direct combat/death emissions.

## Event-to-emitter mapping

| Event ID | Gameplay emitter | Source path |
| --- | --- | --- |
| `scrape` | First encounter warning; selected instead of the lurking cue in the fast/random branch. | `Encounter.tick` |
| `breath` | Third encounter warning option; also the client inhale voice cue. | `Encounter.tick`, `Stride.speak` |
| `grip` | Default client voice-cue sound and the ordinary grip/strike sound branch. | `Stride.speak`, `Hunter` strike handling |
| `cry` | Roar cue. | `Stride.speak` |
| `rage` | Anger cue. | `Stride.speak` |
| `blow` | Hammer/impact strike sound (`Vorax.CRACK`). | `Hunter` strike handling |
| `pounce` | Shriek/pounce cue. | `Stride.speak` |
| `sniff` | Sniff cue. | `Stride.speak` |
| `echo` | Moan cue. | `Stride.speak` |
| `rattle` | Third encounter warning option. | `Encounter.tick` |
| `snap` | Snatch cue. | `Stride.speak` |
| `cast` | Throw cue. | `Stride.speak` |
| `bite` | Direct bite, leap-bite, and melee strike sound. | `Hunter` attack handling |
| `death` | Entity death sound. | `Hunter.getDeathSound` |
| `rumble` | Second encounter warning option. | `Encounter.tick` |
| `snarl` | Snarl cue, including obstruction and combat reactions. | `Stride.speak` |
| `lurking` | First encounter warning option. | `Encounter.tick` |
| `scream` | Scream and barricade-breach cues. | `Stride.speak` |
| `growling` | Growling cue. | `Stride.speak` |
| `mutter` | Mutter cue. | `Stride.speak` |
| `warning` | Second encounter warning option. | `Encounter.tick` |
| `nearby` | Nearby-presence cue. | `Stride.speak` |
| `hunt` | Chase/pursuit cue. | `Stride.speak` |

## Registration and resource coverage

- `Vorax.java` registers all 23 event suppliers with the matching resource ID.
- `sounds.json` assigns each event a subtitle key and one or more clip paths.
- The `checkSounds` build task reads the finished JAR and validates that every event has a clip, every subtitle key exists, and the expected bank contains 23 events / 35 distinct files.
- The `checkSoundEmitters` build task scans production Java source and fails when a registered sound supplier has no code reference outside `Vorax.java`.
- The successful Windows/JDK 21 CI #21 run validated 23 event definitions and 35 sound files. Later builds continue to run the same check.

## What this audit does not establish

- It does not establish that the sound vocabulary is well-sized or non-repetitive.
- It does not validate real playback levels, overlaps, cooldowns, distance attenuation, jaw timing, positional direction, or multiplayer synchronization by listening in-game.
- It does not clear third-party redistribution rights. `SOUND-CREDITS.txt` identifies 18 Schizo Cave Dweller recordings whose original rights are retained and which must not be redistributed without permission. Do not publish a JAR containing restricted recordings until permission is documented or the clips have been replaced with properly licensed alternatives.
- It does not select replacement clips or authorize removal of any existing sound.

The owner-approved next audio step remains listening to the existing set in the actual project, then choosing a smaller event vocabulary and updating the sound registrations, subtitles, envelopes, and verification together.
