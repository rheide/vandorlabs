# Space doors and glass

The Space family is independent of the Detailed doors. The creative menu has one
Programmable Door item, initially set to Sliding Sideways. Its initial depth
follows the placement click and can be changed in the settings.
Shift-right-click either half to choose Rotating, Sliding Sideways, Sliding Up or Sliding Down,
the design, Small/Large texture size, framed/bare appearance, placement
position (Near, Middle, or Far), Trigger mode, and redstone channel. Door artwork uses a categorized thumbnail list with mouse-wheel and scrollbar navigation. Regular doors offer 22 native designs; large doors add eight Double Doors designs. Each design appears once, with its artwork size controlled separately. Each option change applies immediately,
including valid channel edits, like the programmable-screen selector. Done or
Escape closes the dialog; neither rolls back the live changes. Choices are saved in the
lower tile entity and synchronized by the server. Configuring a pair applies
to both leaves; a newly placed matching mate inherits the existing appearance.
The **Doors / Utility** group adds twelve full-leaf material choices: Blue, Green
and Warm Utility with their Modern variants, Factory, Industrial, Industrial Modern,
Reactor, Warehouse and Warehouse Modern. They work on ordinary and Large Doors
using the selected existing geometry, frame and motion. Dark, Slim and White Glass
designs are grouped under **Doors / Glass**. Saved artwork IDs and all thirty
geometry-design indices retain their previous meaning. Reactor artwork has a real octagonal opening with inner reveals; use the **Glass** tab to select its pane material and tint on ordinary and Large Doors.

![Utility Door artwork choices](texture-browser/collages/doors-utility.png)

The categorized list previews each design at its native aspect ratio. The
Hinges button toggles both fixed and moving hardware for
rotating doors without changing their leaf, pivot or frame. It is disabled for
sliding motion, preserving the last rotating choice. Existing doors default to
hinges on. This preference is saved, synchronized to paired leaves, inherited
by new mates and included in creative pick-block items. Trigger cycles through
Disabled, Redstone ON and Redstone OFF. Disabled preserves manual right-click
control and ignores redstone for opening. ON opens while signaled; OFF opens
while unsignaled. In either redstone mode, right-click does not toggle the door.
The selected mode applies immediately, including to paired leaves, and is
saved and copied with creative pick-block. Older doors default to Disabled.
A three-pixel Control Buttons pad sits on the inward face of a jamb,
between the hinge positions. It stays inside its own block at every door
position and opens this dialog when clicked without sneaking. Rotating doors
use the hinge jamb; sliding doors use the opposite jamb. A paired rotating
door has one pad on the visual-left outer jamb; a paired sliding door has one
on the visual-right outer jamb. A door with neighbors on both sides has no pad.
The dialog's Panel option offers Off, On and, for centered doors only, Both. The button sits
below Hinges and applies immediately to both leaves. Existing doors default
to Panel: On; the choice is saved and included in creative pick-block items.
Creative pick-block on either half copies all selector settings, including the
channel, into the item. Placement restores these settings before considering
neighbor inheritance; the placement click sets the initial Near/Middle/Far
depth. It does not copy coordinates, power or open state, or
reconfigure the neighbor. Ordinary unconfigured items still inherit a matching mate.
Vertical travel is 31/16
block: framed leaves retract one pixel beyond the inner frame edge, while bare
leaves preserve their one-pixel open-edge reveal. Sideways travel is 15/16 for
single framed leaves and 16/16 for paired framed leaves; bare leaves retain 15/16.
Frames remain fixed and glazed panes move with their leaf. The renderer's
bounds cover the full vertical travel; the tile still has no tick loop.
All motion modes offer Near / Middle / Far placement. Rotating art is edge-native and
sliding art is middle-native, so the renderer offsets the whole assembly,
including frame, hinge geometry and collision. Near and Far mirror the same
distance around Middle. Existing sliding-block saves migrate to Middle;
rotating saves retain their previous position. A middle-positioned open rotating leaf can naturally extend
beyond the back of the door block during its swing.

Fifteen designs are available: Observation, Airlock, Standard, Security, Reactor
Service, Viewport, Laboratory, Cargo, Ventilation, Cargo Lift, Blast Shield,
Glazed Hangar, Quarantine Seal, Reactor Barrier and Modular Shutter. Observation,
Viewport, Laboratory and Glazed Hangar retain their translucent windows.
Select Sliding Up for lift-style motion; selecting artwork does not
override the current motion setting. All designs also support rotating doors.
Modular Shutter uses the existing door/pair sizes, not arbitrary-sized assemblies.
Place matching motion types with
outer hinges to join them; the inner frame rails disappear. Breaking either
restores the standalone frame. The old Space Rotating Door and Space Sliding
Door IDs, plus the previous fixed-design IDs, remain registered but hidden from
creative to preserve old worlds and inventories. Existing
legacy doors remain fixed-design; use the unified Programmable Door for the selector.

Assets come from `scifi_industrial_door_pack_v2.zip`,
`scifi_industrial_door_expansion.zip` and `scifi_industrial_lift_doors.zip`.
Large artwork is the new-door default. The selectable Small and Large tiers
use 128×256 and 256×512 door leaves, respectively. The larger archived tier
is retained as a validation reference and is omitted from the standard runtime
JAR. Imported PNGs retain their native dimensions. Separate Double Doors
artwork is available only on the 3×3 Large Programmable Door. See the
[current door gallery](gallery/doors.md) for every design and size behavior.
Framed geometry crops UVs at the native texel density. It never rescales or
rewrites a PNG. Rails use nine-slice sampling of the supplied square frame.
Regular paired leaves share their selected design. The Large Programmable Door also supports dedicated Double Doors artwork.

The Large Programmable Door needs a clear 3×3 opening and three solid supports along one edge. Click the top of the middle support for an upright door. Click its side to place a horizontal door extending away from the support row. Click higher or lower on the side to choose the leaf's height within the opening. The open leaves and frame still collide, so leave room for them and keep moving arm payloads within the clear aperture.

Choose **Sliding Sideways** to move the left and right halves away from a
vertical seam. **Sliding Split** moves the upper and lower halves away from a
horizontal seam. **Sliding X** retracts four triangular panels toward the edges.
On Forge 1.12.2 and NeoForge 1.21.1, choose **Iris (Inset)** for an opening with four straight, solid diagonal corners, or **Iris (Full)** to open the corners too. **Blades** selects four through eight leaves. Each leaf stays on its own pivot and remains visible outside the open doorway. Each blade stops as soon as its outline clears the opening. Both variants close at their opening speed. Paired regular doors and joined Large Doors each share one shutter.

For other opening styles, choose **Frame → Corners → Diagonal** to use the same straight corner cuts. **Square** is the default. On a joined Large Door, the corners belong to the outer frame.

**Doors → Iris** offers Windowed, Hazard Shutter, Pressure Seal, Sensor Interlock and Observation Window finishes. Windowed plates have physical cutouts. An Iris door using a regular door finish keeps that artwork across its closed leaves.

![Iris on a paired Programmable Door and a Large Programmable Door: closed, opening and open](images/gallery/version-3.1/door-iris.png)

On a horizontal door these motions rotate with the opening.

Turn **Join** on in the Door tab of each module to form a larger opening.
Use a complete 1×2, 2×1, or 2×2 rectangle. Match the facing, mounting plane,
depth, motion, frame, panel mode, and activation setting. A joined group uses
the appearance of the module at its starting corner. Leave credential security
off for a shared group. Secure doors keep independent controls.

Place the first row on solid supports. To place the second row, sneak-place a
module against the matching edge of an opted-in door in the first row. Each
module still occupies its own nine cells. Turn Join off to operate it on its
own. With matching redstone activation, a signal at any member controls the
whole group. Forge vehicles use independent doors while assembled and restore
their Join settings when parked.

The client uses custom atlas sprites because vanilla 1.12 assumes non-animated
sprites are square. Native pixels occupy square atlas slots with edge padding;
UV accessors expose only the original rectangle. PNGs are never resized.
Glass mipmaps preserve low alpha instead of using vanilla's cutout threshold.
Texture reloads use the same loader.

Near-positioned rotating leaves occupy the player-facing block edge.
Hinges use the original thin-door hardware, with one pixel removed from the
frame-side mounting arm. The whole hinge and pivot move one pixel toward the
jamb: the shared pin axis is X=1/Z=11.24 (mirrored X=15 on the right), with
the door mount against the leaf's inner face at Z=12.24. Other hinge dimensions
are unchanged. The leaf is one rectangular cuboid, without a rebate.
Standalone framed leaves span the entire 14-pixel opening, with no free-edge
crop. A shallow relief inside the opposite jamb clears the swinging
corner instead. The jamb uses two closed cuboids: a rear pocket and a full-width
one-pixel-deep front stop. All six faces are retained, including exposed step
shoulders. The former sixteen-strip version omitted these shoulders and could
show the background when viewed obliquely from inside. Paired leaves still meet exactly at the
centre seam. Artwork is cropped at native density, never stretched.
Fixed mounts/pins stay stationary; the door mounts and sleeves rotate with the
leaf. Hinge cuboids are not stretched to the leaf depth. Hinges sit at heights
6/16 and 26/16 and are included
only when Rotating motion is selected.
Bare sliders travel 15/16 block, retaining a one-model-pixel reveal when open.
Door and Space Glass frames are now exactly 4/16 block deep (previously 4.45/16).
Rotating and sliding leaf bodies are uniformly 2/16 block deep, centered with
one pixel on either side. Rotating leaves occupy Z=12.24..14.24 inside
Z=11.24..15.24 frames; sliding leaves occupy Z=7..9 inside Z=6..10 frames, preserving the same
5.24/16 assembly offset for Near/Middle. With surface-mounted
hinges, the fully open rectangular leaf tip can project 3.76/16 beyond the
block's front edge; open collision bounds follow the actual slab rather than
trimming its geometry.
Their supplied one-model-pixel border width stays unchanged. Sliding models have no hinges.
Observation metal and glass use separate opaque/cutout and translucent passes.

Programmable Glass selects Small or Large detail, a glass finish, Mild / Normal / Strong / Opaque tint, and Bare / Framed edges in its settings menu. Programmable Diagonal Glass exposes the same tint and frame choices alongside its diagonal geometry controls.

Both glass blocks include the regular material catalog in the same list. For these materials, Mild, Normal and Strong use 35%, 65% and 85% opacity; Opaque is fully solid. Native glass finishes also offer the separate Opaque level, including Clear. Opaque panes render with solid geometry and write depth, including inside corners, joined T panels and porthole openings.

Non-glass materials also offer Tile/Stretch across matching joined panels. Porthole Wall, Diagonal Porthole and Porthole Block expose the same glass/material catalog and tint controls in a separate Glass tab; their Main and Side textures remain independent. See the [building gallery](gallery/building.md#selected-close-ups-and-glass) for joined material examples and layout rules.
The glass shade is selected independently for each size. The thick inside faces
use the former Observation Glass metal texture; the front and rear keep their
original finish. Framed diagonal glass has a closed one-pixel metal rim on both faces and along exposed top, bottom and side edges; connected edges share the outer perimeter. Bare hides the perimeter frame. Both frame and shimmer use the selected native tier. Mixed
tiers still connect, including inner corners and
both wall orientations. Its metal frame is solid-pass geometry. A non-ticking
tile draws the repeating glass in the translucent pass with the pack's faint
reflection alpha preserved and a separate selectable color overlay. Glass has a per-visible-block render call but no server ticks. Existing glass defaults to Normal tint, with both regular and diagonal glass Framed; saved explicit Bare choices remain Bare.
Doors reuse existing animation and channel handling; pairing examines only
immediate neighbors, with no world scans or added ticking logic.

`tools/import_space_doors.py <zip> --expansion <expansion.zip> --lift <lift.zip> --detail medium` refreshes all three source
sets and regenerates the selected runtime assets. Pack instructions are archived in
`docs/space-door-pack/`. `tools/test_space_doors.py [zip]` checks density,
frame seams, hinge separation and optionally exact texture byte preservation.
The ReproLab retains the legacy door galleries and an L-shaped glass fixture.
Offline checks cover all design/detail model references, constant-thickness
2px rectangular leaves centered in 4px frames, full-width singles, shortened hinge mounts and surface
contact, six closed faces on every jamb cuboid, sealed paired seams and jamb clearance at every
integer angle. Live checks exercise default
placement, saved settings and 2,880 upper/lower pick-and-place combinations,
including both hinge choices and precedence over a differently configured
adjacent door. Mixed glass tiers are checked in both wall orientations; live
fixtures cover Small/Large artwork, hinges on/off and the current door dialog. Four live
inside-frame screenshots look sideways at both jambs from both depth edges.
A magenta backing wall makes missing faces visible; the pixel check rejects any
backing pixels between the jamb edges across every interior scanline (excluding
two silhouette pixels for antialiasing), and checks the backing is present
outside it. The catalog gallery checks rendering; the focused dialog suite also exercises GUI controls and server synchronization.
Dynmap reads the saved material and uses the authored Standard motion frame/leaf geometry for ordinary Programmable Doors, including facing, depth and open endpoints. Large Programmable Doors retain a clipped geometry overview with the selected finish. Moving interpolation and joined texture layouts remain in-game features. Rerender existing map tiles after upgrading.

The supplied medium/high `double_frame_metal.png` has damaged opaque outer
pixels, consistent with previously transparent RGB data exposed by an alpha
conversion. This is present in the ZIP, not introduced by this importer. The
medium outermost row includes pure cyan, green, red and black pixels at alpha
255; high detail has a wider damaged gutter. No original conversion script was
found, so its exact origin cannot be proven. Interior cyan glow is also present,
but the frame geometry does not sample that opening.

`SpaceFramePixels` extends intact steel into the outer 1 source-pixel gutter of
medium and 8-source-pixel gutter of high, before mipmap generation. It copies
both RGB and alpha, never just forces opacity. The small texture and all pixels
inside these gutters remain unchanged. Both doors and Space Glass use this
corrected atlas sprite. CRC checks scope the repair to the exact supplied images,
leaving resource-pack replacements untouched. Original PNGs are retained
byte-for-byte. `testSpaceFramePixels` verifies recognition, every repaired pixel,
unchanged interiors and resource-pack overrides against the actual source PNGs.
There is no per-frame/tick repair cost; it runs only on texture loading/reloading.

An earlier, separate importer artifact came from sampling the hinge atlas on
extruded frame sides. Those sides now sample the frame material.

**Slim Glass** adds a slim metal perimeter and central strut around two clear
openings. It is available for regular and large doors at both supported
resolutions, with the existing glass reflection pane behind the supplied
cutout artwork.
Its two openings have opaque inner reveal surfaces through the leaf depth,
following the supplied perimeter and central strut. Interior frame finishes
also apply to these surfaces.

White Glass, Dark Glass and Slim Glass have a separate **Glass** tab on both
regular and Large doors. Select a native glass shade or a general material,
then choose Mild, Normal, Strong or Opaque tint. General materials also offer
Fit/Tile/Stretch mapping. **Original** restores the design's supplied pane.
The finish is saved on configured items and can be copied with the Duplifier's
Door Glass option. Front and Interior frame finishes remain independent;
ordinary square materials tile at world-sized pixels on both door sizes.

## Card security

Security appears below Channels in the Programmable Door dialog. **Off** preserves the ordinary panel, manual operation and trigger behavior. The other four choices replace the panel with a Access Card reader and take precedence over ordinary manual and redstone opening:

| Security behavior | Door behavior |
| --- | --- |
| Stay Inserted | An accepted card holds the door open until removed. |
| Stay Inserted: Pulse | Insertion opens for five seconds and keeps the card inserted. |
| Return After Open: Toggle | The scan opens the door and returns the card after one second; another accepted scan at either panel closes it. |
| Return After Open: Pulse | The scan opens for five seconds and returns the card after one second. |

![Door with a retained security card](images/gallery/version-2.3/door-security-stay-inserted.gif)

![Door scanning and returning a security card](images/gallery/version-2.3/door-security-pulse-return.gif)

Leave the company sample slot empty for **Any card**, or click the slot and drag one company-specific Access Card from your inventory into the sample picker. The filter copies one card without consuming it. Right-click the slot, or click **Any card**, to clear the company restriction. A disallowed card stays in the player's hand and briefly flashes an amber X on the reader. Older multi-company filters narrow to the first selected company; a saved Any Card filter continues to accept every card.

Right-click anywhere on a secured door leaf with an accepted card to insert it into the reader on that side, including any cell of a large door. Click the panel with an empty hand to remove a retained card. Centered doors can use **Panel: Both**; each reader holds its own physical item, and either side can operate the shared door state. Non-centered doors offer Off or On only.

The company filter, behavior and panel arrangement are saved and copied with configured items; inserted cards are never duplicated by pick-block. A card awaiting return is retained safely while its owner is offline or has no inventory space. See [Access Card and Data Chip Mounts](data-mounts.md) for the shared reader behavior.

## Water on either side

Use a fluid bucket on either face to fill that side of a Programmable Door; its two halves share the contents. Water on one side, including adjacent world water, fills the passage when the door opens. Closing clears the temporary fill on the dry side and retains the original contents. Water originally present on both sides remains on both sides. This also works for Programmable Trapdoor and Programmable Diagonal Trapdoor. See [contained fluids](matter-and-storage.md#doors-and-trapdoors).

An open Programmable Door with stored water on just one side continuously supplies water into the dry side. The outlet feeds ordinary vanilla spreading while the door stays open and wet. Closing, draining or removing the door releases its outlet to drain naturally; existing independent water sources are preserved. Saved door compartments remain independent. Both-wet doors, lava, trapdoors and other waterlogged blocks do not create outlets.

Frame front and interior finishes are independently selectable in the Frame page. See [frame finishes and programmable displays](frames-and-displays.md) for layout and migration behavior.

## Rendering cost

Large doors draw two moving leaves from one assembly renderer. Their nine
member tiles do not each draw a complete door. A normal single door uses two
tiles; paired normal doors use four. Large White/Dark/Slim glass doors retain
the same authored per-leaf pane/reveal counts as their normal versions, with
a differently sized outer frame. A square material tiled across a larger
surface can add quads at world-unit boundaries; this preserves pixel size.

The material lookup path now reuses registered block IDs, primitive metadata
indices and the most recent exact frame configuration. In a warmed isolated
client, 10,000 repeated model/frame lookups allocated 2,080,000 bytes before
and zero after the change. Median lookup time changed from 0.710 to 0.087 ms;
this measures that lookup loop, rather than complete door rendering or FPS.
Frame and glazing model caches have bounded retained-byte budgets and reset
with resource reloads. Optional shader/OptiFine paths still use their compatible
rendering route. Slim Glass adds opaque reveal faces around its two cutouts,
so it has more leaf geometry than White/Dark Glass.

Measurement data: [lookup before](../engineering/performance/door-materials/lookup-before.csv),
[lookup after](../engineering/performance/door-materials/lookup-after.csv),
[per-leaf geometry](../engineering/performance/door-materials/geometry.csv).

Custom block artwork mirrors horizontally across opposite leaves of double Programmable Doors and Large Programmable Doors, including tiled layouts and X-split panels. Single doors keep their existing texture orientation.

Right-clicking a secured door also searches your inventory for an accepted Access Card when the reader is empty. One matching card is inserted, preserving its name and data, without changing your selected hotbar item. The reader uses the configured stay-inserted, pulse or return behavior. Wrong-company cards remain in your inventory. Empty-hand interaction with an occupied reader still removes its card.

Programmable Doors and Large Programmable Doors follow the same loaded-chunk and view-frustum render range as Programmable Walls, as do Programmable Glass and Portholes.

## Company door artwork

Open the Door texture picker and expand **Doors**, then the company folder. **Pinnacle**, **Ashiro-Mai**, **Paladyne**, **Vektor**, **Seyr** and **Vandor** each offer **Standard**, **Security** and **Light**. These are artwork choices; selecting Security artwork does not enable card security. Light designs retain transparent window openings. The complete 1:2 artwork fits a normal leaf and also works on Large Programmable Doors.

See the [texture browser](https://htmlpreview.github.io/?https://github.com/rheide/vandorlabs/blob/master/docs/texture-browser/index.html) for all eighteen designs.
