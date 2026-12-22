import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import net.brcdev.shopgui.ShopGuiPlugin;
import net.brcdev.shopgui.provider.economy.EconomyProvider;
import net.brcdev.shopgui.provider.economy.EconomyVaultProvider;
import net.milkbowl.vault.economy.Economy;

// For a disposable server and a test account only.
public class ShopProbe extends JavaPlugin {
    private void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        getLogger().info("PASS " + message);
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof ConsoleCommandSender)) return true;
        Player player = Bukkit.getPlayerExact("VaultTester");
        EconomyProvider shop = ShopGuiPlugin.getInstance().getEconomyManager().getDefaultEconomyProvider();
        expect(shop instanceof EconomyVaultProvider, "ShopGUIPlus selected Vault");
        Economy vault = Bukkit.getServicesManager().load(Economy.class);
        double start = vault.getBalance(player);
        expect(start > 5 && shop.getBalance(player) == start, "balances agree");
        expect(shop.has(player, 5.25), "affordable");
        expect(!shop.has(player, start + 1), "insufficient funds");
        shop.withdraw(player, 5.25);
        expect(vault.getBalance(player) == start - 5.25, "exact deduction");
        shop.deposit(player, 5.25);
        expect(vault.getBalance(player) == start && shop.getBalance(player) == start, "exact refund");
        getLogger().info("DONE");
        return true;
    }
}
