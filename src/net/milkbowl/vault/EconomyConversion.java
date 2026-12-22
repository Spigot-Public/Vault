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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.StringJoiner;
import java.util.logging.Level;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicesManager;
import org.bukkit.scheduler.BukkitRunnable;

/** Copy missing accounts on the server thread. Provider APIs are not generally thread-safe. */
final class EconomyConversion extends BukkitRunnable {
    private static final int BATCH = 25;
    private static final long BUDGET_NANOS = 2_000_000L;

    private final Vault plugin;
    private final CommandSender sender;
    private final Economy from;
    private final Economy to;
    private final OfflinePlayer[] players;
    private int next, converted, skipped, failed;

    private EconomyConversion(Vault plugin, CommandSender sender, Economy from, Economy to, OfflinePlayer[] players) {
        this.plugin = plugin;
        this.sender = sender;
        this.from = from;
        this.to = to;
        this.players = players;
    }

    static EconomyConversion prepare(Vault plugin, CommandSender sender, String[] args) {
        Collection<RegisteredServiceProvider<Economy>> registrations =
                plugin.getServer().getServicesManager().getRegistrations(Economy.class);
        if (registrations == null || registrations.size() < 2) {
            sender.sendMessage("You must have at least 2 economies loaded to convert.");
            return null;
        }
        if (args.length != 2) {
            sender.sendMessage("You must specify only the economy to convert from and the economy to convert to. (names should not contain spaces)");
            return null;
        }
        if (args[0].equalsIgnoreCase(args[1])) {
            sender.sendMessage("Choose two different economies.");
            return null;
        }
        Economy[] selected = new Economy[2];
        StringJoiner names = new StringJoiner(", ");
        for (RegisteredServiceProvider<Economy> registration : registrations) {
            Economy service = registration.getProvider();
            if (!registration.getPlugin().isEnabled() || !service.isEnabled()) continue;
            String name = service.getName().replace(" ", "");
            names.add(name);
            for (int i = 0; i < 2; i++) {
                if (!name.equalsIgnoreCase(args[i])) continue;
                if (selected[i] != null && selected[i] != service) {
                    sender.sendMessage("Multiple active providers have the name " + name + ". Conversion cancelled.");
                    return null;
                }
                selected[i] = service;
            }
        }
        for (int i = 0; i < 2; i++) {
            if (selected[i] == null) {
                sender.sendMessage("Could not find an enabled economy named " + args[i] + ".");
                sender.sendMessage("Valid economies are: " + names);
                return null;
            }
        }
        if (selected[0] == selected[1]) {
            sender.sendMessage("Choose two different economies.");
            return null;
        }
        return new EconomyConversion(plugin, sender, selected[0], selected[1], plugin.getServer().getOfflinePlayers());
    }

    private boolean providersAvailable() {
        ServicesManager manager = plugin.getServer().getServicesManager();
        boolean source = false, destination = false;
        for (RegisteredServiceProvider<Economy> registration : manager.getRegistrations(Economy.class)) {
            if (!registration.getPlugin().isEnabled()) continue;
            if (registration.getProvider() == from) source = true;
            if (registration.getProvider() == to) destination = true;
        }
        return source && destination && from.isEnabled() && to.isEnabled();
    }

    enum Result { SKIPPED, COPIED, MISSING_NAME, INVALID_BALANCE, PRECISION_LOSS, CREATE_FAILED, WRITE_FAILED, CHECK_FAILED }

    static Result copy(Economy source, Economy destination, OfflinePlayer player) {
        // Many legacy providers key accounts by name, even in the OfflinePlayer overloads.
        String name = player == null ? null : player.getName();
        if (name == null || name.trim().isEmpty()) return Result.MISSING_NAME;
        if (!source.hasAccount(player) || destination.hasAccount(player)) return Result.SKIPPED;
        double expected = source.getBalance(player);
        if (!Double.isFinite(expected)) return Result.INVALID_BALANCE;
        // Integer currencies and limited-precision providers can silently truncate a deposit.
        // Reject lossy conversions before the account is created, allowing one unit of floating-point noise.
        int digits = destination.fractionalDigits();
        if (digits >= 0) {
            BigDecimal value = BigDecimal.valueOf(expected);
            if (value.scale() > digits) {
                double rounded = value.setScale(digits, RoundingMode.HALF_EVEN).doubleValue();
                if (!matches(rounded, expected)) return Result.PRECISION_LOSS;
                expected = rounded;
            }
        }
        if (!destination.createPlayerAccount(player)) return Result.CREATE_FAILED;
        double balance = destination.getBalance(player);
        if (!Double.isFinite(balance)) return Result.INVALID_BALANCE;
        double delta = BigDecimal.valueOf(expected).subtract(BigDecimal.valueOf(balance)).doubleValue();
        if (!Double.isFinite(delta)) return Result.INVALID_BALANCE;
        if (delta != 0.0) {
            EconomyResponse result = delta > 0 ? destination.depositPlayer(player, delta)
                    : destination.withdrawPlayer(player, -delta);
            if (result == null || !result.transactionSuccess()) return Result.WRITE_FAILED;
        }
        // Do not retry an uncertain write. A provider can change the account and then fail.
        if (!destination.hasAccount(player)) return Result.CHECK_FAILED;
        double actual = destination.getBalance(player);
        return matches(actual, expected) ? Result.COPIED : Result.CHECK_FAILED;
    }

    private static boolean matches(double actual, double expected) {
        return actual == expected || (Double.isFinite(actual) && actual != 0.0 && expected != 0.0 &&
                Math.abs(actual - expected) <= Math.min(Math.ulp(expected), 1.0e-9));
    }

    @Override public void run() {
        OfflinePlayer player = null;
        try {
            if (!providersAvailable()) {
                finish("Conversion stopped because an economy was disabled or unregistered.");
                return;
            }
            long start = System.nanoTime();
            int count = 0;
            while (next < players.length && count++ < BATCH) {
                player = players[next++];
                Result result = copy(from, to, player);
                if (result == Result.COPIED) converted++;
                else if (result == Result.SKIPPED) skipped++;
                else {
                    failed++;
                    plugin.getLogger().warning("Conversion needs review for " +
                            (player == null ? "missing player" : player.getUniqueId()) + ": " + result);
                }
                if (System.nanoTime() - start >= BUDGET_NANOS) break;
            }
        } catch (RuntimeException | LinkageError ex) {
            String detail = player == null ? " while checking providers." :
                    " for " + player.getUniqueId() + ". Verify the destination account before retrying.";
            plugin.getLogger().log(Level.WARNING, "Conversion stopped" + detail, ex);
            finish("Conversion stopped after a provider error. Review the log before retrying.");
            return;
        }
        if (next == players.length) {
            finish(failed == 0 ? "Conversion complete. Please verify the data before use."
                    : "Conversion finished with failures. Review affected accounts before retrying.");
        }
    }

    private void finish(String message) {
        cancel();
        plugin.conversionEnded(this);
        String summary = message + " Converted: " + converted + ", skipped: " + skipped +
                ", failed: " + failed + ", unverified: " + (players.length - converted - skipped - failed) + ".";
        sender.sendMessage(summary);
        if (sender != plugin.getServer().getConsoleSender()) plugin.getLogger().info(summary);
    }
}
