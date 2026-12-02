# Redstone screen controls

Choose the Redstone display on a Programmable Screen, Diagonal Screen, Input,
Full Input, Console, Half Console or Diagonal Half Console. Configure each row's
label, channel list and control type. Console surfaces have separate row lists.

On Forge 1.12.2, enable **Split display** under **Displays**. On NeoForge
1.21.1, open **Frame** and set **Split** to **On**. Choose **Top** or **Bottom**
and select **Redstone (Half)** to open that half’s row editor. Each half can
store four rows, and both halves stay usable on a carried vehicle.
Choose different channels on the two halves to control them independently, or
pair one Redstone half with artwork or a vehicle instrument. Turning Split off
retains both row lists and stops their selected halves from transmitting until
Split is enabled again.

- Toggle changes the linked channel bank between off and on.
- Slider selects one of four configured output levels.
- Pulse sends level 15 to every listed channel for 20 game ticks, normally one
  second. Pressing it again restarts the timer from that press. Its idle button
  reads GO and its active button reads ON.

Left-click Control to select the next type; right-click selects the previous
type. Pulse uses the same channel list as the other controls. When a pulse ends,
other active sources and latched controls keep their own channels powered.

Pulse controls work on placed blocks and captured vehicles. The server keeps the
deadline when saving or parking, so loading a screen resumes only the remaining
time. An elapsed deadline cannot restore a permanent on state. Unloaded screens
do not contribute a channel source. Configuration copies retain the Pulse type
and channel list without copying an active press. Idle pulse controls perform no
timer work.

Choose **Channel status** in the Redstone row editor to display the strongest received level as five battery bars. A level of zero leaves the battery empty. Each bar covers three signal levels. The row also works aboard vehicles and does not transmit when pressed.

## Vehicle fuel and battery

On Forge 1.12.2, in **Displays**, open **Vehicle Status** and select **Fuel and Battery**. For a split screen, choose the top or bottom half and select **Fuel and Battery (Half)**. On NeoForge 1.21.1, open **Vehicle Status…** in the display editor and select **Fuel and Battery**. The readout fits the full or half height of the selected surface. Both layouts show stored and total mB across formed Maxwell Drives, and stored and total RF across Battery Modules installed in the vehicle’s Module Racks. Each gauge also shows the percentage and the number of drives or racks counted. An empty rack contributes zero RF capacity.

In Block mode the display follows the connected hull, stopping at landing supports. The panel keeps its last reading while it rescans the hull. A partial label (an asterisk on a half screen) means the first scan is still running or some of the hull is beyond loaded chunks or the vehicle size limit. In Taxi, Hover and Flight the display reads the active vehicle directly.

| Full display | Half display |
| --- | --- |
| ![Full display with two full Maxwell tanks and two half-charged racks](images/gallery/version-3.1/vehicle-reserves-full.png) | ![The same amounts on a half-height display](images/gallery/version-3.1/vehicle-reserves-half.png) |
