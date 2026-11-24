/*
 *   DENOPTIM
 *   Copyright (C) 2026 Marco Foscato <marco.foscato@uib.no>
 *
 *   This program is free software: you can redistribute it and/or modify
 *   it under the terms of the GNU Affero General Public License as published
 *   by the Free Software Foundation, either version 3 of the License, or
 *   (at your option) any later version.
 */

package denoptim.graph;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import denoptim.exception.DENOPTIMException;
import denoptim.graph.Edge.BondType;

/**
 * Unit tests for {@link APClassQuery#matches(APClass)}.
 */
public class APClassQueryTest
{
    @Test
    public void testMatchesAllNullCriteria() throws DENOPTIMException
    {
        APClassQuery query = new APClassQuery(null, null, null, null);
        assertTrue(query.matches(APClass.make("apClassQueryExact", 0,
                BondType.SINGLE)));
        assertTrue(query.matches(null));
    }

//------------------------------------------------------------------------------

    @Test
    public void testMatchesExactRule() throws DENOPTIMException
    {
        APClass target = APClass.make("apClassQueryExact", 1, BondType.DOUBLE);
        APClass other = APClass.make("apClassQueryOther", 1, BondType.DOUBLE);
        APClassQuery query = new APClassQuery("apClassQueryExact", null, null,
                null);

        assertTrue(query.matches(target));
        assertFalse(query.matches(other));
        assertFalse(query.matches(null));
    }

//------------------------------------------------------------------------------

    @Test
    public void testMatchesRulePrefix() throws DENOPTIMException
    {
        APClass target = APClass.make("placeholderFoo", 0, BondType.SINGLE);
        APClass other = APClass.make("otherFoo", 0, BondType.SINGLE);
        APClassQuery query = new APClassQuery(null, "placeholder", null, null);

        assertTrue(query.matches(target));
        assertFalse(query.matches(other));
        assertFalse(query.matches(null));
    }

//------------------------------------------------------------------------------

    @Test
    public void testMatchesSubClassAndBondType() throws DENOPTIMException
    {
        APClass target = APClass.make("apClassQueryCombo", 2, BondType.TRIPLE);
        APClassQuery query = new APClassQuery(null, null, 2, BondType.TRIPLE);
        APClassQuery wrongSubClass = new APClassQuery(null, null, 1,
                BondType.TRIPLE);
        APClassQuery wrongBond = new APClassQuery(null, null, 2,
                BondType.SINGLE);

        assertTrue(query.matches(target));
        assertFalse(wrongSubClass.matches(target));
        assertFalse(wrongBond.matches(target));
    }

//------------------------------------------------------------------------------
}
