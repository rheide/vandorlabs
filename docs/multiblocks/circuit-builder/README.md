# Circuit Builder

The Forge 1.12.2 Circuit Builder prints one 16 × 16 circuit from a Programmable Matter Ingot. Its frame measures **3 wide × 3 deep × 2 high** and uses **16 Programmable Matter Blocks** and one Circuit Builder Core.

## 1. Build the base

Place the Core facing you in a corner of a solid 3 × 3 floor. Fill the eight remaining floor positions with Programmable Matter Blocks. Print the Core in a Synthesis Tower with a Master Catalog Chip, one Programmable Matter Block and 16,000 RF. The Core is also available in Creative and in the crafting table. Put redstone dust in the four corners, comparators above and below the central Programmable Matter Block, and Programmable Matter Ingots on its left and right.

![Core and eight frame blocks in the bottom layer](step-1.png)

## 2. Add four corner posts

Put one frame block above each corner of the floor.

![Four posts above the base](step-2.png)

## 3. Finish the upper rim

Join the posts with four more frame blocks. Leave the center of this upper layer open.

![Completed upper rim with an empty center](step-3.png)

## 4. Assemble and lay out the board

Right-click the Core to form the workbench. Aim down into the red square. Right-click a pixel with the block you want to copy. A full cube occupies one sixteenth of a block in each direction. Your held sample stays in your hand. Empty-hand right-click removes the component at that pixel.

![Assembled board with four red input and output edges](step-4.png)

- Use redstone dust, repeaters and comparators directly from your hotbar. Repeatedly click a fitted repeater with a repeater to change its delay. Do the same with a comparator to switch modes. Click a hopper, dispenser, observer or piston again with its block to cycle the facing.
- Place directional components while facing the desired direction. Sneak while placing a redstone torch to mount it against a horizontal support in the design.
- To configure a Vandor Redstone Transmitter Block or Receiver Block, hold a configured handheld Redstone Transmitter in your off hand when adding the block. Its channel selection and transmitter range are copied into the design. The face you look toward becomes the wired port.
- To preload an internal hopper, dropper, dispenser or chest, put a sample stack in your off hand while adding the container. The copy stays inside the simulated circuit.
- Use a previously printed Circuit as a component to nest its design. Its four ports connect to the neighboring cells, and its face occupies one 8 × 8 tile in the finished artwork.

![Components occupying individual pixels in the workbench](pixels.png)

## Save and print

Use the chip mount to insert a blank unbranded Data Chip or a Circuit Design Chip. Open the machine's Production dialog and choose **Write chip** to save the board or **Read chip** to restore a saved board. An empty board can be saved. The chip is optional for printing.

Insert one Programmable Matter Ingot and supply **8,000 RF**. At 20 RF per tick the print takes at least 20 seconds. Rear-right and underside power connections accept RF. The rear-left item port takes input from the back and provides output at the side or underneath. The shared four-bay battery rack also powers prints. Take the plate from Output.

## Place and connect

Place the plate against the floor, ceiling or a wall. The edge of the mounting face nearest your click becomes the top of the design. A click near the center uses your look direction.

Each edge shares one analog signal among its border cells. An output uses the strongest signal that reaches that edge. Connect dust or directional redstone to the corresponding side. Empty-hand right-click on a fitted manual control operates it. Pistons, inventories and dispensed entities operate inside the plate. Wireless components use the channel network at the plate's location. The placed plate needs no RF.

![A placed Circuit with its component colors retained on the face](plate.png)

A configured Battery or Hexagonal Fuel Tank can report its stored amount over a wired edge or its configured wireless channel. The builder copies the settings and contents carried by the held block item. A Programmable Screen can also carry its configured redstone controls. Aim at a row on an upward-facing miniature screen to operate it.

The plate saves its running state with the chunk. The fabricated item and a saved chip carry the construction design for a fresh instance. Dust-only boards compile their paths and attenuation when placed. Timed boards retain component delays and torch burnout.

The simulation runs in one layer. Server commands and machines that require a physical vehicle or an assembled manufacturing frame have no host to operate on inside the plate.
