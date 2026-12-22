/* This file is part of Vault.

    Vault is free software: you can redistribute it and/or modify
    it under the terms of the GNU Lesser General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    Vault is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU Lesser General Public License for more details.

    You should have received a copy of the GNU Lesser General Public License
    along with Vault.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.milkbowl.vault;

import com.nijikokun.register.payment.Method;
import com.nijikokun.register.payment.Methods;

/** Keep optional Register references out of the main plugin's class loader path. */
final class RegisterHook {
    private RegisterHook() {}

    static void connect(Vault plugin) throws ReflectiveOperationException {
        if (Methods.hasMethod()) return;
        if (!Methods.getDependencies().contains("Vault")) {
            java.lang.reflect.Method add = Methods.class.getDeclaredMethod("addMethod", String.class, Method.class);
            add.setAccessible(true);
            add.invoke(null, "Vault", new VaultEco());
        }
        // Register retains its method list across reset(). Never start selection without
        // a compatible candidate, since legacy builds can loop waiting for a method.
        if (Methods.createMethod(plugin) != null) {
            Methods.setMethod(plugin.getServer().getPluginManager());
        }
    }
}
