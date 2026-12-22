import java.util.*;
import org.bukkit.*;
import org.bukkit.plugin.*;
import org.bukkit.plugin.java.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import net.milkbowl.vault.chat.Chat;
import net.milkbowl.vault.economy.*;
import net.milkbowl.vault.permission.Permission;
import com.massivecraft.massivecore.money.Money;
public final class VaultSmoke extends JavaPlugin {
  int passed;
  void check(boolean ok,String what) {
    getLogger().info((ok?"PASS ":"FAIL ")+what);
    if(!ok)throw new AssertionError(what);
    passed++;
  }
  void amount(double got, double target,String what) {
     check(Math.abs(got-target)<1e-6,what+" "+got+" expected="+target);
  }
  void limits(Economy e,Player a){
     for(double value:new double[]{Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 1.0e15}){
       for(String operation:new String[]{"has","deposit","withdraw"}){
         String label=operation+" "+value;
         try{
            boolean rejected="has".equals(operation)?!e.has(a,value):!("deposit".equals(operation)?e.depositPlayer(a,value):e.withdrawPlayer(a,value)).transactionSuccess();
            getLogger().info("LIMIT "+label+" "+(rejected?"REJECT":"ACCEPT"));
         }catch(Exception ex){getLogger().info("LIMIT "+label+" THREW "+ex.getClass().getName());}
       }
     }
  }
  <T> T service(Class<T> type) {
    ServicesManager m=Bukkit.getServicesManager();
    for(RegisteredServiceProvider<T> r:m.getRegistrations(type))
      getLogger().info("Reg "+type.getSimpleName()+" "+r.getPlugin().getName()+" "+r.getPriority()+" "+r.getProvider().getClass().getName());
    T result=m.load(type);
    check(result!=null,type.getSimpleName()+" registered");
    getLogger().info("Primary "+type.getSimpleName()+" "+result.getClass().getName());
    return result;
  }
  @Override public boolean onCommand(CommandSender who, Command cmd, String label, String[] args) {
    if(!(who instanceof ConsoleCommandSender)) return true;
    passed=0;
    try {
      boolean fresh=args[0].equals("fresh");
      for(String p:new String[]{"Vault","Essentials","LuckPerms","MassiveCore","Factions","MineagePouches","MineageNameTag","EssentialsChat"}){
        check(Bukkit.getPluginManager().isPluginEnabled(p),"enabled "+p);
      }
      Player a=Bukkit.getPlayerExact("VaultTester");
      check(a!=null && a.isOnline()&&!a.isOp(),"test player present and nonop");
      Economy econ=service(Economy.class);
      Permission perm=service(Permission.class);
      Chat chat=service(Chat.class);
      check(econ.isEnabled()&&econ.getName().toLowerCase().contains("essentials"),"active Essentials");
      check(perm.isEnabled()&&perm.getName().toLowerCase().contains("luckperms"),"active LP permissions");
      check(chat.isEnabled()&&chat.getName().toLowerCase().contains("luckperms"),"active LP chat");
      check(!perm.has(a,"vault.admin"),"no admin");
      check(perm.has(a,"vaultsmoke.allow"),"LP explicit grant");
      check(!perm.has(a,"vaultsmoke.disallow"),"LP explicit deny");
      check("default".equals(perm.getPrimaryGroup(a)),"primary group");
      getLogger().info("prefix="+chat.getPlayerPrefix(a)+", suffix="+chat.getPlayerSuffix(a));
      check("[Tester]".equals(chat.getPlayerPrefix(a)),"LP prefix");
      check("[End]".equals(chat.getPlayerSuffix(a)),"LP suffix");
      double start=fresh?1000.0:1010.25;
      amount(econ.getBalance(a),start,"opening balance");
      check(econ.hasAccount(a)&&econ.has(a,start)&&!econ.has(a,start+1),"account and funds");
      EconomyResponse plus=econ.depositPlayer(a,20.50);
      check(plus.transactionSuccess(),"deposit primary");
      amount(econ.getBalance(a),start+20.50,"deposit");
      EconomyResponse minus=econ.withdrawPlayer(a,10.25);
      check(minus.transactionSuccess(),"withdraw primary");
      amount(econ.getBalance(a),start+10.25,"withdraw");
      check(!econ.withdrawPlayer(a,start+100.0).transactionSuccess(),"overdraft rejected");
      amount(econ.getBalance(a),start+10.25,"after denied");
      check(Money.enabled(),"MassiveCore money enabled");
      amount(Money.get(a),start+10.25,"MassiveCore balance");
      check(Money.has(a,start+10.25)&&!Money.has(a,start+10.26),"MassiveCore funds");
      check(Money.despawn(a,null,2.25),"MassiveCore withdrawal");
      amount(econ.getBalance(a),start+8.0,"after MassiveCore withdrawal");
      check(Money.spawn(a,null,2.25),"MassiveCore deposit");
      amount(econ.getBalance(a),start+10.25,"after MassiveCore deposit");
      com.massivecraft.factions.entity.MPlayer fp=com.massivecraft.factions.entity.MPlayer.get(a);
      check(fp!=null,"Factions player resolved");
      check(com.massivecraft.factions.integration.Econ.charge(fp,1.25),"Factions charge");
      amount(econ.getBalance(a),start+9.0,"after Factions charge");
      check(!com.massivecraft.factions.integration.Econ.charge(fp,start+10.0),"Factions rejects overdraft");
      amount(econ.getBalance(a),start+9.0,"after denied Factions charge");
      check(econ.depositPlayer(a,1.25).transactionSuccess(),"restore Factions charge");
      amount(econ.getBalance(a),start+10.25,"after Factions refund");
      boolean fallback=false;
      for(RegisteredServiceProvider<Economy> r:Bukkit.getServicesManager().getRegistrations(Economy.class)){
        if(!r.getPlugin().getName().equals("Vault")||!r.getProvider().getName().contains("Essentials"))continue;
        Economy e=r.getProvider();
        fallback=true;
        check(e.isEnabled(),"bundled Essentials enabled");
        amount(e.getBalance(a),start+10.25,"adapter reads");
        check(e.depositPlayer(a.getName(),20.0).transactionSuccess(),"adapter deposit");
        amount(econ.getBalance(a),start+30.25,"primary cross-read");
        check(e.withdrawPlayer(a,20.0).transactionSuccess(),"adapter withdrawal");
        check(!e.withdrawPlayer(a,start+100).transactionSuccess(),"adapter rejects overdraft");
        check(!e.withdrawPlayer((String)null,1).transactionSuccess()&&!e.depositPlayer((String)null,1).transactionSuccess(),"adapter null rejection");
        check(!e.withdrawPlayer(a,-1).transactionSuccess()&&!e.depositPlayer(a,-1).transactionSuccess(),"adapter negative rejection");
        limits(e,a);
        amount(econ.getBalance(a),start+10.25,"after adapter operations");
      }
      check(fallback,"bundled Essentials registration");
      if(Bukkit.getPluginManager().getPlugin("Register")!=null)RegisterProbe.verify(this,a,start+10.25);
      check(Bukkit.getPluginCommand("vault-info")!=null&&Bukkit.getPluginCommand("vault-convert")!=null,"both commands registered");
      getLogger().info("DONE "+passed+" checks");
    } catch(Throwable t) {getLogger().severe("FAIL "+t);t.printStackTrace();}
    return true;
  }
}
