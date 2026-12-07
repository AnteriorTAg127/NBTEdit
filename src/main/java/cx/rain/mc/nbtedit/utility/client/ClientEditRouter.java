package cx.rain.mc.nbtedit.utility.client;

import cx.rain.mc.nbtedit.fabric.networking.NBTEditNetworkingClient;

/**
 * Decides how an edit request reaches the server.
 *
 * <p>If the server has NBTEdit installed the regular packet protocol is used. Otherwise an operator
 * falls back to the vanilla {@code /data} command, and a player without operator permissions simply
 * cannot use the mod.</p>
 */
public final class ClientEditRouter {
    private ClientEditRouter() {
    }

    public static void requestEdit() {
        if (NBTEditNetworkingClient.isServerModPresent()) {
            RayTraceHelper.doRayTrace();
        } else {
            VanillaCommandBackend.requestEdit();
        }
    }
}
