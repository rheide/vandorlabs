# Platform coverage

Forge 1.12.2 is the gameplay reference. NeoForge 1.21.1 is experimental. Its [vehicle guide](../../docs/vehicles-1.21.md), [Couplers](../../docs/couplers.md), [joined Arms](../../docs/native-joined-arm-platforms.md), [Turntables](../../docs/turntables.md) and [builder guide](../../docs/builders-1.21.md) describe the supported player paths.

NeoForge supports articulated section poses, seated passengers and saved cargo, Arm-owned payloads and hidden Extender sections. Settle a carried Arm before parking it. The [3.1 showcase](../../docs/versions/version-3.1.md) covers propulsion, displays and controller changes. Both loaders support [Iris Doors](../../docs/space-doors.md). External adapters vary by Minecraft version. Consult the [compatibility chart](../../docs/mod-compatibility.md) before admitting new block types.

The [historical inventory](feature-coverage.json) records an earlier conversion branch. Current support requires a registered player entry point and the focused check for that block family.

## Remaining differences players encounter on 1.21.1

- **Vehicle hulls.** The NeoForge scanner accepts up to 2,048 cells within 32 blocks of the Controller on each axis. Forge allows up to 32,768 cells. NeoForge carries single chests and barrels. Double chests, Programmable Doors (including Iris), Segmented Doors, Programmable Trapdoors and Ramp Controllers still lack vehicle adapters. Their placed-world features are available. [Native hull admission](../../platforms/neoforge-1.21.1/src/main/java/com/vandorlabs/neoforge/vehicle/NativeVehicleStructure.java)
- **Coupling and parking.** On NeoForge, attaching terrain sections and splitting independently controlled vehicles require Taxi on the ground. Forge also supports coupling in Hover. Park a NeoForge craft with its carried Arms at a settled endpoint. Forge can also carry an independently parked child craft on its landing gear. On NeoForge, multiple controllers require sections linked by Couplers. [Couplers](../../docs/couplers.md) · [Vehicle Mode](../../docs/vehicles-1.21.md)
- **External mods.** NeoForge covers selected decorative families and specific Mekanism and RFTools storage. The Forge chart's broader mod list and onboard Thermal Dynamics duct networks do not carry over. NeoForge also lacks the Forge JourneyMap high-cruise waypoint integration. [Compatibility by platform](../../docs/mod-compatibility.md)
- **Web maps.** The NeoForge Dynmap adapter supplies static artwork for Programmable Surfaces and Copy Controllers. Forge has much broader block coverage and can show configured finishes. [Dynmap coverage](native-dynmap-surface.md)
- **Old saves.** Selected legacy block and item data can be imported. A complete Forge 1.12.2 world or modpack conversion remains experimental. [Native platform notes](../../platforms/neoforge-1.21.1/README.md)
