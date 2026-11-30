# Buttons, switches, and levers

Version 1.6 adds [signal-level controls and live demonstrations](../versions/version-1.6.md).

These controls generate local redstone power and can participate in virtual redstone channels. Each image shows the off and on positions side by side. Place the control on the intended face, then right-click to operate it. In Creative mode, shift-right-click for supported channel settings.

| Control | States | Use |
| --- | --- | --- |
| Push Button | ![Push Button states](../images/gallery/controls/push-button.png) | Square recessed button; cyan while pressed. |
| Rocker Switch | ![Rocker Switch states](../images/gallery/controls/rocker-switch.png) | Split rocker with amber Off and a cyan top button when On. |
| Industrial Power Lever: Compact | ![Compact Power Lever states](../images/gallery/controls/compact-power-lever.png) | Small lever control. |
| Industrial Power Lever: Industrial | ![Industrial Power Lever states](../images/gallery/controls/industrial-power-lever.png) | Larger lever control. |
| Power Lever: Small | ![Small Power Lever states](../images/gallery/controls/small-power-lever.png) | Twin arms and shared grip; 67.5-degree throw. |
| Power Lever: Large | ![Large Power Lever states](../images/gallery/controls/large-power-lever.png) | Longer twin arms and shared grip; 90-degree throw. |

Industrial Power Lever uses a vanilla lever and two Industrial Alloy Ingots.
Select **Size: Compact/Industrial** in its configuration dialog. Existing
Compact controls keep their size. The button and rocker switch likewise use
Industrial Alloy Ingots; see the in-game recipe book for the arrangements.

Power Lever mounts on walls or floors and toggles
between Off and On with a normal right-click. The joined arms and grip move
together; the grip turns cyan while On. Small’s Off angle is 22.5 degrees and
its On angle is 45 degrees. Large keeps its 45-degree angles in both states,
with arms shortened by 2 pixels. Small’s arm is one pixel shorter than its original design. Moving arms sit slightly inside the pivot
caps to avoid overlapping surfaces at the base. They provide 0 or 15 redstone power
and use the same channel settings and linked switching as Industrial Power
Lever. Use the Configurizer to configure channels in survival. Power Lever and Industrial Power Lever have solid collision matching their
bases, arms and grips.

Craft one Power Lever with **two vanilla levers** and **one Industrial Alloy
Ingot**, in any arrangement. In its configuration dialog, click **Size: Small**
or **Size: Large** and then **Done**. Size survives saving, pick-block and
breaking/replacing; the Duplifier’s **Signal Levels** option copies it. Existing
Large Power Levers retain their original size.

## Push Button

Push Button uses a square metal plate and recessed button in the same solid-color
palette as Rocker Switch. Pressing it lowers the face and lights it cyan, with a
simple bright highlight and darker lower edge. It releases automatically after
one second and outputs 15 redstone power while pressed.

Mount it on a wall, floor or ceiling. It keeps the existing Push Button ID,
channel behavior and recipe: **one Industrial Alloy Ingot**. Its base supports
height and tilt settings, with solid collision and matching selection bounds.

## Rocker Switch

Rocker Switch uses an approximately **5.5 × 7.4 pixel** plate with a recessed, split
rocker in the newer levers’ solid-color palette. **Off** presses the bottom
half with an amber border; **On** presses the fully cyan top half, with a subtle
bright highlight and darker lower edge. Normal right-click toggles it and
outputs 0 or 15 redstone power.

Mount it on a wall, floor or ceiling. Floor and ceiling orientation follows
placement. It retains its channel configuration and linked latch
behavior, including the Configurizer in survival and channel-preserving
pick-block. Its mounting base and rocker have solid collision.

Craft one Rocker Switch with **one stick above one Industrial Alloy Ingot**.

## Signal-level controls

Thruster Lever (Standard, Twin and Grip) and Wall Slider have four positions.
Right-click to cycle Off, Low, Medium, and High, which default to 0, 5, 10,
and 15. In Creative, Shift + left-click cycles a Thruster Lever backwards.
Shift + right-click opens the placed control's settings.

On Forge, the Thruster Lever also works aboard an assembled vehicle. Its handle
moves with each click. Physical and wireless output update once the handle has
rested for four server ticks, so you can pass intermediate positions without
sending pulses. Connect its output to adjacent redstone or assign a channel.

Push Button and Rocker Switch share the compact palette and light-like cyan faces.
Rocker Switch and Wall Slider use compact models reduced by 8%.
All four detailed models mount on walls, floors and ceilings. The floor-mounted
Wall Slider puts Off nearest the placing player. Twin handles move together;
Grip buttons are decorative. See the [signal-level guide and GIF examples](../versions/version-1.6.md)
for lighting, propulsion and screen settings.

## Control base height and tilt

Thruster Lever has three selectable types: **Standard**, **Twin** and
**Grip**. Open its configuration dialog and click **Type** to cycle them.
All types share the same recipe and settings. Existing controls keep their appearance. Type is preserved when saving, pick-block and
breaking/replacing; the Duplifier’s **Signal Levels** option copies it.

All three throttle types, **Wall Slider**, **Power Lever**, **Industrial Power
Lever**, **Rocker Switch** and **Push Button** have configurable bases.
Shift-right-click a placed control, or right-click it with the Configurizer in
survival, to open its channel/settings dialog. Set **Base height** to **Standard**
(the original minimum), **+2 px**, **+4 px** or **+6 px**. The solid mounting plate extends;
the panel and handles above it move together.

Set **Tilt** to **Flat**, **15 deg**, **30 deg** or **45 deg**, then select
**Forward**, **Right**, **Backward** or **Left** relative to the mounted control.
The control tilts on top of a straight height extension, perpendicular to the
support face. Increasing height raises the tilted assembly without shifting it
sideways. A solid wedge fills underneath the tilt. This works on each control’s supported mounting faces.
Hold Use with an Alignifier to change the base height in Position mode, or its tilt and direction in Aim mode. [Alignifier gestures](../display-arm.md#adjust-seats-and-mounted-controls)

The controls have solid collision for their base, panel and handles, with a stepped
collision surface along the wedge. The selection outline follows the control.
Click **Done** to apply. Right-click a setting button to cycle backward.

Existing controls remain Standard/Flat. Height and tilt survive saving,
breaking and replacing a configured control, and pick-block. The Duplifier’s
**Signal Levels** option copies these settings along with signal-level limits where supported.
All controls retain their original minimum base height when set to Standard/Flat.

![Throttle height and tilt settings](../images/gallery/controls/airliner-throttle-config.png)

![Industrial Power Lever size, height and tilt settings](../images/gallery/controls/industrial-power-lever-config.png)

[Power Lever settings](../images/gallery/controls/power-lever-config.png) and
[Rocker Switch settings](../images/gallery/controls/rocker-switch-config.png) use the same mounting buttons.

All pictures below use the Off detent so the mounting settings can be compared directly.

| Control | Standard | +2 px | +4 px | +6 px |
| --- | --- | --- | --- | --- |
| Thruster Lever | ![Thruster Lever standard](../images/gallery/controls/thruster-lever-standard.png) | ![Thruster Lever raised 2 px](../images/gallery/controls/thruster-lever-raised-2px.png) | ![Thruster Lever raised 4 px](../images/gallery/controls/thruster-lever-raised-4px.png) | ![Thruster Lever raised 6 px](../images/gallery/controls/thruster-lever-raised-6px.png) |
| Thruster Lever: Twin | ![Thruster Lever: Twin standard](../images/gallery/controls/airliner-throttle-standard.png) | ![Thruster Lever: Twin raised 2 px](../images/gallery/controls/airliner-throttle-raised-2px.png) | ![Thruster Lever: Twin raised 4 px](../images/gallery/controls/airliner-throttle-raised-4px.png) | ![Thruster Lever: Twin raised 6 px](../images/gallery/controls/airliner-throttle-raised-6px.png) |
| Thruster Lever: Grip | ![Thruster Lever: Grip standard](../images/gallery/controls/fighter-throttle-standard.png) | ![Thruster Lever: Grip raised 2 px](../images/gallery/controls/fighter-throttle-raised-2px.png) | ![Thruster Lever: Grip raised 4 px](../images/gallery/controls/fighter-throttle-raised-4px.png) | ![Thruster Lever: Grip raised 6 px](../images/gallery/controls/fighter-throttle-raised-6px.png) |

| Control | 15 degrees | 30 degrees | 45 degrees |
| --- | --- | --- | --- |
| Thruster Lever | ![Thruster Lever tilted 15 degrees](../images/gallery/controls/thruster-lever-tilted-15.png) | ![Thruster Lever tilted 30 degrees](../images/gallery/controls/thruster-lever-tilted-30.png) | ![Thruster Lever tilted 45 degrees](../images/gallery/controls/thruster-lever-tilted-45.png) |
| Thruster Lever: Twin | ![Thruster Lever: Twin tilted 15 degrees](../images/gallery/controls/airliner-throttle-tilted-15.png) | ![Thruster Lever: Twin tilted 30 degrees](../images/gallery/controls/airliner-throttle-tilted-30.png) | ![Thruster Lever: Twin tilted 45 degrees](../images/gallery/controls/airliner-throttle-tilted-45.png) |
| Thruster Lever: Grip | ![Thruster Lever: Grip tilted 15 degrees](../images/gallery/controls/fighter-throttle-tilted-15.png) | ![Thruster Lever: Grip tilted 30 degrees](../images/gallery/controls/fighter-throttle-tilted-30.png) | ![Thruster Lever: Grip tilted 45 degrees](../images/gallery/controls/fighter-throttle-tilted-45.png) |

Existing 15-degree mounts keep that angle. Earlier 5-degree and 10-degree mounts use 15 degrees when loaded.

Height and tilt can be combined. These examples use **+6 px** and **45 degrees**:

| Thruster Lever | Thruster Lever: Twin | Thruster Lever: Grip |
| --- | --- | --- |
| ![Thruster raised and tilted](../images/gallery/controls/thruster-lever-raised-6px-tilted-45.png) | ![Twin raised and tilted](../images/gallery/controls/airliner-throttle-raised-6px-tilted-45.png) | ![Grip raised and tilted](../images/gallery/controls/fighter-throttle-raised-6px-tilted-45.png) |

The same upright extension and filled tilt wedge are available on these controls:

| Control | +6 px | +6 px and 45 degrees |
| --- | --- | --- |
| Power Lever: Small | ![Power Lever: Small raised](../images/gallery/controls/small-power-lever-raised-6px.png) | ![Power Lever: Small raised and tilted](../images/gallery/controls/small-power-lever-raised-6px-tilted-45.png) |
| Power Lever: Large | ![Power Lever: Large raised](../images/gallery/controls/large-power-lever-raised-6px.png) | ![Power Lever: Large raised and tilted](../images/gallery/controls/large-power-lever-raised-6px-tilted-45.png) |
| Industrial Power Lever: Compact | ![Industrial Power Lever: Compact raised](../images/gallery/controls/compact-power-lever-raised-6px.png) | ![Industrial Power Lever: Compact raised and tilted](../images/gallery/controls/compact-power-lever-raised-6px-tilted-45.png) |
| Industrial Power Lever: Industrial | ![Industrial Power Lever: Industrial raised](../images/gallery/controls/industrial-power-lever-raised-6px.png) | ![Industrial Power Lever: Industrial raised and tilted](../images/gallery/controls/industrial-power-lever-raised-6px-tilted-45.png) |
| Rocker Switch | ![Rocker Switch raised](../images/gallery/controls/rocker-switch-raised-6px.png) | ![Rocker Switch raised and tilted](../images/gallery/controls/rocker-switch-raised-6px-tilted-45.png) |
| Wall Slider | ![Wall Slider raised](../images/gallery/controls/wall-slider-raised-6px.png) | ![Wall Slider raised and tilted](../images/gallery/controls/wall-slider-raised-6px-tilted-45.png) |
