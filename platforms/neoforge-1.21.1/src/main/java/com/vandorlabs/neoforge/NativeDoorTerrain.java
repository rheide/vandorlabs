package com.vandorlabs.neoforge;

import com.vandorlabs.neoforge.client.NativeSectionUpload;
import com.vandorlabs.neoforge.door.NativeProgrammableDoorEntity;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;

/** Only installed resting doors wholly contained by their section hand their opaque mesh to terrain. */
final class NativeDoorTerrain extends BakedModelWrapper<BakedModel> {
    private static final class Handoff {
        NativeProgrammableDoorEntity.Visual source;
        Layers mesh;
        NativeSectionUpload upload;
        boolean removing,visible;
        long bytes;
        void close(){if(upload!=null)upload.close();upload=null;}
    }
    private static final Map<NativeProgrammableDoorEntity,Handoff> owners=new LinkedHashMap<>();
    private static long retained;
    private static final long BUDGET=32L*1024*1024;
    private static long tick=Long.MIN_VALUE;
    NativeDoorTerrain(BakedModel parent){super(parent);}
    record Layers(List<BakedQuad> body,List<BakedQuad> glass) {
        Layers {
            body=List.copyOf(body);
            glass=List.copyOf(glass);
        }
        boolean fits(BlockPos pos) {
            return contained(pos,body) && (glass.isEmpty() || contained(pos,glass));
        }
        int size(){return body.size()+glass.size();}
    }
    record Snapshot(NativeProgrammableDoorEntity.Visual source,Layers mesh){}

    @Override public ChunkRenderTypeSet getRenderTypes(BlockState state,RandomSource random,ModelData data){
        var parent=super.getRenderTypes(state,random,data);
        var snapshot=snapshot(data);
        if(snapshot==null)return parent;
        var layers=snapshot.mesh.glass.isEmpty()?ChunkRenderTypeSet.of(RenderType.cutout())
                :ChunkRenderTypeSet.of(RenderType.cutout(),RenderType.translucent());
        return ChunkRenderTypeSet.union(parent,layers);
    }
    @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource random,ModelData data,RenderType layer){
        var base=super.getQuads(state,side,random,data,layer);
        var snapshot=snapshot(data);
        if(side!=null||snapshot==null)return base;
        var mesh=snapshot.mesh;
        if(layer==RenderType.cutout())return append(base,mesh.body);
        if(layer==RenderType.translucent())return append(base,mesh.glass);
        return layer==null?append(append(base,mesh.body),mesh.glass):base;
    }
    private static List<BakedQuad> append(List<BakedQuad> first,List<BakedQuad> second){
        if(first.isEmpty())return second;
        if(second.isEmpty())return first;
        var all=new ArrayList<BakedQuad>(first.size()+second.size());
        all.addAll(first);all.addAll(second);
        return all;
    }
    static boolean animationTarget(NativeProgrammableDoorEntity tile,NativeProgrammableDoorEntity.Visual visual,boolean requested){
        var hand=owners.get(tile);
        if(hand!=null&&hand.visible&&hand.source!=visual&&(!hand.removing||!hand.upload.uploaded()))
            return hand.source.state().getValue(com.vandorlabs.neoforge.door.NativeProgrammableDoorBlock.OPEN);
        return requested;
    }
    static boolean visible(NativeProgrammableDoorEntity tile){
        var hand=owners.get(tile);return hand!=null&&hand.visible&&!hand.removing;
    }
    private static Snapshot snapshot(ModelData data){
        return data.get(NativeProgrammableDoorEntity.TERRAIN) instanceof Snapshot value && data.get(NativeProgrammableDoorEntity.VISUAL)==value.source?value:null;
    }
    static boolean contained(BlockPos pos,List<BakedQuad> quads){
        int x=pos.getX()&15,y=pos.getY()&15,z=pos.getZ()&15;
        for(var quad:quads){int[] v=quad.getVertices();for(int i=0;i<v.length;i+=8){
            double px=x+Float.intBitsToFloat(v[i]),py=y+Float.intBitsToFloat(v[i+1]),pz=z+Float.intBitsToFloat(v[i+2]);
            if(px<-.000001||px>16.000001||py<-.000001||py>16.000001||pz<-.000001||pz>16.000001)return false;
        }}
        return !quads.isEmpty();
    }
    static void retire(NativeProgrammableDoorEntity tile) {
        var hand=owners.remove(tile);
        if(hand!=null){
            retained-=hand.bytes;
            hand.close();
            tile.terrain(null);
        }
    }
    static void clear(){
        for(var entry:owners.entrySet()){entry.getValue().close();entry.getKey().terrain(null);}
        owners.clear();retained=0;tick=Long.MIN_VALUE;
    }
    static boolean covered(NativeProgrammableDoorEntity tile,NativeProgrammableDoorEntity.Visual visual,boolean resting,
                           java.util.function.Supplier<Layers> prepare){
        var world=Minecraft.getInstance().level;
        if(world==null||tile.getLevel()!=world||world.getBlockEntity(tile.getBlockPos())!=tile)return false;
        if(world.getGameTime()!=tick){
            tick=world.getGameTime();
            if(tick%20==0)owners.entrySet().removeIf(e->{
                var t=e.getKey();if(!t.isRemoved()&&t.getLevel()==world)return false;
                retained-=e.getValue().bytes;e.getValue().close();return true;
            });
        }
        var hand=owners.get(tile);
        if(hand!=null&&hand.removing){
            if(!hand.upload.uploaded()){hand.upload.submit();return hand.visible;}
            retained-=hand.bytes;hand.close();owners.remove(tile);hand=null;
        }
        if(hand!=null&&(!resting||hand.source!=visual)){
            if(hand.mesh!=null){
                hand.close();hand.upload=new NativeSectionUpload(tile.getBlockPos());
                hand.removing=true;tile.terrain(null);hand.upload.dirty();
                return hand.visible;
            }
            owners.remove(tile);hand=null;
        }
        if(!resting)return false;
        if(hand==null){
            if(owners.size()>=2048)return false;
            hand=new Handoff();hand.source=visual;owners.put(tile,hand);
            var mesh=prepare.get();
            long bytes=128L+mesh.size()*224L;
            if(bytes>BUDGET-retained||!mesh.fits(tile.getBlockPos()))return false;
            retained+=bytes;hand.bytes=bytes;
            hand.mesh=mesh;hand.upload=new NativeSectionUpload(tile.getBlockPos());
            tile.terrain(new Snapshot(visual,mesh));hand.upload.dirty();
        }
        if(!hand.visible&&hand.upload!=null){
            if(hand.upload.uploaded()){hand.visible=true;hand.close();}
            else hand.upload.submit();
        }
        return hand.visible;
    }
}
