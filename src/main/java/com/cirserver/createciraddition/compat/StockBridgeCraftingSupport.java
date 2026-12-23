package com.cirserver.createciraddition.compat;

import java.io.IOException;
import java.nio.file.Files;
import net.neoforged.fml.loading.LoadingModList;
import org.apache.logging.log4j.LogManager;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** Inspect the optional mods once, without loading their classes during Mixin discovery. */
public final class StockBridgeCraftingSupport {
    public static final String REQUEST =
            "request(Lappeng/crafting/inv/CraftingSimulationState;JLappeng/api/stacks/KeyCounter;)V";
    private static final String PATTERN = "appeng/api/crafting/IPatternDetails";

    private StockBridgeCraftingSupport() {}

    public static boolean available() {
        return Probe.AVAILABLE;
    }

    private static class Probe {
        static final boolean AVAILABLE = detect();
    }

    private static boolean detect() {
        try {
            var mods = LoadingModList.get();
            var ae = mods.getModFileById("ae2");
            var bridge = mods.getModFileById("createstockbridge");
            if (ae == null || bridge == null || mods.getModFileById("create") == null) return false;
            boolean supported = matches(name -> {
                var file = name.startsWith("appeng/") ? ae : bridge;
                var path = file.getFile().findResource(name + ".class");
                var node = new ClassNode();
                new ClassReader(Files.readAllBytes(path)).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                return node;
            });
            if (supported) return true;
            LogManager.getLogger("Create CIR Addition").warn("Skipping stockBridgePreferCrafting: incompatible crafting API");
        } catch (IOException | RuntimeException | LinkageError failure) {
            LogManager.getLogger("Create CIR Addition").warn("Skipping stockBridgePreferCrafting: {}", failure.toString());
        }
        return false;
    }

    @FunctionalInterface
    interface Classes {
        ClassNode read(String name) throws IOException;
    }

    static boolean matches(Classes classes) throws IOException {
        var node = classes.read("appeng/crafting/CraftingTreeNode");
        var request = node.methods.stream().filter(m -> (m.access & Opcodes.ACC_STATIC) == 0
                && REQUEST.equals(m.name + m.desc)).findFirst().orElse(null);
        if (request == null || node.fields.stream().noneMatch(f -> f.name.equals("amount") && f.desc.equals("J")
                && (f.access & (Opcodes.ACC_STATIC | Opcodes.ACC_FINAL)) == Opcodes.ACC_FINAL)) return false;

        // Only reorder the alternative pattern list, never an unrelated loop added by another AE2 build.
        int loops = 0;
        for (var insn : request.instructions) {
            if (insn instanceof MethodInsnNode call && call.owner.equals("java/util/ArrayList")
                    && call.name.equals("iterator") && call.desc.equals("()Ljava/util/Iterator;")) {
                if (!(call.getPrevious() instanceof FieldInsnNode field) || field.getOpcode() != Opcodes.GETFIELD
                        || !field.owner.equals(node.name) || !field.name.equals("nodes")
                        || !field.desc.equals("Ljava/util/ArrayList;")) return false;
                loops++;
            }
        }
        if (loops != 1) return false;
        var process = classes.read("appeng/crafting/CraftingTreeProcess");
        var pattern = classes.read("com/tom/stockbridge/ae/VirtualPattern");
        var key = classes.read("com/tom/stockbridge/ae/AERemoteItemKey");
        var state = classes.read("appeng/crafting/inv/CraftingSimulationState");
        var input = classes.read(PATTERN + "$IInput");
        var stack = classes.read("appeng/api/stacks/GenericStack");
        return process.fields.stream().anyMatch(f -> (f.access & Opcodes.ACC_STATIC) == 0
                        && f.name.equals("details") && f.desc.equals("L" + PATTERN + ";"))
                && pattern.interfaces.contains(PATTERN) && "appeng/api/stacks/AEKey".equals(key.superName)
                && has(pattern, "getInputs()[L" + PATTERN + "$IInput;") && has(pattern, "getOutputs()Ljava/util/List;")
                && has(input, "getMultiplier()J") && has(input, "getPossibleInputs()[Lappeng/api/stacks/GenericStack;")
                && has(stack, "amount()J") && has(stack, "what()Lappeng/api/stacks/AEKey;")
                && has(state, "extract(Lappeng/api/stacks/AEKey;JLappeng/api/config/Actionable;)J");
    }

    private static boolean has(ClassNode owner, String signature) {
        return owner.methods.stream().anyMatch(m -> (m.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC)) == Opcodes.ACC_PUBLIC
                && signature.equals(m.name + m.desc));
    }
}
