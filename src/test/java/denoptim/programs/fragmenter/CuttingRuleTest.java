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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.openscience.cdk.DefaultChemObjectBuilder;
import org.openscience.cdk.exception.InvalidSmilesException;
import org.openscience.cdk.interfaces.IAtomContainer;
import org.openscience.cdk.interfaces.IBond;
import org.openscience.cdk.smiles.SmilesParser;

import denoptim.graph.Edge.BondType;

/**
 * Tests interpretation of cutting-rule SMARTS and options.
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

    @Test
    public void testAPBondTypeOptionOverridesSmartsBondType()
    {
        CuttingRule overridden = new CuttingRule("bondOverride", "[#6]",
                "[#7]", "~", 4, List.of("OMRING>5", "apbondtype=single"));
        assertEquals(BondType.SINGLE, overridden.getAPClass0().getBondType());
        assertEquals(BondType.SINGLE, overridden.getAPClass1().getBondType());
        assertEquals(1, overridden.getBondOrder());

        CuttingRule any = new CuttingRule("bondOverrideAny", "[#6]", "[#8]",
                "-", 5, List.of("APBONDTYPE=ANY"));
        assertEquals(BondType.ANY, any.getAPClass0().getBondType());
        assertEquals(BondType.ANY, any.getAPClass1().getBondType());
        assertEquals(-1, any.getBondOrder());

        assertThrows(IllegalArgumentException.class,
                () -> new CuttingRule("bondBadType", "[#6]", "[#6]", "-", 6,
                        List.of("APBondType=not-a-type")));
        assertThrows(IllegalArgumentException.class,
                () -> new CuttingRule("bondMissingType", "[#6]", "[#6]", "-",
                        7, List.of("APBondType")));
        assertThrows(IllegalArgumentException.class,
                () -> new CuttingRule("bondConflict", "[#6]", "[#6]", "-", 8,
                        List.of("APBondType=SINGLE", "APBondType=DOUBLE")));
    }

//------------------------------------------------------------------------------

    @Test
    public void testGetMultiatomIdxs()
    {
        CuttingRule withIdxs = new CuttingRule("multi", "[$(C[O])]", "[*]",
                "-", 1, List.of("HAPTO", "ATOMIDXS=0,2"));
        assertArrayEquals(new int[] {0, 2}, withIdxs.getMultiatomIdxs());

        CuttingRule trimmed = new CuttingRule("multiTrim", "[$(C[O])]", "[*]",
                "-", 1, List.of("ATOMIDXS= 1,4"));
        assertArrayEquals(new int[] {1, 4}, trimmed.getMultiatomIdxs());

        CuttingRule several = new CuttingRule("multiSeveral", "[#6]", "[#6]",
                "-", 1, List.of("ATOMIDXS=0,3,5"));
        assertArrayEquals(new int[] {0, 3, 5}, several.getMultiatomIdxs());

        CuttingRule firstWins = new CuttingRule("multiFirst", "[#6]", "[#6]",
                "-", 1, List.of("ATOMIDXS=0,1", "ATOMIDXS=2,3"));
        assertArrayEquals(new int[] {0, 1}, firstWins.getMultiatomIdxs());

        CuttingRule unrelated = new CuttingRule("plain", "[#6]", "[#8]",
                "-", 1, List.of("HAPTO", "NOTATOMIDXS=1,2"));
        assertNull(unrelated.getMultiatomIdxs());

        CuttingRule empty = new CuttingRule("emptyOpts", "[#6]", "[#8]",
                "-", 1, List.of());
        assertNull(empty.getMultiatomIdxs());

        CuttingRule malformed = new CuttingRule("multiBad", "[#6]", "[#6]",
                "-", 1, List.of("ATOMIDXS=0,x"));
        assertThrows(NumberFormatException.class, malformed::getMultiatomIdxs);
    }

//------------------------------------------------------------------------------

    @Test
    public void testRingSizeOptionsAreParsedOnce()
    {
        CuttingRule both = new CuttingRule("bothLimits", "[#6]", "[#6]", "-",
                1, List.of("HAPTO", "RING>11", "OMRING>4"));
        assertEquals(11, both.getRingSizeLimit());
        assertEquals(4, both.getOmRingSizeLimit());

        CuttingRule absent = new CuttingRule("noLimits", "[#6]", "[#6]", "-",
                1, List.of());
        assertEquals(-1, absent.getRingSizeLimit());
        assertEquals(-1, absent.getOmRingSizeLimit());
    }

//------------------------------------------------------------------------------

    @Test
    public void testRingSizeSearchUsesTheMatchedBond() throws InvalidSmilesException
    {
        SmilesParser parser = new SmilesParser(
                DefaultChemObjectBuilder.getInstance());
        IAtomContainer ring = parser.parseSmiles("C1CCCCC1");
        IBond ringBond = ring.getBond(0);

        CuttingRule atSix = new CuttingRule("ringAt6", "[#6]", "[#6]", "-",
                1, List.of("RING>6"));
        assertFalse(atSix.satisfiesOptions(
                new MatchedBond(ringBond.getBegin(), ringBond.getEnd(), atSix),
                null));

        CuttingRule aboveSix = new CuttingRule("ringAbove6", "[#6]", "[#6]",
                "-", 1, List.of("RING>5"));
        assertTrue(aboveSix.satisfiesOptions(new MatchedBond(
                ringBond.getBegin(), ringBond.getEnd(), aboveSix), null));

        CuttingRule hapto = new CuttingRule("ringHapto", "[#6]", "[#6]", "-",
                1, List.of("HAPTO", "RING>6"));
        assertTrue(hapto.satisfiesOptions(
                new MatchedBond(ringBond.getBegin(), ringBond.getEnd(), hapto),
                null));

        IAtomContainer chain = parser.parseSmiles("CCCC");
        IBond chainBond = chain.getBond(0);
        CuttingRule chainRule = new CuttingRule("chain", "[#6]", "[#6]", "-",
                1, List.of("RING>11"));
        assertTrue(chainRule.satisfiesOptions(new MatchedBond(
                chainBond.getBegin(), chainBond.getEnd(), chainRule), null));

        IAtomContainer metallacycle = parser.parseSmiles("C1CC[Fe]1");
        IBond carbonBond = null;
        for (IBond bond : metallacycle.bonds())
        {
            if (bond.getBegin().getAtomicNumber() == 6
                    && bond.getEnd().getAtomicNumber() == 6)
            {
                carbonBond = bond;
                break;
            }
        }
        CuttingRule organicOnly = new CuttingRule("metalRingOrganic", "[#6]",
                "[#6]", "-", 1, List.of("RING>11"));
        assertTrue(organicOnly.satisfiesOptions(new MatchedBond(
                carbonBond.getBegin(), carbonBond.getEnd(), organicOnly),
                null));
        CuttingRule organometallic = new CuttingRule("metalRing", "[#6]",
                "[#6]", "-", 1, List.of("OMRING>4"));
        assertFalse(organometallic.satisfiesOptions(new MatchedBond(
                carbonBond.getBegin(), carbonBond.getEnd(), organometallic),
                null));
    }

//------------------------------------------------------------------------------

    /**
     * CDK 2.13 reported an 8-membered ring for the chain of {@code BCc1ccccc1}
     * by adding the two paths that share the exocyclic bond. The phenyl is a
     * 6-membered ring, and neither the boron nor the carbon between the boron
     * and the ring is in it. In {@code C2CBCc1ccccc1CCCC2} the boron is in a
     * 14-membered ring fused to that phenyl, which is still not an 8-membered
     * ring.
     */
    @Test
    public void testBenzylChainIsNotAnEightMemberedRing()
            throws InvalidSmilesException
    {
        SmilesParser parser = new SmilesParser(
                DefaultChemObjectBuilder.getInstance());
        CuttingRule biggerThanSeven = new CuttingRule("ring7", "[#6]", "[#5]", "-", 1,
                List.of("RING>7"));
        CuttingRule biggerThanSix = new CuttingRule("ring6", "[#6]", "[#6]", "-", 1,
                List.of("RING>6"));
        CuttingRule biggerThanFive = new CuttingRule("ring5", "[#6]", "[#6]", "-", 1,
                List.of("RING>5"));
        for (String smiles : List.of("BCc1ccccc1", "C2CBCc1ccccc1CCCC2"))
        {
            IAtomContainer mol = parser.parseSmiles(smiles);
            int boronBonds = 0;
            int linksToRing = 0;
            int phenylBonds = 0;
            for (IBond bond : mol.bonds())
            {
                int begin = bond.getBegin().getAtomicNumber();
                int end = bond.getEnd().getAtomicNumber();
                boolean beginAromatic = bond.getBegin().isAromatic();
                boolean endAromatic = bond.getEnd().isAromatic();
                if ((begin == 5 && end == 6) || (begin == 6 && end == 5))
                {
                    boronBonds++;
                    assertTrue(biggerThanSeven.satisfiesOptions(new MatchedBond(
                            bond.getBegin(), bond.getEnd(), biggerThanSeven), null),
                            smiles);
                    assertTrue(biggerThanSeven.satisfiesOptions(new MatchedBond(
                            bond.getBegin(), bond.getEnd(), biggerThanSix), null),
                            smiles);
                }
                else if (beginAromatic != endAromatic)
                {
                    linksToRing++;
                    assertTrue(biggerThanSeven.satisfiesOptions(new MatchedBond(
                            bond.getBegin(), bond.getEnd(), biggerThanSeven), null),
                            smiles);
                }
                else if (beginAromatic && endAromatic)
                {
                    phenylBonds++;
                    assertFalse(biggerThanSix.satisfiesOptions(new MatchedBond(
                            bond.getBegin(), bond.getEnd(), biggerThanSix), null),
                            smiles);
                    assertTrue(biggerThanFive.satisfiesOptions(new MatchedBond(
                            bond.getBegin(), bond.getEnd(), biggerThanFive), null),
                            smiles);
                }
            }
            assertTrue(boronBonds > 0, smiles);
            assertTrue(linksToRing > 0, smiles);
            assertTrue(phenylBonds > 0, smiles);
        }
    }

//------------------------------------------------------------------------------

}
