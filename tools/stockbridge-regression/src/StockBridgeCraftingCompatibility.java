package com.cirserver.createciraddition.compat;

import java.io.IOException;
import java.util.function.BiConsumer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** Standalone regression using the installed JARs as data. No game or mod initialization. */
public final class StockBridgeCraftingCompatibility {
    public static void main(String[] args) throws IOException {
        check("installed API", true, (name, node) -> {});
        check("request signature", false, (name, node) -> {
            if (name.endsWith("/CraftingTreeNode")) node.methods.removeIf(m -> m.name.equals("request"));
        });
        check("missing pattern list", false, (name, node) -> {
            if (name.endsWith("/CraftingTreeNode")) node.methods.forEach(m -> {
                for (var instruction : m.instructions) {
                    if (instruction instanceof MethodInsnNode call && call.name.equals("iterator")) call.name = "changed";
                }
            });
        });
        check("missing per-craft amount", false, (name, node) -> {
            if (name.endsWith("/CraftingTreeNode")) node.fields.removeIf(f -> f.name.equals("amount"));
        });
        check("accessor type changed", false, (name, node) -> {
            if (name.endsWith("/CraftingTreeProcess")) node.fields.forEach(f -> f.desc = "Ljava/lang/Object;");
        });
        check("unsupported bridge pattern", false, (name, node) -> {
            if (name.endsWith("/VirtualPattern")) node.interfaces.clear();
        });
        check("unsupported remote key", false, (name, node) -> {
            if (name.endsWith("/AERemoteItemKey")) node.superName = "java/lang/Object";
        });
        check("unsupported simulation", false, (name, node) -> {
            if (name.endsWith("/CraftingSimulationState")) node.methods.removeIf(m -> m.name.equals("extract"));
        });
        check("unsupported input", false, (name, node) -> {
            if (name.endsWith("$IInput")) node.methods.removeIf(m -> m.name.equals("getPossibleInputs"));
        });
        System.out.println("Stock Bridge crafting compatibility checks passed");
    }

    private static void check(String scenario, boolean expected, BiConsumer<String, ClassNode> change) throws IOException {
        boolean actual = StockBridgeCraftingSupport.matches(name -> {
            var node = new ClassNode();
            new ClassReader(name).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            change.accept(name, node);
            return node;
        });
        if (actual != expected) throw new AssertionError(scenario);
    }
}
