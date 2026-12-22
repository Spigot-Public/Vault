import java.lang.reflect.Proxy;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;
import java.util.logging.Logger;
import me.clip.placeholderapi.PlaceholderAPIPlugin;
import me.clip.placeholderapi.expansion.Cacheable;
import me.clip.placeholderapi.expansion.Configurable;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.milkbowl.vault.chat.Chat;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.permission.Permission;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Server;
import org.bukkit.plugin.*;

/** Uses the actual expansion, PAPI expansion API, Bukkit API, and custom Vault.
 * The PAPI plugin singleton, Bukkit server, service registry and providers are fixtures.
 * No server or account files are involved.
 */
public final class Contract {
    static String className;
    static boolean baseline;
    static int tested, failures;
    static PlaceholderExpansion exp;
    static final Logger logger = Logger.getAnonymousLogger();
    static final Map<Class<?>, RegisteredServiceProvider<?>> registry = new HashMap<>();
    static final UUID uuid = UUID.randomUUID();
    static final AtomicInteger reads = new AtomicInteger();
    static final ThreadLocal<Double> threadBalance = new ThreadLocal<>();
    static boolean installed = true, vaultEnabled = true, economyEnabled = true;
    static int digits = 2;
    static double balance = 4321.789;
    static Providers.Groups permissions;
    static Providers.Metadata chat;
    static Plugin owner;
    static OfflinePlayer player;
    static boolean providerThrown, linkageThrown, account=true, online;
    static <T> T mock(Class<T> t, BiFunction<String,Object[],Object> dispatch) {
        Object result = Proxy.newProxyInstance(t.getClassLoader(),new Class<?>[]{t},(obj,m,args) -> {
            switch (m.getName()) {
                case "hashCode": return System.identityHashCode(obj);
                case "equals": return obj == args[0];
                case "toString": return "Synthetic " + t.getSimpleName();
                default: return dispatch.apply(m.getName(), args);
            }
        });
        return t.cast(result);
    }
    static Economy money(final double offset) {
        return mock(Economy.class, (m,args) -> {
            switch (m) {
                case "isEnabled": return economyEnabled;
                case "getName": return "Synthetic economy";
                case "hasAccount": return account;
                case "fractionalDigits": return digits;
                case "getBalance":
                    if (providerThrown) throw new IllegalStateException("Synthetic economy failure");
                    if (linkageThrown) throw new NoSuchMethodError("Synthetic method absent");
                    reads.incrementAndGet();
                    return offset + (threadBalance.get() == null ? balance : threadBalance.get());
                default: throw new AssertionError("Unexpected economy method " + m);
            }
        });
    }
    static <T> void bind(Class<T> t,T v) {
        if (v == null) registry.remove(t);
        else registry.put(t,new RegisteredServiceProvider<>(t,v,ServicePriority.Normal,owner));
    }
    static void installServices(){
        permissions = new Providers.Groups();
        chat = new Providers.Metadata(permissions);
        bind(Permission.class,permissions);
        bind(Chat.class,chat);
        bind(Economy.class,money(0));
    }
    static void boot(){
        logger.setUseParentHandlers(false);
        player = mock(OfflinePlayer.class,(m,a) -> {
            switch (m) {
                case "getName": return "OfflineTester";
                case "isOnline": return online;
                case "hasPlayedBefore":return true;
                case "getPlayer":return null;
                case "getUniqueId":return uuid;
                default: throw new AssertionError("Unexpected player lookup " + m);
            }
        });
        owner = mock(Plugin.class,(m,a)->{
            switch (m) {
                case "getName":return "Vault";
                case "getLogger":return logger;
                case "isEnabled":return vaultEnabled;
                case "getServer":return Bukkit.getServer();
                default:throw new AssertionError("Unexpected plugin method " + m);
            }
        });
        PluginManager pm = mock(PluginManager.class,(m,a)->{
            switch (m) {
                case "getPlugin":return installed && "Vault".equals(a[0]) ? owner : null;
                case "isPluginEnabled":return installed && vaultEnabled && (a[0]==owner||"Vault".equals(a[0]));
                default:throw new AssertionError("Unexpected manager method " + m);
            }
        });
        ServicesManager services = mock(ServicesManager.class, (m,a) -> {
            RegisteredServiceProvider<?> r = registry.get(a[0]);
            switch (m) {
                case "load": return r==null?null:r.getProvider();
                case "getRegistration":return r;
                case "getRegistrations":return r==null?Collections.emptyList():Collections.singletonList(r);
                case "isProvidedFor":return r!=null;
                default:throw new AssertionError("Unexpected service method "+m);
            }
        });
        Bukkit.setServer(mock(Server.class,(m,a)->{
            switch (m) {
                case "getLogger":return logger;
                case "getName":return "Synthetic";
                case "getVersion":case "getBukkitVersion":return "1.8.8-R0.1-SNAPSHOT";
                case "getPluginManager":return pm;
                case "getServicesManager":return services;
                case "isPrimaryThread":return true;
                default:throw new AssertionError("Unexpected server method " + m);
            }
        }));
        installServices();
    }
    static void check(boolean value,String description) {
        tested++;
        if(!value) { failures++; System.out.println("FAIL: "+description); }
    }
    static void equal(Object actual,Object expected,String description) {
        check(Objects.equals(actual,expected),description+" expected=["+expected+"] got=["+actual+"]");
    }
    static String query(String key){
        try { return exp.onRequest(player,key); }
        catch (RuntimeException|LinkageError e) {return "THREW " + e.getClass().getSimpleName();}
    }
    static void eq(String key,String expected){ equal(query(key),expected,key); }
    static void failClosed(String key) {
        String v=query(key);
        check(v==null || v.isEmpty(),key+" should be unavailable or empty, got ["+v+"]");
    }
    static void safe(String key) {
        String v=query(key);
        check(v==null|| !v.startsWith("THREW "), key+" should not throw, got ["+v+"]");
    }
    static PlaceholderExpansion create() throws Exception {
        return (PlaceholderExpansion)Class.forName(className).getConstructor().newInstance();
    }
    static void metadata() throws Exception {
        exp=create();
        equal(exp.getIdentifier(),"vault","identifier");
        equal(exp.getVersion(),baseline?"1.8.3":"1.0.0","version");
        equal(exp.getRequiredPlugin(),"Vault","required plugin");
        check(exp.getAuthor().contains("HelpChat"),"previous author retained");
        if(!baseline)check(exp.getAuthor().contains("DebuffPvP"),"custom author added");
        check(exp instanceof Configurable,"configurable");
        Map<String,Object> defs=((Configurable)exp).getDefaults();
        String[] settings={"thousands","millions","billions","trillions","quadrillions"};
        for(int i=0;i<settings.length;i++) {
            String name="formatting."+settings[i];
            equal(defs.get(name),"kMBTQ".substring(i,i+1),name);
            PlaceholderAPIPlugin.getInstance().getConfig().set("expansions.vault."+name,defs.get(name));
        }
        check(exp.canRegister(),"provider registration");
        equal(exp.onRequest(null,"eco_balance"),"","null player");
        eq("doesnotexist",null);
        safe(null);
    }
    static void moneyCases() throws Exception {
        eq("eco_balance","4321.79");
        eq("eco_balance_fixed","4322");
        eq("eco_balance_formatted","4.3k");
        eq("eco_balance_commas","4,322");
        eq("eco_balance_0dp","4322");
        eq("eco_balance_1dp","4321.8");
        eq("eco_balance_4dp","4321.789");
        digits=-1; eq("eco_balance","4321.79");
        digits=3; eq("eco_balance","4321.789");
        digits=2;
        double[] vals={0,999.99,1000,1199,9999.99,10123,456789,1000000,1650000,-1900000000,999999999999L,1000000000000L,1000000000000000L,-999.99};
        String[] expected={"0","999","1k","1.1k","9.9k","10k","456k","1M","1.6M","-1.9B","999B","1T","1Q","-999"};
        for(int i=0;i<vals.length;i++){balance=vals[i];eq("eco_balance_formatted",expected[i]);}
        PlaceholderAPIPlugin.getInstance().getConfig().set("expansions.vault.formatting.thousands"," units");
        exp=create();check(exp.canRegister(),"custom suffix registration");
        balance=3001;eq("eco_balance_formatted","3 units");
        balance=1234.75;
        int before=reads.get();
        eq("eco_unknown",null);
        eq("eco_balance_1dp_more",null);
        eq("eco_balance_eco_2dp",null);
        eq("eco_eco_balance",null);
        check(before==reads.get(),"malformed economy params should not read the player's balance");
        safe("eco_balance_99999999999999999999999999dp");
        safe("eco_balance_2147483647dp");
        for(double invalid:new double[]{Double.NaN,Double.NEGATIVE_INFINITY,Double.POSITIVE_INFINITY}) {
            balance=invalid;
            for(String key:new String[]{"eco_balance","eco_balance_fixed","eco_balance_formatted","eco_balance_commas","eco_balance_2dp"})
                failClosed(key);
        }
        balance=1234.75;
    }
    static void groups(){
        eq("prefix","&6[Tester]"); eq("suffix","!");
        for (String k : new String[]{"group","rank"}) {
            eq(k,"ViP");
            eq(k+"_capital","Vip");
            eq(k+"s","ViP, admin, senior_staff");
            eq(k+"s_capital","Vip, Admin, Senior_staff");
            eq(k+"prefix","[ViP]");
            eq(k+"suffix","(ViP)");
            eq(k+"prefix_1","[ViP]");
            eq(k+"suffix_2","(admin)");
            eq(k+"prefix_3","[senior_staff]");
            eq(k+"prefix_4","");
            safe(k+"prefix_0"); safe(k+"suffix_0"); safe(k+"suffix_-1");
            safe(k+"prefix_"); safe(k+"prefix_abc"); safe(k+"prefix_999999999999999999999999");
        }
        eq("hasgroup_senior_staff","YES");eq("hasgroup_missing","NO");
        eq("inprimarygroup_ViP","YES");eq("inprimarygroup_missing","NO");
        permissions.primary=null;eq("group","");eq("group_capital","");eq("inprimarygroup_test","NO");
        permissions.primary="";eq("group_capital","");
        permissions.groups=null;eq("groups","");eq("groups_capital","");eq("rankprefix_1","");
        permissions.groups=new String[]{"missing","admin"};
        eq("rankprefix_1","[admin]");eq("groupsuffix_1","(admin)");
        permissions.groups=new String[]{null,"","admin"};
        safe("groups_capital");safe("rankprefix_1");safe("groupsuffix_1");
        String groupList=query("groups");
        check(groupList!=null && groupList.contains("admin")&&!groupList.contains("null"),"null entry in groups "+groupList);
        chat.prefix=null;chat.suffix=null;
        eq("prefix","");eq("suffix","");
        permissions.groups=new String[]{"ViP"};permissions.primary="ViP";chat.prefix="&6[Tester]";chat.suffix="!";
    }
    static void services() throws Exception {
        bind(Economy.class,money(1000));eq("eco_balance","2234.75");
        economyEnabled=false;failClosed("eco_balance");economyEnabled=true;
        bind(Economy.class,null);failClosed("eco_balance");
        bind(Economy.class,money(0));eq("eco_balance","1234.75");
        providerThrown=true;failClosed("eco_balance");eq("rank","ViP");providerThrown=false;
        linkageThrown=true;failClosed("eco_balance");linkageThrown=false;
        permissions.broken=true;safe("rank");eq("prefix","&6[Tester]");permissions.broken=false;
        permissions.brokenLink=true;safe("rank");permissions.brokenLink=false;
        chat.broken=true;safe("prefix");eq("rank","ViP");chat.broken=false;
        chat.brokenLink=true;safe("prefix");chat.brokenLink=false;
        permissions.enabled=false;failClosed("rank");eq("prefix","&6[Tester]");permissions.enabled=true;
        chat.enabled=false;failClosed("prefix");eq("rank","ViP");chat.enabled=true;
        bind(Chat.class,null);eq("rank","ViP");failClosed("prefix");
        exp=create();check(exp.canRegister(),"registration without chat");eq("rank","ViP");
        bind(Chat.class,chat);eq("prefix","&6[Tester]");
        bind(Permission.class,null);eq("prefix","&6[Tester]");failClosed("rank");
        exp=create();check(exp.canRegister(),"registration without permissions");eq("prefix","&6[Tester]");
        bind(Permission.class,permissions);eq("rank","ViP");
        if(exp instanceof Cacheable) {
            ((Cacheable)exp).clear();safe("rank");safe("eco_balance");
        }
        registry.clear();
        exp=create();boolean registered=exp.canRegister();
        failClosed("rank");failClosed("eco_balance");failClosed("prefix");
        installServices();if(!registered)check(exp.canRegister(),"late provider registration");
        eq("rank","ViP");eq("prefix","&6[Tester]");eq("eco_balance","1234.75");
        vaultEnabled=false;failClosed("eco_balance");failClosed("prefix");failClosed("group");
        vaultEnabled=true;
    }
    static void boundaries() throws Exception {
        // Additional candidate-only boundary conditions.
        exp=create();
        installed=false;
        check(!exp.canRegister(),"cannot register without Vault installed");
        installed=true;
        installServices();
        check(exp.canRegister(),"plugin enabled");
        eq("",null);
        eq("hasgroup_","NO"); eq("inprimarygroup_","NO");
        eq("inprimarygroup_vip","NO");
        eq("groupprefix_0","Invalid number 0");
        eq("ranksuffix_2147483647","");
        eq("rankprefix_2147483648","Invalid number 2147483648");
        eq("groupprefix_00001","[ViP]");
        eq("ranksuffix_1_bad","Invalid number 1_bad");
        permissions.groups=new String[]{null,"","admin"};
        eq("groups","admin");eq("groups_capital","Admin");eq("rankprefix_1","[admin]");
        permissions.primary="DEBI";
        Locale saved = Locale.getDefault();
        try {
            Locale.setDefault(new Locale("tr","TR"));
            eq("group_capital","Debi");
        } finally { Locale.setDefault(saved); }
        balance=1234.875;digits=2;
        eq("eco_balance_2dp","1234.88");
        eq("eco_balance_340dp","1234.875");
        eq("eco_balance_002dp","1234.88");
        int before=reads.get();
        for(String invalid : new String[]{"341dp","2147483647dp","2147483648dp","-1dp","+1dp","dp",
                "1.5dp","_2dp","2dp2dp","balance_2dp","1dpSuffix","1dp ","e3dp"," 1dp","balance"}) {
            eq("eco_balance_"+invalid,null);
        }
        check(reads.get()==before,"invalid precisions skipped before provider access");
        account=false;
        eq("eco_balance","0");eq("eco_balance_formatted","0");eq("eco_balance_2dp","0");
        check(reads.get()==before, "no balance read that may create an offline account");
        online=true;
        eq("eco_balance","0");eq("eco_balance_fixed","0");
        check(reads.get()==before, "no balance read that may create an online account");
        account=true;
        eq("eco_balance","1234.88");
        online=false;
        balance=5_000_000_000_000_000_000.0;eq("eco_balance_formatted","5000Q");
        balance=1e22;eq("eco_balance_formatted","10000000Q");
        balance=-1e22;eq("eco_balance_formatted","-10000000Q");
        balance=1234.875;
        String[] keys={"thousands","millions","billions","trillions","quadrillions"};
        String[] labels={"th"," $$","XX","q","z"};
        for (int i=0; i<keys.length; i++) {
            PlaceholderAPIPlugin.getInstance().getConfig().set("expansions.vault.formatting."+keys[i],labels[i]);
        }
        check(exp.canRegister(),"custom suffix reload");
        for(int i=0;i<keys.length;i++){
            balance=1500*Math.pow(1000,i);
            eq("eco_balance_formatted","1.5"+labels[i]);
        }
        balance=1234.75;digits=2;
        installServices();
        Providers.Groups newGroups = new Providers.Groups();
        newGroups.primary = "NEW";
        bind(Permission.class,newGroups);
        eq("rank","NEW");
        Providers.Metadata newChat=new Providers.Metadata(newGroups);
        newChat.prefix="[Updated]";
        bind(Chat.class,newChat);
        eq("prefix","[Updated]");
        if(exp instanceof Cacheable) {
            ((Cacheable)exp).clear();
            failClosed("rank");failClosed("eco_balance");failClosed("prefix");
            check(exp.canRegister(),"can reinitialize after clear");
            eq("rank","NEW");eq("prefix","[Updated]");eq("eco_balance","1234.75");
        }
    }
    static void parallel() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(6);
        List<Future<Boolean>> jobs=new ArrayList<>();
        try {
            for(int i=0; i<6; i++){
                final int key=i+1;
                jobs.add(pool.submit(()->{
                    threadBalance.set(10000D*key+0.75D);
                    try{
                        for(int n=0;n<600;n++){
                            if(!String.valueOf(10000*key+1).equals(query("eco_balance_fixed")))return false;
                            if(!(10000*key+".75").equals(query("eco_balance_2dp")))return false;
                            if(!(10*key+",001").equals(query("eco_balance_commas")))return false;
                        }
                        return true;
                    }finally{threadBalance.remove();}
                }));
            }
            for (Future<Boolean> j:jobs) check(j.get(12,TimeUnit.SECONDS),"parallel formatting");
        } finally {pool.shutdownNow();}
    }
    public static void main(String[] args) throws Exception {
        baseline="baseline".equals(args[0]);
        className=baseline?"at.helpch.placeholderapi.expansion.vault.VaultExpansion":"net.milkbowl.vault.expansion.VaultExpansion";
        boot();
        metadata();
        moneyCases();
        groups();
        services();
        if(!baseline){boundaries();parallel();}
        System.out.println("Checks="+tested+" failures="+failures);
        if(!baseline&&failures>0)throw new AssertionError("Failed checks");
    }
}
