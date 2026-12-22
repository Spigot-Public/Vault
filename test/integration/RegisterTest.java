/** Test-only loader for the original payment classes. Register 1.5's plugin uses obsolete Bukkit events. */
public final class RegisterTest extends org.bukkit.plugin.java.JavaPlugin {
  @Override public void onDisable() { com.nijikokun.register.payment.Methods.reset(); }
}
