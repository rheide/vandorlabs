# Vehicle Mode on Minecraft 1.21.1

## Build a small taxi

1. Choose a flat road with room to drive and stop. Build a deck three blocks wide and two blocks deep from **top stone slabs**. Leave a half-block gap below the slabs so the scanner can distinguish the deck from the road.
2. Place a **Vehicle Controller** on a corner of the deck. Place one **Pilot Seat** beside it, facing the direction of travel. Leave space above the seat for its backrest and around the deck for the assembled craft.
3. Right-click the Controller to open its dialog. **Scan craft** shows how many blocks the Controller can carry and their weight. The **Flight** tab compares the effective weight to the lift available from fueled Maxwell Drives. A vehicle with only a seat and Controller can taxi.
4. Stand beside the craft and select **Assemble in Taxi Mode**. Once the vehicle appears, right-click the Pilot Seat. Use **W/S** to drive forward or reverse, **A/D** to steer while moving, and **Space** to brake. Long-wheelbase craft can use up to 63 degrees of steering lock with one front wheel or 59 degrees with two or more at a standstill, tapering to 18 degrees at 2.4 blocks per second in either direction.
5. Stop on clear ground and align the deck with the block grid. Dismount, right-click the carried Controller, and select **Park as blocks**. A Configurizer can open the same dialog from the hull. The vehicle stays assembled if the parking site is obstructed.

A Creative owner holding a Configurizer can use **Emergency Park** on Vehicle
Status or on the carried Controller’s Vehicle tab below the cruise band.
The craft comes down, stops and aligns with the grid before restoring its blocks.

![A pilot driving a small assembled taxi on a stone road](images/gallery/native-taxi.png)

![Flight tab for a nine-block Taxi craft](images/gallery/native-vehicle-flight-tab.png)

Craft a Vehicle Controller with four iron ingots in the corners, four redstone dust on the edges, and a Programmable Matter Ingot in the center. It is also a Catalog design for the Synthesis Tower.

On the parked Controller’s **Security** tab, the owner can require an accepted Access Card.
Mount a Card Slot on the Controller, configure its accepted company, and insert the card before assembly.

## Write a Vehicle Chip

1. Park the craft as blocks. Attach one Data Chip Mount facing out from the Vehicle Controller.
2. Insert a Vehicle Chip in the mount. Use a mount that keeps the chip inserted.
3. Open the Controller and select **Scan craft**. Open **Design**, enter a vehicle name, and select **Write Vehicle Chip**.
4. Right-click the mount with an empty hand to recover the written chip. Detach the mount before assembling the craft.

The Vehicle Controller’s owner can write a chip after a successful scan. The construction data contains the supported hull and its silhouette. The authoring mount and the original controller owner are excluded. Use the [Copy Controller’s Vehicle Chip source](copy-controller.md#copying-from-a-vehicle-chip) to rebuild a supported hull with a Pilot Seat, Advanced Pilot Chair, or settled Cockpit. An empty, fully formed Maxwell Drive retains its bell and sound settings in the copied hull.

## Construction limits

Keep the vehicle and its boundary in loaded chunks. The native scanner requires a Vehicle Controller and a complete pilot station. Each separately controlled section attached by a Coupler needs its own pilot station and the same owner. Both versions allow up to 32,768 blocks per craft and a maximum span of 64 blocks along each axis. Include both halves of a double chest to carry and restore its inventory. A storage block or machine must have a supported transfer adapter before it can move with the hull. Scanning reports an unsupported block before assembly.
Full vanilla glass can move with the hull in its clear, stained or tinted form.

To carry a parked child craft, give it its own Controller and pilot station. Rest at least three wheels on the carrier’s deck, with clear space between the two hulls. For a level block deck, use Medium or Large Wheels and top slabs for the child’s chassis at wheel height. Assemble from the carrier’s Controller. The child’s propulsion and pilot controls stay inactive while carried, and its blocks and inventory return to the deck when you park. You can then assemble it separately from its own Controller.

Use a Pilot Seat, Advanced Pilot Chair or Cockpit for the pilot. The station nearest the Controller sets the assembled hull’s facing. A Cockpit
must have its monitor bank and seat settled before assembly. See the [Cockpit
guide](cockpits.md#neoforge-1211) for placement and rear clearance. Vehicle Status
and Redstone control surfaces work on board. Fit a formed Maxwell Drive, Survey
Dish or Sentinel Array if the vehicle needs an engine or observer.

For an engine, follow the [Maxwell Drive construction guide](multiblocks/maxwell-drive/README.md). Feed fuel through any of the three marked inlet faces.

## Carry passengers

Install a complete **Programmable Chair** for each passenger, with its upper backrest space clear during placement. A carried chair keeps its style, angle and height. After assembly, right-click a free seat with an empty hand to board. The first authorized rider in a **Pilot Seat**, **Advanced Pilot Chair** or **Cockpit** takes the controls. The Controller owner and Creative players can board those stations. Other players can board **Programmable Chairs**.

Seated players can stay in their assigned chairs when a settled Taxi assembles or parks. In Flight, press **Sprint + Sneak** to stand. Walk and jump on the deck, including the articulated section you boarded. Walking leaves the flight controls alone. Press **Sprint + Sneak** again to return to your assigned seat, or right-click a free seat. In High Flight, the pilot and passengers see the same seed terrain and stay in their assigned seats through reentry. A rider who reconnects while the craft is still in High Flight can resume the assigned seat.

## Pair two instruments on one screen

Open a full-height display and select **Frame → Split**. Choose **Top** or **Bottom**, open **Vehicle Status**, and pick the instrument for that half. For example, pair **Autopilot** above **Status** to adjust airspeed and heading and switch vehicle modes from one screen. Each half keeps its own controls when several screens share a frame.

## Fuel and Flight

Use a formed Maxwell Drive and install an onboard Vehicle Status screen. Set its thrust
and check the Controller’s Flight tab before boarding. The tab shows total weight,
the reduction from lift plates, effective weight, and the highest altitude the current thrust can sustain. Compare the current takeoff limit with the theoretical maximum for all installed drives at full power.
Select Flight from Vehicle Status. On a runway, build forward speed and then hold **S**
to raise the nose. **W** lowers it and **A/D** steer. Above Y=256, all seated riders see a
seed map of the Overworld and the instruments follow the aircraft’s geographic
coordinates. The departure area stays loaded while occupied. The aircraft keeps
moving as the server prepares the terrain around it and ahead of its heading for
reentry. The seed view can stay visible while the destination meshes load,
then fades as nearby terrain becomes ready. Terrain along the high-altitude route
can stay unloaded. An aircraft with sufficient thrust reaches Y=10,000 and up to
15 blocks per tick (300 m/s).
Airspeed increases gradually above Y=256. At the same altitude, a larger thrust reserve
relative to the loaded craft’s effective weight allows a higher cruise speed. If thrust
falls below takeoff requirements in high cruise, a hover-capable craft levels
out around Y=200, or above higher terrain. A Maxwell-only craft glides into reentry
with a pilot aboard after it loses power. Near the ground it slows down, levels its wings and holds a slight downward pitch for wheel contact and Taxi rollout. An obstructed approach switches to a controlled settle.

![A native Maxwell aircraft in high cruise with the seed terrain below and the afterburner lit](images/gallery/native-maxwell-cruise.png)

![Native Maxwell Engine controls and fuel gauge](images/gallery/native-maxwell-engine-menu.png)

Installed Batteries and Hex Tanks can send their fullness on a channel. Open **Redstone**,
choose transmit channels and range, and set a screen row to **Channel status** to see
the received level as bars. A Battery’s receive channel still controls its resource transfers.

Right-click the carried Maxwell Drive or use the Configurizer on one of its casing
blocks. The Engine tab shows remaining fuel and offers **Purge Tank**. On
**Redstone**, choose digital or analog throttle and set the receive channels.
Those settings follow the engine when you park. With several drives, each tank
keeps its own fuel. Give the engines different receive channels to control them
independently. The Flight tab totals their current thrust and fuel. Reducing
thrust can lower the ceiling even with fuel left on board.

Place native Power, Fluid and Matter Ports with their faces pointing between supported
owners. A carried Survey Dish needs an RF source. In high cruise, nearby Navigation
Tables receive the powered observer at its geographic position along the route. The Maxwell inlet accepts compatible
fuel from an onboard tank. A settled onboard Arm can pass RF, fluids or items
between its base and tip. Configure its resource and direction before assembly,
then use its redstone channel to move it. Transfer resumes at a connected endpoint. Joined Arms move together. Each column needs its mounting block on the craft and connects its own base and tip.

An Arm can bring an attached load aboard. For example, retract an Extender carrying a barrel, assemble the vehicle and extend it again from its channel. The barrel follows the socket. Any strut displaced by the load stays with the Arm. Park at a clear block-aligned pose to place the barrel with its contents and restore exposed struts. This can be a point midway through an Arm stroke. A parked Arm holds that pose until an explicit command or a change in its configured redstone input.

Onboard screen rows can also toggle a channel, pulse it for one second or set an
analog level. Configure the rows on the parked screen, then use the controls on
the assembled craft. For example, a pulse can briefly enable a Power Port while
a **Channel status** row shows the received level.

With Mekanism installed, a Basic, Advanced, Elite or Ultimate Fluid Tank can supply
a Fluid Port. An Energy Cube of the same four tiers can exchange energy through a
Power Port. Set the Cube’s faces and empty its charging slots before assembly.
Both the player scanning or assembling the hull and the Vehicle Controller’s
owner need access to its Mekanism storage and RFTools cells. Face settings rotate with the
parked vehicle. Immersive Engineering ethanol works in the Maxwell tank.

RFTools Power’s Simple, regular and Advanced **Dimensional Cells** can exchange
FE while carried when they store it locally. Unlink the cell and empty its
card and charging slots before assembly. Cells protected by a security channel
and the network-based Power Cells must stay in the world.

To connect two sections, mount matching
[Vehicle Couplers](couplers.md#neoforge-1211) with their heads facing each other
and engage both before scanning with the Vehicle Controller. Set either head to **Joint: Articulated** for a trailer that pivots as you drive. Leave space around its turning path. Straighten the sections before parking them as blocks. To drive the sections separately later, give each its own same-owner Vehicle Controller and pilot station. Use the carried Coupler’s configured signal or right-click its locked head to split. Two independently controlled sections can separate while Taxiing or in stopped Hover, including at a bent joint. Both hulls need clear poses, plus their own ground support in Taxi or sufficient lift and thrust in Hover. Riders follow their occupied seats. To return cargo to blocks, straighten and align the vehicle with the grid. A cargo section without its own Controller returns to blocks.
