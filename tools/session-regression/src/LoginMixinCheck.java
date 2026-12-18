import java.io.*;
import java.net.URL;
import java.util.*;
import java.nio.charset.StandardCharsets;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.*;
import org.spongepowered.asm.service.*;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.launch.platform.container.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.transformer.*;
import com.llamalad7.mixinextras.MixinExtrasBootstrap;
import com.google.gson.*;

/** Isolated Mixin service. Use the packaged server entries and the 1.21.1 game class, no game start. */
public final class LoginMixinCheck extends MixinServiceAbstract
        implements IClassProvider, IClassBytecodeProvider, IGlobalPropertyService {
    private static final String TARGET = "net.minecraft.server.network.ServerLoginPacketListenerImpl$1";
    private final ClassLoader loader = LoginMixinCheck.class.getClassLoader();
    private final Map<IPropertyKey,Object> props = new HashMap<>();
    private record Key(String name) implements IPropertyKey {}
    public IPropertyKey resolveKey(String name) {return new Key(name);}
    @SuppressWarnings("unchecked") public <T>T getProperty(IPropertyKey key) {return (T)props.get(key);}
    public void setProperty(IPropertyKey key,Object val) {props.put(key,val);}
    @SuppressWarnings("unchecked") public <T>T getProperty(IPropertyKey key,T def) {return (T)props.getOrDefault(key,def);}
    public String getPropertyString(IPropertyKey key,String def) {return String.valueOf(props.getOrDefault(key,def));}
    public String getName(){return "CIR isolated test";}
    public boolean isValid(){return true;}
    public IClassProvider getClassProvider(){return this;}
    public IClassBytecodeProvider getBytecodeProvider(){return this;}
    public IClassTracker getClassTracker(){return null;}
    public IMixinAuditTrail getAuditTrail(){return null;}
    public ITransformerProvider getTransformerProvider(){return null;}
    public Collection<String> getPlatformAgents(){return List.of();}
    public IContainerHandle getPrimaryContainer(){return new ContainerHandleVirtual("cir-test");}
    public URL[] getClassPath(){return new URL[0];}
    public Class<?> findClass(String n)throws ClassNotFoundException{return findClass(n,false);}
    public Class<?> findClass(String n,boolean init)throws ClassNotFoundException{return Class.forName(n,init,loader);}
    public Class<?> findAgentClass(String n,boolean init)throws ClassNotFoundException{return findClass(n,init);}
    public ClassNode getClassNode(String n)throws IOException,ClassNotFoundException{return getClassNode(n,false);}
    public ClassNode getClassNode(String n,boolean t)throws IOException,ClassNotFoundException{
        return getClassNode(n,t,ClassReader.EXPAND_FRAMES);
    }
    public ClassNode getClassNode(String n,boolean t,int flags)throws IOException,ClassNotFoundException{
        try(var in=getResourceAsStream(n.replace('.','/')+".class")){
            if(in==null)throw new ClassNotFoundException(n);
            var node=new ClassNode();
            new ClassReader(in).accept(node,flags);
            return node;
        }
    }
    public InputStream getResourceAsStream(String name) {
        if (!name.equals("cir-login-test.json"))return loader.getResourceAsStream(name);
        try(var stream=loader.getResourceAsStream("createciraddition.mixins.json")) {
            var cfg=JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            if(!cfg.getAsJsonArray("server").contains(new JsonPrimitive("MixinLoginAuthenticator")))
                throw new AssertionError("missing server mixin");
            for(String key:List.of("mixins","client")){
                if(cfg.getAsJsonArray(key).contains(new JsonPrimitive("MixinLoginAuthenticator")))
                    throw new AssertionError("login mixin outside dedicated server list");
                cfg.remove(key);
            }
            cfg.remove("refmap");
            return new ByteArrayInputStream(cfg.toString().getBytes(StandardCharsets.UTF_8));
        } catch(IOException e) {throw new UncheckedIOException(e);}
    }
    private IMixinTransformer transformer(){return getInternal(IMixinTransformerFactory.class).createTransformer();}
    public static void main(String[] args) throws Exception {
        MixinBootstrap.init();
        var env=MixinEnvironment.getDefaultEnvironment();
        var side=MixinEnvironment.Side.valueOf(args[0]);
        env.setSide(side);
        var svc=(LoginMixinCheck)MixinService.getService();
        var transformer=svc.transformer();
        MixinExtrasBootstrap.init();
        Mixins.addConfiguration("cir-login-test.json");
        var node=svc.getClassNode(TARGET);
        boolean changed=transformer.transformClass(env,TARGET,node);
        var writer=new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        node=new ClassNode();
        new ClassReader(writer.toByteArray()).accept(node,0);
        int auth=0,wrapped=0,handler=0;
        for (var method:node.methods) {
            new Analyzer<>(new BasicVerifier()).analyze(node.name,method);
            for(var i:method.instructions) if(i instanceof MethodInsnNode call) {
                if(call.name.equals("hasJoinedServer"))auth++;
                if(call.owner.endsWith("/SessionVerification") && call.name.equals("verify"))wrapped++;
                if(method.name.equals("run") && call.name.contains("verifySession"))handler++;
                if(call.name.equals("createOfflineProfile") && !method.name.equals("run"))
                    throw new AssertionError("Unexpected fallback");
            }
        }
        System.out.println("side="+side+" changed="+changed+" original="+auth+" verify="+wrapped+" run hook="+handler);
        int expected=(side==MixinEnvironment.Side.SERVER)?1:0;
        if(auth!=1 || wrapped!=expected || handler!=expected) throw new AssertionError("mixin did not apply correctly");
        System.out.println("PASS: real 1.21.1 login bytecode, MixinExtras transformation and ASM verification on "+side);
    }
}
