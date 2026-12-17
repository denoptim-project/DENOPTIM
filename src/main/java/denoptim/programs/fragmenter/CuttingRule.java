package denoptim.programs.fragmenter;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumSet;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.openscience.cdk.BondRef;
import org.openscience.cdk.graph.Cycles;
import org.openscience.cdk.interfaces.IAtom;
import org.openscience.cdk.interfaces.IAtomContainer;
import org.openscience.cdk.interfaces.IBond;
import org.openscience.cdk.isomorphism.matchers.Expr;
import org.openscience.cdk.isomorphism.matchers.QueryBond;
import org.openscience.cdk.silent.SilentChemObjectBuilder;
import org.openscience.cdk.smarts.Smarts;

import denoptim.constants.DENOPTIMConstants;
import denoptim.exception.DENOPTIMException;
import denoptim.graph.APClass;
import denoptim.graph.Edge.BondType;
import denoptim.utils.MoleculeUtils;

/**
 * A cutting rule with three SMARTS queries (atom 1, bond, atom2) and options.
 * A cutting rule is an ordered list of strings that, once put together in
 * the natural order, form the complete SMARTS query for one (or more) bonds 
 * between atom pairs. The order in the list of strings defines what 'first' 
 * and 'second' (or 0 and 1) mean in the the rest of the documentation, 
 * i.e., 'first' refers to anything pertaining atom 1, 
 * and 'second' pertains atom 2.
 *
 * @author Marco Foscato 
 */

public class CuttingRule
{
    /**
     * Rule name. Usually a human-readable string giving a hint on what this 
     * cutting rule is supposed to cut or represent.
     */
    private String ruleName;
    
    /**
     * First APClass derived from this rule.
     */
    private APClass apc0;
    
    /**
     * Second APClass derived from this rule.
     */
    private APClass apc1;

    /**
     *  SMARTS query matching the first atom. 
     */
    private String smartsAtm0;
    
    /**
     * SMARTS query matching the second atom.
     */
    private String smartsAtm1;
    
    /**
     * SMARTS query matching the bond between first and second atom.
     */
    private String smartsBnd;

    /**
     * Bond type of the AP classes derived from this rule.
     * Taken from {@link #smartsBnd} unless an {@code APBondType} option
     * overrides it.
     */
    private BondType bondType;

    /**
     * Case-insensitive keyword of the option that overrides {@link #bondType}.
     * The option has the form {@code APBondType=<BondType>}.
     */
    private static final String AP_BOND_TYPE_KEY = "APBondType";

    /**
     * Case-insensitive keyword of the option that identifies the atoms in the multiatom SMARTS.
     * The option has the form {@code ATOMIDXS=i,j}.
     */
    public static final String ATOMIDXS_KEY = "ATOMIDXS";

    /**
     * Priority index of this rule. The lower the value, the earlier this rule
     * is used and the more dominant it is over other rules.
     */
    private int priority;

    /**
     * Additional Options
     */
    private List<String> opts;

    /**
     * Keyword of the option that rejects an organic ring of this size or
     * smaller. The option has the form {@code RING>n}.
     */
    private static final String RING_KEY = "RING>";

    /**
     * Keyword of the option that rejects a metal-containing ring of this size
     * or smaller. The option has the form {@code OMRING>n}.
     */
    private static final String OMRING_KEY = "OMRING>";

    /**
     * Value of {@code RING>}, or {@code -1} when the rule has no such option.
     * An organic ring of this size or smaller rejects the matched bond.
     */
    private int ringSizeLimit = -1;

    /**
     * Value of {@code OMRING>}, or {@code -1} when the rule has no such option.
     * A ring of this size or smaller that contains a metal rejects the
     * matched bond.
     */
    private int omRingSizeLimit = -1;

    /**
     * {@code true} when the rule carries the {@code HAPTO} option.
     * Ring-size options are not applied to a haptoligand rule.
     */
    private boolean hapto = false;


//------------------------------------------------------------------------------

    /**
     * Constructor for a cutting rule.
     * @param ruleName name of the rule
     * @param smartsAtm0 the part of the SMARTS query pertaining the first atom.
     * @param smartsAtm1 the part of the SMARTS query pertaining the second atom.
     * @param smartsBnd the part of the SMARTS query pertaining the bond.
     * @param priority the priority index
     * @param opts any additional options.
     * @throws DENOPTIMException 
     */
    public CuttingRule(String ruleName, String smartsAtm0, String smartsAtm1, 
            String smartsBnd, int priority, List<String> opts)
    {
        this.ruleName = ruleName;
        if (ruleName.isEmpty() || ruleName.isBlank())
            throw new IllegalArgumentException("ruleName cannot be '" 
                    + ruleName + "'");
        if (smartsAtm0.isEmpty() || smartsAtm0.isBlank())
            throw new IllegalArgumentException("SMARTS for atom cannot be '" 
                    + smartsAtm0 + "'");
        if (smartsAtm1.isEmpty() || smartsAtm1.isBlank())
            throw new IllegalArgumentException("SMARTS for atom cannot be '" 
                    + smartsAtm1 + "'");
        if (smartsBnd.isEmpty() || smartsBnd.isBlank())
            throw new IllegalArgumentException("SMARTS for bond cannot be '" 
                    + smartsBnd + "'");
        this.smartsAtm0 = smartsAtm0;
        this.smartsAtm1 = smartsAtm1;
        this.smartsBnd = smartsBnd;
        this.priority = priority;
        this.opts = opts;
        parseStoredOptions(opts);
        this.bondType = bondTypeFromSmarts(smartsBnd);
        BondType declaredBondType = bondTypeFromAPBondTypeOption(opts);
        if (declaredBondType != null)
            this.bondType = declaredBondType;

        try
        {
            apc0 = APClass.make(ruleName, 0, bondType);
            apc1 = APClass.make(ruleName, 1, bondType);
        } catch (DENOPTIMException e)
        {
            //cannot happen
        }
    }

//------------------------------------------------------------------------------

    /**
     * Returns the name of the cutting rule
     */
    public String getName()
    {
        return ruleName;
    }
    

//------------------------------------------------------------------------------
    
    /**
     * @return the priority index of this rule.
     */
   public int getPriority()
   {
       return priority;
   }

//------------------------------------------------------------------------------

    /**
     * Get the AP class with sub class 0
     */
    public APClass getAPClass0()
    {
        return apc0;
    }

//------------------------------------------------------------------------------

    /**
     * Get the AP class with sub class 1
     */
    public APClass getAPClass1()
    {
    	if (this.isSymmetric())
    	    return apc0;
    	else
            return apc1;
    }

//------------------------------------------------------------------------------

    /**
     * Get complementary class
     */
    public APClass getComplementaryAPClass(APClass apc)
    {
    	if (this.isSymmetric() && apc.equals(apc0))
    	{
    	    return apc0;
    	} else if (!this.isSymmetric() && apc.equals(apc0)) {
    	    return apc1;
        } else if (!this.isSymmetric() && apc.equals(apc1)) {
            return apc0;
    	} else {
    	    return null;
    	}
    }

//------------------------------------------------------------------------------

    /**
     * Returns the SMARTS query of the whole rule
     */
    public String getWholeSMARTSRule()
    {
        return smartsAtm0+smartsBnd+smartsAtm1;
    }

//------------------------------------------------------------------------------

    /**
     * Get the SMARTS query of the first atom (SubClass 0)
     */
    public String getSMARTSAtom0()
    {
        return smartsAtm0;
    }

//------------------------------------------------------------------------------

    /**
     * Get the SMARTS query of the second atom (SubClass 1)
     */
    public String getSMARTSAtom1()
    {
        return smartsAtm1;
    }

//------------------------------------------------------------------------------

    /**
     * Get the SMARTS query of the bond.
     */
    public String getSMARTSBnd()
    {
        return smartsBnd;
    }

//------------------------------------------------------------------------------

    /**
     * @return true if this rule has further options.
     */
    public boolean hasOptions()
    {
        if (opts.size() > 0)
            return true;
        else
            return false;
    }

//------------------------------------------------------------------------------

    /**
     * @return the indices of the atoms in the multiatom SMARTS on each side of the bond 
     * to cut.
     */
    public int[] getMultiatomIdxs()
    {
        for (String opt : opts)
        {
            if (opt.toUpperCase().startsWith(ATOMIDXS_KEY+"="))
            {
                String[] idxs = opt.trim().split("=")[1].trim().split(",");
                int[] idxsInt = new int[idxs.length];
                for (int i=0; i<idxs.length; i++)
                {
                    idxsInt[i] = Integer.parseInt(idxs[i]);
                }
                return idxsInt;
            }
        }
        return null;
    }

//------------------------------------------------------------------------------

    /**
     * @return true if this rule matches multihapto ligands.
     */
    public boolean isHAPTO()
    {
        if (opts.contains("HAPTO"))
            return true;
        else
            return false;
    }

//------------------------------------------------------------------------------

    /**
     * @return true if this is a symmetric rule (atom SMARTS coincide)
     */
    public boolean isSymmetric()
    {
        if (smartsAtm0.equals(smartsAtm1))
            return true;
        else
            return false;
    }

//------------------------------------------------------------------------------

    /**
     * Returns the list of options.
     */
    public List<String> getOptions()
    {
        return opts;
    }

//------------------------------------------------------------------------------

    /**
     * @return the {@code RING>} size, or {@code -1} when the rule has no
     * such option.
     */
    public int getRingSizeLimit()
    {
        return ringSizeLimit;
    }

//------------------------------------------------------------------------------

    /**
     * @return the {@code OMRING>} size, or {@code -1} when the rule has no
     * such option.
     */
    public int getOmRingSizeLimit()
    {
        return omRingSizeLimit;
    }

//------------------------------------------------------------------------------

    /**
     * Bond order of the AP classes derived from this rule. Comes from the
     * bond SMARTS, ignoring ring and chain constraints, unless an
     * {@code APBondType} option overrides it. Returns -1 when the bond type
     * is not one aliphatic order, for example {@link BondType#ANY}.
     */
    public int getBondOrder()
    {
        switch (bondType)
        {
            case SINGLE:
                return 1;
            case DOUBLE:
                return 2;
            case TRIPLE:
                return 3;
            case QUADRUPLE:
                return 4;
            default:
                return -1;
        }
    }

//------------------------------------------------------------------------------

    /**
     * Interprets a SMARTS bond expression as a DENOPTIM bond type.
     * The expression is parsed by {@link Smarts} as the bond in
     * {@code [*]bond[*]}. Ring, chain, and stereo predicates do not choose
     * the order. One aliphatic order becomes that bond type. An expression
     * that allows more than one order, including {@code ~}, becomes
     * {@link BondType#ANY}.
     * @param smartsBnd the SMARTS bond expression, for example {@code -!@}.
     * @return the bond type described by {@code smartsBnd}.
     * @throws IllegalArgumentException when {@code smartsBnd} is not a
     * bond expression CDK can parse.
     */
    static BondType bondTypeFromSmarts(String smartsBnd)
    {
        IAtomContainer query = SilentChemObjectBuilder.getInstance()
                .newAtomContainer();
        if (!Smarts.parse(query, "[*]" + smartsBnd + "[*]")
                || query.getBondCount() != 1)
        {
            String detail = Smarts.getLastErrorMesg();
            throw new IllegalArgumentException("Cannot interpret bond SMARTS '"
                    + smartsBnd + "'"
                    + (detail == null || detail.isBlank() ? "."
                            : ": " + detail));
        }
        IBond bond = BondRef.deref(query.getBond(0));
        if (!(bond instanceof QueryBond))
        {
            throw new IllegalArgumentException("Cannot interpret bond SMARTS '"
                    + smartsBnd + "'.");
        }
        return toBondType(orderConstraint(
                ((QueryBond) bond).getExpression()));
    }

//------------------------------------------------------------------------------

    /**
     * Aliphatic orders accepted by a parsed SMARTS bond expression.
     * {@code null} means the expression does not constrain bond order.
     */
    private static EnumSet<BondType> orderConstraint(Expr expr)
    {
        switch (expr.type())
        {
            case ALIPHATIC_ORDER:
            case ORDER:
                BondType one = aliphaticOrder(expr.value());
                if (one == null)
                    return EnumSet.noneOf(BondType.class);
                return EnumSet.of(one);
            case SINGLE_OR_DOUBLE:
                return EnumSet.of(BondType.SINGLE, BondType.DOUBLE);
            case SINGLE_OR_AROMATIC:
                return EnumSet.of(BondType.SINGLE);
            case DOUBLE_OR_AROMATIC:
                return EnumSet.of(BondType.DOUBLE);
            case AND:
            {
                EnumSet<BondType> left = orderConstraint(expr.left());
                EnumSet<BondType> right = orderConstraint(expr.right());
                if (left == null)
                    return right;
                if (right == null)
                    return left;
                EnumSet<BondType> both = EnumSet.copyOf(left);
                both.retainAll(right);
                return both;
            }
            case OR:
            {
                EnumSet<BondType> left = orderConstraint(expr.left());
                EnumSet<BondType> right = orderConstraint(expr.right());
                if (left == null && right == null)
                    return null;
                if (left == null || right == null)
                    return allAliphaticOrders();
                EnumSet<BondType> either = EnumSet.copyOf(left);
                either.addAll(right);
                return either;
            }
            case NOT:
            {
                EnumSet<BondType> inner = orderConstraint(expr.left());
                if (inner == null)
                    return null;
                EnumSet<BondType> allowed = allAliphaticOrders();
                allowed.removeAll(inner);
                return allowed;
            }
            case TRUE:
                return allAliphaticOrders();
            default:
                return null;
        }
    }

//------------------------------------------------------------------------------

    private static EnumSet<BondType> allAliphaticOrders()
    {
        return EnumSet.of(BondType.SINGLE, BondType.DOUBLE, BondType.TRIPLE,
                BondType.QUADRUPLE);
    }

//------------------------------------------------------------------------------

    private static BondType aliphaticOrder(int order)
    {
        switch (order)
        {
            case 1:
                return BondType.SINGLE;
            case 2:
                return BondType.DOUBLE;
            case 3:
                return BondType.TRIPLE;
            case 4:
                return BondType.QUADRUPLE;
            default:
                return null;
        }
    }

//------------------------------------------------------------------------------

    private static BondType toBondType(EnumSet<BondType> orders)
    {
        if (orders == null || orders.size() > 1)
            return BondType.ANY;
        if (orders.isEmpty())
            return BondType.UNDEFINED;
        return orders.iterator().next();
    }

//------------------------------------------------------------------------------

    /**
     * Bond type declared by an {@code APBondType} option, if any.
     * The keyword is case insensitive. The value is a {@link BondType} name,
     * also case insensitive, for example {@code APBondType=SINGLE}.
     * This option does not affect which bonds the rule matches.
     * @param opts cutting-rule options, possibly null.
     * @return the declared bond type, or null when the option is absent.
     * @throws IllegalArgumentException when the option is present but its
     * value is missing, repeated with a different value, or not a known
     * {@link BondType}.
     */
    private static BondType bondTypeFromAPBondTypeOption(List<String> opts)
    {
        if (opts == null)
            return null;
        BondType declared = null;
        for (String opt : opts)
        {
            if (opt == null)
                continue;
            String trimmed = opt.trim();
            if (!trimmed.regionMatches(true, 0, AP_BOND_TYPE_KEY, 0,
                    AP_BOND_TYPE_KEY.length()))
                continue;
            String rest = trimmed.substring(AP_BOND_TYPE_KEY.length()).trim();
            if (rest.length() < 2 || rest.charAt(0) != '=')
            {
                throw new IllegalArgumentException("Cutting rule option '"
                        + opt + "' must have the form APBondType=<BondType>.");
            }
            BondType parsed = parseBondTypeName(rest.substring(1).trim());
            if (declared != null && declared != parsed)
            {
                throw new IllegalArgumentException("Conflicting APBondType "
                        + "options: " + declared + " and " + parsed + ".");
            }
            declared = parsed;
        }
        return declared;
    }

//------------------------------------------------------------------------------

    /**
     * @param value a bond-type name such as {@code SINGLE} or {@code any}.
     * @return the matching bond type.
     * @throws IllegalArgumentException when {@code value} is blank or not a
     * {@link BondType} name.
     */
    private static BondType parseBondTypeName(String value)
    {
        if (value == null || value.isBlank())
        {
            throw new IllegalArgumentException(
                    "APBondType option requires a bond type.");
        }
        for (BondType candidate : BondType.values())
        {
            if (candidate.name().equalsIgnoreCase(value))
                return candidate;
        }
        throw new IllegalArgumentException("Unknown APBondType '" + value
                + "'. Expected one of " + java.util.Arrays.toString(
                        BondType.values()) + ".");
    }

//------------------------------------------------------------------------------

    /**
     * @return <code>true</code> if the rule involves metals.
     */
    public boolean involvesMetal()
    {
    	for (String el : DENOPTIMConstants.ALL_METALS)
    	{
    	    if (smartsAtm0.contains(el))
    	    {
    		return true;
    	    }
    	}
        for (String el : DENOPTIMConstants.ALL_METALS)
        {
            if (smartsAtm1.contains(el))
            {
                return true;
            }
        }
        return false;
    }

//------------------------------------------------------------------------------

    /**
     * Returns the string representing this rule.
     */
    public String toString()
    {
        String str = ruleName+"_"+smartsAtm0+smartsBnd+smartsAtm1+
				"_priority:"+priority+
				"_opts:"+opts;
        return str;
    }
    
//------------------------------------------------------------------------------
    
    @Override
    public boolean equals(Object o)
    {
        if (!(o instanceof CuttingRule))
            return false;
                
        CuttingRule other = (CuttingRule) o;
        if (!this.getName().equals(other.getName()))
            return false;
        if (!this.getSMARTSAtom0().equals(other.getSMARTSAtom0()))
            return false;
        if (!this.getSMARTSAtom1().equals(other.getSMARTSAtom1()))
            return false;
        if (!this.getSMARTSBnd().equals(other.getSMARTSBnd()))
            return false;
        if (this.getPriority() != other.getPriority())
            return false;
        if (this.getOptions().size() != other.getOptions().size())
            return false;
        for (int i=0; i<this.getOptions().size(); i++)
        {
            if (!this.getOptions().get(i).equals(other.getOptions().get(i)))
                return false;
        }
        return true;
    }

//------------------------------------------------------------------------------

    /**
     * Reads {@code HAPTO}, {@code RING>}, and {@code OMRING>} once, when the
     * rule is constructed.
     */
    private void parseStoredOptions(List<String> options)
    {
        if (options == null)
            return;
        for (String opt : options)
        {
            if (opt == null)
                continue;
            if (opt.startsWith("HAPTO"))
                hapto = true;
            else if (opt.startsWith(RING_KEY))
                ringSizeLimit = Integer.parseInt(
                        opt.replace(RING_KEY, "").trim());
            else if (opt.startsWith("OMRING"))
                omRingSizeLimit = Integer.parseInt(
                        opt.replace(OMRING_KEY, "").trim());
        }
    }

//------------------------------------------------------------------------------
    
    /**
     * Checks if a given bond satisfies the additional options of this rule
     * beyond the matching of the SMARTS queries.
     * @param matchedBond the bond to test.
     * @param logger where any log should be directed.
     * @return <code>true</code> if the bond satisfies the condition.
     */
    public Boolean satisfiesOptions(MatchedBond matchedBond, Logger logger)
    {
        // Ring-size options are incompatible with HAPTO.
        if (hapto || (ringSizeLimit < 0 && omRingSizeLimit < 0))
            return true;

        IAtom source = matchedBond.getAtmSubClass0();
        IAtom target = matchedBond.getAtmSubClass1();
        IAtomContainer mol = source.getContainer();
        int[] ringSizes = smallestRingsThroughBond(mol, source, target,
                Math.max(ringSizeLimit, omRingSizeLimit));
        int organic = ringSizes[0];
        int withMetal = ringSizes[1];

        if (ringSizeLimit >= 0 && organic <= ringSizeLimit)
        {
            if (logger != null)
            {
                logger.log(Level.FINEST, "Bond between "
                        + mol.indexOf(source) + " and " + mol.indexOf(target)
                        + " matches SMARTS of cutting rule '" + ruleName
                        + "', but does not satisfy RING>" + ringSizeLimit
                        + " as it is part of a " + organic
                        + "-member organic-only ring.");
            }
            return false;
        }
        if (omRingSizeLimit >= 0 && withMetal <= omRingSizeLimit)
        {
            if (logger != null)
            {
                logger.log(Level.FINEST, "Bond between "
                        + mol.indexOf(source) + " and " + mol.indexOf(target)
                        + " matches SMARTS of cutting rule '" + ruleName
                        + "', but does not satisfy OMRING>" + omRingSizeLimit
                        + " as it is part of a " + withMetal
                        + "-member ring including a metal.");
            }
            return false;
        }
        return true;
    }

//------------------------------------------------------------------------------

    /**
     * Smallest rings that contain the bond between {@code source} and
     * {@code target}. The search is a breadth-first distance from that pair,
     * in the same form as CDK's small-ring search: the direct bond is not
     * traversed, and the ring size is the distance between the two atoms
     * plus one. Only bonds CDK has marked as cyclic are followed.
     * <p>
     * The result is {@code {organic, withMetal}}. Each entry is the smallest
     * ring of that kind, or {@link Integer#MAX_VALUE} when none exists at or
     * below {@code maxSize}. A ring is organic when neither endpoint and no
     * atom of the path is a metal. The metal flag travels with the path, so
     * a metallacycle is not reported as an organic ring.
     * </p>
     */
    private static int[] smallestRingsThroughBond(IAtomContainer mol,
            IAtom source, IAtom target, int maxSize)
    {
        int none = Integer.MAX_VALUE;
        int[] sizes = new int[] {none, none};
        if (maxSize < 3)
            return sizes;

        Cycles.markRingAtomsAndBonds(mol);
        IBond direct = mol.getBond(source, target);
        if (direct == null || !direct.isInRing())
            return sizes;

        int sourceIndex = atomIndex(mol, source);
        int targetIndex = atomIndex(mol, target);
        int atomCount = mol.getAtomCount();
        int[][] distance = new int[atomCount][2];
        // Parent of atom i in metal-state s, packed as (index << 1 | state).
        // -1 marks the start of the path. Used to keep the path simple: a
        // walk that returns to an atom it already used is not a ring.
        int[][] parentToken = new int[atomCount][2];
        for (int i=0; i<atomCount; i++)
        {
            distance[i][0] = none;
            distance[i][1] = none;
            parentToken[i][0] = -1;
            parentToken[i][1] = -1;
        }
        int sourceMetal = isMetal(source) ? 1 : 0;
        distance[sourceIndex][sourceMetal] = 0;
        Deque<Integer> queue = new ArrayDeque<Integer>();
        queue.add(sourceIndex << 1 | sourceMetal);

        while (!queue.isEmpty())
        {
            int token = queue.poll();
            int index = token >>> 1;
            int seenMetal = token & 1;
            int dist = distance[index][seenMetal];
            if (dist >= maxSize - 1)
                continue;
            IAtom atom = mol.getAtom(index);
            for (IBond bond : mol.getConnectedBondsList(atom))
            {
                if (bond == direct || !bond.isInRing())
                    continue;
                IAtom neighbor = bond.getOther(atom);
                int neighborIndex = atomIndex(mol, neighbor);
                if (atomOnPath(parentToken, neighborIndex, index, seenMetal))
                    continue;
                int neighborMetal = seenMetal;
                if (neighborMetal == 0 && isMetal(neighbor))
                    neighborMetal = 1;
                int nextDist = dist + 1;
                if (nextDist > maxSize - 1
                        || nextDist >= distance[neighborIndex][neighborMetal])
                    continue;
                distance[neighborIndex][neighborMetal] = nextDist;
                parentToken[neighborIndex][neighborMetal] = token;
                if (neighborIndex != targetIndex)
                    queue.add(neighborIndex << 1 | neighborMetal);
            }
        }

        if (sourceMetal == 0 && !isMetal(target)
                && distance[targetIndex][0] != none)
            sizes[0] = distance[targetIndex][0] + 1;
        if (distance[targetIndex][1] != none)
            sizes[1] = distance[targetIndex][1] + 1;
        return sizes;
    }

//------------------------------------------------------------------------------

    /**
     * @return {@code true} when {@code neighbor} already lies on the path that
     * reached {@code fromIndex} in {@code fromState}.
     */
    private static boolean atomOnPath(int[][] parentToken, int neighbor,
            int fromIndex, int fromState)
    {
        int cursor = fromIndex;
        int state = fromState;
        for (int step=0; step<parentToken.length && cursor >= 0; step++)
        {
            if (cursor == neighbor)
                return true;
            int token = parentToken[cursor][state];
            if (token < 0)
                return false;
            cursor = token >>> 1;
            state = token & 1;
        }
        return false;
    }

//------------------------------------------------------------------------------

    private static int atomIndex(IAtomContainer mol, IAtom atom)
    {
        int index = atom.getIndex();
        if (index >= 0 && index < mol.getAtomCount()
                && mol.getAtom(index) == atom)
            return index;
        return mol.indexOf(atom);
    }

//------------------------------------------------------------------------------

    private static boolean isMetal(IAtom atom)
    {
        return MoleculeUtils.isElement(atom)
                && DENOPTIMConstants.ALL_METALS.contains(atom.getSymbol());
    }

//------------------------------------------------------------------------------

}
