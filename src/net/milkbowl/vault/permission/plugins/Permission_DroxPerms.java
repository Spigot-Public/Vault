package net.milkbowl.vault.permission.plugins;

import java.util.ArrayList;

import net.milkbowl.vault.permission.Permission;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.plugin.Plugin;

import de.hydrox.bukkit.DroxPerms.DroxPerms;
import de.hydrox.bukkit.DroxPerms.DroxPermsAPI;

public class Permission_DroxPerms extends Permission {

    private final String name = "DroxPerms";
    private DroxPermsAPI API;
    private boolean useOnlySubgroups;

    public Permission_DroxPerms(Plugin plugin) {
        this.plugin = plugin;

        // Load Plugin in case it was loaded before
        if (API == null) {
            DroxPerms p = (DroxPerms) plugin.getServer().getPluginManager().getPlugin("DroxPerms");
            if (p != null && p.isEnabled()) {
                API = p.getAPI();
                log.info(String.format("[%s][Permission] %s hooked.", plugin.getDescription().getName(), "DroxPerms"));
                useOnlySubgroups = p.getConfig().getBoolean("Vault.useOnlySubgroups", true);
                log.info(String.format("[%s][Permission] Vault.useOnlySubgroups: %s", plugin.getDescription().getName(), useOnlySubgroups));
            }
        }

        Bukkit.getServer().getPluginManager().registerEvents(new PermissionServerListener(), plugin);
    }

    public class PermissionServerListener implements Listener {
        @EventHandler(priority = EventPriority.MONITOR)
        public void onPluginEnable(PluginEnableEvent event) {
            if (API == null) {
                Plugin permPlugin = event.getPlugin();
                if (permPlugin.getDescription().getName().equals("DroxPerms")) {
                    API = ((DroxPerms) permPlugin).getAPI();
                    useOnlySubgroups = permPlugin.getConfig().getBoolean("Vault.useOnlySubgroups", true);
                    log.info(String.format("[%s][Permission] %s hooked.", plugin.getDescription().getName(), name));
                }
            }
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onPluginDisable(PluginDisableEvent event) {
            if(API != null) {
                if(event.getPlugin().getDescription().getName().equals("DroxPerms")) {
                    API = null;
                    log.info(String.format("[%s][Permission] %s un-hooked.", plugin.getDescription().getName(), name));
                }
            }
        }
    }

    @Override
    public String getName() {
        return this.name;
    }

    @Override
    public boolean isEnabled() {
        return API != null;
    }

    @Override
    public boolean hasSuperPermsCompat() {
        return true;
    }

    @Override
    public boolean playerHas(String world, String player, String permission) {
        if (player == null || player.isEmpty() || permission == null) return false;
        Player p = plugin.getServer().getPlayerExact(player);
        return p != null && p.hasPermission(permission);
    }

    @Override
    public boolean playerAdd(String world, String player, String permission) {
        return API.addPlayerPermission(player, world, permission);
    }

    @Override
    public boolean playerRemove(String world, String player, String permission) {
        return API.removePlayerPermission(player, world, permission);
    }

    @Override
    public boolean groupHas(String world, String group, String permission) {
        return false; //Droxperms doesn't support direct permission checking of groups
    }

    @Override
    public boolean groupAdd(String world, String group, String permission) {
        return API.addGroupPermission(group, world, permission);
    }

    @Override
    public boolean groupRemove(String world, String group, String permission) {
        return API.removeGroupPermission(group, world, permission);
    }

    @Override
    public boolean playerInGroup(String world, String player, String group) {
        if (group == null) return false;
        if (group.equalsIgnoreCase(API.getPlayerGroup(player))) return true;
        ArrayList<String> subgroups = API.getPlayerSubgroups(player);
        return subgroups != null && subgroups.contains(group);
    }

    @Override
    public boolean playerAddGroup(String world, String player, String group) {
        if (useOnlySubgroups) {
            return API.addPlayerSubgroup(player, group);
        } else {
            if ("default".equalsIgnoreCase(API.getPlayerGroup(player))) {
                return API.setPlayerGroup(player, group);
            } else {
                return API.addPlayerSubgroup(player, group);
            }
        }
    }

    @Override
    public boolean playerRemoveGroup(String world, String player, String group) {
        if (useOnlySubgroups) {
            return API.removePlayerSubgroup(player, group);
        } else {
            if (group.equalsIgnoreCase(API.getPlayerGroup(player))) {
                return API.setPlayerGroup(player, "default");
            } else {
                return API.removePlayerSubgroup(player, group);
            }
        }
    }

    @Override
    public String[] getPlayerGroups(String world, String player) {
        ArrayList<String> subgroups = API.getPlayerSubgroups(player);
        ArrayList<String> array = subgroups == null ? new ArrayList<String>() : new ArrayList<String>(subgroups);
        String primary = API.getPlayerGroup(player);
        if (primary != null && !array.contains(primary)) array.add(primary);
        return array.toArray(new String[0]);
    }

    @Override
    public String getPrimaryGroup(String world, String player) {
        return API.getPlayerGroup(player);
    }

    @Override
    public String[] getGroups() {
        return API.getGroupNames();
    }

    @Override
    public boolean hasGroupSupport() {
        return true;
    }

}