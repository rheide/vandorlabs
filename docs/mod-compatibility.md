# Mod compatibility

[Open the Forge 1.12.2 and NeoForge 1.21.1 compatibility chart](https://htmlpreview.github.io/?https://github.com/rheide/vandorlabs/blob/master/docs/mod-compatibility.html). Choose a platform to find its supported block families, vehicles, Turntables, doors, copying, Synthesis Tower chips and resource transfer. The same page lists tool and map integrations. You can also open [the HTML file](mod-compatibility.html) in a browser offline.

**Chest cargo.** Any registered mod item that the onboard chest accepts can travel as cargo, including blocks from mods without a vehicle adapter. The chest carries the item stack and its saved data. The chest itself must support vehicle movement, and the craft must fit the normal snapshot size limit. The same rule applies to all mods.

**Installed blocks.** A door placed in the hull needs a compatible rotation and restoration path. Keep both halves and any required linked parts together. A machine may travel idle and resume when parked. Fixed-coordinate links, remote inventories and incomplete multiblocks can prevent capture.

Carried Thermal Dynamics Fluiducts show their connected arms and installed attachment shapes in Forge vehicle mode, including on vehicles saved before this visual fix. The duct's saved blocked faces stay closed.

On Forge 1.12.2, a Maxwell Drive can refuel during Flight from a carried Mekanism Fluid Tank or Hexagonal Fuel Tank. Connect Thermal Fluiducts to a fuel inlet on the formed drive, then fit a Fluid Servo on the duct face touching the tank. The same connection can feed an APU’s Fluid Port In. Keep the route on one vehicle section, leave the Servo’s filter slots empty, and choose a redstone mode that enables extraction. Each enabled Servo can move up to 40 mB per tick while carried. Blocked connections stay closed.

**Turntables.** A floor-mounted Turntable uses the same rotation adapters as vehicle parking for supported building blocks, including Industrial Renewal catwalks, gates and hatches. The scan must include the whole assembly. Captured machinery pauses, and transfer networks that require a complete vehicle cannot be scanned. Wall-mounted Turntables also require a valid sideways orientation when restoring. [Turntable guide](turntables.md)

**NeoForge vehicle fluid routing.** Use the Pipez wrench to set the face by the tank to extract and connect the other face to the receiving inlet. A Hexagonal Fuel Tank can feed an APU with Immersive Engineering ethanol this way. Use one dry, unupgraded Fluid Pipe per route. The route uses Pipez’s configured rate and preserves disconnected faces when parking. [Resource Ports](resource-ports.md)

**Yuushya Townscape on NeoForge.** Vehicles and floor-mounted Turntables can move dry standalone blocks like asphalt, stone tables, curtains, old televisions, hollow iron stairs, and native hinged window doors. Turns preserve facing and decorative variants, including the selected picture on the old television. Include both halves of a door and its sturdy floor. Connected roof pieces, cables, and usable seats stay in the world. The Synthesis Tower learns eligible pristine single-block items. [Yuushya Townscape 2.3.0](https://modrinth.com/mod/yuushya-townscape/version/L2HpYsbq) · [Architectury API](https://modrinth.com/mod/architectury-api/version/xGfBrBzj)

The [moving machines guide](moving-optional-machines.md) lists supported machines and their constraints.

## Tools, maps and rendering

The chart lists integration details for each platform. See the guides for [world copying](copy-compatibility.md), [shader materials](shader-materials.md), and [tooltips](../engineering/appearance-compatibility.md#looking-at-tooltips).

On Forge 1.12.2, JourneyMap viewing coordinates in Overworld orbit use the saved surface scale and geographic flight altitude.

JourneyMap on NeoForge shows the aircraft’s geographic position and altitude while the pilot is in high cruise. The minimap and fullscreen follow use those coordinates, and new waypoints use the pilot’s position within that geographic frame. [JourneyMap 6.0.10 for NeoForge](https://modrinth.com/mod/journeymap/version/8eitHTkG)

## Not supported

- Textures from other mods cannot be selected for Programmable Blocks, Doors or other
  programmable surfaces; use the built-in catalog or [filesystem textures](filesystem-textures.md).

Thermal Foundation building materials, stock Thermal ducts and empty Thermal Expansion blocks, Mekanism building materials and pristine Reactor Glass, and Galacticraft Core and Planets construction items can be learned on Forge 1.12.2. The chart lists the eligible families and variants.

The Synthesis Tower learns selected vanilla, Vandor and optional-mod building items, including the pristine, single-cell decorative items identified in the chart. The scanner rejects foreign block-entity data and capability payloads.

<!-- Keep the shared chart current in the same change as any optional-mod adapter, copy, transfer or rendering integration. Edit the Forge rows in mod-compatibility.html and the NeoForge rows in tools/generate_mod_compatibility.py. -->
