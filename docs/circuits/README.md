# Building redstone circuits

**Vandor Labs · Forge 1.12.2**

Start with a lever and a lamp. Then give the same board eight inputs, connect a distant switch and reuse two finished boards inside a third. Everything fits on one 16 × 16 grid.

![A printed Circuit plugged into a Multiplexer](multiplexer.png)

*The gold leads meet along the violet edge. The white dot on the black chip marks the pin 1 end.*

## 1. Make a corner wire

Build the [Circuit Builder](../multiblocks/circuit-builder/README.md) and supply power. Stand facing the console. Count columns from the left and rows from the top, starting at 1.

1. Open **Design**. Name the board **Corner**. Set **Top** to **Input** and **Right** to **Output**. Left-click to cycle forward, right-click to go back.
2. Hold redstone dust. Right-click each cell in column 9 from row 1 down to row 8. Continue across row 8 to column 16. Click an occupied cell again to erase it.
3. Right-click the tiny Push Button above the grid. The wire should light up and the lamp beside the right contact should glow amber. Click again to release.
4. Insert one Programmable Matter Ingot. Start printing on **Production**. Allow 8,000 RF and 10 seconds at 40 RF/t. Take **Corner** from Output.

```text
           Top input
              ↓
      1234567890123456
    1 ........#.......
    2 ........#.......
    3 ........#.......
    4 ........#.......     #  redstone dust
    5 ........#.......     .  empty cell
    6 ........#.......
    7 ........#.......
    8 ........######## → Right output
    9–16 leave empty
```

Place Corner on a floor, clicking near the north edge of the mounting face. Connect a powered lever at the north edge and put a redstone lamp directly east. The lamp follows the lever. The printed Circuit uses no RF.

**Why is the output weak?** The first dust cell receives 15. Each step loses one, so the last cell has 1. A repeater facing away from the output restores 15 for a longer line. Use a comparator when the exact strength matters.

## 2. Give one edge eight pins

Change **Top** to **Multiplexed** on the same design. Eight violet contacts replace the shared center pair. Try the fifth button from the left. It reaches column 9, so Corner still works. Button 4 should leave the output dark. Print this version as **Corner 8**.

![Design tab with Right set to Multiplexed](../multiblocks/circuit-builder/port-dialog.png)

| Edge mode | What connects |
| --- | --- |
| Input, cyan | One vanilla signal enters through the two center cells. |
| Output, amber | The stronger of the two center cells drives the outside wire. |
| Both, red | The ordinary contact can send and receive. |
| Multiplexed, violet | Eight independent strengths from 0 to 15. Each pin has its own cell. |

Each multiplexed edge counts from 1 to 8. All four together give you 32 pins.

```text
               Top
           1 2 3 … 8
        8 ┌─────────┐ 1
        ⋮ │         │ 2
   Left 3 │         │ 3 Right
        2 │         │ ⋮
        1 └─────────┘ 8
           8 … 3 2 1
              Bottom
```

Count **clockwise** around the face. Top runs left to right, Right runs down, Bottom runs right to left and Left runs up. Starting at the corner, use cells 1, 3, 5, 7, 9, 11, 13 and 15 in that direction. Leave a gap between parallel dust lines. Dust that touches inside the design joins just as it does outside.

## 3. Connect vanilla redstone

Craft a **Multiplexer** with three gold nuggets across the top, a Redstone Receiver Block between two Redstone Transmitter Blocks in the middle and three Industrial Alloy Ingots along the bottom.

Place it immediately north of Corner 8 on the same floor. Its contacts should face the Circuit. Right-click it or use the Configurizer. Look for **Linked**. If necessary, cycle **Circuit** to **south**.

![Multiplexer connections and live strengths](dialog.png)

*This example faces west and sends 15 from pin 5 to channel 8931. For the lever test below, change pin 5 to Back.*

1. On row **5**, cycle **Off** to **Back**. The letter in parentheses shows the world direction. Back is opposite the connector.
2. Put the lever on the floor north of the Multiplexer. Flip it. **Live** should change between 0 and 15 and the lamp should follow.
3. Choose **Left** and **Right** on two other rows for two more independent wires. A side can feed several pins. Only pins wired inside Corner 8 affect its lamp.

**Test** sends 15 for one second, including to a real output channel. The Builder buttons run an isolated copy and are safe for bench tests.

## 4. Bring in signals from farther away

A **channel** is a numbered wireless connection. A **pin** is a physical contact on the board. Pin 5 can listen to any channel.

- Wire a lever into the marked input of a Redstone Transmitter Block. Set it to **Analog**, channel **105**, within 16 blocks of the Multiplexer.
- Change row 5 to **Channel in** and enter **105**. Click **Done**. Flip the remote lever and check the lamp.
- For eight remote lines, use eight transmitters on 101 through 108. Set pin 1 to **Channel in**, enter **101** and click **Auto-number**. Wired rows keep their assignments. **Reverse** swaps the order of all eight rows, including their labels.

To send a signal back out, put a redstone block on a spare violet contact in a new design and print it. Choose **Channel out** on that pin, enter **201** and set a Redstone Receiver Block to 201. Connect the receiver's output face to a lamp. **Range** controls all outgoing pins on this Multiplexer.

Use different numbers for independent signals. Channel 0 is disconnected. The strongest source in range wins. Keep both ends loaded in the same dimension. See [channel range and controls](../redstone-transmitters.md).

## 5. Nest two Circuits

Two adjacent violet edges connect **pin 1 to pin 1**, through pin 8. The same rule works on the floor, on a wall, on the ceiling and inside a larger design. Both boards must face out from the same surface. No Multiplexer is needed between them.

Try this pair on fresh grids. Save any design you want to keep with **Write chip** first.

1. **Source** — set Right to Multiplexed. Put a redstone block in column 16, row 9. That is right pin 5. Print it.
2. **Reader** — set Left to Multiplexed and Top to Output. Lay dust across row 8 from column 1 to column 8, then up column 8 to row 1. Left pin 5 now feeds the top contact. Print it.
3. **Parent** — face the console while placing each finished Circuit on a fresh board. Put Source in column 7, row 1 and Reader in column 8, row 1. Their violet edges meet. Set Top to Output and print.

Place Parent and put a lamp against its top edge. It should light. Each child occupies one cell. The first layer of chips stands above the board, and deeper layers appear in the artwork.

## Quick checks

- **No link** — check the facing, the shared mounting surface and the violet edge. A regular edge takes one vanilla signal.
- **Live changes but the lamp stays dark** — test that exact pin on the Builder. Check the direction of repeaters and count the dust steps.
- **A wire stays on** — look for touching dust or a channel feeding its own input. Use a repeater to enforce one-way travel.
- **The preview differs from the print** — bench tests run basic redstone and nested wiring. Test wireless devices, inventories and other machinery on a placed Circuit.
