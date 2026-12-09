package com.vandorlabs.core;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Replace only the gravity decision in movement. Other uses of NoGravity include armor stand collision. */
public final class OrbitGravityTransformer implements IClassTransformer {
    private static final Set<String> TYPES = new HashSet<>(Arrays.asList(
            "net.minecraft.entity.EntityLivingBase", "net.minecraft.entity.projectile.EntityArrow",
            "net.minecraft.entity.projectile.EntityThrowable", "net.minecraft.entity.item.EntityItem",
            "net.minecraft.entity.item.EntityXPOrb", "net.minecraft.entity.item.EntityTNTPrimed",
            "net.minecraft.entity.item.EntityMinecart", "net.minecraft.entity.item.EntityFallingBlock",
            "net.minecraft.entity.item.EntityBoat"));

    public byte[] transform(String original,String name,byte[] bytes) {
        if (bytes == null || !TYPES.contains(name)) return bytes;
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node,0);
        int changed = 0;
        for (MethodNode method : node.methods) {
            if (!(method.name.equals("onUpdate") || method.name.equals("func_70071_h_")
                    || method.name.equals("travel") || method.name.equals("func_191986_a")
                    || method.name.equals("updateMotion") || method.name.equals("func_184450_w"))) continue;
            for (AbstractInsnNode instruction : method.instructions.toArray()) {
                if (!(instruction instanceof MethodInsnNode)) continue;
                MethodInsnNode call=(MethodInsnNode)instruction;
                if (!(call.name.equals("hasNoGravity") || call.name.equals("func_189652_ae")) || !call.desc.equals("()Z")) continue;
                method.instructions.set(call,new MethodInsnNode(Opcodes.INVOKESTATIC,"com/vandorlabs/orbit/OrbitGravity","apply","(Lnet/minecraft/entity/Entity;)Z",false));
                changed++;
            }
        }
        if(changed==0)throw new IllegalStateException("Missing orbit movement gravity hook in "+name);
        ClassWriter writer=new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }
}
