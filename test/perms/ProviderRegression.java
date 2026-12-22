import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

import net.milkbowl.vault.chat.plugins.Chat_bPermissions2;
import net.milkbowl.vault.permission.plugins.Permission_bPermissions2;
import net.milkbowl.vault.chat.plugins.Chat_DroxPerms;
import net.milkbowl.vault.chat.plugins.Chat_OverPermissions;
import net.milkbowl.vault.chat.plugins.Chat_TotalPermissions;
import net.milkbowl.vault.permission.plugins.Permission_DroxPerms;
import net.milkbowl.vault.permission.plugins.Permission_KPerms;
import net.milkbowl.vault.permission.plugins.Permission_OverPermissions;
import net.milkbowl.vault.permission.plugins.Permission_PermissionsBukkit;
import net.milkbowl.vault.permission.plugins.Permission_Privileges;
import net.milkbowl.vault.permission.plugins.Permission_SuperPerms;
import net.milkbowl.vault.permission.plugins.Permission_TotalPermissions;
import net.milkbowl.vault.permission.plugins.Permission_Xperms;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.PluginManager;

/** Standalone regression checks. Run in a fresh JVM with the Spigot API before the server jar, Vault and lib/* on the classpath. */
public class ProviderRegression {
    private static int checks;

    private static void check(boolean result, String description) {
        if (!result) throw new AssertionError(description);
        checks++;
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, handler));
    }

    public static void main(String[] args) throws Exception {
        List<Listener> listeners = new ArrayList<>();
        boolean[] enabled = {false};
        PluginDescriptionFile providerDescription = new PluginDescriptionFile("bPermissions", "2", "mock.Provider");
        Plugin provider = proxy(Plugin.class, (self, method, values) -> {
            switch (method.getName()) {
                case "getName": return providerDescription.getName();
                case "getDescription": return providerDescription;
                case "isEnabled": return enabled[0];
                default: return null;
            }
        });
        Logger logger = Logger.getAnonymousLogger();
        PluginManager manager = proxy(PluginManager.class, (self, method, values) -> {
            if (method.getName().equals("registerEvents")) listeners.add((Listener) values[0]);
            if (method.getName().equals("getPlugin") && "bPermissions".equals(values[0])) return provider;
            return null;
        });
        Player player = proxy(Player.class, (self, method, values) -> {
            if (method.getName().equals("getName")) return "Alexandra";
            if (method.getName().equals("hasPermission")) return "example.read".equals(values[0]);
            return null;
        });
        Server server = proxy(Server.class, (self, method, values) -> {
            switch (method.getName()) {
                case "getName": return "MockBukkit";
                case "getVersion":
                case "getBukkitVersion": return "1.8.8";
                case "getPluginManager": return manager;
                case "getLogger": return logger;
                case "getPlayer": throw new AssertionError("Partial player lookup");
                case "getPlayerExact": return player.getName().equalsIgnoreCase((String) values[0]) ? player : null;
                default: return null;
            }
        });
        Bukkit.setServer(server);
        PluginDescriptionFile description = new PluginDescriptionFile("Vault", "1.7.4", "net.milkbowl.vault.Vault");
        Plugin vault = proxy(Plugin.class, (self, method, values) -> {
            switch (method.getName()) {
                case "getServer": return server;
                case "getName": return description.getName();
                case "getDescription": return description;
                case "getLogger": return logger;
                case "isEnabled": return true;
                default: return null;
            }
        });
        Permission_SuperPerms fallback = new Permission_SuperPerms(vault);
        check(fallback.playerHas("world", "Alexandra", "example.read"), "exact name");
        check(fallback.playerHas("world", "alexandra", "example.read"), "case insensitive");
        check(!fallback.playerHas("world", "Alex", "example.read"), "partial name");
        check(!fallback.playerHas("world", "Alexandra", "example.write"), "wrong permission");
        check(!fallback.playerHas("world", (String) null, "example.read"), "null name");
        check(!fallback.hasGroupSupport(), "no group support");
        check(fallback.getPrimaryGroup("world", "Alexandra").isEmpty(), "primary group absent");
        check(fallback.getPlayerGroups("world", "Alexandra").length == 0, "no player groups");
        Permission_TotalPermissions total = new Permission_TotalPermissions(vault);
        check(listeners.size() == 1, "TotalPermissions listener registration");
        Chat_TotalPermissions totalChat = new Chat_TotalPermissions(vault, fallback);
        check("fallback".equals(totalChat.getGroupInfoString("world", "test", "key", "fallback")), "missing group");
        check(totalChat.getPlayerInfoInteger("world", "Alex", "level", 12) == 12, "missing user");
        Permission_OverPermissions over = new Permission_OverPermissions(vault);
        List<String> keys = new ArrayList<>();
        Chat_OverPermissions overChat = new Chat_OverPermissions(vault, fallback) {
            @Override
            public void setGroupInfoString(String world, String group, String node, String value) {
                keys.add(node + "=" + value);
            }
        };
        overChat.setGroupPrefix("world", "test", "start");
        overChat.setGroupSuffix("world", "test", "end");
        check(keys.size() == 2 && "prefix=start".equals(keys.get(0)) && "suffix=end".equals(keys.get(1)), "metadata keys");
        Permission_Xperms xperms = new Permission_Xperms(vault) {
            @Override
            public String getPrimaryGroup(String world, String player) {
                return "Alexandra".equals(player) ? "VIP" : null;
            }
        };
        check(xperms.playerInGroup("world", "Alexandra", "VIP"), "Xperms current group");
        check(!xperms.playerInGroup("world", "Alex", "VIP"), "Xperms no active group");
        check(!xperms.playerRemoveGroup("world", "Alexandra", "nonmember"), "Xperms preserve unrelated group");
        Permission_KPerms kperms = new Permission_KPerms(vault);
        Permission_Privileges privileges = new Permission_Privileges(vault) {
            @Override
            public String getPrimaryGroup(String world, String player) {
                return "VIP";
            }
        };
        check(!privileges.playerRemoveGroup("world", "Alexandra", "nonmember"), "Privileges preserve unrelated group");
        Permission_DroxPerms drox = new Permission_DroxPerms(vault);
        Chat_DroxPerms droxChat = new Chat_DroxPerms(vault, fallback);
        Permission_PermissionsBukkit bukkit = new Permission_PermissionsBukkit(vault);
        check(!bukkit.playerHas("world", "Alex", "example.read"), "exact PermissionsBukkit name");
        check(!privileges.playerHas("world", "Alex", "example.read"), "exact Privileges name");
        check(!drox.playerHas("world", "Alex", "example.read"), "exact DroxPerms name");
        Permission_bPermissions2 bPerms = new Permission_bPermissions2(vault);
        Chat_bPermissions2 bChat = new Chat_bPermissions2(vault, fallback);
        check(!bPerms.isEnabled() && !bChat.isEnabled(), "provider installed but disabled");
        for (Object event : new Object[] { new PluginEnableEvent(provider), new PluginEnableEvent(vault),
                new PluginDisableEvent(vault), new PluginDisableEvent(provider), new PluginEnableEvent(provider) }) {
            if (event instanceof PluginEnableEvent && ((PluginEnableEvent) event).getPlugin() == provider) enabled[0] = true;
            if (event instanceof PluginDisableEvent && ((PluginDisableEvent) event).getPlugin() == provider) enabled[0] = false;
            for (Listener listener : listeners) {
                for (Method method : listener.getClass().getMethods()) {
                    if (method.isAnnotationPresent(EventHandler.class) && method.getParameterTypes()[0] == event.getClass()) {
                        method.setAccessible(true);
                        method.invoke(listener, event);
                    }
                }
            }
            check(bPerms.isEnabled() == enabled[0] && bChat.isEnabled() == enabled[0], "bPermissions lifecycle");
            check(!total.isEnabled() && !totalChat.isEnabled(), "TotalPermissions unrelated plugin");
            check(!over.isEnabled() && !overChat.isEnabled(), "OverPermissions unrelated plugin");
            check(!drox.isEnabled() && !droxChat.isEnabled(), "DroxPerms unrelated plugin");
            check(!xperms.isEnabled() && !kperms.isEnabled() && !privileges.isEnabled(), "missing providers");
        }
        System.out.println("Vault permission and chat checks passed: " + checks);
    }
}
