package denoptim.programs.fragmenter;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.openscience.cdk.BondRef;
import org.openscience.cdk.interfaces.IAtom;
import org.openscience.cdk.interfaces.IAtomContainer;
import org.openscience.cdk.interfaces.IBond;
import org.openscience.cdk.isomorphism.Mappings;
import org.openscience.cdk.isomorphism.matchers.Expr;
import org.openscience.cdk.isomorphism.matchers.QueryBond;
import org.openscience.cdk.silent.SilentChemObjectBuilder;
import org.openscience.cdk.smarts.Smarts;

import denoptim.constants.DENOPTIMConstants;
import denoptim.exception.DENOPTIMException;
import denoptim.graph.APClass;
import denoptim.graph.Edge.BondType;
import denoptim.utils.ManySMARTSQuery;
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
     * Checks if a given bond satisfies the additional options of this rule
     * beyond the matching of the SMARTS queries.
     * @param matchedBond the bond to test.
     * @param logger where any log should be directed.
     * @return <code>true</code> if the bond satisfies the condition.
     */
    public Boolean satisfiesOptions(MatchedBond matchedBond, Logger logger)
    {
        IAtom atmS = matchedBond.getAtmSubClass0();
        IAtom atmT = matchedBond.getAtmSubClass1();
        IAtomContainer mol = atmS.getContainer();
        int idxSInMol = mol.indexOf(atmS);
        int idxTInMol = mol.indexOf(atmT);
        
        boolean hasHapto = false;
        boolean checkRings = false;
        int minSzRing = -1;
        boolean checkOMRings = false;
        int minSzOMRing = -1;
        for (String opt : opts)
        {
            if (opt.startsWith("HAPTO"))
                hasHapto = true;
            
            if (opt.startsWith("RING>"))
            {
                checkRings = true;
                minSzRing = Integer.parseInt(opt.replace("RING>","").trim());
                
            } else if (opt.startsWith("OMRING"))
            {
                checkOMRings = true;
                minSzOMRing = Integer.parseInt(opt.replace("OMRING>","").trim());
            }
            // Ootion for multiatom SMARTS is not used here!
        }
        
        // from here it is all about OM/Ring, and these are both incompatible 
        // with HAPTO. So if we have HAPTO we should not test OM/Ring-options
        if (hasHapto)
            return true;
        
        // Build SMARTS queries for rings as large as needed to test criteria
        Map<String,String> allSmarts = new HashMap<String,String>();
        StringBuilder smartsBuilder = new StringBuilder();
        // "ring size" i = 1
        smartsBuilder.append(this.getSMARTSAtom0());
        smartsBuilder.append("1");
        smartsBuilder.append(this.getSMARTSBnd());
        // "ring size" i=2
        smartsBuilder.append(this.getSMARTSAtom1());
        smartsBuilder.append("~");
        // "ring size" from 3 and on
        for (int i=3; i<Math.max(minSzRing, minSzOMRing)+1; i++)
        {
            smartsBuilder.append("[*]~");
            allSmarts.put("ring"+i, smartsBuilder.toString()+"1");
        }
        
        // Find all rings matching the queries
        ManySMARTSQuery msq = new ManySMARTSQuery(mol, allSmarts);
        if (msq.hasProblems())
        {
            if (logger!=null)
            {
                logger.log(Level.WARNING, "Problem matching SMARTS for OM/RING "
                        + "options. Ignoring bond for which we cannot check if "
                        + "we satisfy OM/RING options. " + msq.getMessage());
            }
            return false;
        }
        
        for (int ringSize=3; ringSize<Math.max(minSzRing, minSzOMRing)+1; ringSize++)
        {
            String smartsName = "ring"+ringSize;
            if (msq.getNumMatchesOfQuery(smartsName) == 0)
            {
                continue;
            }
            
            // Get atoms matching cutting rule queries
            Mappings atomsInAllRings = msq.getMatchesOfSMARTS(smartsName);
            for (int[] atmsInOneRing : atomsInAllRings) 
            {
                if (atmsInOneRing[0]==idxSInMol && atmsInOneRing[1]==idxTInMol)
                {
                    boolean isOMRing = false;
                    for (int j=0; j<atmsInOneRing.length; j++)
                    {
                        IAtom atmInRing = mol.getAtom(atmsInOneRing[j]);
                        
                        if (MoleculeUtils.isElement(atmInRing) 
                                && DENOPTIMConstants.ALL_METALS.contains(
                                        atmInRing.getSymbol()))
                        {
                            isOMRing = true;
                            break;
                        }
                    }
                    if (!isOMRing && checkRings && ringSize<=minSzRing)
                    {

                        logger.log(Level.FINEST,"Bond between " + idxSInMol 
                                + " and " + idxTInMol + " matches SMARTS of "
                                + "cutting rule '" + this.ruleName 
                                + "', but does not satisfy "
                                + "RING>" + minSzRing + " as it is part of "
                                + "a " + ringSize + "-member organic-only ring.");
                        return false;
                    }
                    if (isOMRing && checkOMRings && ringSize<=minSzOMRing)
                    {
                        logger.log(Level.FINEST,"Bond between " + idxSInMol 
                                + " and " + idxTInMol + " matches SMARTS of "
                                + "cutting rule '" + this.ruleName 
                                + "', but does not satisfy "
                                + "OMRING>" + minSzOMRing + " as it is part of "
                                + "a " + ringSize + "-member ring including a "
                                + "metal.");
                        return false;
                    }
                }
            }
        }
        return true;
    }

//------------------------------------------------------------------------------

}
