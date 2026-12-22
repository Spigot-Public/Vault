import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.plugin.*;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.entity.Player;
import net.milkbowl.vault.economy.Economy;

/** For an isolated server containing only the mock Essentials API, Vault and this probe. */
public final class VaultCycle extends JavaPlugin {
  @Override public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
    if (!(s instanceof ConsoleCommandSender)) return true;
    PluginManager pm = Bukkit.getPluginManager();
    Plugin essentials = pm.getPlugin("Essentials");
    if (essentials == null || !"fixture".equals(essentials.getDescription().getVersion())) {
      getLogger().warning("Only run this probe with the lifecycle test fixture.");
      return true;
    }
    if ("disable".equals(args[0])) pm.disablePlugin(essentials);
    if ("enable".equals(args[0])) pm.enablePlugin(essentials);
    ServicesManager sm = Bukkit.getServicesManager();
    int count = 0, active = 0, primary = 0, fallback = 0;
    for (RegisteredServiceProvider<Economy> r : sm.getRegistrations(Economy.class)) {
      count++;
      boolean enabled = r.getProvider().isEnabled();
      if (enabled) active++;
      if (r.getPlugin() == essentials) primary++;
      if (r.getPlugin().getName().equals("Vault")) fallback++;
      getLogger().info("REG " + r.getPlugin().getName() + " enabled=" + enabled + " " + r.getProvider().getName());
    }
    Economy service = sm.load(Economy.class);
    getLogger().info("STATE " + args[0] + " total=" + count + " active=" + active + " primary=" + primary +
        " fallback=" + fallback + " selected=" + (service == null ? "none" : service.getName()));
    if ("verify".equals(args[0]) && service != null) {
      Player p = Bukkit.getPlayerExact("VaultTester");
      double start = service.getBalance(p);
      boolean deposit = service.depositPlayer(p, 2.5).transactionSuccess();
      double added = service.getBalance(p);
      boolean withdrawal = service.withdrawPlayer(p, 2.5).transactionSuccess();
      if (!deposit || !withdrawal || added != start + 2.5 || service.getBalance(p) != start)
        throw new IllegalStateException("Balance did not round-trip");
      getLogger().info("PASS balance " + start);
    }
    return true;
  }
}
