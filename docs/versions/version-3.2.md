# Version 3.2.0

**In development for Forge 1.12.2.** See the [changelog](../../CHANGELOG.md) for the full list of changes.

## Analog arm travel

Open a regular or Large Extender or Rotating Arm with the Configurizer. On **Redstone**, set **Activation** to **Redstone ON** or **Redstone OFF**, then switch **Deployment** to **Analog (0-15)**. Existing arms keep **Digital (on/off)**. The strongest local or received signal sets the position.

With **Redstone ON**, a four-section Extender starts fully extended at level 0. Levels 5, 10 and 15 retract it by one, two and three blocks respectively. A Rotating Arm set to 0°–90° turns to 30° at level 5. Choose **Redstone OFF** to reverse the direction.

Each analog move starts gently and slows down as it reaches the target. A one-level adjustment takes eight ticks (0.4 seconds at normal game speed). Full travel takes 24 ticks. If the signal changes during motion, the arm heads to the new target from its current position.

At an intermediate level, the load snaps back into editable blocks only once the arm settles at its target and the whole load fits safely on the grid. It stays attached while crossing a block boundary, at fractional positions or when an obstacle stops the arm short. These [analog controls](../modular-landing-gear.md#analog-arm-travel-on-forge-1122) work on individual arms and [joined platforms](../joined-arm-platforms.md). Landing gear keeps its existing controls.

## Segmented Doors and Outdoor AC units

Right-click a [Segmented Door](../segmented-doors.md) to open or close it even with a block in hand. Sneak and right-click to place the block. The texture picker now handles artwork installed from files. If a saved texture is unavailable, the picker shows **Missing texture** until you restore or replace it.

Both Outdoor AC colours use the standard block size when held in first or third person. Their placed size is unchanged.

## High Flight

Overworld orbit is temporarily disabled. High Flight stops climbing at geographic Y=10,000. The craft and its passengers stay in the Overworld. Forge does not register an orbit dimension.

## Propulsion and fuel

[Fluid Ports](../resource-ports.md) hold 1,000 mB each and can transfer several buckets per tick within the shared output limit. Older ports retain their stored fluid. A port feeding a single Maxwell inlet leaves spare fuel in the supply tank. Maxwell exhaust follows the nozzle as the craft climbs or turns.

Older Maxwell drives keep fuel above their current capacity without freezing the craft. When you rejoin a world aboard a hovering craft, the pilot controls wait for the saved position and mode to load.

## Canopy placement

On Forge 1.12.2, close the canopy, open its editor and select **Placement** to switch between horizontal and vertical. The rotation uses the existing anchor. Clear space for the new footprint first. Hold another canopy and shift-right-click a face of the existing canopy to extend the assembly with the same orientation.

## Vehicle Status displays

Open the display picker, expand **Vehicle Status**, and select the instrument in **Cool** or **Gold**. Both use the corresponding Programmable Screen bridge artwork. Each display surface stores its own choice, including each half of a split screen. Existing instruments use Cool. The illuminated border stays still on a parked block and travels along the edges aboard an assembled craft. The controls and telemetry work the same in both styles.

Clicking bare cockpit casing keeps the pilot’s view open. If Flight is unavailable, the instrument reports the takeoff requirement, including insufficient throttle. In the Overworld, Taxi from Hover requires supported landing gear and at most three blocks of clearance above solid terrain. Parking also requires a stopped craft within 12° of a cardinal heading. From the cockpit seat, aim at a mode button until its name appears below the crosshair, then right-click. If the craft cannot enter Taxi or Park, the instrument reports the landing requirement. Folded side tyres meet the runway at the same height used for ground contact.

![Attitude, Compass, Altimeter and Airspeed in Cool on the left and Gold on the right](version-3.2-instruments.png)

## Robot Arm

Mount a [Robot Arm](../robot-arm.md) on any face. Hold Use with the Alignifier to pose its elbow and gripper. Fit a block or item to the gripper and use an empty hand to retrieve it. The pedestal dialog controls elbow count, 1–4 block reach, base swivel, shoulder and each elbow. Set yaw, pitch and roll for the held object. Choose Foundry, Prism or the more subdued Cyber finish. Mix Circular hinges, linear Actuators and Ball joints. Save Start and End poses on the Redstone tab to switch between them digitally or move proportionally with analog power. In Survival, copying the arm also costs the block or item fitted to its gripper.

## Placeable Access Cards and Data Chips

Use a card or chip on the top of a solid support to lay it down at a slight angle. Its company artwork follows the direction you face. Mine the token in Survival or remove its support to recover the programmed item.

Right-click a written Vehicle Chip, Catalog Chip or Circuit Design Chip to turn its hologram on or off. The translucent, blue-tinted model floats about eleven pixels above the chip. Vehicle projections use the saved hull. Catalog projections rotate through their blueprints, including digitized blocks. Circuit projections show the component layout. The projection setting survives a world reload.

## Circuit Builder

A 3 × 3 deck and a single upper row of three form the workbench. Right-click the enlarged golden grid with a block to add or remove a component. The etching head follows the design as the machine spends RF. The Forge Circuit Builder uses 8,000 RF and one Programmable Matter Ingot to print a 16 × 16 component board onto a two-pixel plate. Mount the plate on any face, wire the two central cells of each edge, or use it inside another design. The **Design** tab names the circuit and sets each edge to input (cyan), output (amber) or both (red). Place wall torches by clicking the miniature support face. The chip mount sits between the rear ports. Store layouts on Circuit Design Chips.

Right-click the small Push Buttons beside the 1¾-block grid to test inputs. In Creative, sneak and left-click to dismantle the builder. The Core recipe uses two redstone dust. The telescoping etching head and animated panels show the print advancing. At 40 RF/t a print takes ten seconds.

The four contacts and first-level circuit inserts stand one pixel above the plate. The name survives saving to a chip, printing and picking up the plate.

Wired power feeds the builder directly, and fluxducts reconnect when the structure reforms. Check **Production** to see whether RF is arriving. Printed circuits fit within their hotbar slots and keep their terminals aligned with the craft when you park after a turn.

[Construction and operating guide](../multiblocks/circuit-builder/README.md)
