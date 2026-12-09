package com.vandorlabs.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Keep vanilla outOfWorld dispatch (including subclass overrides) outside orbit. */
public final class OrbitVoidTransformer implements IClassTransformer {
    public byte[] transform(String original, String name, byte[] bytes) {
        if (!"net.minecraft.entity.Entity".equals(name) || bytes == null) return bytes;
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (!method.name.equals("onEntityUpdate") && !method.name.equals("func_70030_z")) continue;
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (!(insn instanceof LdcInsnNode) || !Double.valueOf(-64).equals(((LdcInsnNode)insn).cst)) continue;
                method.instructions.insertBefore(insn, new VarInsnNode(Opcodes.ALOAD, 0));
                method.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC,
                    "com/vandorlabs/orbit/OrbitProvider", "voidFloor", "(Lnet/minecraft/entity/Entity;)D", false));
                ClassWriter writer = new ClassWriter(0);
                node.accept(writer);
                return writer.toByteArray();
            }
        }
        throw new IllegalStateException("Missing Forge entity void boundary");
    }
}
