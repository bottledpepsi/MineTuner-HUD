<div align="center">

<img src="src/main/resources/assets/minetuner/icon.png" width="96" height="96" alt="MineTuner HUD icon">

# MineTuner HUD

**Customisable performance and stats HUD for Fabric.**

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Minecraft](https://img.shields.io/badge/Minecraft-26.4.1%2B-brightgreen.svg)](https://bottledpepsi.github.io/MineTuner-HUD/usage.html#install)
[![Fabric Loader](https://img.shields.io/badge/Fabric%20Loader-0.19.5%2B-lightgrey.svg)](https://fabricmc.net/)
[![Java](https://img.shields.io/badge/Java-25%2B-orange.svg)](https://bottledpepsi.github.io/MineTuner-HUD/usage.html#install)

</div>

MineTuner HUD replaces the vanilla debug screen with a HUD that shows only the stats you care about. Build as many lists
as you like, drag them anywhere, style them with themes, and benchmark your performance. It is client-side only, so it
works on any server.

- **Smart Lists** show up only when they matter: in a dimension, in multiplayer, holding a tool, or when FPS drops.
- **Profiles** keep whole sets of lists you can switch between.
- **Benchmarks** can be timed, renamed and deleted.
- **Alerts** warn you about a hot GPU or nearly full memory, if you ask them to.

## Install

Requires Minecraft 26.4.1 or a later 26.4 release, Fabric Loader, Fabric API and Java 25+. Drop the jar in your `mods` folder,
launch the game, then press **H** (or run `/minetuner gui`) to open the editor.

## Documentation

Everything else lives in the **[docs](https://bottledpepsi.github.io/MineTuner-HUD/)**:

- [Usage](https://bottledpepsi.github.io/MineTuner-HUD/usage.html): install, editor controls, themes, benchmark mode
- [Stat reference](https://bottledpepsi.github.io/MineTuner-HUD/stats.html)
  and [template mode](https://bottledpepsi.github.io/MineTuner-HUD/template-mode.html)
- [Hardware sensors](https://bottledpepsi.github.io/MineTuner-HUD/hardware-sensors.html) (optional GPU stats, built in or
  through LibreHardwareMonitor)
- [Building and contributing](https://bottledpepsi.github.io/MineTuner-HUD/building.html)

## License

[GNU General Public License v3.0](LICENSE)

The bundled Inter font is licensed under the [SIL Open Font License 1.1](src/main/resources/assets/minetuner/font/LICENSE-Inter.txt).
