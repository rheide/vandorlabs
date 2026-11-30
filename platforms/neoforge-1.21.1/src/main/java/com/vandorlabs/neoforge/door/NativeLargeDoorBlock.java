package com.vandorlabs.neoforge.door;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
/** Nine-part Large Door with shared authenticated controls and contained-fluid geometry. */
public class NativeLargeDoorBlock extends BaseEntityBlock implements SimpleWaterloggedBlock,NativeDoorLinks {
    public static final DirectionProperty FACING=NativeProgrammableDoorBlock.FACING;public static final BooleanProperty OPEN=NativeProgrammableDoorBlock.OPEN,POWERED=NativeProgrammableDoorBlock.POWERED,PAIRED=NativeProgrammableDoorBlock.PAIRED;
    public static final EnumProperty<DoubleBlockHalf> HALF=NativeProgrammableDoorBlock.HALF;public static final EnumProperty<DoorHingeSide> HINGE=NativeProgrammableDoorBlock.HINGE;
    private final Supplier<BlockEntityType<NativeLargeDoorEntity>> entities;private final Supplier<Item> canonical;private final Supplier<net.minecraft.world.inventory.MenuType<NativeDoorMenu>> menus;
    protected NativeLargeDoorBlock(Properties properties,Supplier<BlockEntityType<NativeLargeDoorEntity>> entities,Supplier<Item> canonical){this(properties,entities,()->null,canonical);}
    protected NativeLargeDoorBlock(Properties properties,Supplier<BlockEntityType<NativeLargeDoorEntity>> entities,Supplier<net.minecraft.world.inventory.MenuType<NativeDoorMenu>> menus,Supplier<Item> canonical){super(properties.noOcclusion().dynamicShape().isRedstoneConductor((s,l,p)->false).isSuffocating((s,l,p)->false).isViewBlocking((s,l,p)->false));this.entities=entities;this.canonical=canonical;this.menus=menus;registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH).setValue(OPEN,false).setValue(POWERED,false).setValue(PAIRED,false).setValue(HALF,DoubleBlockHalf.LOWER).setValue(HINGE,DoorHingeSide.LEFT));}
    protected VoxelShape largeShape(Level level,BlockPos pos,boolean collision){
        if(!(level.getBlockEntity(pos) instanceof NativeLargeDoorEntity part))return collision?Shapes.empty():Shapes.block();
        var p=part.largeVisual();
        var shape=p!=null&&p.shared().settings().iris()?part.irisCollisionPart():null;
        if(shape==null){
            if(p==null||p.geometry()==null)return collision?Shapes.empty():Shapes.block();
            shape=p.geometry().part(p.column(),p.row());
        }
        return collision?shape.collisionShape():shape.outlineShape();
    }
    protected void dropOwnedContents(Level level,BlockPos broken,NativeLargeDoorEntity root){var recovery=root.takeCreativeRecoveryDrop();if(!recovery.isEmpty())Block.popResource(level,broken,recovery);for(int side=0;side<2;side++){var token=root.takeCredentialForDrop(side);if(!token.isEmpty())Block.popResource(level,broken,token);}}
    protected void publishPart(Level level,BlockPos pos,BlockState state){level.sendBlockUpdated(pos,state,state,Block.UPDATE_CLIENTS);level.updateNeighborsAt(pos,this);}
    protected boolean stagePart(Level level,BlockPos pos,BlockState state){return level.setBlock(pos,state,Block.UPDATE_KNOWN_SHAPE);}
    protected boolean restorePart(Level level,BlockPos pos,BlockState state){return level.setBlock(pos,state,Block.UPDATE_KNOWN_SHAPE);}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACING,OPEN,POWERED,PAIRED,HALF,HINGE);}
    public static BlockState fromLegacyMetadata(NativeLargeDoorBlock block,int meta){return block.defaultBlockState().setValue(FACING,Direction.from2DDataValue(meta&3)).setValue(OPEN,(meta&4)!=0).setValue(POWERED,(meta&8)!=0);}
    public static int legacyMetadata(BlockState state){return state.getValue(FACING).get2DDataValue()|(state.getValue(OPEN)?4:0)|(state.getValue(POWERED)?8:0);}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new NativeLargeDoorEntity(entities.get(),pos,state);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type){return createTickerHelper(type,entities.get(),(world,pos,current,host)->{if(host.isAnchor()){host.tickDoor();host.tickCredentialReaders();}host.tickWaterGush();});}
    @Override public boolean configurationLinksLoaded(NativeProgrammableDoorEntity root){return root instanceof NativeLargeDoorEntity large&&large.getLevel()!=null&&!large.placementRecovery()&&large.getBlockState().is(this)&&NativeLargeDoorLifecycle.complete(large.getLevel(),large);}
    @Override public NativeProgrammableDoorEntity configurationMate(NativeProgrammableDoorEntity root){return null;}
    @Override public boolean configurationAuthorized(Player player,NativeProgrammableDoorEntity root){return root instanceof NativeLargeDoorEntity large&&large.getLevel()!=null&&NativeLargeDoorLifecycle.authorized(large.getLevel(),large,player);}
    public final boolean openConfiguration(Player player,Level level,BlockPos clicked){var root=NativeLargeDoorLifecycle.root(level,clicked);var menu=menus.get();if(menu==null||root==null||!com.vandorlabs.neoforge.NativeConfigurationAccess.canConfigure(player)||!configurationAuthorized(player,root))return false;if(player instanceof net.minecraft.server.level.ServerPlayer server)server.openMenu(new net.minecraft.world.SimpleMenuProvider((id,inventory,ignored)->new NativeDoorMenu(menu,id,root),getName()),buf->buf.writeBlockPos(root.getBlockPos()));return true;}
    private static double normal(Direction face,double x,double z){return switch(face){case SOUTH->z;case NORTH->1-z;case EAST->x;case WEST->1-x;default->throw new IllegalArgumentException("Large Door facing");};}
    private net.minecraft.world.InteractionResult interact(Level level,BlockPos pos,Player player,net.minecraft.world.InteractionHand hand,BlockHitResult hit){var root=NativeLargeDoorLifecycle.root(level,pos);if(root==null)return net.minecraft.world.InteractionResult.FAIL;var settings=root.settings();var facing=root.getBlockState().getValue(FACING);var location=hit.getLocation();
        var group=NativeLargeDoorJoins.group(root);
        var anchor=group.anchor.getBlockPos();
        double x=location.x-anchor.getX(),y=location.y-anchor.getY(),z=location.z-anchor.getZ();
        double n=root.isHorizontal()?1-y:normal(facing,x,z);
        double row=(root.isHorizontal()?com.vandorlabs.render.LargeDoorMount.row(facing.get2DDataValue(),x,z):y)/group.rows;boolean panel=settings.door().panel&&hit.getDirection()==(settings.door().sliding?facing.getClockWise():facing.getCounterClockWise())&&NativeLargeDoorGeometry.panelContains(settings,n,row);boolean tool=player.getItemInHand(hand).is(com.vandorlabs.neoforge.VandorLabsBootstrap.CONFIGURIZER.get());
        if(settings.securityMode()>0&&!player.isShiftKeyDown()&&!tool){if(level.isClientSide)return net.minecraft.world.InteractionResult.SUCCESS;if(!(player instanceof net.minecraft.server.level.ServerPlayer server))return net.minecraft.world.InteractionResult.FAIL;if(!panel&&!root.holdingCredential(server,hand))return net.minecraft.world.InteractionResult.CONSUME;var door=settings.door();double first=(com.vandorlabs.render.SpaceDoorControlPanel.z0(door.sliding,settings.depth()==2)+1.5)/16+com.vandorlabs.persistence.SpaceDoorData.positionOffset(door.sliding,door.framed,door.hinges,settings.depth());int side=settings.panelMode()==2&&Math.abs(n-first)>Math.abs(n-(1-first))?1:0;return root.interactCredential(side,server,hand)?net.minecraft.world.InteractionResult.CONSUME:net.minecraft.world.InteractionResult.FAIL;}
        if(hand!=net.minecraft.world.InteractionHand.MAIN_HAND)return net.minecraft.world.InteractionResult.FAIL;
        if(tool||player.isCreative()&&(player.isShiftKeyDown()||panel))return openConfiguration(player,level,pos)?net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide):net.minecraft.world.InteractionResult.FAIL;
        if(player.isShiftKeyDown())return net.minecraft.world.InteractionResult.FAIL;if(!level.isClientSide){if(!configurationAuthorized(player,root)||settings.door().trigger==com.vandorlabs.persistence.SpaceDoorData.TRIGGER_DISABLED&&!NativeLargeDoorLifecycle.toggle(level,pos,player))return net.minecraft.world.InteractionResult.FAIL;}return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
    }
    /** Server-side family-neutral ray dispatch keeps the same authenticated block interaction. */
    public final net.minecraft.world.InteractionResult useTarget(Player player,net.minecraft.world.InteractionHand hand,BlockHitResult hit){return interact(player.level(),hit.getBlockPos(),player,hand,hit);}
    @Override protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit){return interact(level,pos,player,net.minecraft.world.InteractionHand.MAIN_HAND,hit);}
    @Override protected net.minecraft.world.ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,Player player,net.minecraft.world.InteractionHand hand,BlockHitResult hit){
        if(stack.getItem() instanceof NativeLargeDoorItem)return net.minecraft.world.ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        return switch(interact(level,pos,player,hand,hit)){case SUCCESS,CONSUME,CONSUME_PARTIAL->net.minecraft.world.ItemInteractionResult.SUCCESS;case FAIL->net.minecraft.world.ItemInteractionResult.FAIL;default->net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;};}
    @Override protected com.mojang.serialization.MapCodec<? extends BaseEntityBlock> codec(){return com.mojang.serialization.MapCodec.unit(this);}
    @Override protected RenderShape getRenderShape(BlockState state){return RenderShape.MODEL;}
    @Override protected VoxelShape getShape(BlockState state,BlockGetter getter,BlockPos pos,CollisionContext context){return getter instanceof Level level?largeShape(level,pos,false):Shapes.empty();}
    @Override protected VoxelShape getCollisionShape(BlockState state, BlockGetter getter, BlockPos pos, CollisionContext context) {
        if (!(getter instanceof Level level)) return Shapes.empty();
        if (com.vandorlabs.neoforge.gear.NativeGearTargets.allowsOpenDoorPassage(level)
                && NativeLargeDoorLifecycle.isOpenPassage(level, pos, state)) return Shapes.empty();
        return largeShape(level, pos, true);
    }
    @Override protected void tick(BlockState state,net.minecraft.server.level.ServerLevel world,BlockPos pos,net.minecraft.util.RandomSource random){
        NativeLargeDoorLifecycle.check(world,pos,this,true);
    }
    @Override protected void neighborChanged(BlockState state,Level level,BlockPos pos,Block changed,BlockPos from,boolean moving){com.vandorlabs.neoforge.fluid.NativeFluidWorld.queueAt(level,pos);NativeLargeDoorLifecycle.neighbor(level,pos,this);}
    @Override public BlockState playerWillDestroy(Level level,BlockPos pos,BlockState state,Player player){if(!level.isClientSide){var root=NativeLargeDoorLifecycle.root(level,pos);if(root!=null){var drop=root.attachOpaqueCredentialRecovery(new ItemStack(canonical.get()));if(level.getBlockEntity(pos) instanceof NativeLargeDoorEntity clicked)clicked.prepareRemovalDrop(player.isCreative()?ItemStack.EMPTY:drop);root.prepareCreativeRecoveryDrop((player.isCreative()||!state.canHarvestBlock(level,pos,player))&&!root.opaqueCredentialRecovery().isEmpty()?drop:ItemStack.EMPTY);}}return super.playerWillDestroy(level,pos,state,player);}
    @Override public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
                                                 boolean harvest, net.minecraft.world.level.material.FluidState fluid) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof NativeLargeDoorEntity part && part.seatedArm() != null)
            return NativeLargeDoorLifecycle.removePart(level, pos, part);
        return super.onDestroyedByPlayer(state, level, pos, player, harvest, fluid);
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        var part = !state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof NativeLargeDoorEntity tile ? tile : null;
        if (!state.is(next.getBlock()) && (part == null || !part.retainedSeatedArm())
                && !com.vandorlabs.neoforge.transfer.NativeTransferHolds.publicationAdmitted(level,pos))
            NativeLargeDoorLifecycle.removed(level, pos, state, this);
        super.onRemove(state, level, pos, next, moving);
        if (part != null) NativeLargeDoorLifecycle.restoreDisplaced(level, pos, state, part);
    }
    @Override protected List<ItemStack> getDrops(BlockState state,LootParams.Builder context){var captured=context.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY);if(captured instanceof NativeLargeDoorEntity part){var prepared=part.removalDropCopy();if(!prepared.isEmpty())return List.of(prepared);}NativeLargeDoorEntity root=null;if(captured instanceof NativeLargeDoorEntity part&&NativeLargeDoorLifecycle.loaded(context.getLevel(),part.anchorPos())&&context.getLevel().getBlockEntity(part.anchorPos()) instanceof NativeLargeDoorEntity owner&&owner.isAnchor())root=owner;ItemStack drop=new ItemStack(canonical.get());if(root!=null)root.attachOpaqueCredentialRecovery(drop);return List.of(drop);}
    @Override public ItemStack getCloneItemStack(BlockState state,HitResult hit,LevelReader reader,BlockPos pos,Player player){ItemStack result=new ItemStack(canonical.get());if(reader instanceof Level level){var root=NativeLargeDoorLifecycle.root(level,pos);if(root!=null){var tag=new net.minecraft.nbt.CompoundTag();tag.put("SpaceDoorSettings",root.itemSettings());result.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));}}return result;}
    @Override protected int getLightBlock(BlockState state,BlockGetter level,BlockPos pos){return 0;}
    @Override protected boolean propagatesSkylightDown(BlockState state,BlockGetter level,BlockPos pos){return true;}
    @Override protected float getShadeBrightness(BlockState state,BlockGetter level,BlockPos pos){return 1;}
    @Override protected VoxelShape getOcclusionShape(BlockState state,BlockGetter level,BlockPos pos){return Shapes.empty();}
    @Override public boolean hasDynamicLightEmission(BlockState state){return true;}
    @Override public int getLightEmission(BlockState state,BlockGetter level,BlockPos pos){return com.vandorlabs.neoforge.fluid.NativeFluidWorld.light(level,pos);}
    @Override public boolean canPlaceLiquid(Player player,BlockGetter level,BlockPos pos,BlockState state,net.minecraft.world.level.material.Fluid fluid){return com.vandorlabs.neoforge.fluid.NativeFluidWorld.canPlaceLiquid(level,pos,fluid);}
    @Override public boolean placeLiquid(LevelAccessor level,BlockPos pos,BlockState state,net.minecraft.world.level.material.FluidState fluid){return com.vandorlabs.neoforge.fluid.NativeFluidWorld.placeLiquid(level,pos,fluid);}
    @Override public ItemStack pickupBlock(Player player,LevelAccessor level,BlockPos pos,BlockState state){return com.vandorlabs.neoforge.fluid.NativeFluidWorld.pickupBlock(level,pos);}

}
