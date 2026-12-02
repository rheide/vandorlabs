# Vandor Labs 3.1

Vandor Labs 3.1 rebalances Flight on Forge 1.12.2 and NeoForge 1.21.1 so that a craft's weight, its drives and its thrusters all matter. A lean, well-matched craft takes off sooner, flies farther and hovers faster than one built by stacking every part.

Plan a build with the [flight calculator](https://htmlpreview.github.io/?https://github.com/rheide/vandorlabs/blob/master/docs/flight-calculator.html), or open `docs/flight-calculator.html` from a checkout to use it offline. It shows every number below for your own craft, including a takeoff and climb profile, range by throttle and how long a trip takes. **Copy link** saves the build in a short link you can share.

Piloted aircraft without Hover now slow into a shallow forward landing when thrust fails. A clear wheel touchdown carries speed into Taxi. On Forge, a cold cruise arrival eases forward within a bounded distance while terrain loads.

## Developer Notes

(as usual the only bit in this document that's not AI slop)

An insane amount of changes in this version! Substantial rendering and vehicle mode performance improvements, as well as a lot of vehicle controls tweaks should make flight mode a lot more enjoyable now, although there's still a lot of hiccups and things that could be done better. But we're getting there. 

New doc pages:

- A full list of compatibility with other mods for both 1.12.2 and 1.21.1: https://htmlpreview.github.io/?https://github.com/rheide/vandorlabs/blob/master/docs/mod-compatibility.html 
- A flight calculator so you can plan your vehicle: https://htmlpreview.github.io/?https://github.com/rheide/vandorlabs/blob/master/docs/flight-calculator.html - again, expect a lot of the details of this to change as I tweak the formulas.

Major features in this release:

- The Maxwell drive looks soooo much cooler now. Two entirely new models you can select form the dialog, as well as actual drive cone glow and 'speed puffs', if you will excuse my lack of vocabulary.
- Fluid and RF integration in vehicle mode should be a lot better now. You can actually hook up a Mekanism Tank with a Thermal Dynamics Fluiduct and Servo and have it power the Maxwell drive during flight. Connect an APU block to the tank and it'll provide power for things like the Survey Dish while you're flying.
- I'm still tweaking the transition from 'seed view mode' above Y=320 back to regular overworld. It's getting better, but you may still see weird lag as you descend, especially on laggy servers. Working on it.
- Doors: I got totally sidetracked trying to make an iris/shutter door like the one in Event Horizon or Stargate. Spent way much time on this, but now you can select two new door opening modes for Iris Doors, and there's a bunch of new door textures as well. Tokens well spent? Who knows lol.
- Added a bunch more Vehicle Status sub-screens, expanded the autopilot functionality, and you can now stick vehicle status screens on wall glass and diagonal glass. I also improved the HUD displays for Canopy Glass and Front Canopy Glass, might actually be usable now.

Oh, and this release has a Minecraft 1.21.1 version as well, which should finally have feature parity! I considered tagging it as a beta release, but honestly this entire mod is beta and will be beta for a while, so I'm just going to throw it out there.

More to come! The next few releases will probably be a few polish releases while I iron out all the kinks in existing features. Ultimately, for the existing vehicle/flight mode, what I plan to do is create an "overworld orbit" dimension where you can build space stations, with a similar "change altitude to navigate at higher speeds" functionality that we do with the seed view in the overworld. From there, you will be able to navigate to other 'space' dimensions, initially integrating with Galacticraft and Advanced Rocketry's dimensions, because I don't want to reinvent those. The Maxwell Drive will allow you to get there, but it'll be slow and there'll be limitations. The next step after that will be a new drive that will let you fly at interstellar speeds. And perhaps a different way to transport your ship across space without the perils and performance penalties of Vehicle Mode. But that's definitely something for next year. More to come.


## Forge performance

Large Taxi craft assemble with less server work. The client reuses terrain collision across ticks and keeps movement predictions the server confirms. Onboard Programmable Lights and resting Space Doors reuse their render geometry. Radar, Oculus Drive, navigation computer and Data Chip Programmer animations pause when no matching machine is loaded.

## Glass, doors and vehicle controls

The NeoForge download is about 57 MB smaller with compact screen animations. Existing resource packs can still replace an animated screen using its original PNG path.

- On Forge, **Safe Park** can recover craft with multi-block landing wheels at any heading. Over uneven terrain, it can restore the craft in clear space above the ground. [Pilot Seat and vehicle guide](../pilot-seat-taxi.md)

- On Forge, open single doors on a rigid Taxi hull remain passable at diagonal headings. Carried Programmable Storage retains its configured face textures without flickering.

- On Forge, the Arm and Segmented Door keep their selected positions when the client refreshes a moving Taxi after an onboard screen-row click.

- Iris (Inset) takes about 50% longer to open. Iris (Full) takes four times its previous opening time. Each shutter takes the same time to close as it does to open. Regular and Large Programmable Doors have a **Corners** control on the **Frame** tab. With ordinary door motion, choose **Diagonal** for solid chamfered corners.

- Choose Navigation on Programmable Glass or Programmable Diagonal Glass to view and control a surveyed map through the pane.

On Forge, an Arm-mounted Survey Dish resumes scanning when its onboard power returns, even after the vehicle reloads. The Long Canopy HUD now uses outlined markings at pilot eye level.

Full Iris doors use larger copies of the Inset blades to cover the corners, including on rectangular openings.

Tap the Flight steering keys for small corrections on either loader. Release the roll key to hold your bank. On Forge, an onboard redstone switch can also operate a Segmented Door in Flight through its channel or an adjacent powered block.

On NeoForge, keep your seat through assembly or parking and stand up to walk in Flight with **Sprint + Sneak**. A carried Coupler can respond to an onboard signal and release an independently controlled section while Taxiing. [Passengers](../vehicles-1.21.md#carry-passengers) · [Couplers](../couplers.md#neoforge-1211)

NeoForge vehicles and floor Turntables also carry Immersive Engineering structural parts and Chisel Reborn finishes. See the [compatibility guide](../mod-compatibility.md#more-neoforge-building-materials) for the supported shapes and Synthesis Tower rules.

Right-click a Barrel or edit a Sign while its Turntable rotates. Pilots can stay in a stopped Taxi as the disc turns it to a new heading. [Turntable guide](../turntables.md#minecraft-1211)

## Vehicle resources and optional blocks

Open **Displays** to set playback and speed. On a Display Arm, open **Arm** for right, height and forward offsets in the left column and yaw, tilt and roll in the right.

On a full-height NeoForge screen, each half can display its own instrument or up to four programmable Redstone rows. Configure the rows on the placed screen and operate them from the craft.

Choose **Fuel and Battery** in the Vehicle Status folder on a full or half display to see the combined Maxwell fuel and rack battery readings. [Display guide](../redstone-screen-controls.md#vehicle-fuel-and-battery)

On both versions, select a cockpit monitor or touch panel and open **Controls** for control textures and **Vehicle Status**. The **Rows** tab edits redstone controls. Choose a different instrument for each half of a split monitor. [Cockpit guide](../cockpits.md)

Yuushya Townscape on 1.21.1 supports dry building pieces such as asphalt, stone tables and curtains on vehicles and Turntables. Both halves of a hinged window door travel together with their floor. [Supported block families](../mod-compatibility.md)

The [mod compatibility chart](../mod-compatibility.md) lists which decorative blocks can be installed on a vehicle, rotated on a Turntable and digitized in the Tower. Industrial Renewal catwalks retain their configured rail openings, and their gates and hatches retain their position when the structure rotates.

The Turntable Controller is available by default in 1.21.1. Build a pad from Programmable Surfaces, set the scan height and turn captured blocks in quarter turns. Closed barrels rotate with their contents. Riders and loose items can cross chunk boundaries on a turning pad when the destination is ticking. [Native Turntable guide](../turntables.md#minecraft-1211)

NeoForge vehicles and floor-mounted Turntables rotate selected decorative blocks from Industrial Renewal Neoforged, Mekanism, SCP Foundation Requisites and SecurityCraft. [Supported families](../mod-compatibility.md)

NeoForge vehicles can carry joined Arm columns and attached loads. A retracted Extender keeps any hidden strut with the moving assembly. Parking at a clear grid endpoint restores cargo blocks with their contents. Each mounted column routes resources through its own socket at a settled endpoint. Include the mounting blocks and let the Arms settle before assembly or parking.

Set a NeoForge Coupler to **Joint: Articulated** to let the trailer pivot as you drive. Seats, cargo and instruments follow their own section, and the joint keeps its angle when the world reloads. [Coupler guide](../couplers.md#neoforge-1211)

## Synthesis Tower

The Production tab shows the RF cost of the selected design on Forge and NeoForge. Each Core currently costs 16,000 RF, including a Core learned from a chip. A scan costs 8,000 RF. NeoForge supports stock items from Mekanism, Mekanism Additions, Mekanism Generators, SCP Foundation Requisites and SecurityCraft. [Tower operation](../universal-constructors.md#digitize-a-block)

## Enclosed Gantry

Build Rocket Thrusters, Ion Drives, Plasma Vents, Impulse Engines, Antigravity Plates, Repulsor Arrays and Vertical Hover Thrusters in the Enclosed Gantry on Forge and NeoForge. Each costs one Programmable Block and 8,000 RF. [Gantry operation](../builders-1.21.md#enclosed-gantry-operation)

## Stationary rendering

Stationary Programmable Walls, Diagonal Glass and resting Programmable Doors can render with the surrounding terrain. Doors switch back to their tile renderer to animate. Glass with a Vehicle Status panel keeps its interactive display.

On NeoForge, resting ordinary Doors and independent upright and horizontal Large Doors can render in their terrain section. Doors crossing a section boundary retain their block-entity renderer.

## Display Arm

On Forge and NeoForge, the [Programmable Display Arm](../display-arm.md) combines full/half-height screens and an optional input deck in one block. Mount its plate on any block face, then set the screen's position and angles independently in the Arm tab.

## Maxwell Drive thrust

Each Maxwell thrust unit now lifts **1,024 effective weight units** at takeoff, twice the 3.0 figure, on Forge and NeoForge. A single 3 × 3 × 4 drive takes a 1,000-unit craft off the ground, and every drive supports twice the weight at each altitude. The [Maxwell Drive guide](../multiblocks/maxwell-drive/README.md#how-many-drives-do-i-need) lists the new limits. Drive weight, tank size and burn per thrust unit are unchanged, so a craft that already flew now runs further below its takeoff limit: it needs a shorter runway, burns less fuel and climbs higher.

## Runways

A craft lifts off at **0.6 blocks per tick (43.2 kb/h)**. The run it needs depends on how close its effective weight is to the takeoff limit on the Vehicle Controller's Flight tab:

| Effective weight ÷ takeoff limit | Runway |
| --- | ---: |
| Light | 30 blocks |
| 25% | 41 blocks |
| 50% | 73 blocks |
| 75% | 126 blocks |
| At the limit | 200 blocks |

Hold **W** along the runway and press **S** once the craft reaches takeoff speed. Selecting Flight from Hover still needs no runway.

## Speed below the cruise band

Below Y=256, powered Flight targets **72 kb/h** at the takeoff limit and rises to **144 kb/h** once the drives give twice the thrust the craft needs. Above Y=256, airspeed still builds with altitude toward 1,080 kb/h at Y=10,000.


On a landing approach the aircraft slows itself. Within 30 blocks of the ground, averaged over the last few ticks, the speed target eases down to a touchdown target based on fore-aft hull length. Hulls up to 8 blocks long target 14 blocks/s (50.4 kb/h). This rises linearly to 19 blocks/s (68.4 kb/h) at 56 blocks. A lower propulsion or speed-hold limit takes precedence on a powered approach. A fuel-out flare can carry the same speed into wheel contact. Pulling up into a climb, or flying higher than 30 blocks above the ground, returns to the normal speed.
## APU

On Forge and NeoForge, the **APU** burns Maxwell Drive fuel into RF. On a vehicle it powers Survey Dishes and Sentinel Arrays without cables and recharges Battery Modules; placed, it delivers RF from its bottom. The front fan animates while it runs. Its dialog shows the fuel inlet, fuel and RF, sets when it runs, and transmits its RF and fuel levels on channels. Eleven APU panel textures are also available in the Tech and Hull categories. See [APU](../apu.md).

![APU](../images/gallery/version-3.1/apu.png)

## Iris doors

On both loaders, regular and Large Iris doors have four to eight solid pivoting blades. Inset has four straight diagonal corners. Other framed doors can use them too through the Frame tab. Full opens the corners. The solid leaves rotate just past center to close and park at the edge once they clear the opening. Under **Doors → Iris**, choose Windowed, Hazard Shutter, Pressure Seal, Sensor Interlock or Observation Window. Each of the four MCTrek finishes has separate artwork for four through eight blades. See [Programmable Doors](../space-doors.md).

![Iris doors](../images/gallery/version-3.1/door-iris.png)

## Taxi steering for long craft

On Forge and NeoForge, Taxi now recognizes common running-gear layouts: a tricycle nose wheel, a taildragger tail wheel, and two or more equal axles. The end axle steers and the craft turns about its fixed axles instead of its centre, so long aircraft and trucks no longer swing both ends. On long-wheelbase craft, up to 63 degrees of lock with one front wheel or 59 degrees with two or more is available at a standstill, easing back to 18 degrees by 2.4 blocks per second in forward and reverse. Only the steering wheels turn visibly. See [Taxi steering](../pilot-seat-taxi.md).

## Vehicle Status on glass

On Forge and NeoForge, Programmable Glass and straight, full-height Programmable Diagonal Glass can show Status, the flight instruments or Fuel and Battery from the **Vehicle Status** folder. Mild, Normal and Strong tint show the readout directly on the glass at increasing opacity. Opaque keeps the panel background. Forge 1.12.2 also supports **Wide / Half Height** straight Diagonal Glass. Both sides of the pane can show the selected instrument while parked or driving. Right-click the Status buttons on either side. Forge also supports the interactive Autopilot panel. See [Cockpits](../cockpits.md).

![Vehicle Status on flat and diagonal glass at Mild, Normal, Strong and Opaque tint](../images/gallery/version-3.1/glass-vehicle-status.png)

On NeoForge, stationary Diagonal Glass with static atlas artwork renders with the terrain when the entire pane and frame fit inside their render section.

The Long Canopy HUD keeps a horizon and aiming mark with three readings: speed on the left, altitude on the right and heading below. The small projection is half the width and height of the large one. On supported NeoForge canopies, open the Main and Side tabs to choose a finish or flight instrument for each glazing area. For example, put a HUD ahead of the pilot and a Compass on the side. A carried canopy reads its vehicle’s flight instruments. Joined canopies keep their settled pose through assembly and parking. See [Canopies](../canopies.md).

## NeoForge vehicle passengers

Right-click a free carried Programmable Chair with an empty hand to join a craft. The first authorized rider in a Pilot Seat, Advanced Pilot Chair or Cockpit takes the controls. Every seated rider sees the High Flight seed terrain, keeps the assigned seat during reentry, and can resume the seat after reconnecting while the craft is still in High Flight. See [Carry passengers](../vehicles-1.21.md#carry-passengers).

## NeoForge Vehicle Chip writing

Use the parked Vehicle Controller’s **Design** tab to name a scanned craft and write it to a Vehicle Chip in the attached Data Chip Mount. The Copy Controller can construct supported hulls from that chip with a Pilot Seat, Advanced Pilot Chair, or settled Cockpit, including configured Screens and Consoles. See [Write a Vehicle Chip](../vehicles-1.21.md#write-a-vehicle-chip).

## NeoForge Autonavigation

An Autonavigation Module follows a line of ground markers while a carried craft is in Taxi or Hover. Use **Vehicle Status** to start or stop the route. Configure Waypoint Blocks to stop in Taxi, Hover, or Block and depart in Taxi or Hover on a timer or through a matching redstone channel. **Next >** leaves a stop early. The current leg carries through world saves. See [Autonavigation and waypoints](../vehicle-autopilot.md#neoforge-taxi-and-hover-routes).

## NeoForge Programmer Catalog previews

Click **Previous** or **Next** on the Programmer’s physical screen to browse a Catalog Chip’s stored blueprints. The screen rotates the selected model and shows the learned block on a digitized chip. [Programmer guide](../card-chip-programmer-neoforge.md#program-or-copy)

## Flight Autopilot

On NeoForge, the **Frame** tab can pair Autopilot with another Vehicle Status instrument. Each half of the screen has its own touch target. [Pair two instruments on one screen](../vehicles-1.21.md#pair-two-instruments-on-one-screen)

On Forge and NeoForge, install an Autopilot Module in the Module Rack and select **Vehicle Status → Autopilot** on a full screen, half screen or glass pane. In powered Flight, **Lock IAS** captures your current airspeed and **−10** and **+10** adjust the target in kb/h. The **HDG** row captures compass heading with **Lock HDG** and adjusts it in 5° steps. Switch each row on or off independently. See [Module Rack](../module-rack.md#flight-speed-control).

## Cockpit seating on NeoForge

On NeoForge, the button behind the throttle slides the seat and both armrests one block backward for exit clearance. A seated player moves with the cushion. The Cockpit checks the rear path and reserves that space until the seat has returned. [Cockpit controls](../cockpits.md#moving-screens-and-exit-clearance)

An Advanced Pilot Chair or a settled Cockpit can serve as the pilot station on a NeoForge vehicle. A carried Cockpit retains the seat and monitor positions through parking. While piloting, use its programmed touch controls and single or twin throttles to send channels to other devices on the vehicle. [NeoForge construction and operation](../vehicles-1.21.md)

## Maxwell Drive engine sound

On Forge and NeoForge, running Maxwell Drives make a generated engine sound: **Rocket** or **Sci-Fi**, with **Tone**, **Rumble** and **Volume** sliders and a **Preview** button in the Engine tab. Fueled drives in flight-demand mode idle audibly in Block and Taxi. Tone changes the colour of the rocket roar or the pitch of the layered Sci-Fi hum. Rumble adds low-frequency pressure and overtones. Bigger drives are louder and carry farther. See [Maxwell Drive](../multiblocks/maxwell-drive/README.md#fuel-and-throttle).

## Maxwell Drive models

On Forge and NeoForge, the Maxwell Drive's Engine tab has a **Model** selector with two new looks besides the Classic housing: **Exposed Bell** and **Armored Bell**. Each is drawn for its exact size, from 3 × 3 × 4 to 9 × 9 × 12, so inlets, the fuel gauge and the mounting faces line up at every size. Classic now uses the same fluted liner inside its original rear lip. At full thrust the recessed throat glows white-hot, with copper and violet heat bands on the liner and a pale exhaust plume. The choice is cosmetic and is saved with the drive, on the ground and on vehicles. See [Maxwell Drive](../multiblocks/maxwell-drive/README.md#fuel-and-throttle).

![Exposed Bell at redstone levels 0, 5, 10 and 15](../images/gallery/version-3.1/maxwell-bell-thrust.gif)

![Maxwell Drive models](../multiblocks/maxwell-drive/models.png)

## Maxwell Drive fuel

Each running drive burns **100 mB per minute per thrust unit** at full throttle when the craft is at its takeoff limit. A lighter craft burns less: 85% of the burn follows effective weight ÷ takeoff limit, so an almost empty craft burns 15% of the full rate. Analog throttle still scales thrust and burn together. A placed drive fired by redstone burns at the full rate.

Drive sizes now trade weight against fuel. Larger drives weigh less for their thrust but burn more fuel per thrust unit. Each drive's own tank is a small buffer:

| Drive | Thrust units | Dry weight (3.0) | Tank | Burn at full throttle and takeoff limit | Own tank lasts |
| --- | ---: | ---: | ---: | ---: | ---: |
| 3 × 3 × 4 | 1 | 160 (160) | 250 mB | 100 mB/min | 2.5 min |
| 4 × 4 × 5 | 2.22 | 333 (356) | 556 mB | 240 mB/min | 2.3 min |
| 5 × 5 × 7 | 4.86 | 681 (778) | 1,215 mB | 564 mB/min | 2.2 min |
| 6 × 6 × 8 | 8 | 1,040 (1,280) | 2,000 mB | 992 mB/min | 2.0 min |
| 7 × 7 × 9 | 12.25 | 1,556 (new) | 3,063 mB | 1,580 mB/min | 1.9 min |
| 9 × 9 × 12 | 27 | 3,240 (4,320) | 6,750 mB | 3,780 mB/min | 1.8 min |

For long flights, pipe an onboard reserve tank to a drive inlet, as described in [supplying engines on board](version-3.0.md#supplying-engines-and-observers-on-board). Fuel adds only 0.4 weight units per 1,000 mB.

A drive saved with more fuel than its new tank holds keeps that fuel and burns it normally. Its inlets accept fuel again once the level falls below capacity, and the front gauge shows full until then.

### How many drives?

More drives raise the ceiling and top speed, but they also add weight and burn more fuel. Range is best with the fewest drives that still fly. A trip gets faster with each added drive until the craft can reach its cruise altitude; beyond that, extra drives mostly burn fuel. The calculator's tuning lab plots both for your build.

## Thrusters

Hover and Taxi speed now depend on the vehicle thrusters fitted: each **Rocket Thruster, Ion Drive, Plasma Vent or Impulse Engine block moves 200 units of gross weight** at full speed. With fewer thrusters than that, Hover slows in proportion to the square root of the shortfall, down to **35%** of 16 blocks per second. Sprint still adds 25%. Powered Taxi speed scales between 6 and 8 blocks per second the same way. A craft still needs at least one thruster to Hover.

In Flight, each of those thrusters also adds **0.08 thrust units** (about 82 weight units at takeoff), with no fuel. Several thrusters can lift a light craft without a Maxwell Drive, but a craft flying on thrusters alone stays below the seed view (Y=318) and flies at no more than 72 kb/h. With a Maxwell Drive the thrusters simply add to its thrust.

Blocks joined into a square assembly work better together. Each block in a joined N × N group of thrusters, Antigravity Plates, Repulsor Arrays or Vertical Hover Thrusters counts as 5% more per size step: a 2 × 2 group as 4.2 loose blocks, a 3 × 3 group as 9.9, up to +35% per block at 8 × 8. This applies to Hover lift, the Flight weight reduction, thruster Flight thrust and thruster-limited Hover and Taxi speed. Blocks with joining turned off count as loose blocks.

Craft without Maxwell Drives or three lift blocks have no sampled weight, so they keep the full Taxi speed.

[All version guides](README.md)

## Alignifier

Craft a Configurizer with shears. Sneak-right-click to cycle Position, Aim and Depth / Roll, then hold Use on the screen and drag. The tool and dialog allow 12 pixels in either direction on each position axis. In Position mode, look up or down to adjust height and step toward or away from the screen to adjust depth. The Displays tab offers Full and Small widths independently of the Arm tab’s height setting. See [Programmable Display Arm](../display-arm.md).

The Alignifier also adjusts seat height and mounted control height in Position mode. Use Aim to rotate a Programmable Chair or set the tilt and direction of a switch or lever base. [Supported fixtures and gestures](../display-arm.md#adjust-seats-and-mounted-controls)

![Adjusting the Display Arm with the Alignifier in Position mode](../images/gallery/version-3.1/alignifier-drag.webp)

In NeoForge 1.21.1, same-owner sections with their own Vehicle Controllers and pilot stations can [separate into two Taxi vehicles](../couplers.md#attaching-and-releasing-rigid-sections) when stopped and dismounted. At a bent articulated joint, the two vehicles retain their headings. Each vehicle keeps its own cargo.
