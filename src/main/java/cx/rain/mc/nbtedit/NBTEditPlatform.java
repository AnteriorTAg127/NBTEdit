package cx.rain.mc.nbtedit;

import cx.rain.mc.nbtedit.api.command.IModPermission;
import cx.rain.mc.nbtedit.api.config.IModConfig;
import cx.rain.mc.nbtedit.api.netowrking.IModNetworking;
import cx.rain.mc.nbtedit.fabric.NBTEditPlatformImpl;
import net.minecraft.server.MinecraftServer;

import java.util.function.Consumer;

/**
 * Single-platform (Fabric) facade. Kept as a thin indirection so that the
 * common code stays readable and a second platform could be added later.
 */
public final class NBTEditPlatform {
    private NBTEditPlatform() {
    }

    public static IModNetworking getNetworking() {
        return NBTEditPlatformImpl.getNetworking();
    }

    public static IModConfig getConfig() {
        return NBTEditPlatformImpl.getConfig();
    }

    public static IModPermission getPermission() {
        return NBTEditPlatformImpl.getPermission();
    }

    public static void onServerStarted(Consumer<MinecraftServer> consumer) {
        NBTEditPlatformImpl.onServerStarted(consumer);
    }
}
