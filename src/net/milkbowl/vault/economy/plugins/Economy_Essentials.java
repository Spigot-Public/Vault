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
package net.milkbowl.vault.economy.plugins;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

import net.milkbowl.vault.economy.AbstractEconomy;
import net.milkbowl.vault.economy.EconomyResponse;
import net.milkbowl.vault.economy.EconomyResponse.ResponseType;

import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.plugin.Plugin;

import com.earth2me.essentials.Essentials;
import com.earth2me.essentials.api.Economy;
import com.earth2me.essentials.api.NoLoanPermittedException;
import com.earth2me.essentials.api.UserDoesNotExistException;

public class Economy_Essentials extends AbstractEconomy {

    private final String name = "Essentials Economy";
    private final Logger log;
    private Plugin plugin = null;
    private Essentials ess = null;

    public Economy_Essentials(Plugin plugin) {
        this.plugin = plugin;
        this.log = plugin.getLogger();
        Bukkit.getServer().getPluginManager().registerEvents(new EconomyServerListener(this), plugin);

        // Load Plugin in case it was loaded before
        if (ess == null) {
            Plugin essentials = plugin.getServer().getPluginManager().getPlugin("Essentials");
            if (essentials != null && essentials.isEnabled()) {
                ess = (Essentials) essentials;
                log.info(String.format("[Economy] %s hooked.", name));
            }
        }
    }

    @Override
    public boolean isEnabled() {
        if (ess == null) {
            return false;
        } else {
            return ess.isEnabled();
        }
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public double getBalance(String playerName) {
        if (playerName == null || playerName.isEmpty()) return 0;
        double balance;

        try {
            balance = Economy.getMoney(playerName);
        } catch (UserDoesNotExistException e) {
            createPlayerAccount(playerName);
            balance = 0;
        }

        return balance;
    }

    @Override
    public boolean createPlayerAccount(String playerName) {
        if (playerName == null || playerName.isEmpty() || hasAccount(playerName)) {
            return false;
        }
        return Economy.createNPC(playerName);
    }

    @Override
    public EconomyResponse withdrawPlayer(String playerName, double amount) {
        return transact(playerName, amount, false, 2);
    }

    public EconomyResponse tryDepositPlayer(String playerName, double amount, int tries) {
        return transact(playerName, amount, true, tries);
    }

    private EconomyResponse transact(String playerName, double amount, boolean deposit, int attempts) {
        if (playerName == null || playerName.isEmpty()) {
            return new EconomyResponse(0, 0, ResponseType.FAILURE, "Player name is required.");
        }
        if (!Amounts.valid(amount)) return Amounts.invalid();
        if (attempts <= 0) {
            return new EconomyResponse(0, 0, ResponseType.FAILURE, "Failed to deposit amount.");
        }

        // Only a missing account during the write may require a retry.
        for (int remaining = attempts; ; remaining--) {
            try {
                if (deposit) {
                    Economy.add(playerName, amount);
                } else {
                    Economy.subtract(playerName, amount);
                }
                break;
            } catch (UserDoesNotExistException e) {
                if (remaining <= 1 || !createPlayerAccount(playerName)) {
                    return new EconomyResponse(0, 0, ResponseType.FAILURE, "User does not exist");
                }
            } catch (NoLoanPermittedException e) {
                return new EconomyResponse(0, readBalance(playerName), ResponseType.FAILURE, "Loan was not permitted");
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                // EssentialsX adds a checked MaxMoneyException absent in classic Essentials.
                if (!"net.ess3.api.MaxMoneyException".equals(e.getClass().getName())) {
                    throw new IllegalStateException("Essentials transaction failed", e);
                }
                return new EconomyResponse(0, readBalance(playerName), ResponseType.FAILURE, "Balance limit exceeded");
            }
        }

        // A completed transaction must never be retried because a balance read failed.
        return new EconomyResponse(amount, readBalance(playerName), ResponseType.SUCCESS, null);
    }

    private double readBalance(String playerName) {
        try {
            return Economy.getMoney(playerName);
        } catch (UserDoesNotExistException e) {
            log.warning("Essentials account disappeared during balance lookup for " + playerName);
            return 0;
        }
    }

    @Override
    public EconomyResponse depositPlayer(String playerName, double amount) {
        return tryDepositPlayer(playerName, amount, 2);
    }

    public class EconomyServerListener implements Listener {
        Economy_Essentials economy = null;

        public EconomyServerListener(Economy_Essentials economy) {
            this.economy = economy;
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onPluginEnable(PluginEnableEvent event) {
            if (economy.ess == null) {
                Plugin essentials = event.getPlugin();

                if (essentials.getDescription().getName().equals("Essentials")) {
                    economy.ess = (Essentials) essentials;
                    log.info(String.format("[Economy] %s hooked.", economy.name));
                }
            }
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onPluginDisable(PluginDisableEvent event) {
            if (economy.ess != null) {
                if (event.getPlugin().getDescription().getName().equals("Essentials")) {
                    economy.ess = null;
                    log.info(String.format("[Economy] %s unhooked.", economy.name));
                }
            }
        }
    }

    @Override
    public String format(double amount) {
        return Economy.format(amount);
    }

    @Override
    public String currencyNameSingular() {
        return "";
    }

    @Override
    public String currencyNamePlural() {
        return "";
    }

    @Override
    public boolean has(String playerName, double amount) {
        if (playerName == null || playerName.isEmpty() || !Amounts.valid(amount)) return false;
        try {
            return Economy.hasEnough(playerName, amount);
        } catch (UserDoesNotExistException e) {
            return false;
        }
    }

    @Override
    public EconomyResponse createBank(String name, String player) {
        return new EconomyResponse(0, 0, ResponseType.NOT_IMPLEMENTED, "Essentials Eco does not support bank accounts!");
    }

    @Override
    public EconomyResponse deleteBank(String name) {
        return new EconomyResponse(0, 0, ResponseType.NOT_IMPLEMENTED, "Essentials Eco does not support bank accounts!");
    }

    @Override
    public EconomyResponse bankHas(String name, double amount) {
        return new EconomyResponse(0, 0, ResponseType.NOT_IMPLEMENTED, "Essentials Eco does not support bank accounts!");
    }

    @Override
    public EconomyResponse bankWithdraw(String name, double amount) {
        return new EconomyResponse(0, 0, ResponseType.NOT_IMPLEMENTED, "Essentials Eco does not support bank accounts!");
    }

    @Override
    public EconomyResponse bankDeposit(String name, double amount) {
        return new EconomyResponse(0, 0, ResponseType.NOT_IMPLEMENTED, "Essentials Eco does not support bank accounts!");
    }

    @Override
    public EconomyResponse isBankOwner(String name, String playerName) {
        return new EconomyResponse(0, 0, ResponseType.NOT_IMPLEMENTED, "Essentials Eco does not support bank accounts!");
    }

    @Override
    public EconomyResponse isBankMember(String name, String playerName) {
        return new EconomyResponse(0, 0, ResponseType.NOT_IMPLEMENTED, "Essentials Eco does not support bank accounts!");
    }

    @Override
    public EconomyResponse bankBalance(String name) {
        return new EconomyResponse(0, 0, ResponseType.NOT_IMPLEMENTED, "Essentials Eco does not support bank accounts!");
    }

    @Override
    public List<String> getBanks() {
        return new ArrayList<String>();
    }

    @Override
    public boolean hasBankSupport() {
        return false;
    }

    @Override
    public boolean hasAccount(String playerName) {
        return playerName != null && !playerName.isEmpty() && Economy.playerExists(playerName);
    }

	@Override
	public int fractionalDigits() {
		return -1;
	}
	
    @Override
    public boolean hasAccount(String playerName, String worldName) {
        return hasAccount(playerName);
    }

    @Override
    public double getBalance(String playerName, String world) {
        return getBalance(playerName);
    }

    @Override
    public boolean has(String playerName, String worldName, double amount) {
        return has(playerName, amount);
    }

    @Override
    public EconomyResponse withdrawPlayer(String playerName, String worldName, double amount) {
        return withdrawPlayer(playerName, amount);
    }

    @Override
    public EconomyResponse depositPlayer(String playerName, String worldName, double amount) {
        return depositPlayer(playerName, amount);
    }

    @Override
    public boolean createPlayerAccount(String playerName, String worldName) {
        return createPlayerAccount(playerName);
    }
}
