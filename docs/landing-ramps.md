# Ramp Controller

The standalone Landing Ramp items have been removed. Use **Ramp Controller**
beside a platform or upright panel made of matching slabs or ordinary
solid blocks. Look toward the platform while placing the controller: its top
arrow points to the seed block it will select. Look steeply upward or downward
to place its active face toward blocks above or below. This changes which side
is scanned. The dialog’s Axis selector chooses the source layout.

**Ramp Controller Slab** has the same modes, channels and configuration dialog in
a horizontal half-height housing. Click the upper half of a side or the underside
of a block to place a top slab; other placements make a bottom slab. Its active
scan face can point in all six directions and offers the same Axis choices. A top
slab does not connect a vehicle to the ground through its empty lower half. The
slab has newly drawn half-height side panels and the same seven mode indicators.
Craft three Ramp Controllers in a row to obtain six slabs.

Craft the controller with a piston in the center of a 3×3 crafting grid and
Programmable Matter Ingots in the eight surrounding slots.

Creative shift-right-click to configure, or use the Configurizer. Every valid setting edit is sent immediately; there is
no Apply button. An edit resets the platform to its original position, then
evaluates the redstone signal using the new settings:

- **Mode:** ramp (treads travel different distances), filled ramp (the same
  tread slope with material filling from each tread's starting position),
  lift (whole platform translates), or extend (whole platform expands to its
  destination). **Escalator Up** and **Escalator Down** keep a deployed slope
  and circulate its treads uphill or downhill instead.
- **Start / off offset** and **End / on offset:** values from -16 to +16 in half-block steps,
  measured from the original platform along the chosen travel axis. Up/down
  uses positive for up and negative for down. Use the sliders; valid edits apply
  immediately. For example, start `2`, end `-3` travels from two blocks up to
  three blocks down. Equal endpoints are allowed. Trigger polarity still decides
  which redstone signal selects the end position.
- **Axis:** side mounts offer X, Y and Z. Up/down mounts offer X or Z. X/Z use the existing horizontal platform
  layout. Y selects an upright panel, with tread cuts and the ramp profile
  running from its lowest row to its highest row.
- **Dir:** selects the heading on a horizontal axis. With Y selected, the
  controller’s active face sets the outward direction. Existing saved layouts
  and directions stay unchanged until edited.
- **Travel:** up/down or left/right. Left and right are relative to the selected
  ramp direction. A positive sideways offset goes right; a negative one goes left.
  Y layouts offer **out/in** instead of up/down: positive offsets move away from
  the controller and negative offsets move toward it. Keep that path clear,
  including the controller’s solid housing.
  The first ramp tread stays hinged; lift mode
  moves the whole platform sideways.
- **Filled ramp / extend** keep each starting surface and fill the space to
  its current position with the source block material. Retraction removes that
  fill. These modes do not deliberately carry standing entities.
- **Deploy when redstone is ON / OFF:** choose either signal polarity.
- **Speed:** fast, medium or slow. Medium is the previous fast speed;
  new fast takes half as long and moves at a constant rate. Slow takes twice
  as long as medium.
- **Tread px:** tread width along the ramp, choose **1, 2, 4, 8 or 16 pixels** (16 pixels =
  one block). Type an allowed value or use minus/plus to step through the choices;
  edits apply immediately. `1` is
  finest, `8` is half-block stairs, and `16` is a full-block step. This setting is
  disabled for lift and extend; filled ramp retains tread control. Existing stairs retain 8px treads; existing smooth
  ramps retain their actual 2px treads. A one-block ramp with a single 16px tread
  moves that entire tread because it has no separate hinge tread.

Travel is the absolute difference between the two offsets (up to 32 blocks).
Full-stroke time is `max(platform length, ceil(travel)) × 4 ticks` on fast,
`× 8 ticks` on medium, or `× 16 ticks` on slow. A full 32-block stroke takes
6.4 seconds on fast, 12.8 on medium, and 25.6 on slow. Reversing redstone mid-animation
keeps the current pose and takes only the remaining portion of the stroke.
Longer strokes check more space when deployment begins and stay active for more ticks.
The platform footprint remains capped at 128 source blocks; an idle controller does
not scan its travel path each tick.
Moving lifts and ramps carry standing entities; obstructed riders stop movement
and leave an error for the next signal edge or setting edit. Riders do not collide
with their own platform during transport, but foreign ceilings still stop them.
Vertical player transport uses support updates. Sideways travel uses server
position updates. Moving collision surfaces tolerate a
small difference between player and platform update times at block boundaries.

## Minecraft 1.21.1

Native Ramp Controllers use the same modes, scan/travel distinction, source
selection and editor definitions. Ordinary right-click and the Configurizer
open the dedicated editor. The Slab keeps its horizontal half-height body when
its active scan face points up or down.

Capture and return can show a pending status while their durable ownership
records finish. Keep the selected source and travel area loaded and clear.
Connected players, native dropped items and adult unsaddled pigs have native
recovery support. Move other actor roles off the platform before capture or
return. An unsupported action leaves its original owner intact and can be
retried after clearing the obstruction.

See [native saved-state recovery](../engineering/native-ramp-recovery.md) for the bounded cold
repair protocol, independent platform/actor saves and the distinction between
native saves and importing active Source 1.12 platforms.

## Escalators

Choose **Escalator Up** or **Escalator Down** in the same controller. The platform
forms a ramp at **Ramp height**, even with redstone off. Redstone controls only
tread circulation: switching it off freezes the steps and leaves a solid,
walkable staircase. Switching it on continues from the frozen positions.
**Trigger: redstone OFF** reverses the signal requirement. Physical redstone
and virtual channels both work.

Escalators use vertical travel with Linear, Curve In or Curve Out height profiles.
Start/off offset and sideways travel are disabled in these modes. Height 0
creates a horizontal walkway; the selected platform must be rectangular with at least two treads.
The existing 8×16-block selection limit and source material/slab rules apply.
Different programmable finishes are retained when Match textures is Off;
finishes travel with their source treads. Up and Down refer to physical height,
so a negative Ramp height reverses the horizontal direction of uphill travel.

| Example | Settings | Result |
| --- | --- | --- |
| Entrance escalator | 2 blocks wide × 4 long, height `3`, 8 px, Escalator Up, trigger ON | Redstone ON carries riders toward the raised end; OFF leaves the stairs extended. |
| Exit escalator | Same platform, Escalator Down | Riders travel from the raised end back toward the original platform level. |
| Descending passage | Height `-3`, Escalator Up | Riders travel back from the lower end toward the original level. |
| Normally running stairs | Escalator Up, trigger OFF | Movement runs without power and stops when power is applied. |

**Speed** sets both formation speed and the belt's horizontal speed:
Fast is 1 block/second, Medium is 0.5, and Slow is 0.25. Riders follow the
vertical slope as well. Standing players and other supported entities are
carried explicitly; walking and camera direction remain available, and jumping
or flying detaches a rider. Riders leave at the destination rather than wrapping
to the other end. Landing floors and side walls clip a rider's movement without
disabling the belt. A ceiling that blocks upward rider motion stops the escalator;
clear it and toggle the signal or edit a setting to retry.

Movement also requires a nonspectator player within **32 blocks** of the ramp.
A running escalator sleeps after every player is beyond **40 blocks**, avoiding
repeated switching at the boundary. A shared proximity check runs once per
second, so sleep/wake can take up to one second. Sleeping freezes the belt phase
and stops recurring controller block ticks, rider scans and motion packets.
Mobs and items alone do not keep it awake. The ramp stays extended, and player
proximity does not override an inactive redstone signal. No chunks are forced
loaded for operation.

The running belt keeps a fixed set of protected cells covering every tread
position, rather than replacing blocks each tick. These cells may include empty
space immediately around the moving steps; that clearance remains protected
while the escalator is stopped. Clients animate from a synchronized clock;
state changes synchronize the belt and occupied riders receive support updates.
The extended ramp and committed phase survive saving/loading, without catching
up missed rider movement after unloading. Removing the controller restores the
original platform. Changing settings uses the same guarded reset as other modes.

See the [uphill and downhill live animations](gallery/ramp-controller.md#escalators).

## Automatic selection and restoration

There is no connect/disconnect operation. Each deployment scans face-connected
blocks matching the type **and complete blockstate** of the block directly in
front, on that same horizontal layer. Different slab halves/material variants
remain separate. Maximum footprint: **8 blocks wide × 16 blocks long** (128 source
blocks), with **each endpoint within 16 blocks of the original position**. Matching blocks beyond those
bounds are ignored, not treated as an error. Selection grows from the arrow's
front block using a repeatable connected flood fill; sideways/backward growth
also counts toward these spans. Length follows the configured ramp direction;
width is perpendicular to it, independently of the controller’s selection arrow. Diagonal contact does not connect;
holes remain holes. Bounds are shown in the dialog. Previously deployed larger
platforms retain their saved blocks until restored; new deployments use these limits.

**Match textures** is On by default: programmable sources must also match their
effective face textures and slab side layout. Turn it Off to include different
finishes without mixing block types or slab halves. Each source retains its
own finish. Immersive Engineering regular and scaffold slabs are supported,
including their material and half settings. The option is saved and copied.

Before any mutation, the controller checks the whole selection and its
movement space. That space must be air, all involved chunks must be loaded,
and the travel must fit inside world height. Chests/machines with tile entities,
unbreakable blocks and non-cuboid shapes are excluded.

While moving, temporary cells protect only the occupied space and the next
animation step, supplying animated collision. Space behind the platform is
released immediately; at rest only the occupied cells remain locked. You can build
in the released travel space, including the old platform position. Movement checks
the next step while animating and stops safely if new construction blocks it.
Remove the obstruction and toggle redstone to retry. The platform blocks themselves
remain protected while deployed.

When the start offset is zero, completing retraction restores the exact original
blocks and removes every reservation. The restored platform can then be edited
normally; the next activation discovers the new footprint. A nonzero start offset
keeps the platform attached at that height, including while off; configuring it
initially positions it there immediately. Remove the controller
to restore immediately. All settings may change while deployed: the old platform
is reset before the new configuration is used. If its original position or a
rider's reset path is blocked, the reset is rejected and the saved blocks and old
settings are retained. A valid offset value is submitted as it is typed; blank or
out-of-range intermediate text is not submitted.

Validation errors persist in the dialog. A failed scan changes no blocks.
A partial installation rolls back from the saved journal. Unexpected foreign
blocks are never overwritten during recovery: if one displaced an original
source, that original is refunded at the controller. A setting edit retries the
current signal after an obstruction has been fixed. Ordinary neighboring block changes
do not cause repeated scans while the signal remains unchanged.

## Updates, persistence and rendering

Neither the controller nor its internal cells implement a ticking tile entity.
Neighbor/redstone events and configuration saves initiate movement. Scheduled
block updates exist only while deploying/retracting or running an awake escalator or for one-shot load recovery; idle
controllers do not poll. Chunk-load notifications recover orphan cells or
resume interrupted animations. Removal loads the bounded platform chunks so
restoration is complete.

The controller journal, source blockstates, configuration, last error and
timestamped animation survive saving/loading and synchronize to clients. The
renderer and collision use the same clipped geometry. Side-texture coordinates
stay attached to each moving segment, including where
it crosses a world-cell boundary. The checked-in twelve HD-2 face textures
(six on, six off) are packaged unchanged. The supplied cube models use standard lighting:
no brightness tint, emitted light, or extra arrow geometry is added.
Active appearance means the deployment target is active, including inverted
redstone operation.

## Tests

`./gradlew testRamps` exercises the production Java selection and motion math
across lengths, heights, modes, anchors, speed settings and reversals.
`testclient/test_viewscreen.sh` runs actual Forge-world tests for automatic
selection, both signal polarities, obstruction rollback, partial-install fault
injection, preserved source variants, automatic cleanup, persistence and lift
passengers, and captures the four mode/direction combinations and settings dialog.

For focused Windows validation and the four escalator recordings:

```powershell
python testclient/run_windows.py --focus ramps
python testclient/encode_animations.py testclient/render-run.RUN
```

The focused run exercises existing ramp contracts and escalator rider, redstone,
proximity, persistence and restoration behavior, then records only the four
escalator scenes. It does not regenerate the full gallery. `testRamps` also checks
continuous tread coverage and loop boundaries for every allowed tread size.

Horizontal escalators use height 0 and retain the Escalator Up/Down mode names: Up moves forward and Down moves backward relative to Ramp direction. Their original top texture scrolls with the belt; no extra stripes are drawn. Linear, Curve In and Curve Out use the same height-profile interpolation as ordinary ramps, with constant horizontal belt speed. At height 0 all three profiles are flat. Rider movement clips against landing floors and side walls; side contact holds the rider without disabling circulation. A blocked upward lift still stops to avoid pushing a rider through a ceiling. Walking against an uphill belt can step onto the fixed lower landing using normal player step height and head clearance.

**Forge 1.12.2.** An extended ramp stays extended when assembled into a ground vehicle. Its generated segments, source materials, collision and recovery data travel together. An escalator keeps its captured tread pose with the belt paused while in vehicle mode. Parking preserves the extended pose and resumes normal redstone operation. Cancelled assembly restores the exact original expanded geometry and recovery data.

**NeoForge 1.21.1.** Retract the ramp before assembling the vehicle. Assembly refuses an extended ramp so its generated blocks and stored source materials stay together in the world.

Dropped items are supported belt passengers. While supported, the belt cancels their sideways push-out drift and sends position updates to nearby tracking clients; items keep normal gravity, pickup and despawn behavior. Item transport adds tracking traffic only while items are being carried.

## Moat drawbridge

Build an upright source tower immediately in front of the controller, with its
bottom level beside the controller. Matching blocks may extend upward and
sideways to make a wider bridge. Choose Mode: Moat. Off retains that tower;
On moves all tread sections outward together into a conventional ramp. Each
source level becomes one horizontal row, starting directly in front of the
controller. It does not unfold one row at a time.

Start skews the stored sections toward or away from the controller. End sets
the deployed ramp height using exactly the ordinary Ramp tread profile. For
example, End -1 produces the same descending treads as an ordinary deployed
Ramp with End -1. Tread px cuts full source blocks vertically into 1, 2, 4, 8 or 16 pixel sections,
which become matching horizontal Ramp treads. Partial slab and stair cuboids
scale those sections to preserve both native endpoints.
Interpolation offers the same three spatial profiles as the ordinary ramp.

Full blocks, slabs, stairs and saved programmable finishes retain their native
solids, orientation and thickness at both endpoints. Top slabs
remain top slabs; stair facing and corner shapes remain unchanged. Sections
move simultaneously along curved paths, changing from vertical source cuts
into horizontal treads.
Source facing, slab halves and all source tile settings return exactly when the
mechanism is recovered.

Keep the actual tread paths and endpoints clear. Terrain, occupants, protected
blocks and unloaded chunks can prevent movement. Blocks directly underneath
the controller are outside the normal outward motion and may remain in place.
The solid controller stays in place as the anchor. At Start zero, switching off
restores ordinary editable source blocks; the next activation rescans their
current extent and settings. Nonzero Start retains controlled source sections
and their journal. Changing mode or removing the controller
restores the original upright source tower when its cells are clear. Carried
vehicles switch between checked endpoints on channel edges and check individual
tread paths against terrain and other components. Settled mechanisms do not scan
or animate while idle. Earlier flat-source and rigid vertical-source Moat journals retain their original
geometry until recovered; new captures use the upright tower layout.

An opening canopy and ramp can share a redstone channel. The canopy releases
helper cells that its fully open shell no longer occupies. The ramp waits for
that clearance before extending. On the opposite signal, the canopy waits for
the ramp to retract before reclaiming its closed footprint. A foreign solid
block still prevents closure or ramp movement; neither mechanism replaces it.

Full glass platforms support vanilla Glass and all Stained Glass colors. Retired Vandor cockpit glass migrates to the corresponding vanilla material. Source transparency and exact material/color survive deployment, copying, rotation and recovery. Glass panes, thin Programmable Glass panels and canopies keep their own geometry and are excluded from platform capture.

Vanilla stairs and Programmable Stairs are supported in ramp, filled ramp, lift, extend, both escalator directions and Moat modes. Captured stairs retain their facing, top/bottom half and inner/outer corner shape, with collision following the moving steps. Programmable finishes and source tile settings survive copying, vehicle rotation and recovery. Platform selection still requires matching source block states and, when enabled, matching finishes.


Use the Configurizer on any generated ramp or extension cell to open its owning
Ramp Controller. Reach is checked against the nearby platform component, so the
controller can be farther away on a large assembly. Normal edit permissions still
apply. Command removal of a controller wakes its surviving reservations and
restores their original blocks and tile data; replacement terrain is preserved.

Steel and aluminum full-height scaffolding from Immersive Engineering can also form ramp platforms, including all three patterns of each metal. Capture and recovery retain the original block variant. Fences and narrow posts are not full-width platforms.


## Upright source panels

1. Place a side-facing Ramp Controller beside a matching vertical panel, with
   its active face pointing into the panel. The seed may be in the middle;
   selection can grow above and below it, up to 16 blocks high and 8 wide.
2. Open the Ramp tab and select **Axis: Y**. Blocks through the panel’s depth
   are outside this selection plane.
3. Choose the mode. For a first test, use Ramp, Start `0`, End `3`, and 8 px
   treads. Power the controller to move successive vertical sections outward.
   Lift translates the panel together; Filled Ramp and Extend fill along the
   chosen horizontal travel direction. Escalators circulate sections along Y;
   Up/Down refer to Y travel regardless of the outward offset’s sign.
4. Remove power to return ordinary modes. Escalators retain their deployed
   profile and stop their belt. Moat keeps its existing upright tower and
   drawbridge unfolding behavior.

![Axis selector on the Ramp tab](images/ramp-axis-dialog.png)

![Deployed ramp made from an upright source panel](images/ramp-axis-vertical-panel.png)

Changing Axis restores the previous source blocks before capturing the new
layout. A blocked restoration retains the previous settings and recovery data;
clear the original source positions before retrying. The layout survives saves,
configured controller items, Duplifier settings and vehicle rotation.

## Analog deployment

Open the **Redstone** tab and select **Deployment: Analog (0-15)**. The strongest local or selected-channel signal determines the target deployment: 0 retracts, 15 fully deploys, and intermediate levels stop between the configured endpoints. The existing ON/OFF trigger option reverses this mapping. Changing the level while the ramp is already powered retargets its current pose smoothly. The deployment option, intermediate target and current pose survive saving and loading. Escalators retain their digital running control.

Generated ramp cells can support doors only when they provide a complete top face that stays in exactly the same position throughout the entire configured stroke. For example, the nearest row of a conventional ramp with full-block treads can provide this stationary landing. Narrow treads, moving rows, lifts, sideways travel and Moat sections do not acquire a door support merely because they are temporarily stopped.
