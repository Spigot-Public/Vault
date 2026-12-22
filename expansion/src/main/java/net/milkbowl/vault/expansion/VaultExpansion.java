package net.milkbowl.vault.expansion;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;
import java.util.concurrent.atomic.AtomicLong;
import me.clip.placeholderapi.PlaceholderAPIPlugin;
import me.clip.placeholderapi.expansion.Cacheable;
import me.clip.placeholderapi.expansion.Configurable;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.milkbowl.vault.chat.Chat;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.permission.Permission;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

/** An external expansion. The host Vault plugin has no runtime dependency on PlaceholderAPI. */
public final class VaultExpansion extends PlaceholderExpansion implements Configurable, Cacheable {
    private static final String[] UNITS = {"thousands", "millions", "billions", "trillions", "quadrillions"};
    private static final String[] LABELS = {"k", "M", "B", "T", "Q"};
    private final AtomicLong nextWarning = new AtomicLong();
    private volatile BalanceFormats formats;

    @Override public String getIdentifier() { return "vault"; }
    @Override public String getRequiredPlugin() { return "Vault"; }
    @Override public String getAuthor() { return "HelpChat, DebuffPvP"; }
    @Override public String getVersion() { return "1.0.0"; }

    @Override
    public Map<String, Object> getDefaults() {
        Map<String, Object> defaults = new LinkedHashMap<>();
        for (int i = 0; i < UNITS.length; i++) defaults.put("formatting." + UNITS[i], LABELS[i]);
        return defaults;
    }

    @Override
    public boolean canRegister() {
        if (!super.canRegister()) {
            clear();
            return false;
        }
        String[] labels = LABELS.clone();
        for (int i = 0; i < labels.length; i++) labels[i] = getString("formatting." + UNITS[i], labels[i]);
        // The provider plugins may register later, or switch without a PAPI reload.
        formats = new BalanceFormats(labels);
        return true;
    }

    @Override public void clear() { formats = null; }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        if (player == null) return "";
        BalanceFormats active = formats;
        if (active == null || params == null || params.isEmpty()) return null;
        try {
            if (params.startsWith("eco_")) {
                int style = BalanceFormats.parse(params);
                if (style == BalanceFormats.UNKNOWN) return null;
                Economy economy = service(Economy.class);
                if (economy == null || !economy.isEnabled()) return null;
                // Some adapters create an account as a side effect of a missing balance lookup.
                double balance = economy.hasAccount(player) ? economy.getBalance(player) : 0.0;
                return active.render(style, balance, economy);
            }
            if (params.equals("prefix") || params.equals("suffix")) {
                Chat chat = service(Chat.class);
                if (chat == null || !chat.isEnabled()) return null;
                return text(params.equals("prefix") ? chat.getPlayerPrefix(null, player)
                                                    : chat.getPlayerSuffix(null, player));
            }
            return groups(player, params);
        } catch (RuntimeException | LinkageError failure) {
            long now = System.currentTimeMillis();
            long next = nextWarning.get();
            if (now >= next && nextWarning.compareAndSet(next, now + 60000L)) {
                Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "[Vault] Placeholder provider failed. Further warnings suppressed for 60 seconds.", failure);
            }
            return null;
        }
    }

    private static <T> T service(Class<T> type) {
        RegisteredServiceProvider<T> registration = Bukkit.getServer().getServicesManager().getRegistration(type);
        return registration != null && registration.getPlugin().isEnabled() ? registration.getProvider() : null;
    }

    private static String groups(OfflinePlayer player, String params) {
        Permission permissions = service(Permission.class);
        if (permissions == null || !permissions.isEnabled()) return null;
        switch (params) {
            case "group": case "rank":
                return text(permissions.getPrimaryGroup(null, player));
            case "group_capital": case "rank_capital":
                return capitalize(permissions.getPrimaryGroup(null, player));
            case "groups": case "ranks": case "groups_capital": case "ranks_capital":
                String[] groups = permissions.getPlayerGroups(null, player);
                StringJoiner result = new StringJoiner(", ");
                boolean capital = params.endsWith("_capital");
                if (groups != null) for (String name : groups) {
                    if (name != null && !name.isEmpty()) result.add(capital ? capitalize(name) : name);
                }
                return result.toString();
            default:
                if (params.startsWith("hasgroup_")) {
                    String group = params.substring("hasgroup_".length());
                    return bool(!group.isEmpty() && permissions.playerInGroup(null, player, group));
                }
                if (params.startsWith("inprimarygroup_")) {
                    String group = params.substring("inprimarygroup_".length());
                    return bool(!group.isEmpty() && group.equals(permissions.getPrimaryGroup(null, player)));
                }
                return groupDecoration(permissions, player, params);
        }
    }

    private static String groupDecoration(Permission permissions, OfflinePlayer player, String params) {
        int separator = params.indexOf('_');
        String key = separator < 0 ? params : params.substring(0, separator);
        boolean prefix;
        switch (key) {
            case "groupprefix": case "rankprefix": prefix = true; break;
            case "groupsuffix": case "ranksuffix": prefix = false; break;
            default: return null;
        }
        Chat chat = service(Chat.class);
        if (chat == null || !chat.isEnabled()) return null;
        if (separator < 0) {
            return text(decoration(chat, permissions.getPrimaryGroup(null, player), prefix));
        }
        String arg = params.substring(separator + 1);
        int start = BalanceFormats.unsigned(arg, Integer.MAX_VALUE);
        if (start < 1) return "Invalid number " + arg;
        String[] groups = permissions.getPlayerGroups(null, player);
        if (groups != null) {
            // The original contract starts at this one-based position and skips missing metadata.
            for (int i = start - 1; i < groups.length; i++) {
                String value = decoration(chat, groups[i], prefix);
                if (value != null) return value;
            }
        }
        return "";
    }

    private static String decoration(Chat chat, String group, boolean prefix) {
        if (group == null || group.isEmpty()) return null;
        // Vault's World overload dereferences its argument. Use global metadata by world name.
        return prefix ? chat.getGroupPrefix((String) null, group) : chat.getGroupSuffix((String) null, group);
    }

    private static String bool(boolean value) {
        return value ? PlaceholderAPIPlugin.booleanTrue() : PlaceholderAPIPlugin.booleanFalse();
    }

    private static String text(String value) { return value == null ? "" : value; }

    private static String capitalize(String value) {
        if (value == null || value.isEmpty()) return "";
        return Character.toUpperCase(value.charAt(0)) + value.substring(1).toLowerCase(Locale.ROOT);
    }
}
