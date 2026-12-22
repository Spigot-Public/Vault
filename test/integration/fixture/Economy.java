package com.earth2me.essentials.api;
/** In-memory account only for the test player. */
public final class Economy {
  private static double balance = 1000;
  public static double getMoney(String name) {
    if (!"VaultTester".equals(name)) throw new AssertionError("Unknown account");
    return balance;
  }
  public static void add(String name,double value) {balance = getMoney(name) + value;}
  public static void subtract(String name,double value) {balance = getMoney(name) - value;}
  public static boolean playerExists(String name) {return "VaultTester".equals(name);}
}
