package github.formlessdragon.appcompat;

import ae2.core.AEConfig;
import net.minecraft.init.Bootstrap;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.IFMLSidedHandler;
import net.minecraftforge.fml.relauncher.Side;

import java.lang.reflect.Proxy;

/** Supply the Forge side and default AE2S configuration for plain JVM inventory tests. */
public final class AE2TestBootstrap {
    private AE2TestBootstrap() { }

    public static void initialize() throws ReflectiveOperationException {
        final FMLCommonHandler handler = FMLCommonHandler.instance();
        if (handler.getSidedDelegate() == null) {
            final var delegate = FMLCommonHandler.class.getDeclaredField("sidedDelegate");
            delegate.setAccessible(true);
            delegate.set(handler, Proxy.newProxyInstance(IFMLSidedHandler.class.getClassLoader(),
                new Class<?>[]{IFMLSidedHandler.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getSide")) {
                        return Side.SERVER;
                    }
                    throw new UnsupportedOperationException(method.getName());
                }));
        }
        Bootstrap.register();
        final var constructor = AEConfig.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        final var instance = AEConfig.class.getDeclaredField("INSTANCE");
        instance.setAccessible(true);
        if (instance.get(null) == null) {
            instance.set(null, constructor.newInstance());
        }
    }
}
