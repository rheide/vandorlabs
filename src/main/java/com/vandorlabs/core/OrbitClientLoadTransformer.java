package com.vandorlabs.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Scope the client's explicit world-load collection to ordinary world changes. */
public final class OrbitClientLoadTransformer implements IClassTransformer {
    @Override public byte[] transform(String original,String target,byte[] bytes){
        if(bytes==null)return null;
        if("net.optifine.shaders.Shaders".equals(target))return shaderPrograms(bytes);
        if(!"net.minecraft.client.Minecraft".equals(target))return bytes;
        ClassNode type=new ClassNode();
        new ClassReader(bytes).accept(type,0);
        for(MethodNode method:type.methods){
            if(!method.desc.equals("(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V"))continue;
            for(AbstractInsnNode instruction:method.instructions.toArray()){
                if(!(instruction instanceof MethodInsnNode))continue;
                MethodInsnNode call=(MethodInsnNode)instruction;
                if(!"java/lang/System".equals(call.owner)||!"gc".equals(call.name)||!"()V".equals(call.desc))continue;
                method.instructions.insertBefore(call,new VarInsnNode(Opcodes.ALOAD,1));
                method.instructions.set(call,new MethodInsnNode(Opcodes.INVOKESTATIC,"com/vandorlabs/client/OrbitView","worldLoadCollection","(Lnet/minecraft/client/multiplayer/WorldClient;)V",false));
                ClassWriter writer=new ClassWriter(ClassWriter.COMPUTE_MAXS);
                type.accept(writer);
                return writer.toByteArray();
            }
        }
        // Some client optimizers already remove this optional collection.
        return bytes;
    }

    // G5 picks a folder twice: once when deciding to recompile, then when loading programs.
    // Apply the same fallback at both sites or keep the optional client completely untouched.
    private static byte[] shaderPrograms(byte[] bytes){
        ClassNode type=new ClassNode();
        new ClassReader(bytes).accept(type,0);
        boolean dimensions=type.fields.stream().anyMatch(f->"shaderPackDimensions".equals(f.name)&&"Ljava/util/List;".equals(f.desc));
        if(!dimensions)return bytes;
        int changed=0;
        for(MethodNode method:type.methods){
            if(!"getDimensionId".equals(method.name)&&!("init".equals(method.name)&&"()V".equals(method.desc)))continue;
            for(AbstractInsnNode node:method.instructions.toArray()){
                if(!(node instanceof MethodInsnNode))continue;
                MethodInsnNode call=(MethodInsnNode)node;
                if(!"()I".equals(call.desc)||!("net/minecraft/world/DimensionType".equals(call.owner)||"ayn".equals(call.owner)))continue;
                if(!("getId".equals(call.name)||"func_186068_a".equals(call.name)||"a".equals(call.name)))continue;
                InsnList select=new InsnList();
                select.add(new FieldInsnNode(Opcodes.GETSTATIC,type.name,"shaderPackDimensions","Ljava/util/List;"));
                select.add(new MethodInsnNode(Opcodes.INVOKESTATIC,"com/vandorlabs/client/OrbitView","shaderDimension","(ILjava/util/List;)I",false));
                method.instructions.insert(call,select);
                changed++;
            }
        }
        if(changed!=2)return bytes;
        ClassWriter writer=new ClassWriter(ClassWriter.COMPUTE_MAXS);
        type.accept(writer);return writer.toByteArray();
    }
}
