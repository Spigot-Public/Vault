package com.earth2me.essentials.api;

import net.ess3.api.MaxMoneyException;

/** One-account test provider. No server or persisted balance is involved. */
public final class Economy {
    public static double balance;
    public static int attempts, creations;
    public static boolean exists, missingAfterCreate, missingAfterWrite;

    public static void reset(boolean present) {
        exists = present;
        missingAfterCreate = missingAfterWrite = false;
        attempts = creations = 0;
        balance = 0;
    }

    public static boolean playerExists(String player) {
        return exists;
    }

    public static boolean createNPC(String player) {
        creations++;
        exists = !missingAfterCreate;
        return true;
    }

    public static double getMoney(String player) throws UserDoesNotExistException {
        if (!exists) throw new UserDoesNotExistException(player);
        return balance;
    }

    public static boolean hasEnough(String player, double amount) throws UserDoesNotExistException {
        return getMoney(player) >= amount;
    }

    public static void add(String player, double amount) throws UserDoesNotExistException, MaxMoneyException {
        attempts++;
        if (getMoney(player) + amount > 100) throw new MaxMoneyException();
        balance += amount;
        if (missingAfterWrite) exists = false;
    }

    public static void subtract(String player, double amount) throws UserDoesNotExistException, NoLoanPermittedException {
        attempts++;
        if (!hasEnough(player, amount)) throw new NoLoanPermittedException();
        balance -= amount;
        if (missingAfterWrite) exists = false;
    }
}
