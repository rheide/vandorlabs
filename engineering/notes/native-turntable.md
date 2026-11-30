# Native Turntable ownership

The Turntable Controller is available by default in Vandor Labs 3.1 for Minecraft 1.21.1.
Empty-hand use and the Configurizer open the same native controller panel.
Set the scan height and select Scan. Set the speed in RPM and use Turn to
rotate the captured blocks by a quarter turn, then use Restore to place them
back in the world. The captured payload stays in the controller until Restore
completes. Loading a moving controller resumes its saved angle and target.
Barrel and unwaxed Sign interactions use server-validated ray hits against the rotated assembly.
Find the controller in the Vandor Labs Creative tab. In Survival, craft it with Redstone Dust surrounded by eight Programmable
Matter Ingots. Programmable Surfaces are available in normal registration.

Open Redstone to set the scan and rotation modes, the initial direction and
the auto-snap tolerance. A bank triggers only when all of its channels are
powered. Empty Scan and Rotation banks use adjacent vanilla redstone. Direction
and Restore need a nonempty bank and respond once to each rising edge. A falling
rotation signal requests Restore only within the configured angle tolerance.
Signal-triggered Scan and Restore use the player who saved the Redstone
settings and require that player to be online and within reach. They use the
same permission checks and journal as the manual buttons.

An upward-facing Turntable carries a standing player and turns their view.
The player must be on the disc or supported by the captured blocks. Supported standing living entities and dropped item stacks can cross into neighboring loaded, entity-ticking chunks.
Each dropped stack keeps its item data and pickup delay. The Turntable stops
if a rider's path is obstructed or the sweep reaches an unsupported actor.
Use Restore after riders clear the placement volume.

An upward-facing disc can also carry an assembled Taxi vehicle. Drive onto the
disc and stop before using Turn. Occupants retain their seats. The vehicle follows the disc's
heading and must keep wheel or hull support. If the vehicle crosses a chunk
boundary, the destination must be ticking entities. Drive clear before using Restore.

The scan finds a complete loaded square from the controller's horizontal
front and extends the prism out of the Surface's textured face. Both
versions use the same prism, grid quarter-turn and rotated collision geometry. Capture admits
ordinary vanilla solid blocks, clear, stained and tinted full vanilla glass,
selected shaped blocks, Signs and closed vanilla Barrels. A Barrel retains each stack in its original slot through rotation and restore. Open a barrel with ungenerated loot before scanning it. Upward- and downward-facing pads also accept configured full
Programmable Blocks, with their exact saved settings and rotated facing. Unsubstantiated tile layouts and occupied volumes are refused before
mutation. Sideways quarter turns support plain blocks, full vanilla glass and pillar
axes. Sign text and other admitted tile fields stay in the exact raw
snapshot; native tile factories prove a round trip before publication.

Capture and restore use the common native cell journal. The held footprint
includes the root, Surface cells, and the complete prism. A captured
controller retains its payload across saves and refuses direct destruction.
Malformed controller data remains inert with its original data retained.

The dedicated checks cover all six authored normals, an even-square
quarter turn, Sign data and opposite-heading restore. The real journal
fixture exercises saving-disabled pending admission, a caught publication
failure, retry, occupied-output refusal and successful rotated restore. The
rotation fixture checks captured collision before and after motion and verifies
that an obstacle in the sweep preserves the payload and permits retry. A
separate process saves only the controller chunk after ARMED publication and
halts; restart restores a single Sign owner before gameplay.

A connected Survival client uses the dedicated panel through both right-click
paths, sets the height and speed, and observes capture, rendering through a
quarter turn and restoration of a Sign while retaining the controller identity.
The connected fixture uses the Redstone editor, then checks a partial channel
bank, a complete bank, reversal and a signal-triggered restore. It also checks
the connected player's position and heading while riding a captured block.
The dedicated runtime checks physical support for a pig on the same body,
and checks exact configured block data through rollback, rotation and cold
recovery. The connected client verifies the configured material on emitted
geometry before restoration.

Run `python3 test_vehicle_player.py --turntable-taxi` for the connected
Survival route from Scan through assembly, mounted drive-on, a 90-degree turn,
remounting, mounted drive-off and Restore.

A stored capture can rotate only while every cell in the original Surface
footprint is loaded and retains its original facing without a foreign claim.
Losing a cell stops motion at the last accepted angle and keeps the captured
blocks with the original controller. Restore still uses the saved prism and
its normal permission and clearance checks. Run
`python3 test_turntable_transfer.py --normal-only` for the focused foreign-claim,
interrupted rotation, repair and Restore checks.
