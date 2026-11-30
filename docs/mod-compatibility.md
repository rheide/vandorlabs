# Mod compatibility

[Open the full-width Forge 1.12.2 compatibility chart](https://htmlpreview.github.io/?https://github.com/rheide/vandorlabs/blob/master/docs/mod-compatibility.html). The chart shows vehicle blocks, Turntables, copy handling, Synthesis Tower chips, transfer and onboard operation. Each row names the covered block families. Separate columns identify supported doors and hatches and full-cube-only chip rules. You can also open [the HTML file](mod-compatibility.html) in a browser offline.

**Chest cargo.** Any registered mod item that the onboard chest accepts can travel as cargo, including blocks from mods without a vehicle adapter. The chest carries the item stack and its saved data. The chest itself must support vehicle movement, and the craft must fit the normal snapshot size limit. The same rule applies to all mods.

**Installed blocks.** A door placed in the hull needs a compatible rotation and restoration path. Keep both halves and any required linked parts together. A machine may travel idle and resume when parked. Fixed-coordinate links, remote inventories and incomplete multiblocks can prevent capture.

Carried Thermal Dynamics Fluiducts show their connected arms and installed attachment shapes in Forge vehicle mode, including on vehicles saved before this visual fix. The duct's saved blocked faces stay closed.

In Forge vehicle mode one Thermal Fluiduct can feed an APU's Fluid Port In from an adjacent Hexagonal Fuel Tank through an enabled Fluid Servo. The Servo's filter inventory must be empty, and its redstone mode and filter still apply.

**Turntables.** A floor-mounted Turntable uses the same rotation adapters as vehicle parking for supported building blocks, including Industrial Renewal catwalks, gates and hatches. The scan must include the whole assembly. Captured machinery pauses, and transfer networks that require a complete vehicle cannot be scanned. Wall-mounted Turntables also require a valid sideways orientation when restoring. [Turntable guide](turntables.md)

### More NeoForge building materials

| Mod for 1.21.1 | Vehicle, floor Turntable and Synthesis Tower |
| --- | --- |
| Immersive Engineering | Treated wood, concrete, hempcrete, sheet metal, steel and aluminium scaffolding, fences, and single-block steel and treated trapdoors. Dry, tile-free variants retain their orientation through a turn. |
| Chisel Reborn | Static decorative blocks made from stone, concrete, planks, wool, metals, glass and other stock materials. The selected finish travels with the block. |
| Industrial Renewal Neoforged | The Tower also learns the stock items for supported single-block structural parts, including catwalk hatches. |

On NeoForge the Tower learns pristine Carpenter’s Blocks Revived block and hatch items. Configured blocks remain in the world.

The [moving machines guide](moving-optional-machines.md) lists supported machines and constraints. See [resource ports](resource-ports.md) for routing on a moving craft. On NeoForge, native vehicles also support unlinked RFTools Dimensional Cells.

## Tools, maps and rendering

| Mod | Integration |
| --- | --- |
| Better Builder's Wands | Wand placement copies the clicked Vandor block's exact settings, including both cells of doors and chairs. [World-copy compatibility](copy-compatibility.md) |
| Dynmap | Vandor blocks render on the web map with their selected artwork |
| JEI | Recipe categories for the Matter Infuser, Synthesis Tower and builder machines; hidden blocks stay out of the browser |
| JourneyMap | Cruise coordinates and waypoints while flying high; waypoint beacons and labels follow the cockpit camera; teleporting releases the rider |
| OptiFine HD U G5, with or without shader packs | Supported and tested with Complementary Unbound 5.6.1. [Shader materials](shader-materials.md) |
| Waila / Hwyla / Wawla | A `Texture:` line names the selected finish; doors report their movement. [Appearance compatibility](../engineering/appearance-compatibility.md#looking-at-tooltips) |
| WorldEdit 6.1.10 | Rotating a selection rotates Vandor doors, propulsion blocks and other oriented blocks. [World-copy compatibility](copy-compatibility.md) |

## Not supported

- Textures from other mods cannot be selected for Programmable Blocks, Doors or other
  programmable surfaces; use the built-in catalog or [filesystem textures](filesystem-textures.md).

Thermal Foundation building materials, stock Thermal ducts and empty Thermal Expansion blocks, Mekanism building materials and pristine Reactor Glass, and Galacticraft Core and Planets construction items can be learned on Forge 1.12.2. The chart lists the eligible families and variants.

On NeoForge 1.21.1, the Synthesis Tower learns stock Mekanism osmium, bronze, refined obsidian, charcoal, refined glowstone, steel and tin blocks, Steel Casing, Salt, and regular and deepslate osmium and tin ores. Mekanism Additions supplies plain, slick, glowing, reinforced and road plastics, plus plastic fences, in their registered colours. Mekanism Generators supplies Reactor Glass. Each optional item must be pristine, with its default item components.

The NeoForge Tower also learns SCP Foundation Requisites stairs, slabs, selected coloured floors, wall panels and signs, and SecurityCraft's ordinary Crystal Quartz building blocks and variants. Reinforced SecurityCraft blocks with ownership data are ineligible.

NeoForge vehicles and floor-mounted Turntables carry the supported tile-free Mekanism, SCP Foundation Requisites and Crystal Quartz building blocks. They also carry tile-free structural blocks from Industrial Renewal Neoforged 0.23.0B02, including catwalks, stairs, columns, handrails, braces, and the single-cell Catwalk Gate and Hatch. Rotation preserves configured rail sides and gate or hatch position. Wall-mounted Turntables require a valid sideways state. Linked doors, reinforced security blocks, transfer equipment and Reactor Glass with block-entity data remain outside this support.

The Synthesis Tower learns selected vanilla, Vandor and optional-mod building items, including the pristine, single-cell decorative items identified in the chart. The scanner rejects foreign block-entity data and capability payloads.

<!-- Keep this page current: update it in the same change as any optional-mod adapter, copy, transfer or rendering integration (see agent-notes/feature-regressions.md, Optional mod adapters). -->
