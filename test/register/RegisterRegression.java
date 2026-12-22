package net.milkbowl.vault;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collections;

import com.nijikokun.register.payment.Method.MethodAccount;
import com.nijikokun.register.payment.Method.MethodBankAccount;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import net.milkbowl.vault.economy.EconomyResponse.ResponseType;

/** Standalone contract checks against the bundled Register API and a simulated economy. */
public final class RegisterRegression {
    private static int checks;

    private static void check(boolean valid, String description) {
        if (!valid) throw new AssertionError(description);
        checks++;
    }

    private static final class Provider implements InvocationHandler {
        boolean enabled = true;
        boolean exists;
        boolean reject;
        boolean bankFailure;
        boolean missingBanks;
        boolean nullResponse;
        double player;
        double bank = 80;
        int attempts;
        int reads;
        int creations;

        EconomyResponse result(boolean success, double amount, double balance) {
            if (nullResponse) return null;
            return new EconomyResponse(amount, balance, success ? ResponseType.SUCCESS : ResponseType.FAILURE, "");
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            switch (method.getName()) {
                case "isEnabled": return enabled;
                case "hasAccount": return exists;
                case "createPlayerAccount":
                    creations++;
                    exists = true;
                    player = 25;
                    return true;
                case "getBalance":
                    reads++;
                    return player;
                case "hasBankSupport": return true;
                case "getBanks": return missingBanks ? null : Collections.singletonList("bank");
                case "isBankOwner": return result("owner".equals(args[1]), 0, bank);
                case "isBankMember": return result("member".equals(args[1]), 0, bank);
                case "bankBalance":
                    reads++;
                    return result(!bankFailure, 0, bank);
                case "withdrawPlayer":
                case "depositPlayer":
                case "bankDeposit":
                case "bankWithdraw":
                    double amount = (Double) args[1];
                    if (amount < 0 || !Double.isFinite(amount)) throw new AssertionError("bad provider amount");
                    attempts++;
                    boolean isBank = method.getName().startsWith("bank");
                    boolean credit = method.getName().equals("bankDeposit") || method.getName().equals("depositPlayer");
                    if (!reject && !nullResponse) {
                        if (isBank) bank += credit ? amount : -amount;
                        else player += credit ? amount : -amount;
                    }
                    return result(!reject, amount, isBank ? bank : player);
                default: throw new AssertionError("Unexpected economy operation " + method.getName());
            }
        }
    }

    public static void main(String[] args) {
        VaultEco absent = new VaultEco();
        absent.setPlugin(null);
        check(!absent.isCompatible(null) && !absent.hasBanks() && !absent.hasBank("bank"), "missing economy");
        check(!absent.createAccount("Alex", 5.0) && !absent.createAccount("Alex"), "missing economy creation");
        check(absent.getAccount("Alex") == null && absent.getBankAccount("bank", "owner") == null, "missing handles");
        check(!absent.new VaultAccount("Alex", null).set(1), "missing player provider");
        check(!absent.new VaultBankAccount("bank", null).set(1), "missing bank provider");

        Provider state = new Provider();
        Economy economy = (Economy) Proxy.newProxyInstance(Economy.class.getClassLoader(),
                new Class<?>[] { Economy.class }, state);
        VaultEco bridge = new VaultEco() {
            @Override
            Economy provider() { return state.enabled ? economy : null; }
        };
        check(!bridge.createAccount(null, 10.0) && !bridge.createAccount(" ", 10.0), "invalid name");
        check(!bridge.createAccount("Alex", null), "missing initial amount");
        double[] invalid = { -1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY };
        for (double value : invalid) check(!bridge.createAccount("Alex", value), "invalid opening amount");
        check(state.creations == 0, "invalid account requests have no effect");
        check(bridge.createAccount("Alex", 40.0) && state.player == 40 && state.attempts == 1, "starting balance credited");
        check(!bridge.createAccount("Alex", 0.0) && state.player == 40 && state.creations == 1, "existing account protected");
        state.exists = false;
        check(bridge.createAccount("Alex", 10.0) && state.player == 10 && state.attempts == 2, "starting balance debited");
        state.exists = false;
        check(bridge.createAccount("Alex", 25.0) && state.player == 25 && state.attempts == 2, "matching starting balance");
        state.exists = false;
        state.reject = true;
        check(!bridge.createAccount("Alex", 5.0) && state.player == 25, "rejected initial adjustment");
        state.reject = false;
        MethodAccount player = bridge.getAccount("Alex");
        check(player != null && player.balance() == 25, "player account");
        check(bridge.hasBank("bank") && !bridge.hasBank(null), "bank list");
        state.missingBanks = true;
        check(!bridge.hasBank("bank"), "null bank list");
        state.missingBanks = false;
        check(bridge.hasBankAccount("bank", "owner") && bridge.hasBankAccount("bank", "member"), "bank access");
        check(!bridge.hasBankAccount(null, "owner") && !bridge.hasBankAccount("bank", null), "invalid bank name");
        check(bridge.getBankAccount("bank", "outsider") == null, "bank membership");
        MethodBankAccount bank = bridge.getBankAccount("bank", "member");
        check(bank != null && bank.balance() == 80 && "bank".equals(bank.getBankName()), "bank account");
        int before = state.attempts;
        state.reject = true;
        check(!player.set(55) && player.balance() == 25 && state.attempts == before + 1, "failed player set");
        check(!bank.set(160) && bank.balance() == 80 && state.attempts == before + 2, "failed bank set");
        state.reject = false;
        check(player.set(50) && state.player == 50 && state.attempts == before + 3, "player single deposit");
        check(bank.set(30) && state.bank == 30 && state.attempts == before + 4, "bank single withdrawal");
        check(player.set(50) && bank.set(30) && state.attempts == before + 4, "unchanged balance");
        int reads = state.reads;
        check(player.divide(2) && state.player == 25 && state.reads == reads + 1, "one-read division");
        check(bank.multiply(2) && state.bank == 60 && state.reads == reads + 2, "one-read multiplication");
        check(bank.divide(3) && player.multiply(2) && state.bank == 20 && state.player == 50, "scaling");
        check(player.add(4) && player.subtract(2) && state.player == 52, "player deposits and withdrawals");
        check(bank.add(6) && bank.subtract(7) && state.bank == 19, "bank deposits and withdrawals");
        check(player.hasEnough(52) && player.hasOver(51) && player.hasUnder(53), "player comparisons");
        check(bank.hasEnough(19) && bank.hasOver(18) && bank.hasUnder(20), "bank comparisons");
        before = state.attempts;
        for (double value : invalid) {
            check(!player.set(value) && !player.add(value) && !player.subtract(value)
                    && !player.multiply(value) && !player.divide(value), "invalid player transaction");
            check(!bank.set(value) && !bank.add(value) && !bank.subtract(value)
                    && !bank.multiply(value) && !bank.divide(value), "invalid bank transaction");
        }
        check(!player.divide(0) && !bank.divide(-0.0), "zero divisor");
        check(!player.multiply(Double.MAX_VALUE) && !bank.divide(Double.MIN_VALUE), "overflow");
        state.bankFailure = true;
        check(bank.balance() == 0 && !bank.set(9) && !bank.multiply(2) && !bank.divide(2), "failed bank read");
        check(!bank.hasEnough(0) && !bank.hasUnder(99) && !bank.hasOver(0), "failed balance is not zero");
        state.bankFailure = false;
        state.nullResponse = true;
        check(!bank.set(5) && !bridge.hasBankAccount("bank", "member"), "missing response");
        state.nullResponse = false;
        state.player = Double.NaN;
        check(!player.set(20) && !player.multiply(2) && !player.hasUnder(1), "invalid player balance");
        check(state.attempts == before, "failed reads and invalid inputs made no transfers");
        state.player = -2;
        check(player.isNegative() && player.remove() && state.player == 0, "clear negative player balance");
        check(bank.remove() && state.bank == 0, "clear bank balance");
        state.enabled = false;
        check(!player.add(2) && !bank.subtract(2) && !player.set(1) && !bank.set(1), "provider disabled");
        System.out.println("Register checks passed: " + checks);
    }
}
