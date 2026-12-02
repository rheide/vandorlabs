# Pilot Seat, Taxi and Hover modes

A complete vehicle parked as blocks may ride on another complete vehicle. Inspect the lower vehicle's controller to capture both hulls. The lowest landing supports define the outer boundary and support count; higher gear connects through to the parked child's hull. The child's blocks, inventories and controller settings stay intact, while the requested lower Pilot Seat and Vehicle Controller remain in control. A child needs its own complete support set, Pilot Seat and Vehicle Controller. Additional controllers in the same hull still prevent assembly. Terrain beneath the lowest feet stays outside the capture. While carried, the raised child’s wheels, Tracks, landing gear and automatic propulsion stay inactive. Attached Vehicle Coupler sections at the active support level still contribute their running gear and propulsion, including while a requested detach cannot yet park safely.

Vehicle Status displays **Vehicle Controller missing** and omits mode controls when no dedicated Vehicle Controller is connected. A cockpit does not replace this block.

A craft needs one Vehicle Controller, at least one Pilot Seat, and at least three landing gear or wheel supports among its connected blocks. Taxi works without a thruster at 0.30 blocks per tick (6 blocks per second), with no Sprint boost. An active Rocket Thruster, Ion Drive, Plasma Vent or Impulse Engine raises Taxi speed toward 0.40 blocks per tick (8 blocks per second). On Forge, each thruster block moves 200 units of gross weight at full speed; a heavier craft with a Maxwell Drive or Hover lift gets a proportionally smaller boost. Hover requires one of those propulsion blocks and at least three Antigravity Plates, Repulsor Arrays or Vertical Hover Thrusters. On Forge, each plate or vertical thruster supports 36 gross weight units, and each array supports 72. Cargo and fluids count toward the limit. Check lift capacity in the Vehicle Controller’s Flight tab. Taxi Mode is enabled by default: sitting assembles the craft, and leaving the last occupied seat attempts to restore it as blocks when that controlling pilot's seat has Taxi Mode enabled. Disable Taxi Mode on a Pilot Seat to board it without automatic assembly and use the Vehicle Controller for manual assembly and parking.

On Forge 1.12.2, a side-mounted swing arm can fold a wheel down onto the runway. Once the arm settles with the tire upright, the Controller counts it alongside other wheels on the same contact plane. Ordinary Park restores the folded pose.

Canopy and Canopy Glass share the space above the seat's lower block with its backrest. Either placement order works: holding a canopy item passes clicks on the seat through to placement, including when sneaking. Empty-hand boarding and configuration tools retain their usual actions.

The Configurizer and sneak-right-click open a compact height and Taxi dialog for the selected Pilot Seat. Every seat keeps its own height, including while captured. Height changes apply immediately; there is no Save step. Hovering, an unsupported parking heading or an obstructed parking area does not prevent height editing. The selected seat also owns its automatic Taxi Mode toggle. Trigger channels and explicit Park/Taxi/Hover mode-channel lists belong to the Vehicle Controller.

Place a **Vehicle Controller** in the connected craft to select, assemble and park it. Right-click the controller, or use the Configurizer on it, to inspect the selection and confirm conversion. This panel contains the block/support/seat counts, highlighted selection, assembly status, toggle channels and trigger polarity. Three inline rows each contain an optional mode channel list and a **Park**, **Taxi** or **Hover** button. The current mode button is disabled. Selecting Taxi assembles placed blocks; Hover assembles a craft with the required lift and thruster blocks; Park restores a stopped craft as blocks. Hover can park directly when the gear is fully extended and the craft is within three blocks of solid ground. Valid channel edits apply automatically; invalid drafts are ignored and Close flushes remaining valid edits. These controls are absent from Pilot Seat settings. New assembly requires one Vehicle Controller and at least one Pilot Seat; multiple Pilot Seats may be occupied at the same time, and the first seated pilot controls the craft until they get up, then control passes to the next seated pilot. Other occupants keep their assigned seats through assembly and parking. A controller is crafted from four iron ingots, four redstone dust and one Programmable Matter Ingot. Previously captured vehicles without a controller retain a Configurizer parking path so their blocks can be restored before adding one.

The trigger can be **Disabled**, **Redstone ON** or **Redstone OFF**. ON reacts when any configured channel becomes powered; OFF reacts when all configured channels become unpowered. Each new activation toggles between placed blocks and an assembled vehicle. A held signal does not repeatedly convert a craft. Saving settings and loading a world establish the current signal as the baseline, so they do not trigger a conversion. Channel 0 disables channel activation even when OFF is selected.

Seat height offers **Base**, **+2 px**, **+4 px** and **+6 px**. Left-click selects the next height; right-click selects the previous height with wraparound. The same direction applies to trigger and other cycling option buttons. Base is the default and uses a shorter pedestal. The cushion, armrests, backrest, collision bounds and seated player all follow the selected height. Independent seat heights and controller trigger settings survive assembly, parking and world saves. When an older craft first gains an unconfigured Vehicle Controller, its primary Pilot Seat's previous trigger and mode channels migrate once to the controller. Explicit controller settings are preserved on later loads; each seat keeps its own height.

A Pilot Seat fits one block directly below Canopy Glass or an upright Canopy, including joined widths up to nine. Place either block first. The open-bottom canopy shares the backrest space without replacing the glass, and both blocks remain part of the vehicle. Removing the canopy preserves the seat and restores its ordinary backrest reservation. Each armrest hides independently when a full solid block is directly beside the seat, including in the captured vehicle view.

Canopy and optionally openable Front Canopy Glass / Large Front Canopy Glass remain operable aboard the craft. Click their actual surface with an empty hand to open, close or reverse the motion. Their selected sliding/hinged motion, front profile, mount, large-window hinge and material settings survive assembly and parking.

While seated, your own Pilot Seat does not intercept selection of captured canopy or cabin surfaces. Walls and other blocks still block clicks normally. The same empty-hand operation works for rear hinges and forward or backward sliding canopies above a parked seat.

Programmable Screens in Redstone mode remain clickable aboard a vehicle, including row buttons and level sliders on supported screen and console faces. Their channels share the loaded worldâ€™s channel network: onboard controls can operate placed receivers, and placed controls can operate captured doors, trapdoors, redstone-enabled Canopies, lights and landing gear in the same dimension. Trigger polarity and numeric light levels remain configured per block. Channel 0 remains disabled. Ordinary machine simulation and inventory access remain paused while driving.

Landing gear can retract or extend through its configured channel while driving. Before parking, the conversion prepares fully extended gear and its complete owned footprint, raising the chassis when needed to retain its support height. If the extended gear or raised hull needs occupied space, parking preserves the vehicle and retries after the space is clear. Gear settings and channel lists survive conversion.

Parking accepts headings within **12 degrees** of a multiple of 90 degrees. Successful parking aligns the restored blocks to that cardinal heading and checks the complete placement area before writing any blocks. At an unsupported angle, leaving Taxi Mode still dismounts the player and shows a warning that the craft was not converted back. The vehicle and its contents remain intact. Reboard to adjust its heading, or use the Configurizer when aligned. Obstructed parking also preserves the craft and retries automatically after the obstruction is removed.

In Creative on Forge 1.12.2, use the Configurizer on the captured Vehicle Controller and choose **Safe Park** to recover a stranded craft. Safe Park aligns the vehicle to the nearest cardinal heading and looks for flat ground within 16 horizontal blocks. If that search takes too long or finds no fit, it also checks the current height and up to 16 blocks directly above. The restored vehicle can be suspended over uneven terrain. Decorative parts with no collision volume are restored along with the solid hull. Both searches require loaded chunks, placement permission and clear space for the whole craft.

Using **Park as blocks** while standing beside or inside an unoccupied craft keeps your position and does not seat you. A player already driving remains in the restored Pilot Seat.

Vehicle transfers settle Vandor redstone channels after the complete structure is removed or restored. Removed tiles receive no further channel commands, and transferred channel sources retain their state. This prevents moving mechanisms and linked controls from responding to a partially converted craft.

External blocks with tile entities require an explicit data and rotation adapter. The channel transaction does not intercept another mod's private unload hooks or network callbacks. Unsupported machines are rejected before assembly; ordinary tile-free building blocks must pass the state and rotation checks.

Craft detection respects empty slab faces: a slab occupying the top half of its cell does not connect through its empty lower half to a hangar floor. Bottom slabs still contact the floor normally. Settled ramps and escalators can assemble while extended: the vehicle carries the actual extended segments, collision surfaces, source materials and recovery data. Escalators freeze at their captured tread position while driving. Detection includes only sections owned by a captured controller and never follows those sections into neighboring terrain. Vacated source positions remain recovery data rather than solid craft blocks. Parking keeps the extended pose and resumes normal redstone and nearby-player behavior. Cancelled transfers restore the original geometry and recovery data exactly.


Double-tap **Space** while seated in Taxi to enter Hover. Both presses must occur within seven ticks in the same driving context. Opening a dialog, leaving or changing vehicles, or changing worlds clears the pending tap; a single press or held key does not switch modes. **W/S** controls forward/reverse movement. **A/D** steers in Taxi and rotates the craft in Hover, including while stationary. In Hover, hold **Space** to ascend or **Crouch** to descend; release both to brake into an altitude hold. Vertical acceleration and braking depend on gross craft weight relative to its active lift capacity. A lightly loaded craft responds quickly. A fully loaded craft takes about 14 ticks to reach full climb or descent speed and needs about 2.7 blocks to stop after release. Hover cruises horizontally at up to 16 blocks per second. Hold **Sprint** for a 25% boost, to up to 20 blocks per second. On Forge, full speed needs one thruster block per 200 units of gross weight; with fewer, Hover slows to as little as 35% of full speed. Double-tap Space again to select Taxi only when the craft is within three blocks of solid ground and all telescopic landing gear is fully extended. To park directly from Hover, fully extend the gear, descend within three blocks of solid ground, stop and select Park on the controller. Articulated sections must finish leveling and meet the ordinary heading, alignment and clear-destination checks. Hold **Sprint+Crouch** to leave a hovering craft without parking it. A manually controlled craft stops and holds its current position, heading and height when the pilot exits. An enabled autopilot continues its route after the pilot leaves.

Taxi steering depends on the physical running gear and its front-to-back spacing. Large Wheels and Large Landing Gear Wheels use the reference turning radius; Medium Wheels use 65%, Small Wheels and regular Landing Gear Wheels 45%, and Tracks 8%. Legacy integrated landing-gear sizes retain the same Small/Medium/Large factors; Extra Large sizes use the Large factor. Mixed running gear averages those radius factors across the individual wheels and Track blocks, so connected groups do not count as just one support. Raised child vehicles carried as cargo do not contribute. The longitudinal wheelbase multiplies that average: four blocks is the reference, longer layouts turn wider and shorter layouts turn tighter, with a one-block minimum for side-by-side contacts. Angular motion remains collision checked and is capped at eight degrees per tick. A grounded craft supported entirely by Tracks can pivot while stationary; mixed wheel/Track craft must roll to steer. Reverse travel reverses the steering response, and Hover turning is unchanged. Taxi autopilot applies the same running-gear and wheelbase factors to its collision-checked heading limit while preserving its route planning.

On Forge, Taxi also reads the layout of the wheels and gear touching the ground. Contacts at the same distance along the craft form an axle. The axle at one end steers and the others stay fixed. The craft turns about the middle of the fixed axles, the way a car turns about its rear axle.

- **One nose wheel, two or more main wheels behind** (tricycle): the nose wheel steers and the craft turns about the main wheels.
- **Two or more main wheels in front, fewer behind** (taildragger): the tail wheel steers, turning the other way, and the craft turns about the main wheels.
- **Equal axles** (two in front and two behind, or more axles): the front axle steers and the craft turns about the middle of the axles behind it.
- **A single axle, or any Tracks**: every wheel steers and the craft turns about its centre, as before.

On long-wheelbase craft, the steering wheels turn farther at a crawl, reaching 82 degrees on the longest layouts with one front wheel or 72 degrees with two or more. That lock is available up to 2 blocks per second in forward or reverse, then eases back to 18 degrees by 5.6 blocks per second. Fixed axles stay straight.

Lift blocks light up while Hover is enabled. Propulsion blocks light only when their exhaust points against the craft's actual travel direction, including reverse and vertical movement. Hover Sprint continuously emits sparse engine exhaust, including while stationary. Lift blocks, including Antigravity Plates, Repulsor Arrays and Vertical Hover Thrusters, continuously emit their own sparse effects whenever Hover is enabled, even while stationary or unoccupied. Both groups use the block family's particle preset and separate capped emission budgets. Landing gear follows its configured redstone channels and animates with matching collision geometry in both modes. Retraction is allowed only in Hover; extension stops at obstacles. Gear does not retract automatically with altitude. Captured Vandor buttons, levers and sliders remain usable through their channels in Taxi and Hover.

The Vehicle Controller dialog assigns separate optional channel lists to **Park**, **Taxi** and **Hover** directly beside their mode buttons. Channel 0 leaves a mode unassigned. A rising signal selects that mode directly; held signals do not repeatedly convert the craft. Existing toggle-channel configuration remains available separately. Capability, ground-clearance and placement checks still apply to mode requests.

See [Autopilot and waypoints](vehicle-autopilot.md) for route markers, timed stops and the Vehicle Status screen. Autopilot owns movement while enabled and continues after the pilot exits.

Vehicle conversion prepares collision geometry and writes recovery records on bounded background workers. The server rechecks the craft before committing, then spreads lighting, neighbor updates and affected-chunk checkpoints across ticks. It does not force a world-wide save for each boarding or parking operation. A craft stays stationary until its checkpoint completes; slow storage delays that transfer without making the server wait for disk I/O. Animation retains its last exact collision pose while preparation is pending.

After an interrupted park, recovery can recognize a complete parked craft even if its drive has burned fuel or its controls have changed state. It keeps those current readings. If a hull block or its stored contents conflict with the transfer record, the server protects the affected craft and area and logs the location. Other vehicles with clear transfer areas can still change modes. Recovery checks the protected area again when the world next loads.

## Skis and landing struts

Ski Landing Gear, Landing Struts, and Angled Landing Struts share the wheeled gear's extension slider, redstone channels, and On/Off/Disabled trigger modes. Choose Small (one block) or Large (2x2) in the Configurizer dialog. The angled strut points toward its placement direction.

Matching skis join end-to-end when their size, facing axis, and extension agree. Vertical ski columns share the lowest runner's extension controls; upper runners remain part of the fixed column. Detection follows connected ski sections without following the terrain beneath them.

Ski-only vehicles can Taxi on ice, packed ice and frosted ice while every runner remains above ice. They need no lift hardware for Taxi, and stop before leaving the ice. Plates, struts and mixed ski/wheel supports retain their Hover-only restriction. Fit sufficient lift capacity, at least three lift blocks, and a vehicle thruster for Hover; extend the gear, stop within three blocks of solid ground, and select Park on the Vehicle Controller to return directly to blocks. For new construction, use [modular landing gear](modular-landing-gear.md); the integrated skis and struts described above are retained for existing saves.


### Passenger chairs

A captured vehicle can carry multiple players in separate Pilot Seats, seated cockpits, Advanced Pilot Chairs, and Programmable Chairs. Every Programmable Chair style and height retains its own seating position while the craft translates or rotates. The first occupied pilot-capable seat supplies driving controls; boarding a Programmable Chair as a passenger does not take control. Luxury Seat and Military Seat do not add vehicle passenger places.

Occupied Programmable Chairs transfer their riders during assembly, and parking restores those riders to their saved chair positions. Each seat can hold one player. Seat assignments are synchronized to the driver and other clients.

## Vehicle names, previews and chips

The Vehicle Controller's **Vehicle** tab includes a name field. Valid changes save automatically. Inspecting a complete craft stores a small, untextured shape preview in the controller. The controller dialog and Vehicle Status screens animate that preview, including after the craft has parked as blocks. Status screens show the vehicle name and an animated **Converting...** indicator while scanning or transferring. Discovery and validation run in bounded server work slices; final ownership publication remains atomic.

Attach a Data Chip Mount directly onto any face of the Vehicle Controller. Insert a blank Vehicle Chip prepared in the Card / Chip Programmer. The Vehicle tab gains **Write Vehicle Chip**, which scans and records the complete design, including block states, tile data and inventories, under the vehicle name. The silhouette is only a preview; reconstruction uses the exact saved blocks.

## Vehicle security

Attach an Access Card Mount directly onto the Vehicle Controller. Configure the accepted company using the mount’s standard **Security** selector, then enable **Security** on the Vehicle Controller. Vehicle-mounted readers always use **Stay Inserted** behavior. The selected card must remain inserted in that mount to allow conversion to Taxi or Hover. Removing it prevents subsequent conversions. Parking remains available, and removing the card does not forcibly stop a moving craft.

Vehicle security uses a retained card. It does not accept a pulse, a remembered toggle, a returned card or a reader merely connected through Redstone Channels. The accepted unbranded card means that specific card variant, rather than any company. Security settings and the selected card survive saving, parking and recapture.

## Estimated vehicle weight

A completed scan stores a weight estimate in the Vehicle Controller, alongside its name and last-scanned shape. The Vehicle tab shows the **last scanned** value, which survives parking, saving and Vehicle Chip recording. For aircraft, the **Flight** tab compares effective weight with two takeoff limits. The current limit uses fuel and throttle. The theoretical maximum assumes every installed Maxwell Drive runs at full power. Antigravity Plates and Repulsor Arrays reduce effective weight. [Flying a Maxwell-equipped vehicle](versions/version-3.0.md#taking-off).

For example, **Weight: 230 actual - 30 hover plates = 200** means that lift reduces a 230-unit craft to 200 effective units. The middle number measures weight saved.

The unit is a game weight unit, with one full stone block as the reference. Material names and block variants are used first, followed by Minecraft's material classification. Selected artwork and custom display names do not change weight.

| Example material | Full-block weight units |
| --- | ---: |
| Wood | 0.25 |
| Dirt or sand | 0.6 |
| Stone or glass | 1 |
| Iron or steel | 3 |
| Copper or bronze | 3.5 |
| Lead | 4.5 |
| Gold | 7.5 |

Slabs use half a block's material, stairs three quarters, and thin panels, panes, doors, rails and other small parts use smaller fractions. Ore blocks use a stone-dominated estimate. These are balancing heuristics, rather than engineering densities.

The complete [vanilla block weight reference](vanilla-vehicle-weights.md) lists the current estimates and weight-changing variants.

Inventories add each retained stack's quantity and estimated item weight, including nested supported containers and filled buckets. Nine ordinary metal ingots weigh the same as their storage block. Tank contents use their stored amount and Forge fluid density: 1,000 mB of ordinary water adds 0.4 units. Joined Hex Tanks use per-cell fluid ownership, and supported Mekanism Dynamic Tank caches are counted once per shared ID. A Vehicle Chip's design bytes do not count as physical vehicle cargo.

The calculation runs in resumable scan work and only reads inventory/fluid APIs. It never extracts items or drains tanks. Nesting and work limits prevent unusual containers from blocking preparation indefinitely; an incomplete estimate is marked **partial**. The saved estimator version allows later balancing changes without treating an older estimate as current rules.
