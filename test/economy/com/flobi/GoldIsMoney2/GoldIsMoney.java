package com.flobi.GoldIsMoney2;

public final class GoldIsMoney {
    public static boolean hasBankSupport() { return true; }
    public static boolean bankExists(String name) { return "test".equals(name); }
    public static double bankBalance(String name) { return 42; }
    public static boolean bankHas(String name, double amount) { return bankBalance(name) >= amount; }
}
