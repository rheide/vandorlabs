# Dialog parity between Forge and NeoForge

Forge 1.12.2 dialogs are the visual and interaction reference. The NeoForge adapter should change the Minecraft drawing, inventory and network APIs while retaining logical pixel positions, visible controls, labels, option order, enabled conditions, reverse clicks and compact-layout behavior. Native functionality tests establish their own scope; they do not by themselves establish presentation parity.

## Shared presentation boundary

`com.vandorlabs.ui.DialogStyle` contains the authored panel palettes, title offsets, logo geometry and flat notebook-tab states. The Forge `DialogHeader` and `DialogTabButton` consume its logo and tab calculations. `NativeDialogVisuals` and `NativeDialogTabButton` adapt those same values to native drawing and widget APIs. Native family adapters now select their Source style explicitly. This does not make their family-specific control layouts shared.

The logo uses the original `textures/gui/vandor_logo.png`, a maximum height of 21 logical pixels, aspect 12:7 and an eight-pixel right margin. Header-fill height and logo positioning height are separate: the Ramp fills 28 pixels but uses the original default 24-pixel logo positioning. Resource conversion must copy the original logo without resampling.

Shared appearance does not mean applying one color to every dialog. The Source families use dark programmable panels, teal machine panels and translucent inventory panels. The Infuser now follows the standard mod header and slot/progress presentation in both versions; its former Furnace background and flames are removed. The Light's manually drawn level track and the Ramp's Forge slider are also distinct widget presentations.

## Dialog definitions

The table tracks which definitions the two Minecraft clients consume. A shared shell covers the panel, title and logo. A shared page also owns the control positions and state.

| Native screen | Forge reference | Existing sharing and concrete remaining presentation boundary |
|---|---|---|
| `NativeCubeScreen` | `GuiProgrammableWall` | Both bind `ProgrammableBlockDialog`, `SlabStairDialog`, `PlainWallDialog`, `DiagonalWallDialog`, `PortholeDialog` and `DiagonalGlassDialog` for their corresponding roles. `WallVariantDialog` places the corner geometry and texture-join controls after the relevant material controls. |
| `NativeStorageScreen` | Programmable block housing dialog | Reuses `ProgrammableBlockDialog` and the Source dark shell, logo and widget presentation. |
| `NativeTriggerScreen` | `GuiProgrammableTrigger` | Shared trigger controls with the Source 24-pixel dark shell, title offset, logo and notebook/button presentation. |
| `NativeBinaryControlScreen` | `GuiRedstoneChannel` | Shared mounted-control/dialog input policy; Source dark body and teal 24-pixel header, logo and notebook/button presentation are bound. Dedicated transmission widget geometry remains an adapter boundary. |
| `NativeDoorScreen` | `GuiSpaceDoor` | Shared `SpaceDoorDialog` controls with the Source opaque teal shell, 24-pixel header, logo and notebook/button skin. |
| `NativeGlassScreen` | `GuiProgrammableGlass` | `GlassDialog` owns finish, tint, corner geometry, playback, frame controls and join packing. Both regular and diagonal glass use `GlassNavigationDialog` for the optional Navigation page. |
| `NativeLightScreen` | `GuiProgrammableLight` | Both use `LightDialog` for Light, Frame, Slab and Redstone controls and the manual brightness track. |
| `NativeScreenScreen` | `GuiAnimatedScreenSelector` and related screen dialogs | `ScreenEditorDialog` defines playback, speed, frame, fit, split, activation and Done. `DisplayArmDialog` defines the pose controls. `RedstoneRowsLayout` defines the selected-row list, title and footer, Add/Delete/Up/Down and the row controls for normal and split displays. |
| `NativePropulsionScreen` | Propulsion branch of `GuiRedstoneChannel` | Both use `PropulsionDialog` for thruster particle, shape, join, activation and channel controls. |
| `NativeTrapdoorScreen` | `GuiProgrammableTrapdoor` | Both use `TrapdoorDialog` for the housing and redstone pages. |
| `NativeSegmentedScreen` | `GuiSegmentedDoor` | Both use `SegmentedDoorDialog` for the door, glazing, tread and redstone controls. |
| `NativeCanopyScreen` | `GuiLargeCanopy` | Both use `CanopyDialog` for Canopy, appearance and instrument options. |
| `NativeRampScreen` | `GuiRampController` | Both adapters consume `RampDialog`, including seven modes, scan/travel choices, offsets, compact branches and control state. Source header/logo, notebook/buttons and the scoped activation control are bound; focused widget checks cover all six faces and both housing variants. |
| `NativeCopifierScreen` | `GuiDuplifier` | Shared `CopifierDialog` controls, Source 22-pixel shell/logo and notebook/button presentation. |
| `NativeCredentialReaderScreen` | `GuiTokenSlot` | Both consume `CredentialReaderDialog` for the Security and Redstone pages, credential picker position, mount and behavior options, inline transmitter, and the fixed vehicle-access behavior. |
| `NativeWirelessScreen` | `GuiWirelessRedstone` | Both consume `WirelessDialog` for the adaptive panel, Transmitter and Receiver branches, face order, signal control, receiver sliders and inline transmitter anchor. |
| `TransmitterScreen` | `GuiTransmitterItem` | Both consume `WirelessDialog.Item` for the held-item panel, channels field and Done button. Editing becomes available after the held stack synchronizes. |
| `NativeProgrammerScreen` | `programmer.client.GuiProgrammer` | Both consume `ProgrammerDialog` for the 228/264-pixel viewport branches, notebook tabs, inventory slots, Journal controls and paper, and state-dependent footer. The Source header has no logo. |
| `NativeGearScreen` | `GuiModularGear` | Consumes `GearDialog` controls and panel size, Source header-free teal shell/title/logo, notebook tabs and ordinary buttons. Dedicated slider variants still require their Source-specific skin review. |
| `NativeTrackScreen` | `GuiTrack` | Both consume `TrackDialog` for the header-free body, style selector, appearance and diagnostic text, reverse cycling, and Done control. |
| `NativeLegacyLandingScreen` | `GuiLandingGear` | Both consume `LandingGearDialog` for the adaptive panel, General and Redstone tabs, activation order, extension-length slider, per-footprint labels, receiving-field hints and Done control. |
| `NativeSeatScreen` | `GuiProgrammableChair`, `GuiConnectedSeat`, pilot-height dialog | Both bind `SeatDialogLayout` for the Programmable Chair and the connected Luxury and Military seats, including the preview, style, angle and height controls. |
| `NativePlateScreen` | `GuiPressurePlate` | Both consume `PlateDialog` for the adaptive programmable panel, tabs, picker, output and sensitivity choices, inline transmitter anchor, explanatory text and Done control. |
| `NativePortScreen` | `GuiResourcePort` | Both consume `ResourcePortDialog`: Source 308×280 geometry, viewport scale restoration, three notebook pages, six faces, throughput/channels, option labels/order, reverse cycling and horizontal battery gauge. Native legacy widget IDs remain mapped without changing transport. |
| `NativeBufferScreen` | `GuiStorageStatus` | Both consume `BufferDialog` for adaptive 354×238 limits, the GUI-scale fallback, tabs, material picker, status gauge and shape/texture choices. Batteries open the dedicated Resource Port editor. |
| `NativeRackScreen` | `GuiModuleRack` | Both consume `ModuleRackDialog` for adaptive 348×250 limits, Housing/Redstone pages and per-module tabs, route hotbar sampler, activation selector, receiving field and status labels. The Power Port control is on Redstone. |
| `NativeSurfaceScreen` | `GuiProgrammableSurface` | Both consume `SurfaceDialog` and the Source adaptive programmable panel, 18-pixel header/title/logo, Active/Inactive IDs, layout order, Custom picker, Done control and reverse cycling. |
| `NativeCopyScreen` | `copier.client.GuiCopyController` | Both consume `CopyControllerDialog` for the 400×228 maximum panel, height slider, chip mount visibility, increment and channel fields, activation selector, two-line status panel and footer. |
| `NativeCouplerScreen` | `GuiCoupler` | Both consume `CouplerDialog` for the Redstone tab, channel field, activation, articulation and status. The native latch uses the second column of the articulation row. |
| `NativeTurntableScreen` | `GuiTurntable` | Both consume `TurntableDialog` for the adaptive Mechanism and Redstone pages, scale controls, activation choices, four signal fields and transfer controls. The native quarter-angle Turn and explicit Save Redstone actions use the shared layout's dedicated bounds. |
| `NativeVehicleControllerScreen` | `VehicleClient.Preview` | Both consume `VehicleControllerDialog` for the shell, tabs, vehicle name and chip writer, Security button, flight readout anchors and footer. Available conversion modes and input fields follow each loader's existing vehicle controls. |
| `NativeBuilderScreen` | `GuiSynthesisTower` | Both adapters consume `SynthesisDialog`: 348×306 normal or 312×240 compact, matching translucent shell, flat design rows, notebook tabs and all 43 inventory slots. Native resize preserves slot identities and the open window; full and compact views have focused actual-client coverage. |
| `NativeInfuserScreen` | `GuiMatterInfuser` | Both adapters consume `InfuserDialog` for the standard mod header, three physical slots, slot frames, progress and sunlight status. Neither uses a vanilla Furnace background or flame gauge. |
| `NativeApuScreen` | `GuiAPU` | `ApuDialog` defines the generator, connection and energy readouts, and the three redstone fields. |
| `NativeDriveScreen` | `GuiNavigationTable` | `DriveDialog` defines the Maxwell Engine and Redstone pages. `CoreDialog` defines the displays, optional Keyboard and decorative Engine pages, and role-specific Redstone controls for other Cores. |
| `NativeCockpitScreen` | `GuiCockpit` | `CockpitDialogLayout` and `RedstoneRowsLayout` describe monitor, casing, pilot and control-row pages. The Advanced Pilot Chair uses the same editor for its touch panel and both armrests. |
| `NativeArmorScreen` | `GuiProgrammableArmor` | `ArmorDialog` defines the adaptive panel, item preview, material picker and Done button. |
| `NativeApplianceScreen` | `GuiChipAppliance` | `ApplianceDialog` defines the inventory, chip slot and redstone pages. |
| `NativeNavigationTableScreen` | `GuiNavigationTable` | Both use `NavigationTableDialog` for the artwork picker, Animated/Static, playback speed, receiving channels and Manual/Redstone activation. Redstone activation controls stationary artwork. The Navigation map remains interactive with its existing power behavior. |
| `NativeWaypointScreen` | `GuiAutopilot` | Both use `WaypointDialog` for route and waypoint editing. |
| `NativeObserverScreen` | Observer in `GuiNavigationTable` | Both use `ObserverDialog` for scan state, RF status and separate receive and transmit settings. |

## Widget artwork boundary

`NativeDialogButton` uses the exact three Source 200×20 button states in a
200×60 GUI sheet. It retains half-width cropping rather than modern nine-slicing,
normal/disabled text colors and the Source yellow hovered text. The ordinary
buttons in all screen families and the nested transmission widget use this
adapter. No new options or packet operation indices are introduced.

Authored notebook tabs are not vanilla buttons. Their idle/hover/selected fills, two-pixel underline, text colors and text placement are shared explicitly in `DialogStyle` and `NativeDialogTabButton`.

## Verifying placement

`DialogPage` carries resolved control IDs, logical bounds, widget kinds, labels and enabled states. Dialog adapters bind these controls to Minecraft widgets and actions. For example, both Maxwell editors consume `DriveDialog` and both Display Arm pose editors consume `DisplayArmDialog`.

`DialogWidgetPlacement` runs the same fixture through the production Forge and NeoForge widgets at 320×240, 427×240 and 641×361 logical pixels. It checks positions, dimensions, labels, enabled states and a grid of clicks spanning each widget's four edges. The framebuffer fixture covers selected and idle tabs, normal and extra-wide buttons, a field, a slider, a boxed activation selector and the header logo. Run `python tools/check_dialog_adapter_pixels.py --live` to launch the two generic fixtures sequentially and compare their framebuffers. The Forge fixture uses the platform's existing live runner and its normal client prerequisites. To compare existing images, pass the Forge and NeoForge `adapter.png` paths in that order. The comparison normalizes framebuffer scale and checks every visible pixel's position in each widget region. It also checks the colors of the tabs, Done, activation body and logo, and the activation caption's bounds and text color.

`checkDialogBindings` runs under the ordinary Gradle `check` task. It inventories production container screens and verifies that each designated Forge and NeoForge binding references its portable definition. New adapters must use the shared widget factories. The check rejects unregistered editors, missing bindings, and additional direct widget construction or repositioning in existing adapters. The explicit ceilings in the check identify the legacy binding sites still to migrate.

Use the gallery to review family-specific content and identify missing captures. `tools/compare_dialog_galleries.py` pairs the two manifests and accepts supplemental Maxwell, Cockpit, Advanced Pilot Chair, Synthesis Tower and Observer focus screenshots. An unmatched screenshot identifies a coverage gap. For inventory editing, permission checks or network changes, exercise the relevant player interaction separately.
