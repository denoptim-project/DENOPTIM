/*
 *   DENOPTIM
 *   Copyright (C) 2026 Marco Foscato <marco.foscato@uib.no>
 *
 *   This program is free software: you can redistribute it and/or modify
 *   it under the terms of the GNU Affero General Public License as published
 *   by the Free Software Foundation, either version 3 of the License, or
 *   (at your option) any later version.
 *
 *   This program is distributed in the hope that it will be useful,
 *   but WITHOUT ANY WARRANTY; without even the implied warranty of
 *   MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *   GNU Affero General Public License for more details.
 *
 *   You should have received a copy of the GNU Affero General Public License
 *   along with this program. If not, see <http://www.gnu.org/licenses/>.
 */

package denoptim.programs.fragmenter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

import denoptim.graph.Edge.BondType;

/**
 * Tests interpretation of the bond SMARTS on a cutting rule.
 */

public class CuttingRuleTest
{

//------------------------------------------------------------------------------

    @Test
    public void testBondTypeFromSmarts()
    {
        assertEquals(BondType.SINGLE, CuttingRule.bondTypeFromSmarts("-"));
        assertEquals(BondType.SINGLE, CuttingRule.bondTypeFromSmarts("-!@"));
        assertEquals(BondType.SINGLE, CuttingRule.bondTypeFromSmarts("-;@"));
        assertEquals(BondType.SINGLE, CuttingRule.bondTypeFromSmarts("-;@,!@"));
        assertEquals(BondType.DOUBLE, CuttingRule.bondTypeFromSmarts("="));
        assertEquals(BondType.DOUBLE, CuttingRule.bondTypeFromSmarts("=!@"));
        assertEquals(BondType.DOUBLE, CuttingRule.bondTypeFromSmarts("=;@"));
        assertEquals(BondType.TRIPLE, CuttingRule.bondTypeFromSmarts("#"));
        assertEquals(BondType.TRIPLE, CuttingRule.bondTypeFromSmarts("!@#"));
        assertEquals(BondType.QUADRUPLE, CuttingRule.bondTypeFromSmarts("$"));
        assertEquals(BondType.ANY, CuttingRule.bondTypeFromSmarts("~"));
        assertEquals(BondType.ANY, CuttingRule.bondTypeFromSmarts("~!@"));
        assertEquals(BondType.ANY, CuttingRule.bondTypeFromSmarts("-,="));
        assertEquals(BondType.ANY, CuttingRule.bondTypeFromSmarts("@"));
        assertThrows(IllegalArgumentException.class,
                () -> CuttingRule.bondTypeFromSmarts("not-a-bond"));
    }

//------------------------------------------------------------------------------

    @Test
    public void testConstructorAssignsBondTypeToApClasses()
    {
        CuttingRule single = new CuttingRule("bondSingle", "[#6]", "[#8]",
                "-!@", 1, List.of());
        assertEquals(BondType.SINGLE, single.getAPClass0().getBondType());
        assertEquals(BondType.SINGLE, single.getAPClass1().getBondType());
        assertEquals(1, single.getBondOrder());

        CuttingRule either = new CuttingRule("bondEither", "[#6]", "[#7]",
                "-,=", 2, List.of());
        assertEquals(BondType.ANY, either.getAPClass0().getBondType());
        assertEquals(BondType.ANY, either.getAPClass1().getBondType());
        assertEquals(-1, either.getBondOrder());

        CuttingRule triple = new CuttingRule("bondTriple", "[#6]", "[#6]",
                "#", 3, List.of());
        assertEquals(BondType.TRIPLE, triple.getAPClass0().getBondType());
        assertEquals(3, triple.getBondOrder());
    }

//------------------------------------------------------------------------------

}
