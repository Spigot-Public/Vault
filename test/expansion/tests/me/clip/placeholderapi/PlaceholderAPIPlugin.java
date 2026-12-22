package me.clip.placeholderapi;

import java.util.logging.Logger;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

/** Test-only host. PlaceholderExpansion, PlaceholderHook and related APIs come from the real dependency. */
public final class PlaceholderAPIPlugin {
    private static final PlaceholderAPIPlugin INSTANCE = new PlaceholderAPIPlugin();
    private final YamlConfiguration data = new YamlConfiguration();
    private final Logger logger = Logger.getAnonymousLogger();
    private PlaceholderAPIPlugin() { logger.setUseParentHandlers(false); }
    public static PlaceholderAPIPlugin getInstance() { return INSTANCE; }
    public FileConfiguration getConfig() { return data; }
    public Logger getLogger() { return logger; }
    public static String booleanTrue() { return "YES"; }
    public static String booleanFalse() { return "NO"; }
}
