import com.earth2me.essentials.api.Economy;
import com.gmail.mirelatrue.xpbank.API;
import com.gmail.mirelatrue.xpbank.Account;
import com.gmail.mirelatrue.xpbank.GroupBank;
import net.milkbowl.vault.economy.EconomyResponse;
import net.milkbowl.vault.economy.plugins.*;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.logging.Logger;

/** Run as a standalone Java process. Never include the provider fixtures in a plugin. */
public final class ProviderRegression {
    private static final Logger LOG = Logger.getAnonymousLogger();
    private static int checks;

    private static <T> T mock(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "getLogger": return LOG;
                case "getPluginManager": return mock(PluginManager.class);
                case "getServer": return Bukkit.getServer();
                case "getName": case "getBukkitVersion": case "getVersion": return "provider-test";
                case "isPluginEnabled": return false;
                default: return null;
            }
        }));
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        checks++;
    }

    private static void rejected(EconomyResponse response) {
        check(response.type == EconomyResponse.ResponseType.FAILURE && response.amount == 0, "failure without a transfer");
    }

    private static void essentials(Plugin plugin) {
        Economy_Essentials eco = new Economy_Essentials(plugin);
        Economy.reset(false);
        rejected(eco.depositPlayer((String) null, 10));
        rejected(eco.withdrawPlayer("", 10));
        rejected(eco.tryDepositPlayer("Alex", 1, 0));
        check(!eco.hasAccount((String) null) && !eco.has("", 0), "invalid player");
        check(Economy.attempts == 0 && Economy.creations == 0, "no invalid account side effects");

        EconomyResponse credit = eco.depositPlayer("Alex", "world", 25.25);
        check(credit.transactionSuccess() && credit.balance == 25.25 && credit.amount == 25.25, "initial deposit");
        check(Economy.creations == 1 && Economy.attempts == 2, "create then retry once");
        check(eco.has("Alex", 25.25) && !eco.has("Alex", 25.26), "exact funds");
        rejected(eco.withdrawPlayer("Alex", 26));
        rejected(eco.depositPlayer("Alex", 80));
        check(eco.getBalance("Alex") == 25.25, "rejected writes preserve funds");
        EconomyResponse debit = eco.withdrawPlayer("Alex", 15.25);
        check(debit.transactionSuccess() && debit.balance == 10 && debit.amount == 15.25, "debit");

        for (boolean deposit : new boolean[]{true, false}) {
            Economy.reset(false);
            Economy.missingAfterCreate = true;
            rejected(deposit ? eco.depositPlayer("Alex", 10) : eco.withdrawPlayer("Alex", 10));
            check(Economy.attempts == 2 && Economy.creations == 1, "missing player retry bound");

            Economy.reset(true);
            Economy.balance = 25;
            Economy.missingAfterWrite = true;
            EconomyResponse written = deposit ? eco.depositPlayer("Alex", 10) : eco.withdrawPlayer("Alex", 10);
            check(written.transactionSuccess() && written.amount == 10, "successful transfer despite missing post-write balance");
            check(Economy.attempts == 1 && Economy.creations == 0, "do not replay or recreate after write");
            check(Economy.balance == (deposit ? 35 : 15), "exactly one write");
        }
    }

    private static class XP extends API {
        Account player;
        final GroupBank bank = new GroupBank("bank", 20, "Alex", "", 0, 0);
        XP() { super(null); bank.groupMembers.addMember("Alex", 1, 0); }
        @Override public Account getAccount(String name) { return "Alex".equals(name) ? player : null; }
        @Override public Account createAccount(String name) {
            if (!"Alex".equals(name)) return null;
            return player = new Account(name, 0, false, "", false, name);
        }
        @Override public GroupBank getGroupBank(String name) { return bank; }
        @Override public String getMsg(String key) { return key; }
    }

    private static void xp(Plugin plugin) throws Exception {
        Economy_XPBank xp = new Economy_XPBank(plugin);
        Field api = Economy_XPBank.class.getDeclaredField("api");
        api.setAccessible(true);
        api.set(xp, new XP());
        check(xp.getBalance("Alex") == 0 && !xp.has("Alex", 1), "missing XP account");
        rejected(xp.depositPlayer("unknown", 10));
        check(xp.depositPlayer("Alex", 15).balance == 15 && xp.has("Alex", 15), "deposit to new XP account");
        check(!xp.createPlayerAccount("Alex"), "no duplicate XP account");
        check(xp.isBankOwner("bank", "Alex").transactionSuccess(), "resolve bank owner by player");
        check(xp.isBankMember("bank", "Alex").transactionSuccess(), "resolve bank member by player");
        rejected(xp.depositPlayer("Alex", Integer.MAX_VALUE));
        rejected(xp.bankDeposit("bank", Integer.MAX_VALUE));
        check(xp.getBalance("Alex") == 15 && xp.bankBalance("bank").balance == 20, "no XP overflow");
    }

    public static void main(String[] args) throws Exception {
        LOG.setUseParentHandlers(false);
        Bukkit.setServer(mock(Server.class));
        Plugin plugin = mock(Plugin.class);
        essentials(plugin);
        xp(plugin);
        Economy_GoldIsMoney2 gold = new Economy_GoldIsMoney2(plugin);
        check(gold.bankHas("test", 42).transactionSuccess(), "exact bank funds");
        rejected(gold.bankHas("test", 43));
        rejected(gold.bankHas("absent", 1));
        Economy_Dosh dosh = new Economy_Dosh(plugin);
        check(dosh.getBanks().isEmpty() && dosh.isBankMember("a", "b").type == EconomyResponse.ResponseType.NOT_IMPLEMENTED
                && dosh.isBankOwner("a", "b").type == EconomyResponse.ResponseType.NOT_IMPLEMENTED, "unsupported banks");

        Economy_DigiCoin coins = new Economy_DigiCoin(plugin);
        check("1 coin".equals(coins.format(1)) && "2.5 coins".equals(coins.format(2.5)), "DigiCoin format");
        Economy.reset(true);
        for (net.milkbowl.vault.economy.Economy provider : new net.milkbowl.vault.economy.Economy[]{
                new Economy_Essentials(plugin), new Economy_XPBank(plugin), new Economy_TAEcon(plugin),
                coins, new Economy_CommandsEX(plugin), dosh, gold, new Economy_BOSE7(plugin),
                new Economy_Craftconomy3(plugin), new Economy_CurrencyCore(plugin), new Economy_EconXP(plugin),
                new Economy_GoldenChestEconomy(plugin), new Economy_Gringotts(plugin), new Economy_McMoney(plugin),
                new Economy_MiConomy(plugin), new Economy_MineConomy(plugin), new Economy_Minefaconomy(plugin),
                new Economy_MultiCurrency(plugin), new Economy_SDFEconomy(plugin), new Economy_eWallet(plugin),
                new Economy_iConomy6(plugin)}) {
            for (double invalid : new double[]{Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY}) {
                rejected(provider.withdrawPlayer("Alex", invalid));
                rejected(provider.depositPlayer("Alex", "world", invalid));
                for (EconomyResponse result : new EconomyResponse[]{
                        provider.bankHas("bank", invalid), provider.bankWithdraw("bank", invalid),
                        provider.bankDeposit("bank", invalid)}) {
                    check(!result.transactionSuccess() && result.amount == 0, "bank operation rejects invalid amounts");
                }
            }
        }
        check(Economy.attempts == 0, "invalid amounts do not reach Essentials");
        rejected(new Economy_XPBank(plugin).depositPlayer("Alex", 1d + Integer.MAX_VALUE));
        rejected(new Economy_TAEcon(plugin).withdrawPlayer("Alex", 1d + Integer.MAX_VALUE));
        System.out.println(checks + " economy adapter checks passed");
    }
}
