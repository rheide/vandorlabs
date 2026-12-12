# Robot Arm

The Robot Arm is an industrial manipulator with a swivelling pedestal, adjustable articulated links and a narrow gripper. Place the block against a floor, wall or ceiling. The clicked face determines the mounting plane.

![Robot Arm holding a chest after an Alignifier drag](images/robot-arm/carrying.png)

Hold Use with the Alignifier on any part of the arm. Look around to lift and swing the gripper, or walk toward and away from the arm to change its depth. Release Use to leave it in place. Rigid links keep their lengths. Actuators can shorten as the gripper approaches the base.

Use the Configurizer on the arm, or right-click its pedestal with an empty hand, to open **Robot Arm**. Empty-hand sneak-right-click also works anywhere on the arm. Choose **1–4 articulation points** between the shoulder and wrist. The **Arm length** slider sets their combined reach from **1–4 blocks** in quarter-block steps. The default has one elbow and 1.25 blocks of reach. Reducing the length brings an out-of-reach gripper inward with its attachment.

The **Base swivel** slider rotates the arm around its mounting face. **Shoulder** tilts the first link. Click the numbered button beside each elbow to choose its motion. Right-click cycles backwards. Existing arms use Circular joints. The Alignifier can still reposition a hand-posed gripper. Changing the number of elbows fits a new chain to the current target.

- **Circular** bends in one plane from −180° to +180°.
- **Actuator** keeps the next link straight. **Stroke** ranges from half length at 0% to full length at 100%.
- **Ball joint** adds up to 90° of sideways **Swing** in either direction to the usual bend.

![Robot Arm with a linear actuator, a ball joint and two circular elbows](images/robot-arm/joints.png)

**Payload yaw**, **Payload pitch** and **Payload roll** rotate the held block or item about its center. The angles remain set when you drag the arm or swap the attachment.

**Foundry** uses orange steel links, pin joints and an exposed pushrod. **Prism** has paired graphite rails, pearl collars and cyan bearings. **Cyber** uses slate and charcoal shells, a muted violet spine and blue-grey pins. Left-click a choice to advance and right-click to go back.

![Four-point Prism Robot Arm at four blocks of reach](images/robot-arm/prism.png)

![Manually posed Cyber arm carrying a chest at an angle](images/robot-arm/cyber.png)

Right-click the arm with a block or item to put one in the gripper. Empty-hand right-click on the gripper takes it back. The arm stores the original stack metadata and item data, including custom names and filled containers. Breaking the arm drops the attachment. Attached blocks travel as held items.

Craft a Robot Arm with four Industrial Alloy Ingots, Iron Bars, Shears and a Piston. In the crafting grid put Iron Bars and Shears in the top middle and top right, one ingot and the Piston in the middle and middle right, and three ingots across the bottom.


## Redstone poses

1. In **Manual**, choose the number and types of joints first. Changing either clears both saved poses.
2. Pose the arm using the sliders or Alignifier. Open **Redstone** and click **Save Start**.
3. Move the arm to its second position and click **Save End**. Both poses include payload orientation. Use **Recall Start** or **Recall End** to check them.
4. Choose **Redstone ON** or **Redstone OFF**. **Digital (on/off)** switches between the two poses. Click **Deployment** to select **Analog (0-15)**. The strongest local signal or receive channel sets the position.
5. With Redstone ON, level 0 selects Start, level 15 selects End and level 5 moves each joint a third of the way. Redstone OFF reverses this mapping. The gripper follows the combined motion of the joints. Return to Manual to edit or drag the arm.

![Robot Arm Redstone controls](images/robot-arm/redstone.png)
