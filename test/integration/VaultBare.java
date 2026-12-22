import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.*;
import org.bukkit.plugin.java.JavaPlugin;
import net.milkbowl.vault.chat.Chat;
import net.milkbowl.vault.permission.Permission;
import net.milkbowl.vault.economy.*;
import java.lang.reflect.*;
public class VaultBare extends JavaPlugin {
    static final class Fake implements InvocationHandler {
      Map<UUID,Double> balances;
      Map<Integer,Integer> writesPerTick=new TreeMap<>();
      Object batch(String op,Object[] args) {
        if(!Bukkit.isPrimaryThread())throw new AssertionError("not on main thread");
        OfflinePlayer user=(OfflinePlayer)args[0];
        UUID id=user.getUniqueId();
        if(user.getName()==null)throw new AssertionError("player name unavailable");
        switch(op){
          case "hasAccount":return balances.containsKey(id);
          case "createPlayerAccount":if(balances.containsKey(id))throw new AssertionError("duplicate create");creates++;balances.put(id,0.5);return true;
          case "getBalance":return balances.get(id);
          case "depositPlayer":
            writes++;
            int tick=net.minecraft.server.v1_8_R3.MinecraftServer.currentTick;
            writesPerTick.put(tick,writesPerTick.getOrDefault(tick,0)+1);
            double delta=(Double)args[args.length-1];
            balances.put(id,balances.get(id)+delta);
            return new EconomyResponse(delta,balances.get(id),EconomyResponse.ResponseType.SUCCESS,null);
          default:throw new AssertionError("API "+op);
        }
      }
      String name;
      boolean available=true, exists, rejectCreate, rejectTransfer, misreport;
      int creates,writes;
      double balance;
      UUID owner;
      Fake(String name,Player p,double b,boolean ex){this.name=name;this.balance=b;this.exists=ex;owner=p.getUniqueId();}
      void register(JavaPlugin plug){
        Economy econ=(Economy)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{Economy.class},this);
        Bukkit.getServicesManager().register(Economy.class,econ,plug,ServicePriority.Normal);
      }
      @Override public Object invoke(Object proxy,Method m,Object[] args) {
        String op=m.getName(); Object user=args==null||args.length==0?null:args[0];
        if(balances!=null && user instanceof OfflinePlayer)return batch(op,args);
        boolean ours=user instanceof OfflinePlayer?owner.equals(((OfflinePlayer)user).getUniqueId()):"VaultTester".equalsIgnoreCase(String.valueOf(user));
        switch(op) {
          case "getName":case "toString":return name;
          case "equals":return proxy==user;
          case "hashCode":return System.identityHashCode(proxy);
          case "fractionalDigits":return 2;
          case "isEnabled":return available;
          case "hasAccount":return exists&&ours;
          case "createPlayerAccount":if(!ours||exists)throw new AssertionError("Unexpected create");creates++;if(rejectCreate)return false;exists=true;return true;
          case "getBalance":return balance;
          case "withdrawPlayer":case "depositPlayer":
            if(!ours)throw new AssertionError("Wrong player");
            writes++;
            double delta=(Double)args[args.length-1];
            if(!exists||rejectTransfer)return new EconomyResponse(0,balance,EconomyResponse.ResponseType.FAILURE,"fake denied");
            if(!misreport)balance+=op.startsWith("withdraw")?-delta:delta;
            return new EconomyResponse(delta,balance,EconomyResponse.ResponseType.SUCCESS,null);
          default:throw new UnsupportedOperationException(op);
        }
      }
    }
    Fake src,dst,decoy;
    int n;
    void test(boolean ok,String desc){if(!ok)throw new AssertionError(desc);getLogger().info("PASS "+desc);n++;}
    void setup(Player p,String kind){
      Bukkit.getServicesManager().unregisterAll(this);
      src=new Fake("QA From",p,25.75,true);
      dst=new Fake("QA To",p,0.5,false);
      switch(kind){
        case "skip":dst.exists=true;break;
        case "subtract":dst.balance=40.75;break;
        case "failcreate":dst.rejectCreate=true;break;
        case "deny":dst.rejectTransfer=true;break;
        case "lie":dst.misreport=true;break;
        case "offline":dst.available=false;break;
        case "duplicate":decoy=new Fake("QA To",p,6.25,false);decoy.register(this);break;
      }
      src.register(this);dst.register(this);
    }
    @Override public boolean onCommand(CommandSender s,Command cmd,String name,String[] a) {
      if(!(s instanceof ConsoleCommandSender))return true;
      try {
        Player p=Bukkit.getPlayerExact("VaultTester");
        if("batch".equals(a[0])){
          setup(p,"normal");
          src.balances=new HashMap<>();dst.balances=new HashMap<>();
          int i=0;
          for(Player online:Bukkit.getOnlinePlayers()){online.saveData();src.balances.put(online.getUniqueId(),20.75+(i++));}
          test(src.balances.size()==32,"32 test accounts online");
          test(Bukkit.getOfflinePlayers().length==32,"32 saved accounts");
          Bukkit.dispatchCommand(s,"vault-convert QAFrom QATo");
          Bukkit.dispatchCommand(s,"vault-convert QAFrom QATo");
          if("cancel".equals(a[1]))Bukkit.getServicesManager().unregisterAll(this);
        }else if("verifybatch".equals(a[0])){
          getLogger().info("BATCH "+a[1]+" writes="+dst.writes+" perTick="+dst.writesPerTick);
          test(src.writes==0&&src.creates==0,"source unchanged");
          if(!"cancel".equals(a[1])){
            test(dst.writes==32 && dst.creates==32,"exactly 32 writes and creations");
            test(dst.balances.equals(src.balances),"all balances copied exactly");
            if("check".equals(a[1])){
              test(dst.writesPerTick.size()>=2,"spread over multiple ticks");
              test(Collections.max(dst.writesPerTick.values())<=25,"batch limit");
            }
          }else test(dst.writes==0 && dst.creates==0,"removed provider not used");
        }else if("bare".equals(a[0])) {
          p.saveData();
          ServicesManager sm=Bukkit.getServicesManager();
          test(sm.load(Economy.class)==null,"no economy");
          test(sm.load(Chat.class)==null,"no chat");
          Permission perm=sm.load(Permission.class);
          test(perm!=null&&perm.getName().equals("SuperPerms"),"SuperPerms fallback");
          test(perm.hasSuperPermsCompat()&&!perm.hasGroupSupport(),"capability");
          test(!perm.has(p,"vault.admin"),"nonop default");
          test(!perm.playerHas("world",p.getName(),"vaultbare.node"),"default deny");
          test(perm.playerAddTransient(p,"vaultbare.node"),"transient add");
          test(perm.playerHas("world",p.getName(),"vaultbare.node"),"transient available");
          getLogger().info("PARTIAL "+perm.playerHas("world","VaultTest","vaultbare.node"));
          test(perm.playerRemoveTransient(p,"vaultbare.node"),"transient remove");
          test(!perm.playerHas("world",p.getName(),"vaultbare.node"),"transient gone");
          try{
            String group=perm.getPrimaryGroup(p);
            String[] groups=perm.getPlayerGroups(p);
            getLogger().info("GROUP "+group+" "+Arrays.toString(groups));
            test((group==null||group.isEmpty())&&groups.length==0,"empty fallback groups");
          }catch(UnsupportedOperationException old){getLogger().info("GROUP unsupported");}
        } else if("post".equals(a[0])) {
          getLogger().info("OBSERVED "+a[1]+" source="+src.balance+" destination="+dst.balance+" creates="+dst.creates+" writes="+dst.writes+" other="+(decoy==null?0:decoy.writes));
          test(src.balance==25.75&&src.writes==0,"source unchanged "+a[1]);
          switch(a[1]){
            case "normal":case "repeat":case "subtract":test(dst.balance==25.75&&dst.creates==1&&dst.writes==1,"one "+a[1]);break;
            case "deny":case "lie":test(dst.balance==0.5&&dst.creates==1&&dst.writes==1,"rejected "+a[1]);break;
            case "skip":test(dst.balance==0.5&&dst.creates==0&&dst.writes==0,"skip existing");break;
          }
        } else if("setup".equals(a[0]))setup(p,a[1]);
        else if("finish".equals(a[0]))getLogger().info("DONE "+n+" checks");
      }catch(Throwable t){getLogger().severe("FAIL "+t);t.printStackTrace();}
      return true;
    }
}
