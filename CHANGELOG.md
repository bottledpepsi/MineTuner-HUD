## Unreleased

### Added
- What-If: estimate how a recorded run would have gone with a faster or slower GPU or CPU, another resolution, a frame limit or more memory. Open it from the benchmark or compare screen, or bind a key. Results are estimates, not a simulation of the hardware, and the factors have not yet been checked against real recordings.
- What-If can time a settings change from a run recorded before it and one recorded after it on the same spot, then apply it to other runs on that graphics card.
- What-If scenarios can be saved and shared as codes, and an estimate can be saved as a run to compare. Measured changes are not put in codes.
- The What-If graph switches between frametime, render thread load and FPS.
- What-If names the bottleneck of the recording and of the estimate.
- Benchmarks also record GPU temperature, clock and VRAM, CPU load, rendered sections, chunk arrivals, entity types, particles, weather, FOV, GUI scale, entity distance, particle setting, processor and system memory.
- What-If can try render and simulation distance, entities, entity distance, particles, weather, FOV, hostile, passive and item entities, VSync, shaders, render scale and system memory. Their costs are assumptions and marked rough.
- What-If has a built-in GPU and CPU speed list based on Tom's Hardware figures, with search and an Update list button that downloads a newer one only when pressed.
- What-If can combine measured changes, apply presets, rename and delete saved scenarios, show differences and frametime percentiles, and read off any moment on the graph.
- Measure also reports how close the assumed costs came.
- The live buffer keeps a full minute of frames.
- What-If greys settings that are as recorded, keeps less used actions under More, confirms before deleting a scenario, fits small windows, and returns to the screen it was opened from. The Compare table and benchmark tiles fit small windows too.
- Benchmarks record the shader pack name, so Measure can name a pack change.
- What-If lists parts by name if you write `minetuner/hardware.csv` in the game folder, one `gpu,Name,score` or `cpu,Name,score` per line. Scores only need to be relative to each other, and your entries replace the built-in ones for that kind.
- Saved benchmarks now include `context.csv` and `meta.json`: GPU and render thread load, memory, collection pauses and the settings in use. Load estimates need GPU sensors turned on while recording.
- 28 stats. Settings and environment: render_dist, sim_dist, server_view, resolution, shaders, mods, mc_version, loader, java, os. Movement and player: sprinting, sneaking, move_state, vehicle, mount_hp, attack_cd, break_progress, absorption, xp_next, xp_total, effects, deaths_session. Items: durability, armor_dur, offhand, stack_size, empty_slots, cooldowns.
- Share codes: copy one list or all of them as short text from the sidebar's Look tab, and paste a code to add its lists beside yours. List names and screen positions are not included.
- Compare saved benchmark runs: the benchmark screen's Compare button shows two side by side with their frametimes overlaid.
- Stutter detector: frames far slower than usual are listed on the Stutters screen and marked on Modern frametime graphs, with any garbage collection or chunk loading seen in the same frame. These are coincidences, not causes.
- First-run presets (Minimal, PvP, Builder, Performance), offered when you first enter a world. Existing configs are not offered one and keep their lists.
- Modern style: a rounded dark card with Inter text (SIL OFL 1.1), white values with orange or red only for problems, and smooth graphs. It is laid out in screen pixels, with its own HUD size setting.
- Style setting per list. New lists are Modern; existing lists stay on Legacy.
- Each list has its own on/off switch beside its name in the editor. Lists that are off stay editable there.
- Smart Lists: the new Smart tab shows a list only in a chosen dimension, in multiplayer, while holding a tool, or while FPS is below a number you type. Require all or any. Lists currently hidden this way are marked in the editor.
- Time stats: a real-world clock and the in-game time (12 or 24-hour), the in-game day, and how long you have been in the current world or server. Share codes holding them need this version or newer.
- Profiles: separate sets of lists, with create, rename, copy, delete and switch from the new Profiles button in the editor. Your current lists become the first profile. Settings and saved themes are shared.
- Timed benchmarks: type a number of seconds and the run stops itself. Leave it blank to stop by hand as before.
- A recording pill at the top of the screen shows time left or elapsed, even with the overlay hidden.
- Saved benchmarks can be renamed (click the name on the Compare screen) and deleted.
- Commands: /minetuner whatif, /minetuner toggle [list], /minetuner profile <name> and /minetuner benchmark start [seconds], with name suggestions.
- Hardware alerts in Settings for GPU temperature, Java memory and video memory, each with its own limit, with an optional sound. All off until you choose them.

### Fixed
- Modern lists have a text shadow you can see, and no longer read the saved text size.
- Fixed a crash when the editor's side panel slid in from the left.
- Category headers in the side panel are solid bars, and the editor's control hints are gone.
- Values in Modern lists stay on the right edge instead of drifting inward after being wider.
- Text above a Modern graph no longer overhangs the card, and reads as name and value like other rows.
- Selecting a list no longer clears its center snapping.
- A number being typed into a stepper no longer draws twice.

### Changed
- Share codes use format 5, which has room for 256 stats. Older codes still import. Codes made now do not import into older versions.
- The side panel uses Inter, lists stats in their own order with search, a settings cog, a toggle and a drag handle, scrolls smoothly, and fades out while a list is dragged.
- Added a Minecraft font setting for Modern lists and menus.
- The editor has a side panel with live preview, replacing the list, empty-space and delete popup menus. Click a list to edit it. Everything the old popup menus did is in the sidebar.
- H opens the editor with nothing selected and a bar above the hotbar: show lists, Minecraft font, Reduce motion, new list, stutters and benchmarks.
- Lists are renamed by typing over their name.
- The benchmark and run comparison screens are rebuilt, with labelled graphs and explained numbers.
- Removed the Cloth settings that only sized the old popup menus.
- Added a Reduce motion setting.
- The frametime graph plots every frame instead of the 500 ms average. All graphs draw each column's min and max, so short spikes stay visible, with peak dots on the line.
- Graphs cover a fixed time window (10, 30 or 60 seconds, default 30) and scroll continuously.
- Values keep their widest recent width for 30 seconds, so panels no longer resize as digits change.
- Values pulse only when they cross a threshold, not on every change.
- Lists fade out and back in when switched or hidden by their conditions (instant with Reduce motion), and the editor's Off and Hidden tags are easier to read.
- The Smart tab says why a list is hidden, and shows your FPS while you pick a limit.
- Settings previews the clock style, and the time stats only rebuild their text when it changes.
- Profiles show how many lists each holds and a scroll bar when they don't all fit; Escape cancels a delete.
- Timed benchmarks: the seconds field takes only digits, Enter starts the run, times read as m:ss and the recording pill shows progress.
- Deleting a saved run keeps your other comparison pick, and Escape cancels a delete.
- Commands say more: /minetuner profile lists your profiles, timed starts show the length, and stop or toggle explain when nothing visible happens.
- Alert settings show the current reading beside each limit, and switching the alert sound on plays it once.
- In the editor, a list that is off or hidden is drawn see-through with a small badge beside it, instead of covered by a dark box.

## 1.5.0

### Changed
- Updated to Minecraft **26.4.1** (`minecraft_version=26.4.1`).
- Updated build/dependency versions in `gradle.properties`:
    - Fabric Loader `0.20.1`
    - Fabric Loom `1.19-SNAPSHOT`
    - Fabric API `0.170.0+26.4.1`
    - Cloth Config `26.1.170`
    - Mod Menu `22.0.0-rc.3`
- Updated Gradle wrapper (`gradle/wrapper/gradle-wrapper.properties`) and build configuration (`build.gradle`).
- Updated HUD rendering (`MineTunerRenderer.java`) for Minecraft 26.4.1.
- Added automated mod release publishing (`.github/workflows/release.yml` and `build.gradle`). this shit doesn't work

### Fixed
- Fixed the Editor GUI (`MineTunerGuiScreen`) and Benchmark GUI (`BenchmarkGuiScreen`) failing to render on Minecraft 26.4.1 by updating `extractRenderState` to the single-argument `(GuiGraphicsExtractor)` override signature, restoring `@Override`, and reading cursor coordinates via `g.mouseX()` / `g.mouseY()`.
- Tests