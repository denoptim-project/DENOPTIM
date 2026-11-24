/*
 *   DENOPTIM
 *   Copyright (C) 2019 Marco Foscato <marco.foscato@uib.no>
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

package denoptim.graph.rings;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;

import denoptim.exception.DENOPTIMException;
import denoptim.files.FileUtils;
import denoptim.fragmenter.BridgeHeadFindingRule;
import denoptim.graph.APClass;
import denoptim.io.DenoptimIO;
import denoptim.logging.StaticLogger;
import denoptim.programs.ParameterKey;
import denoptim.programs.RunTimeParameters;


/**
 * Parameters and setting related to handling ring closures.
 *
 * @author Marco Foscato
 */

public class RingClosureParameters extends RunTimeParameters
{
    /**
     * Default of {@code maxRingSize}. {@link #defaultRingSizeBias()} is built
     * for this size.
     */
    private static final int DEFAULT_MAX_RING_SIZE = 9;

    /**
     * Verbosity level passed to the shared logger.
     */
    public static final ParameterKey<Integer> VERBOSITY =
            ParameterKey.verbosity(ParametersType.RC_PARAMS);

    /**
     * Flag activating the ring closing machinery.
     */
    protected boolean closeRings = false;

    /**
     * Flag activating the ring closing machinery.
     */
    public static final ParameterKey<Boolean> CLOSE_RINGS =
            ParameterKey.flag(ParametersType.RC_PARAMS, "CLOSERINGS")
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).closeRings = value);

    /**
     * Same flag as {@link #CLOSE_RINGS}. Any text, including empty, stores
     * true.
     */
    public static final ParameterKey<Boolean> CLOSE_RINGS_EQ =
            ParameterKey.replace(ParametersType.RC_PARAMS, "CLOSERINGS=",
                    Boolean.FALSE,
                    (owner, current, value) -> Boolean.TRUE)
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).closeRings = value);

    /**
     * Flag activating procedures favoring formation of chelates.
     */
    protected boolean buildChelatesMode = false;

    /**
     * Flag activating procedures favoring formation of chelates.
     */
    public static final ParameterKey<Boolean> BUILD_CHELATES_MODE =
            ParameterKey.flag(ParametersType.RC_PARAMS, "BUILDCHELATESMODE")
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).buildChelatesMode = value);

    /**
     * List of metal-coordinating APClasses. Used to identify 'orphan'
     * metal-coordinating sites that give rise to coordination isomerism (i.e.,
     * we have build a specific isomer, but the existence of unused metal-
     * coordinating groups opens for the possibility of binding the metal/s with
     * a different combination of groups).
     */
    protected Set<APClass> metalCoordinatingAPClasses = 
            new HashSet<APClass>();

    /**
     * Metal-coordinating APClasses. Each keyword adds one class and turns
     * chelate building on.
     */
    public static final ParameterKey<Set<APClass>> ORPHAN_AP_CLASS =
            ParameterKey.accumulate(ParametersType.RC_PARAMS, "ORPHANAPCLASS=",
                    Collections.<APClass>emptySet(),
                    RingClosureParameters::parseOrphanApClass)
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).metalCoordinatingAPClasses =
                            value);

    /**
     * Parser for the list of metal-coordinating APClasses.
     */
    private static Set<APClass> parseOrphanApClass(RunTimeParameters owner,
            Set<APClass> current, String value) throws DENOPTIMException
    {
        owner.set(BUILD_CHELATES_MODE, Boolean.TRUE);
        Set<APClass> next = new HashSet<APClass>(current);
        next.add(APClass.make(value));
        return next;
    }

    /**
     * Flag activating the biased selection of closable fragment chains.
     */
    protected boolean selectFragsFromCC = false;

    /**
     * Flag activating the biased selection of closable fragment chains.
     */
    public static final ParameterKey<Boolean> SELECT_FRAGMENTS_FROM_CLOSABLE_CHAINS =
            ParameterKey.flag(ParametersType.RC_PARAMS,
                    "SELECTFRAGMENTSFROMCLOSABLECHAINS")
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).selectFragsFromCC = value);

    /**
     * The ring closability evaluation mode:
     * -1= only ring rize bias
     * 0 = only constitution of candidate ring,
     * 1 = only closability of 3D chain,
     * 2 = both 0 and 1.
     */
    protected int rceMode = -1;

    /**
     * Ring closability evaluation mode.
     */
    public static final ParameterKey<Integer> CLOSABILITY_MODE =
            ParameterKey.replace(ParametersType.RC_PARAMS,
                    "EVALUATIONCLOSABILITYMODE=", Integer.valueOf(-1),
                    RingClosureParameters::parseClosabilityMode)
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).rceMode = value);

    /**
     * Parser for the ring closability evaluation mode: -1= only ring rize
     * bias 0 = only constitution of candidate ring, 1 = only closability
     * of 3D chain, 2 = both 0 and 1.
     */
    private static Integer parseClosabilityMode(RunTimeParameters owner,
            Integer current, String value) throws DENOPTIMException
    {
        switch (value.toUpperCase())
        {
            case "RING_SIZE":
                return Integer.valueOf(-1);
            case "CONSTITUTION":
                return Integer.valueOf(0);
            case "3D-CONFORMATION":
                return Integer.valueOf(1);
            case "CONSTITUTION_AND_3D-CONFORMATION":
                return Integer.valueOf(2);
            default:
                throw new DENOPTIMException(
                        "Unable to understand value '" + value + "'");
        }
    }

    /**
     * Maximum number of rotatable bonds for which conformational space
     * is explored.
     */
    protected int maxRotBonds = 7;

    /**
     * Maximum number of rotatable bonds for which conformational space
     * is explored.
     */
    public static final ParameterKey<Integer> MAX_ROT_BONDS =
            ParameterKey.replace(ParametersType.RC_PARAMS, "MAXROTBONDS=",
                    Integer.valueOf(7),
                    RingClosureParameters::parseRequiredInteger)
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).maxRotBonds = value);

    /**
     * Parser for {@link #MAX_ROT_BONDS}, {@link #MAX_RING_SIZE}, {@link
     * #MIN_RING_CLOSURES}, and {@link #MAX_RING_CLOSURES}.
     */
    private static Integer parseRequiredInteger(RunTimeParameters owner,
            Integer current, String value) throws DENOPTIMException
    {
        try
        {
            return Integer.valueOf(value);
        }
        catch (Throwable t)
        {
            throw new DENOPTIMException(
                    "Unable to understand value '" + value + "'");
        }
    }

    /**
     * Maximum size (number of atoms) in ring closing chain. 
     * The shortest path is considered.
     */
    protected int maxRingSize = DEFAULT_MAX_RING_SIZE;

    /**
     * Maximum size (number of atoms) in a ring closing chain.
     */
    public static final ParameterKey<Integer> MAX_RING_SIZE =
            ParameterKey.replace(ParametersType.RC_PARAMS, "MAXSIZENEWRINGS=",
                    Integer.valueOf(DEFAULT_MAX_RING_SIZE),
                    RingClosureParameters::parseRequiredInteger)
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).maxRingSize = value);

    /**
     * Minimum number of <code>RingClosingAttractor</code>s in a valid graph.
     */
    protected Map<String,Integer> minRcaPerType = new HashMap<String,Integer>();

    /**
     * Minimum number of ring-closing attractors of one type in a valid graph.
     */
    public static final ParameterKey<Map<String,Integer>> MIN_RCA_PER_TYPE =
            ParameterKey.accumulate(ParametersType.RC_PARAMS,
                    "MINRCAPERTYPEPERGRAPH=",
                    Collections.<String,Integer>emptyMap(),
                    RingClosureParameters::parseRcaPerType)
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).minRcaPerType = value);

    /**
     * Parser for {@link #MIN_RCA_PER_TYPE} and {@link #MAX_RCA_PER_TYPE}.
     */
    private static Map<String,Integer> parseRcaPerType(RunTimeParameters owner,
            Map<String,Integer> current, String value) throws DENOPTIMException
    {
        try
        {
            String[] words = value.trim().split("\\s+");
            if (words.length != 2)
            {
                throw new IllegalArgumentException();
            }
            Map<String,Integer> next = new HashMap<String,Integer>(current);
            next.put(words[1], Integer.valueOf(words[0]));
            return next;
        }
        catch (Throwable t)
        {
            throw new DENOPTIMException(
                    "Unable to understand value '" + value + "'");
        }
    }

    /**
     * Maximum number of <code>RingClosingAttractor</code>s in a valid graph.
     */
    protected Map<String,Integer> maxRcaPerType = new HashMap<String,Integer>();

    /**
     * Maximum number of ring-closing attractors of one type in a valid graph.
     */
    public static final ParameterKey<Map<String,Integer>> MAX_RCA_PER_TYPE =
            ParameterKey.accumulate(ParametersType.RC_PARAMS,
                    "MAXRCAPERTYPEPERGRAPH=",
                    Collections.<String,Integer>emptyMap(),
                    RingClosureParameters::parseRcaPerType)
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).maxRcaPerType = value);

    /**
     * Minimum number of <code>RingClosure</code>s in a valid graph.
     */
    protected int minRingClosures = 0;

    /**
     * Minimum number of ring closures in a valid graph.
     */
    public static final ParameterKey<Integer> MIN_RING_CLOSURES =
            ParameterKey.replace(ParametersType.RC_PARAMS,
                    "MINNUMBEROFRINGCLOSURES=", Integer.valueOf(0),
                    RingClosureParameters::parseRequiredInteger)
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).minRingClosures = value);

    /**
     * Maximum number of <code>RingClosure</code>s in a valid graph.
     */
    protected int maxRingClosures = 50;

    /**
     * Maximum number of ring closures in a valid graph.
     */
    public static final ParameterKey<Integer> MAX_RING_CLOSURES =
            ParameterKey.replace(ParametersType.RC_PARAMS,
                    "MAXNUMBERRINGCLOSURES=", Integer.valueOf(50),
                    RingClosureParameters::parseRequiredInteger)
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).maxRingClosures = value);

    /**
     * Maximum value for non-flat bond angle (in degree).
     */
    protected double linearityLimit = 178.5;

    /**
     * Maximum value for a non-flat bond angle (degrees).
     */
    public static final ParameterKey<Double> LINEARITY_LIMIT =
            ParameterKey.replace(ParametersType.RC_PARAMS, "LINEARITYLIMIT=",
                    Double.valueOf(178.5),
                    RingClosureParameters::parseRequiredDouble)
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).linearityLimit = value);

    /**
     * Parser for {@link #LINEARITY_LIMIT}, {@link
     * #DISTANCE_TOLERANCE_FACTOR}, {@link
     * #EXTRA_DISTANCE_TOLERANCE_FACTOR}, {@link #MAX_DOT_PROD}, and {@link
     * #CONF_SEARCH_STEP}.
     */
    private static Double parseRequiredDouble(RunTimeParameters owner,
            Double current, String value) throws DENOPTIMException
    {
        try
        {
            return Double.valueOf(value);
        }
        catch (Throwable t)
        {
            throw new DENOPTIMException(
                    "Unable to understand value '" + value + "'");
        }
    }

    /**
     * Tolerance factor for interatomic distances. This value
     * is the percentage (p) of the average between the attachment point 
     * vector lengths at the head (l_H) and tail (l_T) of a candidate 
     * chain.
     * </br>
     * dt = p * (l_H + l_T) / 2 
     * </br>
     * Interatomic distance criteria are satisfied with a deviation of +/- dt
     */
    protected double rcTolDist = 0.33;

    /**
     * Tolerance factor for interatomic distances.
     */
    public static final ParameterKey<Double> DISTANCE_TOLERANCE_FACTOR =
            ParameterKey.replace(ParametersType.RC_PARAMS,
                    "DISTANCETOLERANCEFACTOR=", Double.valueOf(0.33),
                    RingClosureParameters::parseRequiredDouble)
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).rcTolDist = value);

    /**
     * Extra tolerance factor for interatomic distances. This value (ep) is 
     * multiplied to the tolerance factor (p) when discrete as opposite to 
     * continue variation of torsion angles is performed.
     * With the normal tolerance factor (p) and the lengths of the
     * AP vectors l_H and l_T, the accepted deviation to an interatomic
     * distance (dt) is calculated as
     * </br>
     * dt = ep * p * (l_H + l_T) / 2
     * </br>
     */
    protected double pathConfSearchExtraTol = 1.1;

    /**
     * Extra tolerance factor used for discrete torsion scans.
     */
    public static final ParameterKey<Double> EXTRA_DISTANCE_TOLERANCE_FACTOR =
            ParameterKey.replace(ParametersType.RC_PARAMS,
                    "EXTRADISTANCETOLERANCEFACTOR=", Double.valueOf(1.1),
                    RingClosureParameters::parseRequiredDouble)
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).pathConfSearchExtraTol =
                            value);

    /**
     * Maximum value of dot product between the normalized 
     * attachment point vectors at the head and tail of a candidate chain.
     * Note that perfect alignment implies a dot product of -1.0.
     */
    protected double rcMaxDot = -0.75;

    /**
     * Maximum dot product between normalized head and tail attachment vectors.
     */
    public static final ParameterKey<Double> MAX_DOT_PROD =
            ParameterKey.replace(ParametersType.RC_PARAMS, "MAXDOTPROD=",
                    Double.valueOf(-0.75),
                    RingClosureParameters::parseRequiredDouble)
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).rcMaxDot = value);

    /**
     * Torsion angle step for conformational scan of candidate closable chain
     */
    protected double pathConfSearchStep = 12.0;

    /**
     * Torsion angle step for the conformational scan of a candidate chain.
     */
    public static final ParameterKey<Double> CONF_SEARCH_STEP =
            ParameterKey.replace(ParametersType.RC_PARAMS, "CONFSEARCHSTEP=",
                    Double.valueOf(12.0),
                    RingClosureParameters::parseRequiredDouble)
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).pathConfSearchStep = value);

    /**
     * Relative weight of ring sizes to bias the selection of a ring 
     * combination among the various alternatives.
     */
    protected List<Integer> ringSizeBias = defaultRingSizeBias();

    /**
     * Relative weight of ring sizes. Each keyword sets one size's weight.
     */
    public static final ParameterKey<List<Integer>> RING_SIZE_BIAS =
            ParameterKey.replace(ParametersType.RC_PARAMS, "RINGSIZEBIAS=",
                    defaultRingSizeBias(),
                    RingClosureParameters::parseRingSizeBias)
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).ringSizeBias = value);

    /**
     * Parser for the relative weight of ring sizes to bias the selection
     * of a ring combination among the various alternatives.
     */
    private static List<Integer> parseRingSizeBias(RunTimeParameters owner,
            List<Integer> current, String value) throws DENOPTIMException
    {
        String[] words = value.split("\\s+");
        if (words.length != 2)
        {
            throw new DENOPTIMException(
                    "Unable to read ring size and bias weight from "
                    + "'" + value + "'. Expected syntax is: "
                    + "'5 2' as to specify that 5-member rings "
                    + "are given a weight of 2.");
        }
        int size;
        int weight;
        try
        {
            size = Integer.parseInt(words[0]);
        }
        catch (Throwable t)
        {
            throw new DENOPTIMException("Ring size must be an integer");
        }
        try
        {
            weight = Integer.parseInt(words[1]);
        }
        catch (Throwable t)
        {
            throw new DENOPTIMException("Bias weight must be an integer");
        }
        if (size < 0)
        {
            throw new DENOPTIMException("Ring size must be >= 0");
        }
        if (weight < 0)
        {
            throw new DENOPTIMException("Bias for ring size must be >= 0");
        }
        List<Integer> next = new ArrayList<Integer>(current);
        RingClosureParameters rc = (RingClosureParameters) owner;
        if (size > rc.maxRingSize)
        {
            for (int i = rc.maxRingSize + 1; i < size; i++)
            {
                next.add(0);
            }
            next.add(weight);
            owner.set(MAX_RING_SIZE, Integer.valueOf(size));
        }
        else
        {
            next.set(size, weight);
        }
        return next;
    }

    /**
     * SMARTS defining the constitution-based ring closability condition.
     */
    protected Map<String,String> ringClosabCondAsSMARTS =
                                                 new HashMap<String,String>();

    /**
     * SMARTS defining constitution-based ring closability. Each keyword adds
     * one query.
     */
    public static final ParameterKey<Map<String,String>> CLOSABLE_RING_SMARTS =
            ParameterKey.accumulate(ParametersType.RC_PARAMS,
                    "CLOSABLERINGSMARTS=",
                    Collections.<String,String>emptyMap(),
                    RingClosureParameters::parseClosableRingSmarts)
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).ringClosabCondAsSMARTS =
                            value);

    /**
     * Parser for the SMARTS defining the constitution-based ring
     * closability condition.
     */
    private static Map<String,String> parseClosableRingSmarts(
            RunTimeParameters owner, Map<String,String> current, String value)
    {
        Map<String,String> next = new HashMap<String,String>(current);
        next.put("q" + next.size(), value);
        return next;
    }

    /**
     * Required elements in closable chains.
     */
    protected Set<String> reqElInRings = new HashSet<String>();

    /**
     * Elemental symbols required in closable chains. Each keyword adds one.
     */
    public static final ParameterKey<Set<String>> REQUIRED_ELEMENT_IN_RINGS =
            ParameterKey.accumulate(ParametersType.RC_PARAMS,
                    "REQUIREDELEMENTINRINGS=",
                    Collections.<String>emptySet(),
                    RingClosureParameters::parseRequiredElement)
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).reqElInRings = value);

    /**
     * Parser for the required elements in closable chains.
     */
    private static Set<String> parseRequiredElement(RunTimeParameters owner,
            Set<String> current, String value)
    {
        Set<String> next = new HashSet<String>(current);
        next.add(value);
        return next;
    }

    /**
     * Pathname of the text file containing the list of visited
     * <code>RingClosingConformation</code>s (i.e., index file).
     * The index file is machine-written and is bound to the 
     * corresponding libraries of fragments.
     */
    protected String rccIndex = "";

    /**
     * Pathname of the ring-closing conformation index file.
     */
    public static final ParameterKey<String> RCC_INDEX =
            ParameterKey.replace(ParametersType.RC_PARAMS, "RCCINDEX=", "",
                    ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).rccIndex = value);

    /**
     * Flag controlling the serialization of the 
     * <code>RingClosingConformations</code>. This flag is activated by the
     * keyword providing the pathname of the root folder of the RCCs archive
     */
    protected boolean serializeRCCs = false;

    /**
     * Turns serialization of ring-closing conformations on. Set by
     * {@code RCCFOLDER=}. Not a user keyword.
     */
    public static final ParameterKey<Boolean> SERIALIZE_RCCS =
            ParameterKey.flag(ParametersType.RC_PARAMS, "INTERNAL_SERIALIZERCCS")
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).serializeRCCs = value);

    /**
     * Pathname of the root folder containing the archive of serialized
     * <code>RingClosingConformation</code>s.
     */
    protected String rccFolder = "";

    /**
     * Root folder of the ring-closing conformation archive. Seeing this
     * keyword also turns serialization on.
     */
    public static final ParameterKey<String> RCC_FOLDER =
            ParameterKey.replace(ParametersType.RC_PARAMS, "RCCFOLDER=", "",
                    RingClosureParameters::parseRccFolder)
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).rccFolder = value);

    /**
     * Parser for the pathname of the root folder containing the archive of
     * serialized <code>RingClosingConformation</code>s.
     */
    private static String parseRccFolder(RunTimeParameters owner, String current,
            String value) throws DENOPTIMException
    {
        owner.set(SERIALIZE_RCCS, Boolean.TRUE);
        return ParameterKey.stringAlways().parse(owner, current, value);
    }

    /**
     * Flag controlling conformational search. If <code>true</code> the
     * whole torsional space is scanned looking for ring closing
     * conformations. WARNING! This is very time consuming, but is needed 
     * for the current implementation of the iterdependent ring criterion.
     */
    protected boolean exhaustiveConfSrch = false;

    /**
     * Flag controlling exhaustive conformational search.
     */
    public static final ParameterKey<Boolean> EXHAUSTIVE_CONF_SEARCH =
            ParameterKey.flag(ParametersType.RC_PARAMS, "EXHAUSTIVECONFSEARCH")
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).exhaustiveConfSrch = value);

    /**
     * Flag controlling the ring-closing criterion evaluating the 
     * simultaneous closability of interdependent chains.
     * If <code>true</code> requires the evaluation of interdependent chains.
     */
    protected boolean checkInterdepPaths = false;

    /**
     * Flag requiring evaluation of interdependent chains.
     */
    public static final ParameterKey<Boolean> CHECK_INTERDEPENDENT_CHAINS =
            ParameterKey.flag(ParametersType.RC_PARAMS,
                    "CHECKINTERDEPENDENTCHAINS")
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).checkInterdepPaths = value);

    /**
     * Rules that identify the atoms that can become bridge heads to
     * form fused rings.
     */
    protected List<BridgeHeadFindingRule> bridgeHeadFindingRules;

    /**
     * Rules that identify atoms that can become bridge heads.
     */
    public static final ParameterKey<List<BridgeHeadFindingRule>>
            BRIDGE_HEAD_FINDING_RULES = ParameterKey.<List<BridgeHeadFindingRule>>replace(
                    ParametersType.RC_PARAMS, "BRIDGEHEADFINDINGRULESFILE=",
                    null, RingClosureParameters::parseBridgeHeadRules)
            .mirroredBy((owner, value) ->
                    ((RingClosureParameters) owner).bridgeHeadFindingRules =
                            value);

    /**
     * Parser for the rules that identify the atoms that can become bridge
     * heads to form fused rings.
     */
    private static List<BridgeHeadFindingRule> parseBridgeHeadRules(
            RunTimeParameters owner, List<BridgeHeadFindingRule> current,
            String value) throws DENOPTIMException
    {
        return DenoptimIO.readBridgeHesFindingRules(value);
    }

    /**
     * Flag requesting complete ring closure of all pairs of RCAs in at least
     * one combination of RCAs to consider the calculation successful.
     */
    //TODO-V3 make controllable from parameters side.
    public boolean requireCompleteRingclosure = true;
    
    /**
     * Collection of information about ring-closability of graph substructures.
     */
    private RingClosuresArchive rcArchive;

//-----------------------------------------------------------------------------
    
    /**
     * Constructor
     * @param paramType the type of parameters this instance is meant to collect.
     */
    public RingClosureParameters()
    {
        super(ParametersType.RC_PARAMS);
        rcArchive = new RingClosuresArchive();

        try
        {
            set(BRIDGE_HEAD_FINDING_RULES, DenoptimIO.readBridgeHesFindingRules(
                    new BufferedReader(new InputStreamReader(
                            this.getClass().getClassLoader().getResourceAsStream(
                                        "data/bridge-head_finding_rules.json")))));
        } catch (IOException e)
        {
            // should never happen
            e.printStackTrace();
        }
    }

//----------------------------------------------------------------------------

    public int getClosabilityEvalMode()
    {
        return rceMode;
    }

//----------------------------------------------------------------------------

    public int getMaxNumberRotatableBonds()
    {
        return maxRotBonds;
    }

//----------------------------------------------------------------------------

    public int getMaxRingSize()
    {
        return maxRingSize;
    }

//----------------------------------------------------------------------------

    /**
     * @return the list of biases for ring size. Each value is the weight of 
     * the preference for rings of the size equal to the index of the value 
     * in the list.
     */
    public List<Integer> getRingSizeBias()
    {
        return ringSizeBias;
    }
    
//----------------------------------------------------------------------------

    /**
     * Sets the preference for certain ring sizes or the prohibition to 
     * generate certain rings (i.e., weight = 0).
     * @param biases the list of biases for ring size. Each value is the weight  
     * of the preference for rings of the size equal to the index of the value 
     * in the list.
     */
    public void setRingSizeBias(List<Integer> biases)
    {
        set(RING_SIZE_BIAS, biases);
    }

//------------------------------------------------------------------------------

    /**
     * @param type the elemental symbol of the RCA to consider.
     * @return the minimum allowed number of RCAs or 0, if not set.
     */
    public int getMinRcaPerType(String type)
    {
        if (minRcaPerType.containsKey(type))
            return minRcaPerType.get(type);
        else
            return 0;
    }

//------------------------------------------------------------------------------

    /**
     * @param type the elemental symbol of the RCA to consider.
     * @return the maximum allowed number of RCAs or 0, if not set.
     */
    public int getMaxRcaPerType(String type)
    {
        if (maxRcaPerType.containsKey(type))
            return maxRcaPerType.get(type);
        else
            return 10000;
    }

//------------------------------------------------------------------------------

    public int getMinRingClosures()
    {
        return minRingClosures;
    }

//------------------------------------------------------------------------------

    public int getMaxRingClosures()
    {
        return maxRingClosures;
    }

//----------------------------------------------------------------------------

    public Map<String,String> getConstitutionalClosabilityConds()
    {
        return ringClosabCondAsSMARTS;
    }
    
//----------------------------------------------------------------------------

    /**
     * Sets the list of constitutions that can be formed by ring closure. 
     * SMARTS are used to define such constitutions. Note that the ring-closing
     * attractors are not considered in the definition of the constitution of the
     * ring. 
     * @param ringClosabCondAsSMARTS a map where each entry is a rule that 
     * defined constitutions that can be formed. In each entry, 
     * the key is the name of the rule and is used only for logging, 
     * and the value is the SMARTS query that must be matched for a candidate 
     * ring to be accepted.
     */
    public void setConstitutionalClosabilityConds(
            Map<String,String> ringClosabCondAsSMARTS)
    {
        set(CLOSABLE_RING_SMARTS, ringClosabCondAsSMARTS);
    }

//----------------------------------------------------------------------------

    public int getVerbosity()
    {
        return verbosity;
    }

//-----------------------------------------------------------------------------

    public void allowRingClosures(boolean value)
    {
        Boolean stored = Boolean.valueOf(value);
        set(CLOSE_RINGS, stored);
        set(CLOSE_RINGS_EQ, stored);
    }
    
//-----------------------------------------------------------------------------

    public boolean allowRingClosures()
    {
        return closeRings;
    }

//-----------------------------------------------------------------------------

    public boolean buildChelatesMode()
    {
        return buildChelatesMode;
    }

//----------------------------------------------------------------------------

    public boolean selectFragmentsFromClosableChains()
    {
        return selectFragsFromCC;
    }

//----------------------------------------------------------------------------

    public double getRCDistTolerance()
    {
        return rcTolDist;
    }

//----------------------------------------------------------------------------

    public double getConfPathExtraTolerance()
    {
        return pathConfSearchExtraTol;
    }

//----------------------------------------------------------------------------

    public double getRCDotPrTolerance()
    {
        return rcMaxDot;
    }

//----------------------------------------------------------------------------

    public double getLinearityLimit()
    {
        return linearityLimit;
    }

//----------------------------------------------------------------------------

    public double getPathConfSearchStep()
    {
        return pathConfSearchStep;
    }

//----------------------------------------------------------------------------

    public Set<String> getRequiredRingElements()
    {
        return reqElInRings;
    }
    
//----------------------------------------------------------------------------

    public List<BridgeHeadFindingRule> getBridgeHeadFindingRules()
    {
        return bridgeHeadFindingRules;
    }

//----------------------------------------------------------------------------

    public String getRCCLibraryIndexFile()
    {
        return rccIndex;
    }

//----------------------------------------------------------------------------

    public String getRCCLibraryFolder()
    {
        return rccFolder;
    }
    
//----------------------------------------------------------------------------
    
    public RingClosuresArchive getRingClosuresArchive()
    {
        return rcArchive;
    }

//----------------------------------------------------------------------------

    public boolean doExhaustiveConfSrch()
    {
        return exhaustiveConfSrch;
    }

//----------------------------------------------------------------------------

    public boolean serializeRCCs()
    {
        return serializeRCCs;
    }

//----------------------------------------------------------------------------

    public boolean checkInterdependentChains()
    {
        return checkInterdepPaths;
    }

//----------------------------------------------------------------------------

    public void interpretKeyword(String key, String value)
            throws DENOPTIMException
    {
        if (!applyRegisteredKeyword(key, value))
        {
            String msg = "Keyword '" + key + "' is not a known ring closure-"
                    + "related keyword. Check input files.";
            throw new DENOPTIMException(msg);
        }
    }

//----------------------------------------------------------------------------

    public void checkParameters() throws DENOPTIMException
    {
        String msg = "";
    	if (!closeRings)
    	{
            msg = "The use of ring-closure related keywords "
        		  + "is dependent on the activation of the ring-closing "
        		  + "machinery (use " 
        		  + ParametersType.RC_PARAMS.getKeywordRoot() 
        		  + "CLOSERINGS keyword).";
            throw new DENOPTIMException(msg);
	    }

        if (rceMode > 2)
        {
            msg = "Unknown ring-closure evaluation mode '" + rceMode + "' "
		  + "Acceptable values are: "
          + "-1 (only ring size)"
		  + "0 (only contitutional), "
		  + "1 (only 3D chain), "
		  + "2 (both constitutional and 3D chain). ";
            throw new DENOPTIMException(msg);
        }

        if (rccFolder!="" && !FileUtils.checkExists(rccFolder))
        {
    	    File folder = new File(rccFolder);
    	    try
            {
                folder.mkdir();
            }
            catch (Throwable t2)
            {
                msg = "CyclicGraphHandler can't make folder " + rccFolder
                        + ". " + t2;
                throw new DENOPTIMException(msg);
            }
        }

        if (buildChelatesMode && !closeRings)
        {
            msg = "To use the BuildChelates mode you need to perform "
                  + "experiments capable of closing/opening and modifying "
                  + "rings. See the "
                  + ParametersType.RC_PARAMS.getKeywordRoot() 
                  + "CLOSERINGS keyword "
                  + "and provide the related input (i.e., ring "
                  + "closing attractor fragments).";
            throw new DENOPTIMException(msg);
        }

        for (String type : minRcaPerType.keySet())
        {
            if (minRcaPerType.get(type) > maxRcaPerType.get(type))
            {
                msg = "Check values of max and min number of RCA for type '" 
                        + type+"'.";
                throw new DENOPTIMException(msg);
            }
        }

        if (minRingClosures > maxRingClosures)
        {
            msg = "Check values of minRingClosures and maxRingClosures";
            throw new DENOPTIMException(msg);
        }

    	if (checkInterdepPaths && !exhaustiveConfSrch)
    	{
    	    set(EXHAUSTIVE_CONF_SEARCH, Boolean.TRUE);
    	}
    
    	if (exhaustiveConfSrch)
    	{
    	    msg = "Exhaustive conformational search has been turned ON. "
    		  + "This is a very time consuming task!";
            StaticLogger.appLogger.log(Level.WARNING,msg);
    	}
    
    	if (selectFragsFromCC)
    	{
            msg = "DENOPTIM can guide the selection of fragments to " 
    		  + "those leading to known closable chains. This "
    		  + "functionality is currently under development "
    		  + "and is fully operative only for rings "
    		  + "involving the scaffolds. ";
            StaticLogger.appLogger.log(Level.WARNING,msg);
    	}
    	checkOtherParameters();
    }

//----------------------------------------------------------------------------

    public void processParameters() throws DENOPTIMException
    {
    	rcArchive = new RingClosuresArchive(this);
    	processOtherParameters();
    }
    
//------------------------------------------------------------------------------

    /**
     * Returns the list of parameters in a string with newline characters as
     * delimiters.
     * @return the list of parameters in a string with newline characters as
     * delimiters.
     */

//------------------------------------------------------------------------------

    /**
     * Weights for ring sizes {@code 0} through {@link #DEFAULT_MAX_RING_SIZE}.
     * WARNING: if the default maximum ring size changes, this list has to
     * change with it.
     */
    private static List<Integer> defaultRingSizeBias()
    {
        List<Integer> bias = new ArrayList<Integer>();
        for (int i = 0; i < DEFAULT_MAX_RING_SIZE + 1; i++)
        {
            bias.add(0);
        }
        if (DEFAULT_MAX_RING_SIZE >= 7)
        {
            bias.set(5, 2);
            bias.set(6, 4);
            bias.set(7, 1);
        }
        return bias;
    }
}
