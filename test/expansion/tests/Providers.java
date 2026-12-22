import net.milkbowl.vault.chat.Chat;
import net.milkbowl.vault.permission.Permission;
import java.util.Arrays;

/** Synthetic providers use Vault's inherited overloads for OfflinePlayer and World. */
@SuppressWarnings("deprecation")
final class Providers {
    static final class Groups extends Permission {
        String name = "ViP";
        String primary = "ViP";
        String[] groups = {"ViP", "admin", "senior_staff"};
        boolean enabled = true;
        boolean broken, brokenLink;
        @Override public String getName() {return name;}
        @Override public boolean isEnabled() {return enabled;}
        @Override public boolean hasGroupSupport() {return true;}
        @Override public boolean hasSuperPermsCompat() {return false;}
        @Override public String[] getGroups() {return groups;}
        @Override public boolean playerInGroup(String world, String player, String group) {
            return groups != null && Arrays.asList(groups).contains(group);
        }
        @Override public String[] getPlayerGroups(String world, String player) {return groups;}
        @Override public String getPrimaryGroup(String world, String player) {
            if (broken) throw new IllegalArgumentException("Synthetic lookup failure");
            if (brokenLink) throw new AbstractMethodError("Synthetic missing method");
            return primary;
        }
        @Override public boolean playerHas(String arg0, String arg1, String arg2) { throw new AssertionError("Unexpected playerHas"); }
        @Override public boolean playerAdd(String arg0, String arg1, String arg2) { throw new AssertionError("Unexpected playerAdd"); }
        @Override public boolean playerRemove(String arg0, String arg1, String arg2) { throw new AssertionError("Unexpected playerRemove"); }
        @Override public boolean groupHas(String arg0, String arg1, String arg2) { throw new AssertionError("Unexpected groupHas"); }
        @Override public boolean groupAdd(String arg0, String arg1, String arg2) { throw new AssertionError("Unexpected groupAdd"); }
        @Override public boolean groupRemove(String arg0, String arg1, String arg2) { throw new AssertionError("Unexpected groupRemove"); }
        @Override public boolean playerAddGroup(String arg0, String arg1, String arg2) { throw new AssertionError("Unexpected playerAddGroup"); }
        @Override public boolean playerRemoveGroup(String arg0, String arg1, String arg2) { throw new AssertionError("Unexpected playerRemoveGroup"); }

    }

    static final class Metadata extends Chat {
        boolean broken, brokenLink;
        boolean enabled = true;
        String prefix = "&6[Tester]", suffix = "!";
        Metadata(Permission p) { super(p); }
        @Override public String getName() {return "Synthetic chat";}
        @Override public boolean isEnabled() {return enabled;}
        @Override public String getPlayerPrefix(String world, String player) {
            if (broken) throw new IllegalStateException("Synthetic lookup failure");
            if (brokenLink) throw new NoSuchMethodError("Synthetic missing API");
            return prefix;
        }
        @Override public String getPlayerSuffix(String world, String player) {return suffix;}
        @Override public String getGroupPrefix(String world, String group) {
            return group.equals("missing") ? null : "["+group+"]";
        }
        @Override public String getGroupSuffix(String world, String group) {
            return group.equals("missing") ? null : "("+group+")";
        }
        @Override public void setPlayerPrefix(String arg0, String arg1, String arg2) { throw new AssertionError("Unexpected setPlayerPrefix"); }
        @Override public void setPlayerSuffix(String arg0, String arg1, String arg2) { throw new AssertionError("Unexpected setPlayerSuffix"); }
        @Override public void setGroupPrefix(String arg0, String arg1, String arg2) { throw new AssertionError("Unexpected setGroupPrefix"); }
        @Override public void setGroupSuffix(String arg0, String arg1, String arg2) { throw new AssertionError("Unexpected setGroupSuffix"); }
        @Override public int getPlayerInfoInteger(String arg0, String arg1, String arg2, int arg3) { throw new AssertionError("Unexpected getPlayerInfoInteger"); }
        @Override public void setPlayerInfoInteger(String arg0, String arg1, String arg2, int arg3) { throw new AssertionError("Unexpected setPlayerInfoInteger"); }
        @Override public int getGroupInfoInteger(String arg0, String arg1, String arg2, int arg3) { throw new AssertionError("Unexpected getGroupInfoInteger"); }
        @Override public void setGroupInfoInteger(String arg0, String arg1, String arg2, int arg3) { throw new AssertionError("Unexpected setGroupInfoInteger"); }
        @Override public double getPlayerInfoDouble(String arg0, String arg1, String arg2, double arg3) { throw new AssertionError("Unexpected getPlayerInfoDouble"); }
        @Override public void setPlayerInfoDouble(String arg0, String arg1, String arg2, double arg3) { throw new AssertionError("Unexpected setPlayerInfoDouble"); }
        @Override public double getGroupInfoDouble(String arg0, String arg1, String arg2, double arg3) { throw new AssertionError("Unexpected getGroupInfoDouble"); }
        @Override public void setGroupInfoDouble(String arg0, String arg1, String arg2, double arg3) { throw new AssertionError("Unexpected setGroupInfoDouble"); }
        @Override public boolean getPlayerInfoBoolean(String arg0, String arg1, String arg2, boolean arg3) { throw new AssertionError("Unexpected getPlayerInfoBoolean"); }
        @Override public void setPlayerInfoBoolean(String arg0, String arg1, String arg2, boolean arg3) { throw new AssertionError("Unexpected setPlayerInfoBoolean"); }
        @Override public boolean getGroupInfoBoolean(String arg0, String arg1, String arg2, boolean arg3) { throw new AssertionError("Unexpected getGroupInfoBoolean"); }
        @Override public void setGroupInfoBoolean(String arg0, String arg1, String arg2, boolean arg3) { throw new AssertionError("Unexpected setGroupInfoBoolean"); }
        @Override public String getPlayerInfoString(String arg0, String arg1, String arg2, String arg3) { throw new AssertionError("Unexpected getPlayerInfoString"); }
        @Override public void setPlayerInfoString(String arg0, String arg1, String arg2, String arg3) { throw new AssertionError("Unexpected setPlayerInfoString"); }
        @Override public String getGroupInfoString(String arg0, String arg1, String arg2, String arg3) { throw new AssertionError("Unexpected getGroupInfoString"); }
        @Override public void setGroupInfoString(String arg0, String arg1, String arg2, String arg3) { throw new AssertionError("Unexpected setGroupInfoString"); }
    }
}
