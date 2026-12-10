package com.vandorlabs.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Keep vanilla outOfWorld dispatch (including subclass overrides) outside orbit. */
public final class OrbitVoidTransformer implements IClassTransformer {
    public byte[] transform(String original, String name, byte[] bytes) {
        boolean base="net.minecraft.entity.Entity".equals(name);
        boolean cart="net.minecraft.entity.item.EntityMinecart".equals(name);
        boolean falling="net.minecraft.entity.item.EntityFallingBlock".equals(name);
        if (bytes==null || !(base||cart||falling))return bytes;
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (!(base ? method.name.equals("onEntityUpdate") || method.name.equals("func_70030_z")
                    : method.name.equals("onUpdate") || method.name.equals("func_70071_h_")))continue;
            if(falling){
                int changes=0;
                for(AbstractInsnNode ins:method.instructions.toArray()){
                    if(!(ins instanceof MethodInsnNode))continue;
                    MethodInsnNode call=(MethodInsnNode)ins;
                    if(!call.name.equals("getY")&&!call.name.equals("func_177956_o"))continue;
                    AbstractInsnNode threshold=ins.getNext();
                    if(threshold==null || !(threshold.getOpcode()==Opcodes.ICONST_1 || threshold instanceof IntInsnNode && ((IntInsnNode)threshold).operand==256))continue;
                    InsnList height=new InsnList();
                    height.add(new VarInsnNode(Opcodes.ALOAD,0));
                    height.add(new MethodInsnNode(Opcodes.INVOKESTATIC,"com/vandorlabs/orbit/OrbitProvider","fallingTimeoutHeight","(ILnet/minecraft/entity/Entity;)I",false));
                    method.instructions.insert(ins,height);
                    changes++;
                }
                if(changes!=2)throw new IllegalStateException("Missing falling-block orbit height checks");
                ClassWriter writer=new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);return writer.toByteArray();
            }
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (!(insn instanceof LdcInsnNode) || !Double.valueOf(-64).equals(((LdcInsnNode)insn).cst)) continue;
                method.instructions.insertBefore(insn, new VarInsnNode(Opcodes.ALOAD, 0));
                method.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC,
                    "com/vandorlabs/orbit/OrbitProvider", "voidFloor", "(Lnet/minecraft/entity/Entity;)D", false));
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                return writer.toByteArray();
            }
        }
        throw new IllegalStateException("Missing Forge entity void boundary");
    }
}
