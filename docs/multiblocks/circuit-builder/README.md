# Circuit Builder

The Forge 1.12.2 Circuit Builder prints one 16 × 16 circuit from a Programmable Matter Ingot. Its frame measures **3 wide × 3 deep × 2 high** and uses **11 Programmable Matter Blocks** and one Circuit Builder Core.

## 1. Build the base

Place the Core facing you in a corner of a solid 3 × 3 floor. Fill the eight remaining floor positions with Programmable Matter Blocks. Print the Core in a Synthesis Tower with a Master Catalog Chip, one Programmable Matter Block and 16,000 RF. The Core is also available in Creative and in the crafting table. Put redstone dust in the four corners, comparators above and below the central Programmable Matter Block, and Programmable Matter Ingots on its left and right.

![Core and eight frame blocks in the bottom layer](step-1.png)

## 2. Start the console row

Choose the edge you want the console to occupy. Place a Programmable Matter Block on the floor at one end of that edge.

![First upright block of the console row](step-2.png)

## 3. Complete the row

Place two more blocks beside it to make a single straight row of three. Leave the other six positions above the floor empty so you can stand on the deck.

![Completed three-block console row](step-3.png)

## 4. Assemble and edit

Right-click the Core to form the workbench. Stand on the deck and aim at the green grid. Its 16 × 16 cells span **1½ × 1½ blocks**. Right-click an empty cell with a block to copy it there. Right-click an occupied cell with an empty hand or a building block to erase it. To mount a redstone torch, aim the torch at the vertical face of the miniature support and right-click. The torch occupies the neighboring cell. The held sample stays in your hotbar.

An already assembled full-rim builder gains the new board and walkable deck. Dismantling it restores its original frame blocks. Remove the five surplus upper blocks before reassembling.

![Assembled workbench and its four centered contacts](step-4.png)

- Redstone dust, repeaters and comparators can go directly from your hotbar onto the board. Sneak-right-click a fitted repeater with another repeater to change its delay, or a comparator with a comparator to switch modes. Use the same gesture to cycle a hopper, dispenser, observer or piston through its facings.
- Place directional components while facing the desired direction. You can also sneak-right-click an empty cell beside a support to fit a wall torch.
- To configure a Vandor Redstone Transmitter Block or Receiver Block, hold a configured handheld Redstone Transmitter in your off hand when adding the block. Its channel selection and transmitter range are copied into the design. The face you look toward becomes the wired port.
- To preload an internal hopper, dropper, dispenser or chest, put a sample stack in your off hand while adding the container. The copy stays inside the simulated circuit.
- Use a previously printed Circuit as a component to nest its design. Its four ports connect to the neighboring cells, and its face occupies one 8 × 8 tile in the finished artwork.

![Components occupying individual pixels in the workbench](pixels.png)

## Save and print

The center of the rear face holds the chip mount between the item and RF ports. Use it to insert a blank unbranded Data Chip or a Circuit Design Chip. Open the machine's Production dialog and choose **Write chip** to save the board or **Read chip** to restore a saved board. An empty board can be saved. The chip is optional for printing.

![Rear chip mount between the item port and the RF port](rear-ports.png)

Insert one Programmable Matter Ingot and supply **8,000 RF**. At 20 RF per tick the print takes at least 20 seconds. Rear-right and underside power connections accept RF. The rear-left item port takes input from the back and provides output at the side or underneath. The dialog shows **Powered** while the port receives RF. An idle builder samples its supply with 1 RF per second. Fluxducts can stay in place when the frame is dismantled and reformed. Any Battery Modules in a builder from an earlier test build drop at its Core. The etching head follows the components in alternating rows and checks each contact at the end. Its position follows the RF spent. Take the finished plate from Output.

![Etching head scanning the circuit during a powered print](etch.png)

## Place and connect

Place the plate against the floor, ceiling or a wall. The edge of the mounting face nearest your click becomes the top of the design. A click near the center uses your look direction.

The middle two cells of each side form its redstone contact (cells 8 and 9 when counting from 1). Open the Circuit Builder’s **Redstone** tab to set each edge. **Input** is cyan, **Output** is amber, and **Both** is red. Top, Right, Bottom and Left are relative to the printed design. Each pair of contacts shares one analog input and the stronger output on that edge. The settings travel with the chip, printed item and nested design. Connect dust or directional redstone to the corresponding side. Empty-hand right-click on a fitted manual control operates it. Pistons, inventories and dispensed entities operate inside the plate. Wireless components use the channel network at the plate's location. The placed plate needs no RF.

![Redstone tab with separate settings for the four contacts](port-dialog.png)

![A placed Circuit with its component colors retained on the face](plate.png)

A configured Battery or Hexagonal Fuel Tank can report its stored amount over a wired edge or its configured wireless channel. The builder copies the settings and contents carried by the held block item. A Programmable Screen can also carry its configured redstone controls. Aim at a row on an upward-facing miniature screen to operate it.

The plate saves its running state with the chunk. The fabricated item and a saved chip carry the construction design for a fresh instance. Dust-only boards compile their paths and attenuation when placed. Timed boards retain component delays and torch burnout.

The simulation runs in one layer. Server commands and machines that require a physical vehicle or an assembled manufacturing frame have no host to operate on inside the plate.
