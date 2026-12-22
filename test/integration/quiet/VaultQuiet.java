import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.command.*;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.RegisteredListener;

public final class VaultQuiet extends JavaPlugin {
  @Override public boolean onCommand(CommandSender who, Command cmd, String label, String[] args) {
    if (!(who instanceof ConsoleCommandSender)) return true;
    Plugin v=Bukkit.getPluginManager().getPlugin("Vault");
    boolean registered=Bukkit.getPluginManager().getPermission("vault.update")!=null;
    if (!registered) {
      try {
        java.lang.reflect.Method method=v.getClass().getMethod("updateCheck",double.class);
        for(double value:new double[]{173d,174d,0d,1.2345d}) {
          if (((Double)method.invoke(v,value))!=value) throw new IllegalStateException("unexpected legacy value");
        }
        getLogger().info("Legacy updateCheck preserved input");
      }catch(ReflectiveOperationException e){throw new IllegalStateException(e);}
    }
    int tasks=0,joinHooks=0;
    for(BukkitTask t:Bukkit.getScheduler().getPendingTasks()) if(t.getOwner()==v) tasks++;
    for(RegisteredListener l:PlayerJoinEvent.getHandlerList().getRegisteredListeners()) if(l.getPlugin()==v) joinHooks++;
    boolean admin = Bukkit.getPluginManager().getPermission("vault.admin")!=null;
    getLogger().info("STATUS version="+v.getDescription().getVersion()+" update="+registered+" admin="+admin+" folder="+v.getDataFolder().exists()+" tasks="+tasks+" join="+joinHooks);
    return true;
  }
}
