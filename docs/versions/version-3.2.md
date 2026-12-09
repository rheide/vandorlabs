# Version 3.2.0

## Overworld orbit

On Forge 1.12.2, climb past geographic Y=10,000 in a High Flight craft to enter Overworld orbit. The default arrival height is Y=−128 plus the distance flown past the boundary. Continue upwards through zero or past build height. To return to High Flight, descend more than two blocks below the entry height. Ordinary block placement uses the usual Minecraft height range.

Above Y=256, the speed limit is 50 blocks per second at 20 TPS. In orbit, select Hover to hold position even below zero. Bring the entire hull into Y=0–255 to park it as world blocks or release a stationary, aligned Coupler section. Gravity follows the radial gradient around the geostationary orbit, so an object released at rest near entry floats beside the craft. Empty, untouched orbit chunks can be recreated from the dimension generator. Occupied chunks are saved.

The planet below follows the Overworld seed and biome settings. A shaded globe and drifting clouds appear immediately. Available High Flight tiles carry over at the boundary, and the view fills in with seed-map detail as it arrives. In the default mapping, a block travelled east in orbit is a block travelled east over the surface.

Server settings are in `config/vandorlabs/orbit.cfg`. The default dimension ID is 132. Set `horizontalScale` and `entryY` before the world's first orbit mapping is created. The save records those values. For example, with scale 2, Overworld X=−75, Z=120 corresponds to orbit X=−150, Z=240 at every altitude.

## Canopy placement

On Forge 1.12.2, close the canopy, open its editor and select **Placement** to switch between horizontal and vertical. The rotation uses the existing anchor. Clear space for the new footprint first. Hold another canopy and shift-right-click a face of the existing canopy to extend the assembly with the same orientation.

## Vehicle Status displays

Open the display picker, expand **Vehicle Status**, and select the instrument in **Cool** or **Gold**. Both use the corresponding Programmable Screen bridge artwork. Each display surface stores its own choice, including each half of a split screen. Existing instruments use Cool. The illuminated border stays still on a parked block and travels along the edges aboard an assembled craft. The controls and telemetry work the same in both styles. On the Overworld, Taxi from Hover requires supported landing gear and at most three blocks of clearance above solid terrain. Parking also requires a stopped craft within 12° of a cardinal heading. From the cockpit seat, aim at a mode button until its name appears below the crosshair, then right-click. If the craft cannot enter Taxi or Park, the instrument reports the landing requirement. Folded side tyres meet the runway at the same height used for ground contact.

![Attitude, Compass, Altimeter and Airspeed in Cool on the left and Gold on the right](version-3.2-instruments.png)

## Robot Arm

Mount a [Robot Arm](../robot-arm.md) on any face. Hold Use with the Alignifier to pose its elbow and gripper. Fit a block or item to the gripper and use an empty hand to retrieve it. The pedestal dialog controls elbow count, 1–4 block reach, base swivel, shoulder and each elbow. Set yaw, pitch and roll for the held object. Choose Foundry, Prism or Cyber construction.

## Placeable Access Cards and Data Chips

Use a card or chip on the top of a solid support to lay it down at a slight angle. Its company artwork follows the direction you face. Mine the token in Survival or remove its support to recover the programmed item.

Right-click a written Vehicle Chip, Catalog Chip or Circuit Design Chip to turn its hologram on or off. The translucent, blue-tinted model floats about eleven pixels above the chip. Vehicle projections use the saved hull. Catalog projections rotate through their blueprints, including digitized blocks. Circuit projections show the component layout. The projection setting survives a world reload.

## Circuit Builder

A 3 × 3 deck and a single upper row of three form the workbench. Right-click the enlarged green grid with a block to add or remove a component. The etching head follows the design as the machine spends RF. The Forge Circuit Builder uses 8,000 RF and one Programmable Matter Ingot to print a 16 × 16 component board onto a two-pixel plate. Mount the plate on any face, wire the two central cells of each edge, or use it inside another design. The Redstone tab sets each edge to input (cyan), output (amber) or both (red). Place wall torches by clicking the miniature support face. The chip mount sits between the rear ports, and the powered indicator tracks external RF delivery. Store layouts on Circuit Design Chips. [Construction and operating guide](../multiblocks/circuit-builder/README.md)
