# Module Rack

The Module Rack holds four **Blank Modules**, **Autonavigation Modules**, **Battery Modules**, and flight **Autopilot Modules** in independently selectable horizontal bays. It is available in the Vandor Labs creative tab on Forge 1.12.2 and NeoForge 1.21.1.

![A Module Rack with all four bays populated in Minecraft](images/module-rack/populated.png)

## Use

- Place the rack against any block face. Its open front faces toward your view, using the same placement rule as Programmable Light. A shallow floor click faces you horizontally; looking steeply down or up places an upward- or downward-facing rack.
- Hold a module and right-click the front of the intended bay. The module slides into that bay; the other bays remain unchanged.
- Each row has two tiny vertically stacked indicators in the recessed right-hand panel: bright cyan above for an occupied bay, or amber below for an empty bay. A row's buttons select the same bay as its opening.
- Use an empty hand on an occupied bay or its buttons to retrieve its module. If the inventory cannot accept it, the module remains in the rack.
- Breaking the rack releases its contained modules. Middle-clicking the rack picks the empty block, without duplicating the contents.

Insertion consumes one module in Survival. Creative insertion follows ordinary creative placement and leaves the held stack unchanged. Stored modules retain their item data, including custom names. Blank Modules are decorative inserts. Every occupied bay contributes to the rack's optional proportional Redstone output.

![A Blank Module sliding into the top bay, with the other three bays empty](images/module-rack/inserting.png)

![An extracted module sliding outward while the remaining bays stay populated](images/module-rack/extracting.png)

## Housing and Redstone

Click the casing with an empty hand, or use the Configurizer, to open the same dedicated dialog. Empty-hand clicks on occupied bays still retrieve their modules.

The **Housing** tab selects the casing's outside faces; the rear retains its Power Port artwork. The front panel, recessed bay interiors and module artwork retain their original materials. **Original artwork** restores the graphite casing. The picker supports search, mouse-wheel scrolling and dragging its scrollbar. Changing the finish preserves all inserted modules.

![The Rack's standard Housing picker](images/module-rack/housing.png)

In **Redstone**, turn **Emit Redstone** on to publish the occupied-bay count as a proportional level. Emission starts off. All inserted modules count:

| Occupied bays | Level |
| --- | --- |
| 0 | 0 |
| 1 | 4 |
| 2 | 8 |
| 3 | 11 |
| 4 | 15 |

Use the standard transmit-channel list, range slider and **Local Redstone** switch to choose where this level is available. Local output drives all six sides. Turning emission off clears both local and transmitted output. Right-clicking a toggle selects its previous value.

![The Rack's emission and standard transmission controls](images/module-rack/redstone.png)

Housing and transmission settings survive saving and reloading. Dialog packets contain public settings, never the stored module items or their private item data.

## Flight speed control

Craft an **Autopilot Module** with one Blank Module, one Clock and one Comparator in any arrangement. Insert it in a Module Rack aboard the aircraft. Choose **Vehicle Status → Autopilot** on a full screen, one half of a split display, or a Programmable Glass pane. Both screen sizes have two independent rows in powered Flight.

- **IAS** controls airspeed. **Lock IAS** captures the current airspeed. **−10** and **+10** adjust the target by 10 kb/h. The minimum selectable speed is 68.4 kb/h. Altitude, thrust and the throttle lever can limit achievable speed.
- **HDG** controls compass heading. **Lock HDG** captures the current heading. **−5°** and **+5°** adjust the target through north (0°). The aircraft banks gradually toward the selected heading. Manual bank input disengages heading hold.

Tap **OFF** on either row to engage that hold, or **ON** to disengage it. Engaging a row with no target captures its current reading. You retain pitch control. Touchdown, loss of power or leaving Flight disengages both holds.

## Autonavigation Module

The Autonavigation Module has an amber waypoint route on its front. To add navigation to a Forge 1.12.2 craft:

1. Place a rack at the craft's route-sensor position, normally on its underside. Its facing controls access to the bays; the Pilot Seat determines driving direction.
2. Insert one Autonavigation Module into any free bay. A craft can have at most one Autonavigation Module across its racks. Multiple modules keep their items and settings, but prevent ambiguous vehicle conversion. Blank Modules do not count as navigation controllers.
3. Open the rack dialog and choose **Nav1** through **Nav4**, matching the occupied bay. In **General**, sample a route-marker block from the hotbar. Sampling preserves the exact block variant and does not consume it.
4. In the module's **Redstone** sub-tab, set its receiving channels and activation mode. Each installed module receives its own configured channels and local power. These inputs are separate from the rack's proportional output settings.
5. Build the route, Waypoints and complete vehicle as described in [Autonavigation and waypoints](vehicle-autopilot.md). A short activation pulse starts the existing latched journey; normal Vehicle Controller, owner, terrain and transfer checks still apply.

![Selecting the module's route marker without consuming the sample](images/module-rack/autopilot-general.png)

![The module's independent receiving channels and activation mode](images/module-rack/autopilot-redstone.png)

Edits in a mounted module's tabs are stored immediately on that physical module, including its route marker, activation mode and receiving channels. Extracting it immediately, moving it to another slot or rack, and saving/reloading preserves those choices and private item data. Other Autonavigation Modules keep their own settings. Housing and proportional output settings belong to the rack. Removing and reinserting a module preserves its configuration and private item data. Manual insertion at a new location clears an old departure location and running journey; it does not transfer automation authority from another craft.

On Forge 1.12.2, existing Autopilot blocks convert to a rack containing one Autonavigation Module when their physical chunk finishes loading. The conversion preserves facing, receiving settings, navigation/departure state, existing automation authorization and opaque saved data. It waits for an existing world transfer to finish. Waypoint blocks keep their behavior. Older saved vehicles and pending recovery snapshots retain their original IDs and remain readable; conversion applies when the legacy block is physically installed. The old block/item registry IDs remain available for compatibility, while creative/search/browser lists show the module.

## Shape and artwork

The front is a 16 by 16 model-pixel square. The top, bottom, left and right rims are one pixel thick and reach the front of the casing. The two-pixel control strip inside the right rim stays recessed by one pixel; it has no card or chip mount. Four three-pixel-high module faces are separated by half-pixel rails, with quarter-pixel clearance above and below the group.

The rack and modules use darker graphite-grey housing, restrained amber/cyan details, and raised vertical handles at both ends of each module face. The module body has side runners and rear contacts. The inventory item is a padded three-dimensional model of the same cassette.

On a floor-facing rack the top row points north; on a ceiling-facing rack it points south. Slots, buttons and insertion travel use the same local orientation in all six mounting directions.

## Crafting

One rack requires six Industrial Alloy Ingots and one Redstone Dust. Arrange the ingots in the left and right columns, with the Redstone Dust in the center.

One Blank Module requires three Iron Ingots, two Gold Nuggets and one Redstone Dust. Put the three ingots in one row and Gold Nugget / Redstone Dust / Gold Nugget immediately below.

One Autonavigation Module uses the former Autopilot recipe: Iron / Redstone / Iron, Redstone / Comparator / Redstone, then three Iron Ingots. The recipe produces the module; the rack is crafted separately.

## Battery Module

A Battery Module stores **10,000 RF**, one tenth of a Battery Block. It is a
single physical item: inserting, removing or breaking its Module Rack preserves
its current charge. Its front reuses the Power Port red on/off bar between
the handles, lighting individual pixel columns with charge. The item tooltip shows its exact stored RF.

Connect RF to the Power Port on the rear face. In the Rack dialog, choose **Power Port: In** to charge inserted batteries or **Out** to discharge them. The port follows the rack’s facing, including floor and ceiling placements. Only the rear face transfers RF. Output mode supplies up to 1,000 RF per tick, limited by available charge and the receiver; compatible cables can also extract through that face. The setting and each module’s charge survive saving and reloading.

On a Forge 1.12.2 vehicle, the captured Rack's Battery Modules power every carried Survey Dish and Sentinel Array whose scanning is on, in Taxi, Hover and Flight, including high cruise. No cable to the observer is needed. Each observer needs 20 RF per tick. RF wired to the observer's Power Port is used first, so the modules supply only the remainder. The Power Port In/Out setting does not affect this. When the modules run out, a navigation display reading that observer shows NO POWER. Their charge is saved with the vehicle and remains in the Rack after parking and recapture. Recharge the modules on the parked Rack.

A running [APU](apu.md) on the same craft powers those observers first and recharges the Battery Modules with its spare output.

Craft one with Programmable Matter Ingots in the four corners, Gold Ingots at
the middle of each edge, and Redstone Dust in the center:

```
Matter  Gold      Matter
Gold    Redstone  Gold
Matter  Gold      Matter
```

On Forge 1.12.2 and NeoForge 1.21.1, put the module in a Programmable Matter Infuser's input slot
with redstone catalyst. Sunlight supplies 50 RF per working tick; night, rain
and a covered lens pause charging. A full module moves into the output slot
when it is free. Partial charge survives saving and removal from the infuser.
RF integrations can also charge the item through its energy capability.

The [Synthesis Tower](universal-constructors.md#synthesis-tower-production) accepts
four modules in its fitted rack, for 40,000 RF total. Each bay retains its own
module and charge. Its bay buttons and inventory slots insert or retrieve the
same physical items, with the placed rack's sliding motion. External tower RF
can recharge the installed modules, including while production is paused.

## Rendering

The casing, populated indicators and seated modules are ordinary opaque chunk geometry. Prepared quads are shared across equivalent rack states. Stationary racks have no tile-entity renderer. Input-mode and empty racks do no neighbouring resource work; a charged output-mode rack checks its rear connection each server tick. Inventory contents are serialized for saves and actual interactions, never by the rendering loop.

Insertion and extraction use a temporary client animation. Only racks with an active slide enter that renderer. At the end of the slide, the module transfers to the chunk mesh after the replacement section has uploaded. Removing a seated module slides it outward, and rapid reversals retain the displayed offset. Repeated state packets do not replay a slide; loading an existing populated rack displays its seated modules immediately. The visual clock pauses with the game.

The indicators do not emit world light. Their visual brightness changes with occupancy, avoiding a lighting update whenever a module is inserted or removed.

Dynmap uses the same native model parts and displays the rack's saved slot occupancy and each module's front artwork on all six mounting faces.

## NeoForge 1.21.1

The native Rack uses the same placement, four bays, cassette artwork and Housing/Redstone controls. Native Battery Modules retain the same 10,000 RF item store, recipe, charge segments and energy capability; charge them through a compatible item charger or the rear Rack input. Its module tabs use the same route-marker sampling and independent receiving settings. Both the Configurizer and the empty-hand rim interaction open this dedicated dialog.

Insertion and retrieval both slide the cassette through the open front. These native captures show an Autopilot Module partway through each movement with a custom outer housing and the original front panel; the row indicator follows the authoritative occupied state.

![An Autopilot Module midway through native insertion](images/module-rack/native-inserting.png)

![The same module midway through native retrieval](images/module-rack/native-extracting.png)

NeoForge Autonavigation Modules follow marked Taxi routes and stop at Waypoint Blocks. See [NeoForge Taxi routes](vehicle-autopilot.md#neoforge-taxi-and-hover-routes). Use the Autopilot Module for airspeed and heading hold in Flight. The old-computer migration described above applies to Forge worlds.

![The native Autopilot Module dialog with a non-consuming route-marker sample](images/module-rack/native-autopilot-general.png)

See the [native adapter notes](../engineering/notes/native-module-rack.md) for its terrain publication and saved-ownership boundaries.
