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

package denoptim.programs.fragmenter;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.openscience.cdk.interfaces.IAtom;

import denoptim.constants.DENOPTIMConstants;
import denoptim.exception.DENOPTIMException;
import denoptim.files.FileFormat;
import denoptim.files.FileUtils;
import denoptim.fragmenter.ScaffoldingPolicy;
import denoptim.graph.APClass;
import denoptim.graph.DGraph;
import denoptim.graph.Template.ContractLevel;
import denoptim.graph.Vertex;
import denoptim.graph.Vertex.BBType;
import denoptim.io.DenoptimIO;
import denoptim.programs.ParameterKey;
import denoptim.programs.RunTimeParameters;
import denoptim.utils.FormulaUtils;
import denoptim.utils.ObjectPair;


/**
 * Parameters controlling execution of the fragmenter.
 * 
 * @author Marco Foscato
 */

public class FragmenterParameters extends RunTimeParameters
{
    /**
     * Logger meant to escape configured logging.
     */
    public static final Logger staticLogger = Logger.getLogger(
            FragmenterParameters.class.getName());

    /**
     * Working directory. Empty text is stored.
     */
    public static final ParameterKey<String> WORK_DIR = ParameterKey.replace(
            ParametersType.FRG_PARAMS, "WORKDIR=",
            System.getProperty("user.dir"), ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).workDir = value);

    /**
     * Pathname to the file containing the structures of the molecules 
     * to fragment or the fragments to process.
     */
    private String structuresFile;

    /**
     * Structures to fragment, or fragments to process.
     */
    public static final ParameterKey<String> STRUCTURES_FILE =
            ParameterKey.<String>replace(ParametersType.FRG_PARAMS,
                    "STRUCTURESFILE=", null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).structuresFile = value);

    /**
     * Flag requesting the execution of elemental analysis and comparison 
     * of the content of the structure file against a given molecular formula.
     * This task is meant to identify structures with missing atoms.
     */
    private boolean doCheckFormula = false;

    /**
     * Compare each structure against a molecular formula. Set as a side
     * effect of {@link #FORMULAE_FILE}.
     */
    public static final ParameterKey<Boolean> DO_CHECK_FORMULA =
            ParameterKey.flag(ParametersType.FRG_PARAMS, "INTERNAL_DOCHECKFORMULA")
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).doCheckFormula = value);

    /**
     * Pathname to the file containing the formulae of the molecules 
     * to fragment
     */
    private String formulaeFile;

    /**
     * File of molecular formulae. Also requests elemental analysis.
     */
    public static final ParameterKey<String> FORMULAE_FILE =
            ParameterKey.<String>replace(ParametersType.FRG_PARAMS,
                    "FORMULATXTFILE=", null,
                    FragmenterParameters::parseFormulaeFile)
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).formulaeFile = value);

    /**
     * Parser for the pathname to the file containing the formulae of the
     * molecules to fragment.
     */
    private static String parseFormulaeFile(RunTimeParameters owner,
            String current, String value)
    {
        return storeTextAndEnable(owner, DO_CHECK_FORMULA, value);
    }

    /**
     * Flag requesting the pre-fragmentation filtering of the structures.
     */
    private boolean doPreFilter = false;

    /**
     * Reject structures that match a pre-filter SMARTS. Set as a side
     * effect of {@link #PRE_FILTER_SMARTS}.
     */
    public static final ParameterKey<Boolean> DO_PRE_FILTER =
            ParameterKey.flag(ParametersType.FRG_PARAMS, "INTERNAL_DOPREFILTER")
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).doPreFilter = value);

    /**
     * SMARTS identifying substructures that lead to rejection of a structure
     * before fragmentation. I.e., structures matching any of these queries will
     *  not be fragmented.
     */
    private Set<String> preFilterSMARTS = new HashSet<String>();

    /**
     * SMARTS that reject a structure before fragmentation. Repeated.
     */
    public static final ParameterKey<Set<String>> PRE_FILTER_SMARTS =
            ParameterKey.accumulate(ParametersType.FRG_PARAMS, "PREFILTERSMARTS=",
                    new HashSet<String>(),
                    FragmenterParameters::parsePreFilterSmarts)
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).preFilterSMARTS = value);

    /**
     * Parser for the SMARTS identifying substructures that lead to
     * rejection of a structure before fragmentation.
     */
    private static Set<String> parsePreFilterSmarts(RunTimeParameters owner,
            Set<String> current, String value)
    {
        owner.set(DO_PRE_FILTER, Boolean.TRUE);
        Set<String> next = new HashSet<String>(current);
        next.add(value);
        return next;
    }

    /**
     * Flag requesting the fragmentation of the structures.
     */
    private boolean doFragmentation = false;

    /**
     * Run fragmentation. Set when cutting rules or a template are given,
     * and when no other task was requested.
     */
    public static final ParameterKey<Boolean> DO_FRAGMENTATION =
            ParameterKey.flag(ParametersType.FRG_PARAMS, "INTERNAL_DOFRAGMENTATION")
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).doFragmentation = value);

    /**
     * Pathname to the file containing the cutting rules.
     */
    private String cutRulesFile;

    /**
     * File of cutting rules. Also requests fragmentation.
     */
    public static final ParameterKey<String> CUTTING_RULES_FILE =
            ParameterKey.<String>replace(ParametersType.FRG_PARAMS,
                    "CUTTINGRULESFILE=", null,
                    FragmenterParameters::parseCuttingRulesFile)
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).cutRulesFile = value);

    /**
     * Parser for the pathname to the file containing the cutting rules.
     */
    private static String parseCuttingRulesFile(RunTimeParameters owner,
            String current, String value)
    {
        return storeTextAndEnable(owner, DO_FRAGMENTATION, value);
    }

    /**
     * Flag requesting to extract fragments from graphs.
     */
    private boolean doFragExtractionFromGraphs = false;

    /**
     * Extract fragments from graphs. Set as a side effect of
     * {@link #EXTRACT_FROM_GRAPHS}.
     */
    public static final ParameterKey<Boolean> DO_FRAG_EXTRACTION =
            ParameterKey.flag(ParametersType.FRG_PARAMS,
                    "INTERNAL_DOFRAGEXTRACTIONFROMGRAPHS")
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).doFragExtractionFromGraphs =
                            value);

    /**
     * Graph file to extract fragments from. Also writes the structures-file
     * field and requests extraction.
     */
    public static final ParameterKey<String> EXTRACT_FROM_GRAPHS =
            ParameterKey.<String>replace(ParametersType.FRG_PARAMS,
                    "EXTRACTFROMGRAPHS=", null,
                    FragmenterParameters::parseExtractFromGraphs)
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).structuresFile = value);

    /**
     * Parser for the graph file to extract fragments from.
     */
    private static String parseExtractFromGraphs(RunTimeParameters owner,
            String current, String value)
    {
        return storeTextAndEnable(owner, DO_FRAG_EXTRACTION, value);
    }

    /**
     * Flag requesting to add explicit H atoms.
     */
    private boolean addExplicitH = false;

    /**
     * Add explicit hydrogen atoms.
     */
    public static final ParameterKey<Boolean> ADD_EXPLICIT_H =
            ParameterKey.flag(ParametersType.FRG_PARAMS, "ADDEXPLICITHYDROGEN")
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).addExplicitH = value);

    /**
     * Flag requesting to force-accepting the approximation that converts all
     * unset bond orders to single bond orders. This to signify 'a bond exist'
     * between atoms for which there is no proper bond order. Still, 
     * considerations based on evaluating the bond order will be misguided.
     */
    private boolean acceptUnsetToSingeBOApprox = false;

    /**
     * Accept the conversion of unset bond orders to single bonds.
     */
    public static final ParameterKey<Boolean> UNSET_TO_SINGLE_BO =
            ParameterKey.flag(ParametersType.FRG_PARAMS, "UNSETTOSINGLEBO")
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).acceptUnsetToSingeBOApprox =
                            value);

    /**
     * Flag requesting to do post-fragmentation processing of fragments, i.e.,
     * application of all filtration and rejection rules that can be applied 
     * after fragmentation, though starting from an input that is already a
     * collection of fragments. Essentially, skip fragmentation and filter the 
     * given fragments
     */
    private boolean doFiltering = false;

    /**
     * Filter fragments. Set as a side effect of the rejection and retention
     * keywords.
     */
    public static final ParameterKey<Boolean> DO_FILTERING =
            ParameterKey.flag(ParametersType.FRG_PARAMS, "INTERNAL_DOFILTERING")
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).doFiltering = value);

    /**
     * Pathname to file with fragments that can be ignored.
     */
    private String ignorableFragmentsFile = "";

    /**
     * File of fragments that may be rejected. Also requests filtering.
     */
    public static final ParameterKey<String> IGNORABLE_FRAGMENTS_FILE =
            ParameterKey.replace(ParametersType.FRG_PARAMS, "IGNORABLEFRAGMENTS=",
                    "", FragmenterParameters::parseIgnorableFragmentsFile)
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).ignorableFragmentsFile = value);

    /**
     * Parser for the pathname to file with fragments that can be ignored.
     */
    private static String parseIgnorableFragmentsFile(RunTimeParameters owner,
            String current, String value)
    {
        return storeTextAndEnable(owner, DO_FILTERING, value);
    }

    /**
     * Pathname to file with fragments that will be retained, i.e., any 
     * isomorphic fragment of any of these will be kept, all the rest rejected.
     */
    private String targetFragmentsFile = "";

    /**
     * File of fragments that are retained. Also requests filtering.
     */
    public static final ParameterKey<String> TARGET_FRAGMENTS_FILE =
            ParameterKey.replace(ParametersType.FRG_PARAMS, "TARGETFRAGMENTS=",
                    "", FragmenterParameters::parseTargetFragmentsFile)
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).targetFragmentsFile = value);

    /**
     * Parser for the pathname to file with fragments that will be
     * retained, i.e., any isomorphic fragment of any of these will be
     * kept, all the rest rejected.
     */
    private static String parseTargetFragmentsFile(RunTimeParameters owner,
            String current, String value)
    {
        return storeTextAndEnable(owner, DO_FILTERING, value);
    }

    /**
     * <p>Flag signaling the need to manage isomorphic families, i.e., manage
     * duplicate fragments. This is needed if 
     * we want to identify isomorphic fragments and keep only one 
     * isomorphic fragment (i.e.,
     * remove all duplicate fragments), or more then one isomorphic fragment. 
     * In the latter case, we essentially want to sample the isomorphic family.
     * The extent of this, i.e., the size of the sample is controlled by
     * {@link #isomorphicSampleSize}).</p>
     * <p>Also, if we run multiple threads and want to remove duplicate fragments
     * , each thread may generate a new fragment 
     * that the others have not yet found. Thus, the existence of the new 
     * fragment must be communicated to the other threads avoiding concurrent
     * generation of the same fragment from different threads.</p>
     * The management of isomorphic families involves:<ol>
     * <li>Splitting fragments according to molecular weight (MW) to limit the
     * operations on the list of fragments to a small portion of the entire 
     * list of fragments.</li>
     * <li>Separate collection of unique versions of a fragment (the first found)
     * and of the sample of the family of fragments isomorphic to the first.</li>
     * <li>Thread-safe manipulation of the two MW-split collections: 
     * the unique, and the family sample.</li>
     * <li>Unification of the MW-split collections to obtain the overall result.
     * </li>
     * </ol>
     */
    private boolean doManageIsomorphicFamilies = false;

    /**
     * Keep isomorphic families and drop duplicate fragments.
     */
    public static final ParameterKey<Boolean> REMOVE_DUPLICATES =
            ParameterKey.flag(ParametersType.FRG_PARAMS, "REMOVEDUPLICATES")
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).doManageIsomorphicFamilies =
                            value);

    /**
     * Size of the sample of isomorphic fragments to collect. When this number
     * N is larger then one, we will collect the first N isomorphic forms of
     * each fragment. A value of 1 corresponds to saying "remove all isomorphic
     * duplicates".
     */
    private int isomorphicSampleSize = 1;

    /**
     * How many isomorphic forms of each fragment to keep. A positive value
     * also requests management of isomorphic families.
     */
    public static final ParameterKey<Integer> ISOMORPHIC_SAMPLE_SIZE =
            ParameterKey.replace(ParametersType.FRG_PARAMS,
                    "ISOMORPHICSAMPLESIZE=", Integer.valueOf(1),
                    FragmenterParameters::parseIsomorphicSampleSize)
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).isomorphicSampleSize = value);

    /**
     * Parser for the size of the sample of isomorphic fragments to
     * collect.
     */
    private static Integer parseIsomorphicSampleSize(RunTimeParameters owner,
            Integer current, String value) throws DENOPTIMException
    {
        Integer parsed = parseReportedInt("ISOMORPHICSAMPLESIZE=", value);
        if (parsed.intValue() > 0)
        {
            owner.set(REMOVE_DUPLICATES, Boolean.TRUE);
        }
        return parsed;
    }

    /**
     * Molecular weight slot width for collecting fragments.
     */
    private int mwSlotSize = 10;

    /**
     * Width of a molecular-weight collection slot.
     */
    public static final ParameterKey<Integer> MW_SLOT_SIZE =
            ParameterKey.replace(ParametersType.FRG_PARAMS, "MWSLOTSIZE=",
                    Integer.valueOf(10), FragmenterParameters::parseMwSlotSize)
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).mwSlotSize = value);

    /**
     * Parser for the molecular weight slot width for collecting fragments.
     */
    private static Integer parseMwSlotSize(RunTimeParameters owner,
            Integer current, String value) throws DENOPTIMException
    {
        return parseReportedInt("MWSLOTSIZE=", value);
    }

    /**
     * Flag requesting to reject fragments with minor isotopes.
     */
    private boolean doRejectWeirdIsotopes = true;

    /**
     * Reject fragments that contain minor isotopes. Also requests filtering.
     * The field starts enabled.
     */
    public static final ParameterKey<Boolean> REJECT_MINOR_ISOTOPES =
            ParameterKey.replace(ParametersType.FRG_PARAMS, "REJECTMINORISOTOPES",
                    Boolean.TRUE, FragmenterParameters::parseRejectMinorIsotopes)
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).doRejectWeirdIsotopes = value);

    /**
     * Parser for the flag requesting to reject fragments with minor
     * isotopes.
     */
    private static Boolean parseRejectMinorIsotopes(RunTimeParameters owner,
            Boolean current, String value)
    {
        owner.set(DO_FILTERING, Boolean.TRUE);
        return Boolean.TRUE;
    }

    /**
     * Symbols of elements that lead to rejection of a fragment.
     */
    private Set<String> rejectedElements = new HashSet<String>();

    /**
     * Element symbols that reject a fragment. Repeated. Also requests filtering.
     */
    public static final ParameterKey<Set<String>> REJECTED_ELEMENTS =
            ParameterKey.accumulate(ParametersType.FRG_PARAMS, "REJECTELEMENT=",
                    new HashSet<String>(),
                    FragmenterParameters::parseRejectedElement)
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).rejectedElements = value);

    /**
     * Parser for the symbols of elements that lead to rejection of a
     * fragment.
     */
    private static Set<String> parseRejectedElement(RunTimeParameters owner,
            Set<String> current, String value)
    {
        owner.set(DO_FILTERING, Boolean.TRUE);
        Set<String> next = new HashSet<String>(current);
        next.add(value);
        return next;
    }

    /**
     * Lower limits of formula-based criteria for fragment rejection. I.e., if 
     * a fragment has a formula that counts less then what defined here, it is
     * rejected.
     */
    private Map<String,Double> formulaCriteriaLessThan = 
            new HashMap<String,Double>();

    /**
     * One lower-bound formula criterion. A second occurrence is rejected.
     */
    public static final ParameterKey<Map<String,Double>> FORMULA_LESS_THAN =
            ParameterKey.replace(ParametersType.FRG_PARAMS, "REJFORMULALESSTHAN=",
                    new HashMap<String,Double>(),
                    FragmenterParameters::parseFormulaLessThan)
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).formulaCriteriaLessThan = value);

    /**
     * Parser for the lower limits of formula-based criteria for fragment
     * rejection.
     */
    private static Map<String,Double> parseFormulaLessThan(
            RunTimeParameters owner, Map<String,Double> current, String value)
            throws DENOPTIMException
    {
        if (current.size() > 0)
        {
            throw new DENOPTIMException("Attempt to specify more than one "
                    + "criterion for rejecting fragments based on a "
                    + "lower-limit molecular formula. ");
        }
        Map<String,Double> parsed;
        try
        {
            parsed = FormulaUtils.parseFormula(value);
        }
        catch (Throwable t)
        {
            throw new DENOPTIMException("Unable to parse value of "
                    + "REJFORMULALESSTHAN=: '" + value + "'");
        }
        owner.set(DO_FILTERING, Boolean.TRUE);
        return parsed;
    }

    /**
     * Upper limits of formula-based criteria for fragment rejection. I.e., if 
     * a fragment has a formula that counts more then what defined here, it is
     * rejected.
     */
    private Set<Map<String,Double>> formulaCriteriaMoreThan = 
            new HashSet<Map<String,Double>>();

    /**
     * Upper-bound formula criteria. Repeated.
     */
    public static final ParameterKey<Set<Map<String,Double>>> FORMULA_MORE_THAN =
            ParameterKey.accumulate(ParametersType.FRG_PARAMS,
                    "REJFORMULAMORETHAN=", new HashSet<Map<String,Double>>(),
                    FragmenterParameters::parseFormulaMoreThan)
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).formulaCriteriaMoreThan = value);

    /**
     * Parser for the upper limits of formula-based criteria for fragment
     * rejection.
     */
    private static Set<Map<String,Double>> parseFormulaMoreThan(
            RunTimeParameters owner, Set<Map<String,Double>> current,
            String value) throws DENOPTIMException
    {
        Map<String,Double> parsed;
        try
        {
            parsed = FormulaUtils.parseFormula(value);
        }
        catch (Throwable t)
        {
            throw new DENOPTIMException("Unable to parse value of "
                    + "REJFORMULAMORETHAN=: '" + value + "'");
        }
        owner.set(DO_FILTERING, Boolean.TRUE);
        Set<Map<String,Double>> next = new HashSet<Map<String,Double>>(current);
        next.add(parsed);
        return next;
    }

    /**
     * The initial part of APClasses that lead to rejection of a fragment.
     */
    private Set<String> rejectedAPClasses = new HashSet<String>();

    /**
     * APClass prefixes that reject a fragment. Repeated.
     */
    public static final ParameterKey<Set<String>> REJECTED_AP_CLASSES =
            ParameterKey.accumulate(ParametersType.FRG_PARAMS, "REJECTAPCLASS=",
                    new HashSet<String>(),
                    FragmenterParameters::parseRejectedApClass)
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).rejectedAPClasses = value);

    /**
     * Parser for the initial part of APClasses that lead to rejection of a
     * fragment.
     */
    private static Set<String> parseRejectedApClass(RunTimeParameters owner,
            Set<String> current, String value)
    {
        owner.set(DO_FILTERING, Boolean.TRUE);
        Set<String> next = new HashSet<String>(current);
        next.add(value);
        return next;
    }

    /**
     * Combination of strings matching the beginning of APClass names that 
     * lead to rejection of a fragment.
     */
    private Set<String[]> rejectedAPClassCombinations = new HashSet<String[]>();

    /**
     * Combinations of APClass prefixes that reject a fragment. Repeated.
     */
    public static final ParameterKey<Set<String[]>> REJECTED_AP_CLASS_COMBINATIONS =
            ParameterKey.accumulate(ParametersType.FRG_PARAMS,
                    "REJECTAPCLASSCOMBINATION=", new HashSet<String[]>(),
                    FragmenterParameters::parseRejectedApClassCombination)
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).rejectedAPClassCombinations =
                            value);

    /**
     * Parser for the combination of strings matching the beginning of
     * APClass names that lead to rejection of a fragment.
     */
    private static Set<String[]> parseRejectedApClassCombination(
            RunTimeParameters owner, Set<String[]> current, String value)
    {
        owner.set(DO_FILTERING, Boolean.TRUE);
        Set<String[]> next = new HashSet<String[]>(current);
        next.add(value.split("\\s+"));
        return next;
    }

    /**
     * Upper limit for number of non-H atoms in fragments. Negative number is
     * used to disable checking of the number of atoms.
     */
    private int maxFragHeavyAtomCount = -1;

    /**
     * Maximum heavy-atom count. Also requests filtering.
     */
    public static final ParameterKey<Integer> MAX_FRAG_HEAVY_ATOM_COUNT =
            ParameterKey.replace(ParametersType.FRG_PARAMS, "MAXFRAGSIZE=",
                    Integer.valueOf(-1), FragmenterParameters::parseMaxFragSize)
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).maxFragHeavyAtomCount = value);

    /**
     * Parser for the upper limit for number of non-H atoms in fragments.
     */
    private static Integer parseMaxFragSize(RunTimeParameters owner,
            Integer current, String value) throws DENOPTIMException
    {
        Integer parsed = parseReportedInt("MAXFRAGSIZE=", value);
        owner.set(DO_FILTERING, Boolean.TRUE);
        return parsed;
    }

    /**
     * Lower limit for number of non-H atoms in fragments. Negative number is
     * used to disable checking of the number of atoms.
     */
    private int minFragHeavyAtomCount = -1;

    /**
     * Minimum heavy-atom count. Also requests filtering.
     */
    public static final ParameterKey<Integer> MIN_FRAG_HEAVY_ATOM_COUNT =
            ParameterKey.replace(ParametersType.FRG_PARAMS, "MINFRAGSIZE=",
                    Integer.valueOf(-1), FragmenterParameters::parseMinFragSize)
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).minFragHeavyAtomCount = value);

    /**
     * Parser for the lower limit for number of non-H atoms in fragments.
     */
    private static Integer parseMinFragSize(RunTimeParameters owner,
            Integer current, String value) throws DENOPTIMException
    {
        Integer parsed = parseReportedInt("MINFRAGSIZE=", value);
        owner.set(DO_FILTERING, Boolean.TRUE);
        return parsed;
    }

    /**
     * SMARTS leading to rejection of a fragment.
     */
    private Map<String, String> fragRejectionSMARTS = new HashMap<String, String>();

    /**
     * SMARTS that reject a fragment. Repeated.
     */
    public static final ParameterKey<Map<String,String>> FRAG_REJECTION_SMARTS =
            ParameterKey.accumulate(ParametersType.FRG_PARAMS, "REJECTSMARTS=",
                    new HashMap<String,String>(),
                    FragmenterParameters::parseFilteringSmarts)
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).fragRejectionSMARTS = value);

    /**
     * Parser for {@link #FRAG_REJECTION_SMARTS} and {@link
     * #FRAG_RETENTION_SMARTS}.
     */
    private static Map<String,String> parseFilteringSmarts(
            RunTimeParameters owner, Map<String,String> current, String value)
    {
        owner.set(DO_FILTERING, Boolean.TRUE);
        Map<String,String> next = new HashMap<String,String>(current);
        next.put(value, value);
        return next;
    }

    /**
     * SMARTS leading to retention of a fragment. All fragments not matching one
     * of these are rejected.
     */
    private Map<String, String> fragRetentionSMARTS = new HashMap<String, String>();

    /**
     * SMARTS that retain a fragment. Repeated.
     */
    public static final ParameterKey<Map<String,String>> FRAG_RETENTION_SMARTS =
            ParameterKey.accumulate(ParametersType.FRG_PARAMS, "RETAINSMARTS=",
                    new HashMap<String,String>(),
                    FragmenterParameters::parseFilteringSmarts)
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).fragRetentionSMARTS = value);

    /**
     * Flag signaling the request to analyze each isomorphic family to extract
     * the most representative fragment and make it be the champion of that
     * family.
     */
    private boolean doExtactRepresentativeConformer = false;

    /**
     * Pick a representative conformer for each isomorphic family.
     */
    public static final ParameterKey<Boolean> DO_EXTRACT_REPRESENTATIVE =
            ParameterKey.flag(ParametersType.FRG_PARAMS,
                    "INTERNAL_DOEXTRACTREPRESENTATIVECONFORMER")
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).doExtactRepresentativeConformer =
                            value);

    /**
     * Flag requesting to same cluster centroids rather than the actual fragments
     * that are closest to the centroids.
     */
    private boolean useCentroidsAsRepresentativeConformer = true;

    /**
     * Cluster isomorphic conformers and keep centroids or the most central
     * fragment. Also manages isomorphic families and extracts a representative.
     */
    public static final ParameterKey<Boolean> CLUSTERIZE_AND_COLLECT =
            ParameterKey.replace(ParametersType.FRG_PARAMS,
                    "CLUSTERIZEANDCOLLECT=", Boolean.TRUE,
                    FragmenterParameters::parseClusterizeAndCollect)
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner)
                            .useCentroidsAsRepresentativeConformer = value);

    /**
     * Parser for the flag requesting to same cluster centroids rather than
     * the actual fragments that are closest to the centroids.
     */
    private static Boolean parseClusterizeAndCollect(RunTimeParameters owner,
            Boolean current, String value) throws DENOPTIMException
    {
        owner.set(REMOVE_DUPLICATES, Boolean.TRUE);
        owner.set(DO_EXTRACT_REPRESENTATIVE, Boolean.TRUE);
        switch (value.trim().toUpperCase())
        {
            case "CENTROIDS":
                return Boolean.TRUE;
            case "MOSTCENTRAL":
                return Boolean.FALSE;
            default:
                throw new DENOPTIMException("Unable to parse value of "
                        + "CLUSTERIZEANDCOLLECT=: '" + value + "'");
        }
    }

    /**
     * Flag requesting to print clusters of fragments to file
     */
    private boolean saveClustersOfConformerToFile = false;

    /**
     * Write conformer clusters to file. Also extracts a representative.
     */
    public static final ParameterKey<Boolean> SAVE_CLUSTERS =
            ParameterKey.replace(ParametersType.FRG_PARAMS, "SAVECLUSTERS",
                    Boolean.FALSE, FragmenterParameters::parseSaveClusters)
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).saveClustersOfConformerToFile =
                            value);

    /**
     * Parser for the flag requesting to print clusters of fragments to
     * file.
     */
    private static Boolean parseSaveClusters(RunTimeParameters owner,
            Boolean current, String value)
    {
        owner.set(DO_EXTRACT_REPRESENTATIVE, Boolean.TRUE);
        return Boolean.TRUE;
    }

    /**
     * Size of on-the-fly generated, normally distributed noise-distorted 
     * population of geometries used to determine properties of unimodal 
     * population of distorted points around an N-dimensional point. Used
     * by {@link FragmentClusterer}.
     */
    private int sizeUnimodalPop = 20;

    /**
     * Size of the unimodal noise population used while clustering.
     */
    public static final ParameterKey<Integer> SIZE_UNIMODAL_POP =
            ParameterKey.replace(ParametersType.FRG_PARAMS,
                    "SIZEUNIMODALPOPULATION=", Integer.valueOf(20),
                    (owner, current, value) -> Integer.valueOf(value))
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).sizeUnimodalPop = value);

    /**
     * Maximum amount of absolute noise used to generate normally distributed 
     * noise-distorted population of points around an N-dimensional point.
     * Used by {@link FragmentClusterer}.
     */
    private double maxNoiseUnimodalPop = 0.2;

    /**
     * Maximum noise of the unimodal population used while clustering.
     */
    public static final ParameterKey<Double> MAX_NOISE_UNIMODAL_POP =
            ParameterKey.replace(ParametersType.FRG_PARAMS,
                    "MAXNOISEUNIMODALPOPULATION=", Double.valueOf(0.2),
                    (owner, current, value) -> Double.valueOf(value))
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).maxNoiseUnimodalPop = value);

    /**
     * Factor used to multiply the standard deviation when adding it to the mean
     * of the RMSD for a unimodal
     * population of distorted of points around an N-dimensional point, thus 
     * defining a threshold for deciding whether a query point belong to that
     * population or not.
     * Used by {@link FragmentClusterer}.
     */
    private double factorForSDOnStatsOfUnimodalPop = 1.0;

    /**
     * Weight of the standard deviation when clustering conformers.
     */
    public static final ParameterKey<Double> FACTOR_FOR_SD_UNIMODAL_POP =
            ParameterKey.replace(ParametersType.FRG_PARAMS,
                    "SDWEIGHTUNIMODALPOPULATION=", Double.valueOf(1.0),
                    (owner, current, value) -> Double.valueOf(value))
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).factorForSDOnStatsOfUnimodalPop =
                            value);

    /**
     * The policy for defining the scaffold vertex in a graph that does 
     * not have such a {@link BBType}.
     */
    private ScaffoldingPolicy scaffoldingPolicy = 
            ScaffoldingPolicy.LARGEST_FRAGMENT;

    /**
     * How to choose the scaffold vertex when the graph has none.
     */
    public static final ParameterKey<ScaffoldingPolicy> SCAFFOLDING_POLICY =
            ParameterKey.replace(ParametersType.FRG_PARAMS, "SCAFFOLDINGPOLICY=",
                    ScaffoldingPolicy.LARGEST_FRAGMENT,
                    FragmenterParameters::parseScaffoldingPolicy)
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).scaffoldingPolicy = value);

    /**
     * Parser for the policy for defining the scaffold vertex in a graph
     * that does not have such a {@link BBType}.
     */
    private static ScaffoldingPolicy parseScaffoldingPolicy(
            RunTimeParameters owner, ScaffoldingPolicy current, String value)
            throws DENOPTIMException
    {
        String[] words = value.split("\\s+");
        try
        {
            ScaffoldingPolicy policy = ScaffoldingPolicy.valueOf(
                    words[0].toUpperCase());
            if (ScaffoldingPolicy.ELEMENT.equals(policy))
            {
                if (words.length < 2)
                {
                    throw new DENOPTIMException("Expected elemental "
                            + "symbol after '"
                            + ScaffoldingPolicy.ELEMENT + "', but none "
                            + "found");
                }
                policy.label = words[1];
            }
            return policy;
        }
        catch (Throwable t)
        {
            throw new DENOPTIMException("Unable to parse value of "
                    + "SCAFFOLDINGPOLICY=: '" + value + "'", t);
        }
    }

    /**
     * Flag that enables the embedding of rings in templates upon conversion of
     * molecules into {@link DGraph}.
     */
    protected boolean embedRingsInTemplate = false;

    /**
     * Embed rings in templates when converting molecules to graphs.
     */
    public static final ParameterKey<Boolean> EMBED_RINGS_IN_TEMPLATE =
            ParameterKey.replace(ParametersType.FRG_PARAMS,
                    "EMBEDRINGSINTEMPLATES=", Boolean.FALSE,
                    (owner, current, value) -> Boolean.valueOf(
                            readYesNoTrueFalse(value)))
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).embedRingsInTemplate = value);

    /**
     * Type of constrain defined for any template generated upon conversion of 
     * molecules into {@link DGraph}.
     */
    protected ContractLevel embeddedRingsContract = ContractLevel.FREE;

    /**
     * Contract applied to rings embedded in a template. Empty text keeps
     * the current value.
     */
    public static final ParameterKey<ContractLevel> EMBEDDED_RINGS_CONTRACT =
            ParameterKey.replace(ParametersType.FRG_PARAMS,
                    "RINGEMBEDDINGCONTRACT=", ContractLevel.FREE,
                    (owner, current, value) -> {
                        if (value.length() > 0)
                        {
                            return ContractLevel.valueOf(value);
                        }
                        return current;
                    })
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).embeddedRingsContract = value);

    /**
     * Pathname to file containing a graph to be used as template for fragmentation.
     * If not set, no template will be used.
     */
    private String fragmentationTmplFile = "";

    /**
     * File of graphs used as fragmentation templates. Also requests
     * fragmentation.
     */
    public static final ParameterKey<String> FRAGMENTATION_TMPL_FILE =
            ParameterKey.replace(ParametersType.FRG_PARAMS,
                    "FRAGMENTATIONTEMPLATE=", "",
                    FragmenterParameters::parseFragmentationTemplate)
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).fragmentationTmplFile = value);

    /**
     * Parser for the pathname to file containing a graph to be used as
     * template for fragmentation.
     */
    private static String parseFragmentationTemplate(RunTimeParameters owner,
            String current, String value)
    {
        return storeTextAndEnable(owner, DO_FRAGMENTATION, value);
    }

    /**
     * Maximum number of buffer shells to consider for fragmentation.
     */
    private int maxBufferShellSize = 3;

    /**
     * Bonds around a topology-critical atom considered while matching a
     * template.
     */
    public static final ParameterKey<Integer> MAX_BUFFER_SHELL_SIZE =
            ParameterKey.replace(ParametersType.FRG_PARAMS,
                    "BONDSAROUNDTOPOCRITICATOM=", Integer.valueOf(3),
                    (owner, current, value) -> Integer.valueOf(value))
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).maxBufferShellSize = value);

    /**
     * Number of parallel tasks to run.
     */
    private int numParallelTasks = 1;

    /**
     * Number of parallel fragmenter tasks.
     */
    public static final ParameterKey<Integer> NUM_PARALLEL_TASKS =
            ParameterKey.replace(ParametersType.FRG_PARAMS, "PARALLELTASKS=",
                    Integer.valueOf(1), FragmenterParameters::parseParallelTasks)
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).numParallelTasks = value);

    /**
     * Parser for the number of parallel tasks to run.
     */
    private static Integer parseParallelTasks(RunTimeParameters owner,
            Integer current, String value) throws DENOPTIMException
    {
        try
        {
            return Integer.valueOf(value);
        }
        catch (Throwable t)
        {
            throw new DENOPTIMException("Unable to understand value "
                    + "PARALLELTASKS='" + value + "'");
        }
    }

    /**
     * Log verbosity. Also forwarded to {@link RunTimeParameters#setVerbosity(int)}.
     */
    public static final ParameterKey<Integer> VERBOSITY =
            ParameterKey.verbosity(ParametersType.FRG_PARAMS)
            .mirroredBy((owner, value) ->
                    ((FragmenterParameters) owner).verbosity = value);

    
    /**
     * Molecular formula read-in from CSD file. Data
     * collected by CSD refcode.
     */
    private LinkedHashMap<String, String> formulae;
    
    /**
     * List of cutting rules sorted by priority. Contains either the default
     * cutting rules or the cutting rules specified by the user.
     */
    private List<CuttingRule> cuttingRules;

    /**
     * Lock for {@link #cuttingRules}. An update holds the write lock until the
     * new rules are installed, so a reader or another update waits.
     */
    private final ReentrantReadWriteLock cuttingRulesLock =
            new ReentrantReadWriteLock(true);

    /**
     * Unique identifier of cut operation.
     */
    private AtomicInteger nextCutId = null;

    /**
     * Flag requesting to add dummy atoms on linearities. This to enable 
     * 3D-modeling of the system with internal coordinates.
     */
    private boolean doAddDuOnLinearity = true;

    /**
     * Upper limit for an angle before it is treated as "flat" ("linear")
     * angle, i.e., close enough to 180 DEG.
     */
    private double linearAngleLimit = 170.0;
    
    /**
     * List of fragment that can be rejected.
     */
    private List<Vertex> ignorableFragments = new ArrayList<Vertex>();
    
    /**
     * List of fragment that will be retained, i.e., any 
     * isomorphic fragment of any of these will be kept, all the rest rejected.
     */
    private List<Vertex> targetFragments = new ArrayList<Vertex>();
    
    /**
     * Maximum isomorphic sample size
     */
    public static final int MAXISOMORPHICSAMPLESIZE = 50;
    
    /**
     * Mapping of the molecular weight slot identifier to the file collecting
     * all collected fragments belonging to that MW slot.
     */
    private Map<String,File> mwSlotToAllFragsFile = new HashMap<String,File>();
    
    /**
     * Mapping of the molecular weight slot identifier to the file collecting
     * unique fragments belonging to that MW slot.
     */
    private Map<String,File> mwSlotToUnqFragsFile = new HashMap<String,File>();
    
    /**
     * Counts of isomorphic versions of each known fragment generated in
     * a fragmentation process. The key is a string that identifies the vertex 
     * without having to hold the entire data structure of it.
     */
    private Map<String,Integer> isomorphsCount = new HashMap<String,Integer>();
    
    //TODO: We could use something like the SizeControlledSet used in the EA to 
    // collect unique identifiers.
    
    /**
     * Unique identifier of a family of isomorphic versions of a fragment,.
     */
    private AtomicInteger unqIsomorphicFamilyId = new AtomicInteger(0);
    
    /**
     * Synchronization lock for manipulating a) the collections (i.e., MW slots)
     * of fragments produced by multiple threads and b) the relative information 
     * (i.e., isomorphic family size).
     */
    public final Object MANAGEMWSLOTSSLOCK = new Object();
    
    /**
     * Flag requesting to run fragment clusterer in stand-alone fashion
     */
    private boolean isStandaloneFragmentClustering = false;
    
    /**
     * Flag activating operations depending on 3D structure
     */
    private boolean workingIn3D = true;

    /**
     * List of graphs to be used as templates for fragmentation. If not set,
     * no template will be used.
     */
    private List<DGraph> fragmentationTmpls = new ArrayList<DGraph>();

    /**
     * Atoms to be disconnected to generate Edges. The outer list has one
     * entry per molecule, in the same order as the molecules. Each of those
     * entries is the list of connections for that molecule, and each
     * connection is the atom sets it joins.
     */
    // List sevels: Molecules; connections; atom sets; atoms 
    private List<List<List<List<IAtom>>>> atomPairs = null;

    /**
     * Attachment-point classes for the APs to be created in lieu of the
     * connections in {@link #atomPairs}. The outer list matches molecules.
     * Each inner entry holds the class of the attachment point on the
     * corresponding atom set.
     */
    // List sevels: Molecules; connections; APClasses 
    private List<List<List<APClass>>> apClasses = null;

    /**
     * Which molecule's manually defined cuts {@link #getSelectedConnections()}
     * should apply. The value is an index into the outer lists.
     */
    private int selectedConnectionsMoleculeIndex = 0;

    /**
     * Bundled cutting rules from {@code data/cutting_rules}.
     * Read once, when this class is initialized, and before the bundled
     * capping groups and compatibility matrix. The list cannot be edited.
     * Each {@link FragmenterParameters} receives its own copy of the list.
     */
    private static final List<CuttingRule> BUNDLED_CUTTING_RULES =
            loadBundledCuttingRules();


    /**
     * Flag controlling if multiple matches of a fragmentation template on a 
     * molecule are allowed.
     */
    private boolean allowMultipleMatches = true;

    /**
     * Parameter key for the flag controlling if multiple matches of a 
     * fragmentation template on a molecule are allowed.
     */
    public static final ParameterKey<Boolean> ALLOW_MULTIPLE_MATCHES =
    ParameterKey.replace(ParametersType.FRG_PARAMS,
            "ALLOWMULTIPLEFRAGTEMPLATEMATCHES=", Boolean.FALSE,
            (owner, current, value) -> Boolean.valueOf(
                    readYesNoTrueFalse(value)))
    .mirroredBy((owner, value) ->
            ((FragmenterParameters) owner).allowMultipleMatches = value);

    /**
     * Criteria for selecting the best match of a fragmentation template when
     * multiple matches are found.
     */
    public static enum MultiMatchSelectionCriterion {
        NUMBER_ISOMORPHICS,
        LARGEST_PLACEHOLDERS,
    }

    /**
     * Criteria for selecting the best match of a fragmentation template when
     * multiple matches are found. The key is the name of the criterion, and the
     * value is the object to be used to score the matches. By default,
     * the number of isomorfic fragments is used as first criterion. The
     * criteria are evaluated in order: the first one is applied first, the next
     * is applied only when the first cannot distinguish between the matches,
     * and so on.
     */
    public List<ObjectPair> multiMatchSelectionCriteria = new ArrayList<>();
    {
        multiMatchSelectionCriteria.add(new ObjectPair(
            MultiMatchSelectionCriterion.NUMBER_ISOMORPHICS, null));
    }
    
//------------------------------------------------------------------------------
    
    /**
     * Constructor
     */
    public FragmenterParameters()
    {
        super(ParametersType.FRG_PARAMS);
        this.cuttingRules = new ArrayList<CuttingRule>(BUNDLED_CUTTING_RULES);
    }

//------------------------------------------------------------------------------

    /**
     * Copies loaded fragmentation data and scalars that are not stored as
     * {@link ParameterKey}s. Lists are copied; the graphs, vertices, and
     * cutting rules they hold are shared.
     */
    @Override
    protected void copyOwnValues(RunTimeParameters source)
    {
        FragmenterParameters src = (FragmenterParameters) source;
        if (src.formulae != null)
        {
            formulae = new LinkedHashMap<String, String>(src.formulae);
        }
        src.lockCuttingRulesForUse();
        try
        {
            cuttingRules = new ArrayList<CuttingRule>(src.cuttingRules);
        }
        finally
        {
            src.unlockCuttingRulesForUse();
        }
        doAddDuOnLinearity = src.doAddDuOnLinearity;
        linearAngleLimit = src.linearAngleLimit;
        ignorableFragments = new ArrayList<Vertex>(src.ignorableFragments);
        targetFragments = new ArrayList<Vertex>(src.targetFragments);
        workingIn3D = src.workingIn3D;
        isStandaloneFragmentClustering = src.isStandaloneFragmentClustering;
        fragmentationTmpls = new ArrayList<DGraph>(src.fragmentationTmpls);
        atomPairs = src.atomPairs == null ? null
                : new ArrayList<List<List<List<IAtom>>>>(src.atomPairs);
        apClasses = src.apClasses == null ? null
                : new ArrayList<List<List<APClass>>>(src.apClasses);
        selectedConnectionsMoleculeIndex = src.selectedConnectionsMoleculeIndex;
    }

//------------------------------------------------------------------------------

    /**
     * @return the number of parallel tasks to run. Default is 1.
     */
    public int getNumTasks()
    {
        return numParallelTasks;
    }

//------------------------------------------------------------------------------

    /**
     * Sets the number of parallel tasks to run.
     * @param numParallelTasks
     */
    public void setNumTasks(int numParallelTasks)
    {
        set(NUM_PARALLEL_TASKS, Integer.valueOf(numParallelTasks));
    }
    
//------------------------------------------------------------------------------

    /**
     * @return the pathname to the file containing the structures to work with.
     */
    public String getStructuresFile()
    {
        return structuresFile;
    }

//------------------------------------------------------------------------------
    
    /**
     * Sets the pathname of the file containing input structures.
     * @param structuresFile the pathname.
     */
    public void setStructuresFile(String structuresFile)
    {
        set(STRUCTURES_FILE, structuresFile);
    }

//------------------------------------------------------------------------------
    
    /**
     * Sets the pathname of the file containing molecular formula with a format
     * respecting Cambridge Structural Database format).
     * @param formulaeFile
     */
    public void setFormulaeFile(String formulaeFile)
    {
        set(FORMULAE_FILE, formulaeFile);
    }
    
//------------------------------------------------------------------------------

    /**
     * @return the pathname to the file containing the molecular formulae to 
     * work with.
     */
    public String getFormulaeFile()
    {
        return formulaeFile;
    }

//------------------------------------------------------------------------------

    /**
     * @return the cutting rules currently configured in this set of parameters,
     * which may be the default cutting rules if no cutting rules were configured
     * by the user.
     */
    public List<CuttingRule> getCuttingRules()
    {
        lockCuttingRulesForUse();
        try
        {
            return cuttingRules;
        }
        finally
        {
            unlockCuttingRulesForUse();
        }
    }
    
//------------------------------------------------------------------------------

    /**
     * Assigns the cutting rules loaded from the input.
     */
    public void setCuttingRules(List<CuttingRule> cuttingRules)
    {
        lockCuttingRulesForUpdate();
        try
        {
            this.cuttingRules = cuttingRules;
        }
        finally
        {
            unlockCuttingRulesForUpdate();
        }
    }

//------------------------------------------------------------------------------

    /**
     * Blocks until the cutting rules can be read.
     */
    public void lockCuttingRulesForUse()
    {
        cuttingRulesLock.readLock().lock();
    }

//------------------------------------------------------------------------------

    /**
     * Releases a lock taken with {@link #lockCuttingRulesForUse()}.
     */
    public void unlockCuttingRulesForUse()
    {
        cuttingRulesLock.readLock().unlock();
    }

//------------------------------------------------------------------------------

    /**
     * Blocks until the cutting rules can be replaced. Holds every read or
     * further update until {@link #unlockCuttingRulesForUpdate()} runs.
     */
    public void lockCuttingRulesForUpdate()
    {
        cuttingRulesLock.writeLock().lock();
    }

//------------------------------------------------------------------------------

    /**
     * Releases a lock taken with {@link #lockCuttingRulesForUpdate()}.
     */
    public void unlockCuttingRulesForUpdate()
    {
        cuttingRulesLock.writeLock().unlock();
    }

//------------------------------------------------------------------------------

    /**
     * Reads cutting rules from {@code file} and installs them. The write lock
     * is held from the start of the read until the new list is published.
     * @param file the cutting-rules file
     * @throws DENOPTIMException when the file cannot be read
     */
    public void replaceCuttingRulesFromFile(File file) throws DENOPTIMException
    {
        lockCuttingRulesForUpdate();
        try
        {
            List<CuttingRule> loaded = new ArrayList<CuttingRule>();
            DenoptimIO.readCuttingRules(file, loaded);
            this.cuttingRules = loaded;
        }
        finally
        {
            unlockCuttingRulesForUpdate();
        }
    }
    
//------------------------------------------------------------------------------

    /**
     * Assigns the pathname to the cutting rules file.
     */
    public void setCuttingRulesFilePathname(String pathname)
    {
        set(CUTTING_RULES_FILE, pathname);
    }
    
//------------------------------------------------------------------------------

    /**
     * @return the pathname to the cutting rules file.
     */
    public String getCuttingRulesFilePathname()
    {
        return cutRulesFile;
    }

//------------------------------------------------------------------------------

    /**
     * @return the list of molecular formulae read-in from text file.
     */
    public LinkedHashMap<String, String> getFormulae()
    {
        return formulae;
    }

//------------------------------------------------------------------------------
    
    /**
     * @return <code>true</code> if we are asked to perform the comparison of
     * each element (i.e., elemental analysis) present in the
     * structure file ({@link #structuresFile}) against that of a given 
     * molecular formula, which comes from the {@link #formulaeFile}.
     */
    public boolean doCheckFormula()
    {
        return doCheckFormula;
    }

//------------------------------------------------------------------------------

    /**
     * Sets the value of the flag controlling the execution of elemental analysis
     * on the structures.
     * @param checkFormula use <code>true</code> to request the elemental analysis.
     */
    public void setCheckFormula(boolean checkFormula)
    {
        set(DO_CHECK_FORMULA, Boolean.valueOf(checkFormula));
    }
    
    
//------------------------------------------------------------------------------
    
    /**
     * @return <code>true</code> if we are asked to filter initial structures.
     */
    public boolean doPreFilter()
    {
        return doPreFilter;
    }
    
//------------------------------------------------------------------------------
    
    /**
     * @return the SMARTS queries identifying substructures that lead to 
     * rejection of a structure before fragmentation.
     */
    public Set<String> getPreFiltrationSMARTS()
    {
        return preFilterSMARTS;
    }
    
//------------------------------------------------------------------------------
    
    /**
     * @return <code>true</code> if we are asked to fragment structures.
     */
    public boolean doFragmentation()
    {
        return doFragmentation;
    }

//------------------------------------------------------------------------------

    /**
     * @return <code>true</code> if we are asked to extract fragments from graphs.
     */
    public boolean doFragExtractionFromGraphs()
    {
        return doFragExtractionFromGraphs;
    }
    
//------------------------------------------------------------------------------

    /**
     * @return <code>true</code> if we want to remove fragments that contain
     * isotopes that are not the major isotope for that element.
     */
    public boolean doRejectWeirdIsotopes()
    {
        return doRejectWeirdIsotopes;
    }
    
//------------------------------------------------------------------------------
    
    /**
     * @return <code>true</code> if we want to add dummy atoms to resolve
     * linearities in internal coordinates.
     */
    public boolean doAddDuOnLinearity()
    {
        return doAddDuOnLinearity;
    }
    
//------------------------------------------------------------------------------

    /**
     * @return the elemental symbols leading to rejection of a fragment.
     */
    public Set<String> getRejectedElements()
    {
        return rejectedElements;
    }
    
//------------------------------------------------------------------------------

    /**
     * @return the formula-based criteria to reject a fragment if there are too
     * few atoms of a certain element.
     */
    public Map<String, Double> getRejectedFormulaLessThan()
    {
        return formulaCriteriaLessThan;
    }
  
//------------------------------------------------------------------------------
    
    /**
     * @return the formula-based criteria to reject a fragment if there are too
     * many atoms of a certain element.
     */
    public Set<Map<String, Double>> getRejectedFormulaMoreThan()
    {
        return formulaCriteriaMoreThan;
    }

//------------------------------------------------------------------------------
    
    /**
     * @return the classes leading to rejection of a fragment.
     */
    public Set<String> getRejectedAPClasses()
    {
        return rejectedAPClasses;
    }

//------------------------------------------------------------------------------
    
    /**
     * @return the combinations of classes leading to rejection of a fragment.
     */
    public Set<String[]> getRejectedAPClassCombinations()
    {
        return rejectedAPClassCombinations;
    }

//------------------------------------------------------------------------------
    
    /**
     * @return the max number of heavy atoms to retain a fragment.
     */
    public int getMaxFragHeavyAtomCount()
    {
        return maxFragHeavyAtomCount;
    }

//------------------------------------------------------------------------------
    
    /**
     * @return the min number of heavy atoms to retain a fragment.
     */
    public int getMinFragHeavyAtomCount()
    {
        return minFragHeavyAtomCount;
    }

//------------------------------------------------------------------------------
    
    /**
     * @return the SMARTS that lead to rejection of a fragment.
     */
    public Map<String, String> getFragRejectionSMARTS()
    {
        return fragRejectionSMARTS;
    }

//------------------------------------------------------------------------------
    
    /**
     * @return the SMARTS that lead to retention of a fragment.
     */
    public Map<String, String> getFragRetentionSMARTS()
    {
        return fragRetentionSMARTS;
    }

//------------------------------------------------------------------------------

    public void setRejectWeirdIsotopes(boolean doRejectWeirdIsotopes)
    {
        set(REJECT_MINOR_ISOTOPES, Boolean.valueOf(doRejectWeirdIsotopes));
    }

//------------------------------------------------------------------------------
    
    public void setRejectedElements(Set<String> rejectedElements)
    {
        set(REJECTED_ELEMENTS, rejectedElements);
    }

//------------------------------------------------------------------------------
    
    public void setRejectedFormulaLessThan(
            Map<String, Double> formulaMax)
    {
        set(FORMULA_LESS_THAN, formulaMax);
    }

//------------------------------------------------------------------------------
    
    public void setRejectedFormulaMoreThan(
            Set<Map<String, Double>> formulaCriteriaMoreThan)
    {
        set(FORMULA_MORE_THAN, formulaCriteriaMoreThan);
    }

//------------------------------------------------------------------------------
    
    public void setRejectedAPClasses(Set<String> rejectedAPClasses)
    {
        set(REJECTED_AP_CLASSES, rejectedAPClasses);
    }

//------------------------------------------------------------------------------
    
    public void setRejectedAPClassCombinations(
            Set<String[]> rejectedAPClassCombinations)
    {
        set(REJECTED_AP_CLASS_COMBINATIONS, rejectedAPClassCombinations);
    }

//------------------------------------------------------------------------------
    
    public void setMaxFragHeavyAtomCount(int maxFragHeavyAtomCount)
    {
        set(MAX_FRAG_HEAVY_ATOM_COUNT, Integer.valueOf(maxFragHeavyAtomCount));
    }

//------------------------------------------------------------------------------
    
    public void setMinFragHeavyAtomCount(int minFragHeavyAtomCount)
    {
        set(MIN_FRAG_HEAVY_ATOM_COUNT, Integer.valueOf(minFragHeavyAtomCount));
    }

//------------------------------------------------------------------------------
    
    public void setFragRejectionSMARTS(Map<String, String> fragRejectionSMARTS)
    {
        set(FRAG_REJECTION_SMARTS, fragRejectionSMARTS);
    }

//------------------------------------------------------------------------------
    
    public void setFragRetentionSMARTS(Map<String, String> fragRetentionSMARTS)
    {
        set(FRAG_RETENTION_SMARTS, fragRetentionSMARTS);
    }

//------------------------------------------------------------------------------
    
    /**
     * @return list of fragment that can be rejected.
     */
    public List<Vertex> getIgnorableFragments()
    {
        return ignorableFragments;
    }
    
//------------------------------------------------------------------------------
    
    /**
     * @return the list of fragment that will be retained, i.e., any 
     * isomorphic fragment of any of these will be kept, all the rest rejected.
     */
    public List<Vertex> getTargetFragments()
    {
        return targetFragments;
    }
    
//------------------------------------------------------------------------------

    /**
     * <p>One needs to manage isomorphic families, i.e., manage
     * duplicate fragments if we want to identify isomorphic fragments and 
     * keep only one 
     * isomorphic fragment (i.e.,
     * remove all duplicate fragments), or more then more isomorphic fragment. 
     * In the latter case, we essentially want to sample the isomorphic family.
     * The extent of this, i.e., the size of the sample is controlled by
     * {@link #isomorphicSampleSize}).</p>
     * <p>Also, if we run multiple threads and want to remove duplicate fragments
     * , each of thread may generate a new fragment 
     * that the others have not yet found. Thus, the existence of the new 
     * fragment must be communicated to the other threads avoiding concurrent
     * generation of the same fragment from different threads.</p>
     * 
     * The management of isomorphic families involves:<ol>
     * <li>Splitting fragments according to molecular weight (MW) to limit the
     * operations on the list of fragments to a small portion of the entire 
     * list of fragments.</li>
     * <li>Separate collection of unique versions of a fragment (the first found)
     * and of the sample of the family of fragments isomorphic to the first.</li>
     * <li>Thread-safe manipulation of the two MW-split collections: 
     * the unique, and the family sample.</li>
     * <li>Unification of the MW-split collections to obtain the overall result.
     * </li>
     * </ol>
     * @return <code>true</code> if we need to manage isomorphic families.
     */
    public boolean doManageIsomorphicFamilies()
    {
        return doManageIsomorphicFamilies;
    }
    
//------------------------------------------------------------------------------

    public int getIsomorphicSampleSize()
    {
        return isomorphicSampleSize;
    }

//------------------------------------------------------------------------------

    public void setIsomorphicSampleSize(int isomorphicSampleSize)
    {
        set(ISOMORPHIC_SAMPLE_SIZE, Integer.valueOf(isomorphicSampleSize));
    }

//------------------------------------------------------------------------------

    public int getMWSlotSize()
    {
        return mwSlotSize;
    }

//------------------------------------------------------------------------------

    public void setMWSlotSize(int mwSlotSize)
    {
        set(MW_SLOT_SIZE, Integer.valueOf(mwSlotSize));
    }

//------------------------------------------------------------------------------

    public Map<String, File> getMWSlotToAllFragsFile()
    {
        return mwSlotToAllFragsFile;
    }

//------------------------------------------------------------------------------

    public void setMWSlotToAllFragsFile(Map<String, File> mwSlotToAllFragsFile)
    {
        this.mwSlotToAllFragsFile = mwSlotToAllFragsFile;
    }

//------------------------------------------------------------------------------

    public Map<String, File> getMWSlotToUnqFragsFile()
    {
        return mwSlotToUnqFragsFile;
    }
    
//------------------------------------------------------------------------------

    /**
     * Builds the pathname of the file meant to hold unique fragments 
     * from within a given MW slot, i.e., holding the unique version of 
     * isomorphic fragment families.
     * @param mwSlotId the identifier of the MW slot.
     * @return the file collecting the unique version of isomorphic fragment
     * families in the MW range of interest.
     */
    public File getMWSlotFileNameUnqFrags(String mwSlotId)
    {
        return new File(getWorkDirectory() + DenoptimIO.FS 
                + DENOPTIMConstants.MWSLOTFRAGSFILENAMEROOT + mwSlotId 
                + DENOPTIMConstants.MWSLOTFRAGSUNQFILENANEEND + "."
                + DENOPTIMConstants.TMPFRAGFILEFORMAT.getExtension());
    }
    
//------------------------------------------------------------------------------

    /**
     * Builds the pathname of the file meant to hold all isomorphic fragments 
     * from a given MW slot.
     * @param mwSlotId the identifier of the MW slot.
     * @return the file collecting all isomorphic fragment
     * families in the MW range of interest.
     */
    public File getMWSlotFileNameAllFrags(String mwSlotId)
    {
        return new File(getWorkDirectory() + DenoptimIO.FS 
                + DENOPTIMConstants.MWSLOTFRAGSFILENAMEROOT + mwSlotId 
                + DENOPTIMConstants.MWSLOTFRAGSALLFILENANEEND + "."
                + DENOPTIMConstants.TMPFRAGFILEFORMAT.getExtension());
    }

//------------------------------------------------------------------------------

    /**
     * @return the counts of isomorphic versions of each fragment.
     */
    public Map<String,Integer> getIsomorphsCount()
    {
        return isomorphsCount;
    }

//------------------------------------------------------------------------------

    /**
     * Produced a new unique identifier for a family of isomorphic fragments.
     * @return the unique ID.
     */
    public String newIsomorphicFamilyID()
    {
        return "IsomorphicFamily_" + unqIsomorphicFamilyId.getAndIncrement();
    }
    
//------------------------------------------------------------------------------

    /**
     * @return <code>true</code> if we want to do post-processing (i.e., filter 
     * and reject or collect fragments) on a given list of fragments (i.e.,
     * the input), thus skipping any fragmentation.
     */
    public boolean doFiltering()
    {
        return doFiltering;
    }
    
//------------------------------------------------------------------------------
    
    /**
     * @return <code>true</code> if we are asked to add explicit H atoms.
     */
    public boolean addExplicitH()
    {
        return addExplicitH;
    }
    
//------------------------------------------------------------------------------
    
    /**
     * Give <code>true</code> to add explicit H atoms on all atoms. Useful,
     * when importing molecules with implicit H notation.
     */
    public void setAddExplicitH(boolean addExplicitH)
    {
        set(ADD_EXPLICIT_H, Boolean.valueOf(addExplicitH));
    }
    
//------------------------------------------------------------------------------

    /**
     * @return <code>true</code> if we are want to ignore the fact we have 
     * translated unset bond orders to single-order bonds.
     */
    public boolean acceptUnsetToSingeBO()
    {
        return acceptUnsetToSingeBOApprox;
    }
    
//-----------------------------------------------------------------------------

    /**
     * @param embedRingsInTemplate the flag that enables the embedding of rings 
     * in templates upon conversion of molecules into {@link DGraph} .
     */
    public void setEmbedRingsInTemplate(boolean embedRingsInTemplate)
    {
        set(EMBED_RINGS_IN_TEMPLATE, Boolean.valueOf(embedRingsInTemplate));
    }
    
//-----------------------------------------------------------------------------

    /**
     * @return the flag that enables the embedding of rings in templates upon 
     * conversion of molecules into {@link DGraph} .
     */
    public boolean embedRingsInTemplate()
    {
        return embedRingsInTemplate;
    }
    
//------------------------------------------------------------------------------

    /**
     * @param embeddedRingsContract the type of constrain defined for any 
     * template generated upon 
     * conversion of molecules into {@link DGraph}.
     */
    public void setEmbeddedRingsContract(ContractLevel embeddedRingsContract)
    {
        set(EMBEDDED_RINGS_CONTRACT, embeddedRingsContract);
    }
    
//------------------------------------------------------------------------------

    /**
     * @return the type of constrain defined for any template generated upon 
     * conversion of molecules into {@link DGraph}.
     */
    public ContractLevel getEmbeddedRingsContract()
    {
        return embeddedRingsContract;
    }

//------------------------------------------------------------------------------    

    /**
     * @param sp the policy for defining the scaffold vertex in a graph that does 
     * not have such a {@link BBType}.
     */
    public void setScaffoldingPolicy(ScaffoldingPolicy sp)
    {
        set(SCAFFOLDING_POLICY, sp);
    }
    
//------------------------------------------------------------------------------    

    /**
     * @return the policy for defining the scaffold vertex in a graph that does 
     * not have such a {@link BBType}.
     */
    public ScaffoldingPolicy getScaffoldingPolicy()
    {
        return scaffoldingPolicy;
    }

//------------------------------------------------------------------------------

    /**
     * @return the graph to be used as template for fragmentation. If not set,
     * no template will be used.
     */
    public List<DGraph> getFragmentationTmpls()
    {
        return fragmentationTmpls;
    }

//-----------------------------------------------------------------------------

    /**
     * @param allowMultipleMatches the flag that enables multiple matches of a 
     * fragmentation template on a molecule.
     */
    public void setAllowMultipleMatches(boolean allowMultipleMatches)
    {
        set(ALLOW_MULTIPLE_MATCHES, Boolean.valueOf(allowMultipleMatches));
    }
    
//-----------------------------------------------------------------------------

    /**
     * @return the flag that enables multiple matches of a fragmentation template 
     * on a molecule.
     */
    public boolean allowMultipleMatches()
    {
        return allowMultipleMatches;
    }

//------------------------------------------------------------------------------

    /**
     * @return the maximum number of bonds to consider for including atoms around 
     * topology-critical atoms when trying to find a unique mapping between the 
     * template graph and the molecular structure.
     */
    public int getMaxBufferShellSize()
    {
        return maxBufferShellSize;
    }

//------------------------------------------------------------------------------

    public void setMaxBufferShellSize(int maxBufferShellSize)
    {
        set(MAX_BUFFER_SHELL_SIZE, Integer.valueOf(maxBufferShellSize));
    }

//------------------------------------------------------------------------------

    public AtomicInteger getNextCutIdGenerator()
    {
        return nextCutId;
    }

//------------------------------------------------------------------------------

    public void setNextCutIdGenerator(AtomicInteger nextCutIdGenerator)
    {
        this.nextCutId = nextCutIdGenerator;
    }

//------------------------------------------------------------------------------

    /**
     * @return the next unique identifier of a cut operation.
     */
    public Integer getNextCutId()
    {
        return nextCutId.getAndIncrement();
    }

//------------------------------------------------------------------------------

    /**
     * Restart the counter of the next unique identifier of a cut operation. 
     * This may breake uniqueness of the cut id, and it is meant to be used
     * when we are sure the id does not conflict with previous ones.
     */
    public void restartNextCutId()
    {
        this.nextCutId = new AtomicInteger(0);
    }

//------------------------------------------------------------------------------
    
    private static String storeTextAndEnable(RunTimeParameters owner,
            ParameterKey<Boolean> flag, String value)
    {
        owner.set(flag, Boolean.TRUE);
        return value == null ? "" : value.trim();
    }

//------------------------------------------------------------------------------

    private static Integer parseReportedInt(String keyword, String value)
            throws DENOPTIMException
    {
        try
        {
            return Integer.valueOf(value);
        }
        catch (Throwable t)
        {
            throw new DENOPTIMException("Unable to parse value of " + keyword
                    + ": '" + value + "'");
        }
    }

//------------------------------------------------------------------------------

    /**
     * Processes a keyword/value pair and assign the related parameters.
     * @param key the keyword as string
     * @param value the value as a string
     * @throws DENOPTIMException
     */
    public void interpretKeyword(String key, String value)
            throws DENOPTIMException
    {
        if (!applyRegisteredKeyword(key, value))
        {
            String msg = "Keyword " + key + " is not a known Fragmenter-"
                    + "related keyword. Check input files.";
            throw new DENOPTIMException(msg);
        }
    }

//------------------------------------------------------------------------------

    /**
     * Completes initialization of {@link #BUNDLED_CUTTING_RULES}.
     * Fragment-space defaults call this before reading capping groups and
     * the compatibility matrix, so cutting rules define AP-class bond types
     * first.
     */
    public static void ensureBundledCuttingRulesLoaded()
    {
        // Touching the field runs this class's static initialization, which
        // reads data/cutting_rules.
        BUNDLED_CUTTING_RULES.size();
    }

//------------------------------------------------------------------------------

    /**
     * Default cutting rules bundled in {@code data/cutting_rules}.
     * The rules are the shared list read when this class is initialized.
     * The returned list is a new list of those rules, so callers can edit
     * the list without affecting the shared rules or other parameter objects.
     * @return a mutable list of the default cutting rules
     */
    public static List<CuttingRule> getDefaultCuttingRules()
    {
        return new ArrayList<CuttingRule>(BUNDLED_CUTTING_RULES);
    }

//------------------------------------------------------------------------------

    private static List<CuttingRule> loadBundledCuttingRules()
    {
        try
        {
            return Collections.unmodifiableList(readBundledCuttingRules(
                    FragmenterParameters.class.getClassLoader()));
        }
        catch (IOException | DENOPTIMException e)
        {
            throw new ExceptionInInitializerError(e);
        }
    }

//------------------------------------------------------------------------------

    private static List<CuttingRule> readBundledCuttingRules(
            ClassLoader classLoader) throws IOException, DENOPTIMException
    {
        List<CuttingRule> defaultCuttingRules = new ArrayList<CuttingRule>();
        BufferedReader reader = null;
        try {
            reader = new BufferedReader(
                    new InputStreamReader(classLoader.getResourceAsStream(
                                    "data/cutting_rules")));
            DenoptimIO.readCuttingRules(reader, defaultCuttingRules,
                    "bundled jar");
        } finally {
            if (reader!=null)
                reader.close();
        }
        return defaultCuttingRules;
    }

//------------------------------------------------------------------------------

    /**
     * Evaluate consistency of input parameters.
     * @throws DENOPTIMException
     */
    
    public void checkParameters() throws DENOPTIMException
    {
    	if (!workDir.equals(System.getProperty("user.dir")))
    	{
    	    ensureFileExists(workDir);
    	}
    	ensureIsPositive("numParallelTasks", numParallelTasks, "PARALLELTASKS");
    	ensureIsPositive("isomorphicSampleSize", isomorphicSampleSize, 
    	        "ISOMORPHICSAMPLESIZE");
    	ensureIsPositive("mwSlotSize", mwSlotSize, "MWSLOTSIZE");
    	ensureFileExistsIfSet(fragmentationTmplFile);
    	ensureFileExistsIfSet(structuresFile);
    	ensureFileExistsIfSet(cutRulesFile);
    	ensureFileExistsIfSet(formulaeFile);
    	ensureFileExistsIfSet(ignorableFragmentsFile);
    	ensureFileExistsIfSet(targetFragmentsFile);
    	
    	checkOtherParameters();
    }

//------------------------------------------------------------------------------

    /**
     * Processes all parameters and initialize related objects.
     * @throws DENOPTIMException
     */

    public void processParameters() throws DENOPTIMException
    {
        if (isMaster)
            createWorkingDirectory();
        
        if (cutRulesFile!=null && !cutRulesFile.isBlank())
        {
            List<CuttingRule> loaded = new ArrayList<CuttingRule>();
            DenoptimIO.readCuttingRules(new File(cutRulesFile), loaded);
            setCuttingRules(loaded);
        }
        if (formulaeFile!=null && !formulaeFile.isBlank())
        {
            formulae = DenoptimIO.readCSDFormulae(new File(formulaeFile));
        }
        processOtherParameters();
        
        if (ignorableFragmentsFile!=null && !ignorableFragmentsFile.isBlank())
        {
            try
            {
                ignorableFragments = DenoptimIO.readVertexes(
                        new File(ignorableFragmentsFile), BBType.UNDEFINED);
            } catch (Throwable e)
            {
                throw new DENOPTIMException("Problems reading file '" 
                        + ignorableFragmentsFile + "'", e);
            }
        }
        
        if (targetFragmentsFile!=null && !targetFragmentsFile.isBlank())
        {
            try
            {
                targetFragments = DenoptimIO.readVertexes(
                        new File(targetFragmentsFile), BBType.UNDEFINED);
            } catch (Throwable e)
            {
                throw new DENOPTIMException("Problems reading file '" 
                        + targetFragmentsFile + "'", e);
            }
        }

        if (fragmentationTmplFile!=null && !fragmentationTmplFile.isBlank())
        {
            try
            {
                fragmentationTmpls = DenoptimIO.readDENOPTIMGraphsFromFile(
                        new File(fragmentationTmplFile));
            } catch (Throwable e)
            {
                throw new DENOPTIMException("Problems reading file '"
                        + fragmentationTmplFile + "'", e);
            }
        }

        if (!doFragmentation && !doFragExtractionFromGraphs && doExtactRepresentativeConformer)
        {
            isStandaloneFragmentClustering = true;
        }

        if (!doCheckFormula && !doPreFilter && !doFragmentation && !doFragExtractionFromGraphs && !doFiltering && !doManageIsomorphicFamilies && !doExtactRepresentativeConformer)
        {
            set(DO_FRAGMENTATION, Boolean.TRUE);
        }
       
		if (isMaster)
		{
            staticLogger.log(Level.INFO, "Program log file: " 
                    + logFile + DENOPTIMConstants.EOL 
                    + "Output files associated with the current run are "
                    + "located in " + workDir);
		}
    }
    
//------------------------------------------------------------------------------
    
    private void createWorkingDirectory()
    {
        String curDir = workDir;
        String fileSep = System.getProperty("file.separator");
        boolean success = false;
        while (!success)
        {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMddkkmmss");
            String str = "FRG" + sdf.format(new Date());
            set(WORK_DIR, curDir + fileSep + str);
            success = FileUtils.createDirectory(workDir);
        }
        FileUtils.addToRecentFiles(workDir, FileFormat.FRG_RUN);
        logFile = workDir + ".log";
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
     * @return the upper limit for an angle before it is treated as "flat"
     * angle, i.e., close enough to 180 DEG.
     */
    public double getLinearAngleLimit()
    {
        return linearAngleLimit;
    }

//------------------------------------------------------------------------------

    /**
     * Sets the upper limit for an angle before it is treated as "flat" 
     * angle, i.e., close enough to 180 DEG.
     * @param linearAngleLimit the new value.
     */
    public void setLinearAngleLimit(double linearAngleLimit)
    {
        this.linearAngleLimit = linearAngleLimit;
    }
    
//------------------------------------------------------------------------------

    /**
     * @return <code>true</code> if we want to extract the most representative 
     * conformer from each isomorphic family.
     */
    public boolean doExtactRepresentativeConformer()
    {
        return doExtactRepresentativeConformer;
    }

//------------------------------------------------------------------------------

    /**
     * @return the size of the population of normally distributed noise-distorted
     * population used to define the threshold RMSD of a unimodal distribution
     * of geometric distortions.
     */
    public int getSizeUnimodalPop()
    {
        return sizeUnimodalPop;
    }

//------------------------------------------------------------------------------

    /**
     * Sets the size of the population of normally distributed noise-distorted
     * population used to define the threshold RMSD of a unimodal distribution
     * of geometric distortions.
     */
    public void setSizeUnimodalPop(int sizeUnimodalPop)
    {
        set(SIZE_UNIMODAL_POP, Integer.valueOf(sizeUnimodalPop));
    }

//------------------------------------------------------------------------------

    /**
     * @return the maximum noise of the population of normally distributed 
     * noise-distorted
     * population used to define the threshold RMSD of a unimodal distribution
     * of geometric distortions.
     */
    public double getMaxNoiseUnimodalPop()
    {
        return maxNoiseUnimodalPop;
    }

//------------------------------------------------------------------------------

    /**
     * Sets the maximum noise of the population of normally distributed 
     * noise-distorted
     * population used to define the threshold RMSD of a unimodal distribution
     * of geometric distortions.
     */
    public void setMaxNoiseUnimodalPop(double maxNoiseUnimodalPop)
    {
        set(MAX_NOISE_UNIMODAL_POP, Double.valueOf(maxNoiseUnimodalPop));
    }

//------------------------------------------------------------------------------

    /**
     * @return the weight of the standard deviation when calculating the 
     * RMSD threshold from the statistics of the RMSD over the population of 
     * normally distributed noise-distorted points with unimodal distribution
     * of geometric distortions.
     */
    public double getFactorForSDOnStatsOfUnimodalPop()
    {
        return factorForSDOnStatsOfUnimodalPop;
    }

    
//------------------------------------------------------------------------------

    /**
     * Sets the weight of the standard deviation when calculating the 
     * RMSD threshold from the statistics of the RMSD over the population of 
     * normally distributed noise-distorted points with unimodal distribution
     * of geometric distortions.
     */
    public void setFactorForSDOnStatsOfUnimodalPop(
            double factorForSDOnStatsOfUnimodalPop)
    {
        set(FACTOR_FOR_SD_UNIMODAL_POP, Double.valueOf(factorForSDOnStatsOfUnimodalPop));
    }

//------------------------------------------------------------------------------

    /**
     * @return <code>true</code> if we are asked to save cluster centroids 
     * rather than the actual fragments that are closest to the centroids
     * upon
     * extraction of the most representative conformers.
     */
    public boolean isUseCentroidsAsRepresentativeConformer()
    {
        return useCentroidsAsRepresentativeConformer;
    }
    
//------------------------------------------------------------------------------

    /**
     * @param useCentroidsAsRepresentativeConformer set to 
     * <code>true</code> to request saving cluster centroids 
     * rather than the actual fragments that are closest to the centroids
     * upon
     * extraction of the most representative conformers.
     */
    public void setUseCentroidsAsRepresentativeConformer(
            boolean useCentroidsAsRepresentativeConformer)
    {
        set(CLUSTERIZE_AND_COLLECT, Boolean.valueOf(
                useCentroidsAsRepresentativeConformer));
    }
    
//------------------------------------------------------------------------------

    /**
     * @return <code>true</code> if we are asked to print clusters of fragments 
     * to file upon
     * extraction of the most representative conformers.
     */
    public boolean isSaveClustersOfConformerToFile()
    {
        return saveClustersOfConformerToFile;
    }

//------------------------------------------------------------------------------

    /**
     * Sets the flag requesting to print clusters of fragments to file upon
     * extraction of the most representative conformers.
     * @param saveClustersOfConformerToFile use <code>true</code> to request
     * printing clusters of fragments to file.
     */
    public void setSaveClustersOfConformerToFile(
            boolean saveClustersOfConformerToFile)
    {
        set(SAVE_CLUSTERS, Boolean.valueOf(saveClustersOfConformerToFile));
    }

//------------------------------------------------------------------------------

    /**
     * @return <code>true</code> if we are asked to run only the clustering of
     * fragments from a given list of fragment.
     */
    public boolean isStandaloneFragmentClustering()
    {
        return isStandaloneFragmentClustering;
    }
    
//------------------------------------------------------------------------------
    
    /**
     *
     * @return <code>true</code> if we are dealing with 3D structures
     */
    public boolean isWorkingIn3D()
    {
        return workingIn3D;
    }
    
//------------------------------------------------------------------------------    

    /**
     * Sets boolean variable workingIn3D
     * @param workingIn3D
     */
    public void setWorkingIn3D(boolean workingIn3D)
    {
        this.workingIn3D = workingIn3D;
    }

//------------------------------------------------------------------------------

    /**
     * Sets the list of graph templates for fragmentation.
     * @param fragmentationTmpls the list of graph templates for fragmentation.
     */
    public void setFragmentationTmpls(List<DGraph> fragmentationTmpls) {
        this.fragmentationTmpls = fragmentationTmpls;
    }

//------------------------------------------------------------------------------

    /**
     * @return the connections chosen for cutting, one list per molecule, or
     * {@code null} when none were set.
     */
    public List<List<List<List<IAtom>>>> getSelectedConnections()
    {
        return atomPairs;
    }

//------------------------------------------------------------------------------

    /**
     * @param atomPairs the connections to cut, one list per molecule.
     */
    public void setSelectedConnections(
            List<List<List<List<IAtom>>>> atomPairs)
    {
        this.atomPairs = atomPairs;
    }

//------------------------------------------------------------------------------

    /**
     * @return the attachment-point classes for {@link #getSelectedConnections()},
     * one list per molecule, or {@code null} when none were set. Each entry
     * holds the class on each atom set of the corresponding bond.
     */
    public List<List<List<APClass>>> getSelectedConnectionsAPClasses()
    {
        return apClasses;
    }

//------------------------------------------------------------------------------

    /**
     * @param apClasses the attachment-point classes for {@link #getAtomPairs()}.
     * Each entry holds the class on each atom set of the corresponding bond.
     * {@code null} clears a previous choice.
     */
    public void setSelectedConnectionsAPClasses(
            List<List<List<APClass>>> apClasses)
    {
        this.apClasses = apClasses;
    }

//------------------------------------------------------------------------------

    /**
     * @return the index of the molecule whose manual cuts are applied.
     */
    public int getSelectedConnectionsMoleculeIndex()
    {
        return selectedConnectionsMoleculeIndex;
    }

//------------------------------------------------------------------------------

    /**
     * Chooses which molecule's manual cuts are applied. The index matches the
     * outer lists returned by {@link #getSelectedConnections()}.
     * @param selectedConnectionsMoleculeIndex molecule index, starting at 0.
     */
    public void setSelectedConnectionsMoleculeIndex(
            int selectedConnectionsMoleculeIndex)
    {
        this.selectedConnectionsMoleculeIndex = selectedConnectionsMoleculeIndex;
    }
    
//------------------------------------------------------------------------------    
}
