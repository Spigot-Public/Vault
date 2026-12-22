package org.bukkit;

import org.bukkit.plugin.PluginManager;
import java.util.logging.Logger;

/** The two getOnlinePlayers descriptors in 1.8.8 cannot be proxied together. */
public interface Server {
    PluginManager getPluginManager();
    Logger getLogger();
    String getVersion();
    String getBukkitVersion();
    String getName();
}
