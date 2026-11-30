# Joined arm platforms in Minecraft 1.21.1

This guide describes the native NeoForge arm implementation. Regular and Large arms, mounts, Plates, Skis and Wheels are available in the Vandor Labs creative tab and vanilla item search. Regular and Large Extenders and Rotating Arms use the same construction rules. Keep one arm type, size, mounting face and section count within each group. Tracks and Vehicle Mode are unavailable on this target.

## Build a supported platform

1. Place solid mounting blocks first. Place matching Extender columns at both ends of a row or at the corners of a rectangular platform. Each column must contain the same number of sections. Two or more sections allow a whole-block retracted endpoint; a one-section Extender stops between blocks. Keep the mounting blocks in place throughout the stroke.

   ![Two native Extender columns on solid ceiling mounting blocks](images/native-joined-arms/columns.png)

2. Connect all tips with one face-connected layer of blocks. A hollow frame is allowed. Diagonal contact alone does not join a corner. Keep surrounding walls, floor and ceiling clear of the moving mechanism and its load.

   ![A connected native platform joining both arm tips](images/native-joined-arms/platform.png)

3. Hold the Configurizer and use each column to open its dedicated arm dialog. With every arm at rest, turn **Join arms** on. Give all columns the same **Range** (1–32 blocks), large enough to reach each neighbouring column. Keep the other settings identical. Intermediate columns can connect a longer platform. The dialog stays open when joining chooses another primary controller.

   ![The native dialog with Join arms, Range, Carry load and Height](images/native-joined-arms/options.png)

4. For a vertical Extender, turn **Carry load** on to include supported blocks above the platform. Set **Height** to the required 1–32 blocks. Put a chest or other ordinary supported load inside the selected platform region and height. Sideways Extenders and Rotating Arms select the platform layer only.

5. Set **Activation: Manual**, then choose **Target: On (active)** to move the platform. Empty-hand use of the mechanism also toggles its manual target. The Configurizer always opens the same dedicated dialog. Use **Target: Off (rest)** to return before altering the columns, joining settings or selected load.

The images show a two-column native ceiling installation built with Survival placement. For larger hollow frames and load arrangements, see the [joined platform construction examples](joined-arm-platforms.md). Keep all participating chunks loaded. Unloaded, disconnected or obstructed layouts retain ownership and report an error instead of discarding the load. Clear an obstruction and toggle the target to retry.

## Mounting and rotating arms

Arms support the floor, ceiling and all four wall mounting faces. Place sections outward from the mounting block. A sideways Extender joins in the plane perpendicular to its travel. Large arms need clearance for their wider parts.

For a rotating platform, place matching Rotating Arm columns in a straight row along their hinge axis and connect their extended tips with one layer. Enable **Join arms** and matching **Range** on every column. Set the same world-facing **Fold** direction and payload mode throughout the row. **Payload: rotates** turns the platform with the arm; **Payload: stays level** preserves its orientation. **Start** and **End** use 15-degree steps. **Hinge: Double** shares the angle equally between the base and elbow; **Single** turns the complete linkage at the base. **Kink: Inward / Outward** chooses the bend relative to **Fold**. Changing Fold keeps that relationship. Older perpendicular saved choices retain their pose and show **Legacy** until Kink is changed. Set the same hinge and kink throughout a joined row. Hinge and kink changes require a zero start angle. Return to rest before changing these choices. Non-grid endpoints keep a captured, selectable payload rather than placing fractional world blocks.

Every formed landing-foot assembly exposes a separate **Foot** direction. This changes the foot's facing without changing **Fold**. Square Plates keep the same outline when rotated. To construct landing feet and their Large footprints, see [Modular landing gear](modular-landing-gear.md).

## Pass through a Large Door

Build a column up to the aperture of an open Large Door, then continue the
same Arm type and mounting direction on the other side. The doorway counts
toward the column's eight-section span and keeps its own blocks. A joined
Large Door stays open while any Arm or captured attachment occupies its
opening.

To place a horizontal Large Door across an Extender you already built,
retract the Extender fully. Mount the door on its three wall supports so
the opening crosses an interior Extender section the retracted Arm clears.
The door keeps that section in its cell and restores it when you remove the
door. Retract the Extender before closing or removing the door.

An Extender touching an unclaimed Programmable Surface carries the connected
layer. Open the door before moving a full-width Surface through the aperture.

## Controls and editing

Use the **Redstone** tab to select Manual, Powered or Unpowered activation and its receive channels. Right-click an option to choose its previous value; left-click chooses the next. Sliders and channels are acknowledged by the server. The dialog stays open during motion and enables endpoint controls when the mechanism settles. Unsupported changes while moving retain the previous configuration.

At a grid-aligned materialized endpoint, edit the native platform blocks in place. The next move captures the connected platform as it exists then. Removing the entire platform allows the empty arms to return. Keep every corner connected when removing individual blocks. Mine the visible captured blocks at a fractional endpoint. They are not ordinary world blocks until materialized.

Some vanilla block states cannot represent a quarter-turn orientation. Those attachments remain captured and selectable until a representable endpoint is reached; mine the visible captured block if it must be removed there. Native inventory interaction is available when the payload has materialized as world blocks.

## Push blocks with a horizontal Extender

1. Build a regular or Large Extender against a wall, with a connected solid platform at its tip. Joined line and rectangular platforms use the same rules above. A single Extender carries its tip block; use joined arms for a wider platform. Keep the mounting blocks in place.
2. Retract the platform to its native block endpoint. Open its arm dialog and enable **Push blocks**. This option is available only for horizontal Extenders without landing feet.
3. Activate the outward stroke. The platform moves at most twelve ordinary solid blocks out of its path. Blocks beyond an air gap begin moving only when the mechanism reaches them. Tile entities, fluids, immovable blocks and protected locations refuse the stroke. The entire outward contact path is checked before the platform is detached.
4. Retract again to return the original platform. Pushed terrain stays where it was left; it does not become part of the platform.

Change **Push blocks** only at a materialized endpoint while the arm is idle. Other geometry choices still require the rest endpoint. Disk preparation pauses the stroke until its recovery record is durable. After an interrupted push, recovery retains the original platform and one owner for each terrain block; clear any reported obstruction before retrying.

### Extending stowed landing gear

Hold a matching Ski, Plate or regular Wheel and right-click a visible side of an existing stowed foot. The new part joins that arm at its current pose; this also works while sneaking. Leave clearance around the visible attachment and its rest cell. An occupied position refuses placement without consuming the item. Keep the complete mounting support in place and clear the return stroke before deploying the expanded group. Large Wheel kits still use their complete socket-placement path.
