# Asset licensing and provenance

## Scope of the MIT license

The MIT License in `LICENSE` covers the original source code and project-authored documentation in this repository, to the extent that the project author owns those rights.

It does **not** grant new rights to third-party recordings, screenshots, third-party graphics, Minecraft assets, or other material whose terms are controlled by someone else. Those materials retain their own terms even when they are stored beside MIT-licensed source code.

Do not assume that the entire repository, a built JAR, or every file in a release is MIT-licensed.

## Audio

The current sound bank contains 23 sound events and 35 OGG clips. The full source and edit information is in [SOUND-CREDITS.txt](src/main/resources/SOUND-CREDITS.txt).

### Schizo Cave Dweller recordings

The upstream [CurseForge license page](https://www.curseforge.com/minecraft/mc-mods/schizo-cave-dweller/license) currently identifies the project license as **All Rights Reserved**. That project-level status is not a redistribution grant for extracted recordings; written permission for the audio is still required.

The credits identify 18 files derived from Schizo Cave Dweller 1.21.1 recordings: 14 excerpts and four complete chase recordings.

The credits explicitly state that original rights are retained and that these recordings must not be redistributed without permission. They are **not** relicensed under MIT by this repository.

Affected files:

- `scrape0.ogg`
- `grip0.ogg` through `grip3.ogg`
- `cry0.ogg`, `cry1.ogg`
- `rage0.ogg`, `rage1.ogg`
- `pounce0.ogg`, `pounce1.ogg`
- `snap0.ogg`
- `cast0.ogg`
- `death0.ogg`
- `chase_1.ogg` through `chase_4.ogg`

Their presence in the historical source tree is not proof of permission to redistribute them. These files are still present in the current public repository, so the licensing question is not only a future release concern. Treat the existing public asset bundle as provisional: obtain permission to keep redistributing the recordings, or remove/replace them before presenting the complete repository or a build containing them as freely redistributable.

### Freesound recordings

The credits identify seven directly sourced Freesound clips as CC0 1.0:

- `breath0.ogg`, `breath1.ogg`
- `blow0.ogg`
- `sniff0.ogg`
- `echo0.ogg`
- `rattle0.ogg`
- `bite0.ogg`

The source pages and edits are listed in `SOUND-CREDITS.txt`. Preserve those references when replacing or editing the files.

### Pixabay recordings

The credits identify seven Pixabay source recordings used to make ten clips:

- `rumble0.ogg`
- `snarl0.ogg`
- `lurking0.ogg`, `lurking1.ogg`
- `scream0.ogg`
- `growling0.ogg`
- `mutter0.ogg`
- `warning0.ogg`
- `nearby0.ogg`, `nearby1.ogg`

These remain subject to the Pixabay Content License cited in `SOUND-CREDITS.txt`; they are not MIT assets.

**Creator-label clarification:** the linked pages for `scream0.ogg`, `mutter0.ogg`, and `nearby0.ogg` / `nearby1.ogg` are Pixabay pages. Their displayed artist names are `zerokingfull (Freesound)`, `Bananaboatman33 (Freesound)`, and `Zrte (Freesound)` respectively; the parenthetical is part of the creator label, not the source-page domain. Each linked page itself states that the file is free to use under the Pixabay Content License. Keep these files attributed to those creators and Pixabay, not as directly sourced Freesound CC0 clips. See the exact pages: [Monster Roar 02](https://pixabay.com/sound-effects/horror-monster-roar-02-102957/), [Monster Howl](https://pixabay.com/sound-effects/horror-monster-howl-85304/), and [Monster breathing](https://pixabay.com/sound-effects/film-special-effects-monster-breathing-67456/). This clarification does **not** grant rights to the restricted Schizo Cave Dweller recordings listed above.

## Images and other media

- `docs/vorax.png` and `docs/lava.png` are Minecraft screenshots. They are not covered by the project's MIT code license and may contain game content subject to Mojang/Microsoft terms.
- `docs/buttons/` contains social-platform badge images inherited from the earlier README. Their provenance should be checked before reuse in redistributed materials.
- `src/main/resources/assets/vorax/textures/entity/hide.png` is the project's generated creature atlas. Its generator is `Hide.java`. Treat this as a project-authored asset only to the extent that its visual content is original.
- Third-party libraries and build tooling retain their own licenses.

## Release rule

Every new audio, image, animation, model, texture, font, or other non-code asset must have a recorded source, creator, license, and required attribution before it is merged. If redistribution permission is unclear, do not include the asset in a public release. Never use the root MIT license as a substitute for checking asset provenance. The GitHub Actions JAR upload is disabled by default and requires the repository variable `SOUND_ASSET_REDISTRIBUTION_CLEARED=true` after written permission is recorded or all restricted clips have been replaced and re-licensed. This gate does not retroactively clear the copies already present in the public source tree.
