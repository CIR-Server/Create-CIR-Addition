import com.cirserver.createciraddition.compat.StockBridgeSnapshots;
import com.cirserver.createciraddition.compat.CompatibilityPatches;
import com.cirserver.createciraddition.network.NetworkCompatibility;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipFile;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Deterministic, standalone checks: no Minecraft startup or claimed MSPT benchmark. */
public final class StockBridgeRegression {
    static int checks;
    static void check(boolean value,String message) { checks++; if(!value)throw new AssertionError(message); }
    static ClassNode read(Path jar,String entry)throws Exception {
        try(var z=new ZipFile(jar.toFile())){var n=new ClassNode();new ClassReader(z.getInputStream(z.getEntry(entry)).readAllBytes()).accept(n,0);return n;}
    }
    static MethodNode method(ClassNode c,String name){return c.methods.stream().filter(m->m.name.equals(name)).findFirst().orElseThrow();}
    static long calls(MethodNode m,String owner,String name,String desc){return Arrays.stream(m.instructions.toArray()).filter(i->i instanceof MethodInsnNode n&&n.owner.equals(owner)&&n.name.equals(name)&&n.desc.equals(desc)).count();}
    static AnnotationNode annotation(MethodNode m,String suffix){return m.visibleAnnotations.stream().filter(a->a.desc.endsWith(suffix)).findFirst().orElseThrow();}
    static Object attr(AnnotationNode a,String key){for(int i=0;i<a.values.size();i+=2)if(a.values.get(i).equals(key))return a.values.get(i+1);return null;}
    record Key(String item,String components){@Override public int hashCode(){return 1;}}
    public static void main(String[] args)throws Exception {
        var cache=new StockBridgeSnapshots<String>();var builds=new AtomicInteger();Object source=new Object();
        var contents=new HashMap<String,Long>();contents.put("iron",64L);
        var read=(java.util.function.Supplier<Map<String,Long>>)()->{builds.incrementAndGet();return contents;};
        check(cache.refresh(source,read),"first poll publishes");
        for(int i=0;i<1000;i++)check(cache.available(source,read).get("iron")==64,"stable enumeration");
        check(builds.get()==1,"1000 repeated reads do not rebuild keys");
        check(!cache.refresh(new Object(),read),"new summary with identical content does not remount");
        source=new Object();check(cache.refresh(source,()->Map.of("iron",63L)),"quantity decrement remounts");
        check(cache.refresh(source,()->Map.of("iron",65L)),"same source identity quantity increment remounts");
        check(cache.refresh(source,()->Map.of("iron",65L,"gold",2L)),"new item remounts");
        check(cache.refresh(source,()->Map.of("gold",2L)),"removed item remounts");
        check(cache.refresh(null,Map::of),"stock disappearing remounts");
        check(!cache.refresh(null,Map::of),"stable empty stock skips remount");
        contents.put("iron",40L);cache.refresh(source,read);contents.put("iron",30L);
        cache.invalidate();check(cache.available(source,read).get("iron")==30,"real reservation invalidation is immediate");
        check(cache.refresh(source,read),"reading after reservation cannot hide the change from the next remount");
        check(!cache.refresh(source,read),"unchanged reservation result stays stable");
        contents.put("iron",1L);check(cache.available(source,read).get("iron")==30,"snapshot owns immutable count values");
        check(cache.refresh(source,read),"poll resamples in-place source mutation");
        boolean immutable=false;try{cache.available(source,read).clear();}catch(UnsupportedOperationException ok){immutable=true;}
        check(immutable,"readers cannot mutate internal state");
        cache.clear();check(cache.refresh(source,read),"disabled/reset state republishes after reenable");
        var other=new StockBridgeSnapshots<String>();other.refresh(source,()->Map.of("iron",999L));
        check(cache.available(source,read).get("iron")==1,"different bridge cache isolated");
        var components=new StockBridgeSnapshots<Key>();
        check(components.refresh(source,()->Map.of(new Key("tool","a"),1L)),"initial component key");
        check(components.refresh(source,()->Map.of(new Key("tool","b"),1L)),"component change detected despite hash collision");
        check(!components.refresh(source,()->Map.of(new Key("tool","b"),1L)),"equal component key accepted");
        check(cache.refresh(source,()->Map.of("iron",4_000_000_000L)),"long counts retained");
        check(cache.available(source,read).get("iron")==4_000_000_000L,"no count narrowing");
        for(String version:Arrays.asList(null,"","0.1.0","0.2.1","0.2.0+unknown"))check(!CompatibilityPatches.enableStockBridge(version,true,true),"unknown versions skipped");
        for(boolean create:new boolean[]{false,true})for(boolean ae:new boolean[]{false,true})check(CompatibilityPatches.enableStockBridge("0.2.0",create,ae)==(create&&ae),"optional dependency gate");
        var plugin=new com.cirserver.createciraddition.mixin.CirMixinPlugin();
        for(String mixin:List.of("MixinStockBridgeBlockEntity","MixinStockBridgeStorage"))check(!plugin.shouldApplyMixin("missing.stockbridge.Target","com.cirserver.createciraddition.mixin."+mixin),"early loading-list absence skips optional target");
        check(NetworkCompatibility.matches("create_cir_addition","3.7.0","3.7.0"),"current protocol accepted");
        for(String wrong:Arrays.asList(null,"3.4.8","3.4.9","3.5.0","3.5.0fix","3.5.1","3.5.5beta","3.5.5","3.6.0","3.6.1beta", "3.6.1", "3.7.0beta"))check(!NetworkCompatibility.matches("create_cir_addition","3.7.0",wrong),"no unrelated protocol broadening");

        Path patch=Path.of(args[0]),bridge=Path.of(args[1]),old=Path.of(args[2]);
        String target="com/tom/stockbridge/ae/AbstractAEStockBridgeBlockEntity";
        var outer=read(bridge,target+".class");var inner=read(bridge,target+"$BridgeStorage.class");
        check(outer.fields.stream().anyMatch(f->f.name.equals("items")&&f.desc.equals("Lcom/simibubi/create/content/logistics/packager/InventorySummary;")),"real summary shadow field");
        check(inner.fields.stream().anyMatch(f->f.name.equals("this$0")&&f.desc.equals("L"+target+";")),"real synthetic owner field");
        check(calls(method(outer,"tick"),target,"remountStorage","()V")==1,"exactly one poll redirect site");
        check(calls(method(outer,"setPriority"),target,"remountStorage","()V")==1,"priority remount remains separate");
        check(calls(method(outer,"onMainNodeStateChanged"),target,"remountStorage","()V")==1,"online remount remains separate");
        check(calls(method(inner,"extract"),"com/simibubi/create/content/logistics/packager/InventorySummary","erase","(Lnet/minecraft/world/item/ItemStack;)Z")==1,"real reservation descriptor and single mutation site");
        check(calls(method(inner,"getAvailableStacks"),"com/tom/stockbridge/ae/AERemoteItemKey","of","(Lnet/minecraft/world/item/ItemStack;)Lcom/tom/stockbridge/ae/AERemoteItemKey;")==1,"upstream allocates remote keys in enumeration");
        var mx=read(patch,"com/cirserver/createciraddition/mixin/MixinStockBridgeBlockEntity.class");
        var redirect=annotation(method(mx,"cir$remountChangedStock"),"/Redirect;");
        check(attr(redirect,"method").equals(List.of("tick")),"redirect only affects tick");check(attr(redirect,"require").equals(1),"redirect fails loudly on ABI mismatch");
        var ms=read(patch,"com/cirserver/createciraddition/mixin/MixinStockBridgeStorage.class");
        check(attr(annotation(method(ms,"cir$reuseStockKeys"),"/Inject;"),"require").equals(1),"required inventory hook");
        var invalidation=annotation(method(ms,"cir$invalidateReservedStock"),"/Redirect;");
        check(attr(invalidation,"require").equals(1),"required reservation redirect");
        var at=(AnnotationNode)attr(invalidation,"at");
        check(attr(at,"target").toString().endsWith("erase(Lnet/minecraft/world/item/ItemStack;)Z"),"correct boolean erase target");
        for (String m:List.of("cir$batchPoll","cir$recordPush","cir$afterLoad"))
            check(attr(annotation(method(mx,m),"/Inject;"),"require").equals(1),"required batch hook "+m);
        var poll=method(mx,"cir$beginPoll");
        check(calls(poll,mx.name,"cir$stockBridgeOptimizationEnabled","()Z")==1,"idle path honors runtime switch before reading links");
        check(calls(poll,"com/cirserver/createciraddition/compat/StockBridgeIdle","wake","()V")==1,"disabled poll clears stale idle state");
        var policy=method(mx,"cir$stockBridgeOptimizationEnabled");
        check(Arrays.stream(policy.instructions.toArray()).anyMatch(i->i instanceof FieldInsnNode f&&f.name.equals("isClientSide")),"logical client is excluded");
        check(Arrays.stream(policy.instructions.toArray()).anyMatch(i->i instanceof FieldInsnNode f&&f.name.equals("STOCK_BRIDGE_OPTIMIZATION")),"runtime switch is checked");
        var main=read(patch,"com/cirserver/createciraddition/CreateCIRAddition.class");
        check(main.fields.stream().anyMatch(f->f.name.equals("VERSION")&&f.value==null),"mod version comes from metadata");
        check(main.fields.stream().anyMatch(f->f.name.equals("NETWORK_VERSION")&&"3.7.0".equals(f.value)),"wire protocol is 3.7.0");
        check(Arrays.stream(method(main,"registerPayloads").instructions.toArray()).anyMatch(i->i instanceof LdcInsnNode l&&"3.7.0".equals(l.cst)),"registrar actually receives the current wire version");
        boolean requiredChannel = false;
        for (var op : method(main, "registerPayloads").instructions) {
            if (op instanceof JumpInsnNode || op.getOpcode() == Opcodes.RETURN) break;
            if (op instanceof MethodInsnNode call && call.name.equals("playBidirectional")) requiredChannel = true;
        }
        check(requiredChannel, "network switch cannot skip protocol negotiation");
        try(var a=new ZipFile(old.toFile());var b=new ZipFile(patch.toFile())){
            for(var e:Collections.list(a.entries())){
                if(e.getName().startsWith("com/cirserver/createciraddition/network/")&&e.getName().endsWith(".class")&&!e.getName().endsWith("/NetworkCompatibility.class"))check(Arrays.equals(a.getInputStream(e).readAllBytes(),b.getInputStream(b.getEntry(e.getName())).readAllBytes()),"network payload/codec unchanged: "+e.getName());
            }
        }
        System.out.println("PASS: "+checks+" Stock Bridge cache, actual bytecode hooks, gates and wire-compatibility checks. No game was started.");
    }
}
