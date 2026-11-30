# Platform coverage

Forge 1.12.2 is the gameplay reference. NeoForge 1.21.1 is experimental. Its [vehicle guide](../../docs/vehicles-1.21.md), [Couplers](../../docs/couplers.md), [joined Arms](../../docs/native-joined-arm-platforms.md), [Turntables](../../docs/turntables.md) and [builder guide](../../docs/builders-1.21.md) describe the supported player paths.

NeoForge supports articulated section poses, seated passengers and saved cargo, Arm-owned payloads and hidden Extender sections. Settle a carried Arm before parking it. The [3.1 showcase](../../docs/versions/version-3.1.md) covers propulsion, displays and controller changes. Both loaders support [Iris Doors](../../docs/space-doors.md). External adapters vary by Minecraft version. Consult the [compatibility chart](../../docs/mod-compatibility.md) before admitting new block types.

The [historical inventory](feature-coverage.json) records an earlier conversion branch. Current support requires a registered player entry point and the focused check for that block family.

## Remaining differences players encounter on 1.21.1

- **Vehicle hulls.** Both loaders use the 32,768-block and 64-block span limits. NeoForge carries complete double chests, ordinary and Iris Doors, Segmented Doors, Programmable Trapdoors and retracted Ramp Controllers. Extended ramp terrain still requires a placed controller. [Native hull admission](../../platforms/neoforge-1.21.1/src/main/java/com/vandorlabs/neoforge/vehicle/NativeVehicleStructure.java)
- **Coupling and parking.** NeoForge supports grounded Taxi coupling, Hover coupling with sufficient lift, and a parked child craft supported by at least three wheels. A moving Arm must occupy a grid-aligned pose before parking. [Couplers](../../docs/couplers.md) · [Vehicle Mode](../../docs/vehicles-1.21.md)
- **External mods.** The platform chart records decorative blocks, storage, selected fluid transfers and optional JourneyMap support. The NeoForge Pipez adapter covers a direct fluid connection between a tank and APU. Consult the platform rows for each mod and its limits. [Compatibility by platform](../../docs/mod-compatibility.md)
- **Web maps.** The NeoForge Dynmap adapter supplies static artwork for Programmable Surfaces and Copy Controllers. Forge has much broader block coverage and can show configured finishes. [Dynmap coverage](native-dynmap-surface.md)
- **Old saves.** Selected legacy block and item data can be imported. A complete Forge 1.12.2 world or modpack conversion remains experimental. [Native platform notes](../../platforms/neoforge-1.21.1/README.md)
