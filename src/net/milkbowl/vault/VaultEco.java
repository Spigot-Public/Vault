/* This file is part of Vault.

    Vault is free software: you can redistribute it and/or modify
    it under the terms of the GNU Lesser General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    Vault is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU Lesser General Public License for more details.

    You should have received a copy of the GNU Lesser General Public License
    along with Vault.  If not, see <http://www.gnu.org/licenses/>.
*/
package net.milkbowl.vault;

import java.util.List;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;

import org.bukkit.plugin.Plugin;

import com.nijikokun.register.payment.Method;

@SuppressWarnings("deprecation")
public class VaultEco implements Method {

    private Vault vault;

    private static boolean validName(String name) {
        return name != null && !name.trim().isEmpty();
    }

    private static boolean validAmount(double amount) {
        return amount >= 0 && Double.isFinite(amount);
    }

    private static boolean succeeded(EconomyResponse response) {
        return response != null && response.transactionSuccess();
    }

    private static Economy registered(Plugin plugin) {
        if (!(plugin instanceof Vault) || !plugin.isEnabled()) return null;
        Economy economy = plugin.getServer().getServicesManager().load(Economy.class);
        return economy != null && economy.isEnabled() ? economy : null;
    }

    // New handles follow the current service. Existing handles stay tied to their original provider.
    Economy provider() {
        return registered(vault);
    }

    public Vault getPlugin() {
        return vault;
    }

    public boolean isCompatible(Plugin plugin) {
        return registered(plugin) != null;
    }

    public void setPlugin(Plugin plugin) {
        vault = plugin instanceof Vault ? (Vault) plugin : null;
    }

    public String getName() {
        return vault == null ? "Vault" : vault.getDescription().getName();
    }

    public String getVersion() {
        return vault == null ? "" : vault.getDescription().getVersion();
    }

    public int fractionalDigits() {
        Economy economy = provider();
        return economy == null ? -1 : economy.fractionalDigits();
    }

    public String format(double amount) {
        Economy economy = provider();
        return economy == null ? Double.toString(amount) : economy.format(amount);
    }

    public boolean hasBanks() {
        Economy economy = provider();
        return economy != null && economy.hasBankSupport();
    }

    public boolean hasBank(String bank) {
        Economy economy = provider();
        if (!validName(bank) || economy == null || !economy.hasBankSupport()) return false;
        List<String> banks = economy.getBanks();
        return banks != null && banks.contains(bank);
    }

    private static boolean ownsOrShares(Economy economy, String bank, String name) {
        return validName(bank) && validName(name) && economy != null && economy.hasBankSupport()
                && (succeeded(economy.isBankOwner(bank, name)) || succeeded(economy.isBankMember(bank, name)));
    }

    public boolean hasBankAccount(String bank, String name) {
        return ownsOrShares(provider(), bank, name);
    }

    public boolean hasAccount(String name) {
        Economy economy = provider();
        return validName(name) && economy != null && economy.hasAccount(name);
    }

    private static boolean createPlayer(Economy economy, String name) {
        return validName(name) && economy != null && !economy.hasAccount(name) && economy.createPlayerAccount(name);
    }

    public boolean createAccount(String name) {
        return createPlayer(provider(), name);
    }

    public boolean createAccount(String name, Double amount) {
        if (amount == null || !validAmount(amount)) return false;
        Economy economy = provider();
        if (!createPlayer(economy, name)) return false;
        // Some economies give newly created players a configured starting balance.
        return new VaultAccount(name, economy).set(amount);
    }

    public MethodAccount getAccount(String name) {
        Economy economy = provider();
        if (!validName(name) || economy == null || !economy.hasAccount(name)) return null;
        return new VaultAccount(name, economy);
    }

    public MethodBankAccount getBankAccount(String bank, String name) {
        Economy economy = provider();
        return ownsOrShares(economy, bank, name) ? new VaultBankAccount(bank, economy) : null;
    }

    private static final class Account {
        private final String name;
        private final Economy economy;
        private final boolean bank;

        Account(String name, Economy economy, boolean bank) {
            this.name = name;
            this.economy = economy;
            this.bank = bank;
        }

        private boolean available() {
            return validName(name) && economy != null && economy.isEnabled() && (!bank || economy.hasBankSupport());
        }

        // Keep failed reads distinct from real zero balances for comparisons and updates.
        private double read() {
            if (!available()) return Double.NaN;
            if (!bank) {
                double balance = economy.getBalance(name);
                return Double.isFinite(balance) ? balance : Double.NaN;
            }
            EconomyResponse result = economy.bankBalance(name);
            return succeeded(result) && Double.isFinite(result.balance) ? result.balance : Double.NaN;
        }

        private double balance() {
            double current = read();
            return Double.isFinite(current) ? current : 0.0;
        }

        private boolean transfer(double amount, boolean deposit) {
            if (!validAmount(amount) || !available()) return false;
            if (bank) {
                return succeeded(deposit ? economy.bankDeposit(name, amount) : economy.bankWithdraw(name, amount));
            }
            return succeeded(deposit ? economy.depositPlayer(name, amount) : economy.withdrawPlayer(name, amount));
        }

        private boolean adjust(double current, double target) {
            if (!Double.isFinite(current) || !validAmount(target)) return false;
            if (current == target) return true;
            // A single delta avoids emptying the account if a subsequent deposit would fail.
            return transfer(Math.abs(target - current), target > current);
        }

        private boolean set(double amount) {
            return validAmount(amount) && adjust(read(), amount);
        }

        private boolean multiply(double amount) {
            if (!validAmount(amount)) return false;
            double current = read();
            return adjust(current, current * amount);
        }

        private boolean divide(double amount) {
            if (!validAmount(amount) || amount == 0) return false;
            double current = read();
            return adjust(current, current / amount);
        }
    }

    public class VaultAccount implements MethodAccount {
        private final Account account;

        public VaultAccount(String name, Economy economy) {
            account = new Account(name, economy, false);
        }

        public double balance() {
            return account.balance();
        }

        public boolean set(double amount) {
            return account.set(amount);
        }

        public boolean add(double amount) {
            return account.transfer(amount, true);
        }

        public boolean subtract(double amount) {
            return account.transfer(amount, false);
        }

        public boolean multiply(double amount) {
            return account.multiply(amount);
        }

        public boolean divide(double amount) {
            return account.divide(amount);
        }

        public boolean hasEnough(double amount) {
            return validAmount(amount) && account.read() >= amount;
        }

        public boolean hasOver(double amount) {
            return validAmount(amount) && account.read() > amount;
        }

        public boolean hasUnder(double amount) {
            return validAmount(amount) && account.read() < amount;
        }

        public boolean isNegative() {
            return account.read() < 0;
        }

        public boolean remove() {
            return account.set(0.0);
        }
    }

    public class VaultBankAccount implements MethodBankAccount {
        private final Account account;

        public VaultBankAccount(String bank, Economy economy) {
            account = new Account(bank, economy, true);
        }

        public String getBankName() {
            return account.name;
        }

        public int getBankId() {
            return -1;
        }

        public double balance() {
            return account.balance();
        }

        public boolean set(double amount) {
            return account.set(amount);
        }

        public boolean add(double amount) {
            return account.transfer(amount, true);
        }

        public boolean subtract(double amount) {
            return account.transfer(amount, false);
        }

        public boolean multiply(double amount) {
            return account.multiply(amount);
        }

        public boolean divide(double amount) {
            return account.divide(amount);
        }

        public boolean hasEnough(double amount) {
            return validAmount(amount) && account.read() >= amount;
        }

        public boolean hasOver(double amount) {
            return validAmount(amount) && account.read() > amount;
        }

        public boolean hasUnder(double amount) {
            return validAmount(amount) && account.read() < amount;
        }

        public boolean isNegative() {
            return account.read() < 0;
        }

        public boolean remove() {
            return account.set(0.0);
        }
    }
}
