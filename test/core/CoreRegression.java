package net.milkbowl.vault;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import org.bukkit.OfflinePlayer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerJoinEvent;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import static net.milkbowl.vault.EconomyConversion.Result.*;

public class CoreRegression {
    private static int checks;
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
        checks++;
    }

    private static OfflinePlayer player(String name) {
        return (OfflinePlayer) Proxy.newProxyInstance(OfflinePlayer.class.getClassLoader(),
                new Class<?>[]{OfflinePlayer.class}, (p, m, a) -> {
            if ("getName".equals(m.getName())) return name;
            throw new AssertionError(m.getName());
        });
    }

    static final class Account implements InvocationHandler {
        double balance;
        int digits = -1, reads, attempts, creates;
        boolean exists, canCreate = true, refuse, lie, nullResponse, failRead;
        final Economy api = (Economy) Proxy.newProxyInstance(Economy.class.getClassLoader(),
                new Class<?>[]{Economy.class}, this);
        Account(double start, boolean existing) { balance = start; exists = existing; }

        @Override public Object invoke(Object p, Method m, Object[] a) {
            switch (m.getName()) {
                case "fractionalDigits": return digits;
                case "hasAccount": return exists;
                case "createPlayerAccount":
                    if (exists || creates++ != 0) throw new AssertionError("duplicate create");
                    return exists = canCreate;
                case "getBalance":
                    if (reads++ > 0 && failRead) throw new IllegalStateException("provider read failed");
                    return balance;
                case "withdrawPlayer":
                case "depositPlayer":
                    double n = (Double) a[1];
                    if (!exists || n <= 0 || !Double.isFinite(n) || attempts++ != 0) throw new AssertionError("unsafe transfer");
                    if (nullResponse) return null;
                    if (!refuse && !lie) balance += m.getName().equals("depositPlayer") ? n : -n;
                    return new EconomyResponse(n, balance, refuse ? EconomyResponse.ResponseType.FAILURE :
                            EconomyResponse.ResponseType.SUCCESS, null);
                default: throw new AssertionError(m.getName());
            }
        }
    }

    private static void copy(double amount, Account destination, EconomyConversion.Result result, int creates, int writes) {
        Account source = new Account(amount, true);
        check(EconomyConversion.copy(source.api, destination.api, player("Alex")) == result, result.name());
        check(destination.creates == creates && destination.attempts == writes, "create and write count");
        check(source.creates == 0 && source.attempts == 0, "source unchanged");
    }

    public static void main(String[] args) throws ReflectiveOperationException {
        Account a = new Account(50, false);
        copy(55.75, a, COPIED, 1, 1);
        check(a.balance == 55.75, "delta deposit");
        copy(1, a, SKIPPED, 1, 1);
        check(a.balance == 55.75, "preserve existing account");
        a = new Account(500, false);
        copy(250.25, a, COPIED, 1, 1);
        check(a.balance == 250.25, "delta withdrawal");
        copy(10, new Account(10, false), COPIED, 1, 0);
        copy(0, new Account(10, false), COPIED, 1, 1);
        copy(42, new Account(1, true), SKIPPED, 0, 0);
        copy(Double.NaN, new Account(1, false), INVALID_BALANCE, 0, 0);
        copy(Double.NEGATIVE_INFINITY, new Account(1, false), INVALID_BALANCE, 0, 0);
        copy(1, new Account(Double.POSITIVE_INFINITY, false), INVALID_BALANCE, 1, 0);
        a = new Account(1, false); a.refuse = true;
        copy(20, a, WRITE_FAILED, 1, 1);
        a = new Account(1, false); a.lie = true;
        copy(20, a, CHECK_FAILED, 1, 1);
        a = new Account(1, false); a.nullResponse = true;
        copy(20, a, WRITE_FAILED, 1, 1);
        a = new Account(1, false); a.canCreate = false;
        copy(20, a, CREATE_FAILED, 1, 0);
        a = new Account(1, false); a.digits = 0;
        copy(7.5, a, PRECISION_LOSS, 0, 0);
        copy(7, a, COPIED, 1, 1);
        a = new Account(0, false); a.digits = 2;
        copy(1.001, a, PRECISION_LOSS, 0, 0);
        copy(0.1 + 0.2, a, COPIED, 1, 1);
        check(a.balance == 0.3, "ignore floating-point noise");
        a = new Account(0, false); a.failRead = true;
        try {
            EconomyConversion.copy(new Account(42, true).api, a.api, player("Alex"));
            throw new AssertionError("uncertain write");
        } catch (IllegalStateException expected) {
            check(a.attempts == 1 && a.balance == 42, "no replay after failed verification");
        }
        check(EconomyConversion.copy(null, null, null) == MISSING_NAME, "missing player");
        check(EconomyConversion.copy(null, null, player(null)) == MISSING_NAME, "missing name");
        check(EconomyConversion.copy(null, null, player("  ")) == MISSING_NAME, "empty name");
        check(EconomyConversion.copy(new Account(1,false).api, null, player("Alex")) == SKIPPED, "no source account");
        check(Vault.class.getResource("VersionCheck.class") == null, "no version checker class");
        check(Vault.class.getResource("Vault$UpdateSession.class") == null, "no update session");
        check(Vault.class.getMethod("updateCheck", double.class).getReturnType() == double.class,
                "legacy callers can still link");
        check(!Vault.VaultListener.class.getMethod("onPlayerJoin", PlayerJoinEvent.class)
                .isAnnotationPresent(EventHandler.class), "no join notification handler");
        System.out.println(checks + " core checks passed");
    }
}
