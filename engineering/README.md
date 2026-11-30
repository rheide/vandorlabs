# Engineering reference

Build the Forge 1.12.2 JAR with Java 8 and the root Gradle wrapper. On Linux, `./build.sh` writes the standard JAR to `build/libs/`. On Windows, set `JAVA_HOME` to a JDK 8 and run `.\gradlew.bat jar`. The [NeoForge project](../platforms/neoforge-1.21.1/README.md) uses Java 21 and its own wrapper.

| Working on | Start here |
| --- | --- |
| Choosing focused checks or preparing a release | [Project rules](../AGENTS.md), [regression notes](../agent-notes/feature-regressions.md), [release checks](release-checks.md), [test artifact retention](test-artifact-retention.md) |
| Porting gameplay | [Platform boundaries](multiversion-boundaries.md), [coverage](notes/feature-coverage.md), [native cell transfers](notes/native-cell-transfers.md) |
| Vehicle and mechanism ownership | [Coupler constraints](notes/coupler-graph-constraints.md), [Turntables](notes/native-turntable.md), [Ramp recovery](native-ramp-recovery.md) |
| Rendering, models and performance | [Renderer notes](render-performance.md), [benchmark archive](performance/), [model sources](models/) |
| Documentation assets | [Gallery conventions](../docs/gallery/CONTRIBUTING.md), [texture generator](../tools/generate_texture_browser.py), [motion capture](motion-capture.md) |

[Subsystem notes](notes/) retain implementation contracts and focused regression evidence. The [player handbook](../docs/index.html) covers construction, controls and supported blocks.
