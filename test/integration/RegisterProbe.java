import com.nijikokun.register.payment.Method;
import com.nijikokun.register.payment.Methods;
import org.bukkit.entity.Player;

final class RegisterProbe {
  static void verify(VaultSmoke test, Player player, double opening) {
    test.check(Methods.hasMethod(), "Register has method");
    Method selected = Methods.getMethod();
    test.getLogger().info("Register selected " + selected.getName());
    test.check(Methods.getDependencies().contains("Vault"), "Register has Vault option");
    Method method = Methods.createMethod(test.getServer().getPluginManager().getPlugin("Vault"));
    test.check(method != null && Methods.getMethod() == selected, "Register retained active provider");
    test.getLogger().info("Register method " + method.getName() + " " + method.getClass().getName());
    test.check(method.getName().equals("Vault"), "Register chose Vault");
    String user = player.getName();
    test.check(method.hasAccount(user), "Register found player");
    Method.MethodAccount account = method.getAccount(user);
    test.check(account != null, "Register account handle");
    test.amount(account.balance(), opening, "Register opening");
    test.check(account.hasEnough(opening) && !account.hasEnough(opening + 0.01), "Register hasEnough");
    test.check(account.hasOver(opening - 0.01) && !account.hasOver(opening), "Register hasOver");
    test.check(account.hasUnder(opening + 0.01) && !account.hasUnder(opening), "Register hasUnder");
    test.check(account.add(2.50), "Register add");
    test.amount(account.balance(), opening + 2.5, "Register added");
    test.check(account.subtract(1.25), "Register subtract");
    test.amount(account.balance(), opening + 1.25, "Register subtracted");
    test.check(!account.subtract(opening + 1.26), "Register rejected overdraft");
    test.check(!account.divide(0), "Register rejected division by zero");
    test.check(!account.add(Double.NaN) && !account.subtract(-1.0), "Register rejected invalid amounts");
    test.amount(account.balance(), opening + 1.25, "Register unchanged after rejections");
    test.check(account.set(10), "Register set");
    test.check(account.multiply(3), "Register multiply");
    test.amount(account.balance(), 30, "Register multiplied");
    test.check(account.divide(2), "Register divide");
    test.amount(account.balance(), 15, "Register divided");
    test.check(account.set(opening), "Register restore");
    test.amount(account.balance(), opening, "Register restored");
    org.bukkit.plugin.PluginManager manager = test.getServer().getPluginManager();
    org.bukkit.plugin.Plugin loader = manager.getPlugin("Register");
    // Only restart the disposable fixture.
    if ("RegisterTest".equals(loader.getClass().getName())) {
      manager.disablePlugin(loader);
      test.check(!Methods.hasMethod(), "Register reset");
      manager.enablePlugin(loader);
      test.getServer().getScheduler().runTaskLater(test, () -> {
        test.getLogger().info("Register reconnected=" + Methods.hasMethod());
        Method after = Methods.createMethod(manager.getPlugin("Vault"));
        test.check(after != null, "Register method available after reset");
        test.amount(after.getAccount(user).balance(), opening, "Register post-reset balance");
      }, 3L);
    }
  }
}
