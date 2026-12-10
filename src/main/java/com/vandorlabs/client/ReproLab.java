package com.vandorlabs.client;

import com.vandorlabs.VandorLabs;
import com.vandorlabs.blocks.BlockAnimatedScreenSelector;
import com.vandorlabs.blocks.BlockVandorDirectional;
import com.vandorlabs.blocks.BlockVandorDoor;
import com.vandorlabs.blocks.BlockBridgeChair;
import com.vandorlabs.blocks.ModBlocks;
import com.vandorlabs.tiles.TileEntityAnimatedScreenSelector;
import com.vandorlabs.tiles.TileEntitySpaceDoor;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldType;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Headless rendering lab for Vandor Labs (enabled ONLY by the system property
 * {@code vandorlabs.reprolab}, set by testclient/run.sh).
 * <p>
 * Boots an integrated superflat world, builds a floating stone platform,
 * places all programmable-display shapes, an {@code engineering_screen}
 * control, and an animated door at known coordinates; runs state contracts;
 * captures deterministic views; writes a manifest; and shuts down. The
 * pixel-analysis script verifies housing, every animation/input option,
 * six-way wedge placement, and intermediate door motion.
 */
@SideOnly(Side.CLIENT)
public class ReproLab {
    private static boolean gpuReported;

    /** Platform sits one block below the test blocks. */
    private static final int Y = 21;
    private static final BlockPos PLATFORM0 = new BlockPos(-10, Y - 1, -10);
    private static final BlockPos PLATFORM1 = new BlockPos(10, Y - 1, 10);

    private static final BlockPos SELECTOR = new BlockPos(0, Y, 0);
    private static final BlockPos CONTROL = new BlockPos(5, Y, 0);
    private static final BlockPos CONSOLE = new BlockPos(-5, Y, 0);
    private static final BlockPos DIAGONAL = new BlockPos(0, Y, 5);
    private static final BlockPos DIAGONAL_UP = new BlockPos(-5, Y, 5);
    private static final BlockPos DIAGONAL_DOWN = new BlockPos(5, Y, 5);
    private static final BlockPos WALL_DISPLAY = new BlockPos(-2, Y + 10, 2);
    private static final BlockPos WIDE_LEFT = new BlockPos(-9, Y, 7);
    private static final BlockPos WIDE_RIGHT = new BlockPos(-8, Y, 7);
    private static final BlockPos INPUT_WALL = new BlockPos(-8, Y, 2);
    private static final BlockPos INPUT_KEYBOARD = new BlockPos(-6, Y, 2);
    private static final BlockPos HALF_CONSOLE = new BlockPos(8, Y, 2);
    private static final BlockPos CRUISER_GRID = new BlockPos(2, Y + 2, 8);
    private static final BlockPos FULL_INPUT_WALL = new BlockPos(3, Y, 2);
    private static final BlockPos FULL_INPUT_FLOOR = new BlockPos(7, Y, 2);
    private static final BlockPos CHAIR_COMMAND = new BlockPos(-3, Y + 4, 4);
    private static final BlockPos CHAIR_COMPANION = new BlockPos(0, Y + 4, 4);
    private static final BlockPos CHAIR_OPERATOR = new BlockPos(3, Y + 4, 4);
    private static final BlockPos CHAIR_CONFERENCE = new BlockPos(-6, Y + 4, 4);
    private static final BlockPos CHAIR_MESS_HALL = new BlockPos(6, Y + 4, 4);
    private static final BlockPos MATERIAL_GRID = new BlockPos(-8, Y + 6, 8);
    private static final BlockPos CEILING_THRUSTER = new BlockPos(10, Y + 8, 17);
    private static final BlockPos FLOOR_THRUSTER = new BlockPos(12, Y + 8, 8);
    private static final BlockPos WALL_THRUSTER = new BlockPos(12, Y + 8, 5);

    private static final float SIDE_DIST = 3.0F;
    private static final int CAPTURE_SETTLE_TICKS = 8;
    private static final int GALLERY_X = 160;
    private static final int GALLERY_Y = 4;
    private static final int GUI_SETTLE_TICKS = 12;

    private static final class Shot {
        final String name;
        final double x, y, z;
        final float yaw, pitch;
        final int animationFrame;
        final String inputPanel;

        Shot(String name, double x, double y, double z, float yaw, float pitch) {
            this(name, x, y, z, yaw, pitch, -1, null);
        }

        Shot(String name, double x, double y, double z, float yaw, float pitch,
                int animationFrame) {
            this(name, x, y, z, yaw, pitch, animationFrame, null);
        }

        Shot(String name, double x, double y, double z, float yaw, float pitch,
                String inputPanel) {
            this(name, x, y, z, yaw, pitch, -1, inputPanel);
        }

        private Shot(String name, double x, double y, double z, float yaw, float pitch,
                int animationFrame, String inputPanel) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.pitch = pitch;
            this.animationFrame = animationFrame;
            this.inputPanel = inputPanel;
        }

        String cam() {
            return x + "\t" + y + "\t" + z + "\t" + yaw + "\t" + pitch;
        }
    }

    /** World origin for view naming. */
    private static final double BCY = Y + 0.5D;

    private static final List<Shot> SHOTS = new ArrayList<>();

    static {
        // Selector: front (north face), west side, top, NW diagonal, back.
        // Shot Y is player-feet Y.  Subtract the normal 1.62-block eye
        // height so a zero-pitch view is centered on the block.
        double eyeLevelFeet = BCY - 1.62D;
        for (int group=0;group<4;group++) {
            for (String pose : new String[]{"closed","opening_mid","open"})
                SHOTS.add(new Shot("controller_"+group+"_"+pose,36+group*8,28,10,-135,30));
        }
        SHOTS.add(new Shot("selector_front", SELECTOR.getX() + 0.5D, eyeLevelFeet,
                SELECTOR.getZ() + 0.5D - SIDE_DIST, 0.0F, 0.0F));
        for (int frame = 0; frame < 6; frame++) {
            SHOTS.add(new Shot("selector_anim_" + frame, SELECTOR.getX() + 0.5D,
                    eyeLevelFeet, SELECTOR.getZ() + 0.5D - SIDE_DIST,
                    0.0F, 0.0F, frame));
        }
        SHOTS.add(new Shot("selector_west", SELECTOR.getX() + 0.5D - SIDE_DIST, eyeLevelFeet,
                SELECTOR.getZ() + 0.5D, 270.0F, 0.0F));
        SHOTS.add(new Shot("selector_top", SELECTOR.getX() + 0.5D, BCY + 3.0D,
                SELECTOR.getZ() + 0.5D, 0.0F, 90.0F));
        SHOTS.add(new Shot("selector_diag", SELECTOR.getX() + 0.5D - SIDE_DIST, eyeLevelFeet,
                SELECTOR.getZ() + 0.5D - SIDE_DIST, 315.0F, 0.0F));
        SHOTS.add(new Shot("selector_back", SELECTOR.getX() + 0.5D, eyeLevelFeet,
                SELECTOR.getZ() + 0.5D + SIDE_DIST, 180.0F, 0.0F));
        // Control block (engineering screen) equivalent views.
        SHOTS.add(new Shot("control_front", CONTROL.getX() + 0.5D, eyeLevelFeet,
                CONTROL.getZ() + 0.5D - SIDE_DIST, 0.0F, 0.0F));
        SHOTS.add(new Shot("control_west", CONTROL.getX() + 0.5D - SIDE_DIST, eyeLevelFeet,
                CONTROL.getZ() + 0.5D, 270.0F, 0.0F));
        SHOTS.add(new Shot("control_top", CONTROL.getX() + 0.5D, BCY + 3.0D,
                CONTROL.getZ() + 0.5D, 0.0F, 90.0F));
        SHOTS.add(new Shot("control_back", CONTROL.getX() + 0.5D, eyeLevelFeet,
                CONTROL.getZ() + 0.5D + SIDE_DIST, 180.0F, 0.0F));
        double consoleFeet = Y + 1.2D - 1.62D;
        SHOTS.add(new Shot("console_front", CONSOLE.getX() + 0.5D, consoleFeet,
                CONSOLE.getZ() + 0.5D - SIDE_DIST, 0.0F, 12.0F));
        for (String input : TileEntityAnimatedScreenSelector.INPUT_PANELS) {
            SHOTS.add(new Shot("console_input_" + input, CONSOLE.getX() + 0.5D,
                    consoleFeet, CONSOLE.getZ() + 0.5D - SIDE_DIST,
                    0.0F, 12.0F, input));
        }
        SHOTS.add(new Shot("console_diag", CONSOLE.getX() + 0.5D - SIDE_DIST,
                consoleFeet, CONSOLE.getZ() + 0.5D - SIDE_DIST, 315.0F, 12.0F));
        SHOTS.add(new Shot("console_top", CONSOLE.getX() + 0.5D, BCY + 3.0D,
                CONSOLE.getZ() + 0.5D, 0.0F, 90.0F));
        SHOTS.add(new Shot("diagonal_front", DIAGONAL.getX() + 0.5D, eyeLevelFeet,
                DIAGONAL.getZ() + 0.5D - SIDE_DIST, 0.0F, 0.0F));
        SHOTS.add(new Shot("diagonal_side", DIAGONAL.getX() + 0.5D - SIDE_DIST,
                eyeLevelFeet, DIAGONAL.getZ() + 0.5D, 270.0F, 0.0F));
        SHOTS.add(new Shot("diagonal_up", DIAGONAL_UP.getX() + 0.5D, eyeLevelFeet,
                DIAGONAL_UP.getZ() + 0.5D - SIDE_DIST, 0.0F, 0.0F));
        SHOTS.add(new Shot("diagonal_down", DIAGONAL_DOWN.getX() + 0.5D, eyeLevelFeet,
                DIAGONAL_DOWN.getZ() + 0.5D - SIDE_DIST, 0.0F, 0.0F));
        SHOTS.add(new Shot("diagonal_down_oblique", DIAGONAL_DOWN.getX() + 1.5D, eyeLevelFeet,
                DIAGONAL_DOWN.getZ() + 0.5D - SIDE_DIST, 20.0F, 0.0F));
        SHOTS.add(new Shot("diagonal_down_side", DIAGONAL_DOWN.getX() + 0.5D - SIDE_DIST,
                eyeLevelFeet, DIAGONAL_DOWN.getZ() + 0.5D, 270.0F, 0.0F));
        SHOTS.add(new Shot("diagonal_down_close_low", DIAGONAL_DOWN.getX() + 0.5D,
                Y + .45D - 1.62D, DIAGONAL_DOWN.getZ() - 0.65D, 0.0F, 0.0F));
        SHOTS.add(new Shot("diagonal_down_close_high", DIAGONAL_DOWN.getX() + 0.5D,
                Y + .65D - 1.62D, DIAGONAL_DOWN.getZ() - 0.65D, 0.0F, 5.0F));
        SHOTS.add(new Shot("programmable_walls", 0.5D,
                Y + 10.6D - 1.62D, -2.0D, 0.0F, 2.0F));
        SHOTS.add(new Shot("programmable_wall_side", -4.5D,
                Y + 10.7D - 1.62D, -0.5D, -45.0F, 3.0F));
        SHOTS.add(new Shot("programmable_porthole", -0.5D,
                Y + 10.5D - 1.62D, 0.2D, 18.0F, 0.0F));
        SHOTS.add(new Shot("programmable_porthole_block", WALL_DISPLAY.getX() + 64.5D,
                Y + 10.5D - 1.62D, -2.0D, 0.0F, 0.0F));
        SHOTS.add(new Shot("programmable_porthole_block_side", WALL_DISPLAY.getX() + 63.2D,
                Y + 10.5D - 1.62D, -1.2D, -45.0F, 0.0F));
        SHOTS.add(new Shot("programmable_porthole_joined", -0.5D,
                Y + 10.5D - 1.62D, -0.9D, 0.0F, 0.0F));
        SHOTS.add(new Shot("programmable_porthole_vertical", WALL_DISPLAY.getX() + 13.5D,
                Y + 10.95D - 1.62D, -0.9D, 0.0F, 0.0F));
        SHOTS.add(new Shot("programmable_porthole_single", WALL_DISPLAY.getX() + 14.5D,
                Y + 10.5D - 1.62D, -0.9D, 0.0F, 0.0F));
        SHOTS.add(new Shot("programmable_porthole_incomplete", WALL_DISPLAY.getX() + 23D,
                Y + 11D - 1.62D, -1.2D, 0.0F, 0.0F));
        SHOTS.add(new Shot("programmable_porthole_large_rim", WALL_DISPLAY.getX() + 28.5D,
                Y + 11.5D - 1.62D, -1.5D, 15.0F, 0.0F));
        SHOTS.add(new Shot("programmable_corner", WALL_DISPLAY.getX() + 6.5D,
                Y + 10.5D - 1.62D, -0.7D, 0.0F, 0.0F));
        SHOTS.add(new Shot("programmable_corner_side", WALL_DISPLAY.getX() + 5.1D,
                Y + 10.6D - 1.62D, -0.4D, -35.0F, 4.0F));
        SHOTS.add(new Shot("programmable_corner_full_width", WALL_DISPLAY.getX() + 7.5D,
                Y + 10.5D - 1.62D, -0.7D, 0.0F, 0.0F));
        SHOTS.add(new Shot("programmable_corner_full_width_top", WALL_DISPLAY.getX() + 7.5D,
                Y + 13D - 1.62D, WALL_DISPLAY.getZ() + .5D, 0.0F, 90.0F));
        for (int offset : new int[] {130, 134})
            SHOTS.add(new Shot("programmable_corner_outside_"
                    + (offset == 130 ? "half" : "full"), WALL_DISPLAY.getX() + offset - 1.5D,
                    Y + 11.5D - 1.62D, WALL_DISPLAY.getZ() + 2.5D, 225F, 20F));
        SHOTS.add(new Shot("programmable_corner_turn", WALL_DISPLAY.getX() + 12.4D,
                Y + 11.1D - 1.62D, -0.1D, 42.0F, 20.0F));
        SHOTS.add(new Shot("programmable_corner_three_back", WALL_DISPLAY.getX() + 10.5D,
                Y + 10.7D - 1.62D, 5.0D, 180.0F, 4.0F));
        SHOTS.add(new Shot("programmable_corner_three_top", WALL_DISPLAY.getX() + 18.0D,
                Y + 13.5D - 1.62D, WALL_DISPLAY.getZ() + 1.0D, 0.0F, 90.0F));
        SHOTS.add(new Shot("programmable_corner_t_top", WALL_DISPLAY.getX() + 33.5D,
                Y + 14D - 1.62D, WALL_DISPLAY.getZ() + 1D, 0.0F, 90.0F));
        SHOTS.add(new Shot("programmable_corner_pair_top", WALL_DISPLAY.getX() + 38.5D,
                Y + 13.5D - 1.62D, WALL_DISPLAY.getZ() + 1D, 0.0F, 90.0F));
        SHOTS.add(new Shot("programmable_depth_top", WALL_DISPLAY.getX() + 45.5D,
                Y + 14D - 1.62D, WALL_DISPLAY.getZ() + 1.5D, 0.0F, 90.0F));
        SHOTS.add(new Shot("programmable_flat_corners_top", WALL_DISPLAY.getX() + 55D,
                Y + 14D - 1.62D, WALL_DISPLAY.getZ() + 0.5D, 0.0F, 90.0F));
        SHOTS.add(new Shot("programmable_flat_three_top", WALL_DISPLAY.getX() + 110.5D,
                Y + 14D - 1.62D, WALL_DISPLAY.getZ() + 0.5D, 0.0F, 90.0F));
        SHOTS.add(new Shot("programmable_flat_four_top", WALL_DISPLAY.getX() + 116.5D,
                Y + 14D - 1.62D, WALL_DISPLAY.getZ() + 0.5D, 0.0F, 90.0F));
        SHOTS.add(new Shot("programmable_flat_edge_top", WALL_DISPLAY.getX() + 122.5D,
                Y + 14D - 1.62D, WALL_DISPLAY.getZ() + 0.5D, 0.0F, 90.0F));
        SHOTS.add(new Shot("wide_ship_pair", -8.0D, eyeLevelFeet,
                4.0D, 0.0F, 0.0F));
        SHOTS.add(new Shot("input_wall", INPUT_WALL.getX() + 0.5D,
                Y + 0.75D - 1.62D, INPUT_WALL.getZ() - 2.5D, 0.0F, 0.0F));
        SHOTS.add(new Shot("input_keyboard", INPUT_KEYBOARD.getX() + 0.5D,
                Y + 1.15D - 1.62D, INPUT_KEYBOARD.getZ() - 2.5D, 0.0F, 14.0F));
        SHOTS.add(new Shot("input_surface_off", INPUT_KEYBOARD.getX() + 0.5D,
                Y + 1.15D - 1.62D, INPUT_KEYBOARD.getZ() - 2.5D, 0.0F, 14.0F));
        SHOTS.add(new Shot("input_surface_static", INPUT_KEYBOARD.getX() + 0.5D,
                Y + 1.15D - 1.62D, INPUT_KEYBOARD.getZ() - 2.5D, 0.0F, 14.0F));
        for (int frame = 0; frame < 6; frame++) {
            SHOTS.add(new Shot("input_surface_anim_" + frame,
                    INPUT_KEYBOARD.getX() + 0.5D, Y + 1.15D - 1.62D,
                    INPUT_KEYBOARD.getZ() - 2.5D, 0.0F, 14.0F, frame));
        }
        SHOTS.add(new Shot("half_console", HALF_CONSOLE.getX() + 0.5D,
                Y + 0.8D - 1.62D, HALF_CONSOLE.getZ() - 2.5D, 0.0F, 10.0F));
        SHOTS.add(new Shot("cruiser_grid", CRUISER_GRID.getX() + 1.5D,
                CRUISER_GRID.getY() + 1.0D - 1.62D,
                CRUISER_GRID.getZ() - 3.5D, 0.0F, 0.0F));
        SHOTS.add(new Shot("full_input_wall", FULL_INPUT_WALL.getX() + 0.5D,
                eyeLevelFeet, FULL_INPUT_WALL.getZ() - 2.5D, 0.0F, 0.0F));
        SHOTS.add(new Shot("full_input_floor", FULL_INPUT_FLOOR.getX() + 0.5D,
                Y + 1.25D - 1.62D, FULL_INPUT_FLOOR.getZ() - 2.5D,
                0.0F, 18.0F));
        SHOTS.add(new Shot("bridge_chairs", 0.0D, Y + 4.15D,
                -3.0D, 0.0F, 0.0F));
        SHOTS.add(new Shot("material_grid", -6.5D, Y + 5.9D,
                3.5D, 0.0F, 0.0F));
        SHOTS.add(new Shot("thruster_ceiling", 13.0D, Y - 3.0D,
                15.0D, 0.0F, -90.0F));
        SHOTS.add(new Shot("thruster_floor", 13.0D, Y + 13.0D,
                9.0D, 0.0F, 90.0F));
        SHOTS.add(new Shot("thruster_wall", 13.0D, Y + 7.38D,
                1.0D, 0.0F, 0.0F));
        double galleryFeet = GALLERY_Y + 1.0D - 1.62D;
        SHOTS.add(new Shot("gallery_programmable_displays", GALLERY_X,
                galleryFeet + 0.7D, -25.0D, 0.0F, 4.0F));
        SHOTS.add(new Shot("gallery_programmable_inputs", GALLERY_X,
                galleryFeet + 0.7D, -24.0D, 0.0F, 5.0F));
        SHOTS.add(new Shot("gallery_programmable_full_inputs", GALLERY_X,
                galleryFeet + 0.7D, -23.0D, 0.0F, 7.0F));
        SHOTS.add(new Shot("gallery_display_table", GALLERY_X,
                galleryFeet + 0.5D, -24.0D, 0.0F, 8.0F));
        SHOTS.add(new Shot("gallery_propulsion", GALLERY_X, galleryFeet + 2.0D,
                -32.0D, 0.0F, 5.0F));
        SHOTS.add(new Shot("gallery_propulsion_wall_top",GALLERY_X,
                galleryFeet+7,-27,0,25));
        SHOTS.add(new Shot("gallery_propulsion_wall_bottom",GALLERY_X,
                galleryFeet+1,-27,0,-20));
        SHOTS.add(new Shot("gallery_connected_thruster", GALLERY_X,
                galleryFeet + 1.0D, -26.0D, 0.0F, 0.0F));
        SHOTS.add(new Shot("gallery_connected_hover", GALLERY_X,
                galleryFeet + 4.0D, -24.0D, 0.0F, 24.0F));
        SHOTS.add(new Shot("gallery_lighting_controls", GALLERY_X,
                galleryFeet + 1.5D, -28.0D, 0.0F, 4.0F));
        SHOTS.add(new Shot("gallery_join_glass_wall_caps",GALLERY_X-3,galleryFeet+7,-29,-15,30));
        SHOTS.add(new Shot("gallery_join_flat_glass_wall_caps",GALLERY_X-3,galleryFeet+9,-29,-15,35));
        for(String material:new String[]{"wall","glass"})SHOTS.add(new Shot("gallery_join_mixed_"+material,GALLERY_X-3,galleryFeet+5,-29,-15,22));
        for(int row=0;row<5;row++)SHOTS.add(new Shot("gallery_glass_finishes_"+row,GALLERY_X,galleryFeet+3,-29,0,12));
        for(String material:new String[]{"wall","glass"})for(int front=0;front<3;front++)for(int back=0;back<3;back++)for(int tails=0;tails<4;tails++)for(String order:new String[]{"forward","reverse"})
            SHOTS.add(new Shot("gallery_join_matrix_"+material+"_"+front+"_"+back+"_"+tails+"_"+order,GALLERY_X-3,galleryFeet+5,-29,-15,22));
        SHOTS.add(new Shot("gallery_joined_lights", GALLERY_X,
                galleryFeet + 1.5D, -28.0D, 0.0F, 4.0F));
        SHOTS.add(new Shot("gallery_programmable_slabs", GALLERY_X,
                galleryFeet + 0.5D, -27.0D, 0.0F, 5.0F));
        for(String group:new String[]{"flat","v","rectangle","stagger","stagger_halfwidth","stagger_shallow"})for(String motion:new String[]{"rotating","sliding"})for(String pose:new String[]{"closed","open"})
            SHOTS.add(new Shot("gallery_trapdoor_"+group+"_"+motion+"_"+pose,GALLERY_X-2,galleryFeet+4,-23,-15,24));
        for(String group:new String[]{"patch_halfwidth_horizontal","patch_halfwidth_stagger","patch_shallow_horizontal","patch_shallow_stagger"})for(String motion:new String[]{"rotating","sliding","inset_sliding"})for(String pose:new String[]{"closed","open"})
            SHOTS.add(new Shot("gallery_trapdoor_"+group+"_"+motion+"_"+pose,GALLERY_X-2,galleryFeet+4,-23,-15,24));
        for(String scene:new String[]{"flat_door_tile","flat_door_fit","flat_custom_door_tile","diagonal_door_tile","diagonal_door_fit","diagonal_custom_door_tile","diagonal_slide_wall","flat_rotate_neighbors","next_rotating_closed","next_rotating_open","next_sliding_closed","next_sliding_open","diagonal_opposite_slopes_open","diagonal_reversed_plane_open","diagonal_opposite_slopes_sliding_open","diagonal_reversed_plane_sliding_open","opposing_next_closed","opposing_next_open"}) {
            boolean opposed=scene.startsWith("opposing_next"),neighbors=scene.equals("flat_rotate_neighbors"),wall=scene.equals("diagonal_slide_wall");
            SHOTS.add(new Shot("gallery_trapdoor_followup_"+scene,opposed?GALLERY_X+.5:GALLERY_X-(wall?3:.7),galleryFeet+(opposed?4.5:neighbors?1.5:3.2),opposed?-23:neighbors || wall?-14.5:-21.5,opposed?0:neighbors?180:wall?-155:-8,opposed?35:neighbors?0:wall?20:scene.startsWith("flat") || scene.startsWith("next")?30:12));
        }
        SHOTS.add(new Shot("gallery_storage_sets",GALLERY_X-7,galleryFeet+7,-26, -30, 32));
        SHOTS.add(new Shot("gallery_trapdoor_followup_vanilla_alignment_open",GALLERY_X-1.5,galleryFeet+4,-17.5,180,70));
        for(String surface:new String[]{"floor","ceiling"})SHOTS.add(new Shot("gallery_trapdoor_followup_flush_"+surface,GALLERY_X-.7,galleryFeet+(surface.equals("floor")?1.12:1.85),-21.5,-8,0));
        for(String scene:new String[]{"door_fit","door_tile","door_block_half"})SHOTS.add(new Shot("gallery_v12_"+scene,GALLERY_X+.8,galleryFeet+1,-20,14,5));
        SHOTS.add(new Shot("gallery_v12_controller",GALLERY_X+.7,galleryFeet+1,-19.8,12,20));
        for (String scene : new String[]{"faces", "light_shapes", "seating", "seating_heights", "seating_unjoined", "gear", "gear_extended", "gear_four", "gear_half", "gear_retracted", "gear_extra_large", "gear_corner", "gear_cover_closed", "gear_cover_open", "materials", "portholes", "half_height", "fill", "half_console", "stairs", "portholes_stacked", "portholes_half_height", "portholes_half_height_unjoined", "shallow_fill", "filled_corners_inside", "filled_corners_outside"})
            SHOTS.add(new Shot("gallery_v12_"+scene, GALLERY_X-3,
                    galleryFeet+3, -26, -20, 15));
        SHOTS.add(new Shot("gallery_v12_input_ceiling",GALLERY_X+2,
                galleryFeet+2,-21,0,-35));
        SHOTS.add(new Shot("gallery_v12_shallow_fill_under", GALLERY_X-3,
                galleryFeet, -26, -20, -12));
        SHOTS.add(new Shot("gallery_v12_light_depth_near", GALLERY_X,
                galleryFeet+3, -27, 0, 7));
        SHOTS.add(new Shot("gallery_v12_light_depth_far", GALLERY_X,
                galleryFeet+3, -64, 0, 1));
        SHOTS.add(new Shot("gallery_v12_light_depth_oblique", GALLERY_X-15,
                galleryFeet+3, -52, -23, 2));
        SHOTS.add(new Shot("gallery_v12_round_glass_front", GALLERY_X-2,
                galleryFeet+2, -25, 0, 5));
        SHOTS.add(new Shot("gallery_v12_round_glass_left", GALLERY_X-8,
                galleryFeet+2, -23, -45, 5));
        SHOTS.add(new Shot("gallery_v12_round_glass_right", GALLERY_X+4,
                galleryFeet+2, -23, 45, 5));
        SHOTS.add(new Shot("gallery_v12_round_glass_back", GALLERY_X-2,
                galleryFeet+2, -11, 180, 5));
        SHOTS.add(new Shot("gallery_structure", GALLERY_X, galleryFeet + 2.0D,
                -30.0D, 0.0F, 4.0F));
        for (int page=0;page<(CurrentMaterialGallery.choices().size()+9)/10;page++)
            SHOTS.add(new Shot("gallery_catalog_material_"+page,GALLERY_X+.5D,
                    galleryFeet+3.0D,-26.0D,0.0F,5.0F));
        for (int design=0;design<com.vandorlabs.tiles.TileEntitySpaceDoor.DESIGNS.length;design++)
            SHOTS.add(new Shot("gallery_catalog_door_"+design,GALLERY_X+.5D,
                    galleryFeet+(design>=com.vandorlabs.tiles.TileEntitySpaceDoor.FIRST_DOUBLE_DESIGN && design!=29?.7D:.25D),
                    design>=com.vandorlabs.tiles.TileEntitySpaceDoor.FIRST_DOUBLE_DESIGN && design!=29?-24D:-20.4D,0,0));
        SHOTS.add(new Shot("gallery_catalog_door_29_large",GALLERY_X+.5D,galleryFeet+.7D,-24D,0,0));
        for (int page = 0; page < (com.vandorlabs.tiles.ScreenHousingTextures.LEGACY_COUNT + 9) / 10; page++)
            SHOTS.add(new Shot("gallery_finish_overview_" + page, GALLERY_X + .5D,
                    galleryFeet + 3.0D, -26.0D, 0.0F, 5.0F));
        for (String motion : new String[]{"sliding", "rotating"}) {
            for (String trim : new String[]{"bare", "framed"}) {
                for (String pose : new String[]{"closed", "open"}) {
                    SHOTS.add(new Shot("gallery_space_" + motion + "_" + trim + "_" + pose,
                            GALLERY_X, galleryFeet, -31.0D, 0, 0));
                }
            }
        }
        SHOTS.add(new Shot("gallery_space_glass", GALLERY_X, galleryFeet, -23.0D, 0, 0));
        SHOTS.add(new Shot("gallery_round_portholes", GALLERY_X, galleryFeet + 2, -27, 0, 0));
        for (String hinges:new String[]{"on","off"}) SHOTS.add(new Shot("gallery_space_config_hinges_"+hinges,
                GALLERY_X-2.5D,galleryFeet+.4D,-21,-36,5));
        SHOTS.add(new Shot("gallery_space_panel_sliding_edge",GALLERY_X-2.0D,
                galleryFeet+.3D,-20.5D,-32,4));
        SHOTS.add(new Shot("gallery_space_panel_rotating_edge",GALLERY_X+2.0D,
                galleryFeet+.3D,-20.5D,32,4));
        for (String depth : new String[]{"middle","far"}) {
            SHOTS.add(new Shot("gallery_space_panel_sliding_"+depth,GALLERY_X-2.0D,
                    galleryFeet+.3D,-20.5D,-32,4));
            SHOTS.add(new Shot("gallery_space_panel_rotating_"+depth,GALLERY_X+2.0D,
                    galleryFeet+.3D,-20.5D,32,4));
        }
        // Stand inside the opening and inspect both jambs obliquely from both
        // depth edges. Missing step shoulders expose the magenta backing wall.
        for (String side : new String[]{"east","west"}) for (int edge : new int[]{-1,1}) {
            float yaw=(float)(90+edge*Math.toDegrees(Math.atan(.1/.4375)));
            SHOTS.add(new Shot("gallery_space_jamb_"+side+"_"+(edge<0?"front":"back"),
                    GALLERY_X+.5,galleryFeet,-18+(16-13.24)/16+edge*.1,
                    side.equals("east")?-yaw:yaw,0));
        }
        for (String pose : new String[]{"closed","open"}) {
            SHOTS.add(new Shot("gallery_space_hinges_"+pose,
                    GALLERY_X-2.5D,galleryFeet+.4D,-21,-36,5));
        }
        SHOTS.add(new Shot("gallery_chairs", GALLERY_X, galleryFeet + 0.4D,
                -27.0D, 0.0F, 4.0F));
        for (String direction : new String[] {"up", "down"}) {
            for (String tread : new String[] {"smooth", "stairs"}) {
                boolean down = direction.equals("down");
                SHOTS.add(new Shot("gallery_ramp_" + direction + "_" + tread,
                        GALLERY_X + 5.0D, galleryFeet + 7.0D,
                        down ? -10.0D : -29.0D, down ? 145.0F : 45.0F,
                        down ? 40.0F : 35.0F));
            }
        }
        for (String name : new String[]{"viewscreen", "console", "diagonal_up",
                "diagonal_down", "input_wall", "input_keyboard", "half_console",
                "full_input_wall", "full_input_floor"})
            SHOTS.add(new Shot("gallery_close_display_" + name,
                    GALLERY_X + .7D, galleryFeet + .75D, -19.8D, 12.0F,
                    name.contains("floor") || name.contains("console") ? 35.0F : 29.0F));
        for (String family : new String[]{"rocket_thruster", "ion_drive",
                "plasma_vent", "impulse_engine"})
            for (String shape : new String[]{"block", "hexagon", "wedge"})
                SHOTS.add(new Shot("gallery_close_thruster_" + family + "_" + shape,
                        GALLERY_X + .7D, galleryFeet + 1.65D, -19.8D, 17.0F, 18.0F));
        for (int style=0;style<com.vandorlabs.tiles.ProgrammableLightTextures.IDS.length;style++)
            SHOTS.add(new Shot("gallery_close_light_" + style,
                    GALLERY_X, galleryFeet + 1.2D, -20.1D, 0, 8));
        for (String control : new String[]{"push_button", "rocker_switch",
                "compact_power_lever", "industrial_power_lever", "small_power_lever", "large_power_lever"})
            SHOTS.add(new Shot("gallery_close_control_" + control,
                    GALLERY_X, galleryFeet + 1.2D, -20.1D, 0, 8));
        for (int style=0;style<5;style++)
            SHOTS.add(new Shot("gallery_close_chair_" + style,
                    GALLERY_X + .8D, galleryFeet + .6D, -19.9D, 18, 5));
        for (String group : new String[]{"hull", "padding", "pipes", "glass"})
            SHOTS.add(new Shot("gallery_close_material_" + group,
                    GALLERY_X + .5D, galleryFeet + 1.8D, -20.6D, 0, 26));
        for (int design=0;design<15;design++)
            SHOTS.add(new Shot("gallery_door_design_" + design,
                    GALLERY_X + .5D, galleryFeet + .25D, -20.4D, 0, 0));
        for (String motion : new String[]{"rotating", "sideways", "up", "down"})
            for (String pose : new String[]{"closed", "open"})
                SHOTS.add(new Shot("gallery_door_motion_" + motion + "_" + pose,
                        GALLERY_X + 1.1D, galleryFeet + .25D, -19.9D, 18, 0));
        for (String depth : new String[]{"near", "middle", "far"})
            SHOTS.add(new Shot("gallery_door_position_" + depth,
                    GALLERY_X + 1.3D, galleryFeet + .3D, -20.1D, 38, 0));
        for (String panel : new String[]{"on", "off"})
            SHOTS.add(new Shot("gallery_door_panel_" + panel,
                    GALLERY_X + 1.2D, galleryFeet + .3D, -19.9D, 32, 0));
        for (String mode : new String[]{"ramp", "filled", "lift", "extend"})
            for (String pose : new String[]{"off", "on"})
                SHOTS.add(new Shot("gallery_ramp_mode_" + mode + "_" + pose,
                        GALLERY_X + 6.0D, galleryFeet + 3.0D, -23.5D, 52, 18));
        for(boolean large:new boolean[]{false,true})for(String foot:new String[]{"plate","ski","wheel"})SHOTS.add(new Shot("gallery_gear_"+(large?"large":"small")+"_mount_"+foot,large?165:163.2,large?8.8:8,large?-24.5:-22,35,18));
        SHOTS.add(new Shot("joined_texture_modes",559,34,107,0,8));
        SHOTS.add(new Shot("joined_texture_stretch",551,32.4,115,0,7));
        SHOTS.add(new Shot("joined_texture_tile",559,32.4,115,0,7));
        SHOTS.add(new Shot("joined_texture_fit",567,32.4,115,0,7));
        SHOTS.add(new Shot("utility22_battery_hex",197.5,32,105,0,23));
        SHOTS.add(new Shot("utility22_battery_block",197.5,32,109,0,23));
        SHOTS.add(new Shot("utility22_blocks",143,24,114,0,20));
        SHOTS.add(new Shot("utility22_blocks_tanks",155,24,115,0,25));
        SHOTS.add(new Shot("utility22_blocks_tanks_block",155,24,115,0,25));
        SHOTS.add(new Shot("utility22_blocks_tanks_hexagon",155,24,115,0,25));
        SHOTS.add(new Shot("utility22_blocks_tank_quarter",152.5,21.93,119.65,0,15));
        SHOTS.add(new Shot("utility22_blocks_tank_half",154.5,21.93,119.65,0,5));
        SHOTS.add(new Shot("utility22_blocks_tank_full",158.5,21.93,119.65,0,5));
        SHOTS.add(new Shot("utility22_tank_thruster_z",172,24.5,121,-35,15));
        SHOTS.add(new Shot("utility22_tank_thruster_x",171,24.5,127,-45,15));
        SHOTS.add(new Shot("utility22_tank_thruster_y",172,25,132,-35,15));
        for(String kind:new String[]{"card","chip"})for(int i=0;i<7;i++)SHOTS.add(new Shot("utility22_data_"+kind+"_"+i,143,24,114,0,15));
        for(String kind:new String[]{"card","chip"})for(int i=0;i<7;i++)SHOTS.add(new Shot("utility22_data_"+kind+"_left_"+i,143,24,114,0,15));
        SHOTS.add(new Shot("turntable_floor",344,35,115,0,30));
        SHOTS.add(new Shot("turntable_wall",350,31,113,0,0));
        SHOTS.add(new Shot("turntable_ceiling",362,26,113,0,-30));
        SHOTS.add(new Shot("turntable_large_oblique",788,38,112,0,30));
        SHOTS.add(new Shot("turntable_large_root_outside_view",793,37,130,0,75));
        for(String pose:new String[]{"deployed","stowed"})for(int i=0;i<7;i++)SHOTS.add(new Shot("modular_gear_"+i+"_"+pose,391+i*10,32,113,0,12));
        SHOTS.add(new Shot("modular_gear_7_underside",460.5,30.5,117,0,-20));
        SHOTS.add(new Shot("utility22_waterlogged",143,24,116,0,24));
        SHOTS.add(new Shot("utility22_card_mounts",277,36,129,0,14));
        SHOTS.add(new Shot("utility24_wall_fluids",144,25,120,0,24));
        SHOTS.add(new Shot("utility24_wall_fluids_back",144,25,132,180,24));
        SHOTS.add(new Shot("utility22_layouts",264,28,113,0,35));
        for(int mode=0;mode<3;mode++)SHOTS.add(new Shot("utility22_vertical_join_"+mode,297+mode*8,25,114,-25,mode==2?35:30));
        for(int i=0;i<3;i++)SHOTS.add(new Shot("utility22_constructor_"+i,137+i*10,25,127,-35,20));
        for(String pose:new String[]{"retracted","extended"}){
            SHOTS.add(new Shot("utility22_gear_small_"+pose,194,32,112,0,22));
            SHOTS.add(new Shot("utility22_gear_large_"+pose,194,33,117,0,24));
        }
        SHOTS.add(new Shot("utility22_gear_joined",214,33,112,40,20));
        SHOTS.add(new Shot("fixed_gear_standard",475,34,132,180,15));
        SHOTS.add(new Shot("fixed_gear_large",475,34,138,180,15));
        for(int i=0;i<com.vandorlabs.cockpit.CockpitData.IDS.length;i++){SHOTS.add(new Shot("utility22_cockpit_"+i,220+i*6,30.4,117,-34,22));SHOTS.add(new Shot("utility22_cockpitlank_"+i,220+i*6,30.4,125,-34,22));}
        SHOTS.add(new Shot("gallery_distant_geometry",GALLERY_X+.5D,
                GALLERY_Y+3D,-98D,0,2));

    }

    private final File outDir;
    private final boolean enabled;

    private void openLightPicker(Minecraft mc) {
        BlockPos pos=CONSOLE.add(4,0,3);
        mc.world.setBlockState(pos,ModBlocks.PROGRAMMABLE_LIGHT.getDefaultState(),3);
        TileEntity raw=mc.world.getTileEntity(pos);
        if(!(raw instanceof com.vandorlabs.tiles.TileEntityProgrammableLight))throw new IllegalStateException("light GUI fixture missing");
        lightPickerPreviousScale=mc.gameSettings.guiScale;
        mc.displayGuiScreen(new GuiProgrammableLight(mc.player.inventory,(com.vandorlabs.tiles.TileEntityProgrammableLight)raw));
    }
    private boolean storageGuiDone;
    private DocumentationAnimationCapture documentationCapture;
    private java.util.List<com.google.gson.JsonObject> documentationScenes;
    private int documentationIndex;
    private int lightPickerPreviousScale;
    private int state = 0; // 0 menu, 1 wait, 2 build, 3 shots, 4-7 GUIs, 8 hotbar, 9 done
    private int tick = 0;
    private static Shot pendingGallery;
    private static java.util.concurrent.Future<?> pendingGalleryBuild;
    private static int pendingGalleryTicks;
    private final LiveGallery doorArmGallery=new LiveGallery("door-arm",new net.minecraft.util.math.BlockPos(40,85,8)).shot("west",-3.5,1.4,-3.5,-45F,12F).shot("east",5.5,1.4,7.5,135F,12F);
    private int holdTicks = 0;
    private boolean armIndicatorDone;
    private boolean vehicleStatusStarted;
    private int followupStage;
    private boolean followupsFinished;
    private final List<String> followupFailures=new ArrayList<>();
    private static long renderedFrames, cameraChangedAtFrame;
    private int shotIndex = 0;
    private boolean distantReady;
    private boolean worldSpawned = false;

    public ReproLab() {
        String prop = System.getProperty("vandorlabs.reprolab");
        enabled = prop != null && !prop.isEmpty();
        outDir = enabled ? new File(prop) : null;
        if (enabled) {
            // Hidden lab clients use direct game input handlers. Native grabbing
            // would warp the desktop pointer whenever a test opens/closes a GUI.
            Minecraft.getMinecraft().mouseHelper = new net.minecraft.util.MouseHelper() {
                @Override public void grabMouseCursor(){deltaX=deltaY=0;}
                @Override public void ungrabMouseCursor(){deltaX=deltaY=0;}
                @Override public void mouseXYChange(){deltaX=deltaY=0;}
            };
            if(System.getProperty("vandorlabs.armRecoveryPhase","").contains("safe-park-arm-"))net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new com.vandorlabs.vehicle.VehicleSafeParkArmRecoveryChecks());
            if(com.vandorlabs.vehicle.VehicleScopedSplitColdChecks.active())com.vandorlabs.vehicle.VehicleScopedSplitColdChecks.register();
            if(Boolean.getBoolean("vandorlabs.traceChunkTiles"))net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new ChunkTileTrace());
            //noinspection ResultOfMethodCallIgnored
            outDir.mkdirs();
            if(Boolean.getBoolean("vandorlabs.connectionAcceptanceOnly")) {
                SHOTS.clear();
                boolean diagonal="diagonal".equals(System.getProperty("vandorlabs.connectionAcceptanceFamily"));
                boolean opposite=Boolean.getBoolean("vandorlabs.connectionAcceptanceOpposite");
                if(opposite&&!diagonal)throw new IllegalArgumentException("Opposite connection views require diagonals");
                for(String name:ConnectionAcceptance.names())
                    SHOTS.add(diagonal
                            ? (opposite?new Shot(name,GALLERY_X-4.18D,GALLERY_Y+5D,-12.04D,220.6F,29.8F):new Shot(name,GALLERY_X+2.84D,GALLERY_Y+10.75D,-20.23D,40.6F,70F))
                            : new Shot(name,GALLERY_X+5,GALLERY_Y+4.5D,-23,40.6F,30F));
                String selected=System.getProperty("vandorlabs.connectionAcceptanceShotNames","");
                if(!selected.isEmpty()){
                    java.util.Set<String> names=new java.util.HashSet<>(java.util.Arrays.asList(selected.split(",")));
                    for(Shot shot:SHOTS)names.remove(shot.name);
                    if(!names.isEmpty())throw new IllegalArgumentException("Unknown selected connection shots: "+names);
                    java.util.Set<String> include=new java.util.HashSet<>(java.util.Arrays.asList(selected.split(",")));
                    SHOTS.removeIf(shot->!include.contains(shot.name));
                }
            }
            String prefix=System.getProperty("vandorlabs.reproShotPrefix","");
            if(Boolean.getBoolean("vandorlabs.diagonalJoinChecksOnly"))SHOTS.removeIf(shot->!shot.name.startsWith("gallery_join_") && !shot.name.startsWith("gallery_glass_finishes_"));
            if(!prefix.isEmpty()){java.util.List<String> prefixes=java.util.Arrays.asList(prefix.split(","));SHOTS.removeIf(shot->prefixes.stream().noneMatch(shot.name::startsWith));}
            if(Boolean.getBoolean("vandorlabs.trapdoorChecksOnly"))SHOTS.removeIf(shot->!shot.name.startsWith("gallery_trapdoor_followup_") && !shot.name.startsWith("gallery_trapdoor_stagger_halfwidth_") && !shot.name.startsWith("gallery_trapdoor_stagger_shallow_") && !shot.name.startsWith("gallery_trapdoor_patch_"));
            String start=System.getProperty("vandorlabs.reproStartShot","");
            if(!start.isEmpty()){
                int index=-1;
                for(int i=0;i<SHOTS.size();i++)if(SHOTS.get(i).name.equals(start)){index=i;break;}
                if(index<0)throw new IllegalArgumentException("Unknown start shot: "+start);
                SHOTS.subList(0,index).clear();
            }
            int shards=Integer.getInteger("vandorlabs.reproShotShards",1);
            int shard=Integer.getInteger("vandorlabs.reproShotShard",0);
            if(shards<1 || shard<0 || shard>=shards)throw new IllegalArgumentException("Invalid capture shard");
            if(shards>1)for(int i=SHOTS.size()-1;i>=0;i--)if(i%shards!=shard)SHOTS.remove(i);
            int limit=Integer.getInteger("vandorlabs.reproShotLimit",0);
            if(limit>0 && SHOTS.size()>limit)SHOTS.subList(limit,SHOTS.size()).clear();
        }
    }

    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public void onDocumentationRender(TickEvent.RenderTickEvent event) {
        if(SceneProfile.enabled()){SceneProfile.render(event);return;}
        if(LargeVehicleBenchmark.enabled()){LargeVehicleBenchmark.render(event);return;}
        if(WorldSceneBenchmark.enabled()){WorldSceneBenchmark.render(event);return;}
        if(event.phase==TickEvent.Phase.END && enabled)renderedFrames++;
        if(event.phase==TickEvent.Phase.END&&enabled&&Boolean.getBoolean("vandorlabs.moduleRackChecksOnly"))ModuleRackLiveChecks.render(Minecraft.getMinecraft());
        if(event.phase==TickEvent.Phase.END&&enabled&&Boolean.getBoolean("vandorlabs.taxiVisibilityChecksOnly"))try{TaxiVisibilityClientChecks.captureFrame(Minecraft.getMinecraft());}catch(Exception failure){throw new IllegalStateException("Taxi natural main-frame capture",failure);}
        if(event.phase==TickEvent.Phase.END&&enabled&&Boolean.getBoolean("vandorlabs.joinedArmDocs"))JoinedArmDocumentation.render(Minecraft.getMinecraft());
        if(event.phase==TickEvent.Phase.END&&enabled&&Boolean.getBoolean("vandorlabs.machineBuildDocsOnly"))FrameMachineDocumentation.render(Minecraft.getMinecraft());
        if(event.phase==TickEvent.Phase.END&&enabled&&Boolean.getBoolean("vandorlabs.navigationWorldChecksOnly")){NavigationWorldChecks.render(Minecraft.getMinecraft());NavigationFlightChecks.render(Minecraft.getMinecraft());}
        if(event.phase==TickEvent.Phase.END&&enabled&&Boolean.getBoolean("vandorlabs.bridgeMachineChecksOnly"))NavigationClientChecks.render(Minecraft.getMinecraft());
        if(event.phase==TickEvent.Phase.END && enabled && state==300 && documentationCapture!=null)
            documentationCapture.render(Minecraft.getMinecraft());
    }

    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public void onBenchmarkServerTick(TickEvent.ServerTickEvent event){if(LargeVehicleBenchmark.enabled())LargeVehicleBenchmark.serverTick(event);}

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || !enabled || Boolean.getBoolean("vandorlabs.cabinCrewPeer")) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if(!gpuReported){gpuReported=true;System.out.println("[vandorlabs][reprolab] OpenGL renderer="+org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_RENDERER)+" vendor="+org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_VENDOR));}
        if(SceneProfile.enabled()){SceneProfile.tick(mc,outDir);return;}
        if(LargeVehicleBenchmark.enabled()){LargeVehicleBenchmark.tick(mc,outDir);return;}
        if(WorldSceneBenchmark.enabled()){WorldSceneBenchmark.tick(mc,outDir);return;}
        if(Boolean.getBoolean("vandorlabs.vehicleNetworkChecksOnly")) {
            try {if(VehicleNetworkRuntimeChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("dedicated vehicle live checks",failure);}
            return;
        }
        // Xvfb has no window manager, so the client window never reports
        // focus.  Without this, vanilla reopens the pause menu every tick.
        mc.gameSettings.pauseOnLostFocus = false;
        if (mc.world == null) {
            // Main menu. Wait for the menu to be usable, then create the world.
            tick++;
            if (!worldSpawned && tick > 60 && mc.getIntegratedServer() == null) {
                worldSpawned = true;
                WorldSettings settings = new WorldSettings(12345L,
                        GameType.CREATIVE, false, false, (Boolean.getBoolean("vandorlabs.navigationWorldChecksOnly")||Boolean.getBoolean("vandorlabs.cruiseChecksOnly"))?WorldType.DEFAULT:WorldType.FLAT);
                // Every run gets a fresh save. Reusing one after registry ids
                // are added/retired lets Forge remap stale chunk data into
                // current fixtures and made otherwise deterministic renders
                // intermittently fail.
                String saveName = "repro-" + outDir.getName().replaceAll(
                        "[^A-Za-z0-9._-]", "_");
                if(Boolean.getBoolean("vandorlabs.cruiseChecksOnly")&&System.getenv("VANDOR_LABS_CRUISE_PHASE")!=null)saveName="maxwell-cruise";
                if(Boolean.getBoolean("vandorlabs.navigationVehicleChecksOnly"))saveName="navigation-vehicle";
                if(!System.getProperty("vandorlabs.armRecoveryPhase","").isEmpty())saveName="arm-recovery";
                if(!System.getProperty("vandorlabs.mekanismTankRestart","").isEmpty())saveName="mekanism-tank-restart";
                if(System.getenv("VANDOR_ORBIT_RECOVERY_PHASE")!=null)saveName="orbit-recovery";
                String suppliedWorld=System.getProperty("vandorlabs.testWorldName","");
                if(!suppliedWorld.isEmpty()){
                    if(!suppliedWorld.matches("[A-Za-z0-9._-]+"))throw new IllegalArgumentException("Invalid isolated test world name");
                    if(!new java.io.File(new java.io.File(mc.mcDataDir,"saves"),suppliedWorld+"/level.dat").isFile())throw new IllegalStateException("Requested isolated test world does not exist: "+suppliedWorld);
                    saveName=suppliedWorld;
                    System.out.println("[vandorlabs][reprolab] opening explicit isolated saved world="+saveName);
                }
                mc.launchIntegratedServer(saveName, "Vandor Labs render test", settings);
                mc.setIngameFocus();
                System.out.println("[vandorlabs][reprolab] launching integrated world");
            }
            return;
        }

        if (mc.player == null) {
            return;
        }
        if(Boolean.getBoolean("vandorlabs.coreIconsChecksOnly")){try{CoreIconRenderChecks.capture(mc,outDir);mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Core icon live checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.infuserGuiChecksOnly")){try{if(InfuserGuiLiveChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Infuser GUI live checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.circuitBuilderChecksOnly")){try{if(CircuitBuilderLiveChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Circuit Builder live checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.synthesisTowerChecksOnly")){try{if(SynthesisTowerLiveChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Synthesis Tower live checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.maxwellDriveChecksOnly")){try{if(MaxwellDriveLiveChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Maxwell Drive live checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.moduleRackChecksOnly")){try{if(ModuleRackLiveChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Module Rack live checks",failure);}return;}
        if(Boolean.parseBoolean(System.getenv("VANDOR_LABS_APPEARANCE_COMPAT_CHECKS_ONLY"))){try{if(AppearanceCompatibilityLiveChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Appearance compatibility focus",failure);}return;}
        if(Boolean.parseBoolean(System.getenv("VANDOR_LABS_CANOPY_ITEM_SAFETY_CHECKS_ONLY"))){try{CanopyItemSafetyClientChecks.tick(mc);}catch(Exception failure){failure.printStackTrace();mc.shutdown();}return;}
        if(Boolean.getBoolean("vandorlabs.shapeDialogChecksOnly")){try{if(ShapeDialogChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Shape dialog focus",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.glassDialogChecksOnly")){try{if(GlassDialogChecks.tick(mc))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Glass dialog focus",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.mountedControlDialogChecksOnly")){try{if(MountedControlDialogChecks.tick(mc))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Mounted control dialog focus",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.placedTokenChecksOnly")){try{if(PlacedTokenLiveChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Placed token focus",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.robotArmChecksOnly")){try{if(RobotArmLiveChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Robot Arm live checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.displayArmChecksOnly")){try{if(DisplayArmDialogChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Display arm focus",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.controlLatchLevelsChecksOnly")){try{if(ControlLatchRuntimeChecks.tick(mc))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Control latch levels focus",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.stairSettingsChecksOnly")){try{
            if(++holdTicks==40)mc.getIntegratedServer().addScheduledTask(()->mc.getIntegratedServer().getPlayerList().getPlayers().get(0).connection.setPlayerLocation(300.5,42,142.5,0,0)).get();
            if(holdTicks<60||!mc.world.isBlockLoaded(new net.minecraft.util.math.BlockPos(300,40,146)))return;
            mc.getIntegratedServer().addScheduledTask(()->{StairConfigurationChecks.server(mc.getIntegratedServer().getWorld(0),mc.getIntegratedServer().getPlayerList().getPlayers().get(0));SlabMergeRuntimeChecks.run(mc.getIntegratedServer().getWorld(0),mc.getIntegratedServer().getPlayerList().getPlayers().get(0));}).get();
            StairConfigurationChecks.client(mc);if("true".equals(System.getenv("VANDOR_LABS_SHAPE_TEXTURE_CHECKS")))ShapeTextureRuntimeChecks.run(mc,outDir);StairIconChecks.run(mc,outDir);
            System.out.println("[vandorlabs][reprolab] stair-settings-live PASS current saved edits, actual model/lighting and padded items");mc.shutdown();
        }catch(Exception failure){throw new IllegalStateException("Stair settings focus",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.controlMountSettingsChecksOnly")){if(++holdTicks>=40)try{
            mc.getIntegratedServer().addScheduledTask(()->BinaryControlRuntimeChecks.run(mc.getIntegratedServer().getWorld(0),mc.getIntegratedServer().getPlayerList().getPlayers().get(0))).get();
            SignalControlMountChecks.checkModels(mc);MountedBinaryControlChecks.checkModels(mc);
            System.out.println("[vandorlabs][reprolab] control-mount-settings-live PASS existing pick/place/copy/collision and mounted model/item matrices");mc.shutdown();
        }catch(Exception failure){throw new IllegalStateException("Control mount settings focus",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.thrusterLeverChecksOnly")){if(++holdTicks>=20)try{
            if(ThrusterLeverLiveChecks.tick(mc,outDir))mc.shutdown();
        }catch(Exception failure){throw new IllegalStateException("Thruster Lever focus",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.materialSpriteChecksOnly")){if(++holdTicks>=40)try{LegacyMaterialSpriteChecks.run(mc,outDir);mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Material sprite assessment",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.cubeReferenceExportOnly")){if(++holdTicks>=40)try{LegacyCubeReferenceExport.run(mc,outDir);mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Cube reference export",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.cubeJoiningChecksOnly")){try{if(Boolean.getBoolean("vandorlabs.directionalJoinChecksOnly")){if(++holdTicks>=40&&DirectionalJoinPlayerChecks.tick(mc,outDir)){System.out.println("[vandorlabs][reprolab] cube-joining-live PASS");mc.shutdown();}return;}if(++holdTicks>=40&&CopifierJoinBatchRuntimeChecks.tick(mc)){JoinedHousingRuntimeChecks.run(mc);System.out.println("[vandorlabs][reprolab] cube-joining-live PASS");mc.shutdown();}}catch(Exception failure){throw new IllegalStateException("Copifier joined texture batch",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.channelSourceIndexChecksOnly")){if(++holdTicks>=40)try{ChannelSourceIndexRuntimeChecks.run(mc);mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Channel source index focus",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.redstoneTabDispatchOnly")){
            if(++holdTicks==40)try{CompleteRedstoneDialogAudit.checkTabDispatch(mc);mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Redstone tab dispatch focus",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.triggerStateChecksOnly")){ChannelListGuiChecks.tick(mc,outDir);return;}
        if(Boolean.getBoolean("vandorlabs.savedCouplingChecksOnly")){try{if(SavedVehicleCouplingChecks.tick(mc))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Saved vehicle coupling",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.savedHoverChecksOnly")){try{if(SavedVehicleHoverChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Saved Hover recovery",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.vehicleStorageChecksOnly")){
            if(++holdTicks>=40)try{if(StorageRuntimeChecks.carried(mc,outDir,holdTicks-40))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Carried storage",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.vehicleRenderCostChecksOnly")){if(++holdTicks==40){VehicleRenderRuntimeChecks.run(mc);System.out.println("[vandorlabs][reprolab] vehicle-render-cost PASS");mc.shutdown();}return;}
        if(Boolean.getBoolean("vandorlabs.armResourceIndicatorOnly")){
            try{if(!armIndicatorDone)armIndicatorDone=com.vandorlabs.gear.client.ArmResourceIndicatorLiveChecks.tick(mc,outDir);if(armIndicatorDone&&com.vandorlabs.gear.ArmItemFlowLiveChecks.tick(mc))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Arm resource indicator check",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.trapdoorGroupOnly")){
            if(++holdTicks==40)onServer(mc,()->TrapdoorGroupRuntimeChecks.run(mc.getIntegratedServer().getWorld(0),mc.getIntegratedServer().getPlayerList().getPlayers().get(0)));
            if(holdTicks>=60)try{if(TrapdoorGroupRuntimeChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Trapdoor group dialog checks",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.horizontalDoorChecksOnly")){
            if(++holdTicks==40){
                onServer(mc,()->{
                    net.minecraft.world.World world=mc.getIntegratedServer().getEntityWorld();
                    net.minecraft.entity.player.EntityPlayerMP player=mc.getIntegratedServer().getPlayerList().getPlayers().get(0);
                    LargeDoorRuntimeChecks.horizontal(world,player);
                    LargeDoorRuntimeChecks.joined(world,player);
                });
                try{DoorAppearanceRuntimeChecks.verticalSplit(mc,outDir);}
                catch(Exception failure){throw new IllegalStateException("Large Door vertical split render",failure);}
            }
            if(holdTicks>40)try{if(com.vandorlabs.gear.HorizontalDoorArmLiveChecks.tick(mc)&&com.vandorlabs.gear.VerticalDoorArmLiveChecks.tick(mc)&&com.vandorlabs.gear.HatchArmLiveChecks.tick(mc)&&doorArmGallery.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Horizontal Large Door arm checks",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.movedDoorChecksOnly")){if(++holdTicks>=40)MovedDoorRuntimeChecks.tick(mc,outDir);return;}
        if(Boolean.getBoolean("vandorlabs.segmentedDoorBenchmarkOnly")){if(++holdTicks==40)try{SegmentedDoorBenchmark.contracts(mc,outDir);SegmentedDoorBenchmark.run(mc,outDir);System.out.println("[vandorlabs][reprolab] segmented-benchmark PASS");mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Segmented reference benchmark",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.segmentedTallChecksOnly")){if(++holdTicks>=40)try{if(SegmentedTallChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Tall segmented check",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.segmentedDoorLegacyChecksOnly")){if(++holdTicks>=40)try{if(SegmentedDoorLegacyChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Segmented door checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.denseRenderChecksOnly")){if(++holdTicks==40)try{DenseRenderChecks.run(mc,outDir);mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Dense rendering checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.trapdoorFrameRegressionOnly")){try{TrapdoorFrameChecks.run(mc,outDir);mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Trapdoor frame regression",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.surfaceArmChecksOnly")){try{if(com.vandorlabs.gear.SurfaceArmWorldChecks.tick(mc))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Surface arm saved-world checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.shaderStartupChecksOnly")){try{if(ShaderStartupChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Shader startup checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.displayActivationChecksOnly")){try{if(DisplayActivationRuntimeChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Display activation live checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.displayMaterialChecksOnly")){try{if(DisplayMaterialRuntimeChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Display material live checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.screenCatalogChecksOnly")){try{if(ScreenCatalogRuntimeChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Screen catalog live checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.pbrMaterialChecksOnly")){try{PbrMaterialRuntimeChecks.run(mc);mc.shutdown();}catch(Exception failure){throw new IllegalStateException("PBR material resources",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.filesystemDiscoveryChecksOnly")){try{if(MaterialFinishRuntimeChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Filesystem discovery picker",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.materialFinishChecksOnly")){try{if(MaterialFinishRuntimeChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Material finish picker",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.canopyItemsOnly")){if(++holdTicks==40)try{CanopyHeldItemChecks.run(mc,outDir);mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Canopy item presentation",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.duplifierDirectionChecksOnly")){try{if(DuplifierDirectionLiveChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Duplifier direction",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.canopyGlassCostChecksOnly")){if(++holdTicks>=40)try{if(FixedCanopyChunkChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Canopy Glass cost comparison",failure);}return;}
        if(!System.getProperty("vandorlabs.armRecoveryPhase","").isEmpty()){try{if(com.vandorlabs.gear.ArmRecoveryRuntimeChecks.tick(mc))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Arm durable recovery",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.joinedArmDocs")){try{if(JoinedArmDocumentation.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Joined arm documentation",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.armLiveChecks")){try{if(com.vandorlabs.gear.ArmLiveRuntimeChecks.tick(mc))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Arm live regressions",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.reactorGlassChecksOnly")){try{if(MekanismReactorGlassLiveChecks.tick(mc))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Reactor glass live checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.optionalDecorOnly")){if(OptionalDecorLiveChecks.tick(mc))mc.shutdown();return;}
        if(Boolean.getBoolean("vandorlabs.foreignBuildingChecksOnly")){try{if(ForeignBuildingLiveChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Foreign building live checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.vehicleRampChecksOnly")){try{if(VehicleRampLiveChecks.tick(mc))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Saved vehicle ramp regression",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.copySurfaceChecksOnly")){try{if(CopySurfaceLiveChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Copy surface regressions",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.copyThermalChecksOnly")){try{if(CopyThermalLiveChecks.tick(mc))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Copy Thermal Dynamics checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.taxiVisibilityChecksOnly")){try{if(TaxiVisibilityClientChecks.tick(mc))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Taxi world visibility",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.taxiLanding27ChecksOnly")){try{if(TaxiLandingClientChecks.tick(mc))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Taxi support regression",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.transmissionChecksOnly")){try{if(TransmissionRuntimeChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Transmission settings checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.artwork27ChecksOnly")){try{if(Artwork27RuntimeChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Artwork 2.7 focused checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.signChecksOnly")){try{if(VehicleSignRenderChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Carried sign rendering",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.vehicleArmObserverChecksOnly")){try{if(com.vandorlabs.vehicle.VehicleArmObserverLiveChecks.tick(mc))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Vehicle Arm observer",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.rackBatteryObserverChecksOnly")){try{if(com.vandorlabs.vehicle.RackBatteryObserverLiveChecks.tick(mc))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Rack battery observers",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.copyCompatChecksOnly")){
            if(++holdTicks<40||mc.getIntegratedServer()==null)return;
            try{mc.getIntegratedServer().callFromMainThread(()->{net.minecraft.entity.player.EntityPlayerMP p=mc.getIntegratedServer().getPlayerList().getPlayers().get(0);CopyCompatibilityRuntimeChecks.run(p.world,p);return null;}).get();}
            catch(Exception failure){throw new IllegalStateException("Copy compatibility",failure);}
            mc.shutdown();return;
        }
        if(Boolean.getBoolean("vandorlabs.thrusterFlightChecksOnly")){try{if(com.vandorlabs.vehicle.ThrusterFlightLiveChecks.tick(mc))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Thruster-only Flight",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.vehicleDuctFuelChecksOnly")){try{if(com.vandorlabs.vehicle.VehicleDuctFuelLiveChecks.tick(mc))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Fuelled Fluiduct vehicle conversion",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.vehicleResourceChecksOnly")){try{if(com.vandorlabs.vehicle.VehicleResourceLiveChecks.tick(mc))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Carried resource networks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.utility26ChecksOnly")){try{if(Utility26FocusedChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Utility 2.6 regressions",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.bridgeMachineChecksOnly")){try{if(BridgeMachineChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Bridge machine regressions",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.machineBuildDocsOnly")){try{if(FrameMachineDocumentation.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Machine build documentation",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.existingVehicleHoverChecksOnly")){
            try{if(ExistingVehicleHoverChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Actual vehicle Hover checks",failure);}return;
        }
        if(Boolean.getBoolean("vandorlabs.renderRegressionChecksOnly")){
            if(++holdTicks==40)try{VehicleInteriorVisibilityChecks.run(mc,outDir);VehicleVertexFormatRuntimeChecks.run(mc,outDir);DiagonalFilledCapChecks.run(mc,outDir);RampActiveFaceChecks.run(mc);RampControllerSlabChecks.run(mc,outDir);VehicleStatusRenderChecks.run(mc,outDir);ShaderMaterialRuntimeChecks.run(mc,outDir);System.out.println("[vandorlabs][reprolab] render-regressions PASS");mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Render regressions",failure);}return;
        }
        if(Boolean.getBoolean("vandorlabs.rampDialogChecksOnly")){try{if(RampDialogLiveChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Ramp dialog focus",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.machineJeiChecksOnly")){try{if(MachineJeiLiveChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Machine JEI focus",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.creativeCatalogChecksOnly")) {
            if(++holdTicks==40){CreativeCatalogRuntimeChecks.run();mc.shutdown();}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.blockCategoryChecksOnly")) {
            if(++holdTicks==40){onServer(mc,()->BlockAvailabilityRuntimeChecks.run(mc.getIntegratedServer().getWorld(0)));mc.shutdown();}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.machineryChecksOnly")) {
            try {if(MachineryVisualChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("machinery live checks",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.apuChecksOnly")) {
            try{if(ApuLiveChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("APU",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.largeDoorIrisChecksOnly")) {
            try{if(LargeDoorIrisChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Large Door iris",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.maxwellSoundChecksOnly")) {
            try{if(MaxwellSoundChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Maxwell sound",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.taxiWheelChecksOnly")) {
            try{if(TaxiWheelLayoutLiveChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Taxi wheels",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.glassNavigationChecksOnly")) {
            try{if(GlassNavigationPlayerChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Glass Navigation",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.glassStatusChecksOnly")) {
            try{if(GlassVehicleDisplayChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Glass Vehicle Status",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.maxwellModelChecksOnly")) {
            try{if(MaxwellModelChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Maxwell models",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.largeDoorTilingChecksOnly")) {
            try{if(LargeDoorTilingChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Large Door tiling",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.journeyMapLabelChecksOnly")) {
            try{if(JourneyMapLabelChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("JourneyMap labels",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.canopyPilotHudChecksOnly")) {
            try{if(CanopyPilotHudChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Seated canopy HUD",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.canopyDisplayChecksOnly")) {
            try{if(CanopyDisplayRuntimeChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Canopy displays",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.largeCanopyChecksOnly")) {
            try {if(LargeCanopyVisualChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("large canopy live checks",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.regularDialogChecksOnly")) {
            try {if(!vehicleStatusStarted){RegularDialogRuntimeChecks.begin(mc);vehicleStatusStarted=true;}else if(RegularDialogRuntimeChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Regular right-click dialog live checks",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.redstoneScreenFocused")){if(++holdTicks>=40)RedstoneScreenRuntimeChecks.tick(mc,outDir);return;}
        if(Boolean.getBoolean("vandorlabs.retiredGlassClientOnly")){if(++holdTicks==40)try{MoatVisualChecks.retiredGlass(mc,outDir);mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Retired glass client checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.segmentedDoorChecksOnly")){try{if(SegmentedDoorLiveChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Segmented door live checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.couplerArticulationChecksOnly")){try{if(VehicleCouplerLiveChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Coupler articulation live checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.rampAxisChecksOnly")){try{if(RampAxisLiveChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Ramp axis live checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.rftoolsBuilderChecksOnly")){try{if(RFToolsBuilderLiveChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("RFTools Builder live checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.furnitureChecksOnly")){try{if(FurnitureLiveChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Furniture live checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.navigationModuleChecksOnly")){try{if(NavigationModuleLiveChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Navigation module checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.navigationVehicleChecksOnly")){try{if(NavigationVehicleLiveChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Vehicle navigation checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.applianceChecksOnly")){try{if(ApplianceLiveChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Appliance checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.observerPerformanceOnly")){try{if(ObserverPerformanceChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Observer performance checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.navigationPerformanceOnly")){try{if(NavigationPerformanceChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Navigation performance",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.navigationWorldChecksOnly")){try{if(NavigationWorldChecks.tick(mc,outDir)){mc.shutdown();}}catch(Exception failure){throw new IllegalStateException("Navigation world checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.screenChipChecksOnly")){try{if(ScreenChipLiveChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Screen chip live checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.vehicleDesignChecksOnly")){try{if(VehicleDesignRuntimeChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Vehicle design live checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.vehicleSafeParkChecksOnly")){try{if("1".equals(System.getenv("VANDOR_LABS_VEHICLE_SAFE_PARK_ARM_ONLY"))?VehicleSafeParkArmLiveChecks.tick(mc,outDir):VehicleSafeParkLiveChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Safe Park live checks",failure);}return;}
        if(Boolean.getBoolean("vandorlabs.vehicleControllerChecksOnly")) {
            try {if(VehicleControllerRuntimeChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("Vehicle Controller live checks",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.pilotInspectionChecksOnly")) {
            try {PilotInspectionChecks.tick(mc);}catch(Exception failure){throw new IllegalStateException("Pilot Seat inspection live checks",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.canopyGlassOrderChecksOnly")) {
            if(++holdTicks<40)return; // Initialize the normal world lightmap before offscreen captures.
            try {CanopyGlassOrderRuntimeChecks.run(mc,outDir);mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("captured glass live checks",failure);}
            return;
        }
        if(state==998){
            try {if(StairDialogLiveChecks.tick(mc,outDir)&&DiagonalTrapdoorDirectionLiveChecks.tick(mc,outDir)&&MountFilterLiveChecks.tick(mc,outDir)){state=999;mc.shutdown();}}
            catch(Exception failure){throw new IllegalStateException("release placement dialogs",failure);}return;
        }
        if(Boolean.getBoolean("vandorlabs.fluidChecksOnly")) {
            try {if(FluidFocusedChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("fluid focused checks",failure);}return;
        }
        if(Boolean.getBoolean("vandorlabs.cockpitParkOnly")){
            try{if(CockpitSavedPoseChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Cockpit Park interaction",failure);}return;
        }
        if(Boolean.getBoolean("vandorlabs.cockpitTouchOnly")){
            try{if(CockpitTouchTargetChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Cockpit right touch",failure);}return;
        }
        if(Boolean.getBoolean("vandorlabs.cockpitChecksOnly")) {
            try {if(CockpitFocusedChecks.tick(mc,outDir))mc.shutdown();}catch(Exception failure){throw new IllegalStateException("cockpit focused checks",failure);}return;
        }
        if(Boolean.getBoolean("vandorlabs.doorAppearanceChecksOnly")){try{if(DoorAppearanceLiveChecks.tick(mc,outDir))mc.shutdown();}catch(Exception e){throw new IllegalStateException("door appearance checks",e);}return;}
        if(Boolean.getBoolean("vandorlabs.glassDisplayOrderOnly")) {
            try {if((Boolean.getBoolean("vandorlabs.glassExistingScene")||GlazingFeatureChecks.tick(mc,outDir))&&GlassNativeSceneChecks.tick(mc,outDir)){if(!Boolean.getBoolean("vandorlabs.glassExistingScene"))GlassDisplayOrderChecks.run(mc,outDir);mc.shutdown();}}
            catch(Exception failure){throw new IllegalStateException("glass display order checks",failure);}return;
        }
        if(Boolean.getBoolean("vandorlabs.armDuctFlowOnly")){
            try{if(com.vandorlabs.gear.ArmDuctFlowChecks.tick(mc))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Arm duct flow",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.cornerWallOnly")){
            try{if(CornerWallLiveChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Corner wall fixture",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.joinedDoorRenderOnly")){
            try{if(JoinedDoorRenderChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Joined door edge culling",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.rftoolsArmOnly")){
            try{if(com.vandorlabs.gear.RFToolsArmLiveChecks.tick(mc))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("RFTools arm",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.diagonalCornerOnly")){
            try{if(DiagonalCornerLiveChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Diagonal corner glass",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.cornerStackOnly")){
            try{if(CornerStackLiveChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Corner glass stack",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.doorSurfaceArmOnly")){
            try{if(com.vandorlabs.gear.DoorSurfaceArmLiveChecks.tick(mc))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Door surface arm",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.doorJoinOnly")){
            try{if(com.vandorlabs.blocks.LargeDoorJoinPlacementChecks.tick(mc))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Large Door join placement",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.armConduitPowerOnly")){
            try{if(com.vandorlabs.gear.ArmConduitPowerChecks.tick(mc))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Arm conduit power",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.cornerGlassOnly")){
            try{if(CornerGlassLiveChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Corner glass fixture",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.glassAppearanceChecksOnly")) {
            try {if(GlassVisualChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("glass live checks",failure);}
            return;
        }
        if (Boolean.getBoolean("vandorlabs.pilotSeatChecksOnly")) {
            PilotSeatRuntimeChecks.tick(mc, outDir);
            return;
        }
        if (Boolean.getBoolean("vandorlabs.vehicleMotionChecksOnly")) {
            try {if(VehicleMotionRuntimeChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("vehicle motion live checks",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.followupChecksOnly")) {
            if(followupsFinished){mc.shutdown();return;}
            try {
                boolean done=false;
                if(followupStage==0){
                    mc.displayGuiScreen(null);mc.setIngameFocus();
                    if(!vehicleStatusStarted){MoatVisualChecks.begin(mc);vehicleStatusStarted=true;}
                    else done=MoatVisualChecks.tick(mc,outDir);
                }else if(followupStage==1){
                    if(!vehicleStatusStarted){PulseScreenRuntimeChecks.begin(mc);vehicleStatusStarted=true;}
                    else done=PulseScreenRuntimeChecks.tick(mc,outDir);
                }else if(followupStage==2){
                    mc.displayGuiScreen(null);mc.setIngameFocus();
                    if(!vehicleStatusStarted){HoverClientRuntimeChecks.begin(mc);vehicleStatusStarted=true;}
                    else done=HoverClientRuntimeChecks.tick(mc,outDir);
                }else if(followupStage==3)done=LargeCanopyVisualChecks.tick(mc,outDir);
                else if(followupStage==4)done=VehicleTaxiRuntimeChecks.tick(mc,outDir);
                if(done){followupStage++;vehicleStatusStarted=false;mc.displayGuiScreen(null);}
            }catch(Exception failure){
                followupFailures.add("stage="+followupStage+": "+failure);
                System.err.println("[vandorlabs][reprolab] followups stage="+followupStage+" FAIL");failure.printStackTrace();
                followupStage++;vehicleStatusStarted=false;mc.displayGuiScreen(null);
            }
            if(followupStage==5){
                followupsFinished=true;
                if(org.lwjgl.input.Mouse.isGrabbed())followupFailures.add("Lab client captured the desktop mouse");
                if(!followupFailures.isEmpty())throw new IllegalStateException("Follow-up live failures: "+followupFailures);
                System.out.println("[vandorlabs][reprolab] followups-client PASS sequential-one-client native-mouse-ungrabbed");mc.shutdown();
            }
            return;
        }
        if(Boolean.getBoolean("vandorlabs.hoverControlsChecksOnly")) {
            mc.displayGuiScreen(null);mc.setIngameFocus();
            try {if(!vehicleStatusStarted){HoverClientRuntimeChecks.begin(mc);vehicleStatusStarted=true;}else if(HoverClientRuntimeChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Hover controls live checks",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.splitDiagonalChecksOnly")) {
            try {if(!vehicleStatusStarted){SplitDiagonalScreenChecks.begin(mc);vehicleStatusStarted=true;}else if(SplitDiagonalScreenChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception ex){throw new IllegalStateException("Split and diagonal screen checks",ex);}return;
        }
        if(Boolean.getBoolean("vandorlabs.screenModeChecksOnly")) {
            try {if(!vehicleStatusStarted){ScreenModeTransitionRuntimeChecks.begin(mc);vehicleStatusStarted=true;}else if(ScreenModeTransitionRuntimeChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Screen mode live checks",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.cruiseChecksOnly")){
            try{if(com.vandorlabs.vehicle.CruiseRuntimeChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Maxwell cruise checks",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.pulseScreenChecksOnly")) {
            try {if(!vehicleStatusStarted){PulseScreenRuntimeChecks.begin(mc);vehicleStatusStarted=true;}else if(PulseScreenRuntimeChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Pulse screen live checks",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.moatChecksOnly")) {
            mc.displayGuiScreen(null);mc.setIngameFocus();
            try {if(!vehicleStatusStarted){MoatVisualChecks.begin(mc);vehicleStatusStarted=true;}else if(MoatVisualChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("Moat live checks",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.wheelMotionChecksOnly")) {
            mc.displayGuiScreen(null);mc.setIngameFocus();
            try {if(!vehicleStatusStarted){WheelMotionRuntimeChecks.begin(mc);vehicleStatusStarted=true;}else if(WheelMotionRuntimeChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("wheel motion live checks",failure);}
            return;
        }
        if(Boolean.getBoolean("vandorlabs.vehicleStatusChecksOnly")) {
            mc.displayGuiScreen(null);mc.setIngameFocus();
            try {if(!vehicleStatusStarted){VehicleStatusClientRuntimeChecks.begin(mc);vehicleStatusStarted=true;}else if(VehicleStatusClientRuntimeChecks.tick(mc,outDir)){VehicleStatusClientRuntimeChecks.nativeState(mc);mc.shutdown();}}
            catch(Exception failure){throw new IllegalStateException("vehicle status live checks",failure);}
            return;
        }
        if (Boolean.getBoolean("vandorlabs.vehicleTaxiChecksOnly")) {
            try {if(VehicleTaxiRuntimeChecks.tick(mc,outDir))mc.shutdown();}
            catch(Exception failure){throw new IllegalStateException("vehicle taxi live checks",failure);}
            return;
        }
        if (Boolean.getBoolean("vandorlabs.vehicleChecksOnly")) {
            VehicleRuntimeChecks.tick(mc, outDir);
            return;
        }
        if(Boolean.getBoolean("vandorlabs.existingWorldChecks")) {
            mc.displayGuiScreen(null);
            holdTicks++;
            if(Boolean.getBoolean("vandorlabs.checkTurntableRotation"))try{if(!ExistingTurntableRuntimeChecks.tick(mc,holdTicks,outDir))return;}catch(Exception failure){throw new IllegalStateException("existing-world turntable checks",failure);}
            if(Boolean.getBoolean("vandorlabs.checkAutopilotStart"))try{if(!ExistingAutopilotStartChecks.tick(mc))return;}catch(Exception failure){throw new IllegalStateException("existing autopilot start checks",failure);}
            if(holdTicks==1&&Boolean.getBoolean("vandorlabs.checkCanopyGlassOrder"))try{CanopyGlassOrderRuntimeChecks.run(mc,outDir);}catch(Exception failure){throw new IllegalStateException("canopy glass order checks",failure);}
            if(Boolean.getBoolean("vandorlabs.checkCanopyCollisionQueries"))try{if(!CanopyCollisionQueryRuntimeChecks.tick(mc,outDir))return;}catch(Exception failure){throw new IllegalStateException("canopy collision query checks",failure);}
            if(Boolean.getBoolean("vandorlabs.checkVehicleAnimation"))try{if(!ExistingVehicleAnimationRuntimeChecks.tick(mc,holdTicks,outDir))return;}catch(Exception failure){throw new IllegalStateException("existing-world vehicle animation checks",failure);}
            if(Boolean.getBoolean("vandorlabs.checkVehiclePerformance"))try{if(!ExistingVehiclePerformanceChecks.tick(mc,holdTicks,outDir))return;}catch(Exception failure){throw new IllegalStateException("existing-world vehicle performance checks",failure);}
            if(Boolean.getBoolean("vandorlabs.checkSharedCanopyRetraction"))try{if(!ExistingSharedCanopyChecks.tick(mc,holdTicks))return;}catch(Exception failure){throw new IllegalStateException("existing-world shared canopy checks",failure);}
            if(Boolean.getBoolean("vandorlabs.checkCanopyClose"))try{if(!ExistingCanopyCloseChecks.tick(mc,holdTicks,outDir))return;}catch(Exception failure){throw new IllegalStateException("existing-world canopy close checks",failure);}
            if(Boolean.getBoolean("vandorlabs.checkSeatedScreen"))try{if(!ExistingSeatedScreenChecks.tick(mc,holdTicks,outDir))return;}catch(Exception failure){throw new IllegalStateException("existing-world seated screen checks",failure);}
            if(Boolean.getBoolean("vandorlabs.checkVehicleParking"))try{if(!ExistingVehicleParkingChecks.tick(mc,holdTicks))return;}catch(Exception failure){throw new IllegalStateException("existing-world parking checks",failure);}
            if(holdTicks>=200){System.out.println("[vandorlabs][reprolab] existing-world-load PASS");mc.shutdown();}
            return;
        }
        // launchIntegratedServer can install its post-load pause screen one
        // tick after the world first becomes non-null.  Keep the lab in the
        // actual game view instead of accidentally photographing that GUI.
        if (state < 4 && mc.currentScreen != null) {
            mc.displayGuiScreen(null);
            mc.setIngameFocus();
        }

        switch (state) {
            case 4100:
                if(--holdTicks>0)break;
                if(!(mc.currentScreen instanceof GuiProgrammableWall))throw new IllegalStateException("diagonal glass dialog failed to open");
                GuiProgrammableWall diagonalGlassGui=(GuiProgrammableWall)mc.currentScreen;
                diagonalGlassGui.choose(HousingTextureList.CANOPY_GLASS_BASE+12);
                diagonalGlassGui.actionPerformed(new net.minecraft.client.gui.GuiButton(105,0,0,"Size"));
                diagonalGlassGui.actionPerformed(new net.minecraft.client.gui.GuiButton(112,0,0,"Join"));
                state=4101;holdTicks=30;break;
            case 4101:
                if(--holdTicks>0)break;
                boolean glassSettingsApplied;
                try{glassSettingsApplied=mc.getIntegratedServer().callFromMainThread(()->{
                    TileEntityAnimatedScreenSelector checkedGlass=(TileEntityAnimatedScreenSelector)mc.getIntegratedServer().getWorld(0).getTileEntity(new BlockPos(GALLERY_X,GALLERY_Y+1,-18));
                    return checkedGlass.getGlassShade()==12&&checkedGlass.getGlassMaterial()==-1&&checkedGlass.isDiagonalFullWidth()&&checkedGlass.getDiagonalJoin()==1;
                }).get();
                }catch(Exception failure){throw new IllegalStateException("Reading diagonal glass GUI settings",failure);}
                if(!glassSettingsApplied)throw new IllegalStateException("diagonal glass GUI changes did not reach the server");
                saveNamed(mc,"programmable_diagonal_glass_gui");
                System.out.println("[vandorlabs][reprolab] diagonal-joins-live PASS");state=999;mc.shutdown();break;
            case 4006:
                if(--holdTicks>0)break;
                EscalatorRuntimeChecks.finishPlayerRide(mc);escalatorRidesDone++;state=2;holdTicks=20;break;
            case 4005:
                if(--holdTicks>0)break;
                if(!EscalatorRuntimeChecks.rideReady(mc))break;
                EscalatorRuntimeChecks.stopPlayerRide(mc);state=4006;holdTicks=20;break;
            case 4004: CanopyRuntimeChecks.tick(mc,outDir);break;
            case 4003: ProgrammableArmorRuntimeChecks.tick(mc,outDir);break;
            case 4002: MovedDoorRuntimeChecks.tick(mc,outDir);break;
            case 4001: RedstoneScreenRuntimeChecks.tick(mc,outDir);break;
            case 4000: ChannelListGuiChecks.tick(mc,outDir);break;
            case 0:
                // Entered the world.
                state = 1;
                tick = 0;
                mc.displayGuiScreen(null);
                mc.setIngameFocus();
                mc.gameSettings.hideGUI = true;
                mc.gameSettings.thirdPersonView = 0;
                mc.gameSettings.renderDistanceChunks = 6;
                if(Boolean.getBoolean("vandorlabs.connectionAcceptanceOnly")) {
                    mc.gameSettings.fovSetting=30;
                    mc.gameSettings.renderDistanceChunks=2;
                    mc.gameSettings.clouds=0;
                    mc.gameSettings.enableVsync=false;
                    mc.gameSettings.limitFramerate=60;
                    mc.setIngameNotInFocus();
                    mc.player.movementInput=new net.minecraft.util.MovementInput();
                }
                mc.getTutorial().setStep(TutorialSteps.NONE);
                EntityPlayer p = mc.player;
                p.capabilities.isFlying = true;
                System.out.println("[vandorlabs][reprolab] world loaded");
                break;
            case 1:
                // Let chunks generate.
                if (++tick > 80) {
                    if(Boolean.getBoolean("vandorlabs.lightChecksOnly")){
                        if(!LightOcclusionChecks.ready(mc))break;
                        LightOcclusionChecks.run(outDir);state=999;mc.shutdown();break;
                    }
                    build();
                    tick = 0;
                    state = 2;
                    holdTicks = 20;
                }
                break;
            case 2:
                if (--holdTicks > 0) {
                    break;
                }
                if(Boolean.getBoolean("vandorlabs.redstoneInversionChecksOnly") || Boolean.getBoolean("vandorlabs.doorChecksOnly")){mc.shutdown();return;}
                if(Boolean.getBoolean("vandorlabs.rampChecksOnly") && escalatorRidesDone<5){
                    EscalatorRuntimeChecks.beginPlayerRide(mc);state=4005;holdTicks=80;break;
                }
                if(Boolean.getBoolean("vandorlabs.documentationDoorGif") || Boolean.getBoolean("vandorlabs.documentationAnimations")) {
                    mc.gameSettings.clouds=0;
                    mc.gameSettings.renderDistanceChunks=2;
                    mc.gameSettings.limitFramerate=120;
                    documentationScenes=DocumentationAnimationCapture.scenes(Boolean.getBoolean("vandorlabs.documentationAnimations"));
                    beginDocumentationScene(mc);
                    break;
                }
                if(Boolean.getBoolean("vandorlabs.canopyChecksOnly")){mc.gameSettings.hideGUI=false;state=4004;break;}
                if(Boolean.getBoolean("vandorlabs.armorChecksOnly")){mc.gameSettings.hideGUI=false;state=4003;break;}
                if(Boolean.getBoolean("vandorlabs.movedDoorChecksOnly")){mc.gameSettings.hideGUI=false;state=4002;break;}
                if(Boolean.getBoolean("vandorlabs.redstoneScreenChecksOnly")){mc.gameSettings.hideGUI=false;state=4001;break;}
                if(Boolean.getBoolean("vandorlabs.channelGuiChecksOnly")){mc.gameSettings.hideGUI=false;state=4000;break;}
                if(Boolean.getBoolean("vandorlabs.dialogChecksOnly")) {
                    mc.gameSettings.hideGUI=false;state=11;holdTicks=GUI_SETTLE_TICKS;break;
                }
                if(Boolean.getBoolean("vandorlabs.lightPickerChecksOnly")) {
                    mc.gameSettings.hideGUI=false;
                    openLightPicker(mc);state=19;holdTicks=GUI_SETTLE_TICKS;break;
                }
                if(!Boolean.getBoolean("vandorlabs.diagonalJoinChecksOnly") && !Boolean.getBoolean("vandorlabs.connectionAcceptanceOnly")) {
                if(!LightOcclusionChecks.ready(mc))break;
                LightOcclusionChecks.run(outDir);
                PilotSeatRuntimeChecks.check(mc);
                if(Boolean.getBoolean("vandorlabs.lightChecksOnly")){mc.shutdown();return;}
                ProgrammableRenderBenchmark.run(outDir);
                if (Boolean.getBoolean("vandorlabs.benchmarkOnly")) {
                    state=999; // Shutdown is asynchronous; do not rerun probes on the next tick.
                    mc.shutdown();
                    return;
                }
                if (Boolean.getBoolean("vandorlabs.duplifierChecksOnly")) {
                    mc.gameSettings.hideGUI = false;
                    state = 28;
                    holdTicks = GUI_SETTLE_TICKS;
                    break;
                }
                }
                if(Boolean.getBoolean("vandorlabs.connectionAcceptanceOnly"))FlatPanelJoinRuntimeChecks.check(mc.player);
                if(System.getProperty("vandorlabs.reproShotPrefix","").startsWith("gallery_close_control_")){TwinPowerLeverChecks.checkModels(mc);RockerSwitchChecks.checkModels(mc);}
                if(SHOTS.isEmpty())throw new IllegalStateException("No gallery shots match prefix '"+System.getProperty("vandorlabs.reproShotPrefix","")+"'; use a focus defined in test_viewscreen.sh or run_windows.py");
                Shot firstShot=SHOTS.get(shotIndex);
                if(firstShot.name.equals("gallery_distant_geometry")) {
                    mc.gameSettings.renderDistanceChunks=12;
                    // Compile the new scene nearby before testing its distant visibility.
                    beginShot(mc,new Shot(firstShot.name,firstShot.x,firstShot.y,-34,0,2),true);
                } else beginShot(mc,firstShot,true);
                state = 3;
                holdTicks = Boolean.getBoolean("vandorlabs.trapdoorChecksOnly") || Boolean.getBoolean("vandorlabs.storageChecksOnly")
                        || SHOTS.get(shotIndex).name.startsWith("utility24_") || SHOTS.get(shotIndex).name.startsWith("utility22_") || SHOTS.get(shotIndex).name.startsWith("turntable_") || SHOTS.get(shotIndex).name.startsWith("modular_gear_") || SHOTS.get(shotIndex).name.equals("gallery_distant_geometry")?100:CAPTURE_SETTLE_TICKS;
                break;
            case 3:
                if(pendingGallery!=null) {
                    if(!pendingGalleryBuild.isDone() || !galleryChunksReady(mc.world)) {
                        if(++pendingGalleryTicks>400)throw new IllegalStateException("Gallery chunks did not arrive after teleport");
                        break;
                    }
                    try {pendingGalleryBuild.get();} catch(Exception e) {throw new IllegalStateException("Server gallery construction failed",e);}
                    pendingGallery=null;
                    cameraChangedAtFrame=renderedFrames;
                    holdTicks=Math.max(holdTicks,Boolean.getBoolean("vandorlabs.connectionAcceptanceOnly")?4:60);
                    System.out.println("[vandorlabs][reprolab] focused-gallery-chunks PASS");
                }
                if (--holdTicks > 0) {
                    break;
                }
                // Catch-up ticks can exhaust the delay without drawing a frame.
                // Never save the previous camera's framebuffer under this shot's name.
                if(renderedFrames-cameraChangedAtFrame<2)break;
                Shot s = SHOTS.get(shotIndex);
                if(s.name.equals("utility22_card_mounts")&&!TokenSlotToggleRuntimeCheck.done()){if(++pendingGalleryTicks>600)throw new IllegalStateException("Token toggle return test timed out");break;}
                if(s.name.startsWith("joined_texture_")&&!(mc.world.getTileEntity(new BlockPos(550,32,120)) instanceof TileEntityAnimatedScreenSelector)){if(++pendingGalleryTicks>600)throw new IllegalStateException("Joined texture fixture did not arrive");break;}
                if(s.name.startsWith("turntable_")&&!TurntableDialogRuntimeChecks.ready(mc,s.name.startsWith("turntable_large_")?new BlockPos(779,31,120):new BlockPos(341,31,120))){if(++pendingGalleryTicks>600)throw new IllegalStateException("Turntable chunks/snapshot did not arrive");break;}
                if(s.name.equals("turntable_floor")&&!TurntableMovementRuntimeChecks.done()){
                    try{if(TurntableMovementRuntimeChecks.step(mc)){beginShot(mc,s,false);holdTicks=100;}}catch(Exception failure){throw new IllegalStateException("Turntable normal movement",failure);}break;
                }
                if(s.name.startsWith("modular_gear_")&&!ModularGearDialogRuntimeChecks.ready(mc,s.name)){if(++pendingGalleryTicks>600)throw new IllegalStateException("Modular gear chunks/assembly did not arrive");break;}
                if(s.name.equals("utility22_blocks"))UtilityItemRuntimeChecks.checkTankRenderState(mc);
                if(s.name.startsWith("gallery_acceptance_") && !ConnectionAcceptance.ready(mc.world,s.name,GALLERY_X,GALLERY_Y)) {
                    if(++pendingGalleryTicks>400)throw new IllegalStateException("Acceptance fixture did not synchronize: "+s.name);
                    break;
                }
                if(s.name.equals("gallery_distant_geometry") && SHOTS.size()==1 && !distantReady) {
                    saveNamed(mc,"distant_geometry_near");
                    beginShot(mc,new Shot("distance_camera",s.x,s.y,s.z,s.yaw,s.pitch),false);
                    distantReady=true;holdTicks=100;break;
                }
                if(s.name.equals("gallery_v12_door_fit") || s.name.equals("gallery_v12_door_tile")) {
                    TileEntity rawDoor=mc.world.getTileEntity(new BlockPos(GALLERY_X,GALLERY_Y+1,-18));
                    if(!(rawDoor instanceof com.vandorlabs.tiles.TileEntitySpaceDoor))throw new IllegalStateException("Door material gallery fixture disappeared");
                    com.vandorlabs.tiles.TileEntitySpaceDoor door=(com.vandorlabs.tiles.TileEntitySpaceDoor)rawDoor;
                    if(door.getFaceTexture()!=com.vandorlabs.tiles.CustomBlockMaterials.choice(new ItemStack(Blocks.BRICK_BLOCK)) || door.isTileTexture()!=s.name.endsWith("_tile"))throw new IllegalStateException("Door material gallery settings did not synchronize");
                }
                if(s.name.equals("gallery_storage_sets"))StorageRuntimeChecks.client(mc,GALLERY_X,GALLERY_Y);
                if(s.name.startsWith("gallery_trapdoor_followup_"))TrapdoorMaterialRuntimeChecks.checkScene(mc,s.name.substring("gallery_trapdoor_followup_".length()),GALLERY_X,GALLERY_Y);
                if(s.name.startsWith("gallery_trapdoor_v_") || s.name.contains("diagonal_opposite_slopes") || s.name.contains("diagonal_reversed_plane"))TrapdoorGallery.checkOutside(mc.world,(com.vandorlabs.tiles.TileEntityProgrammableTrapdoor)mc.world.getTileEntity(new BlockPos(GALLERY_X-1,GALLERY_Y+2,-18)),s.name.startsWith("gallery_trapdoor_v_") || s.name.contains("opposite_slopes"));
                if(s.name.startsWith("gallery_trapdoor_stagger_halfwidth_") || s.name.startsWith("gallery_trapdoor_stagger_shallow_")) {
                    com.vandorlabs.tiles.TileEntityProgrammableTrapdoor root=(com.vandorlabs.tiles.TileEntityProgrammableTrapdoor)mc.world.getTileEntity(new BlockPos(GALLERY_X-1,GALLERY_Y+2,-18));
                    if(root==null || root.group().size()!=4 || root.getPosition()!=(s.name.contains("_shallow_")?2:0))throw new IllegalStateException("staggered mode did not synchronize a four-leaf group");
                    System.out.println("[vandorlabs][reprolab] diagonal-staggered-mode-runtime PASS "+s.name);
                }
                if(s.name.startsWith("gallery_trapdoor_patch_"))TrapdoorGallery.checkPatch(mc.world,s.name.substring("gallery_trapdoor_".length()),GALLERY_X,GALLERY_Y);
                if(s.name.contains("next_sliding_"))TrapdoorGallery.checkSlidingMountOverlap(mc.world,GALLERY_X,GALLERY_Y);
                if(s.name.contains("vanilla_alignment"))TrapdoorGallery.checkVanillaAlignment(mc.world,GALLERY_X,GALLERY_Y);
                if(s.name.contains("opposing_next_"))TrapdoorGallery.checkOpposing(mc.world,GALLERY_X,GALLERY_Y);
                if(s.name.equals("gallery_distant_geometry"))checkDistantGeometry(mc);
                save(mc, s);
                if(s.name.equals("utility22_blocks"))try{StorageStatusVisualChecks.run(mc,outDir);}catch(Exception failure){throw new IllegalStateException("storage meters",failure);}
                if(s.name.equals("utility22_card_mounts"))try{TokenSlotVisualChecks.gui(mc,outDir);}catch(Exception failure){throw new IllegalStateException("token mount dialog",failure);}
                if(s.name.equals("utility22_cockpit_0"))try{CockpitDialogRuntimeChecks.run(mc,outDir);CockpitAnimationDocumentation.run(mc,outDir);TurntablePerformanceRuntimeChecks.render(mc,outDir);}catch(Exception failure){throw new IllegalStateException("cockpit dialogs",failure);}
                if(s.name.equals("turntable_floor"))try{TurntableDialogRuntimeChecks.run(mc,outDir);}catch(Exception failure){throw new IllegalStateException("turntable dialog",failure);}
                if(s.name.equals("modular_gear_0_deployed"))try{ModularGearDialogRuntimeChecks.run(mc,outDir);}catch(Exception failure){throw new IllegalStateException("modular gear dialog",failure);}
                if(s.name.equals("modular_gear_3_deployed"))try{ModularWheelVisualChecks.run(mc,outDir);}catch(Exception failure){throw new IllegalStateException("modular wheel animation",failure);}
                if(s.name.equals("gallery_distant_geometry") && SHOTS.size()==1) {
                    state=999;mc.shutdown();return;
                }
                shotIndex++;
                if (shotIndex < SHOTS.size()) {
                    Shot next = SHOTS.get(shotIndex);
                    beginShot(mc, next, false);
                    holdTicks = next.name.startsWith("utility22_") || next.name.startsWith("utility24_") || next.name.startsWith("turntable_") || next.name.startsWith("modular_gear_") || next.name.equals("gallery_v12_gear_four") ? 100
                            : next.name.endsWith("opening_mid") ? 4
                            : Boolean.getBoolean("vandorlabs.connectionAcceptanceOnly") ? 4
                            : next.name.startsWith("gallery_") ? 60
                            : CAPTURE_SETTLE_TICKS;
                } else {
                    writeManifest();
                    if(System.getProperty("vandorlabs.reproShotPrefix","").equals("utility22_card_mounts")){
                        mc.gameSettings.hideGUI=false;state=998;return;
                    }
                    if(System.getProperty("vandorlabs.reproShotPrefix","").equals("utility22_cockpit")){
                        state=999;mc.shutdown();return;
                    }
                    if(Boolean.getBoolean("vandorlabs.connectionAcceptanceOnly")) {
                        System.out.println("[vandorlabs][reprolab] connection-acceptance PASS "+SHOTS.size()+" pages");
                        state=999;mc.shutdown();return;
                    }
                    if(Boolean.getBoolean("vandorlabs.diagonalJoinChecksOnly")){
                        BlockPos at=new BlockPos(GALLERY_X,GALLERY_Y+1,-18);mc.gameSettings.hideGUI=false;
                        mc.world.setBlockState(at,ModBlocks.PROGRAMMABLE_DIAGONAL_GLASS.getDefaultState(),3);
                        mc.getIntegratedServer().addScheduledTask(()->{
                            World w=mc.getIntegratedServer().getWorld(0);w.setBlockState(at,ModBlocks.PROGRAMMABLE_DIAGONAL_GLASS.getDefaultState(),3);
                            EntityPlayerMP player=mc.getIntegratedServer().getPlayerList().getPlayerByUsername(mc.player.getName());
                            player.connection.setPlayerLocation(at.getX(),at.getY(),at.getZ()-2,0,0);
                            player.openGui(com.vandorlabs.VandorLabs.instance,com.vandorlabs.GuiHandler.GUI_ANIMATED_SCREEN_SELECTOR,w,at.getX(),at.getY(),at.getZ());
                        });state=4100;holdTicks=30;return;
                    }
                    if(System.getProperty("vandorlabs.reproShotPrefix","").startsWith("gallery_catalog_") || System.getProperty("vandorlabs.reproShotPrefix","").startsWith("gallery_close_control_")) {
                        state=999;mc.shutdown();return;
                    }
                    beginShot(mc, new Shot("gui_return", CONSOLE.getX() + 0.5D,
                            Y + 1.0D - 1.62D, CONSOLE.getZ() - 2.5D,
                            0.0F, -90.0F), false);
                    state = Boolean.getBoolean("vandorlabs.storageChecksOnly")?100:Boolean.getBoolean("vandorlabs.trapdoorChecksOnly")?49:11;
                    holdTicks = 40;
                }
                break;
            case 299:
                if(--holdTicks>0)break;
                state=300;break;
            case 300:
                if(documentationCapture.isFinished()) {
                    if(++documentationIndex<documentationScenes.size())beginDocumentationScene(mc);
                    else {
                        if(Boolean.getBoolean("vandorlabs.rampChecksOnly") || (Boolean.getBoolean("vandorlabs.canopyAnimationChecksOnly") || Boolean.getBoolean("vandorlabs.gearAnimationChecksOnly"))){state=999;mc.shutdown();break;}
                        beginShot(mc,new Shot("documentation_item_camera",GALLERY_X+.7,GALLERY_Y+1D-1.62D+.75,-19.8,12,29),false);
                        mc.getIntegratedServer().addScheduledTask(()->buildGalleryStage(mc.getIntegratedServer().getWorld(0),"gallery_close_display_diagonal_up"));
                        mc.gameSettings.hideGUI=false;
                        for(int slot=0;slot<9;slot++)mc.player.inventory.setInventorySlotContents(slot,ItemStack.EMPTY);
                        mc.player.inventory.setInventorySlotContents(0,new ItemStack(ModBlocks.PROGRAMMABLE_DIAGONAL_SCREEN));
                        mc.player.inventory.currentItem=0;state=301;holdTicks=40;
                    }
                }
                break;
            case 301:
                if(--holdTicks>0)break;
                saveNamed(mc,"diagonal_screen_item_hotbar");state=999;mc.shutdown();return;
            case 11:
                if (--holdTicks > 0) break;
                rebuildGuiFixture(mc, CONSOLE, ModBlocks.PROGRAMMABLE_CONSOLE);
                TileEntity raw = mc.world.getTileEntity(CONSOLE);
                if (!(raw instanceof TileEntityAnimatedScreenSelector)) {
                    throw new IllegalStateException("console tile unavailable for GUI shot");
                }
                mc.gameSettings.hideGUI = false;
                mc.displayGuiScreen(new GuiAnimatedScreenSelector(
                        mc.player.inventory, (TileEntityAnimatedScreenSelector) raw));
                System.out.println("[vandorlabs][reprolab] console selector GUI opened");
                state = 4;
                holdTicks = GUI_SETTLE_TICKS;
                break;
            case 4:
                if (--holdTicks > 0) {
                    break;
                }
                saveNamed(mc, "console_gui");
                ((GuiAnimatedScreenSelector)mc.currentScreen).actionPerformed(new net.minecraft.client.gui.GuiButton(91,0,0,""));
                state=110;holdTicks=GUI_SETTLE_TICKS;
                break;
            case 110:
                if(--holdTicks>0)break;
                saveNamed(mc,"console_controls_gui");
                ((GuiAnimatedScreenSelector)mc.currentScreen).actionPerformed(new net.minecraft.client.gui.GuiButton(92,0,0,""));
                state=111;holdTicks=GUI_SETTLE_TICKS;
                break;
            case 111:
                if(--holdTicks>0)break;
                saveNamed(mc,"console_housing_gui");
                rebuildGuiFixture(mc, HALF_CONSOLE, ModBlocks.PROGRAMMABLE_HALF_CONSOLE);
                TileEntity halfRaw = mc.world.getTileEntity(HALF_CONSOLE);
                if (!(halfRaw instanceof TileEntityAnimatedScreenSelector)) {
                    throw new IllegalStateException("half-console tile unavailable for GUI shot");
                }
                mc.displayGuiScreen(new GuiProgrammableHalfConsole(mc.player.inventory,
                        (TileEntityAnimatedScreenSelector) halfRaw));
                state = 5;
                holdTicks = GUI_SETTLE_TICKS;
                break;
            case 5:
                if (--holdTicks > 0) {
                    break;
                }
                saveNamed(mc, "half_console_gui");
                rebuildGuiFixture(mc, INPUT_WALL, ModBlocks.PROGRAMMABLE_INPUT);
                TileEntity inputRaw = mc.world.getTileEntity(INPUT_WALL);
                if (!(inputRaw instanceof TileEntityAnimatedScreenSelector)) {
                    throw new IllegalStateException("input tile unavailable for GUI shot");
                }
                mc.displayGuiScreen(new GuiProgrammableInput(mc.player.inventory,
                        (TileEntityAnimatedScreenSelector) inputRaw));
                state = 6;
                holdTicks = GUI_SETTLE_TICKS;
                break;
            case 6:
                if (--holdTicks > 0) break;
                saveNamed(mc, "input_gui");
                rebuildGuiFixture(mc, FULL_INPUT_WALL, ModBlocks.PROGRAMMABLE_FULL_INPUT);
                TileEntity fullRaw = mc.world.getTileEntity(FULL_INPUT_WALL);
                if (!(fullRaw instanceof TileEntityAnimatedScreenSelector)) {
                    throw new IllegalStateException("full-input tile unavailable for GUI shot");
                }
                mc.displayGuiScreen(new GuiAnimatedScreenSelector(mc.player.inventory,
                        (TileEntityAnimatedScreenSelector) fullRaw));
                state = 7;
                holdTicks = GUI_SETTLE_TICKS;
                break;
            case 7:
                if (--holdTicks > 0) break;
                saveNamed(mc, "full_input_gui");
                rebuildGuiFixture(mc,SELECTOR,ModBlocks.ANIMATED_SCREEN_SELECTOR);
                mc.displayGuiScreen(new GuiAnimatedScreenSelector(mc.player.inventory,(TileEntityAnimatedScreenSelector)mc.world.getTileEntity(SELECTOR)));
                state=143;holdTicks=GUI_SETTLE_TICKS;break;
            case 143:
                if(--holdTicks>0)break;
                saveNamed(mc,"screen_gui");
                BlockPos porthole = WALL_DISPLAY.east();
                rebuildGuiFixture(mc, porthole, ModBlocks.PROGRAMMABLE_PORTHOLE_WALL);
                TileEntity wallRaw = mc.world.getTileEntity(porthole);
                if (!(wallRaw instanceof TileEntityAnimatedScreenSelector)) {
                    throw new IllegalStateException("wall tile unavailable for GUI shot");
                }
                mc.displayGuiScreen(new GuiProgrammableWall(mc.player.inventory,
                        (TileEntityAnimatedScreenSelector) wallRaw));
                state = 15;
                holdTicks = GUI_SETTLE_TICKS;
                break;
            case 15:
                if (--holdTicks > 0) break;
                saveNamed(mc, "programmable_wall_gui");
                BlockPos diagonalWall = WALL_DISPLAY.add(7, 0, 0);
                rebuildGuiFixture(mc, diagonalWall,
                        ModBlocks.PROGRAMMABLE_DIAGONAL_WALL);
                TileEntity diagonalRaw = mc.world.getTileEntity(diagonalWall);
                if (!(diagonalRaw instanceof TileEntityAnimatedScreenSelector))
                    throw new IllegalStateException("diagonal wall tile unavailable");
                ((TileEntityAnimatedScreenSelector) diagonalRaw)
                        .setDiagonalFullWidth(true);
                mc.displayGuiScreen(new GuiProgrammableWall(mc.player.inventory,
                        (TileEntityAnimatedScreenSelector) diagonalRaw));
                state = 30;
                holdTicks = GUI_SETTLE_TICKS;
                break;
            case 30:
                if (--holdTicks > 0) break;
                saveNamed(mc, "programmable_diagonal_width_gui");
                rebuildGuiFixture(mc, CONTROL, ModBlocks.PROGRAMMABLE_BLOCK);
                TileEntity blockRaw = mc.world.getTileEntity(CONTROL);
                if (!(blockRaw instanceof TileEntityAnimatedScreenSelector))
                    throw new IllegalStateException("programmable block tile unavailable");
                mc.displayGuiScreen(new GuiProgrammableWall(mc.player.inventory,
                        (TileEntityAnimatedScreenSelector) blockRaw));
                state = 16;
                holdTicks = GUI_SETTLE_TICKS;
                break;
            case 16:
                if (--holdTicks > 0) break;
                saveNamed(mc, "programmable_block_gui");
                TileEntityAnimatedScreenSelector faceTile = (TileEntityAnimatedScreenSelector)mc.world.getTileEntity(CONTROL);
                faceTile.setFaceTextures(new com.vandorlabs.tiles.FaceTextures(true, new int[]{-1,1,3,-1,4,-1}));
                mc.displayGuiScreen(new GuiProgrammableWall(mc.player.inventory, faceTile));
                state = 31;
                holdTicks = GUI_SETTLE_TICKS;
                break;
            case 31:
                if (--holdTicks > 0) break;
                saveNamed(mc, "programmable_face_overrides_gui");
                prepareItemHotbar(mc);
                state = 8;
                holdTicks = GUI_SETTLE_TICKS;
                break;
            case 8:
                if (--holdTicks > 0) break;
                saveNamed(mc, "item_hotbar");
                ItemStack doorIcon = new ItemStack(block("programmable_door"));
                net.minecraft.nbt.NBTTagCompound doorSettings =
                        new net.minecraft.nbt.NBTTagCompound();
                new com.vandorlabs.persistence.SpaceDoorData(7, 2, false, 0)
                        .write(new com.vandorlabs.persistence.NbtPrimitiveData(doorSettings));
                doorIcon.setTagInfo("SpaceDoorSettings", doorSettings);
                mc.player.inventory.setInventorySlotContents(4, doorIcon);
                state = 17;
                holdTicks = GUI_SETTLE_TICKS;
                break;
            case 17:
                if (--holdTicks > 0) break;
                saveNamed(mc, "door_item_hotbar");
                prepareWedgeHotbar(mc);
                state=18;
                holdTicks=GUI_SETTLE_TICKS;
                break;
            case 18:
                if (--holdTicks > 0) break;
                saveNamed(mc, "wedge_item_hotbar");
                prepareHexHotbar(mc);
                state=25;
                holdTicks=GUI_SETTLE_TICKS;
                break;
            case 25:
                if (--holdTicks > 0) break;
                saveNamed(mc, "hex_thruster_item_hotbar");
                prepareSlabHotbar(mc);
                state=26;
                holdTicks=GUI_SETTLE_TICKS;
                break;
            case 26:
                if (--holdTicks > 0) break;
                saveNamed(mc, "programmable_slab_item_hotbar");
                ItemStack duplifierIcon = new ItemStack(
                        com.vandorlabs.items.ModItems.DUPLIFIER);
                net.minecraft.nbt.NBTTagCompound duplifierData =
                        new net.minecraft.nbt.NBTTagCompound();
                duplifierData.setString(com.vandorlabs.items.ItemDuplifier.SOURCE_TAG,
                        "Programmable Porthole Wall");
                net.minecraft.nbt.NBTTagCompound duplifierSettings =
                        new net.minecraft.nbt.NBTTagCompound();
                duplifierSettings.setInteger(
                        com.vandorlabs.items.ProgrammableSettings.CHANNEL, 7);
                duplifierData.setTag(
                        com.vandorlabs.items.ItemDuplifier.SETTINGS_TAG,
                        duplifierSettings);
                duplifierIcon.setTagCompound(duplifierData);
                mc.player.inventory.setInventorySlotContents(4, duplifierIcon);
                mc.player.inventory.currentItem = 4;
                state = 27;
                holdTicks = GUI_SETTLE_TICKS;
                break;
            case 27:
                if (--holdTicks > 0) break;
                saveNamed(mc, "duplifier_item_hotbar");
                com.vandorlabs.items.ItemDuplifier.clearCopyState(
                        mc.player.inventory.getStackInSlot(4));
                state = 28;
                holdTicks = GUI_SETTLE_TICKS;
                break;
            case 28:
                if (--holdTicks > 0) break;
                saveNamed(mc, "duplifier_off_item_hotbar");
                mc.player.inventory.currentItem = 4;
                onServer(mc, () -> {
                    EntityPlayerMP owner = mc.getIntegratedServer().getPlayerList()
                            .getPlayerByUsername(mc.player.getName());
                    owner.inventory.currentItem = 4;
                    ItemStack guiTool = new ItemStack(com.vandorlabs.items.ModItems.DUPLIFIER);
                    net.minecraft.nbt.NBTTagCompound guiCopy = new net.minecraft.nbt.NBTTagCompound();
                    guiCopy.setInteger(com.vandorlabs.items.ProgrammableSettings.WALL_TEXTURE, 1);
                    guiTool.setTagInfo(com.vandorlabs.items.ItemDuplifier.SETTINGS_TAG, guiCopy);
                    owner.setHeldItem(EnumHand.MAIN_HAND, guiTool);
                    owner.sendContainerToPlayer(owner.inventoryContainer);
                    owner.openGui(com.vandorlabs.VandorLabs.instance,
                            com.vandorlabs.GuiHandler.GUI_DUPLIFIER, owner.world, 0, 0, 0);
                });
                state = 29;
                holdTicks = GUI_SETTLE_TICKS;
                break;
            case 29:
                if (--holdTicks > 0) break;
                if (!(mc.currentScreen instanceof GuiDuplifier))
                    throw new IllegalStateException("Duplifier options GUI did not open");
                DuplifierRuntimeChecks.checkDialog((GuiDuplifier)mc.currentScreen);
                ((GuiDuplifier)mc.currentScreen).actionPerformed(
                        new net.minecraft.client.gui.GuiButton(98,0,0,"Connected"));
                ((GuiDuplifier)mc.currentScreen).actionPerformed(
                        new net.minecraft.client.gui.GuiButton(100,0,0,"Primary"));
                state = 45;
                holdTicks = GUI_SETTLE_TICKS;
                break;
            case 45:
                if (--holdTicks > 0) break;
                ItemStack serverTool = mc.getIntegratedServer().getPlayerList()
                        .getPlayerByUsername(mc.player.getName()).getHeldItemMainhand();
                if (!com.vandorlabs.items.DuplifierApplyOptions.connected(serverTool)
                        || com.vandorlabs.items.DuplifierApplyOptions.enabled(
                                com.vandorlabs.items.DuplifierApplyOptions.mask(serverTool), 0))
                    throw new IllegalStateException("Duplifier scope/property packets did not persist together");
                System.out.println("[vandorlabs][reprolab] duplifier-options-gui PASS");
                ((GuiDuplifier)mc.currentScreen).initGui();
                state = 47;
                holdTicks = GUI_SETTLE_TICKS;
                break;
            case 47:
                if (--holdTicks > 0) break;
                if (!com.vandorlabs.items.DuplifierApplyOptions.connected(mc.player.getHeldItemMainhand()))
                    throw new IllegalStateException("Duplifier mode did not sync to the client");
                saveNamed(mc, "duplifier_apply_settings_gui");
                ((GuiDuplifier)mc.currentScreen).actionPerformed(new net.minecraft.client.gui.GuiButton(3,0,0,"Doors"));
                state=59;holdTicks=3;break;
            case 59:
                if(--holdTicks>0)break;
                saveNamed(mc,"duplifier_door_settings_gui");
                mc.player.closeScreen();
                mc.displayGuiScreen(null);
                state = 46;
                holdTicks = GUI_SETTLE_TICKS;
                break;
            case 46:
                if (--holdTicks > 0) break;
                ItemStack ordinaryTool = new ItemStack(com.vandorlabs.items.ModItems.DUPLIFIER);
                ItemStack multiTool = ordinaryTool.copy();
                com.vandorlabs.items.DuplifierApplyOptions.setConnected(multiTool, true);
                net.minecraft.client.renderer.block.model.IBakedModel ordinaryModel =
                        mc.getRenderItem().getItemModelWithOverrides(ordinaryTool, mc.world, mc.player);
                if (mc.getRenderItem().getItemModelWithOverrides(multiTool, mc.world, mc.player) != ordinaryModel)
                    throw new IllegalStateException("Empty connected Duplifier did not keep the off icon");
                net.minecraft.nbt.NBTTagCompound iconCopy = new net.minecraft.nbt.NBTTagCompound();
                iconCopy.setInteger(com.vandorlabs.items.ProgrammableSettings.WALL_TEXTURE, 1);
                multiTool.setTagInfo(com.vandorlabs.items.ItemDuplifier.SETTINGS_TAG, iconCopy);
                net.minecraft.client.renderer.block.model.IBakedModel multiModel =
                        mc.getRenderItem().getItemModelWithOverrides(multiTool, mc.world, mc.player);
                ordinaryTool.setTagInfo(com.vandorlabs.items.ItemDuplifier.SETTINGS_TAG, iconCopy.copy());
                if (ordinaryModel == multiModel || multiModel == mc.getRenderItem().getItemModelMesher().getModelManager().getMissingModel()
                        || mc.getRenderItem().getItemModelWithOverrides(ordinaryTool, mc.world, mc.player) == multiModel)
                    throw new IllegalStateException("Duplifier connected mode item model did not select correctly");
                com.vandorlabs.items.ItemDuplifier.clearCopyState(multiTool);
                if (mc.getRenderItem().getItemModelWithOverrides(multiTool, mc.world, mc.player) != ordinaryModel)
                    throw new IllegalStateException("Cleared connected Duplifier did not return to the off icon");
                if (mc.getRenderItem().getItemModelWithOverrides(mc.player.getHeldItemMainhand(),
                        mc.world, mc.player) != multiModel)
                    throw new IllegalStateException("Held Duplifier did not render the connected icon");
                saveNamed(mc, "duplifier_multi_item_hotbar");
                System.out.println("[vandorlabs][reprolab] duplifier-mode-icon PASS");
                if (Boolean.getBoolean("vandorlabs.duplifierChecksOnly")) {
                    state = 9;
                    holdTicks = GUI_SETTLE_TICKS;
                    break;
                }
                TileEntity controllerRaw=mc.world.getTileEntity(ControllerRuntimeChecks.FIXTURE);
                if (!(controllerRaw instanceof com.vandorlabs.tiles.TileEntityRampController))
                    throw new IllegalStateException("controller GUI fixture missing");
                mc.displayGuiScreen(new GuiRampController((com.vandorlabs.tiles.TileEntityRampController)controllerRaw));
                state=10;
                holdTicks=GUI_SETTLE_TICKS;
                break;
            case 10:
                if (--holdTicks > 0) break;
                saveNamed(mc,"ramp_controller_gui");
                BlockPos doorGui=CONSOLE.add(0,0,3);
                // Represent an already-loaded door before the tool opens its GUI.
                placeDoor(mc.world,doorGui,"programmable_door",false);
                ((com.vandorlabs.tiles.TileEntitySpaceDoor)mc.world.getTileEntity(doorGui))
                        .configure(7,1,true,0,true,false,false);
                mc.displayGuiScreen(null);
                mc.getIntegratedServer().addScheduledTask(() -> {
                    World serverWorld = mc.getIntegratedServer().getWorld(0);
                    placeDoor(serverWorld,doorGui,"programmable_door",false);
                    ((com.vandorlabs.tiles.TileEntitySpaceDoor)serverWorld.getTileEntity(doorGui))
                            .configure(7,1,true,0,true,false,false);
                    EntityPlayerMP serverPlayer = mc.getIntegratedServer().getPlayerList()
                            .getPlayerByUsername(mc.player.getName());
                    serverPlayer.setPositionAndUpdate(doorGui.getX()+.5,doorGui.getY(),doorGui.getZ()-2);
                    serverPlayer.capabilities.isCreativeMode = false;
                    serverPlayer.setHeldItem(EnumHand.MAIN_HAND,
                            new ItemStack(com.vandorlabs.items.ModItems.CONFIGURIZER));
                    com.vandorlabs.items.ItemConfigurizer.onRightClickBlock(
                            new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock(
                                    serverPlayer,EnumHand.MAIN_HAND,doorGui.up(),EnumFacing.NORTH,
                                    new net.minecraft.util.math.Vec3d(.5,.5,.5)));
                });
                state=23;
                holdTicks=GUI_SETTLE_TICKS;
                break;
            case 23:
                if (--holdTicks > 0) break;
                if (!(mc.currentScreen instanceof GuiSpaceDoor))
                    throw new IllegalStateException("Configurizer upper-door GUI did not open");
                GuiSpaceDoor doorScreen = (GuiSpaceDoor) mc.currentScreen;
                for (int i=0;i<5;i++)
                    doorScreen.actionPerformed(new net.minecraft.client.gui.GuiButton(11,0,0,"Size"));
                for (int i=0;i<3;i++)
                    doorScreen.actionPerformed(new net.minecraft.client.gui.GuiButton(12,0,0,"Frame"));
                doorScreen.initGui();
                state=12;
                holdTicks=GUI_SETTLE_TICKS;
                break;
            case 12:
                if (--holdTicks > 0) break;
                com.vandorlabs.tiles.TileEntitySpaceDoor editedDoor =
                        (com.vandorlabs.tiles.TileEntitySpaceDoor)mc.getIntegratedServer().getWorld(0)
                                .getTileEntity(CONSOLE.add(0,0,3));
                if (editedDoor.getDesign()!=7 || editedDoor.getDetail()!=0 || editedDoor.isFramed())
                    throw new IllegalStateException("Configurizer frame/size changes reset or stopped updating door");
                saveNamed(mc,"space_door_gui");
                mc.displayGuiScreen(null);
                BlockPos glassGui=CONSOLE.add(3,0,3);
                mc.world.setBlockState(glassGui,block("programmable_glass").getDefaultState(),3);
                mc.getIntegratedServer().addScheduledTask(() -> {
                    World serverWorld=mc.getIntegratedServer().getWorld(0);
                    serverWorld.setBlockState(glassGui,block("programmable_glass").getDefaultState(),3);
                    EntityPlayerMP serverPlayer=mc.getIntegratedServer().getPlayerList()
                            .getPlayerByUsername(mc.player.getName());
                    serverPlayer.openGui(com.vandorlabs.VandorLabs.instance,
                            com.vandorlabs.GuiHandler.GUI_PROGRAMMABLE_GLASS,serverWorld,
                            glassGui.getX(),glassGui.getY(),glassGui.getZ());
                });
                state=13;
                holdTicks=20;
                break;
            case 13:
                if (--holdTicks > 0) break;
                if (!(mc.currentScreen instanceof GuiProgrammableGlass))
                    throw new IllegalStateException("glass GUI did not open");
                GuiProgrammableGlass glassScreen=(GuiProgrammableGlass)mc.currentScreen;
                glassScreen.actionPerformed(new net.minecraft.client.gui.GuiButton(0,0,0,"Size"));
                glassScreen.choose(HousingTextureList.CANOPY_GLASS_BASE+1);
                glassScreen.actionPerformed(new net.minecraft.client.gui.GuiButton(3,0,0,"Join"));
                state=14;
                holdTicks=20;
                break;
            case 14:
                if (--holdTicks > 0) break;
                if (!(mc.currentScreen instanceof GuiProgrammableGlass))
                    throw new IllegalStateException("glass GUI closed after selection");
                BlockPos configuredGlass=CONSOLE.add(3,0,3);
                World glassWorld=mc.getIntegratedServer().getWorld(0);
                com.vandorlabs.tiles.TileEntityProgrammableGlass editedGlass=
                        (com.vandorlabs.tiles.TileEntityProgrammableGlass)glassWorld.getTileEntity(configuredGlass);
                int editedGlassSize=glassWorld.getBlockState(configuredGlass).getValue(
                        com.vandorlabs.blocks.BlockProgrammableGlass.SIZE);
                if (editedGlassSize!=0 || editedGlass.getShade()!=1
                        || editedGlass.getMaterial()!=-1 || editedGlass.isJoin())
                    throw new IllegalStateException("glass GUI selections were not applied: size="+editedGlassSize
                            +" shade="+editedGlass.getShade()+" material="+editedGlass.getMaterial()+" join="+editedGlass.isJoin());
                saveNamed(mc,"programmable_glass_gui");
                mc.displayGuiScreen(null);
                openLightPicker(mc);
                state=19;
                holdTicks=GUI_SETTLE_TICKS;
                break;
            case 19:
                if (--holdTicks > 0) break;
                CustomMaterialRuntimeChecks.checkLightPicker((GuiProgrammableLight)mc.currentScreen,outDir);
                saveNamed(mc,"programmable_light_gui");
                mc.displayGuiScreen(null);
                if(mc.gameSettings.guiScale!=lightPickerPreviousScale)throw new IllegalStateException("light dialog did not restore GUI scale");
                if(Boolean.getBoolean("vandorlabs.lightPickerChecksOnly")){state=9;mc.shutdown();return;}
                BlockPos triggerGui=CONSOLE.add(5,0,3);
                mc.world.setBlockState(triggerGui,ModBlocks.PROGRAMMABLE_TRIGGER_BLOCK.getDefaultState(),3);
                com.vandorlabs.tiles.TileEntityProgrammableTrigger triggerTile=
                        (com.vandorlabs.tiles.TileEntityProgrammableTrigger)mc.world.getTileEntity(triggerGui);
                java.util.List<String> finishes=java.util.Arrays.asList(
                        com.vandorlabs.tiles.ScreenHousingTextures.IDS);
                triggerTile.configure(finishes.indexOf("matter_red"),finishes.indexOf("matter_cyan"),0);
                mc.displayGuiScreen(new GuiProgrammableTrigger(mc.player.inventory,triggerTile));
                state=20;
                holdTicks=GUI_SETTLE_TICKS;
                break;
            case 20:
                if (--holdTicks > 0) break;
                saveNamed(mc,"programmable_trigger_gui");
                mc.displayGuiScreen(null);
                for (int slot = 0; slot < 9; slot++) {
                    ItemStack chair = new ItemStack(ModBlocks.PROGRAMMABLE_CHAIR);
                    net.minecraft.nbt.NBTTagCompound settings = new net.minecraft.nbt.NBTTagCompound();
                    settings.setInteger("ChairStyle", slot % 5);
                    settings.setInteger("ChairHeight", slot < 5 ? 2 : slot < 7 ? 0 : 1);
                    chair.setTagInfo("BlockEntityTag", settings);
                    mc.player.inventory.setInventorySlotContents(slot, chair);
                }
                mc.player.inventory.currentItem = 0;
                state = 21;
                holdTicks = GUI_SETTLE_TICKS;
                break;
            case 21:
                if (--holdTicks > 0) break;
                saveNamed(mc,"chair_item_hotbar_and_hand");
                BlockPos thrusterGui = CONSOLE.add(6, 0, 3);
                mc.world.setBlockState(thrusterGui, block("ion_drive").getDefaultState(), 3);
                ((com.vandorlabs.tiles.TileEntityRedstoneLight)mc.world.getTileEntity(thrusterGui))
                        .setSideTexture(3);
                mc.displayGuiScreen(new GuiRedstoneChannel(
                        (com.vandorlabs.tiles.TileEntityRedstoneLight) mc.world.getTileEntity(thrusterGui)));
                state = 22;
                holdTicks = GUI_SETTLE_TICKS;
                break;
            case 22:
                if (--holdTicks > 0) break;
                saveNamed(mc,"thruster_gui");
                mc.displayGuiScreen(null);
                BlockPos seatGui=CONSOLE.add(8,0,3);
                mc.world.setBlockState(seatGui,block("luxury_seat").getDefaultState(),3);
                mc.getIntegratedServer().addScheduledTask(()->{
                    World w=mc.getIntegratedServer().getWorld(0);
                    w.setBlockState(seatGui,block("luxury_seat").getDefaultState(),3);
                    EntityPlayerMP owner=mc.getIntegratedServer().getPlayerList().getPlayerByUsername(mc.player.getName());
                    owner.capabilities.isCreativeMode=true;owner.setPositionAndUpdate(seatGui.getX(),seatGui.getY(),seatGui.getZ()-2);
                    owner.openGui(com.vandorlabs.VandorLabs.instance,com.vandorlabs.GuiHandler.GUI_PROGRAMMABLE_CHAIR,w,seatGui.getX(),seatGui.getY(),seatGui.getZ());
                });
                state=32;holdTicks=20;break;
            case 32:
                if(--holdTicks>0)break;
                if(!(mc.currentScreen instanceof GuiConnectedSeat))throw new IllegalStateException("seat GUI missing");
                ((GuiConnectedSeat)mc.currentScreen).actionPerformed(new net.minecraft.client.gui.GuiButton(0,0,0,"Join"));
                ((GuiConnectedSeat)mc.currentScreen).actionPerformed(new net.minecraft.client.gui.GuiButton(1,0,0,"Height"));
                state=33;holdTicks=20;break;
            case 33:
                if(--holdTicks>0)break;
                com.vandorlabs.tiles.TileEntityConnectedSeat configuredSeat=(com.vandorlabs.tiles.TileEntityConnectedSeat)mc.getIntegratedServer().getWorld(0).getTileEntity(CONSOLE.add(8,0,3));
                if(configuredSeat.isJoin()||configuredSeat.getHeight()!=2)throw new IllegalStateException("seat GUI packet did not apply");
                saveNamed(mc,"connected_seat_gui");mc.displayGuiScreen(null);
                BlockPos gearGui=CONSOLE.add(9,5,3);
                mc.world.setBlockState(gearGui,block("landing_gear").getDefaultState(),3);
                ((com.vandorlabs.tiles.TileEntityLandingGear)mc.world.getTileEntity(gearGui)).configure(0,0,16,1);
                mc.getIntegratedServer().addScheduledTask(()->{
                    World w=mc.getIntegratedServer().getWorld(0);w.setBlockState(gearGui,block("landing_gear").getDefaultState(),3);
                    ((com.vandorlabs.tiles.TileEntityLandingGear)w.getTileEntity(gearGui)).configure(0,0,16,1);
                    ((com.vandorlabs.blocks.BlockTelescopicLandingGear)block("landing_gear")).setExtended(w,gearGui,true);
                    EntityPlayerMP owner=mc.getIntegratedServer().getPlayerList().getPlayerByUsername(mc.player.getName());
                    owner.setPositionAndUpdate(gearGui.getX(),gearGui.getY(),gearGui.getZ()-2);
                    owner.setHeldItem(EnumHand.MAIN_HAND,new ItemStack(com.vandorlabs.items.ModItems.CONFIGURIZER));
                    com.vandorlabs.items.ItemConfigurizer.onRightClickBlock(new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock(
                            owner,EnumHand.MAIN_HAND,gearGui,EnumFacing.NORTH,new net.minecraft.util.math.Vec3d(gearGui)));
                });
                state=34;holdTicks=20;break;
            case 34:
                if(--holdTicks>0)break;
                if(!(mc.currentScreen instanceof GuiLandingGear))throw new IllegalStateException("gear GUI missing");
                GuiLandingGear gearScreen=(GuiLandingGear)mc.currentScreen;
                gearScreen.actionPerformed(new net.minecraft.client.gui.GuiButton(4,0,0,"Size"));
                gearScreen.length.setValue(6);gearScreen.length.updateSlider();
                gearScreen.actionPerformed(new net.minecraft.client.gui.GuiButton(0,0,0,"Mode"));
                gearScreen.actionPerformed(new net.minecraft.client.gui.GuiButton(0,0,0,"Mode"));
                state=35;holdTicks=20;break;
            case 35:
                if(--holdTicks>0)break;
                com.vandorlabs.tiles.TileEntityLandingGear previewGear=(com.vandorlabs.tiles.TileEntityLandingGear)mc.getIntegratedServer().getWorld(0).getTileEntity(CONSOLE.add(9,5,3));
                if(previewGear.getSize()!=2||previewGear.getExtensionPixels()!=48||previewGear.progress<=1||previewGear.getMode()!=0)
                    throw new IllegalStateException("gear length did not preview before Done, or changed redstone mode");
                mc.getIntegratedServer().addScheduledTask(()->mc.getIntegratedServer().getWorld(0).setBlockState(CONSOLE.add(9,1,3),Blocks.STONE.getDefaultState(),3));
                GuiLandingGear blockedGearScreen=(GuiLandingGear)mc.currentScreen;
                blockedGearScreen.length.setValue(8);blockedGearScreen.length.updateSlider();
                state=39;holdTicks=20;break;
            case 39:
                if(--holdTicks>0)break;
                if(((GuiLandingGear)mc.currentScreen).length.getValueInt()!=6)
                    throw new IllegalStateException("blocked gear length did not return to accepted value");
                saveNamed(mc,"landing_gear_gui");
                ((GuiLandingGear)mc.currentScreen).actionPerformed(new net.minecraft.client.gui.GuiButton(3,0,0,"Done"));
                state=36;holdTicks=20;break;
            case 36:
                if(--holdTicks>0)break;
                if(((com.vandorlabs.tiles.TileEntityLandingGear)mc.getIntegratedServer().getWorld(0).getTileEntity(CONSOLE.add(9,5,3))).getMode()!=2)
                    throw new IllegalStateException("gear GUI packet did not apply");
                System.out.println("[vandorlabs][reprolab] seat-gear-gui PASS");
                mc.displayGuiScreen(null);mc.gameSettings.hideGUI=false;
                for(int slot=0;slot<9;slot++)mc.player.inventory.setInventorySlotContents(slot,ItemStack.EMPTY);
                mc.player.inventory.currentItem=8;
                beginShot(mc,new Shot("seat_icon_return",CONSOLE.getX(),Y+12,CONSOLE.getZ()-2,0,-70),false);
                state=37;holdTicks=GUI_SETTLE_TICKS;break;
            case 37:
                if(--holdTicks>0)break;
                saveNamed(mc,"connected_seat_hotbar_empty");
                for(int slot=0;slot<6;slot++){
                    ItemStack icon=new ItemStack(block(slot<3?"luxury_seat":"military_seat"));
                    net.minecraft.nbt.NBTTagCompound data=new net.minecraft.nbt.NBTTagCompound();
                    data.setInteger("ChairHeight",slot%3);icon.setTagInfo("BlockEntityTag",data);
                    mc.player.inventory.setInventorySlotContents(slot,icon);
                }
                for(int size=0;size<3;size++) {
                    ItemStack icon=new ItemStack(block("landing_gear"));
                    net.minecraft.nbt.NBTTagCompound data=new net.minecraft.nbt.NBTTagCompound();
                    data.setInteger("GearSize",size);icon.setTagInfo("BlockEntityTag",data);
                    mc.player.inventory.setInventorySlotContents(6+size,icon);
                }
                state=38;holdTicks=GUI_SETTLE_TICKS;break;
            case 38:
                if(--holdTicks>0)break;
                saveNamed(mc,"connected_seat_hotbar");
                ItemStack extraLargeIcon=new ItemStack(block("landing_gear"));
                net.minecraft.nbt.NBTTagCompound extraLargeData=new net.minecraft.nbt.NBTTagCompound();
                extraLargeData.setInteger("GearSize",3);
                extraLargeIcon.setTagInfo("BlockEntityTag",extraLargeData);
                mc.player.inventory.setInventorySlotContents(8,extraLargeIcon);
                state=44;holdTicks=GUI_SETTLE_TICKS;break;
            case 44:
                if(--holdTicks>0)break;
                saveNamed(mc,"extra_large_gear_hotbar");
                BlockPos directionPos = CONSOLE.add(10,0,3);
                mc.world.setBlockState(directionPos,block("programmable_diagonal_porthole").getDefaultState()
                        .withProperty(com.vandorlabs.blocks.BlockProgrammableWall.INVERTED,true),3);
                ((TileEntityAnimatedScreenSelector)mc.world.getTileEntity(directionPos)).setDiagonalGeometry(2,0);
                mc.getIntegratedServer().addScheduledTask(()->{
                    World w=mc.getIntegratedServer().getWorld(0);
                    w.setBlockState(directionPos,block("programmable_diagonal_porthole").getDefaultState()
                            .withProperty(com.vandorlabs.blocks.BlockProgrammableWall.INVERTED,true),3);
                    ((TileEntityAnimatedScreenSelector)w.getTileEntity(directionPos)).setDiagonalGeometry(2,0);
                    EntityPlayerMP owner=mc.getIntegratedServer().getPlayerList().getPlayerByUsername(mc.player.getName());
                    owner.capabilities.isCreativeMode=true;
                    owner.setPositionAndUpdate(directionPos.getX(),directionPos.getY(),directionPos.getZ()-2);
                    owner.openGui(com.vandorlabs.VandorLabs.instance,com.vandorlabs.GuiHandler.GUI_ANIMATED_SCREEN_SELECTOR,
                            w,directionPos.getX(),directionPos.getY(),directionPos.getZ());
                });
                state=40;holdTicks=20;break;
            case 40:
                if(--holdTicks>0)break;
                if(!(mc.currentScreen instanceof GuiProgrammableWall))throw new IllegalStateException("diagonal direction GUI missing");
                ((GuiProgrammableWall)mc.currentScreen).actionPerformed(new net.minecraft.client.gui.GuiButton(111,0,0,"Slope"));
                state=41;holdTicks=20;break;
            case 41:
                if(--holdTicks>0)break;
                World directionWorld=mc.getIntegratedServer().getWorld(0);
                BlockPos checkedDirectionPos=CONSOLE.add(10,0,3);
                net.minecraft.block.state.IBlockState directionState=directionWorld.getBlockState(checkedDirectionPos);
                if(directionState.getValue(com.vandorlabs.blocks.BlockProgrammableWall.FACING)!=EnumFacing.SOUTH
                        ||!directionState.getValue(com.vandorlabs.blocks.BlockProgrammableWall.INVERTED)
                        ||!((TileEntityAnimatedScreenSelector)directionWorld.getTileEntity(checkedDirectionPos)).isDiagonalHalfHeight())
                    throw new IllegalStateException("slope control did not preserve upper half");
                saveNamed(mc,"diagonal_direction_gui");
                System.out.println("[vandorlabs][reprolab] diagonal-direction-gui PASS");
                mc.player.closeScreen();
                // Keep the configurable platform clear of the input/gallery fixtures.
                BlockPos rampOptionPos=CONSOLE.add(32,10,3);
                mc.world.setBlockState(rampOptionPos,block("programmable_ramp").getDefaultState(),3);
                mc.getIntegratedServer().addScheduledTask(()->{
                    World w=mc.getIntegratedServer().getWorld(0);
                    w.setBlockState(rampOptionPos,block("programmable_ramp").getDefaultState(),3);
                    EntityPlayerMP owner=mc.getIntegratedServer().getPlayerList().getPlayerByUsername(mc.player.getName());
                    owner.setPositionAndUpdate(rampOptionPos.getX(),rampOptionPos.getY(),rampOptionPos.getZ()-2);
                    owner.openGui(com.vandorlabs.VandorLabs.instance,com.vandorlabs.GuiHandler.GUI_RAMP_CONTROLLER,
                            w,rampOptionPos.getX(),rampOptionPos.getY(),rampOptionPos.getZ());
                });
                state=42;holdTicks=20;break;
            case 42:
                if(--holdTicks>0)break;
                if(!(mc.currentScreen instanceof GuiRampController))throw new IllegalStateException("ramp matching GUI missing");
                ((GuiRampController)mc.currentScreen).actionPerformed(new net.minecraft.client.gui.GuiButton(18,0,0,"Match"));
                state=43;holdTicks=20;break;
            case 43:
                if(--holdTicks>0)break;
                if(((com.vandorlabs.tiles.TileEntityRampController)mc.getIntegratedServer().getWorld(0)
                        .getTileEntity(CONSOLE.add(32,10,3))).matchTextures)
                    throw new IllegalStateException("ramp matching option packet failed");
                saveNamed(mc,"ramp_matching_gui");
                System.out.println("[vandorlabs][reprolab] ramp-matching-gui PASS");
                mc.player.closeScreen();
                state=48;holdTicks=10;
                break;
            case 48:
                if(--holdTicks>0)break;openTrapdoorFollowup(mc,true);state=56;holdTicks=40;break;
            case 49:
                if(--holdTicks>0)break;mc.gameSettings.hideGUI=false;openTrapdoorFollowup(mc,true);state=56;holdTicks=40;break;
            case 56:
            case 57:
                if(--holdTicks>0)break;
                final BlockPos trapdoorMenu=CONSOLE.add(15,0,3);
                if(!(mc.world.getTileEntity(trapdoorMenu) instanceof com.vandorlabs.tiles.TileEntityProgrammableTrapdoor))throw new IllegalStateException("trapdoor GUI fixture did not reach client");
                mc.getIntegratedServer().addScheduledTask(()->{
                    EntityPlayerMP owner=mc.getIntegratedServer().getPlayerList().getPlayerByUsername(mc.player.getName());
                    owner.openGui(com.vandorlabs.VandorLabs.instance,com.vandorlabs.GuiHandler.GUI_PROGRAMMABLE_TRAPDOOR,owner.world,trapdoorMenu.getX(),trapdoorMenu.getY(),trapdoorMenu.getZ());
                });
                state=state==56?50:53;holdTicks=20;break;
            case 50:
                if(--holdTicks>0)break;
                if(!(mc.currentScreen instanceof GuiProgrammableTrapdoor))throw new IllegalStateException("diagonal trapdoor GUI did not open");
                pressTrapdoorControl((GuiProgrammableTrapdoor)mc.currentScreen,2);
                pressTrapdoorControl((GuiProgrammableTrapdoor)mc.currentScreen,1);
                state=51;holdTicks=20;break;
            case 51:
                if(--holdTicks>0)break;
                checkTrapdoorGroup(mc,1,true);
                checkSlidingStyle(mc,false);pressTrapdoorControl((GuiProgrammableTrapdoor)mc.currentScreen,1);
                state=60;holdTicks=20;break;
            case 60:
                if(--holdTicks>0)break;
                checkSlidingStyle(mc,true);saveNamed(mc,"diagonal_trapdoor_into_wall_gui");
                pressTrapdoorControl((GuiProgrammableTrapdoor)mc.currentScreen,1);
                pressTrapdoorControl((GuiProgrammableTrapdoor)mc.currentScreen,6);
                pressTrapdoorControl((GuiProgrammableTrapdoor)mc.currentScreen,2);
                state=52;holdTicks=20;break;
            case 52:
                if(--holdTicks>0)break;
                checkTrapdoorGroup(mc,0,false);saveNamed(mc,"diagonal_trapdoor_gui");
                mc.player.closeScreen();customPickerChecks=new CustomPickerReopenChecks(CONSOLE.add(30,0,5));state=61;break;
            case 61:
                if(customPickerChecks.tick(mc)){state=55;holdTicks=10;}break;
            case 55:
                if(--holdTicks>0)break;openTrapdoorFollowup(mc,false);state=57;holdTicks=40;break;
            case 53:
                if(--holdTicks>0)break;
                if(!(mc.currentScreen instanceof GuiProgrammableTrapdoor))throw new IllegalStateException("normal trapdoor GUI did not open");
                GuiProgrammableTrapdoor hatch=(GuiProgrammableTrapdoor)mc.currentScreen;
                pressTrapdoorControl(hatch,1);
                pressTrapdoorControl(hatch,1);
                pressTrapdoorControl(hatch,1);
                pressTrapdoorControl(hatch,8);
                pressTrapdoorControl(hatch,6);
                state=54;holdTicks=20;break;
            case 54:
                if(--holdTicks>0)break;
                com.vandorlabs.tiles.TileEntityProgrammableTrapdoor offset=(com.vandorlabs.tiles.TileEntityProgrammableTrapdoor)mc.getIntegratedServer().getWorld(0).getTileEntity(CONSOLE.add(15,0,3));
                if(!offset.isCover() || offset.isSliding() || offset.isTileTexture() || offset.coverFacing()!=EnumFacing.EAST)throw new IllegalStateException("next-block/motion/layout/hinge GUI packets failed");
                saveNamed(mc,"trapdoor_gui");
                pressTrapdoorControl((GuiProgrammableTrapdoor)mc.currentScreen,1);
                pressTrapdoorControl((GuiProgrammableTrapdoor)mc.currentScreen,8);
                state=62;holdTicks=20;break;
            case 62:
                if(--holdTicks>0)break;
                checkNormalMovement(mc,true,true,EnumFacing.SOUTH);
                pressTrapdoorControl((GuiProgrammableTrapdoor)mc.currentScreen,1);
                state=63;holdTicks=20;break;
            case 63:
                if(--holdTicks>0)break;
                checkNormalMovement(mc,false,false,EnumFacing.SOUTH);
                pressTrapdoorControl((GuiProgrammableTrapdoor)mc.currentScreen,1);
                pressTrapdoorControl((GuiProgrammableTrapdoor)mc.currentScreen,8);
                state=64;holdTicks=20;break;
            case 64:
                if(--holdTicks>0)break;
                checkNormalMovement(mc,true,false,EnumFacing.WEST);
                pressTrapdoorControl((GuiProgrammableTrapdoor)mc.currentScreen,1);
                state=65;holdTicks=20;break;
            case 65:
                if(--holdTicks>0)break;
                for(World w:new World[]{mc.world,mc.getIntegratedServer().getWorld(0)}) {
                    com.vandorlabs.tiles.TileEntityProgrammableTrapdoor leaf=(com.vandorlabs.tiles.TileEntityProgrammableTrapdoor)w.getTileEntity(CONSOLE.add(15,0,3));
                    if(!leaf.isSliding() || !leaf.isSlideOverSurface() || leaf.isCover())throw new IllegalStateException("surface sliding GUI packet failed");
                }
                saveNamed(mc,"trapdoor_surface_gui");
                System.out.println("[vandorlabs][reprolab] trapdoor-surface-sliding-gui PASS");
                mc.player.closeScreen();
                System.out.println("[vandorlabs][reprolab] trapdoor-controls-runtime PASS");
                System.out.println("[vandorlabs][reprolab] trapdoor-movement-hinge-gui PASS (all five movements, sliding hinge, client/server)");
                if(Boolean.getBoolean("vandorlabs.dialogChecksOnly")){state=999;mc.shutdown();break;}
                offsetTrapdoorChecks=new OffsetTrapdoorRuntimeChecks(CONSOLE.add(15,0,3));state=58;break;
            case 58:
                if(offsetTrapdoorChecks.tick(mc)){state=9;holdTicks=10;}break;
            case 100:
                onServer(mc, () -> StorageRuntimeChecks.build(mc.getIntegratedServer().getWorld(0),GALLERY_X,GALLERY_Y));
                BlockPos storagePos=new BlockPos(GALLERY_X-4,GALLERY_Y,-18);
                mc.player.setPositionAndUpdate(storagePos.getX()+.5,storagePos.getY()+1,storagePos.getZ()-2);
                onServer(mc, () -> {
                    EntityPlayerMP owner=mc.getIntegratedServer().getPlayerList().getPlayerByUsername(mc.player.getName());
                    owner.setPositionAndUpdate(storagePos.getX()+.5,storagePos.getY()+1,storagePos.getZ()-2);
                });
                state=101;holdTicks=40;break;
            case 101:
                if(--holdTicks>0)break;
                mc.gameSettings.hideGUI=false;
                onServer(mc, () -> {
                    EntityPlayerMP owner=mc.getIntegratedServer().getPlayerList().getPlayerByUsername(mc.player.getName());
                    BlockPos at=new BlockPos(GALLERY_X-4,GALLERY_Y,-18);
                    ((com.vandorlabs.tiles.TileEntityProgrammableStorage)owner.world.getTileEntity(at))
                        .setInventorySlotContents(0,new ItemStack(net.minecraft.init.Items.IRON_INGOT,32));
                    owner.setSneaking(false);
                    boolean creative=owner.capabilities.isCreativeMode;
                    owner.capabilities.isCreativeMode=false;
                    ModBlocks.PROGRAMMABLE_STORAGE.onBlockActivated(owner.world,at,owner.world.getBlockState(at),owner,net.minecraft.util.EnumHand.MAIN_HAND,EnumFacing.NORTH,0,0,0);
                    owner.capabilities.isCreativeMode=creative;
                });
                state=102;holdTicks=40;break;
            case 102:
                if(--holdTicks>0)break;
                StorageRuntimeChecks.require(mc.currentScreen instanceof net.minecraft.client.gui.inventory.GuiChest,"normal interaction opens inventory");
                StorageRuntimeChecks.require(mc.player.openContainer.inventorySlots.size()==63 && mc.player.openContainer.getSlot(0).getStack().getCount()==32,"inventory contents synchronize");
                save(mc,new Shot("gallery_storage_inventory",0,0,0,0,0));
                mc.player.closeScreen();
                onServer(mc, () -> {
                    EntityPlayerMP owner=mc.getIntegratedServer().getPlayerList().getPlayerByUsername(mc.player.getName());
                    BlockPos at=new BlockPos(GALLERY_X-4,GALLERY_Y,-18);
                    owner.setSneaking(true);
                    ModBlocks.PROGRAMMABLE_STORAGE.onBlockActivated(owner.world,at,owner.world.getBlockState(at),owner,net.minecraft.util.EnumHand.MAIN_HAND,EnumFacing.NORTH,0,0,0);
                    owner.setSneaking(false);
                });
                state=103;holdTicks=40;break;
            case 103:
                if(--holdTicks>0)break;
                StorageRuntimeChecks.require(mc.currentScreen instanceof GuiProgrammableWall,"creative shift interaction opens shared picker");
                save(mc,new Shot("gallery_storage_picker",0,0,0,0,0));
                System.out.println("[vandorlabs][reprolab] storage-gui-runtime PASS");
                StorageRuntimeChecks.beginFaces((GuiProgrammableWall)mc.currentScreen);
                state=105;holdTicks=30;break;
            case 105:
                if(--holdTicks>0)break;
                StorageRuntimeChecks.checkFaces(mc,new BlockPos(GALLERY_X-4,GALLERY_Y,-18),false);
                save(mc,new Shot("gallery_storage_face_overrides",0,0,0,0,0));
                ((GuiProgrammableWall)mc.currentScreen).actionPerformed(new net.minecraft.client.gui.GuiButton(108,0,0,""));
                state=106;holdTicks=30;break;
            case 106:
                if(--holdTicks>0)break;
                StorageRuntimeChecks.checkFaces(mc,new BlockPos(GALLERY_X-4,GALLERY_Y,-18),true);
                mc.player.closeScreen();
                for(int slot=0;slot<3;slot++)mc.player.inventory.setInventorySlotContents(slot,StorageRuntimeChecks.hotbarStack(slot));
                onServer(mc, () -> {
                    EntityPlayerMP owner=mc.getIntegratedServer().getPlayerList().getPlayerByUsername(mc.player.getName());
                    for(int slot=0;slot<3;slot++)owner.inventory.setInventorySlotContents(slot,StorageRuntimeChecks.hotbarStack(slot));
                });
                mc.player.inventory.currentItem=0;
                state=104;holdTicks=30;break;
            case 104:
                if(--holdTicks>0)break;
                StorageRuntimeChecks.checkHotbar(mc);
                save(mc,new Shot("gallery_storage_hotbar",0,0,0,0,0));
                storageGuiDone=true;state=9;break;
            case 9:
                if(!storageGuiDone && !Boolean.getBoolean("vandorlabs.trapdoorChecksOnly")){state=100;break;}
                if (--holdTicks > 0) break;
                mc.shutdown();
                break;
            default:
                break;
        }
    }

    private static void checkNormalMovement(Minecraft mc,boolean sliding,boolean next,EnumFacing facing) {
        for(net.minecraft.world.World world:new net.minecraft.world.World[]{mc.world,mc.getIntegratedServer().getWorld(0)}) {
            com.vandorlabs.tiles.TileEntityProgrammableTrapdoor leaf=(com.vandorlabs.tiles.TileEntityProgrammableTrapdoor)world.getTileEntity(CONSOLE.add(15,0,3));
            if(leaf.isSliding()!=sliding || leaf.isCover()!=next || leaf.coverFacing()!=facing)throw new IllegalStateException("normal movement/hinge GUI failed on "+(world.isRemote?"client":"server"));
        }
    }
    private static void checkSlidingStyle(Minecraft mc,boolean intoWall) {
        for(World world:new World[]{mc.world,mc.getIntegratedServer().getWorld(0)}) {
            com.vandorlabs.tiles.TileEntityProgrammableTrapdoor root=(com.vandorlabs.tiles.TileEntityProgrammableTrapdoor)world.getTileEntity(CONSOLE.add(15,0,3));
            for(com.vandorlabs.tiles.TileEntityProgrammableTrapdoor leaf:root.group())if(!leaf.isSliding() || leaf.isSlideIntoWall()!=intoWall)throw new IllegalStateException("diagonal sliding GUI did not synchronize group style");
        }
        System.out.println("[vandorlabs][reprolab] diagonal-sliding-style-gui PASS "+(intoWall?"into wall":"over wall"));
    }
    private static void pressTrapdoorControl(GuiProgrammableTrapdoor gui,int id) {
        java.util.List<net.minecraft.client.gui.GuiButton> buttons=net.minecraftforge.fml.relauncher.ReflectionHelper.getPrivateValue(net.minecraft.client.gui.GuiScreen.class,gui,"buttonList","field_146292_n");
        for(net.minecraft.client.gui.GuiButton button:buttons)if(button.id==id && button.enabled){gui.actionPerformed(button);return;}
        throw new IllegalStateException("trapdoor control missing or disabled: "+id);
    }
    private CustomPickerReopenChecks customPickerChecks;
    private OffsetTrapdoorRuntimeChecks offsetTrapdoorChecks;
    private void openTrapdoorFollowup(Minecraft mc,boolean diagonal) {
        mc.getIntegratedServer().addScheduledTask(()->{
            World world=mc.getIntegratedServer().getWorld(0);BlockPos base=CONSOLE.add(15,0,3);
            for(int row=0;row<2;row++)for(int col=0;col<2;col++)world.setBlockToAir(base.add(col,row,0));
            int choice=com.vandorlabs.tiles.CustomBlockMaterials.choice(new ItemStack(net.minecraft.init.Items.OAK_DOOR));
            for(int row=0;row<(diagonal?2:1);row++)for(int col=0;col<(diagonal?2:1);col++) {
                com.vandorlabs.tiles.TileEntityProgrammableTrapdoor leaf=TrapdoorGallery.place(world,base.add(col,row,0),diagonal,choice,0,false,EnumFacing.NORTH,diagonal && row==1);
            }
            com.vandorlabs.tiles.TileEntityProgrammableTrapdoor root=(com.vandorlabs.tiles.TileEntityProgrammableTrapdoor)world.getTileEntity(base);
            root.configureGroup(choice,0,false,0,0,false,false,true,EnumFacing.NORTH);
            EntityPlayerMP player=mc.getIntegratedServer().getPlayerList().getPlayerByUsername(mc.player.getName());
            player.capabilities.isCreativeMode=true;player.sendPlayerAbilities();player.setPositionAndUpdate(base.getX()+.5,base.getY(),base.getZ()-2);
        });
    }
    private void checkTrapdoorGroup(Minecraft mc,int mode,boolean tile) {
        for(World world:new World[]{mc.world,mc.getIntegratedServer().getWorld(0)}) {
            com.vandorlabs.tiles.TileEntityProgrammableTrapdoor root=(com.vandorlabs.tiles.TileEntityProgrammableTrapdoor)world.getTileEntity(CONSOLE.add(15,0,3));
            if(root.group().size()!=4)throw new IllegalStateException("GUI width toggle broke combined diagonal trapdoor");
            for(com.vandorlabs.tiles.TileEntityProgrammableTrapdoor leaf:root.group())if(leaf.getPosition()!=mode || leaf.isTileTexture()!=tile || leaf.getHousingTexture()!=com.vandorlabs.tiles.CustomBlockMaterials.choice(new ItemStack(net.minecraft.init.Items.OAK_DOOR)))throw new IllegalStateException("GUI group settings missed diagonal member");
        }
    }

    private static void prepareItemHotbar(Minecraft mc) {
        mc.displayGuiScreen(null);
        mc.gameSettings.hideGUI = false;
        Block[] icons = {
            ModBlocks.ANIMATED_SCREEN_SELECTOR,
            ModBlocks.PROGRAMMABLE_CONSOLE,
            ModBlocks.PROGRAMMABLE_DIAGONAL_SCREEN,
            ModBlocks.PROGRAMMABLE_INPUT,
            ModBlocks.PROGRAMMABLE_FULL_INPUT,
            ModBlocks.PROGRAMMABLE_HALF_CONSOLE,
            Block.REGISTRY.getObject(new ResourceLocation("vandorlabs", "industrial_power_lever")),
            Block.REGISTRY.getObject(new ResourceLocation("vandorlabs", "push_button")),
            Block.REGISTRY.getObject(new ResourceLocation("vandorlabs", "rocker_switch"))
        };
        for (int i = 0; i < icons.length; i++) {
            if (icons[i] == null) {
                throw new IllegalStateException("hotbar fixture block " + i + " is unavailable");
            }
            mc.player.inventory.setInventorySlotContents(i, new ItemStack(icons[i]));
        }
        mc.player.inventory.currentItem = 0;
        System.out.println("[vandorlabs][reprolab] representative item hotbar prepared");
    }

    private static void prepareWedgeHotbar(Minecraft mc) {
        String[] ids={"rocket_thruster","ion_drive",
                "plasma_vent","impulse_engine"};
        for (int slot=0;slot<9;slot++)
            mc.player.inventory.setInventorySlotContents(slot,ItemStack.EMPTY);
        for (int slot=0;slot<ids.length;slot++)
            mc.player.inventory.setInventorySlotContents(slot,thrusterStack(ids[slot],2));
        mc.player.inventory.currentItem=8;
    }

    private static void prepareHexHotbar(Minecraft mc) {
        String[] ids={"rocket_thruster","ion_drive",
                "plasma_vent","impulse_engine"};
        for (int slot=0;slot<9;slot++)
            mc.player.inventory.setInventorySlotContents(slot,ItemStack.EMPTY);
        for (int slot=0;slot<ids.length;slot++)
            mc.player.inventory.setInventorySlotContents(slot,thrusterStack(ids[slot],1));
        mc.player.inventory.currentItem=8;
    }

    private static ItemStack thrusterStack(String id, int shape) {
        ItemStack stack = new ItemStack(block(id));
        net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
        tag.setInteger("PropulsionShape", shape);
        stack.setTagInfo("BlockEntityTag", tag);
        return stack;
    }

    private static void prepareSlabHotbar(Minecraft mc) {
        for (int slot=0;slot<9;slot++)
            mc.player.inventory.setInventorySlotContents(slot,ItemStack.EMPTY);
        mc.player.inventory.setInventorySlotContents(0,
                new ItemStack(ModBlocks.PROGRAMMABLE_SLAB));
        mc.player.inventory.currentItem=8;
    }

    private int escalatorRidesDone;
    private void build() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.getIntegratedServer() == null) {
            throw new IllegalStateException("render lab requires an integrated server");
        }
        World world = mc.getIntegratedServer().getWorld(0);
        if(Boolean.getBoolean("vandorlabs.connectionAcceptanceOnly"))return;
        // CanopyRuntimeChecks creates its own fixtures and exercises its complete focus.
        if(Boolean.getBoolean("vandorlabs.canopyChecksOnly"))return;
        if((Boolean.getBoolean("vandorlabs.canopyAnimationChecksOnly") || Boolean.getBoolean("vandorlabs.gearAnimationChecksOnly")))return;
        if(Boolean.getBoolean("vandorlabs.doorChecksOnly")){onServer(mc,()->{EntityPlayerMP owner=mc.getIntegratedServer().getPlayerList().getPlayerByUsername(mc.player.getName());DoorRuntimeChecks.run(world,owner);LargeDoorRuntimeChecks.run(world,owner);RedstoneChannelRuntimeChecks.run(world,owner);System.out.println("[vandorlabs] programmable-doors-live PASS");});return;}
        if(Boolean.getBoolean("vandorlabs.redstoneInversionChecksOnly")){onServer(mc,()->RedstoneInversionRuntimeChecks.run(world));return;}
        if(Boolean.getBoolean("vandorlabs.rampChecksOnly")) {
            EntityPlayerMP owner=mc.getIntegratedServer().getPlayerList().getPlayerByUsername(mc.player.getName());
            onServer(mc,()->{ControllerRuntimeChecks.run(world,owner);EscalatorRuntimeChecks.run(world,owner);});
            return;
        }
        IBlockState inputWall = ModBlocks.PROGRAMMABLE_INPUT.getDefaultState()
                .withProperty(com.vandorlabs.blocks.BlockProgrammableInput.FACING,EnumFacing.NORTH)
                .withProperty(com.vandorlabs.blocks.BlockProgrammableInput.KEYBOARD,false)
                .withProperty(com.vandorlabs.blocks.BlockProgrammableInput.UPPER,true);
        IBlockState inputKeyboard=inputWall
                .withProperty(com.vandorlabs.blocks.BlockProgrammableInput.KEYBOARD,true)
                .withProperty(com.vandorlabs.blocks.BlockProgrammableInput.UPPER,false);
        IBlockState fullWall=ModBlocks.PROGRAMMABLE_FULL_INPUT.getDefaultState()
                .withProperty(com.vandorlabs.blocks.BlockProgrammableInput.FACING,EnumFacing.NORTH)
                .withProperty(com.vandorlabs.blocks.BlockProgrammableInput.KEYBOARD,false)
                .withProperty(com.vandorlabs.blocks.BlockProgrammableInput.UPPER,false);
        IBlockState fullFloor=fullWall.withProperty(
                com.vandorlabs.blocks.BlockProgrammableInput.KEYBOARD,true);
        onServer(mc,()->{
        int y = PLATFORM0.getY();
        BlockPos.getAllInBox(PLATFORM0, PLATFORM1).forEach(pos -> {
            world.setBlockState(pos, Blocks.STONE.getDefaultState(), 2);
        });
        for (int z = -10; z <= 10; z++) {
            for (int x = -10; x <= 10; x++) {
                world.setBlockToAir(new BlockPos(x, y + 1, z));
                world.setBlockToAir(new BlockPos(x, y + 2, z));
                world.setBlockToAir(new BlockPos(x, y + 3, z));
            }
        }
        BlockPos.getAllInBox(new BlockPos(-6, Y + 3, -9),
                new BlockPos(5, Y + 3, -7)).forEach(pos ->
                        world.setBlockState(pos, Blocks.STONE.getDefaultState(), 2));
        place(world, SELECTOR, ModBlocks.ANIMATED_SCREEN_SELECTOR,
                BlockAnimatedScreenSelector.FACING, EnumFacing.NORTH);
        place(world, CONTROL, ModBlocks.PROGRAMMABLE_BLOCK,
                BlockAnimatedScreenSelector.FACING, EnumFacing.NORTH);
        place(world, CONSOLE, ModBlocks.PROGRAMMABLE_CONSOLE,
                BlockAnimatedScreenSelector.FACING, EnumFacing.NORTH);
        place(world, DIAGONAL, ModBlocks.PROGRAMMABLE_DIAGONAL_SCREEN,
                BlockAnimatedScreenSelector.FACING, EnumFacing.NORTH);
        placeDiagonal(world, DIAGONAL_UP, false);
        placeDiagonal(world, DIAGONAL_DOWN, true);
        for (int dx = -1; dx <= 19; dx++) {
            world.setBlockState(WALL_DISPLAY.add(dx, -1, 0),
                    Blocks.STONE.getDefaultState(), 2);
        }
        world.setBlockState(WALL_DISPLAY.add(-1, 0, 0),
                Blocks.COBBLESTONE_WALL.getDefaultState(), 2);
        for (int depth = 0; depth < 3; depth++) {
            for (int row : new int[] {0, 2})
                world.setBlockState(WALL_DISPLAY.add(44 + depth, -1, row),
                        Blocks.STONE.getDefaultState(), 2);
            BlockPos wallPos = WALL_DISPLAY.add(44 + depth, 0, 0);
            world.setBlockState(wallPos, ModBlocks.PROGRAMMABLE_WALL.getDefaultState()
                    .withProperty(com.vandorlabs.blocks.BlockProgrammableWall.FACING,
                            EnumFacing.NORTH)
                    .withProperty(com.vandorlabs.blocks.BlockProgrammableWall.DEPTH, depth), 2);
            BlockPos glassPos = WALL_DISPLAY.add(44 + depth, 0, 2);
            world.setBlockState(glassPos, block("programmable_glass").getDefaultState()
                    .withProperty(com.vandorlabs.blocks.BlockProgrammableGlass.DEPTH, depth), 2);
        }
        IBlockState plainNorth = ModBlocks.PROGRAMMABLE_WALL.getDefaultState()
                .withProperty(com.vandorlabs.blocks.BlockProgrammableWall.FACING,
                        EnumFacing.NORTH);
        BlockPos thickPorthole = WALL_DISPLAY.add(64, 0, 0);
        IBlockState thickState = ModBlocks.PROGRAMMABLE_PORTHOLE_BLOCK.getDefaultState()
                .withProperty(com.vandorlabs.blocks.BlockProgrammableWall.FACING,
                        EnumFacing.NORTH);
        world.setBlockState(thickPorthole, thickState, 2);
        TileEntityAnimatedScreenSelector thickTile =
                (TileEntityAnimatedScreenSelector) world.getTileEntity(thickPorthole);
        thickTile.setHousingTexture(2);
        thickTile.setGlassShade(1);
        world.notifyBlockUpdate(thickPorthole, thickState, thickState, 3);
        IBlockState plainEast = plainNorth.withProperty(
                com.vandorlabs.blocks.BlockProgrammableWall.FACING, EnumFacing.EAST);
        for (int dx : new int[] {52, 53, 56, 57})
            world.setBlockState(WALL_DISPLAY.add(dx, 0, 0),
                    dx == 52 || dx == 56 ? plainNorth : plainEast, 2);
        for (int dz : new int[] {-1, 1})
            world.setBlockState(WALL_DISPLAY.add(57, 0, dz), plainEast, 2);
        IBlockState plainSouth = plainNorth.withProperty(
                com.vandorlabs.blocks.BlockProgrammableWall.FACING, EnumFacing.SOUTH);
        IBlockState plainWest = plainNorth.withProperty(
                com.vandorlabs.blocks.BlockProgrammableWall.FACING, EnumFacing.WEST);
        for (int center : new int[] {110, 116}) {
            world.setBlockState(WALL_DISPLAY.add(center - 1, 0, 0), plainNorth, 2);
            world.setBlockState(WALL_DISPLAY.add(center, 0, 0), plainEast, 2);
            world.setBlockState(WALL_DISPLAY.add(center + 1, 0, 0), plainSouth, 2);
        }
        world.setBlockState(WALL_DISPLAY.add(110, 0, -1), plainWest, 2);
        for (int dz : new int[] {-1, 1})
            world.setBlockState(WALL_DISPLAY.add(116, 0, dz), plainWest, 2);
        world.setBlockState(WALL_DISPLAY.add(121, 0, 0), plainSouth.withProperty(
                com.vandorlabs.blocks.BlockProgrammableWall.DEPTH, 1), 2);
        world.setBlockState(WALL_DISPLAY.add(122, 0, 0), plainEast.withProperty(
                com.vandorlabs.blocks.BlockProgrammableWall.DEPTH, 1), 2);
        world.setBlockState(WALL_DISPLAY.add(122, 0, -1), plainWest.withProperty(
                com.vandorlabs.blocks.BlockProgrammableWall.DEPTH, 2), 2);
        for (int i = 0; i < 4; i++) {
            Block block = i == 0 ? ModBlocks.PROGRAMMABLE_WALL
                    : i == 1 ? ModBlocks.PROGRAMMABLE_PORTHOLE_WALL
                    : ModBlocks.PROGRAMMABLE_DIAGONAL_WALL;
            BlockPos wallPos = WALL_DISPLAY.add(i < 2 ? i : i + 1, 0, 0);
            IBlockState wallState = block.getDefaultState().withProperty(
                    com.vandorlabs.blocks.BlockProgrammableWall.FACING,
                    EnumFacing.NORTH);
            if (i == 3) wallState = wallState.withProperty(
                    com.vandorlabs.blocks.BlockProgrammableWall.INVERTED, true);
            world.setBlockState(wallPos, wallState, 2);
            TileEntity tile = world.getTileEntity(wallPos);
            if (tile instanceof TileEntityAnimatedScreenSelector) {
                ((TileEntityAnimatedScreenSelector) tile).setHousingTexture(i);
                world.notifyBlockUpdate(wallPos, wallState, wallState, 3);
            }
        }
        BlockPos joined = WALL_DISPLAY.add(2, 0, 0);
        IBlockState joinedState = ModBlocks.PROGRAMMABLE_PORTHOLE_WALL
                .getDefaultState().withProperty(
                        com.vandorlabs.blocks.BlockProgrammableWall.FACING,
                        EnumFacing.NORTH);
        world.setBlockState(joined, joinedState, 2);
        ((TileEntityAnimatedScreenSelector) world.getTileEntity(WALL_DISPLAY.east()))
                .setJoinPortholes(true);
        TileEntityAnimatedScreenSelector joinedTile =
                (TileEntityAnimatedScreenSelector) world.getTileEntity(joined);
        joinedTile.setJoinPortholes(true);
        joinedTile.setGlassShade(1);
        joinedTile.setHousingTexture(2);
        for (int dx = 1; dx <= 2; dx++) {
            BlockPos upperPorthole = WALL_DISPLAY.add(dx, 1, 0);
            world.setBlockState(upperPorthole, joinedState, 2);
            TileEntityAnimatedScreenSelector upperTile =
                    (TileEntityAnimatedScreenSelector) world.getTileEntity(upperPorthole);
            upperTile.setJoinPortholes(true);
            upperTile.setGlassShade(1);
            upperTile.setHousingTexture(dx);
        }
        for (int offset = 6; offset <= 7; offset++) {
            BlockPos cornerPos = WALL_DISPLAY.add(offset, 0, 0);
            IBlockState cornerState = ModBlocks.PROGRAMMABLE_DIAGONAL_WALL
                    .getDefaultState().withProperty(
                            com.vandorlabs.blocks.BlockProgrammableWall.FACING,
                            EnumFacing.NORTH).withProperty(
                            com.vandorlabs.blocks.BlockProgrammableWall.INVERTED,
                            offset == 7);
            world.setBlockState(cornerPos, cornerState, 2);
            ((TileEntityAnimatedScreenSelector) world.getTileEntity(cornerPos))
                    .setHousingTexture(offset == 6 ? 1 : 2);
            if (offset == 7)
                ((TileEntityAnimatedScreenSelector) world.getTileEntity(cornerPos))
                        .setDiagonalFullWidth(true);
            BlockPos turnPos = cornerPos.north();
            world.setBlockState(turnPos, cornerState.withProperty(
                    com.vandorlabs.blocks.BlockProgrammableWall.FACING,
                    EnumFacing.EAST), 2);
            ((TileEntityAnimatedScreenSelector) world.getTileEntity(turnPos))
                    .setHousingTexture(offset == 6 ? 1 : 2);
            if (offset == 7)
                ((TileEntityAnimatedScreenSelector) world.getTileEntity(turnPos))
                        .setDiagonalFullWidth(true);
        }
        BlockPos cornerTurn = WALL_DISPLAY.add(10, 0, 0);
        for (int offset : new int[] {130, 134}) {
            BlockPos outsideCorner = WALL_DISPLAY.add(offset, 0, 0);
            for (int arm = 0; arm < 2; arm++) {
                BlockPos at = arm == 0 ? outsideCorner : outsideCorner.north();
                world.setBlockState(at.down(), Blocks.STONE.getDefaultState(), 2);
                world.setBlockState(at, ModBlocks.PROGRAMMABLE_DIAGONAL_WALL
                        .getDefaultState().withProperty(
                                com.vandorlabs.blocks.BlockProgrammableWall.FACING,
                                arm == 0 ? EnumFacing.NORTH : EnumFacing.EAST), 2);
                TileEntityAnimatedScreenSelector cornerTile =
                        (TileEntityAnimatedScreenSelector) world.getTileEntity(at);
                cornerTile.setHousingTexture(2);
                cornerTile.setDiagonalFullWidth(offset == 134);
            }
        }
        IBlockState turnState = ModBlocks.PROGRAMMABLE_DIAGONAL_WALL
                .getDefaultState().withProperty(
                        com.vandorlabs.blocks.BlockProgrammableWall.FACING,
                        EnumFacing.NORTH);
        world.setBlockState(cornerTurn, turnState, 2);
        ((TileEntityAnimatedScreenSelector) world.getTileEntity(cornerTurn))
                .setHousingTexture(1);
        world.setBlockState(cornerTurn.north(), turnState.withProperty(
                com.vandorlabs.blocks.BlockProgrammableWall.FACING,
                EnumFacing.WEST), 2);
        world.setBlockState(cornerTurn.south(), turnState.withProperty(
                com.vandorlabs.blocks.BlockProgrammableWall.FACING,
                EnumFacing.EAST), 2);
        ((TileEntityAnimatedScreenSelector) world.getTileEntity(cornerTurn.south()))
                .setHousingTexture(2);
        BlockPos threeCorner = WALL_DISPLAY.add(18, 0, 0);
        world.setBlockState(threeCorner, turnState, 2);
        world.setBlockState(threeCorner.west(), turnState, 2);
        world.setBlockState(threeCorner.south(), turnState.withProperty(
                com.vandorlabs.blocks.BlockProgrammableWall.FACING,
                EnumFacing.WEST), 2);
        world.setBlockState(threeCorner.south().down(),
                Blocks.STONE.getDefaultState(), 2);
        for (int offset : new int[] {33, 38}) {
            BlockPos center = WALL_DISPLAY.add(offset, 0, 0);
            world.setBlockState(center, turnState, 2);
            world.setBlockState(center.south(), turnState.withProperty(
                    com.vandorlabs.blocks.BlockProgrammableWall.FACING, EnumFacing.EAST), 2);
            if (offset == 33) {
                world.setBlockState(center.west(), turnState, 2);
                world.setBlockState(center.east(), turnState, 2);
            }
        }
        for (int dy = 0; dy <= 1; dy++) {
            BlockPos verticalPos = WALL_DISPLAY.add(13, dy, 0);
            world.setBlockState(verticalPos, joinedState, 2);
            TileEntityAnimatedScreenSelector verticalTile =
                    (TileEntityAnimatedScreenSelector) world.getTileEntity(verticalPos);
            verticalTile.setJoinPortholes(true);
            verticalTile.setHousingTexture(1);
        }
        BlockPos singlePos = WALL_DISPLAY.add(14, 0, 0);
        world.setBlockState(singlePos, joinedState, 2);
        ((TileEntityAnimatedScreenSelector) world.getTileEntity(singlePos))
                .setHousingTexture(2);
        for (int dx = 22; dx <= 28; dx++) {
            if (dx == 24 || dx == 25) continue;
            int rows = dx < 26 ? (dx == 22 ? 2 : 1) : 3;
            for (int dy = 0; dy < rows; dy++) {
                BlockPos panePos = WALL_DISPLAY.add(dx, dy, 0);
                world.setBlockState(panePos, joinedState, 2);
                TileEntityAnimatedScreenSelector pane =
                        (TileEntityAnimatedScreenSelector) world.getTileEntity(panePos);
                pane.setJoinPortholes(true);
                pane.setHousingTexture(1);
            }
        }
        world.setBlockState(DIAGONAL_DOWN.up(),Blocks.STONE.getDefaultState(),2);
        world.setBlockState(INPUT_WALL, inputWall, 2);
        configureInputs(world, INPUT_WALL, 2, 2);
        setInputWallPosition(world, INPUT_WALL, 1);
        setInputSmall(world, INPUT_WALL, true);
        world.setBlockState(INPUT_KEYBOARD, inputKeyboard, 2);
        configureInputs(world, INPUT_KEYBOARD, 3, 3);
        setInputSmall(world, INPUT_KEYBOARD, true);
        place(world, HALF_CONSOLE, ModBlocks.PROGRAMMABLE_HALF_CONSOLE,
                BlockAnimatedScreenSelector.FACING, EnumFacing.NORTH);
        configureInputs(world, HALF_CONSOLE, 4, 14);
        });
        EntityPlayerMP serverPlayer = mc.getIntegratedServer().getPlayerList()
                .getPlayerByUsername(mc.player.getName());
        if (serverPlayer == null) {
            throw new IllegalStateException("render lab server player unavailable");
        }
        try {
            mc.getIntegratedServer().addScheduledTask(() -> {
                if(!Boolean.getBoolean("vandorlabs.dialogChecksOnly")){
                DoorRuntimeChecks.run(world, serverPlayer);
                LargeDoorRuntimeChecks.run(world,serverPlayer);
                DisplayTableRuntimeChecks.run(world, serverPlayer);
                ChairRuntimeChecks.run(world, serverPlayer);
                MatterInfuserRuntimeChecks.run(world);
                UtilityStorageRuntimeChecks.run(world);
                com.vandorlabs.construction.FrameMachineRuntimeChecks.run(world,serverPlayer);
                try{TurntableRuntimeChecks.run((net.minecraft.world.WorldServer)world,serverPlayer);}catch(Exception failure){throw new IllegalStateException("turntable runtime",failure);}
                try{ModularGearRuntimeChecks.run((net.minecraft.world.WorldServer)world,serverPlayer);}catch(Exception failure){throw new IllegalStateException("modular gear runtime",failure);}
                TextureLayoutRuntimeChecks.run(world,serverPlayer);
                WaterloggedRuntimeChecks.run(world);
                TokenSlotRuntimeChecks.run((net.minecraft.world.WorldServer)world);
                DoorSecurityRuntimeChecks.run((net.minecraft.world.WorldServer)world);
                WirelessRedstoneRuntimeChecks.run((net.minecraft.world.WorldServer)world);
                TurntablePerformanceRuntimeChecks.server((net.minecraft.world.WorldServer)world);
                try{CockpitRuntimeChecks.run((net.minecraft.world.WorldServer)world,serverPlayer);}catch(Exception failure){throw new IllegalStateException("cockpit integration",failure);}
                try{NonWheeledGearRuntimeChecks.run((net.minecraft.world.WorldServer)world,serverPlayer);}catch(Exception failure){throw new IllegalStateException("non-wheeled landing gear",failure); }
                }
                UtilityVisualFixtures.build(world);
                TextureLayoutVisualFixtures.build(world);
                GearVisualFixtures.build(world);
                CockpitVisualFixtures.build(world);
                TokenSlotVisualChecks.build(world);
                if(!Boolean.getBoolean("vandorlabs.dialogChecksOnly")){
                CopyCompatibilityRuntimeChecks.run(world, serverPlayer);
                RedstoneChannelRuntimeChecks.run(serverPlayer.world, serverPlayer);
                ControllerRuntimeChecks.run(world, serverPlayer);
                try{MovingDeviceRuntimeChecks.run((net.minecraft.world.WorldServer)world,serverPlayer);}catch(Exception failure){throw new IllegalStateException("moving device removal and configuration",failure);}
                }
                ControllerRuntimeChecks.buildFixture(world, serverPlayer);
                try{TurntableRuntimeChecks.fixture((net.minecraft.world.WorldServer)world,serverPlayer);}catch(Exception failure){throw new IllegalStateException("turntable fixtures",failure);}
                ModularGearRuntimeChecks.fixture((net.minecraft.world.WorldServer)world);
                FixedGearRuntimeChecks.fixture((net.minecraft.world.WorldServer)world,serverPlayer);
                if(!Boolean.getBoolean("vandorlabs.dialogChecksOnly"))TokenSlotPulseRuntimeCheck.start((net.minecraft.world.WorldServer)world);
            }).get();
        } catch (Exception exception) {
            throw new IllegalStateException("Controller server-thread contracts failed",exception);
        }
        if(!Boolean.getBoolean("vandorlabs.dialogChecksOnly")){
        onServer(mc, () -> {
            ScreenRuntimeChecks.run(serverPlayer);
            MaterialRuntimeChecks.run(serverPlayer);
            StorageRuntimeChecks.server(world,serverPlayer);
        });
        ScreenRuntimeChecks.checkClientPlacement(mc);
        try{UtilityItemRuntimeChecks.run(mc,outDir);GearItemRuntimeChecks.run(mc,outDir);CockpitItemRuntimeChecks.run(mc,outDir);DataTokenRuntimeChecks.run(mc,outDir);}catch(Exception failure){throw new IllegalStateException("utility item rendering",failure);}
        CustomMaterialRuntimeChecks.run(mc.player);
        DeviceRenderBenchmark.run(mc,outDir);
        ItemRuntimeChecks.run(serverPlayer);
        }
        onServer(mc,()->{
        // Rebuild programmable fixtures after destructive runtime contracts.
        // Keeping render targets downstream from test mutations also avoids
        // integrated-server/client ordering races in a reused world.
        place(world, CONSOLE, ModBlocks.PROGRAMMABLE_CONSOLE,
                BlockAnimatedScreenSelector.FACING, EnumFacing.NORTH);
        world.setBlockState(INPUT_WALL, inputWall, 2);
        configureInputs(world, INPUT_WALL, 2, 2);
        setInputWallPosition(world, INPUT_WALL, 1);
        setInputSmall(world, INPUT_WALL, true);
        world.setBlockState(INPUT_KEYBOARD, inputKeyboard, 2);
        configureInputs(world, INPUT_KEYBOARD, 3, 3);
        setInputSmall(world, INPUT_KEYBOARD, true);
        place(world, HALF_CONSOLE, ModBlocks.PROGRAMMABLE_HALF_CONSOLE,
                BlockAnimatedScreenSelector.FACING, EnumFacing.NORTH);
        configureInputs(world, HALF_CONSOLE, 4, 14);
        world.setBlockState(FULL_INPUT_WALL, fullWall, 2);
        configureScreen(world, FULL_INPUT_WALL, "engineering_screen");
        world.setBlockState(FULL_INPUT_FLOOR, fullFloor, 2);
        configureScreen(world, FULL_INPUT_FLOOR, "engineering_screen");
        // Runtime door checks use nearby temporary positions. Clear their
        // whole camera corridor (including upper door halves/TESRs), then
        // build the adjacent pair so no intermittent fixture can occlude it.
        BlockPos.getAllInBox(new BlockPos(-10, Y, 5),
                new BlockPos(-6, Y + 2, 8)).forEach(world::setBlockToAir);
        place(world, WIDE_LEFT, ModBlocks.ANIMATED_SCREEN_SELECTOR,
                BlockAnimatedScreenSelector.FACING, EnumFacing.NORTH);
        place(world, WIDE_RIGHT, ModBlocks.ANIMATED_SCREEN_SELECTOR,
                BlockAnimatedScreenSelector.FACING, EnumFacing.NORTH);
        configureScreen(world, WIDE_LEFT, "ship_rounded_wide_1_left");
        configureScreen(world, WIDE_RIGHT, "ship_rounded_wide_1_right");
        String[] columns = {"left", "center", "right"};
        for (int row = 0; row < 2; row++) {
            for (int column = 0; column < 3; column++) {
                BlockPos pos = CRUISER_GRID.add(column, 1 - row, 0);
                place(world, pos, ModBlocks.ANIMATED_SCREEN_SELECTOR,
                        BlockAnimatedScreenSelector.FACING, EnumFacing.NORTH);
                configureScreen(world, pos, "cruiser_three_views_"
                        + (row == 0 ? "top_" : "bottom_") + columns[column]);
            }
        }
        placeChair(world, CHAIR_COMMAND, 0);
        placeChair(world, CHAIR_COMPANION, 1);
        placeChair(world, CHAIR_OPERATOR, 2);
        placeChair(world, CHAIR_CONFERENCE, 3);
        placeChair(world, CHAIR_MESS_HALL, 4);
        String[] materials = {"stitched_padding", "seamed_padding",
                "ribbed_padding", "wall_pipes", "framed_wall_pipes"};
        for (int index = 0; index < materials.length; index++) {
            int finish = java.util.Arrays.asList(
                    com.vandorlabs.tiles.ScreenHousingTextures.IDS).indexOf(materials[index]);
            Block material = finish >= 0 ? ModBlocks.PROGRAMMABLE_BLOCK
                    : Block.REGISTRY.getObject(new ResourceLocation("vandorlabs", materials[index]));
            BlockPos location = MATERIAL_GRID.add(index % 4, 3 - index / 4, 0);
            world.setBlockState(location, material.getDefaultState(), 2);
            if (finish >= 0) ((TileEntityAnimatedScreenSelector)
                    world.getTileEntity(location)).setHousingTexture(finish);
        }
        String[] hullFloors = {"light_alloy_hull", "dark_gunmetal_hull",
                "midnight_matte_hull", "midnight_satin_hull",
                "bluegray", "burgundy",
                "metal_floor"};
        for (int index = 0; index < hullFloors.length; index++) {
            String id = hullFloors[index];
            int finish = java.util.Arrays.asList(
                    com.vandorlabs.tiles.ScreenHousingTextures.IDS).indexOf(id);
            Block hull = finish >= 0 ? ModBlocks.PROGRAMMABLE_BLOCK
                    : Block.REGISTRY.getObject(new ResourceLocation("vandorlabs", id));
            BlockPos at = MATERIAL_GRID.add(4 + index % 2, 3 - index / 2, 0);
            world.setBlockState(at, hull.getDefaultState(), 2);
            if (finish >= 0) ((TileEntityAnimatedScreenSelector)
                    world.getTileEntity(at)).setHousingTexture(finish);
        }
        Block ceilingThruster = Block.REGISTRY.getObject(
                new ResourceLocation("vandorlabs", "ion_drive"));
        String[] ceilingFamilies = {"rocket_thruster", "ion_drive",
                "plasma_vent", "impulse_engine"};
        for (int family = 0; family < ceilingFamilies.length; family++) {
            Block familyBlock = Block.REGISTRY.getObject(new ResourceLocation(
                    "vandorlabs", ceilingFamilies[family]));
            BlockPos familyAnchor = CEILING_THRUSTER.east((family % 2) * 4)
                    .north((family / 2) * 4);
            for (int x = 0; x < 2; x++) {
                for (int localY = 0; localY < 2; localY++) {
                    BlockPos member = familyAnchor.east(x).north(localY);
                    world.setBlockState(member, familyBlock.getDefaultState()
                            .withProperty(com.vandorlabs.blocks.BlockPropulsionLight.FACING,
                                    EnumFacing.DOWN), 2);
                    TileEntity streamTile = world.getTileEntity(member);
                    if (streamTile instanceof com.vandorlabs.tiles.TileEntityRedstoneLight)
                        ((com.vandorlabs.tiles.TileEntityRedstoneLight) streamTile)
                                .setParticleStreamSelected(true);
                }
            }
        }
        for (int x = 0; x < 2; x++) {
            for (int localY = 0; localY < 2; localY++) {
                world.setBlockState(FLOOR_THRUSTER.east(x).south(localY),
                        ceilingThruster.getDefaultState().withProperty(
                                com.vandorlabs.blocks.BlockPropulsionLight.FACING,
                                EnumFacing.UP), 2);
                world.setBlockState(WALL_THRUSTER.east(x).up(localY),
                        ceilingThruster.getDefaultState().withProperty(
                                com.vandorlabs.blocks.BlockPropulsionLight.FACING,
                                EnumFacing.NORTH), 2);
            }
        }
        });
        System.out.println("[vandorlabs][reprolab] platform built");
    }

    private static void checkDistantGeometry(Minecraft mc) {
        int gear=0,ramps=0,walls=0;
        if(Math.abs(mc.player.posX-(GALLERY_X+.5))>1 || Math.abs(mc.player.posZ+98)>1)
            throw new IllegalStateException("distant camera not settled: "+mc.player.posX+","+mc.player.posY+","+mc.player.posZ);
        for(TileEntity tile:mc.world.loadedTileEntityList) {
            BlockPos p=tile.getPos();
            if(Math.abs(p.getX()-GALLERY_X)>14 || p.getZ()<-22 || p.getZ()>-14)continue;
            boolean moved=tile instanceof com.vandorlabs.tiles.TileEntityControlledRamp;
            boolean wheel=tile instanceof com.vandorlabs.tiles.TileEntityLandingGear
                    && p.equals(new BlockPos(GALLERY_X-6,GALLERY_Y+5,-18));
            boolean wall=tile instanceof TileEntityAnimatedScreenSelector
                    && mc.world.getBlockState(p).getBlock() instanceof com.vandorlabs.blocks.BlockProgrammableWall;
            if(!moved && !wheel && !wall)continue;
            double distance=tile.getDistanceSq(mc.player.posX,mc.player.posY,mc.player.posZ);
            if(distance<=4096 || distance>=tile.getMaxRenderDistanceSquared())
                throw new IllegalStateException("world geometry still uses short tile cutoff: "+tile.getClass());
            if(moved)ramps++;if(wheel)gear++;if(wall)walls++;
        }
        if(gear!=1 || ramps==0 || walls!=12)throw new IllegalStateException("distant geometry fixture not synchronized: gear="+gear+" ramps="+ramps+" walls="+walls);
        System.out.println("[vandorlabs][reprolab] distant-geometry-runtime PASS gear="+gear+" rampCells="+ramps+" walls="+walls+" at more than 64 blocks");
    }

    private static void onServer(Minecraft mc,Runnable action){
        try {mc.getIntegratedServer().addScheduledTask(action).get();}
        catch(Exception e){throw new IllegalStateException("Render lab server world setup failed",e);}
    }

    private static void placeChair(World world, BlockPos pos, int style) {
        Block raw = ModBlocks.PROGRAMMABLE_CHAIR;
        IBlockState lower = raw.getDefaultState()
                .withProperty(BlockBridgeChair.FACING, EnumFacing.NORTH)
                .withProperty(BlockBridgeChair.UPPER, false);
        world.setBlockState(pos, lower, 2);
        world.setBlockState(pos.up(), lower.withProperty(BlockBridgeChair.UPPER, true), 2);
        ((com.vandorlabs.tiles.TileEntityProgrammableChair)
                world.getTileEntity(pos)).setStyle(style);
    }

    private static void buildGalleryStage(World world, String shot) {
        // Ramp cells are created by their server controller. A client-side clear
        // after chunk arrival would erase them without generating new packets.
        if(world.isRemote && shot.equals("gallery_distant_geometry"))return;
        if(shot.startsWith("gallery_canopy_motion_")){CanopyDocumentationScenes.build(world,shot);
        } else if(shot.startsWith("gallery_acceptance_")) {
            world.getGameRules().setOrCreateGameRule("doMobSpawning","false");
            boolean drops=world.getGameRules().getBoolean("doTileDrops");
            world.getGameRules().setOrCreateGameRule("doTileDrops","false");
            try {
                BlockPos.getAllInBox(new BlockPos(GALLERY_X-2,GALLERY_Y+1,-20),
                        new BlockPos(GALLERY_X+2,GALLERY_Y+3,-16)).forEach(world::setBlockToAir);
                ConnectionAcceptance.build(world,shot,GALLERY_X,GALLERY_Y);
            } finally {
                world.getGameRules().setOrCreateGameRule("doTileDrops",Boolean.toString(drops));
            }
            return;
        }
        world.getGameRules().setOrCreateGameRule("doMobSpawning", "false");
        boolean tileDrops=world.getGameRules().getBoolean("doTileDrops");
        world.getGameRules().setOrCreateGameRule("doTileDrops","false");
        // Documentation lives in its own empty chunk so the ordinary compact
        // regression fixtures never appear behind the catalog.
        for (Entity entity : new ArrayList<Entity>(world.loadedEntityList)) {
            if (!(entity instanceof EntityPlayer) && entity.getEntityBoundingBox().intersects(new net.minecraft.util.math.AxisAlignedBB(GALLERY_X-20,0,-32,GALLERY_X+20,32,0))) entity.setDead();
        }
        if(Boolean.getBoolean("vandorlabs.documentationDoorGif") || Boolean.getBoolean("vandorlabs.documentationAnimations")) {
            // A clean backdrop also removes leftovers from earlier gallery runs.
            BlockPos.getAllInBox(new BlockPos(GALLERY_X-20,GALLERY_Y,-32),
                    new BlockPos(GALLERY_X+20,GALLERY_Y+30,0)).forEach(world::setBlockToAir);
            world.setWorldTime(6000);
            world.getGameRules().setOrCreateGameRule("doDaylightCycle","false");
        }
        if (shot.equals("gallery_close_display_viewscreen")) {
            // The earlier ramp examples reserve cells beyond the ordinary
            // one-scene area. Clear those before starting the close-up guide.
            BlockPos.getAllInBox(new BlockPos(GALLERY_X - 20, GALLERY_Y, -30),
                    new BlockPos(GALLERY_X + 20, GALLERY_Y + 12, -10))
                    .forEach(world::setBlockToAir);
            BlockPos.getAllInBox(new BlockPos(GALLERY_X - 20, GALLERY_Y - 1, -30),
                    new BlockPos(GALLERY_X + 20, GALLERY_Y - 1, -10))
                    .forEach(pos -> world.setBlockState(pos,
                            Blocks.GRASS.getDefaultState(), 2));
        }
        BlockPos.getAllInBox(new BlockPos(GALLERY_X - 14, GALLERY_Y, -22),
                new BlockPos(GALLERY_X + 14, GALLERY_Y + 9, -14))
                .forEach(world::setBlockToAir);
        BlockPos.getAllInBox(new BlockPos(GALLERY_X - 14, GALLERY_Y - 1, -22),
                new BlockPos(GALLERY_X + 14, GALLERY_Y - 1, -14))
                .forEach(pos -> world.setBlockState(pos,
                        Blocks.GRASS.getDefaultState(), 2));
        world.getGameRules().setOrCreateGameRule("doTileDrops",Boolean.toString(tileDrops));
        if(shot.startsWith("gallery_gear_")){if(shot.contains("_mount_"))GearDocumentationScenes.build(world,shot);return;}
        if(shot.startsWith("gallery_canopy_motion_")){CanopyDocumentationScenes.build(world,shot);
        } else if(shot.startsWith("gallery_acceptance_")) {
            BlockPos.getAllInBox(new BlockPos(GALLERY_X-14,GALLERY_Y,-23),
                    new BlockPos(GALLERY_X+14,GALLERY_Y+16,-13)).forEach(world::setBlockToAir);
            ConnectionAcceptance.build(world,shot,GALLERY_X,GALLERY_Y);
        } else if(shot.equals("gallery_join_flat_glass_wall_caps")) {
            DiagonalJoinGallery.flatGlassWallCaps(world,GALLERY_X,GALLERY_Y);
        } else if(shot.equals("gallery_join_glass_wall_caps")) {
            DiagonalJoinGallery.glassWallCaps(world,GALLERY_X,GALLERY_Y);
        } else if(shot.startsWith("gallery_join_mixed_")) {
            DiagonalJoinGallery.mixed(world,GALLERY_X,GALLERY_Y,shot.endsWith("glass"));
        } else if(shot.startsWith("gallery_glass_finishes_")) {
            DiagonalJoinGallery.finishes(world,GALLERY_X,GALLERY_Y,Integer.parseInt(shot.substring("gallery_glass_finishes_".length())));
        } else if(shot.startsWith("gallery_join_matrix_")) {
            DiagonalJoinGallery.build(world,shot,GALLERY_X,GALLERY_Y);
        } else if(shot.startsWith("gallery_signal_")) {
            SignalControlAnimationCapture.build(world,shot);
        } else if(shot.equals("gallery_distant_geometry")) {
            world.setWorldTime(6000);
            world.getGameRules().setOrCreateGameRule("doDaylightCycle","false");
            BlockPos gearPos=new BlockPos(GALLERY_X-6,GALLERY_Y+5,-18);
            com.vandorlabs.blocks.BlockTelescopicLandingGear gear=(com.vandorlabs.blocks.BlockTelescopicLandingGear)block("landing_gear");
            world.setBlockState(gearPos,gear.getDefaultState(),3);
            if(!world.isRemote) {
                com.vandorlabs.tiles.TileEntityLandingGear tile=(com.vandorlabs.tiles.TileEntityLandingGear)world.getTileEntity(gearPos);
                if(!tile.configure(0,0,32,3))throw new IllegalStateException("distant gear configuration failed");
                gear.setExtended(world,gearPos,true);
                EntityPlayerMP owner=null;
                for(EntityPlayer player:world.playerEntities)if(player instanceof EntityPlayerMP){owner=(EntityPlayerMP)player;break;}
                if(owner==null)throw new IllegalStateException("distant ramp owner missing");
                ControllerRuntimeChecks.buildGalleryModeFixture(world,owner,new BlockPos(GALLERY_X+6,GALLERY_Y,-21),false,false,true);
            }
            for(int row=0;row<4;row++) {
                BlockPos wall=new BlockPos(GALLERY_X,GALLERY_Y+row,-18);
                world.setBlockState(wall,ModBlocks.PROGRAMMABLE_DIAGONAL_WALL.getDefaultState(),3);
                world.setBlockState(wall.east(2),ModBlocks.PROGRAMMABLE_WALL.getDefaultState(),3);
                world.setBlockState(wall.west(2),ModBlocks.PROGRAMMABLE_PORTHOLE_WALL.getDefaultState(),3);
            }
        } else if (shot.equals("gallery_storage_sets")) {
            StorageRuntimeChecks.build(world,GALLERY_X,GALLERY_Y);
        } else if (shot.startsWith("gallery_trapdoor_")) {
            TrapdoorGallery.build(world,shot.substring("gallery_trapdoor_".length()),GALLERY_X,GALLERY_Y);
        } else if (shot.startsWith("gallery_close_display_")) {
            String kind = shot.substring("gallery_close_display_".length());
            BlockPos at = new BlockPos(GALLERY_X, GALLERY_Y, -18);
            if (kind.equals("viewscreen") || kind.equals("console"))
                place(world, at, kind.equals("console") ? ModBlocks.PROGRAMMABLE_CONSOLE
                        : ModBlocks.ANIMATED_SCREEN_SELECTOR,
                        BlockAnimatedScreenSelector.FACING, EnumFacing.NORTH);
            else if (kind.equals("diagonal_up") || kind.equals("diagonal_down"))
                placeDiagonal(world, at, kind.equals("diagonal_down"));
            else if (kind.equals("half_console")) {
                place(world, at, ModBlocks.PROGRAMMABLE_HALF_CONSOLE,
                        BlockAnimatedScreenSelector.FACING, EnumFacing.NORTH);
                configureInputs(world, at, 4, 14);
            } else if (kind.equals("input_wall") || kind.equals("input_keyboard")) {
                boolean keyboard = kind.equals("input_keyboard");
                world.setBlockState(at, ModBlocks.PROGRAMMABLE_INPUT.getDefaultState()
                        .withProperty(com.vandorlabs.blocks.BlockProgrammableInput.FACING,
                                EnumFacing.NORTH)
                        .withProperty(com.vandorlabs.blocks.BlockProgrammableInput.KEYBOARD,
                                keyboard)
                        .withProperty(com.vandorlabs.blocks.BlockProgrammableInput.UPPER,
                                !keyboard), 2);
                configureInputs(world, at, keyboard ? 3 : 2, keyboard ? 3 : 2);
                setInputSmall(world, at, true);
            } else if (kind.equals("full_input_wall") || kind.equals("full_input_floor")) {
                world.setBlockState(at, ModBlocks.PROGRAMMABLE_FULL_INPUT.getDefaultState()
                        .withProperty(com.vandorlabs.blocks.BlockProgrammableInput.FACING,
                                EnumFacing.NORTH)
                        .withProperty(com.vandorlabs.blocks.BlockProgrammableInput.KEYBOARD,
                                kind.equals("full_input_floor"))
                        .withProperty(com.vandorlabs.blocks.BlockProgrammableInput.UPPER,
                                false), 2);
                configureScreen(world, at, "engineering_screen");
            }
        } else if (shot.startsWith("gallery_close_thruster_")) {
            String suffix = shot.substring("gallery_close_thruster_".length());
            int split = suffix.lastIndexOf('_');
            String family = suffix.substring(0, split);
            String shape = suffix.substring(split + 1);
            BlockPos at = new BlockPos(GALLERY_X, GALLERY_Y + 1, -18);
            world.setBlockState(at, block(family).getDefaultState().withProperty(
                    com.vandorlabs.blocks.BlockPropulsionLight.FACING, EnumFacing.NORTH), 3);
            com.vandorlabs.blocks.BlockPropulsionLight.configureShape(world, at,
                    shape.equals("block") ? 0 : shape.equals("hexagon") ? 1 : 2);
            ((com.vandorlabs.tiles.TileEntityRedstoneLight)world.getTileEntity(at))
                    .setManualMode(1, true);
        } else if (shot.startsWith("gallery_close_light_")) {
            int style=Integer.parseInt(shot.substring("gallery_close_light_".length()));
            for (int i=0;i<2;i++) {
                BlockPos at=new BlockPos(GALLERY_X-1+i,GALLERY_Y+1,-18);
                world.setBlockState(at,ModBlocks.PROGRAMMABLE_LIGHT.getDefaultState(),3);
                com.vandorlabs.tiles.TileEntityProgrammableLight light=
                        (com.vandorlabs.tiles.TileEntityProgrammableLight)world.getTileEntity(at);
                light.configure(style,15);
                light.setOn(i==0);
            }
        } else if (shot.startsWith("gallery_close_control_")) {
            Block block=block(shot.substring("gallery_close_control_".length()));
            for (int i=0;i<2;i++) {
                BlockPos at=new BlockPos(GALLERY_X-1+i,GALLERY_Y+1,-18);
                // The south-facing camera reverses world X: Off is left, On is right.
                world.setBlockToAir(at);
                world.setBlockState(at.south(),Blocks.STONEBRICK.getDefaultState(),3);
                IBlockState state=block.getDefaultState();
                if (block instanceof com.vandorlabs.blocks.BlockVandorSwitch)
                    state=state.withProperty(com.vandorlabs.blocks.BlockVandorSwitch.FACING,
                                    EnumFacing.NORTH)
                            .withProperty(com.vandorlabs.blocks.BlockVandorSwitch.ON,i==0);
                else if (block instanceof com.vandorlabs.blocks.BlockIndustrialLever)
                    state=state.withProperty(net.minecraft.block.BlockHorizontal.FACING,
                                    EnumFacing.NORTH)
                            .withProperty(com.vandorlabs.blocks.BlockIndustrialLever.POWERED,
                                    i==0);
                world.setBlockState(at,state,3);
            }
        } else if (shot.startsWith("gallery_close_chair_")) {
            placeChair(world,new BlockPos(GALLERY_X,GALLERY_Y,-18),
                    Integer.parseInt(shot.substring("gallery_close_chair_".length())));
        } else if (shot.startsWith("gallery_close_material_")) {
            String group=shot.substring("gallery_close_material_".length());
            String[] ids=group.equals("hull")
                    ?new String[]{"light_alloy_hull","dark_gunmetal_hull","midnight_satin_hull"}
                    :group.equals("padding")
                    ?new String[]{"seamed_padding","ribbed_padding","stitched_padding"}
                    :group.equals("pipes")
                    ?new String[]{"wall_pipes","framed_wall_pipes","wall_vent"}
                    :new String[]{"clear_cockpit_glass","pale_cyan_cockpit_glass",
                            "smoked_cockpit_glass"};
            for (int i=0;i<ids.length;i++) {
                BlockPos at=new BlockPos(GALLERY_X-2+i*2,GALLERY_Y+1,-18);
                int finish=java.util.Arrays.asList(
                        com.vandorlabs.tiles.ScreenHousingTextures.IDS).indexOf(ids[i]);
                world.setBlockState(at,finish<0?(com.vandorlabs.persistence.RetiredCockpitGlass.variant("vandorlabs:"+ids[i])>=0?com.vandorlabs.persistence.RetiredCockpitGlass.state(com.vandorlabs.persistence.RetiredCockpitGlass.variant("vandorlabs:"+ids[i])):block(ids[i]).getDefaultState())
                        :ModBlocks.PROGRAMMABLE_BLOCK.getDefaultState(),3);
                if (finish>=0) ((TileEntityAnimatedScreenSelector)world.getTileEntity(at))
                        .setHousingTexture(finish);
            }
        } else if (shot.startsWith("gallery_finish_overview_") || shot.startsWith("gallery_catalog_material_")) {
            boolean current=shot.startsWith("gallery_catalog_material_");
            int page = Integer.parseInt(shot.substring((current?"gallery_catalog_material_":"gallery_finish_overview_").length()));
            java.util.List<Integer> choices=current?CurrentMaterialGallery.choices():null;
            for (int cell = 0; cell < 10; cell++) {
                int finish = page * 10 + cell;
                if (finish >= (current?choices.size():com.vandorlabs.tiles.ScreenHousingTextures.IDS.length)) break;
                if(current)finish=choices.get(finish);
                BlockPos at = new BlockPos(GALLERY_X + 4 - (cell % 5) * 2,
                        GALLERY_Y + (cell < 5 ? 3 : 1), -18);
                world.setBlockState(at, ModBlocks.PROGRAMMABLE_BLOCK.getDefaultState()
                        .withProperty(BlockAnimatedScreenSelector.FACING, EnumFacing.NORTH), 3);
                ((TileEntityAnimatedScreenSelector)world.getTileEntity(at))
                        .setHousingTexture(finish);
            }
        } else if (shot.startsWith("gallery_door_") || shot.startsWith("gallery_catalog_door_")) {
            buildCloseDoorGallery(world,shot);
        } else if (shot.startsWith("gallery_ramp_escalator_") && !world.isRemote) {
            EntityPlayerMP owner=null;for(EntityPlayer candidate:world.playerEntities)if(candidate instanceof EntityPlayerMP){owner=(EntityPlayerMP)candidate;break;}
            if(owner==null)throw new IllegalStateException("Escalator gallery player missing");
            double px=owner.posX,py=owner.posY,pz=owner.posZ;
            EscalatorRuntimeChecks.fixture(world,owner,new BlockPos(GALLERY_X,GALLERY_Y,-21),shot.endsWith("up") || shot.contains("walkway")?1:2,shot.contains("walkway")?0:3,8,EnumFacing.SOUTH,shot.contains("curve_in")?1:0);
            owner.setPosition(px,py,pz);
            double riderAlong=shot.endsWith("up")?.25:2.25;
            double riderY=GALLERY_Y+.5+com.vandorlabs.ramp.EscalatorGeometry.height(shot.endsWith("up")?0:2,4,8,shot.contains("walkway")?0:3,shot.contains("curve_in")?1:0);
            net.minecraft.entity.item.EntityArmorStand rider=new net.minecraft.entity.item.EntityArmorStand(world,GALLERY_X+.5,riderY,-20+riderAlong);
            rider.setNoGravity(true);
            rider.setItemStackToSlot(net.minecraft.inventory.EntityEquipmentSlot.HEAD,new ItemStack(net.minecraft.init.Items.GOLDEN_HELMET));
            world.spawnEntity(rider);
        } else if (shot.startsWith("gallery_ramp_mode_") && !world.isRemote) {
            EntityPlayerMP player=null;
            for (EntityPlayer candidate:world.playerEntities)
                if (candidate instanceof EntityPlayerMP) { player=(EntityPlayerMP)candidate; break; }
            if (player==null) throw new IllegalStateException("gallery ramp player unavailable");
            String[] parts=shot.split("_");
            String mode=parts[3];
            ControllerRuntimeChecks.buildGalleryModeFixture(world,player,
                    new BlockPos(GALLERY_X,GALLERY_Y,-21),
                    mode.equals("lift") || mode.equals("extend"),
                    mode.equals("filled") || mode.equals("extend"),
                    parts[4].equals("on"));
        } else if (shot.equals("gallery_programmable_displays")) {
            place(world, new BlockPos(GALLERY_X - 6, GALLERY_Y, -18),
                    ModBlocks.ANIMATED_SCREEN_SELECTOR,
                    BlockAnimatedScreenSelector.FACING, EnumFacing.NORTH);
            place(world, new BlockPos(GALLERY_X - 2, GALLERY_Y, -18),
                    ModBlocks.PROGRAMMABLE_CONSOLE,
                    BlockAnimatedScreenSelector.FACING, EnumFacing.NORTH);
            placeDiagonal(world, new BlockPos(GALLERY_X + 2, GALLERY_Y, -18), false);
            placeDiagonal(world, new BlockPos(GALLERY_X + 6, GALLERY_Y, -18), true);
        } else if (shot.equals("gallery_programmable_inputs")) {
            placeGalleryInputs(world, false);
        } else if (shot.equals("gallery_programmable_full_inputs")) {
            placeGalleryInputs(world, true);
        } else if (shot.equals("gallery_display_table")) {
            com.vandorlabs.blocks.BlockIndustrialTable table =
                    (com.vandorlabs.blocks.BlockIndustrialTable) block("industrial_table");
            IBlockState state = table.getDefaultState().withProperty(
                    com.vandorlabs.blocks.BlockIndustrialTable.FACING, EnumFacing.NORTH);
            for (int x = -2; x <= 0; x++)
                world.setBlockState(new BlockPos(GALLERY_X + x, GALLERY_Y, -18), state, 3);
            world.setBlockState(new BlockPos(GALLERY_X + 3, GALLERY_Y + 2, -18),
                    state.withProperty(com.vandorlabs.blocks.BlockIndustrialTable.UPSIDE_DOWN, true), 3);
        } else if (shot.startsWith("gallery_propulsion_wall_")) {
            String[] families={"rocket_thruster","ion_drive","plasma_vent","impulse_engine"};
            for(int i=0;i<families.length;i++){
                BlockPos at=new BlockPos(GALLERY_X-5+i*3,GALLERY_Y+3,-18);
                Block block=block(families[i]);
                world.setBlockState(at,block.getDefaultState().withProperty(
                        com.vandorlabs.blocks.BlockPropulsionLight.FACING,EnumFacing.NORTH),3);
                ((com.vandorlabs.tiles.TileEntityRedstoneLight)world.getTileEntity(at)).setSideTexture(3);
            }
            String[] hover={"antigravity_plate","repulsor_array","vertical_hover_thruster"};
            for(int i=0;i<hover.length;i++){
                BlockPos at=new BlockPos(GALLERY_X-3+i*3,GALLERY_Y+1,-18);
                Block block=block(hover[i]);
                world.setBlockState(at,block.getDefaultState().withProperty(
                        com.vandorlabs.blocks.BlockPropulsionLight.FACING,EnumFacing.NORTH),3);
                ((com.vandorlabs.tiles.TileEntityRedstoneLight)world.getTileEntity(at)).setSideTexture(3);
            }
        } else if (shot.equals("gallery_propulsion")) {
            String[] hexes = {"rocket_thruster_hexagonal", "ion_drive_hexagonal",
                    "plasma_vent_hexagonal", "impulse_engine_hexagonal"};
            String[] triangles = {"rocket_thruster_wedge", "ion_drive_wedge",
                    "plasma_vent_wedge", "impulse_engine_wedge"};
            String[] corners = {"rocket_thruster_wedge",
                    "rocket_thruster_wedge_bottom_right",
                    "rocket_thruster_wedge_top_left",
                    "rocket_thruster_wedge_top_right"};
            placePropulsionRow(world, hexes, GALLERY_Y + 5, true);
            placePropulsionRow(world, triangles, GALLERY_Y + 3, false);
            placePropulsionRow(world, corners, GALLERY_Y + 1, false);
            String[] hover = {"antigravity_plate", "repulsor_array",
                    "vertical_hover_thruster"};
            for (int i = 0; i < hover.length; i++) {
                Block block = block(hover[i]);
                world.setBlockState(new BlockPos(GALLERY_X - 3 + i * 3,
                                GALLERY_Y, -18),
                        block.getDefaultState().withProperty(
                                com.vandorlabs.blocks.BlockPropulsionLight.FACING,
                                EnumFacing.NORTH), 2);
            }
        } else if (shot.equals("gallery_connected_thruster")) {
            Block thruster = block("ion_drive");
            for (int x = -1; x <= 1; x++) {
                for (int y = 0; y < 3; y++) {
                    BlockPos pos = new BlockPos(GALLERY_X + x, GALLERY_Y + y, -18);
                    world.setBlockState(pos, thruster.getDefaultState().withProperty(
                            com.vandorlabs.blocks.BlockPropulsionLight.FACING,
                            EnumFacing.NORTH), 2);
                    TileEntity tile = world.getTileEntity(pos);
                    if (tile instanceof com.vandorlabs.tiles.TileEntityRedstoneLight)
                        ((com.vandorlabs.tiles.TileEntityRedstoneLight) tile)
                                .setParticleStreamSelected(true);
                }
            }
        } else if (shot.equals("gallery_connected_hover")) {
            String[] hover = {"antigravity_plate", "repulsor_array",
                    "vertical_hover_thruster"};
            for (int i = 0; i < hover.length; i++) {
                Block block = block(hover[i]);
                for (int x = 0; x < 2; x++)
                    for (int z = 0; z < 2; z++)
                        world.setBlockState(new BlockPos(GALLERY_X - 5 + i * 4 + x,
                                        GALLERY_Y + 1, -18 + z),
                                block.getDefaultState().withProperty(
                                        com.vandorlabs.blocks.BlockPropulsionLight.FACING,
                                        EnumFacing.UP), 2);
            }
        } else if (shot.equals("gallery_lighting_controls")) {
            for (int i = 0; i < com.vandorlabs.tiles.ProgrammableLightTextures.IDS.length; i++) {
                int x = GALLERY_X - 9 + i * 2;
                BlockPos on = new BlockPos(x, GALLERY_Y + 3, -18);
                BlockPos off = new BlockPos(x, GALLERY_Y + 1, -18);
                world.setBlockState(on, ModBlocks.PROGRAMMABLE_LIGHT.getDefaultState(), 2);
                world.setBlockState(off, ModBlocks.PROGRAMMABLE_LIGHT.getDefaultState(), 2);
                ((com.vandorlabs.tiles.TileEntityProgrammableLight) world.getTileEntity(on))
                        .configure(i, 15);
                com.vandorlabs.tiles.TileEntityProgrammableLight dark =
                        (com.vandorlabs.tiles.TileEntityProgrammableLight) world.getTileEntity(off);
                dark.configure(i, 15);
                dark.setOn(false);
            }
            String[] controls = {"push_button", "rocker_switch",
                    "industrial_power_lever", "compact_power_lever"};
            for (int i = 0; i < controls.length; i++) {
                Block control = block(controls[i]);
                int x = GALLERY_X + 2 + i * 2;
                IBlockState off = control.getDefaultState();
                IBlockState on = off;
                if (control instanceof com.vandorlabs.blocks.BlockVandorSwitch) {
                    off = off.withProperty(com.vandorlabs.blocks.BlockVandorSwitch.FACING,
                                    EnumFacing.NORTH)
                            .withProperty(com.vandorlabs.blocks.BlockVandorSwitch.ON, false);
                    on = off.withProperty(com.vandorlabs.blocks.BlockVandorSwitch.ON, true);
                } else if (control instanceof com.vandorlabs.blocks.BlockIndustrialLever) {
                    off = off.withProperty(net.minecraft.block.BlockHorizontal.FACING,
                                    EnumFacing.NORTH)
                            .withProperty(com.vandorlabs.blocks.BlockIndustrialLever.POWERED,
                                    false);
                    on = off.withProperty(
                            com.vandorlabs.blocks.BlockIndustrialLever.POWERED, true);
                }
                world.setBlockState(new BlockPos(x, GALLERY_Y + 3, -18), on, 2);
                world.setBlockState(new BlockPos(x, GALLERY_Y + 1, -18), off, 2);
            }
        } else if (shot.equals("gallery_joined_lights")) {
            for (int style = 0; style < 2; style++) {
                for (int dx = 0; dx < 3; dx++)
                    for (int dy = 0; dy < 2; dy++) {
                        BlockPos at = new BlockPos(GALLERY_X - 6 + style * 8 + dx,
                                GALLERY_Y + 1 + dy, -18);
                        world.setBlockState(at, ModBlocks.PROGRAMMABLE_LIGHT.getDefaultState(), 2);
                        ((com.vandorlabs.tiles.TileEntityProgrammableLight)
                                world.getTileEntity(at)).configure(style == 0 ? 0 : 2,
                                style == 0 ? 15 : 9, true, 0);
                    }
            }
        } else if (shot.startsWith("gallery_v12_")) {
            Version12Gallery.build(world,shot.substring("gallery_v12_".length()),GALLERY_X,GALLERY_Y);
        } else if (shot.equals("gallery_programmable_slabs")) {
            for (int i = 0; i < 6; i++) {
                boolean top = i >= 3;
                BlockPos at = new BlockPos(GALLERY_X - 6 + (i % 3) * 4,
                        GALLERY_Y + (top ? 3 : 1), -18);
                world.setBlockState(at, ModBlocks.PROGRAMMABLE_SLAB.getDefaultState()
                        .withProperty(com.vandorlabs.blocks.BlockProgrammableSlab.HALF,
                                top ? net.minecraft.block.BlockSlab.EnumBlockHalf.TOP
                                        : net.minecraft.block.BlockSlab.EnumBlockHalf.BOTTOM), 2);
                ((TileEntityAnimatedScreenSelector) world.getTileEntity(at))
                        .setHousingTexture(i == 2 || i == 5
                                ? java.util.Arrays.asList(
                                        com.vandorlabs.tiles.ScreenHousingTextures.IDS)
                                        .indexOf("glass_frame_inner")
                                : i % 3);
            }
        } else if (shot.equals("gallery_structure")) {
            String[] ids = {"dark_wall_panel", "light_wall_panel",
                    "bolted_wall_plate", "ribbed_wall", "wall_vent",
                    "framed_wall_pipes",
                    "wall_pipes", "stitched_padding", "seamed_padding",
                    "ribbed_padding",
                    "matter", "light_alloy_hull",
                    "dark_gunmetal_hull", "midnight_matte_hull", "midnight_satin_hull",
                    "bluegray", "burgundy",
                    "metal_floor", "clear_cockpit_glass", "pale_cyan_cockpit_glass",
                    "smoked_cockpit_glass"};
            for (int i = 0; i < ids.length; i++) {
                int finish = java.util.Arrays.asList(
                        com.vandorlabs.tiles.ScreenHousingTextures.IDS).indexOf(ids[i]);
                int glass=com.vandorlabs.persistence.RetiredCockpitGlass.variant("vandorlabs:"+ids[i]);
                Block block = finish >= 0 ? ModBlocks.PROGRAMMABLE_BLOCK : glass>=0?com.vandorlabs.persistence.RetiredCockpitGlass.state(glass).getBlock():block(ids[i]);
                IBlockState state = glass>=0?com.vandorlabs.persistence.RetiredCockpitGlass.state(glass):block.getDefaultState();
                if (state.getProperties().containsKey(BlockVandorDirectional.FACING))
                    state = state.withProperty(BlockVandorDirectional.FACING,
                            EnumFacing.NORTH);
                BlockPos location = new BlockPos(GALLERY_X - 7 + (i % 8) * 2,
                        GALLERY_Y + 6 - (i / 8) * 2, -18);
                world.setBlockState(location, state, 2);
                if (finish >= 0) ((TileEntityAnimatedScreenSelector)
                        world.getTileEntity(location)).setHousingTexture(finish);
            }
        } else if (shot.equals("gallery_space_glass")) {
            for (int x=0; x<3; x++) for (int y=0; y<3; y++) {
                world.setBlockState(new BlockPos(GALLERY_X-1+x,GALLERY_Y+y,-18),
                        block("programmable_glass").getDefaultState().withProperty(
                                com.vandorlabs.blocks.BlockProgrammableGlass.SIZE,x),3);
                ((com.vandorlabs.tiles.TileEntityProgrammableGlass)world.getTileEntity(
                        new BlockPos(GALLERY_X-1+x,GALLERY_Y+y,-18))).setShade(y);
            }
        } else if (shot.equals("gallery_round_portholes")) {
            int[] starts = {-6, -3, 1};
            for (int size = 1; size <= 3; size++)
                for (int dx = 0; dx < size; dx++) for (int dy = 0; dy < size; dy++) {
                    BlockPos at = new BlockPos(GALLERY_X + starts[size - 1] + dx,
                            GALLERY_Y + 1 + dy, -18);
                    world.setBlockState(at, ModBlocks.PROGRAMMABLE_PORTHOLE_WALL.getDefaultState()
                            .withProperty(com.vandorlabs.blocks.BlockProgrammableWall.FACING,
                                    EnumFacing.NORTH), 2);
                    TileEntityAnimatedScreenSelector tile =
                            (TileEntityAnimatedScreenSelector)world.getTileEntity(at);
                    tile.setPortholeShape(PortholeHex.ROUND);
                    tile.setJoinPortholes(true);
                    tile.setGlassShade(2);
                    tile.setHousingTexture(java.util.Arrays.asList(
                            com.vandorlabs.tiles.ScreenHousingTextures.IDS).indexOf("light_alloy_hull"));
                }
        } else if (shot.startsWith("gallery_space_config_hinges_")) {
            for (int i=0;i<2;i++) {
                BlockPos p=new BlockPos(GALLERY_X-1+i,GALLERY_Y,-18);
                placeDoor(world,p,"programmable_door",true);
                setDoorHinge(world,p,i==1?BlockDoor.EnumHingePosition.RIGHT:BlockDoor.EnumHingePosition.LEFT);
                ((com.vandorlabs.tiles.TileEntitySpaceDoor)world.getTileEntity(p))
                        .configure(2,1,true,0,false,false,shot.endsWith("_on"));
            }
        } else if (shot.startsWith("gallery_space_panel_")) {
            BlockPos p=new BlockPos(GALLERY_X,GALLERY_Y,-18);
            placeDoor(world,p,"programmable_door",false);
            for (BlockPos part:new BlockPos[]{p,p.up()}) {
                IBlockState state=world.getBlockState(part);
                world.setBlockState(part,state.withProperty(BlockVandorDoor.FACING,EnumFacing.SOUTH),2);
            }
            setDoorHinge(world,p,BlockDoor.EnumHingePosition.RIGHT);
            boolean sliding=shot.contains("sliding");
            ((com.vandorlabs.tiles.TileEntitySpaceDoor)world.getTileEntity(p))
                    .configure(2,1,true,0,false,sliding,true);
            ((com.vandorlabs.tiles.TileEntitySpaceDoor)world.getTileEntity(p))
                    .setPlacementDepth(shot.endsWith("_far")?2:shot.endsWith("_middle")?0:1);
        } else if (shot.startsWith("gallery_space_jamb_")) {
            placeDoor(world,new BlockPos(GALLERY_X,GALLERY_Y,-18),"space_standard_rotating_door_framed",true);
            IBlockState backing=Blocks.CONCRETE.getDefaultState().withProperty(
                    net.minecraft.block.BlockColored.COLOR,net.minecraft.item.EnumDyeColor.MAGENTA);
            for (int side : new int[]{-1,1}) for (int y=0;y<2;y++) for (int z=-19;z<=-17;z++)
                world.setBlockState(new BlockPos(GALLERY_X+side,GALLERY_Y+y,z),backing,2);
        } else if (shot.startsWith("gallery_space_hinges_")) {
            for (int i=0;i<3;i++) {
                BlockPos p=new BlockPos(GALLERY_X-1+(i==2?3:i),GALLERY_Y,-18);
                placeDoor(world,p,i==2?"space_standard_rotating_door_bare":"space_standard_rotating_door_framed",
                        shot.endsWith("_open"));
                setDoorHinge(world,p,i==1?BlockDoor.EnumHingePosition.RIGHT:BlockDoor.EnumHingePosition.LEFT);
            }
        } else if (shot.startsWith("gallery_space_")) {
            String[] bits=shot.split("_");
            int index=0;
            for (String family : new String[]{"observation","airlock","standard","security","reactor"}) {
                String id="space_"+(family.equals("reactor")?"reactor_service":family)
                        +"_"+bits[2]+"_door_"+bits[3];
                int x=GALLERY_X-11+index++*5;
                for (int column : new int[]{0,1,3}) {
                    BlockPos p=new BlockPos(x+column,GALLERY_Y,-18);
                    placeDoor(world,p,id,shot.endsWith("_open"));
                    setDoorHinge(world,p,column==1 ? BlockDoor.EnumHingePosition.RIGHT
                            : BlockDoor.EnumHingePosition.LEFT);
                }
            }
        } else if (shot.equals("gallery_chairs")) {
            for (int i = 0; i < 5; i++)
                placeChair(world, new BlockPos(GALLERY_X - 6 + i * 3,
                        GALLERY_Y, -18), i);
        } else if (shot.startsWith("gallery_ramp_") && !world.isRemote) {
            EntityPlayerMP player = null;
            for (EntityPlayer candidate : world.playerEntities) {
                if (candidate instanceof EntityPlayerMP) {
                    player = (EntityPlayerMP) candidate;
                    break;
                }
            }
            if (player == null) throw new IllegalStateException("gallery ramp player unavailable");
            boolean upper = shot.contains("_down_");
            boolean smooth = shot.endsWith("_smooth");
            ControllerRuntimeChecks.buildGalleryFixture(world, player,
                    new BlockPos(GALLERY_X, upper ? GALLERY_Y + 3 : GALLERY_Y, -21),
                    upper, smooth);
        }
    }

    private static void placeGalleryInputs(World world, boolean fullOnly) {
        IBlockState wall = ModBlocks.PROGRAMMABLE_INPUT.getDefaultState()
                .withProperty(com.vandorlabs.blocks.BlockProgrammableInput.FACING,
                        EnumFacing.NORTH)
                .withProperty(com.vandorlabs.blocks.BlockProgrammableInput.KEYBOARD, false)
                .withProperty(com.vandorlabs.blocks.BlockProgrammableInput.UPPER, true);
        if (!fullOnly) {
            BlockPos wallPos = new BlockPos(GALLERY_X - 4, GALLERY_Y, -18);
            world.setBlockState(wallPos, wall, 2);
            configureInputs(world, wallPos, 2, 2);
            setInputWallPosition(world, wallPos, 1);
            setInputSmall(world, wallPos, true);

            BlockPos keyboardPos = new BlockPos(GALLERY_X, GALLERY_Y, -18);
            world.setBlockState(keyboardPos, wall
                    .withProperty(com.vandorlabs.blocks.BlockProgrammableInput.KEYBOARD, true)
                    .withProperty(com.vandorlabs.blocks.BlockProgrammableInput.UPPER, false), 2);
            configureInputs(world, keyboardPos, 3, 3);
            setInputSmall(world, keyboardPos, true);

            BlockPos halfPos = new BlockPos(GALLERY_X + 4, GALLERY_Y, -18);
            place(world, halfPos, ModBlocks.PROGRAMMABLE_HALF_CONSOLE,
                    BlockAnimatedScreenSelector.FACING, EnumFacing.NORTH);
            configureInputs(world, halfPos, 4, 14);
            return;
        }

        IBlockState full = ModBlocks.PROGRAMMABLE_FULL_INPUT.getDefaultState()
                .withProperty(com.vandorlabs.blocks.BlockProgrammableInput.FACING,
                        EnumFacing.NORTH)
                .withProperty(com.vandorlabs.blocks.BlockProgrammableInput.UPPER, false);
        BlockPos fullWall = new BlockPos(GALLERY_X - 2, GALLERY_Y, -18);
        world.setBlockState(fullWall, full.withProperty(
                com.vandorlabs.blocks.BlockProgrammableInput.KEYBOARD, false), 2);
        configureScreen(world, fullWall, "engineering_screen");
        BlockPos fullFloor = new BlockPos(GALLERY_X + 2, GALLERY_Y, -18);
        world.setBlockState(fullFloor, full.withProperty(
                com.vandorlabs.blocks.BlockProgrammableInput.KEYBOARD, true), 2);
        configureScreen(world, fullFloor, "engineering_screen");
    }

    private static void buildCloseDoorGallery(World world, String shot) {
        BlockPos centre=new BlockPos(GALLERY_X,GALLERY_Y,-18);
        if (shot.startsWith("gallery_door_design_") || shot.startsWith("gallery_catalog_door_")) {
            int design=Integer.parseInt(shot.substring((shot.startsWith("gallery_catalog_door_")?"gallery_catalog_door_":"gallery_door_design_").length()).replace("_large",""));
            if(shot.endsWith("_large") || design>=com.vandorlabs.tiles.TileEntitySpaceDoor.FIRST_DOUBLE_DESIGN && design!=29) {
                Block doorBlock=block("large_programmable_door");
                for(int i=0;i<2;i++) {
                    BlockPos anchor=centre.add(i==0?-1:3,0,0);
                    IBlockState state=doorBlock.getDefaultState().withProperty(BlockVandorDoor.FACING,EnumFacing.NORTH);
                    for(int column=0;column<3;column++)for(int row=0;row<3;row++) {
                        BlockPos cell=anchor.west(column).up(row);
                        world.setBlockState(cell.down(row+1),net.minecraft.init.Blocks.STONE.getDefaultState(),2);
                        world.setBlockState(cell,state,2);
                        ((com.vandorlabs.tiles.TileEntityLargeProgrammableDoor)world.getTileEntity(cell)).assign(anchor);
                    }
                    com.vandorlabs.tiles.TileEntitySpaceDoor tile=(com.vandorlabs.tiles.TileEntitySpaceDoor)world.getTileEntity(anchor);
                    tile.configure(design,1,i==1,0,true,true,true,
                            com.vandorlabs.persistence.SpaceDoorData.TRIGGER_DISABLED,true);
                    tile.setPlacementDepth(0);
                }
                return;
            }
            for (int i=0;i<2;i++) {
                BlockPos at=centre.add(i==0?-1:1,0,0);
                placeDoor(world,at,"programmable_door",false);
                com.vandorlabs.tiles.TileEntitySpaceDoor door=
                        (com.vandorlabs.tiles.TileEntitySpaceDoor)world.getTileEntity(at);
                door.configure(design,1,i==1,0,true,true,true,
                        com.vandorlabs.persistence.SpaceDoorData.TRIGGER_DISABLED,true);
                door.setPlacementDepth(0);
            }
            return;
        }
        boolean motion=shot.startsWith("gallery_door_motion_");
        boolean position=shot.startsWith("gallery_door_position_");
        boolean panel=shot.startsWith("gallery_door_panel_");
        if (!motion && !position && !panel) return;
        if (position) {
            for (int y=0;y<3;y++) for (int x=-1;x<=1;x++)
                if (x!=0 || y==2)
                    world.setBlockState(centre.add(x,y,0),
                            Blocks.STONEBRICK.getDefaultState(),3);
        }
        boolean open=motion && shot.endsWith("_open");
        placeDoor(world,centre,"programmable_door",open);
        String movement=motion?shot.split("_")[3]:"sideways";
        boolean sliding=!movement.equals("rotating");
        int direction=movement.equals("up")?1:movement.equals("down")?2:0;
        com.vandorlabs.tiles.TileEntitySpaceDoor door=
                (com.vandorlabs.tiles.TileEntitySpaceDoor)world.getTileEntity(centre);
        door.configure(0,1,true,direction,true,sliding,true,
                com.vandorlabs.persistence.SpaceDoorData.TRIGGER_DISABLED,
                !panel || shot.endsWith("_on"));
        int depth=position?(shot.endsWith("_middle")?0:shot.endsWith("_far")?2:1)
                :0;
        door.setPlacementDepth(depth);
    }

    private static Block block(String id) {
        Block result = Block.REGISTRY.getObject(new ResourceLocation("vandorlabs", id));
        if (result == null || result == Blocks.AIR)
            throw new IllegalStateException("gallery block unavailable: " + id);
        return result;
    }

    private static void placePropulsionRow(World world, String[] ids, int y,
            boolean particles) {
        for (int i = 0; i < ids.length; i++) {
            BlockPos pos = new BlockPos(GALLERY_X - 6 + i * 4, y, -18);
            Block block = block(ids[i]);
            world.setBlockState(pos, block.getDefaultState().withProperty(
                    com.vandorlabs.blocks.BlockPropulsionLight.FACING,
                    EnumFacing.NORTH), 2);
            TileEntity tile = world.getTileEntity(pos);
            if (particles && tile instanceof com.vandorlabs.tiles.TileEntityRedstoneLight)
                ((com.vandorlabs.tiles.TileEntityRedstoneLight) tile)
                        .setParticleStreamSelected(true);
        }
    }

    private static void place(World world, BlockPos pos, Block block,
            IProperty<EnumFacing> facingProp, EnumFacing facing) {
        if (block == null) {
            System.out.println("[vandorlabs][reprolab] null block at " + pos);
            return;
        }
        IBlockState state = block.getDefaultState();
        if (facingProp != null && state.getProperties().containsKey(facingProp)) {
            state = state.withProperty(facingProp, facing);
        }
        world.setBlockState(pos, state, 2);
        if (block instanceof BlockAnimatedScreenSelector) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof TileEntityAnimatedScreenSelector) {
                TileEntityAnimatedScreenSelector sel = (TileEntityAnimatedScreenSelector) te;
                sel.setSelectedScreen("engineering_screen");
                // Deterministic art makes pixel assertions independent of
                // the animation frame reached on a slow CI host.
                sel.setDisplayMode(TileEntityAnimatedScreenSelector.MODE_STATIC);
                sel.setFramed(true);
                world.notifyBlockUpdate(pos, state, state, 3);
                System.out.println("[vandorlabs][reprolab] selector tile configured at " + pos);
            }
        }
    }

    private static void placeDiagonal(World world, BlockPos pos, boolean inverted) {
        IBlockState state = ModBlocks.PROGRAMMABLE_DIAGONAL_SCREEN.getDefaultState()
                .withProperty(com.vandorlabs.blocks.BlockProgrammableDiagonalScreen.FACING,
                        EnumFacing.NORTH)
                .withProperty(com.vandorlabs.blocks.BlockProgrammableDiagonalScreen.INVERTED,
                        inverted);
        world.setBlockState(pos, state, 2);
        TileEntity raw = world.getTileEntity(pos);
        if (raw instanceof TileEntityAnimatedScreenSelector) {
            TileEntityAnimatedScreenSelector selector =
                    (TileEntityAnimatedScreenSelector) raw;
            selector.setSelectedScreen("engineering_screen");
            selector.setDisplayMode(TileEntityAnimatedScreenSelector.MODE_STATIC);
            selector.setFramed(true);
            world.notifyBlockUpdate(pos, state, state, 3);
        }
    }

    private static void configureInputs(World world, BlockPos pos, int front, int rear) {
        TileEntity raw = world.getTileEntity(pos);
        if (raw instanceof TileEntityAnimatedScreenSelector) {
            TileEntityAnimatedScreenSelector te = (TileEntityAnimatedScreenSelector) raw;
            te.setInputPanel(TileEntityAnimatedScreenSelector.INPUT_PANELS[front]);
            te.setSecondaryInputPanel(TileEntityAnimatedScreenSelector.INPUT_PANELS[rear]);
            IBlockState state = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, state, state, 3);
        }
    }

    private static void setInputWallPosition(World world, BlockPos pos, int wallPosition) {
        TileEntity raw = world.getTileEntity(pos);
        if (raw instanceof TileEntityAnimatedScreenSelector) {
            TileEntityAnimatedScreenSelector te = (TileEntityAnimatedScreenSelector) raw;
            te.setWallPosition(wallPosition);
            IBlockState state = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, state, state, 3);
        }
    }

    private static void setInputSmall(World world, BlockPos pos, boolean small) {
        TileEntity raw = world.getTileEntity(pos);
        if (raw instanceof TileEntityAnimatedScreenSelector) {
            TileEntityAnimatedScreenSelector te = (TileEntityAnimatedScreenSelector) raw;
            te.setSmallInput(small);
            IBlockState state = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, state, state, 3);
        }
    }

    private static void rebuildGuiFixture(Minecraft mc, BlockPos pos, Block block) {
        World server = mc.getIntegratedServer().getWorld(0);
        server.setBlockState(pos, block.getDefaultState(), 2);
        mc.world.setBlockState(pos, block.getDefaultState(), 2);
    }

    private void beginDocumentationScene(Minecraft mc) {
        com.google.gson.JsonObject spec=documentationScenes.get(documentationIndex);
        String name=spec.get("shot").getAsString(),kind=spec.get("kind").getAsString();
        Shot source=null;
        if(spec.has("camera")) {
            com.google.gson.JsonArray camera=spec.getAsJsonArray("camera");
            source=new Shot(name,camera.get(0).getAsDouble(),camera.get(1).getAsDouble(),camera.get(2).getAsDouble(),camera.get(3).getAsFloat(),camera.get(4).getAsFloat());
        } else for(Shot candidate:SHOTS)if(candidate.name.equals(name)){source=candidate;break;}
        if(source==null)throw new IllegalStateException("Documentation scene missing: "+name);
        Shot camera=new Shot("documentation_camera",source.x,source.y,source.z,source.yaw,source.pitch);
        if(kind.equals("door") && !name.contains("rotating"))
            camera=new Shot("documentation_camera",GALLERY_X+2,GALLERY_Y+2.5D-1.62D,-23,22,0);
        else if(kind.equals("trapdoor") && name.contains("_patch_"))
            camera=new Shot("documentation_camera",GALLERY_X+7,GALLERY_Y+6D-1.62D,-22.5,60,20);
        else if(kind.equals("trapdoor") && name.contains("rotate_neighbors"))
            camera=new Shot("documentation_camera",GALLERY_X+.5,GALLERY_Y+5D-1.62D,-14.5,165,35);
        else if(kind.equals("trapdoor") && name.contains("_flat_") && !name.contains("followup"))
            camera=new Shot("documentation_camera",GALLERY_X-2,GALLERY_Y+5D-1.62D,-24,-15,16);
        else if(kind.equals("trapdoor") && !name.contains("followup"))
            camera=new Shot("documentation_camera",GALLERY_X-3,GALLERY_Y+6.5D-1.62D,-27,-18,16);
        else if(kind.equals("ramp"))
            camera=new Shot("documentation_camera",GALLERY_X+8,GALLERY_Y+6-1.62D,-27,40,18);
        else if(kind.equals("gear")){
            boolean large=name.contains("_large_");
            camera=new Shot("documentation_camera",large?165:163.2,large?8.8:8,large?-24.5:-22,35,18);
            com.google.gson.JsonArray actual=new com.google.gson.JsonArray();
            for(double value:new double[]{camera.x,camera.y,camera.z,camera.yaw,camera.pitch})actual.add(value);
            spec.add("camera",actual);
        }
        beginShot(mc,camera,documentationIndex==0);
        documentationCapture=new DocumentationAnimationCapture(outDir,spec);
        DocumentationAnimationCapture current=documentationCapture;
        mc.getIntegratedServer().addScheduledTask(()-> {
            World world=mc.getIntegratedServer().getWorld(0);
            buildGalleryStage(world,name);
            if(kind.equals("gear"))GearDocumentationScenes.build(world,name);
            current.prepare(world);
            if(kind.equals("ramp") && !name.contains("_mode_"))
                BlockPos.getAllInBox(new BlockPos(GALLERY_X-10,0,-32),new BlockPos(GALLERY_X+10,0,0))
                        .forEach(p->world.setBlockState(p,Blocks.STONEBRICK.getDefaultState(),2));
        });
        mc.world.setWorldTime(kind.equals("signal")?18000:6000);
        state=299;holdTicks=documentationIndex==0?100:60;
        System.out.println("[vandorlabs][reprolab] documentation-animation begin "+spec.get("id").getAsString());
    }

    private static boolean galleryChunksReady(World world) {
        // WorldClient treats missing chunks as loaded when allowEmpty is true.
        return world.isAreaLoaded(new BlockPos(GALLERY_X-20,0,-32),
                new BlockPos(GALLERY_X+20,32,0),false);
    }

    private static void beginShot(Minecraft mc, Shot s, boolean first) {
        if(mc.currentScreen==null)mc.player.openContainer=mc.player.inventoryContainer;
        if(s.name.equals("utility22_card_mounts"))onServer(mc,()->TokenSlotToggleRuntimeCheck.start(mc.getIntegratedServer().getWorld(0),mc.getIntegratedServer().getPlayerList().getPlayerByUsername(mc.player.getName())));
        if(s.name.startsWith("joined_texture_"))onServer(mc,()->TextureLayoutVisualFixtures.build(mc.getIntegratedServer().getWorld(0)));
        if(s.name.startsWith("joined_texture_")||s.name.startsWith("fixed_gear_")||s.name.startsWith("gallery_gear_")){mc.world.setWorldTime(6000);mc.getIntegratedServer().addScheduledTask(()->mc.getIntegratedServer().getWorld(0).setWorldTime(6000));}
        if(s.name.startsWith("utility22_")||s.name.startsWith("turntable_"))mc.gameSettings.hideGUI=!s.name.startsWith("utility22_data_");
        if(s.name.startsWith("utility22_data_")){
            int design=Integer.parseInt(s.name.substring(s.name.lastIndexOf('_')+1));
            ItemStack card=new ItemStack(s.name.startsWith("utility22_data_chip_")?com.vandorlabs.items.ModItems.DATA_CHIP:com.vandorlabs.items.ModItems.ACCESS_CARD,1,design);
            EnumHand hand=s.name.contains("_left_")?EnumHand.OFF_HAND:EnumHand.MAIN_HAND;
            mc.player.setHeldItem(EnumHand.MAIN_HAND,ItemStack.EMPTY);mc.player.setHeldItem(EnumHand.OFF_HAND,ItemStack.EMPTY);mc.player.setHeldItem(hand,card.copy());
            onServer(mc,()->{EntityPlayerMP player=mc.getIntegratedServer().getPlayerList().getPlayerByUsername(mc.player.getName());player.setHeldItem(EnumHand.MAIN_HAND,ItemStack.EMPTY);player.setHeldItem(EnumHand.OFF_HAND,ItemStack.EMPTY);player.setHeldItem(hand,card.copy());});
        }
        if(s.name.equals("utility22_blocks_tanks_block")||s.name.equals("utility22_blocks_tanks_hexagon"))onServer(mc,()->{
            net.minecraft.world.World world=mc.getIntegratedServer().getWorld(0);
            for(BlockPos pos:BlockPos.getAllInBox(new BlockPos(145,21,119),new BlockPos(161,24,124))){net.minecraft.tileentity.TileEntity raw=world.getTileEntity(pos);if(raw instanceof com.vandorlabs.tiles.TileEntityHexTank)((com.vandorlabs.tiles.TileEntityHexTank)raw).setBlockShape(s.name.endsWith("_block"));}
        });
        if(s.name.startsWith("modular_gear_"))onServer(mc,()->ModularGearRuntimeChecks.pose(mc.getIntegratedServer().getWorld(0),s.name.endsWith("stowed")));
        if(s.name.equals("gallery_distant_geometry"))mc.gameSettings.renderDistanceChunks=12;
        if(s.name.startsWith("utility22_gear_"))onServer(mc,()->GearVisualFixtures.pose(mc.getIntegratedServer().getWorld(0),s.name.endsWith("extended")));
        if(s.name.startsWith("gallery_acceptance_")) {
            mc.setIngameNotInFocus();
            mc.world.setWorldTime(6000);
            mc.world.getGameRules().setOrCreateGameRule("doDaylightCycle","false");
        }
        if(s.name.startsWith("gallery_acceptance_") || s.name.startsWith("gallery_join_") || s.name.startsWith("gallery_glass_finishes_"))mc.gameSettings.clouds=0;
        cameraChangedAtFrame=renderedFrames;
        EntityPlayer p = mc.player;
        EntityPlayerMP serverPlayer = mc.getIntegratedServer().getPlayerList()
                .getPlayerByUsername(p.getName());
        if (serverPlayer != null) {
            onServer(mc,()->{
            serverPlayer.capabilities.allowFlying = true;
            serverPlayer.capabilities.isFlying = true;
            serverPlayer.sendPlayerAbilities();
            serverPlayer.connection.setPlayerLocation(
                    s.x, s.y, s.z, s.yaw, s.pitch);
            });
        }
        p.setLocationAndAngles(s.x, s.y, s.z, s.yaw, s.pitch);
        p.capabilities.allowFlying = true;
        p.capabilities.isFlying = true;
        p.setPositionAndUpdate(s.x, s.y, s.z);
        p.motionX = 0.0D;
        p.motionY = 0.0D;
        p.motionZ = 0.0D;
        p.onGround = true;
        p.setAir(300);
        mc.setRenderViewEntity(p);
        if (s.name.startsWith("gallery_")) {
            pendingGalleryBuild=mc.getIntegratedServer().addScheduledTask(() ->
                    buildGalleryStage(mc.getIntegratedServer().getWorld(0), s.name));
            // Group membership is assembled on the server and arrives in tile updates.
            // Rebuilding locally would replace those tiles with ungrouped client placements.
            pendingGallery=s;pendingGalleryTicks=0;
        }
        if (s.name.equals("wide_ship_pair")) {
            // Runtime checks mutate nearby blocks. In a reused integrated
            // world their client updates can arrive after platform setup, so
            // restore this fixture on both sides immediately before capture.
            onServer(mc,()->rebuildWidePair(mc.getIntegratedServer().getWorld(0)));
            rebuildWidePair(mc.world);
        }
        if (s.animationFrame >= 0) {
            // Arrange for the requested play-order slot after the fixed
            // camera settle. Engineering has six authored frames.
            int phase = Math.floorMod(s.animationFrame, 6);
            long startTime = 120000L + phase * 20L - CAPTURE_SETTLE_TICKS;
            mc.world.setWorldTime(startTime);
            configureAnimation(mc.world.getTileEntity(SELECTOR));
            onServer(mc,()->{World serverWorld=mc.getIntegratedServer().getWorld(0);serverWorld.setWorldTime(startTime);configureAnimation(serverWorld.getTileEntity(SELECTOR));});
        }
        if (s.inputPanel != null) {
            configureInput(mc.world.getTileEntity(CONSOLE), s.inputPanel);
            onServer(mc,()->configureInput(mc.getIntegratedServer().getWorld(0).getTileEntity(CONSOLE),s.inputPanel));
        }
        if (s.name.startsWith("input_surface_")) {
            int mode = s.name.equals("input_surface_off")
                    ? TileEntityAnimatedScreenSelector.MODE_OFF
                    : (s.name.equals("input_surface_static")
                            ? TileEntityAnimatedScreenSelector.MODE_STATIC
                            : TileEntityAnimatedScreenSelector.MODE_ANIMATED);
            World serverWorld = mc.getIntegratedServer().getWorld(0);
            configureInputMode(mc.world.getTileEntity(INPUT_KEYBOARD), mode);
            onServer(mc,()->configureInputMode(serverWorld.getTileEntity(INPUT_KEYBOARD), mode));
        }
        if (s.name.startsWith("controller_")) {
            onServer(mc,()->{
            World sw=mc.getIntegratedServer().getWorld(0);
            int group=Integer.parseInt(s.name.split("_")[1]);
            BlockPos root=ControllerRuntimeChecks.FIXTURE.add(group*8,0,0);
            com.vandorlabs.tiles.TileEntityRampController controller=(com.vandorlabs.tiles.TileEntityRampController)sw.getTileEntity(root);
            if (s.name.endsWith("opening_mid") || s.name.endsWith("_open")) {
                sw.setBlockState(root.north(),Blocks.REDSTONE_BLOCK.getDefaultState(),3);
                controller.updatePower();
                ControllerRuntimeChecks.elapsed(controller,s.name.endsWith("opening_mid")?controller.durationTicks()/2:controller.durationTicks()+1);
            }
            });
        }
        System.out.println("[vandorlabs][reprolab] " + (first ? "first " : "") + "shot "
                + s.name + " cam=" + s.cam());
    }

    private static void rebuildWidePair(World world) {
        BlockPos.getAllInBox(new BlockPos(-10, Y, 5),
                new BlockPos(-6, Y + 2, 8)).forEach(world::setBlockToAir);
        place(world, WIDE_LEFT, ModBlocks.ANIMATED_SCREEN_SELECTOR,
                BlockAnimatedScreenSelector.FACING, EnumFacing.NORTH);
        place(world, WIDE_RIGHT, ModBlocks.ANIMATED_SCREEN_SELECTOR,
                BlockAnimatedScreenSelector.FACING, EnumFacing.NORTH);
        configureScreen(world, WIDE_LEFT, "ship_rounded_wide_1_left");
        configureScreen(world, WIDE_RIGHT, "ship_rounded_wide_1_right");
    }

    private static void configureAnimation(TileEntity raw) {
        if (raw instanceof TileEntityAnimatedScreenSelector) {
            TileEntityAnimatedScreenSelector selector =
                    (TileEntityAnimatedScreenSelector) raw;
            selector.setDisplayMode(TileEntityAnimatedScreenSelector.MODE_ANIMATED);
            selector.setAnimationSpeedIndex(0);
        }
    }

    private static void configureInputMode(TileEntity raw, int mode) {
        if (raw instanceof TileEntityAnimatedScreenSelector) {
            TileEntityAnimatedScreenSelector te = (TileEntityAnimatedScreenSelector) raw;
            te.setInputPanel("analysis_framed_gas_giant");
            te.setDisplayMode(mode);
            te.setAnimationSpeedIndex(0);
            if (te.getWorld() != null) {
                IBlockState state = te.getWorld().getBlockState(te.getPos());
                te.getWorld().notifyBlockUpdate(te.getPos(), state, state, 3);
            }
        }
    }

    private static void configureInput(TileEntity raw, String inputPanel) {
        if (raw instanceof TileEntityAnimatedScreenSelector) {
            ((TileEntityAnimatedScreenSelector) raw).setInputPanel(inputPanel);
        }
    }

    private static void configureScreen(World world, BlockPos pos, String screenId) {
        TileEntity raw = world.getTileEntity(pos);
        if (raw instanceof TileEntityAnimatedScreenSelector) {
            TileEntityAnimatedScreenSelector selector =
                    (TileEntityAnimatedScreenSelector) raw;
            selector.setSelectedScreen(screenId);
            selector.setDisplayMode(TileEntityAnimatedScreenSelector.MODE_STATIC);
            selector.setFramed(false);
            IBlockState state = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, state, state, 3);
        }
    }

    private static void placeDoor(World world, BlockPos pos, String id, boolean open) {
        Block block = Block.REGISTRY.getObject(
                new ResourceLocation("vandorlabs", id));
        String template=id;
        if (!(block instanceof BlockVandorDoor) && ModBlocks.REMOVED_DOOR_IDS.contains(id))block=Block.REGISTRY.getObject(new ResourceLocation("vandorlabs","programmable_door"));
        if (!(block instanceof BlockVandorDoor)) {
            throw new IllegalStateException("render lab door unavailable: " + id);
        }
        IBlockState lower = block.getDefaultState()
                .withProperty(BlockVandorDoor.FACING, EnumFacing.NORTH)
                .withProperty(BlockVandorDoor.HALF, BlockDoor.EnumDoorHalf.LOWER)
                .withProperty(BlockVandorDoor.HINGE, BlockDoor.EnumHingePosition.LEFT)
                .withProperty(BlockVandorDoor.OPEN, open);
        world.setBlockState(pos, lower, 2);
        world.setBlockState(pos.up(), lower.withProperty(BlockVandorDoor.HALF,
                BlockDoor.EnumDoorHalf.UPPER), 2);
        if(!template.equals("programmable_door") && world.getTileEntity(pos) instanceof TileEntitySpaceDoor) {
            TileEntitySpaceDoor tile=(TileEntitySpaceDoor)world.getTileEntity(pos);int design=2;
            for(int i=0;i<TileEntitySpaceDoor.DESIGNS.length;i++)if(template.contains(TileEntitySpaceDoor.DESIGNS[i])){design=i;break;}
            tile.configure(design,1,template.contains("framed"),0,true,template.contains("sliding"));
        }
    }

    private static void setDoorHinge(World world, BlockPos pos,
            BlockDoor.EnumHingePosition hinge) {
        for (BlockPos part : new BlockPos[] {pos, pos.up()}) {
            IBlockState state = world.getBlockState(part);
            if (state.getBlock() instanceof BlockVandorDoor) {
                world.setBlockState(part, state.withProperty(BlockVandorDoor.HINGE, hinge), 2);
            }
        }
    }

    private static void setDoorOpen(World world, BlockPos lower, boolean open) {
        for (BlockPos pos : new BlockPos[] { lower, lower.up() }) {
            IBlockState state = world.getBlockState(pos);
            if (state.getBlock() instanceof BlockVandorDoor) {
                world.setBlockState(pos, state.withProperty(BlockVandorDoor.OPEN, open), 2);
            }
        }
    }

    private void save(Minecraft mc, Shot s) {
        if (s.name.startsWith("utility22_") && SHOTS.contains(s) && (Math.abs(mc.player.posX-s.x)>.1 || Math.abs(mc.player.posY-s.y)>.1 || Math.abs(mc.player.posZ-s.z)>.1))
            throw new IllegalStateException("Capture camera drifted: "+s.name+" actual="+mc.player.getPositionVector()+" flying="+mc.player.capabilities.isFlying);
        if(s.name.startsWith("gallery_acceptance_")) {
            EntityPlayer p=mc.player;
            if(Math.abs(p.posX-s.x)>.01 || Math.abs(p.posY-s.y)>.01 || Math.abs(p.posZ-s.z)>.01
                    || Math.abs(net.minecraft.util.math.MathHelper.wrapDegrees(p.rotationYaw-s.yaw))>.1
                    || Math.abs(p.rotationPitch-s.pitch)>.1)
                throw new IllegalStateException("Acceptance camera drifted before capture: "+s.name);
            System.out.println("[vandorlabs][reprolab] acceptance camera actual="+p.posX+","+p.posY+","+p.posZ
                    +" yaw="+p.rotationYaw+" pitch="+p.rotationPitch+" fov="+mc.gameSettings.fovSetting
                    +" previous="+p.prevPosX+","+p.prevPosY+","+p.prevPosZ+" eye="+p.getEyeHeight());
        }
        saveNamed(mc, s.name);
    }

    private void saveNamed(Minecraft mc, String name) {
        ProgrammableDialogRuntimeChecks.check(mc);
        try {
            BufferedImage img = ScreenShotHelper.createScreenshot(
                    mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            File f = new File(outDir, "shot_" + name + ".png");
            ImageIO.write(img, "png", f);
            System.out.println("[vandorlabs][reprolab] wrote " + f.getName());
        } catch (Exception e) {
            System.err.println("[vandorlabs][reprolab] save failed for " + name + ": " + e);
        }
    }

    private void writeManifest() {
        try {
            StringBuilder sb = new StringBuilder(
                    "name\tposX\tposY\tposZ\tcamX\tcamY\tcamZ\tyaw\tpitch\n");
            for (int i = 0; i < SHOTS.size(); i++) {
                Shot s = SHOTS.get(i);
                BlockPos b = blockForShot(s.name);
                sb.append(s.name).append('\t').append(b.getX()).append('\t')
                        .append(b.getY()).append('\t').append(b.getZ()).append('\t')
                        .append(s.cam()).append('\n');
            }
            java.nio.file.Files.write(
                    new File(outDir, "manifest.tsv").toPath(), sb.toString().getBytes("UTF-8"));
        } catch (Exception e) {
            System.err.println("[vandorlabs][reprolab] manifest failed: " + e);
        }
    }

    private static BlockPos blockForShot(String name) {
        if(name.startsWith("gallery_acceptance_"))return new BlockPos(GALLERY_X,GALLERY_Y+2,-18);
        if (name.equals("programmable_walls") || name.equals("programmable_wall_side")
                || name.startsWith("programmable_porthole")
                || name.equals("programmable_porthole_joined")
                || name.equals("programmable_porthole_vertical")
                || name.equals("programmable_porthole_single")
                || name.startsWith("programmable_corner"))
            return WALL_DISPLAY;
        if (name.startsWith("wide_ship")) return WIDE_LEFT;
        if (name.equals("input_wall")) return INPUT_WALL;
        if (name.equals("input_keyboard")) return INPUT_KEYBOARD;
        if (name.startsWith("input_surface_")) return INPUT_KEYBOARD;
        if (name.startsWith("half_console")) return HALF_CONSOLE;
        if (name.startsWith("cruiser_grid")) return CRUISER_GRID;
        if (name.equals("full_input_wall")) return FULL_INPUT_WALL;
        if (name.equals("full_input_floor")) return FULL_INPUT_FLOOR;
        if (name.startsWith("control")) return CONTROL;
        if (name.startsWith("console")) return CONSOLE;
        if (name.equals("diagonal_up")) return DIAGONAL_UP;
        if (name.startsWith("diagonal_down")) return DIAGONAL_DOWN;
        if (name.startsWith("diagonal")) return DIAGONAL;
        if (name.startsWith("bridge_chairs")) return CHAIR_COMPANION;
        if (name.startsWith("material_grid")) return MATERIAL_GRID;
        return SELECTOR;
    }
}
