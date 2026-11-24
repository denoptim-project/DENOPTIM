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
 *   along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package denoptim.graph;

import denoptim.graph.Edge.BondType;

/**
 * Query for matching {@link APClass}es.
 */
public class APClassQuery
{
    /**
     * Exact rule name of the target attachment-point class, or null.
     */
    private String rule = null;

    /**
     * Required prefix of the rule name, or null. Matched with
     * {@link String#startsWith(String)}.
     */
    private String rulePrefix = null;

    /**
     * Subclass of the target attachment-point class, or null.
     */
    private Integer subClass = null;

    /**
     * Bond type of the target attachment-point class, or null.
     */
    private BondType bondType = null;

//------------------------------------------------------------------------------

    /**
     * Constructor for an empty query.
     */
    public APClassQuery()
    {
    }

//------------------------------------------------------------------------------

    /**
     * Constructor from individual criteria.
     * @param rule the exact rule name, or null.
     * @param rulePrefix the required prefix of the rule name, or null.
     * @param subClass the subclass, or null.
     * @param bondType the bond type, or null.
     */
    public APClassQuery(String rule, String rulePrefix, Integer subClass,
            BondType bondType)
    {
        this.rule = rule;
        this.rulePrefix = rulePrefix;
        this.subClass = subClass;
        this.bondType = bondType;
    }

//------------------------------------------------------------------------------

    /**
     * Tests whether the given attachment-point class satisfies all non-null
     * criteria in this query.
     * @param apClass the attachment-point class to test
     * @return {@code true} if the class matches, {@code false} otherwise
     */
    public boolean matches(APClass apClass)
    {
        if (rule != null)
        {
            if (apClass == null || apClass.getRule() == null
                    || !apClass.getRule().equals(rule))
            {
                return false;
            }
        }

        if (rulePrefix != null)
        {
            if (apClass == null || apClass.getRule() == null
                    || !apClass.getRule().startsWith(rulePrefix))
            {
                return false;
            }
        }

        if (subClass != null)
        {
            if (apClass == null || apClass.getSubClass() != subClass.intValue())
            {
                return false;
            }
        }

        if (bondType != null)
        {
            if (apClass == null || apClass.getBondType() != bondType)
            {
                return false;
            }
        }

        return true;
    }

//------------------------------------------------------------------------------
}
