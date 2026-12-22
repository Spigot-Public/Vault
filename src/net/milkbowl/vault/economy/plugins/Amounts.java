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
package net.milkbowl.vault.economy.plugins;

import net.milkbowl.vault.economy.EconomyResponse;

/** Validate before calling an external provider or narrowing a value to an integer. */
final class Amounts {
    private Amounts() {}

    static boolean valid(double value) {
        return value >= 0 && Double.isFinite(value);
    }

    static boolean fitsInt(double value) {
        return valid(value) && value <= Integer.MAX_VALUE;
    }

    static EconomyResponse invalid() {
        return new EconomyResponse(0, 0, EconomyResponse.ResponseType.FAILURE, "Invalid transaction amount");
    }
}
