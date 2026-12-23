# Plants & Zombies – unofficial Forge 1.20.1 port

A port of **[Plants & Zombies](https://github.com/joshxviii/plants-and-zombies)** by **joshxviii** from Fabric (Minecraft 26.x) to **Forge 1.20.1**.

> **This is a fan-made port. It is not made, checked, endorsed or supported by the original authors.**
> Please report problems with it [here](../../issues), not to them.
> If you play a version the original supports, use the original: [Modrinth](https://modrinth.com/mod/plants-and-zombies) · [CurseForge](https://www.curseforge.com/minecraft/mc-mods/plants-and-zombies) · [GitHub](https://github.com/joshxviii/plants-and-zombies)

## Credits

All ideas, art, models, animations, sounds and the original code belong to the Plants & Zombies team:

- **[joshxviii](https://github.com/joshxviii)** – author of the original mod
- **PopsicleNate** – art
- **[PatrikaVGM](https://www.youtube.com/@pattrika)** – art and raid music
- everyone who [contributed to the original](https://github.com/joshxviii/plants-and-zombies/graphs/contributors), translators included

Port to Forge 1.20.1: **KatalystCode**, written with the help of Claude (Anthropic's AI).

## What's in it

The aim is a faithful port: the same plants, zombies, raids, blocks, items and rules as the latest release of the original, **1.5.2**. I will try to keep this port up to date with the latest version of the original mod as it releases updates.

Features that are unfinished in 1.5.2 (Citron, Royal Sunflower, Gnomes, Lawn Mower, Time Machine and its dimensions) are in the code but **switched off**, as they are there in the public github and not enabled yet.

### What is different from the original

- It runs on Forge 1.20.1, so all code that touches Minecraft was rewritten for that version.
- Newer vanilla blocks, items and sounds that 1.20.1 lacks have stand-ins, for example a feather instead of a wind charge in the balloon recipe. With [Vanilla Backport](https://www.curseforge.com/minecraft/mc-mods/vanillabackport) or Trials installed, the newer ones are used automatically.
- Doom-shrooms don't destroy blocks by default. Set `doomShroomBreaksBlocks` to `true` in `config/plants-and-zombies/paz-server.json` for the original behaviour.
- The Almanac, a creative-only preview in 1.5.2, is left out until the original releases it properly.
- A few small bug fixes, some of them made by the original author after 1.5.2.

## Requirements

- Minecraft 1.20.1 with Forge 47.x
- [Kotlin for Forge](https://www.curseforge.com/minecraft/mc-mods/kotlin-for-forge) 4.12.0 or a newer 4.x

Jade, Vanilla Backport, Trials and dynamic lights mods are supported but not needed. The mod is needed on both the client and the server.

## Building

`./gradlew build` with Java 17; the mod ends up in `build/libs`.

## License

[Mozilla Public License 2.0](LICENSE), the same as the original. The files here are modified versions of the original's, or new files under the same license. The original source is at <https://github.com/joshxviii/plants-and-zombies>.

Plants vs. Zombies is a trademark of Electronic Arts. This project is not affiliated with or endorsed by Electronic Arts, PopCap, Mojang or Microsoft.
