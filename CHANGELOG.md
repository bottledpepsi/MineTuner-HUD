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