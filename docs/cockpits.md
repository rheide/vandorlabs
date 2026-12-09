# Cockpits and peripheral controls

## NeoForge 1.21.1

### Build and use a stationary Cockpit

1. Craft the Cockpit in a 3×3 crafting grid. Place three Programmable
   Viewscreens across the top, Redstone Dust, Pilot Seat and Redstone Dust
   in the middle, and Iron Ingot, Redstone Dust and Iron Ingot across the bottom.
   Leave a level 2×2 space and two clear blocks of height.

   ![Cleared Cockpit site and held Cockpit item](images/cockpit-neoforge/cockpit-placement-clearance.png)

2. Place the Cockpit item facing the work area. The seat, console and screen
   housings form together. If any part of the footprint is obstructed,
   clear it and retry.

   ![Assembled stationary Cockpit with clear access behind its seat](images/cockpit-neoforge/cockpit-stationary-formed.png)

3. Right-click the seat from behind to sit facing the monitors. Dismount with
   the usual Minecraft key. In Survival, mine a part with a pickaxe to recover
   the complete Cockpit as one item.

   ![Seated player above the Cockpit dashboard](images/cockpit-neoforge/cockpit-stationary-seated.png)

The stationary Cockpit has three monitors and four touch surfaces. Right-click
a surface or aim the Configurizer at it to open its editor. Click the surface
name at the top of the dialog to select the next face. Right-click it to go back.

- **Displays** changes that face’s artwork, playback and speed.
- **Controls** opens the control texture list for the selected monitor or touch surface. If the face currently shows an instrument, the list opens at **Controls → Classic** so you can browse the artwork immediately.
- **Rows** configures up to six redstone rows on a monitor or three on a touch panel.
  Select **Redstone controls** from either texture list to show and edit the rows. Operate toggles,
  sliders or pulses by clicking the rendered row. Channel status rows display
  the received signal.
- **Redstone** selects the receiving channels and whether the face is visible
  on high signal, low signal, or continuously.

On either version, open **Displays → Left, Center or Right → Controls → Vehicle Status** to choose an instrument. Split the monitor to set its upper and lower instruments independently. The **Touch** tab offers the same folder for keyboard surfaces.

![The center monitor’s Controls tab opens on Classic artwork with visible thumbnails](images/cockpit-neoforge/center-controls-picker.png)

![Pilot’s view of the right monitor with a Compass above an independent redstone row](images/cockpit-neoforge/cockpit-vehicle-compass-seated.png)

![Raised Cockpit monitor bank with the center screen’s sixth control row on](images/cockpit-neoforge/cockpit-center-monitor-energized.png)

The yellow console button retracts or raises the whole monitor bank. An
occupied travel path prevents the move. The four touch surfaces remain available
while it is retracted. Click a physical throttle to move it through its four
positions. Aim the Configurizer at the throttle to edit its channel bank and
limits or switch between one centered throttle and two independent throttles. The [seat-slide button](#moving-screens-and-exit-clearance) is directly behind the throttle slots.

To use the Cockpit as a pilot station, place its complete footprint on a hull
with a Vehicle Controller. **Pilot → Taxi on boarding** defaults to On on both versions. Turn it Off to board without requesting Taxi. Let the monitor bank and seat finish moving before
assembling the vehicle. The seat can be forward or withdrawn for Taxi.
Right-click the carried Cockpit to board. Parking restores the screen settings
and the seat position, including the four reserved rear cells when withdrawn.

While piloting, right-click a configured Redstone row or physical throttle
with an empty hand. These controls drive channels on the carried hull.
Status rows can display those signals, and parking preserves the control
settings and latched levels. Configure the controls with the Cockpit parked.

The **Advanced Pilot Chair** offers height, numeric armrest sliders and an
independent right touch panel. It can serve as the pilot station on a NeoForge vehicle. Its four cells and cushion height move with the hull. The **Yoke and Screen** can operate Redstone
from its main display and touch panel. Open its editor with the Configurizer or
sneak-right-click. The display supports six control rows and the touch panel
supports three.

## Forge 1.12.2

Cockpit, Advanced Pilot Chair and Yoke and Screen are available in the creative menu.

Cockpit combines a Pilot Seat, vehicle mode controls, independent
screens and touch panels, and physical throttle controls. Advanced Pilot Chair provides a smaller seated arrangement with red upholstery. Yoke and Screen is a standalone
peripheral and does not add a passenger seat to a vehicle.

The cockpit console has a continuous shell, a lowered screen bank and three angled
keyboard touch panels. Existing display and output settings follow their surface
identities when the console geometry is updated; new panels start with defaults.

Place the complete assembly with its item. Placement checks every rotated cell
before creating the root and its reservations. Breaking any reserved part removes
the assembly. Collision follows the component boxes and narrow slices of angled console
solids, leaving the cockpit interior open. Configured item drops preserve displays, channels and controls.

Use the Configurizer or sneak-right-click any part to open the combined dialog.
Clicking a screen, keyboard or physical throttle opens its corresponding page, including blank or gated-off screens. Use the arrows to select the Pilot page, the sidewall and armrest casing picker, individual surface pages and individual output pages. Each screen or touch panel has its own artwork, animation speed,
animation toggle and optional ON/OFF channel gate. Slow, Normal and Fast use the same playback intervals as Programmable Screen; Normal advances one frame every ten ticks. Channel zero leaves a surface
enabled continuously.

Touch areas default to animated keyboard artwork and use a 2:1 aspect ratio. Selecting Blank makes a surface black and inactive. The right armrest has one rectangular touch area facing the seat; the cockpit has no left-armrest touch panel, and its throttle assemblies sit forward. Keyboard artwork has no numeric output overlay.

The center cockpit screen and the Yoke and Screen display default to Vehicle Status. The left and right screens default to Bridge Bare Pilot and Bridge Bare Engineering. The left keyboard uses Console Controls Navigation Controls, the right uses Console Controls Sensor Controls, and the angled center deck uses Bare Personal Terminal. Surface pickers include Redstone and Vehicle Status modes and support wheel scrolling and scrollbar dragging. Screen backs use Door Interior (Dark), horizontal casing surfaces use Glass Frame Interior, and the casing selector controls the remaining sidewalls. Casing artwork tiles at one texture square per block rather than stretching across broad faces.

Each surface starts with three independent input rows. Selecting **Redstone?** opens the shared redstone screen editor for labels, channels, row order and control type. Add or remove rows up to six on a screen or three on a touch panel. Choose toggle, four-position slider with configurable low/high levels, or a one-second pulse. Redstone text uses the surface’s actual proportions, and visible slider segments select their matching output levels. Other artwork remains unobstructed. The output pages also expose each independent control. Operate a row directly on the model. Physical throttles cycle
through Off, Low, Medium and High. Their pages use the Thruster Lever’s Low/High settings, with Medium rounded up from their midpoint; the four physical positions stay aligned with those levels. Their output channels can operate separately
placed thrusters or other channel-controlled blocks. Throttles do not replace the
craft's physical propulsion or lift requirements.

The cockpit’s casing page offers **Throttles: Single / Twin**. Single uses one centered throttle; Twin retains the two independent controls. Existing cockpits default to Twin. Switching to Single suppresses the hidden right throttle’s output while retaining its saved settings for a later return to Twin. The choice survives saving, configured item drops and vehicle conversion. Left-click advances the option; right-click selects the previous value.

While seated at the controls of a Forge vehicle, aim at a mode button on a Vehicle Status screen or touch panel. The mode name appears below the crosshair. Right-click to request that mode. Clicking bare casing keeps the pilot’s view open. Use the Configurizer to open the cockpit settings.

Vehicle Status only shows Autopilot and departure controls when an Autopilot Controller is available. Block, Taxi and Hover controls require a connected Vehicle Controller. Without it the screen reports **Vehicle Controller missing**.

On Forge and NeoForge, Programmable Glass and Programmable Diagonal Glass can show Status, flight instruments and Fuel and Battery. Open the glass dialog and pick an entry from the **Vehicle Status** folder at the end of its texture list. The panel covers the pane on both sides and reads correctly from each side. Status buttons respond to right-clicks. Forge also offers the interactive Autopilot panel. Choosing a glass finish again removes the panel. Diagonal Glass shows panels on straight, full-height, unfilled slopes. Half-height, filled and corner sections keep their glass only.

![Vehicle Status on Programmable Glass and Programmable Diagonal Glass on a craft in Taxi](images/gallery/version-3.1/glass-vehicle-status.png)

The seated assemblies participate in normal craft discovery. Their reserved cells
and saved controls survive conversion, movement and parking. A dedicated Vehicle Controller is required for new Taxi/Hover conversions.
Older captured cockpit-only vehicles retain their saved settings and Configurizer
parking recovery. The Pilot page includes boarding behavior,
trigger channels, independent Block/Taxi/Hover channels and mode buttons. Vehicles
with plates or landing struts retain their Hover-only mode restrictions. Ski-only
vehicles can Taxi while all runners remain above ice, packed ice or frosted ice.

## Moving screens and exit clearance

Cockpit display playback and mechanical movement use a pause-aware client visual
clock. Server time synchronization cannot rewind or skip their rendered frames.
Screen and seat target changes animate locally; repeated settings updates do not
restart movement, including when a vehicle recreates its local cockpit tile.
Server collision, rear reservations and saved motion keep their authoritative
timeline. This does not require additional animation packets.

Press the small button between the right keyboard and right armrest to retract the three-screen bank into the console housing. Press again to raise it. The displays move with their frame and retain their individual settings.

![Retracting cockpit screens](images/gallery/version-2.3/cockpit-screens.gif)

On Forge and NeoForge, the button behind the throttle controls slides an installed Cockpit’s seat and both armrests one block backwards, leaving the console fixed. It checks the full rear sweep before moving and reserves the occupied rear cells until the seat has returned. The seated player and camera follow the same animation timeline as the cushion. A blocked path leaves the mechanism in its current state. Vehicle snapshots preserve the settled seat position and rear reservations.

![Cockpit seat clearance](images/gallery/version-2.3/cockpit-seat.gif)

## Advanced Pilot Chair height

The casing page has a Height option for Advanced Pilot Chair: +0, +2, +4 or +6px. The new +0 default lowers the seat and side rests by 6px; +6 restores their former height. The lower support compresses above the floor while the upper chair, controls and seated player change height together. Left-click advances; right-click goes back. Height survives configured item drops and vehicle conversion.

![Advanced Pilot Chair height](images/gallery/version-2.3/advanced-chair-height.gif)
