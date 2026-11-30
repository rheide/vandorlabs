package com.vandorlabs.items;

import com.vandorlabs.blocks.BlockProgrammableBlock;
import com.vandorlabs.blocks.BlockProgrammableSlab;
import com.vandorlabs.blocks.BlockProgrammableWall;
import com.vandorlabs.blocks.BlockPropulsionLight;
import com.vandorlabs.blocks.ModBlocks;
import com.vandorlabs.persistence.SpaceDoorData;
import com.vandorlabs.redstone.RedstoneChannelMember;
import com.vandorlabs.redstone.ChannelList;
import com.vandorlabs.redstone.ChannelData;
import com.vandorlabs.tiles.TileEntityAnimatedScreenSelector;
import com.vandorlabs.tiles.TileEntityProgrammableChair;
import com.vandorlabs.tiles.TileEntityProgrammableGlass;
import com.vandorlabs.tiles.TileEntityProgrammableLight;
import com.vandorlabs.tiles.TileEntityProgrammableTrigger;
import com.vandorlabs.tiles.TileEntityRampController;
import com.vandorlabs.tiles.TileEntityRedstoneChannel;
import com.vandorlabs.tiles.TileEntityRedstoneLight;
import com.vandorlabs.tiles.TileEntitySpaceDoor;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Semantic setting names shared by the duplifier's capture and apply paths. */
public final class ProgrammableSettings {
    public static final String MODULAR_ARM_SETTINGS="modular_arm_settings";
    public static final String RESOURCE_PORT_SETTINGS="resource_port_settings";
    private static final String[] ARM_KEYS={"FootFacing","MiddleHinge","HingeMode","KinkDirection","Direction","PushBlocks","RotatePayload","JoinArms","JoinRange","CarryLoad","LoadHeight","ActiveAngle","StartAngle","LandingAnglesVersion","ActiveExtension","TrackStyle",com.vandorlabs.gear.core.ArmResource.CHOICE};
    public static final String BLOCK_CONFIGURATION="block_configuration";
    public static final String SIGNAL_SETTINGS="signal_settings";
    public static final String TRAPDOOR_SLIDE_OVER_SURFACE="trapdoor_slide_over_surface";
    public static final String TRAPDOOR_HINGE_SIDE="trapdoor_hinge_side";
    public static final String TRAPDOOR_ROTATION_FLIPPED="trapdoor_rotation_flipped";
    public static final String TRAPDOOR_SLIDE_INTO_WALL="trapdoor_slide_into_wall";
    public static final String TRAPDOOR_COVER_FACING="trapdoor_cover_facing";
    public static final String TRAPDOOR_TILE_TEXTURE="trapdoor_tile_texture";
    public static final String TRAPDOOR_COVER="trapdoor_cover";
    public static final String TRAPDOOR_POSITION = "trapdoor_position";
    public static final String DIAGONAL_GEOMETRY = "diagonal_geometry";
    public static final String FACE_TEXTURES = "face_textures";
    public static final String STAIR_TREAD="stair_tread",STAIR_ROLL="stair_roll";
    public static final String WALL_TEXTURE = "wall_texture";
    public static final String PRIMARY_TEXTURE = "primary_texture";
    public static final String PRIMARY_KIND = "primary_kind";
    public static final String REDSTONE_ROWS="redstone_rows";
    public static final String CHANNEL = "redstone_channel";
    public static final String TRIGGER = "redstone_trigger";
    public static final String JOIN = "join";
    public static final String ACTIVE = "active";
    public static final String PARTICLES = "particles";
    public static final String PROPULSION_SHAPE = "propulsion_shape";
    public static final String PORTHOLE_SHAPE = "porthole_shape";
    public static final String GLASS_SHADE = "glass_shade";
    public static final String GLASS_MATERIAL = "glass_material";
    public static final String GLASS_LAYOUT = "glass_layout";
    public static final String DOOR_GLASS="DoorGlassAppearance";
    public static final String GLASS_TINT = "glass_tint";
    public static final String GLASS_SIZE = "glass_size";
    public static final String SIDE_TEXTURE="side_texture";
    public static final String SLAB_TILE_SIDES = "slab_tile_sides";
    public static final String TEXTURE_LAYOUT="texture_layout",DOOR_TEXTURE_LAYOUT="door_texture_layout",TRAPDOOR_TEXTURE_LAYOUT="trapdoor_texture_layout";
    public static final String DIAGONAL_FULL_WIDTH = "diagonal_full_width";
    public static final String TRIGGER_ON_TEXTURE = "trigger_on_texture";
    public static final String PRIMARY_SURFACE="primary_surface", SECONDARY_SURFACE="secondary_surface";
    public static final String DISPLAY_MODE = "display_mode";
    public static final String ANIMATION_SPEED = "animation_speed";
    public static final String FRAMED = "framed";
    public static final String INPUT_PANEL = "input_panel";
    public static final String SECONDARY_INPUT_PANEL = "secondary_input_panel";
    public static final String SMALL_INPUT = "small_input";
    public static final String WALL_POSITION = "wall_position";
    public static final String LIGHT_FACE_TEXTURE="light_face_texture";
    public static final String LIGHT_OFF_FACE_TEXTURE="light_off_face_texture";
    public static final String LIGHT_LEVEL = "light_level";
    public static final String CHAIR_STYLE = "chair_style";
    public static final String CHAIR_HEIGHT = "chair_height";
    public static final String CHAIR_ANGLE = "chair_angle";
    public static final String DOOR_TILE_TEXTURE="door_tile_texture";
    public static final String DOOR_FACE_TEXTURE="door_face_texture";
    public static final String DOOR_DESIGN = "door_design";
    public static final String DOOR_DIAGONAL_FRAME = "door_diagonal_frame";
    public static final String DOOR_DETAIL = "door_detail";
    public static final String DOOR_SLIDE_DIRECTION = "door_slide_direction";
    public static final String DOOR_MIDDLE = "door_middle";
    public static final String DOOR_SLIDING = "door_sliding";
    public static final String DOOR_HINGES = "door_hinges";
    public static final String DOOR_PANEL = "door_panel";
    public static final String DOOR_SECURITY="door_security";
    public static final String DOOR_DEPTH = "door_depth";
    public static final String SWITCH_ROTATION = "switch_rotation";
    public static final String RAMP_START = "ramp_start";
    public static final String RAMP_END = "ramp_end";
    public static final String RAMP_START_HALF = "ramp_start_half";
    public static final String RAMP_END_HALF = "ramp_end_half";
    public static final String RAMP_TREAD_PIXELS = "ramp_tread_pixels";
    public static final String RAMP_INTERPOLATION="ramp_interpolation";
    public static final String RAMP_ESCALATOR="ramp_escalator";
    public static final String RAMP_SPEED = "ramp_speed";
    public static final String RAMP_LIFT = "ramp_lift";
    public static final String RAMP_EXTEND = "ramp_extend";
    public static final String RAMP_VERTICAL_LAYOUT="ramp_vertical_layout";
    public static final String RAMP_DIRECTION = "ramp_direction";
    public static final String RAMP_TRAVEL = "ramp_travel";
    public static final String RAMP_MATCH_TEXTURES = "ramp_match_textures";
    public static final String GEAR_SIZE = "gear_size", GEAR_LENGTH = "gear_length", GEAR_MODE = "gear_mode";

    public static final String SEGMENTED_DOOR="segmented_door";

    private static final CopiedSettingsValidation.Access<NBTTagCompound> COPY_TAGS=new CopiedSettingsValidation.Access<NBTTagCompound>(){
        public boolean contains(NBTTagCompound tag,String key){return tag.hasKey(key);}
        public boolean type(NBTTagCompound tag,String key,int type){return tag.hasKey(key,type);}
        public int integer(NBTTagCompound tag,String key){return tag.getInteger(key);}
        public byte numberByte(NBTTagCompound tag,String key){return tag.getByte(key);}
        public int[] integers(NBTTagCompound tag,String key){return tag.getIntArray(key);}
        public NBTTagCompound compound(NBTTagCompound tag,String key){return tag.getCompoundTag(key);}
    };
    private ProgrammableSettings() { }

    private static boolean isPorthole(Block block) {
        return block instanceof BlockProgrammableWall
                && ((BlockProgrammableWall) block).isPortholeShape();
    }

    private static boolean isDisplay(Block block) {
        return !(block instanceof BlockProgrammableWall)
                && !(block instanceof BlockProgrammableBlock)
                && !((block instanceof BlockProgrammableSlab || block instanceof com.vandorlabs.blocks.BlockProgrammableStairs));
    }

    private static boolean validScreen(String id) {
        for (ModBlocks.ScreenOption option : ModBlocks.SCREEN_OPTIONS)
            if (option.bareId.equals(id) || option.framedId.equals(id)) return true;
        return false;
    }

    private static int number(NBTTagCompound tag, String key, int fallback) {
        return tag.hasKey(key, 3) ? tag.getInteger(key) : fallback;
    }

    private static ChannelList channels(NBTTagCompound tag,RedstoneChannelMember member) {
        if(com.vandorlabs.redstone.TransmitterSlots.outputOnly(member))return tag.hasKey("Transmission",10)?ChannelList.of(tag.getCompoundTag("Transmission").getIntArray("Channels")):com.vandorlabs.redstone.TransmitterSlots.channels(member);
        if(tag.hasKey(CHANNEL,11))return ChannelData.read(tag,CHANNEL,member.getRedstoneChannels());
        return tag.hasKey(CHANNEL,3)?ChannelList.of(Math.max(0,tag.getInteger(CHANNEL))):member.getRedstoneChannels();
    }

    private static boolean flag(NBTTagCompound tag, String key, boolean fallback) {
        return tag.hasKey(key, 1) ? tag.getBoolean(key) : fallback;
    }

    private static String word(NBTTagCompound tag, String key, String fallback) {
        return tag.hasKey(key, 8) ? tag.getString(key) : fallback;
    }

    public static NBTTagCompound capture(World world, BlockPos pos) {
        pos=ProgrammableTarget.settingsPos(world,pos);
        TileEntity tile = world.getTileEntity(pos);
        Block block = world.getBlockState(pos).getBlock();
        if (tile == null) return null;
        if(tile instanceof com.vandorlabs.ports.ResourcePortTile){NBTTagCompound ports=new NBTTagCompound();ports.setTag(RESOURCE_PORT_SETTINGS,((com.vandorlabs.ports.ResourcePortTile)tile).configuration());return ports;}
        NBTTagCompound out = new NBTTagCompound();
        if(tile instanceof RedstoneChannelMember&&com.vandorlabs.redstone.TransmitterSlots.supported((RedstoneChannelMember)tile)){
            RedstoneChannelMember member=(RedstoneChannelMember)tile;NBTTagCompound transmission=new NBTTagCompound();
            transmission.setIntArray("Channels",com.vandorlabs.redstone.TransmitterSlots.channels(member).toArray());transmission.setInteger("Range",member.transmissionRange());transmission.setBoolean("Local",com.vandorlabs.redstone.TransmitterSlots.localRedstone(tile));out.setTag("Transmission",transmission);
        }
        com.vandorlabs.tiles.FrameAppearance appearance=com.vandorlabs.tiles.FrameAppearance.of(tile);
        if(appearance!=null){NBTTagCompound frames=new NBTTagCompound();appearance.write(frames);out.setTag("FrameAppearance",frames);}
        if(tile instanceof TileEntityAnimatedScreenSelector && com.vandorlabs.blocks.RedstoneScreenInteractions.supports(block))
            out.setTag(REDSTONE_ROWS,((TileEntityAnimatedScreenSelector)tile).redstoneConfiguration());
        if (tile instanceof RedstoneChannelMember && (!(tile instanceof com.vandorlabs.tiles.TileEntityPilotSeat) || tile instanceof com.vandorlabs.tiles.TileEntityVehicleController)) {
            ChannelList channels=((RedstoneChannelMember)tile).getRedstoneChannels();
            if(channels.size()<=1)out.setInteger(CHANNEL,channels.first());
            else out.setIntArray(CHANNEL,channels.toArray());
        }
        if(tile instanceof com.vandorlabs.segmented.SegmentedDoorTile){out.setTag(SEGMENTED_DOOR,((com.vandorlabs.segmented.SegmentedDoorTile)tile).configuration());}
        else if(tile instanceof com.vandorlabs.gear.GearTileEntity){
            NBTTagCompound settings=((com.vandorlabs.gear.GearTileEntity)tile).copiedSettings(),copied=new NBTTagCompound();
            for(String key:ARM_KEYS)if(settings.hasKey(key))copied.setTag(key,settings.getTag(key).copy());
            copied.setBoolean("LegacyAnyChannels",settings.getBoolean("LegacyAnyChannels"));out.setTag(MODULAR_ARM_SETTINGS,copied);out.setInteger(TRIGGER,settings.getInteger("Trigger"));
        }else if (tile instanceof com.vandorlabs.tiles.TileEntityCanopy) {
            com.vandorlabs.tiles.TileEntityCanopy canopy=((com.vandorlabs.tiles.TileEntityCanopy)tile).owner();
            out.setInteger(GLASS_SHADE,canopy.large.shade);out.setInteger(GLASS_TINT,canopy.large.tint);
            out.setInteger(GLASS_MATERIAL,canopy.large.material);
            NBTTagCompound layout=new NBTTagCompound();layout.setBoolean("Tile",canopy.large.tileMaterial);layout.setInteger("Mode",canopy.large.textureLayout());out.setTag(GLASS_LAYOUT,layout);
            NBTTagCompound configuration=new NBTTagCompound();
            if(canopy.resizable()) {configuration.setInteger("CanopyDepth",canopy.large.depth);configuration.setInteger("CanopyScale",canopy.large.scale);configuration.setInteger("CanopyHinge",canopy.large.hinge);configuration.setBoolean("CanopyOpenable",canopy.large.openable);}
            if(canopy.block().opening()){configuration.setInteger("CanopyMotion",canopy.large.motion);configuration.setBoolean("CanopySlideForward",canopy.large.slideForward);configuration.setInteger("CanopyAngle",canopy.large.angle);}
            if(!configuration.hasNoTags())out.setTag(BLOCK_CONFIGURATION,configuration);
            if(canopy.resizable() || canopy.block().opening()){out.setInteger(TRIGGER,!canopy.large.redstone?0:canopy.large.activateOnPower?1:2);out.setIntArray(CHANNEL,canopy.large.channels.toArray());}
        } else if(tile instanceof com.vandorlabs.tiles.TileEntityPilotSeat){
            com.vandorlabs.tiles.TileEntityPilotSeat seat=(com.vandorlabs.tiles.TileEntityPilotSeat)tile;
            if(tile instanceof com.vandorlabs.tiles.TileEntityVehicleController){
                out.setInteger(TRIGGER,seat.getRedstoneMode());NBTTagCompound configuration=new NBTTagCompound();
                for(int mode=0;mode<3;mode++)configuration.setIntArray("VehicleModeChannels"+mode,seat.modeChannels(mode).toArray());out.setTag(BLOCK_CONFIGURATION,configuration);
            }else {out.setInteger(CHAIR_HEIGHT,seat.getHeight());NBTTagCompound configuration=new NBTTagCompound();configuration.setBoolean("TaxiMode",seat.isTaxiMode());out.setTag(BLOCK_CONFIGURATION,configuration);}
        } else if (tile instanceof com.vandorlabs.tiles.TileEntityProgrammableTrapdoor) {
            com.vandorlabs.tiles.TileEntityProgrammableTrapdoor hatch=(com.vandorlabs.tiles.TileEntityProgrammableTrapdoor)tile;
            out.setInteger(WALL_TEXTURE,hatch.getHousingTexture());
            if(hatch instanceof com.vandorlabs.tiles.TileEntityProgrammableDiagonalTrapdoor){
                out.setInteger(TRAPDOOR_HINGE_SIDE,((com.vandorlabs.tiles.TileEntityProgrammableDiagonalTrapdoor)hatch).getHingeSide());
                out.setBoolean(TRAPDOOR_ROTATION_FLIPPED,((com.vandorlabs.tiles.TileEntityProgrammableDiagonalTrapdoor)hatch).isRotationFlipped());
                NBTTagCompound geometry=new NBTTagCompound();geometry.setInteger("mode",hatch.getPosition());out.setTag(DIAGONAL_GEOMETRY,geometry);
            } else out.setInteger(TRAPDOOR_POSITION,hatch.getPosition());
            if(hatch.canOffsetClosedLeaf())out.setInteger(TRAPDOOR_COVER_FACING,hatch.coverFacing().getHorizontalIndex());
            out.setBoolean(TRAPDOOR_SLIDE_OVER_SURFACE,hatch.isSlideOverSurface());out.setBoolean(TRAPDOOR_TILE_TEXTURE,hatch.isTileTexture());out.setInteger(TRAPDOOR_TEXTURE_LAYOUT,hatch.getTextureLayout());out.setBoolean(TRAPDOOR_COVER,hatch.isCover());out.setBoolean(DOOR_SLIDING,hatch.isSliding());if(hatch instanceof com.vandorlabs.tiles.TileEntityProgrammableDiagonalTrapdoor)out.setBoolean(TRAPDOOR_SLIDE_INTO_WALL,hatch.isSlideIntoWall());out.setInteger(TRIGGER,hatch.getTrigger());
        } else if (tile instanceof TileEntityProgrammableLight) {
            TileEntityProgrammableLight light = (TileEntityProgrammableLight) tile;
            out.setInteger(WALL_TEXTURE, light.getHousingTexture());
            out.setString(PRIMARY_KIND, "light");
            out.setInteger(PRIMARY_TEXTURE, light.getTexture());
            out.setInteger(LIGHT_FACE_TEXTURE,light.getFaceTexture());
            out.setInteger(LIGHT_OFF_FACE_TEXTURE,light.getOffFaceTexture());
            out.setInteger(LIGHT_LEVEL, light.getConfiguredLightLevel());
            NBTTagCompound signal=new NBTTagCompound();signal.setBoolean("Brightness",light.isSignalBrightness());signal.setInteger("Offset",light.getLightOffset());out.setTag(SIGNAL_SETTINGS,signal);
            out.setBoolean(SMALL_INPUT,light.isSmallInput());out.setBoolean(SLAB_TILE_SIDES,light.isSlabTileSides());out.setInteger(TEXTURE_LAYOUT,light.getMainTextureLayout());
            out.setInteger(TRIGGER, light.getTrigger());
            out.setBoolean(JOIN, light.isJoin());
            out.setBoolean(ACTIVE, light.isManualOn());
        } else if (tile instanceof TileEntityProgrammableTrigger) {
            TileEntityProgrammableTrigger trigger = (TileEntityProgrammableTrigger) tile;
            out.setInteger(WALL_TEXTURE, trigger.getHousingTexture());
            out.setInteger(TRIGGER_ON_TEXTURE, trigger.getOnTexture());
            NBTTagCompound signal=new NBTTagCompound();signal.setBoolean("FrontOnly",trigger.isFrontOnly());signal.setInteger("Sides",trigger.getSidesTexture());signal.setBoolean("States",trigger.isLevelStates());signal.setInteger("Exact",trigger.getExactLevel());signal.setInteger("Low",trigger.getLowTexture());signal.setInteger("Medium",trigger.getMediumTexture());
            int[] modes=new int[4],speeds=new int[4];for(int i=0;i<4;i++){modes[i]=trigger.getArtworkMode(i);speeds[i]=trigger.getArtworkSpeed(i);}signal.setIntArray("Modes",modes);signal.setIntArray("Speeds",speeds);out.setTag(SIGNAL_SETTINGS,signal);
        } else if (tile instanceof TileEntityAnimatedScreenSelector) {
            TileEntityAnimatedScreenSelector screen = (TileEntityAnimatedScreenSelector) tile;
            out.setInteger(WALL_TEXTURE, screen.getHousingTexture());
            if(TileEntityAnimatedScreenSelector.supportsSideTexture(block))out.setInteger(SIDE_TEXTURE,screen.getSideTexture());
            if(block==ModBlocks.PROGRAMMABLE_STAIRS){out.setInteger(STAIR_TREAD,screen.stairTread());out.setInteger(STAIR_ROLL,screen.stairRoll());}
            if (block == ModBlocks.PROGRAMMABLE_STORAGE || block == ModBlocks.PROGRAMMABLE_BLOCK || block == ModBlocks.PROGRAMMABLE_SLAB || block == ModBlocks.PROGRAMMABLE_STAIRS) {
                NBTTagCompound faces = new NBTTagCompound();
                faces.setBoolean("enabled", screen.getFaceTextures().enabled);
                if (screen.getFaceTextures().enabled)
                    faces.setIntArray("choices", screen.getFaceTextures().choices());
                out.setTag(FACE_TEXTURES, faces);
            }
            if (isDisplay(block)) {
                out.setInteger(PRIMARY_SURFACE,screen.baseSurfaceTexture(0));out.setInteger(SECONDARY_SURFACE,screen.baseSurfaceTexture(1));NBTTagCompound activation=new NBTTagCompound();screen.activation.write(activation);out.setTag("display_activation",activation);
                out.setString(PRIMARY_KIND, "screen");
                out.setString(PRIMARY_TEXTURE, screen.getSelectedScreen());
                out.setInteger(TRIGGER, screen.isRedstoneEnabled()
                        ? (screen.isRedstoneInverted()?SpaceDoorData.TRIGGER_REDSTONE_OFF:SpaceDoorData.TRIGGER_REDSTONE_ON)
                        : SpaceDoorData.TRIGGER_DISABLED);
                out.setInteger(DISPLAY_MODE, screen.getDisplayMode());
                out.setInteger(ANIMATION_SPEED, screen.baseAnimationSpeed());
                out.setBoolean(FRAMED, screen.isFramed());
                out.setString(INPUT_PANEL, screen.getInputPanel());
                out.setString(SECONDARY_INPUT_PANEL, screen.getSecondaryInputPanel());
                out.setBoolean(SMALL_INPUT, screen.isSmallInput());
                if(block==ModBlocks.PROGRAMMABLE_DIAGONAL_SCREEN)out.setBoolean(TileEntityAnimatedScreenSelector.SHALLOW_DIAGONAL,screen.isShallowDiagonalScreen());
                out.setInteger(WALL_POSITION, screen.getWallPosition(1));
            }
            if (block instanceof BlockProgrammableBlock || block instanceof BlockProgrammableWall || block instanceof BlockProgrammableSlab || block instanceof com.vandorlabs.blocks.BlockProgrammableStairs || isDisplay(block)){
                out.setBoolean(SLAB_TILE_SIDES, isDisplay(block)?screen.isSurfaceTileSides():screen.isSlabTileSides());out.setInteger(TEXTURE_LAYOUT,isDisplay(block)?screen.getSurfaceTextureLayout():screen.getMainTextureLayout());
            }
            if (block instanceof BlockProgrammableWall
                    && ((BlockProgrammableWall) block).isDiagonalShape())
            {
                out.setBoolean(DIAGONAL_FULL_WIDTH, screen.isDiagonalFullWidth());
                NBTTagCompound geometry=new NBTTagCompound();
                geometry.setInteger("mode",screen.isDiagonalHalfHeight()?2:screen.isDiagonalFullWidth()?1:0);
                geometry.setInteger("fill",screen.getDiagonalFill());geometry.setInteger("join",screen.getDiagonalJoin());
                out.setTag(DIAGONAL_GEOMETRY,geometry);
            }
            if (isPorthole(block) || block instanceof com.vandorlabs.blocks.BlockProgrammableDiagonalGlass) {
                out.setBoolean(JOIN, screen.isJoinPortholes());
                out.setInteger(PORTHOLE_SHAPE, screen.getPortholeShape());
                out.setInteger(GLASS_SHADE, screen.getGlassShade());
                out.setInteger(GLASS_TINT,screen.getGlassTint());out.setInteger(GLASS_MATERIAL,screen.getGlassMaterial());
                NBTTagCompound layout=new NBTTagCompound();layout.setBoolean("Stretch",screen.isGlassStretch());layout.setInteger("Mode",screen.getGlassTextureLayout());layout.setBoolean("TextureJoin",screen.isGlassTextureJoin());screen.glassPlayback.writeSettings(layout);out.setTag(GLASS_LAYOUT,layout);
                if(block instanceof com.vandorlabs.blocks.BlockProgrammableDiagonalGlass)out.setBoolean(FRAMED,screen.isGlassFramed());
            }
        } else if (tile instanceof TileEntityRedstoneLight && block instanceof BlockPropulsionLight) {
            TileEntityRedstoneLight propulsion = (TileEntityRedstoneLight) tile;
            BlockPropulsionLight fixture = (BlockPropulsionLight) block;
            out.setInteger(WALL_TEXTURE, propulsion.getSideTexture());
            out.setBoolean(JOIN, propulsion.isJoin());
            out.setBoolean(ACTIVE, propulsion.getManualMode() != 0);
            out.setInteger(PARTICLES,propulsion.getParticleLevel());
            NBTTagCompound signal=new NBTTagCompound();signal.setBoolean("Brightness",propulsion.isSignalBrightness());signal.setInteger("Threshold",propulsion.getParticleThreshold());signal.setBoolean("Inverted",propulsion.isRedstoneInverted());out.setTag(SIGNAL_SETTINGS,signal);
            if (!fixture.familyId().isEmpty()) out.setInteger(PROPULSION_SHAPE, fixture.shape());
        } else if (tile instanceof TileEntityProgrammableGlass) {
            TileEntityProgrammableGlass glass = (TileEntityProgrammableGlass) tile;
            out.setBoolean(JOIN, glass.isJoin());
            out.setInteger(GLASS_SHADE, glass.getShade());
            out.setInteger(GLASS_SIZE, glass.getSize());
            out.setInteger(GLASS_TINT,glass.getTint());out.setBoolean(FRAMED,glass.isFramed());
            out.setInteger(GLASS_MATERIAL,glass.getMaterial());
            NBTTagCompound layout=new NBTTagCompound();layout.setBoolean("Stretch",glass.isStretch());layout.setInteger("Mode",glass.getTextureLayout());glass.glassPlayback.writeSettings(layout);out.setTag(GLASS_LAYOUT,layout);
        } else if (tile instanceof TileEntitySpaceDoor) {
            TileEntitySpaceDoor door = (TileEntitySpaceDoor) tile;
            out.setInteger(TRIGGER, door.getTrigger());
            out.setBoolean(DOOR_TILE_TEXTURE,door.isTileTexture());out.setInteger(DOOR_TEXTURE_LAYOUT,door.getTextureLayout());out.setInteger(DOOR_DESIGN, door.getDesign());out.setInteger(DOOR_FACE_TEXTURE,door.getFaceTexture());
            out.setInteger(DOOR_DETAIL, door.getDetail());
            out.setBoolean(FRAMED, door.isFramed());
            out.setBoolean(DOOR_DIAGONAL_FRAME, door.diagonalFrameCorners());
            out.setInteger(DOOR_SLIDE_DIRECTION, door.getSlideDirection());
            out.setBoolean(DOOR_MIDDLE, door.isMiddle());
            out.setBoolean(DOOR_SLIDING, door.isSliding());
            out.setBoolean(DOOR_HINGES, door.hasHinges());
            out.setInteger(DOOR_PANEL, door.panelMode());
            NBTTagCompound security=new NBTTagCompound();security.setInteger("Mode",door.securityMode());security.setInteger("Allowed",door.keyReader().effectiveAllowed());out.setTag(DOOR_SECURITY,security);
            out.setInteger(DOOR_DEPTH, door.getPlacementDepth());
            if(door.supportsGlassAppearance()){NBTTagCompound finish=new NBTTagCompound();door.glassAppearance().write(finish);out.setTag(DOOR_GLASS,finish);}
        } else if (tile instanceof TileEntityProgrammableChair) {
            TileEntityProgrammableChair chair = (TileEntityProgrammableChair) tile;
            if (chair instanceof com.vandorlabs.tiles.TileEntityConnectedSeat)
                out.setBoolean(JOIN,((com.vandorlabs.tiles.TileEntityConnectedSeat)chair).isJoin());
            else {out.setInteger(CHAIR_STYLE, chair.getStyle());out.setInteger(CHAIR_ANGLE,chair.getAngle());}
            out.setInteger(CHAIR_HEIGHT, chair.getHeight());
        } else if (tile instanceof TileEntityRedstoneChannel) {
            TileEntityRedstoneChannel switchTile = (TileEntityRedstoneChannel) tile;
            if(switchTile instanceof com.vandorlabs.tiles.TileEntityWirelessRedstone)out.setTag(SIGNAL_SETTINGS,switchTile.configuration());
            else if(switchTile instanceof com.vandorlabs.tiles.TileEntitySignalControl){com.vandorlabs.tiles.TileEntitySignalControl control=(com.vandorlabs.tiles.TileEntitySignalControl)switchTile;out.setTag(SIGNAL_SETTINGS,control.configuration());out.setInteger(ACTIVE,control.getStep());}
            else {
                out.setBoolean(ACTIVE, switchTile.isLocalOn());
                if(tile.getWorld()!=null && com.vandorlabs.blocks.MountedControlGeometry.supports(tile.getWorld().getBlockState(tile.getPos()).getBlock()))out.setTag(SIGNAL_SETTINGS,switchTile.configuration());
            }
            out.setInteger(SWITCH_ROTATION, switchTile.getMountRotation());
        } else if (tile instanceof com.vandorlabs.tiles.TileEntityLandingGear) {
            com.vandorlabs.tiles.TileEntityLandingGear gear=(com.vandorlabs.tiles.TileEntityLandingGear)tile;
            out.setInteger(GEAR_SIZE,gear.getSize());out.setInteger(GEAR_LENGTH,gear.getExtensionPixels());out.setInteger(GEAR_MODE,gear.getMode());
        } else if (tile instanceof TileEntityRampController) {
            TileEntityRampController ramp = (TileEntityRampController) tile;
            out.setInteger(TRIGGER, ramp.activateOnPower
                    ? SpaceDoorData.TRIGGER_REDSTONE_ON : SpaceDoorData.TRIGGER_REDSTONE_OFF);
            out.setInteger(RAMP_START, ramp.startOffset);
            out.setInteger(RAMP_END, ramp.endOffset());
            out.setInteger(RAMP_START_HALF, ramp.startHalfSteps());
            out.setInteger(RAMP_END_HALF, ramp.endHalfSteps());
            out.setBoolean(RAMP_VERTICAL_LAYOUT,ramp.verticalLayout);out.setBoolean("MoatMode",ramp.moat);out.setInteger(RAMP_TREAD_PIXELS, ramp.treadPixels);
            out.setInteger(RAMP_ESCALATOR,ramp.escalator);
            out.setInteger(RAMP_SPEED, ramp.speed);
            out.setInteger(RAMP_INTERPOLATION,ramp.interpolation);
            out.setBoolean(RAMP_LIFT, ramp.elevator);
            out.setBoolean(RAMP_EXTEND, ramp.extendSegments);
            out.setInteger(RAMP_DIRECTION, ramp.rampDirection().getIndex());
            out.setInteger(RAMP_TRAVEL, ramp.travelAxis);
            out.setBoolean(RAMP_MATCH_TEXTURES, ramp.matchTextures);
        }
        if(tile instanceof com.vandorlabs.surface.TextureJoinOwner){
            com.vandorlabs.surface.TextureJoinSettings policy=((com.vandorlabs.surface.TextureJoinOwner)tile).textureJoin();
            NBTTagCompound joinPolicy=new NBTTagCompound();joinPolicy.setInteger("Direction",policy.direction);joinPolicy.setInteger("Parity",policy.parity);
            out.setTag("texture_join_policy",joinPolicy);
        }
        return out.hasNoTags() ? null : out;
    }

    /** Configure an isolated tile so crafting never mutates the world or its input stacks. */
    public static net.minecraft.item.ItemStack applyToItem(net.minecraft.item.ItemStack input, NBTTagCompound values) {
        if (!(input.getItem() instanceof net.minecraft.item.ItemBlock)) return net.minecraft.item.ItemStack.EMPTY;
        Block block = ((net.minecraft.item.ItemBlock)input.getItem()).getBlock();
        if (block.getRegistryName() == null || !block.getRegistryName().getResourcePath().startsWith("programmable_") && !(block instanceof com.vandorlabs.blocks.BlockLargeProgrammableDoor) && !(block instanceof com.vandorlabs.blocks.BlockCanopy) && !(block instanceof com.vandorlabs.blocks.BlockPilotSeat) && !(block instanceof com.vandorlabs.blocks.BlockVehicleController) && !(block instanceof com.vandorlabs.blocks.BlockTelescopicLandingGear) && !(block instanceof com.vandorlabs.segmented.SegmentedDoorBlock))
            return net.minecraft.item.ItemStack.EMPTY;
        TileEntity tile = block.createTileEntity(null, block.getStateFromMeta(input.getMetadata()));
        if (tile == null) return net.minecraft.item.ItemStack.EMPTY;
        NBTTagCompound existing = input.getSubCompound("BlockEntityTag");
        if (existing != null) tile.readFromNBT(existing.copy());
        if(tile instanceof com.vandorlabs.tiles.TileEntityCanopy && input.hasTagCompound())((com.vandorlabs.tiles.TileEntityCanopy)tile).large.read(input.getTagCompound());
        if (tile instanceof TileEntitySpaceDoor && input.getSubCompound("SpaceDoorSettings") != null)
            ((TileEntitySpaceDoor)tile).applyItemSettings(input.getSubCompound("SpaceDoorSettings"));
        if (tile instanceof TileEntityProgrammableGlass && input.getSubCompound("ProgrammableGlassSettings") != null) {
            NBTTagCompound glass = input.getSubCompound("ProgrammableGlassSettings");
            if(glass.hasKey(com.vandorlabs.surface.TextureJoinSettings.DIRECTION_TAG,3))((TileEntityProgrammableGlass)tile).setTextureJoin(com.vandorlabs.surface.TextureJoinSettings.read(new com.vandorlabs.persistence.NbtPrimitiveData(glass)));
            ((TileEntityProgrammableGlass)tile).frameAppearance.read(glass);
            ((TileEntityProgrammableGlass)tile).setSize(glass.getInteger("Size"));
            ((TileEntityProgrammableGlass)tile).setShade(glass.getInteger("Shade"));
            ((TileEntityProgrammableGlass)tile).setMaterial(glass.hasKey("Material",3)?glass.getInteger("Material"):-1);
            ((TileEntityProgrammableGlass)tile).setTextureLayout(glass.hasKey("LayoutMode",3)?glass.getInteger("LayoutMode"):glass.getBoolean("Stretch")?0:1);
            ((TileEntityProgrammableGlass)tile).setJoin(!glass.hasKey("Join") || glass.getBoolean("Join"));
            ((TileEntityProgrammableGlass)tile).setAppearance(glass.hasKey("Tint",3)?glass.getInteger("Tint"):1,!glass.hasKey("Framed")||glass.getBoolean("Framed"));
        }
        boolean applied = applyToTile(null, BlockPos.ORIGIN, values, null, tile, block);
        if (!applied && !(tile instanceof TileEntityRampController)) return net.minecraft.item.ItemStack.EMPTY;
        net.minecraft.item.ItemStack output = input.copy(); output.setCount(1);
        NBTTagCompound data = tile.writeToNBT(new NBTTagCompound());
        if(tile instanceof com.vandorlabs.segmented.SegmentedDoorTile)data=((com.vandorlabs.segmented.SegmentedDoorTile)tile).itemSettings();
        data.removeTag("x"); data.removeTag("y"); data.removeTag("z"); data.removeTag("id");
        if (tile instanceof com.vandorlabs.tiles.TileEntityProgrammableStorage) data.removeTag("Items");
        if(tile instanceof com.vandorlabs.tiles.TileEntityCanopy){
            NBTTagCompound root=output.hasTagCompound()?output.getTagCompound():new NBTTagCompound();
            ((com.vandorlabs.tiles.TileEntityCanopy)tile).large.write(root);root.removeTag("BlockEntityTag");output.setTagCompound(root);
        }else{
            if(tile instanceof com.vandorlabs.tiles.TileEntityPilotSeat){data.removeTag("VehicleOwnerMost");data.removeTag("VehicleOwnerLeast");data.removeTag("VehicleSignalHigh");}
            output.setTagInfo("BlockEntityTag", data);
        }
        if (tile instanceof TileEntitySpaceDoor) output.setTagInfo("SpaceDoorSettings", ((TileEntitySpaceDoor)tile).itemSettings());
        if (tile instanceof TileEntityProgrammableGlass) {
            TileEntityProgrammableGlass glass = (TileEntityProgrammableGlass)tile;
            NBTTagCompound settings = new NBTTagCompound();
            settings.setInteger("Size", glass.getSize());settings.setInteger("Shade",glass.getShade());settings.setBoolean("Join",glass.isJoin());settings.setInteger("Tint",glass.getTint());settings.setBoolean("Framed",glass.isFramed());
            settings.setInteger("Material",glass.getMaterial());
            settings.setBoolean("Stretch",glass.isStretch());settings.setInteger("LayoutMode",glass.getTextureLayout());
            glass.textureJoin().write(new com.vandorlabs.persistence.NbtPrimitiveData(settings));glass.frameAppearance.write(settings);glass.glassPlayback.writeSettings(settings);
            output.setTagInfo("ProgrammableGlassSettings",settings);
        }
        if (tile instanceof TileEntityRampController) output.setTagInfo("CopiedRampSettings", values.copy());
        return output;
    }

    /** Apply only settings supported by the target; placement orientation is untouched. */
    public static boolean apply(World world, BlockPos pos, NBTTagCompound values) {
        return apply(world, pos, values, null);
    }

    public static boolean apply(World world, BlockPos pos, NBTTagCompound values,
            EntityPlayer player) {
        pos=ProgrammableTarget.settingsPos(world,pos);
        TileEntity tile = world.getTileEntity(pos);
        Block block = world.getBlockState(pos).getBlock();
        boolean batch=world!=null&&!world.isRemote;
        if(batch)com.vandorlabs.redstone.RedstoneChannels.beginTransfer(world);
        try{return applyToTile(world, pos, values, player, tile, block);}
        finally{if(batch)com.vandorlabs.redstone.RedstoneChannels.endTransfer(world);}
    }

    private static boolean applyToTile(World world, BlockPos pos, NBTTagCompound values,
            EntityPlayer player, TileEntity tile, Block block) {
        if (tile == null || values == null || values.hasNoTags()) return false;
        if(!CopiedSettingsValidation.valid(values,COPY_TAGS))return false;
        if(tile instanceof com.vandorlabs.ports.ResourcePortTile){if(!values.hasKey(RESOURCE_PORT_SETTINGS,10))return false;try{((com.vandorlabs.ports.ResourcePortTile)tile).configure(values.getCompoundTag(RESOURCE_PORT_SETTINGS));return true;}catch(IllegalArgumentException invalid){return false;}}
        NBTTagCompound transmission=values.getCompoundTag("Transmission");
        ChannelList transmissionChannels=values.hasKey("Transmission",10)?ChannelList.of(transmission.getIntArray("Channels")):null;
        boolean applicable = false;
        if(tile instanceof com.vandorlabs.surface.TextureJoinOwner&&values.hasKey("texture_join_policy",10)){
            NBTTagCompound policy=values.getCompoundTag("texture_join_policy");
            ((com.vandorlabs.surface.TextureJoinOwner)tile).setTextureJoin(new com.vandorlabs.surface.TextureJoinSettings(policy.getInteger("Direction"),policy.getInteger("Parity")));applicable=true;
        }
        if(tile instanceof com.vandorlabs.segmented.SegmentedDoorTile && values.hasKey(SEGMENTED_DOOR,10)){
            com.vandorlabs.segmented.SegmentedDoorTile door=(com.vandorlabs.segmented.SegmentedDoorTile)tile,selected=new com.vandorlabs.segmented.SegmentedDoorTile();selected.applyItemConfiguration(values.getCompoundTag(SEGMENTED_DOOR),channels(values,door));
            if(world==null)door.applyItemConfiguration(selected.configuration(),selected.getRedstoneChannels());
            else {if(player==null)return false;door.configurePartArtwork(player,selected.getRedstoneChannels(),selected.ticksPerSection,selected.localRedstone,selected.signalOpens,selected.texture,selected.settings,selected.cellArtwork);}
            return true;
        }

        if(tile instanceof com.vandorlabs.gear.GearTileEntity){
            com.vandorlabs.gear.GearTileEntity arm=(com.vandorlabs.gear.GearTileEntity)tile;
            if(values.hasKey(MODULAR_ARM_SETTINGS,10)||values.hasKey(TRIGGER)||values.hasKey(CHANNEL)){
                NBTTagCompound settings=arm.settings(),copied=values.getCompoundTag(MODULAR_ARM_SETTINGS);
                for(String key:ARM_KEYS)if(copied.hasKey(key))settings.setTag(key,copied.getTag(key).copy());
                if((copied.hasKey("StartAngle")||copied.hasKey("ActiveAngle"))&&!copied.hasKey("LandingAnglesVersion"))settings.removeTag("LandingAnglesVersion");
                if(copied.hasKey("MiddleHinge",1)&&!copied.hasKey("HingeMode"))settings.removeTag("HingeMode");
                if(copied.hasKey("Direction",3)&&!copied.hasKey("KinkDirection"))settings.setInteger("KinkDirection",copied.getInteger("Direction"));
                if(values.hasKey(TRIGGER,3))settings.setInteger("Trigger",values.getInteger(TRIGGER));
                if(values.hasKey(CHANNEL)){settings.setString("Channels",channels(values,arm).toString());if(copied.hasKey("LegacyAnyChannels",1))settings.setBoolean("LegacyAnyChannels",copied.getBoolean("LegacyAnyChannels"));}
                try{if(!settings.equals(arm.settings()))arm.configure(settings);}catch(IllegalArgumentException refused){return false;}if(player instanceof net.minecraft.entity.player.EntityPlayerMP)arm.operator((net.minecraft.entity.player.EntityPlayerMP)player);applicable=true;
            }
        }else if (tile instanceof com.vandorlabs.tiles.TileEntityCanopy) {
            com.vandorlabs.tiles.TileEntityCanopy canopy=((com.vandorlabs.tiles.TileEntityCanopy)tile).owner();
            com.vandorlabs.blocks.BlockCanopy canopyBlock=(com.vandorlabs.blocks.BlockCanopy)block;
            boolean configurable=com.vandorlabs.canopy.LargeCanopySettings.supports(canopyBlock.kind) || canopyBlock.opening();
            if(!values.hasKey(GLASS_SHADE,3) && !values.hasKey(GLASS_TINT,3) && !values.hasKey(GLASS_MATERIAL,3) && !values.hasKey(GLASS_LAYOUT,10) && !(configurable && (values.hasKey(CHANNEL) || values.hasKey(TRIGGER) || values.hasKey(BLOCK_CONFIGURATION))))return false;
            NBTTagCompound settings=new NBTTagCompound();canopy.large.write(settings);
            if(values.hasKey(BLOCK_CONFIGURATION,10)){
                NBTTagCompound configuration=values.getCompoundTag(BLOCK_CONFIGURATION);
                String[] keys=com.vandorlabs.canopy.LargeCanopySettings.supports(canopyBlock.kind)?new String[]{"CanopyDepth","CanopyScale","CanopyHinge","CanopyOpenable"}:canopyBlock.opening()?new String[]{"CanopyMotion","CanopySlideForward","CanopyAngle"}:new String[0];
                for(String key:keys)if(configuration.hasKey(key))settings.setTag(key,configuration.getTag(key).copy());
            }
            com.vandorlabs.canopy.LargeCanopySettings next=new com.vandorlabs.canopy.LargeCanopySettings();next.read(settings);
            next.shade=number(values,GLASS_SHADE,next.shade);next.tint=number(values,GLASS_TINT,next.tint);next.material=number(values,GLASS_MATERIAL,next.material);
            if(values.hasKey(GLASS_LAYOUT,10) && values.getCompoundTag(GLASS_LAYOUT).hasKey("Tile",1))next.textureLayout(values.getCompoundTag(GLASS_LAYOUT).getBoolean("Tile")?1:0);
            if(values.hasKey(GLASS_LAYOUT,10) && values.getCompoundTag(GLASS_LAYOUT).hasKey("Mode",3))next.textureLayout(values.getCompoundTag(GLASS_LAYOUT).getInteger("Mode"));
            if(configurable){if(values.hasKey(TRIGGER,3)){int trigger=values.getInteger(TRIGGER);if(trigger<0 || trigger>2)return false;next.redstone=trigger!=0;next.activateOnPower=trigger!=2;}if(values.hasKey(CHANNEL))next.channels=ChannelData.read(values,CHANNEL,next.channels);}
            if(!com.vandorlabs.canopy.LargeCanopySettings.valid(next.depth,next.scale,next.shade,next.tint))return false;
            if(world==null){next.write(settings);canopy.large.read(settings);return true;}
            return com.vandorlabs.canopy.LargeCanopyOwnership.apply(canopy,player,next);
        } else if(tile instanceof com.vandorlabs.tiles.TileEntityPilotSeat){
            com.vandorlabs.tiles.TileEntityPilotSeat seat=(com.vandorlabs.tiles.TileEntityPilotSeat)tile;
            if(tile instanceof com.vandorlabs.tiles.TileEntityVehicleController){
                if(values.hasKey(TRIGGER)){int mode=number(values,TRIGGER,seat.getRedstoneMode());if(mode<0 || mode>2)return false;seat.configure(mode,0,world);applicable=true;}
                if(values.hasKey(BLOCK_CONFIGURATION,10)){
                    NBTTagCompound config=values.getCompoundTag(BLOCK_CONFIGURATION);ChannelList[] modes=new ChannelList[3];
                    try{for(int mode=0;mode<3;mode++)if(config.hasKey("VehicleModeChannels"+mode,11))modes[mode]=ChannelList.of(config.getIntArray("VehicleModeChannels"+mode));}catch(IllegalArgumentException invalid){return false;}
                    for(int mode=0;mode<3;mode++)if(modes[mode]!=null){seat.setModeChannels(mode,modes[mode]);applicable=true;}
                }
            }else {if(values.hasKey(CHAIR_HEIGHT)){int height=number(values,CHAIR_HEIGHT,seat.getHeight());if(height<0 || height>3)return false;seat.setHeight(height);applicable=true;}
                NBTTagCompound config=values.getCompoundTag(BLOCK_CONFIGURATION);if(config.hasKey("TaxiMode",1)){seat.setTaxiMode(config.getBoolean("TaxiMode"));applicable=true;}}
        } else if (tile instanceof com.vandorlabs.tiles.TileEntityProgrammableTrapdoor) {
            com.vandorlabs.tiles.TileEntityProgrammableTrapdoor hatch=(com.vandorlabs.tiles.TileEntityProgrammableTrapdoor)tile;
            boolean diagonal=hatch instanceof com.vandorlabs.tiles.TileEntityProgrammableDiagonalTrapdoor;
            applicable=values.hasKey(TRAPDOOR_TEXTURE_LAYOUT,3) || values.hasKey(TRAPDOOR_COVER_FACING,3) || values.hasKey(TRAPDOOR_TILE_TEXTURE,1) || values.hasKey(TRAPDOOR_COVER,1) || values.hasKey(WALL_TEXTURE,3) || (diagonal?values.hasKey(DIAGONAL_GEOMETRY,10):values.hasKey(TRAPDOOR_POSITION,3))
                    || values.hasKey(DOOR_SLIDING,1) || values.hasKey(TRIGGER,3) || values.hasKey(CHANNEL);
            if(applicable) {
                java.util.List<com.vandorlabs.tiles.TileEntityProgrammableTrapdoor> leaves=world==null
                        ?java.util.Collections.singletonList(hatch):hatch.group();
                if(player!=null)for(com.vandorlabs.tiles.TileEntityProgrammableTrapdoor leaf:leaves)
                    if(!player.canPlayerEdit(leaf.getPos(),EnumFacing.UP,player.getHeldItemMainhand())
                            || !world.isBlockModifiable(player,leaf.getPos()))return false;
                com.vandorlabs.tiles.TileEntityProgrammableTrapdoor.configureGroup(leaves,()->{
                for(com.vandorlabs.tiles.TileEntityProgrammableTrapdoor leaf:leaves){
                    if(values.hasKey(TRAPDOOR_TILE_TEXTURE,1))leaf.setTileTexture(values.getBoolean(TRAPDOOR_TILE_TEXTURE));if(values.hasKey(TRAPDOOR_TEXTURE_LAYOUT,3))leaf.setTextureLayout(values.getInteger(TRAPDOOR_TEXTURE_LAYOUT));
                    if(values.hasKey(TRAPDOOR_COVER,1))leaf.setCover(values.getBoolean(TRAPDOOR_COVER));
                    if(values.hasKey(TRAPDOOR_COVER_FACING,3))leaf.setHingeFacing(EnumFacing.getHorizontal(values.getInteger(TRAPDOOR_COVER_FACING)));
                    if(!diagonal && values.hasKey(DOOR_SLIDING,1) && values.hasKey(TRAPDOOR_SLIDE_OVER_SURFACE,1))leaf.setSlideOverSurface(values.getBoolean(TRAPDOOR_SLIDE_OVER_SURFACE));
                    if(diagonal && values.hasKey(DOOR_SLIDING,1) && values.hasKey(TRAPDOOR_SLIDE_INTO_WALL,1))leaf.setSlideIntoWall(values.getBoolean(TRAPDOOR_SLIDE_INTO_WALL));
                    leaf.configure(
                        number(values,WALL_TEXTURE,leaf.getHousingTexture()),diagonal?(values.hasKey(DIAGONAL_GEOMETRY,10)?Math.max(0,Math.min(2,values.getCompoundTag(DIAGONAL_GEOMETRY).getInteger("mode"))):leaf.getPosition()):number(values,TRAPDOOR_POSITION,leaf.getPosition()),
                        flag(values,DOOR_SLIDING,leaf.isSliding()),number(values,TRIGGER,leaf.getTrigger()),
                        channels(values,leaf));
                }
                });
                if(diagonal && values.hasKey(DOOR_SLIDING,1) && values.hasKey(TRAPDOOR_HINGE_SIDE,3))((com.vandorlabs.tiles.TileEntityProgrammableDiagonalTrapdoor)hatch).setHingeSide(Math.max(0,Math.min(2,values.getInteger(TRAPDOOR_HINGE_SIDE))));
                if(diagonal && values.hasKey(DOOR_SLIDING,1) && values.hasKey(TRAPDOOR_ROTATION_FLIPPED,1))((com.vandorlabs.tiles.TileEntityProgrammableDiagonalTrapdoor)hatch).setRotationFlipped(values.getBoolean(TRAPDOOR_ROTATION_FLIPPED));
            }
        } else if (tile instanceof TileEntityRedstoneLight && block instanceof BlockPropulsionLight) {
            BlockPropulsionLight fixture = (BlockPropulsionLight) block;
            if (world != null && values.hasKey(PROPULSION_SHAPE, 3) && !fixture.familyId().isEmpty()) {
                // An unchanged shape is a settings copy, not a world-geometry transaction.
                if(values.getInteger(PROPULSION_SHAPE)!=fixture.shape()
                        && !BlockPropulsionLight.configureShape(world,pos,values.getInteger(PROPULSION_SHAPE),player))return false;
                tile = world.getTileEntity(pos);
                block = world.getBlockState(pos).getBlock();
                applicable = true;
            }
            TileEntityRedstoneLight propulsion = (TileEntityRedstoneLight) tile;
            if (values.hasKey(WALL_TEXTURE, 3)) {
                propulsion.setSideTexture(values.getInteger(WALL_TEXTURE));
                applicable = true;
            }
            if (values.hasKey(JOIN, 1) && ((BlockPropulsionLight) block).hasJoinMode()) {
                propulsion.setJoin(values.getBoolean(JOIN));
                applicable = true;
            }
            if(values.hasKey(SIGNAL_SETTINGS,10)){NBTTagCompound signal=values.getCompoundTag(SIGNAL_SETTINGS);propulsion.setRedstoneInverted(signal.getBoolean("Inverted"));propulsion.configureSignalBrightness(signal.getBoolean("Brightness"),signal.getInteger("Threshold"));applicable=true;}
            if (values.hasKey(ACTIVE, 1) || values.hasKey(PARTICLES, 1) || values.hasKey(PARTICLES,3)) {
                ChannelList channel = propulsion.getRedstoneChannels();
                propulsion.setRedstoneChannel(0);
                boolean active = flag(values, ACTIVE, propulsion.getManualMode() != 0);
                int particles=values.hasKey(PARTICLES,3)?Math.max(0,Math.min(3,values.getInteger(PARTICLES))):values.hasKey(PARTICLES,1)?values.getBoolean(PARTICLES)?1:0:propulsion.getParticleLevel();
                propulsion.setManualMode(active?particles>0?2:1:0,true);
                propulsion.setParticleLevel(particles);
                propulsion.setRedstoneChannels(channel);
                applicable = true;
            }
        } else if (tile instanceof TileEntityProgrammableLight) {
            TileEntityProgrammableLight light = (TileEntityProgrammableLight) tile;
            int trigger = number(values, TRIGGER, light.getTrigger());
            if (!SpaceDoorData.validTrigger(trigger)) trigger = light.getTrigger();
            if(values.hasKey(LIGHT_FACE_TEXTURE,3))light.setFaceTexture(values.getInteger(LIGHT_FACE_TEXTURE));
            if(values.hasKey(LIGHT_OFF_FACE_TEXTURE,3))light.setOffFaceTexture(values.getInteger(LIGHT_OFF_FACE_TEXTURE));
            int primary = light.getTexture();
            if ("light".equals(values.getString(PRIMARY_KIND))
                    && values.hasKey(PRIMARY_TEXTURE, 3))
                primary = values.getInteger(PRIMARY_TEXTURE);
            if(values.hasKey(SMALL_INPUT,1))light.setSmallInput(values.getBoolean(SMALL_INPUT));
            if(values.hasKey(SLAB_TILE_SIDES,1))light.setSlabTileSides(values.getBoolean(SLAB_TILE_SIDES));if(values.hasKey(TEXTURE_LAYOUT,3))light.setMainTextureLayout(values.getInteger(TEXTURE_LAYOUT));
            if(values.hasKey(SIGNAL_SETTINGS,10)){NBTTagCompound signal=values.getCompoundTag(SIGNAL_SETTINGS);light.configureSignalBrightness(signal.getBoolean("Brightness"),signal.getInteger("Offset"));}
            light.configure(primary, number(values, LIGHT_LEVEL, light.getConfiguredLightLevel()),
                    flag(values, JOIN, light.isJoin()),
                    channels(values,light),
                    number(values, WALL_TEXTURE, light.getHousingTexture()), trigger);
            if (values.hasKey(ACTIVE, 1)) light.setOn(values.getBoolean(ACTIVE));
            applicable = values.hasKey(TEXTURE_LAYOUT) || values.hasKey(SLAB_TILE_SIDES) || values.hasKey(SMALL_INPUT) || values.hasKey(LIGHT_FACE_TEXTURE) || values.hasKey(LIGHT_OFF_FACE_TEXTURE) || values.hasKey(JOIN) || values.hasKey(CHANNEL)
                    || values.hasKey(TRIGGER) || values.hasKey(WALL_TEXTURE)
                    || values.hasKey(LIGHT_LEVEL) || values.hasKey(SIGNAL_SETTINGS) || values.hasKey(ACTIVE)
                    || "light".equals(values.getString(PRIMARY_KIND));
        } else if (tile instanceof TileEntityProgrammableTrigger) {
            TileEntityProgrammableTrigger trigger = (TileEntityProgrammableTrigger) tile;
            if(values.hasKey(SIGNAL_SETTINGS,10)||values.hasKey(WALL_TEXTURE)||values.hasKey(TRIGGER_ON_TEXTURE)||values.hasKey(CHANNEL)){
                NBTTagCompound signal=values.getCompoundTag(SIGNAL_SETTINGS);int[] modes=new int[4],speeds=new int[4];
                for(int i=0;i<4;i++){modes[i]=trigger.getArtworkMode(i);speeds[i]=trigger.getArtworkSpeed(i);}
                if(signal.hasKey("Modes",11))modes=signal.getIntArray("Modes");if(signal.hasKey("Speeds",11))speeds=signal.getIntArray("Speeds");
                if(!trigger.configureArtwork(number(values,WALL_TEXTURE,trigger.getHousingTexture()),number(values,TRIGGER_ON_TEXTURE,trigger.getOnTexture()),
                        flag(signal,"States",trigger.isLevelStates()),number(signal,"Exact",trigger.getExactLevel()),number(signal,"Low",trigger.getLowTexture()),number(signal,"Medium",trigger.getMediumTexture()),channels(values,trigger),modes,speeds,flag(signal,"FrontOnly",trigger.isFrontOnly()),number(signal,"Sides",trigger.getSidesTexture())))return false;
                applicable=true;
            }
        } else if (tile instanceof TileEntityAnimatedScreenSelector) {
            TileEntityAnimatedScreenSelector screen = (TileEntityAnimatedScreenSelector) tile;
            long before=screen.getSettingsRevision();
            if(block==ModBlocks.PROGRAMMABLE_STAIRS&&(values.hasKey(STAIR_TREAD,3)||values.hasKey(STAIR_ROLL,3))){screen.setStairGeometry(number(values,STAIR_TREAD,screen.stairTread()),number(values,STAIR_ROLL,screen.stairRoll()));applicable=true;}
            if (values.hasKey(WALL_TEXTURE, 3)) {
                screen.setHousingTexture(values.getInteger(WALL_TEXTURE));
                applicable = true;
            }
            if(TileEntityAnimatedScreenSelector.supportsSideTexture(block) && values.hasKey(SIDE_TEXTURE,3)){screen.setSideTexture(values.getInteger(SIDE_TEXTURE));applicable=true;}
            if ((block == ModBlocks.PROGRAMMABLE_STORAGE || block == ModBlocks.PROGRAMMABLE_BLOCK || block == ModBlocks.PROGRAMMABLE_SLAB || block == ModBlocks.PROGRAMMABLE_STAIRS)
                    && values.hasKey(FACE_TEXTURES, 10)) {
                NBTTagCompound faces = values.getCompoundTag(FACE_TEXTURES);
                boolean enabled = faces.getBoolean("enabled");
                screen.setFaceTextures(new com.vandorlabs.tiles.FaceTextures(enabled,
                        enabled || faces.hasKey("choices",11) ? faces.getIntArray("choices") : screen.getFaceTextures().choices()));
                applicable = true;
            }
            if (isDisplay(block)) {
                if(values.hasKey("display_activation",10)){screen.activation.read(values.getCompoundTag("display_activation"));applicable=true;}
                if(values.hasKey(PRIMARY_SURFACE,3)){screen.setSurfaceTexture(0,values.getInteger(PRIMARY_SURFACE));applicable=true;}
                if(values.hasKey(SECONDARY_SURFACE,3)){screen.setSurfaceTexture(1,values.getInteger(SECONDARY_SURFACE));applicable=true;}
                if ("screen".equals(values.getString(PRIMARY_KIND))
                        && values.hasKey(PRIMARY_TEXTURE, 8)
                        && validScreen(values.getString(PRIMARY_TEXTURE))) {
                    screen.setSelectedScreen(values.getString(PRIMARY_TEXTURE));
                    applicable = true;
                }
                int trigger = number(values, TRIGGER, -1);
                if (trigger == SpaceDoorData.TRIGGER_DISABLED
                        || trigger == SpaceDoorData.TRIGGER_REDSTONE_ON || trigger == SpaceDoorData.TRIGGER_REDSTONE_OFF) {
                    screen.setRedstoneEnabled(trigger != SpaceDoorData.TRIGGER_DISABLED);
                    screen.setRedstoneInverted(trigger == SpaceDoorData.TRIGGER_REDSTONE_OFF);
                    applicable = true;
                }
                if (values.hasKey(DISPLAY_MODE, 3)) {
                    screen.setDisplayMode(values.getInteger(DISPLAY_MODE)); applicable = true;
                }
                if (values.hasKey(ANIMATION_SPEED, 3)) {
                    screen.setAnimationSpeedIndex(values.getInteger(ANIMATION_SPEED)); applicable = true;
                }
                if (values.hasKey(FRAMED, 1)) {
                    screen.setFramed(values.getBoolean(FRAMED)); applicable = true;
                }
                if (values.hasKey(INPUT_PANEL, 8)) {
                    screen.setInputPanel(values.getString(INPUT_PANEL)); applicable = true;
                }
                if (values.hasKey(SECONDARY_INPUT_PANEL, 8)) {
                    screen.setSecondaryInputPanel(values.getString(SECONDARY_INPUT_PANEL)); applicable = true;
                }
                if(block==ModBlocks.PROGRAMMABLE_DIAGONAL_SCREEN&&values.hasKey(TileEntityAnimatedScreenSelector.SHALLOW_DIAGONAL,1)){
                    screen.setShallowDiagonalScreen(values.getBoolean(TileEntityAnimatedScreenSelector.SHALLOW_DIAGONAL));applicable=true;
                }
                if (values.hasKey(SMALL_INPUT, 1)) {
                    screen.setSmallInput(values.getBoolean(SMALL_INPUT)); applicable = true;
                }
                if (values.hasKey(WALL_POSITION, 3)) {
                    screen.setWallPosition(values.getInteger(WALL_POSITION)); applicable = true;
                }
            }
            if ((block instanceof BlockProgrammableBlock || block instanceof BlockProgrammableWall || block instanceof BlockProgrammableSlab || block instanceof com.vandorlabs.blocks.BlockProgrammableStairs || isDisplay(block)) && (values.hasKey(SLAB_TILE_SIDES, 1) || values.hasKey(TEXTURE_LAYOUT,3))) {
                if(values.hasKey(TEXTURE_LAYOUT,3)){if(isDisplay(block))screen.setSurfaceTextureLayout(values.getInteger(TEXTURE_LAYOUT));else screen.setMainTextureLayout(values.getInteger(TEXTURE_LAYOUT));}else if(isDisplay(block))screen.setSurfaceTileSides(values.getBoolean(SLAB_TILE_SIDES));else screen.setSlabTileSides(values.getBoolean(SLAB_TILE_SIDES)); applicable = true;
            }
            if (block instanceof BlockProgrammableWall
                    && ((BlockProgrammableWall) block).isDiagonalShape()
                    && values.hasKey(DIAGONAL_FULL_WIDTH, 1) && !values.hasKey(DIAGONAL_GEOMETRY,10)) {
                screen.setDiagonalFullWidth(values.getBoolean(DIAGONAL_FULL_WIDTH));
                applicable = true;
            }
            if (block instanceof BlockProgrammableWall && ((BlockProgrammableWall)block).isDiagonalShape()
                    && values.hasKey(DIAGONAL_GEOMETRY,10)) {
                NBTTagCompound geometry=values.getCompoundTag(DIAGONAL_GEOMETRY);
                if(geometry.hasKey("join",3))screen.setDiagonalJoin(geometry.getInteger("join"));
                int mode=Math.max(0,Math.min(2,geometry.getInteger("mode")));
                screen.setDiagonalGeometry(mode,
                        isPorthole(block)?0:geometry.getInteger("fill"));
                applicable=true;
            }
            if (isPorthole(block) || block instanceof com.vandorlabs.blocks.BlockProgrammableDiagonalGlass) {
                if (values.hasKey(JOIN, 1)) {
                    screen.setJoinPortholes(values.getBoolean(JOIN)); applicable = true;
                }
                if (values.hasKey(PORTHOLE_SHAPE, 3)) {
                    screen.setPortholeShape(values.getInteger(PORTHOLE_SHAPE)); applicable = true;
                }
                if (values.hasKey(GLASS_SHADE, 3)) {
                    screen.setGlassShade(values.getInteger(GLASS_SHADE)); applicable = true;
                }
            }
            if((isPorthole(block) || block instanceof com.vandorlabs.blocks.BlockProgrammableDiagonalGlass) && (values.hasKey(GLASS_TINT,3)||values.hasKey(FRAMED,1))) {
                screen.setGlassAppearance(values.hasKey(GLASS_TINT,3)?values.getInteger(GLASS_TINT):screen.getGlassTint(),
                        values.hasKey(FRAMED,1)?values.getBoolean(FRAMED):screen.isGlassFramed());applicable=true;
            }
            if(isPorthole(block) || block instanceof com.vandorlabs.blocks.BlockProgrammableDiagonalGlass){
                if(values.hasKey(GLASS_MATERIAL,3)){screen.setGlassMaterial(values.getInteger(GLASS_MATERIAL));applicable=true;}
                if(values.hasKey(GLASS_LAYOUT,10)){NBTTagCompound layout=values.getCompoundTag(GLASS_LAYOUT);screen.glassPlayback.apply(layout);screen.setGlassLayout(layout.hasKey("Stretch",1)?layout.getBoolean("Stretch"):screen.isGlassStretch(),layout.hasKey("TextureJoin",1)?layout.getBoolean("TextureJoin"):screen.isGlassTextureJoin());if(layout.hasKey("Mode",3))screen.setGlassTextureLayout(layout.getInteger("Mode"));applicable=true;}
            }
            if (applicable && world != null && screen.getSettingsRevision()!=before) {
                net.minecraft.block.state.IBlockState state = world.getBlockState(pos);
                world.notifyBlockUpdate(pos, state, state, 3);
                world.checkLightFor(net.minecraft.world.EnumSkyBlock.BLOCK, pos);
            }
        } else if (tile instanceof TileEntityProgrammableGlass) {
            TileEntityProgrammableGlass glass = (TileEntityProgrammableGlass) tile;
            if(values.hasKey(GLASS_MATERIAL,3)){glass.setMaterial(values.getInteger(GLASS_MATERIAL));applicable=true;}
            if(values.hasKey(GLASS_LAYOUT,10) && values.getCompoundTag(GLASS_LAYOUT).hasKey("Stretch",1)){NBTTagCompound layout=values.getCompoundTag(GLASS_LAYOUT);glass.glassPlayback.apply(layout);glass.setTextureLayout(layout.hasKey("Mode",3)?layout.getInteger("Mode"):layout.getBoolean("Stretch")?0:1);applicable=true;}
            if (values.hasKey(JOIN, 1)) {
                glass.setJoin(values.getBoolean(JOIN)); applicable = true;
            }
            if (values.hasKey(GLASS_SHADE, 3)) {
                glass.setShade(values.getInteger(GLASS_SHADE)); applicable = true;
            }
            if(values.hasKey(GLASS_TINT,3)||values.hasKey(FRAMED,1)) {
                glass.setAppearance(values.hasKey(GLASS_TINT,3)?values.getInteger(GLASS_TINT):glass.getTint(),
                        values.hasKey(FRAMED,1)?values.getBoolean(FRAMED):glass.isFramed());applicable=true;
            }
            if (values.hasKey(GLASS_SIZE, 3)) {
                glass.setSize(values.getInteger(GLASS_SIZE)); applicable = true;
            }
        } else if (tile instanceof TileEntitySpaceDoor) {
            TileEntitySpaceDoor door = (TileEntitySpaceDoor) tile;
            if(values.hasKey(DOOR_GLASS,10)){door.setGlassAppearance(com.vandorlabs.tiles.DoorGlassAppearance.read(values.getCompoundTag(DOOR_GLASS)));applicable=true;}
            if(values.hasKey(DOOR_TILE_TEXTURE,1)){door.setTileTexture(values.getBoolean(DOOR_TILE_TEXTURE));applicable=true;}if(values.hasKey(DOOR_TEXTURE_LAYOUT,3)){door.setTextureLayout(values.getInteger(DOOR_TEXTURE_LAYOUT));applicable=true;}
            if(values.hasKey(DOOR_FACE_TEXTURE,3)){door.setFaceTexture(values.getInteger(DOOR_FACE_TEXTURE));applicable=true;}
            if(values.hasKey(DOOR_SECURITY,10)){NBTTagCompound security=values.getCompoundTag(DOOR_SECURITY);door.configureSecurity(security.getInteger("Mode"),security.getInteger("Allowed"));applicable=true;}
            int trigger = number(values, TRIGGER, door.getTrigger());
            if (!SpaceDoorData.validTrigger(trigger)) trigger = door.getTrigger();
            if (values.hasKey(TRIGGER) || values.hasKey(DOOR_DESIGN)
                    || values.hasKey(DOOR_DETAIL) || values.hasKey(FRAMED)
                    || values.hasKey(DOOR_SLIDE_DIRECTION) || values.hasKey(DOOR_MIDDLE)
                    || values.hasKey(DOOR_SLIDING) || values.hasKey(DOOR_HINGES)
                    || values.hasKey(DOOR_PANEL) || values.hasKey(DOOR_DEPTH)) {
                door.configure(number(values, DOOR_DESIGN, door.getDesign()),
                        number(values, DOOR_DETAIL, door.getDetail()),
                        flag(values, FRAMED, door.isFramed()),
                        number(values, DOOR_SLIDE_DIRECTION, door.getSlideDirection()),
                        flag(values, DOOR_MIDDLE, door.isMiddle()),
                        flag(values, DOOR_SLIDING, door.isSliding()),
                        flag(values, DOOR_HINGES, door.hasHinges()), trigger,
                        values.hasKey(DOOR_PANEL,3)?values.getInteger(DOOR_PANEL)>0:flag(values, DOOR_PANEL, door.hasPanel()));
                if (values.hasKey(DOOR_DEPTH, 3))
                    door.setPlacementDepth(values.getInteger(DOOR_DEPTH));
                if(values.hasKey(DOOR_PANEL,3))door.setPanelMode(values.getInteger(DOOR_PANEL));
                applicable = true;
            }
            if (values.hasKey(DOOR_DIAGONAL_FRAME, 1)) {
                door.setDiagonalFrame(values.getBoolean(DOOR_DIAGONAL_FRAME));
                applicable = true;
            }
        } else if (tile instanceof TileEntityProgrammableChair) {
            TileEntityProgrammableChair chair = (TileEntityProgrammableChair) tile;
            if (chair instanceof com.vandorlabs.tiles.TileEntityConnectedSeat && values.hasKey(JOIN,1)) {
                ((com.vandorlabs.tiles.TileEntityConnectedSeat)chair).setJoin(values.getBoolean(JOIN));applicable=true;
            }
            if (!(chair instanceof com.vandorlabs.tiles.TileEntityConnectedSeat) && values.hasKey(CHAIR_STYLE, 3)) {
                chair.setStyle(values.getInteger(CHAIR_STYLE)); applicable = true;
            }
            if(!(chair instanceof com.vandorlabs.tiles.TileEntityConnectedSeat)&&values.hasKey(CHAIR_ANGLE,3)){chair.setAngle(values.getInteger(CHAIR_ANGLE));applicable=true;}
            if (values.hasKey(CHAIR_HEIGHT, 3)) {
                chair.setHeight(values.getInteger(CHAIR_HEIGHT)); applicable = true;
            }
        } else if (tile instanceof TileEntityRedstoneChannel) {
            TileEntityRedstoneChannel switchTile = (TileEntityRedstoneChannel) tile;
            if(switchTile instanceof com.vandorlabs.tiles.TileEntityWirelessRedstone&&values.hasKey(SIGNAL_SETTINGS,10)){NBTTagCompound settings=values.getCompoundTag(SIGNAL_SETTINGS);if(settings.hasKey("WirelessAnalog")){((com.vandorlabs.tiles.TileEntityWirelessRedstone)switchTile).configure(settings.getBoolean("WirelessAnalog"),settings.getInteger("WirelessOn"),settings.getInteger("WirelessOff"));applicable=true;}}
            if(switchTile instanceof com.vandorlabs.tiles.TileEntitySignalControl){
                com.vandorlabs.tiles.TileEntitySignalControl control=(com.vandorlabs.tiles.TileEntitySignalControl)switchTile;
                if(values.hasKey(SIGNAL_SETTINGS,10)){NBTTagCompound signal=values.getCompoundTag(SIGNAL_SETTINGS);control.configureLimits(signal.getInteger("LowLimit"),signal.getInteger("HighLimit"));if(signal.hasKey("BaseHeight"))control.readMount(signal);applicable=true;}
                if(values.hasKey(ACTIVE,3)){control.setStep(values.getInteger(ACTIVE));applicable=true;}
            }
            if(!(switchTile instanceof com.vandorlabs.tiles.TileEntitySignalControl) && world!=null && com.vandorlabs.blocks.MountedControlGeometry.supports(world.getBlockState(pos).getBlock()) && values.hasKey(SIGNAL_SETTINGS,10)){
                NBTTagCompound settings=values.getCompoundTag(SIGNAL_SETTINGS);switchTile.readMount(settings);
                if(world.getBlockState(pos).getBlock() instanceof com.vandorlabs.blocks.BlockIndustrialLever && settings.hasKey("PowerLeverSize",3))switchTile.setPowerLeverSize(settings.getInteger("PowerLeverSize"));applicable=true;
            }
            if (values.hasKey(ACTIVE, 1)) {
                switchTile.setLocalOn(values.getBoolean(ACTIVE)); applicable = true;
            }
            if (values.hasKey(SWITCH_ROTATION, 3)) {
                switchTile.setMountRotation(values.getInteger(SWITCH_ROTATION)); applicable = true;
            }
        } else if (tile instanceof com.vandorlabs.tiles.TileEntityLandingGear) {
            com.vandorlabs.tiles.TileEntityLandingGear gear=(com.vandorlabs.tiles.TileEntityLandingGear)tile;
            if(values.hasKey(GEAR_SIZE)||values.hasKey(GEAR_LENGTH)||values.hasKey(GEAR_MODE)) {
                int size=number(values,GEAR_SIZE,gear.getSize()),length=number(values,GEAR_LENGTH,gear.getExtensionPixels()),mode=number(values,GEAR_MODE,gear.getMode());
                if(world!=null){if(!gear.configure(mode,channels(values,gear),length,size))return false;applicable=true;}
                else if(size>=0&&size<=4&&length>=0&&length<=64&&length%8==0&&mode>=0&&mode<=2) {
                    NBTTagCompound tag=gear.writeToNBT(new NBTTagCompound());
                    tag.setInteger("GearSize",size);tag.setInteger("ExtensionPixels",length);tag.setInteger("RedstoneMode",mode);
                    gear.readFromNBT(tag);applicable=true;
                }
            }
        } else if (tile instanceof TileEntityRampController && player != null) {
            TileEntityRampController ramp = (TileEntityRampController) tile;
            if (values.hasKey(RAMP_VERTICAL_LAYOUT) || values.hasKey("MoatMode") || values.hasKey(RAMP_ESCALATOR) || values.hasKey(RAMP_START) || values.hasKey(RAMP_END)
                    || values.hasKey(RAMP_START_HALF) || values.hasKey(RAMP_END_HALF)
                    || values.hasKey(RAMP_INTERPOLATION) || values.hasKey(RAMP_TREAD_PIXELS) || values.hasKey(RAMP_SPEED)
                    || values.hasKey(RAMP_LIFT) || values.hasKey(RAMP_EXTEND)
                    || values.hasKey(RAMP_DIRECTION) || values.hasKey(RAMP_TRAVEL) || values.hasKey(RAMP_MATCH_TEXTURES)
                    || (values.hasKey(TRIGGER, 3)
                    && (values.getInteger(TRIGGER) == SpaceDoorData.TRIGGER_REDSTONE_ON
                    || values.getInteger(TRIGGER) == SpaceDoorData.TRIGGER_REDSTONE_OFF))) {
                EnumFacing direction = EnumFacing.getFront(number(values,
                        RAMP_DIRECTION, ramp.rampDirection().getIndex()));
                int trigger = number(values, TRIGGER, ramp.activateOnPower
                        ? SpaceDoorData.TRIGGER_REDSTONE_ON : SpaceDoorData.TRIGGER_REDSTONE_OFF);
                applicable = ramp.configureHalfOffsets(player,
                        number(values, RAMP_START_HALF,
                                number(values, RAMP_START, ramp.startOffset)*2),
                        number(values, RAMP_END_HALF,
                                number(values, RAMP_END, ramp.endOffset())*2),
                        number(values, RAMP_TREAD_PIXELS, ramp.treadPixels),
                        trigger == SpaceDoorData.TRIGGER_REDSTONE_ON,
                        number(values, RAMP_SPEED, ramp.speed) == 2,
                        flag(values, RAMP_LIFT, ramp.elevator), direction,
                        number(values, RAMP_TRAVEL, ramp.travelAxis),
                        flag(values, RAMP_EXTEND, ramp.extendSegments),
                        number(values, RAMP_SPEED, ramp.speed),
                        flag(values, RAMP_MATCH_TEXTURES, ramp.matchTextures),
                        player.getHeldItemMainhand().getItem() == ModItems.DUPLIFIER
                                && DuplifierApplyOptions.connected(player.getHeldItemMainhand()),
                        number(values,RAMP_INTERPOLATION,ramp.interpolation),number(values,RAMP_ESCALATOR,ramp.escalator),flag(values,"MoatMode",ramp.moat),flag(values,RAMP_VERTICAL_LAYOUT,ramp.verticalLayout));
            }
        }
        if(tile instanceof TileEntityAnimatedScreenSelector && com.vandorlabs.blocks.RedstoneScreenInteractions.supports(block) && values.hasKey(REDSTONE_ROWS,10))
            applicable|=((TileEntityAnimatedScreenSelector)tile).applyRedstoneConfiguration(values.getCompoundTag(REDSTONE_ROWS));
        if (tile instanceof RedstoneChannelMember && (!(tile instanceof com.vandorlabs.tiles.TileEntityPilotSeat) || tile instanceof com.vandorlabs.tiles.TileEntityVehicleController) && values.hasKey(CHANNEL)) {
            ChannelList before=((RedstoneChannelMember)tile).getRedstoneChannels();
            ((RedstoneChannelMember) tile).setRedstoneChannels(channels(values,(RedstoneChannelMember)tile));
            if (world != null && tile instanceof TileEntityAnimatedScreenSelector
                    && !before.equals(((RedstoneChannelMember)tile).getRedstoneChannels())) {
                net.minecraft.block.state.IBlockState state = world.getBlockState(pos);
                world.notifyBlockUpdate(pos, state, state, 3);
            }
            applicable = true;
        }
        com.vandorlabs.tiles.FrameAppearance appearance=com.vandorlabs.tiles.FrameAppearance.of(tile);
        if(appearance!=null&&values.hasKey("FrameAppearance",10)){
            com.vandorlabs.tiles.FrameAppearance desired=new com.vandorlabs.tiles.FrameAppearance();desired.read(values.getCompoundTag("FrameAppearance"));
            if(com.vandorlabs.tiles.FrameAppearance.displayBlock(block))desired.artworkVersion=1;
            NBTTagCompound before=new NBTTagCompound(),after=new NBTTagCompound();appearance.write(before);desired.write(after);applicable=true;
            if(!before.equals(after)){appearance.read(after);if(tile instanceof TileEntityAnimatedScreenSelector)((TileEntityAnimatedScreenSelector)tile).refreshSplitRows();com.vandorlabs.tiles.GlassMaterials.changed();tile.markDirty();
                if(world!=null){net.minecraft.block.state.IBlockState actual=world.getBlockState(pos);world.notifyBlockUpdate(pos,actual,actual,3);world.checkLight(pos);}}

        }
        if(transmissionChannels!=null&&tile instanceof RedstoneChannelMember&&com.vandorlabs.redstone.TransmitterSlots.supported((RedstoneChannelMember)tile)){
            com.vandorlabs.redstone.TransmitterSlots.configure((RedstoneChannelMember)tile,transmissionChannels,transmission.getInteger("Range"),transmission.getBoolean("Local"));applicable=true;
        }
        return applicable;
    }

}
