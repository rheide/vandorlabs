package com.vandorlabs.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Inspect the completed Anvil record after Forge and other mods have contributed their save data. */
public final class OrbitStorageTransformer implements IClassTransformer {
    public byte[] transform(String original,String name,byte[] bytes){
        if(bytes==null||!"net.minecraft.world.chunk.storage.AnvilChunkLoader".equals(name))return bytes;
        ClassNode node=new ClassNode();
        new ClassReader(bytes).accept(node,0);
        for(MethodNode m:node.methods){
            if(!m.desc.equals("(Lnet/minecraft/world/World;Lnet/minecraft/world/chunk/Chunk;)V"))continue;
            for(AbstractInsnNode ins:m.instructions.toArray()){
                if(!(ins instanceof MethodInsnNode))continue;
                MethodInsnNode call=(MethodInsnNode)ins;
                if(!call.name.equals("addChunkToPending")&&!call.name.equals("func_75824_a"))continue;
                // At this call the stack holds loader, ChunkPos, record. Recover the actual local slots
                // from the producing instructions rather than depending on the compiler's NBT slot numbering.
                AbstractInsnNode record=ins.getPrevious(),posGetter=record.getPrevious();
                AbstractInsnNode chunk=posGetter.getPrevious(),loader=chunk.getPrevious();
                if(!(record instanceof VarInsnNode)||!(chunk instanceof VarInsnNode)||loader.getOpcode()!=Opcodes.ALOAD)
                    throw new IllegalStateException("Unrecognized Anvil save queue call");
                AbstractInsnNode end=m.instructions.getLast();
                while(end!=null && end.getOpcode()!=Opcodes.RETURN)end=end.getPrevious();
                LabelNode done=new LabelNode();
                m.instructions.insertBefore(end,done);
                InsnList guard=new InsnList();
                guard.add(new VarInsnNode(Opcodes.ALOAD,((VarInsnNode)chunk).var));
                guard.add(new VarInsnNode(Opcodes.ALOAD,((VarInsnNode)record).var));
                guard.add(new MethodInsnNode(Opcodes.INVOKESTATIC,"com/vandorlabs/orbit/OrbitStorage","omit","(Lnet/minecraft/world/chunk/Chunk;Lnet/minecraft/nbt/NBTTagCompound;)Z",false));
                guard.add(new JumpInsnNode(Opcodes.IFNE,done));
                m.instructions.insertBefore(loader,guard);
                ClassWriter writer=new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                return writer.toByteArray();
            }
        }
        throw new IllegalStateException("Missing Anvil chunk publication");
    }
}
