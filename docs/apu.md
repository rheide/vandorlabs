# APU (Auxiliary Power Unit)

The APU burns fuel to make RF for a vehicle on Forge 1.12.2 and NeoForge 1.21.1. One APU runs a Survey Dish or
Sentinel Array with spare power to recharge the craft's Battery Modules.

![APU and its Generator tab](images/gallery/version-3.1/apu.png)

## Place and fuel it

The fan faces you when you place it. The exhaust is at the back, the **Fluid Port In** is on the left side seen
from the fan, and the bottom delivers RF.

Feed the Fluid Port In with any Maxwell Drive fuel registered by your installed mods. Examples include Thermal
Refined Fuel, Ethanol, MrCrayfish's Fuelium and Rocket Fuel. Use a Fluid Port or a compatible fluid pipe. The
port shows its blue On artwork while a pipe, port or tank faces it. The APU holds **4,000 mB** of one fuel.

## Power

The APU turns **1 mB of fuel into 400 RF**. It keeps a **20,000 RF** buffer topped up at up to 120 RF per tick
and delivers up to **80 RF per tick**. A full tank lasts about 17 minutes at full output. It burns fuel only while
its buffer has room.

- **On a vehicle** (Taxi, Hover and Flight) no cables are needed. Running APUs power carried Survey Dishes and
  Sentinel Arrays before the Module Rack's Battery Modules do, and put their spare output into those Battery
  Modules. See [Module Rack](module-rack.md#battery-module).
- **Placed**, it delivers RF from its bottom face into whatever accepts it there: a Power Port set to Input on its
  top face, a Battery Block, or an RF cable.

## Dialog

Right-click the APU, or use the Configurizer, to open its dialog.

**Generator** shows whether the Fluid Port In is connected, the fuel and RF stored, and whether it is running.
**Run** chooses **Always**, **Redstone ON**, **Redstone OFF** or **Off**; left-click selects the next mode and
right-click the previous one.

**Redstone** has three channel lists:

- **Activation channels**: the channels that Redstone ON and Redstone OFF follow. Leave it blank to use adjacent
  redstone instead.
- **Transmit RF level on**: sends the buffer level, 0 to 15.
- **Transmit fuel level on**: sends the tank level, 0 to 15.

Both levels are transmitted from placed and carried APUs.

## Crafting

Iron Ingots in the corners, a Bucket at the top centre, Furnaces at the middle left and right, a Programmable
Matter Ingot in the centre and a Redstone Block at the bottom centre.

The front fan animates while the APU runs and stops when generation switches off. The Fluid Port In indicator operates independently.
