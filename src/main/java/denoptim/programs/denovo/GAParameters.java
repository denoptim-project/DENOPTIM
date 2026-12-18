/*
 *   DENOPTIM
 *   Copyright (C) 2019 Vishwesh Venkatraman <vishwesh.venkatraman@ntnu.no> and
 *   Marco Foscato <marco.foscato@uib.no>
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

package denoptim.programs.denovo;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import denoptim.constants.DENOPTIMConstants;
import denoptim.exception.DENOPTIMException;
import denoptim.files.FileFormat;
import denoptim.graph.rings.RingClosureParameters;
import denoptim.molecularmodeling.SmilesTo3DConverter;
import denoptim.programs.ParameterKey;
import denoptim.programs.RunTimeParameters;
import denoptim.programs.genetweeker.GeneOpsRunnerParameters;
import denoptim.utils.MutationType;


/**
 * Parameters for genetic algorithm.
 * @author Vishwesh Venkatraman
 * @author Marco Foscato
 */
public class GAParameters extends RunTimeParameters
{
    /**
     * Logger mant to escape configured logging.
     */
    public static final Logger staticLogger = Logger.getLogger(
            GAParameters.class.getName());

    private static void writeField(RunTimeParameters owner, String field,
            Object value)
    {
        try
        {
            java.lang.reflect.Field f = GAParameters.class.getDeclaredField(field);
            f.setAccessible(true);
            f.set(owner, value);
        }
        catch (ReflectiveOperationException e)
        {
            throw new IllegalStateException("Cannot store " + field, e);
        }
    }

    private static <T> ParameterKey<T> keyed(String field, String keyword,
            T defaultValue, ParameterKey.Parser<T> parser)
    {
        return ParameterKey.replace(ParametersType.GA_PARAMS, keyword,
                defaultValue, parser).mirroredBy(
                        (owner, value) -> writeField(owner, field, value));
    }

    private static ParameterKey<Integer> gaInt(String field, String keyword,
            int defaultValue)
    {
        return keyed(field, keyword, Integer.valueOf(defaultValue),
                ParameterKey.integerOrKeep());
    }

    private static ParameterKey<Double> gaDouble(String field, String keyword,
            double defaultValue)
    {
        return keyed(field, keyword, Double.valueOf(defaultValue),
                ParameterKey.doubleOrKeep());
    }

    private static ParameterKey<String> gaString(String field, String keyword,
            String defaultValue)
    {
        return keyed(field, keyword, defaultValue, ParameterKey.stringOrKeep());
    }

    private static ParameterKey<Boolean> gaYesNo(String field, String keyword,
            boolean defaultValue, boolean keepOnEmpty)
    {
        ParameterKey.Parser<Boolean> parser = keepOnEmpty
                ? ParameterKey.yesNoOrKeep()
                : (owner, current, value) -> Boolean.valueOf(
                        readYesNoTrueFalse(value == null ? "" : value));
        return keyed(field, keyword, Boolean.valueOf(defaultValue), parser);
    }

    private static ParameterKey<Boolean> gaFlag(String field, String keyword)
    {
        return ParameterKey.flag(ParametersType.GA_PARAMS, keyword).mirroredBy(
                (owner, value) -> writeField(owner, field, value));
    }

    public static final ParameterKey<Integer> VERBOSITY =
            ParameterKey.verbosity(ParametersType.GA_PARAMS);

    /**
     * Maximum number of parallel tasks
     */
    protected int numParallelTasks = 0;

    /**
     * Parameter key for the maximum number of parallel tasks.
     */
    public static final ParameterKey<Integer> NUM_PARALLEL_TASKS =
            gaInt("numParallelTasks", "NUMPARALLELTASKS=", 0);

    /**
     * Parallelization scheme: synchronous or asynchronous 
     */
    protected int parallelizationScheme = 1;

    /**
     * Parameter key for the parallelization scheme: synchronous or
     * asynchronous.
     */
    public static final ParameterKey<Integer> PARALLELIZATION_SCHEME =
            keyed("parallelizationScheme", "PARALLELIZATION=", Integer.valueOf(1),
                    GAParameters::parseParallelization);

    /**
     * Parser for the parallelization scheme: synchronous or asynchronous.
     */
    private static Integer parseParallelization(RunTimeParameters owner,
            Integer current, String value) throws DENOPTIMException
    {
        if (value == null || value.trim().isEmpty())
        {
            return current;
        }
        switch (value.toUpperCase())
        {
            case "SYNCHRONOUS":
                return Integer.valueOf(1);
            case "ASYNCHRONOUS":
                return Integer.valueOf(2);
            default:
                throw new DENOPTIMException("Unknown parallelization scheme.");
        }
    }

    /**
     * Precision for reporting the value of the fitness
     */
    protected int precisionLevel = 3;

    /**
     * Parameter key for the precision for reporting the value of the
     * fitness.
     */
    public static final ParameterKey<Integer> PRECISION_LEVEL =
            gaInt("precisionLevel", "PRECISIONLEVEL=", 3);

    /**
     * Pathname of the file with the list of individuals unique identifiers that
     * are initially known.
     */
    protected String uidFileIn = "";

    /**
     * Parameter key for the pathname of the file with the list of
     * individuals unique identifiers that are initially known.
     */
    public static final ParameterKey<String> UID_FILE_IN =
            gaString("uidFileIn", "UIDFILEIN=", "");

    /**
     * Pathname of the file where the individuals unique identifiers will be 
     * recorded.
     */
    protected String uidFileOut = "";

    /**
     * Parameter key for the pathname of the file where the individuals
     * unique identifiers will be recorded.
     */
    public static final ParameterKey<String> UID_FILE_OUT =
            gaString("uidFileOut", "UIDFILEOUT=", "");

    /**
     * Pathname of file where EA monitors dumps are printed
     */
    private String monitorFile = "";

    /**
     * Parameter key for the pathname of file where EA monitors dumps are
     * printed.
     */
    public static final ParameterKey<String> MONITOR_FILE =
            gaString("monitorFile", "MONITORFILE=", "");

    /**
     * Flag defining whether we record which mates are selected or not
     */
    private boolean recordMateSelection = false;

    /**
     * Parameter key for the flag defining whether we record which mates
     * are selected or not.
     */
    public static final ParameterKey<Boolean> RECORD_MATE_SELECTION =
            gaYesNo("recordMateSelection", "RECORDMATESELECTION=", false, true);

    /**
     * Flag controlling if we dump monitored data or not
     */
    protected boolean dumpMonitor = false;

    /**
     * Parameter key for the flag controlling if we dump monitored data or
     * not.
     */
    public static final ParameterKey<Boolean> DUMP_MONITOR =
            gaFlag("dumpMonitor", "INTERNAL_DUMP_MONITOR");

    /**
     * Monitor dumps step. The EA {@link Monitor} will dump data to file every 
     * this number of new attempts to generate candidate. 
     */
    protected int monitorDumpStep = 50;

    /**
     * Parameter key for the monitor dumps step.
     */
    public static final ParameterKey<Integer> MONITOR_DUMP_STEP =
            keyed("monitorDumpStep", "MONITORDUMPSTEP=", Integer.valueOf(50),
                    GAParameters::parseMonitorDumpStep);

    /**
     * Parser for the monitor dumps step.
     */
    private static Integer parseMonitorDumpStep(RunTimeParameters owner,
            Integer current, String value) throws DENOPTIMException
    {
        if (value == null || value.trim().isEmpty())
        {
            return current;
        }
        owner.set(DUMP_MONITOR, Boolean.TRUE);
        return Integer.valueOf(value.trim());
    }

    /**
     * The seed value for random number generation
     */
    protected long seed = 0L;

    /**
     * Parameter key for the seed value for random number generation.
     */
    public static final ParameterKey<Long> SEED =
            keyed("seed", "RANDOMSEED=", Long.valueOf(0L),
                    ParameterKey.longOrKeep());

    /**
     * Factor controlling the maximum number of attempts to build a graph
     * so that the maximum number of attempts = factor * population size
     */
    protected int maxTriesPerPop = 25;

    /**
     * Parameter key for the factor controlling the maximum number of
     * attempts to build a graph so that the maximum number of attempts =
     * factor * population size.
     */
    public static final ParameterKey<Integer> MAX_TRIES_PER_POP =
            gaInt("maxTriesPerPop", "MAXTRIESPERPOPULATION=", 25);

    /**
     * Maximum number of attempts to perform any genetic operation (i.e., either
     * crossover or mutation) on any parents before giving up.
     */
    protected int maxGeneticOpAttempts = 100;

    /**
     * Parameter key for the maximum number of attempts to perform any
     * genetic operation (i.e., either crossover or mutation) on any
     * parents before giving up.
     */
    public static final ParameterKey<Integer> MAX_GENETIC_OP_ATTEMPTS =
            gaInt("maxGeneticOpAttempts", "MAXGENETICOPSATTEMPTS=", 100);

    /** 
     * Pathname of the initial population file. The file itself can be an SDF or
     * a list of pathnames
     */
    protected String initPoplnFile = "";

    /**
     * Parameter key for the pathname of the initial population file.
     */
    public static final ParameterKey<String> INIT_POPLN_FILE =
            gaString("initPoplnFile", "INITPOPLNFILE=", "");

    /**
     * Pathname to the file collecting molecules to fragment to generate initial
     * population.
     */
    protected String initMolsToFragmentFile = null;

    /**
     * Parameter key for the pathname to the file collecting molecules to
     * fragment to generate initial population.
     */
    public static final ParameterKey<String> INIT_MOLS_TO_FRAGMENT_FILE =
            gaString("initMolsToFragmentFile", "INITMOLSTOFRAGMENTFILE=", null);

    /**
     * Flag controlling how to sort the population based on the fitness
     */
    protected boolean sortOrderDecreasing = true;

    /**
     * Parameter key for the flag controlling how to sort the population
     * based on the fitness.
     */
    public static final ParameterKey<Boolean> SORT_ORDER_DECREASING =
            keyed("sortOrderDecreasing", "SORTBYINCREASINGFITNESS",
                    Boolean.TRUE,
                    (owner, current, value) -> Boolean.FALSE);

    /**
     * Flag controlling whether we allow NaN fitness to kill design experiments.
     */
    protected boolean nanFitnessKillsExperiment = false;

    /**
     * Parameter key for the flag controlling whether we allow NaN fitness
     * to kill design experiments.
     */
    public static final ParameterKey<Boolean> NAN_FITNESS_KILLS_EXPERIMENT =
            gaFlag("nanFitnessKillsExperiment", "NANFITNESSKILLSEXPERIMENT");

    /**
     * Flag recording the intention to use level-controlled graph extension 
     * probability.
     */
    protected boolean useLevelBasedProb = false;

    /**
     * Parameter key for the flag recording the intention to use
     * level-controlled graph extension probability.
     */
    public static final ParameterKey<Boolean> USE_LEVEL_BASED_PROB =
            gaFlag("useLevelBasedProb", "INTERNAL_USE_LEVEL_BASED_PROB");

    /**
     * Parameter controlling the growth probability function of types
     * 'EXP_DIFF' and 'TANH'
     */
    protected double lvlGrowthMultiplier = 0.5;

    /**
     * Parameter key for the parameter controlling the growth probability
     * function of types 'EXP_DIFF' and 'TANH'.
     */
    public static final ParameterKey<Double> LVL_GROWTH_MULTIPLIER =
            keyed("lvlGrowthMultiplier", "LEVELGROWTHMULTIPLIER=",
                    Double.valueOf(0.5), GAParameters::parseLevelGrowthDouble);

    /**
     * Parser for {@link #LVL_GROWTH_MULTIPLIER}, {@link
     * #LVL_GROWTH_SIGMA_STEEPNESS}, and {@link #LVL_GROWTH_SIGMA_MIDDLE}.
     */
    private static Double parseLevelGrowthDouble(RunTimeParameters owner,
            Double current, String value) throws DENOPTIMException
    {
        if (value == null || value.trim().isEmpty())
        {
            return current;
        }
        owner.set(USE_LEVEL_BASED_PROB, Boolean.TRUE);
        return Double.valueOf(value.trim());
    }

    /** 
     * Parameters controlling the growth probability function
     * of type 'SIGMA': steepness of the function where p=50%
     */
    protected double lvlGrowthSigmaSteepness = 1.0;

    /**
     * Parameter key for the parameters controlling the growth probability
     * function of type 'SIGMA': steepness of the function where p=50%.
     */
    public static final ParameterKey<Double> LVL_GROWTH_SIGMA_STEEPNESS =
            keyed("lvlGrowthSigmaSteepness", "LEVELGROWTHSIGMASTEEPNESS=",
                    Double.valueOf(1.0), GAParameters::parseLevelGrowthDouble);

    /** 
     * Parameters controlling the growth probability function
     * of type 'SIGMA': level at which p=50% (can be  a float)
     */
    protected double lvlGrowthSigmaMiddle = 2.5;

    /**
     * Parameter key for the parameters controlling the growth probability
     * function of type 'SIGMA': level at which p=50% (can be a float).
     */
    public static final ParameterKey<Double> LVL_GROWTH_SIGMA_MIDDLE =
            keyed("lvlGrowthSigmaMiddle", "LEVELGROWTHSIGMAMIDDLE=",
                    Double.valueOf(2.5), GAParameters::parseLevelGrowthDouble);

    /**
     * Definition of the growth probability function:
     */
    protected int lvlGrowthProbabilityScheme = 0;

    /**
     * Parameter key for the definition of the growth probability function.
     */
    public static final ParameterKey<Integer> LVL_GROWTH_PROBABILITY_SCHEME =
            keyed("lvlGrowthProbabilityScheme", "LEVELGROWTHPROBSCHEME=",
                    Integer.valueOf(0), GAParameters::parseLevelGrowthScheme);

    /**
     * Parser for the definition of the growth probability function.
     */
    private static Integer parseLevelGrowthScheme(RunTimeParameters owner,
            Integer current, String value) throws DENOPTIMException
    {
        owner.set(USE_LEVEL_BASED_PROB, Boolean.TRUE);
        return Integer.valueOf(convertProbabilityScheme(value));
    }

    /**
     * Flag recording the intention to use molecular size-controlled graph
     * extension probability.
     */
    protected boolean useMolSizeBasedProb = false;

    /**
     * Parameter key for the flag recording the intention to use molecular
     * size-controlled graph extension probability.
     */
    public static final ParameterKey<Boolean> USE_MOL_SIZE_BASED_PROB =
            gaFlag("useMolSizeBasedProb", "INTERNAL_USE_MOL_SIZE_BASED_PROB");

    /**
     * Parameter controlling the molGrowth probability function of types
     * 'EXP_DIFF' and 'TANH'
     */
    protected double molGrowthMultiplier = 0.5;

    /**
     * Parameter key for the parameter controlling the molGrowth
     * probability function of types 'EXP_DIFF' and 'TANH'.
     */
    public static final ParameterKey<Double> MOL_GROWTH_MULTIPLIER =
            keyed("molGrowthMultiplier", "MOLGROWTHMULTIPLIER=",
                    Double.valueOf(0.5), GAParameters::parseMolGrowthDouble);

    /**
     * Parser for {@link #MOL_GROWTH_MULTIPLIER}, {@link
     * #MOL_GROWTH_SIGMA_STEEPNESS}, and {@link #MOL_GROWTH_SIGMA_MIDDLE}.
     */
    private static Double parseMolGrowthDouble(RunTimeParameters owner,
            Double current, String value) throws DENOPTIMException
    {
        if (value == null || value.trim().isEmpty())
        {
            return current;
        }
        owner.set(USE_MOL_SIZE_BASED_PROB, Boolean.TRUE);
        return Double.valueOf(value.trim());
    }

    /**
     * Parameters controlling the molGrowth probability function
     * of type 'SIGMA': steepness of the function where p=50%
     */
    protected double molGrowthSigmaSteepness = 0.2;

    /**
     * Parameter key for the parameters controlling the molGrowth
     * probability function of type 'SIGMA': steepness of the function
     * where p=50%.
     */
    public static final ParameterKey<Double> MOL_GROWTH_SIGMA_STEEPNESS =
            keyed("molGrowthSigmaSteepness", "MOLGROWTHSIGMASTEEPNESS=",
                    Double.valueOf(0.2), GAParameters::parseMolGrowthDouble);

    /**
     * Parameters controlling the molGrowth probability function
     * of type 'SIGMA': level at which p=50% (can be  a float)
     */
    protected double molGrowthSigmaMiddle = 25;

    /**
     * Parameter key for the parameters controlling the molGrowth
     * probability function of type 'SIGMA': level at which p=50% (can be a
     * float).
     */
    public static final ParameterKey<Double> MOL_GROWTH_SIGMA_MIDDLE =
            keyed("molGrowthSigmaMiddle", "MOLGROWTHSIGMAMIDDLE=",
                    Double.valueOf(25), GAParameters::parseMolGrowthDouble);

    /**
     * Definition of the molGrowth probability function:
     */
    protected int molGrowthProbabilityScheme = 2;

    /**
     * Parameter key for the definition of the molGrowth probability
     * function.
     */
    public static final ParameterKey<Integer> MOL_GROWTH_PROBABILITY_SCHEME =
            keyed("molGrowthProbabilityScheme", "MOLGROWTHPROBSCHEME=",
                    Integer.valueOf(2), GAParameters::parseMolGrowthScheme);

    /**
     * Parser for the definition of the molGrowth probability function.
     */
    private static Integer parseMolGrowthScheme(RunTimeParameters owner,
            Integer current, String value) throws DENOPTIMException
    {
        owner.set(USE_MOL_SIZE_BASED_PROB, Boolean.TRUE);
        return Integer.valueOf(convertProbabilityScheme(value));
    }

    /**
     * Parameter controlling the crowding probability function of types
     * 'EXP_DIFF' and 'TANH'
     */
    protected double crowdingMultiplier = 0.5;

    /**
     * Parameter key for the parameter controlling the crowding probability
     * function of types 'EXP_DIFF' and 'TANH'.
     */
    public static final ParameterKey<Double> CROWDING_MULTIPLIER =
            gaDouble("crowdingMultiplier", "CROWDMULTIPLIER=", 0.5);

    /** 
     * Parameters controlling the crowding probability function
     * of type 'SIGMA': steepness of the function where p=50%
     */
    protected double crowdingSigmaSteepness = 1.0;

    /**
     * Parameter key for the parameters controlling the crowding
     * probability function of type 'SIGMA': steepness of the function
     * where p=50%.
     */
    public static final ParameterKey<Double> CROWDING_SIGMA_STEEPNESS =
            gaDouble("crowdingSigmaSteepness", "CROWDSIGMASTEEPNESS=", 1.0);

    /** 
     * Parameters controlling the crowding probability function
     * of type 'SIGMA': level at which p=50% (can be  a float)
     */
    protected double crowdingSigmaMiddle = 2.5;

    /**
     * Parameter key for the parameters controlling the crowding
     * probability function of type 'SIGMA': level at which p=50% (can be a
     * float).
     */
    public static final ParameterKey<Double> CROWDING_SIGMA_MIDDLE =
            gaDouble("crowdingSigmaMiddle", "CROWDSIGMAMIDDLE=", 2.5);

    /**
     * The probability at which symmetric substitution occurs
     */
    protected double symmetricSubProbability = 0.8;

    /**
     * Parameter key for the probability at which symmetric substitution
     * occurs.
     */
    public static final ParameterKey<Double> SYMMETRIC_SUB_PROBABILITY =
            gaDouble("symmetricSubProbability", "SYMMETRYPROBABILITY=", 0.8);

    /**
     * Definition of the crowding probability function. By default, the 
     * probability of using an AP that is hosted on an atom that already has an 
     * used AP is 100%.
     */
    protected int crowdingProbabilityScheme = 3;

    /**
     * Parameter key for the definition of the crowding probability
     * function.
     */
    public static final ParameterKey<Integer> CROWDING_PROBABILITY_SCHEME =
            keyed("crowdingProbabilityScheme", "CROWDPROBSCHEME=",
                    Integer.valueOf(3), GAParameters::parseScheme);

    /**
     * Parser for the definition of the crowding probability function.
     */
    private static Integer parseScheme(RunTimeParameters owner, Integer current,
            String value) throws DENOPTIMException
    {
        return Integer.valueOf(convertProbabilityScheme(value));
    }

    /**
     * Maximum number of generations to run for
     */
    protected int numGenerations = 100;

    /**
     * Parameter key for the maximum number of generations to run for.
     */
    public static final ParameterKey<Integer> NUM_GENERATIONS =
            gaInt("numGenerations", "NUMGENERATIONS=", 100);

    /**
     * Number of children (i.e., new offspring) to be produced in each 
     * generation
     */
    protected int numOfChildren = 5;

    /**
     * Parameter key for the number of children (i.e., new offspring) to be
     * produced in each generation.
     */
    public static final ParameterKey<Integer> NUM_OF_CHILDREN =
            gaInt("numOfChildren", "NUMCHILDREN=", 5);

    /**
     * The relative weight at which crossover is performed
     */
    protected double crossoverWeight = 1.0;

    /**
     * Parameter key for the relative weight at which crossover is
     * performed.
     */
    public static final ParameterKey<Double> CROSSOVER_WEIGHT =
            gaDouble("crossoverWeight", "CROSSOVERWEIGHT=", 1.0);

    /**
     * The relative weight at which mutation is performed
     */
    protected double mutationWeight = 1.0;

    /**
     * Parameter key for the relative weight at which mutation is
     * performed.
     */
    public static final ParameterKey<Double> MUTATION_WEIGHT =
            gaDouble("mutationWeight", "MUTATIONWEIGHT=", 1.0);

    /**
     * Flag defining if we want mutation to occur on offspring that
     * result from crossover (i.e., mutation and crossover are coupled), 
     * otherwise we want to mutate population members irrespectively on 
     * crossover.
     */
    protected boolean coupleMutationAndCrossover = false;

    /**
     * Parameter key for the flag defining if we want mutation to occur on
     * offspring that result from crossover (i.e., mutation and crossover
     * are coupled), otherwise we want to mutate population members
     * irrespectively on crossover.
     */
    public static final ParameterKey<Boolean> COUPLE_MUTATION_AND_CROSSOVER =
            gaYesNo("coupleMutationAndCrossover", "COUPLEMUTATIONTOCROSSOVER=",
                    false, true);

    /**
     * Flag defining if population members can survive multiple generations 
     * (when this variable is <code>true</code>) or
     * the population is refreshed at every generation (when this variable is
     * <code>false</code>). 
     */
    protected boolean parentsSurvive = true;

    /**
     * Parameter key for the flag defining if population members can
     * survive multiple generations (when this variable is
     * <code>true</code>) or the population is refreshed at every
     * generation (when this variable is <code>false</code>).
     */
    public static final ParameterKey<Boolean> PARENTS_SURVIVE =
            gaYesNo("parentsSurvive", "PARENTSSURVIVE=", true, true);

    /**
     * Mutation types that are excluded everywhere.
     */
    List<MutationType> excludedMutationTypes = new ArrayList<MutationType>();

    /**
     * Parameter key for the mutation types that are excluded everywhere.
     */
    public static final ParameterKey<List<MutationType>> EXCLUDED_MUTATION_TYPES =
            ParameterKey.accumulate(ParametersType.GA_PARAMS, "EXCLUDEMUTATIONTYPE=",
                    java.util.Collections.<MutationType>emptyList(),
                    GAParameters::parseExcludedMutation).mirroredBy(
                            (owner, value) -> writeField(owner,
                                    "excludedMutationTypes", value));

    /**
     * Removes one mutation type from {@link #EXCLUDED_MUTATION_TYPES}.
     * Each occurrence names one type to allow again.
     */
    public static final ParameterKey<Boolean> INCLUDE_MUTATION_TYPE =
            ParameterKey.replace(ParametersType.GA_PARAMS, "INCLUDEMUTATIONTYPE=",
                    Boolean.TRUE, GAParameters::parseIncludedMutation);

    /**
     * Parser for the mutation types that are excluded everywhere.
     */
    private static List<MutationType> parseExcludedMutation(
            RunTimeParameters owner, List<MutationType> current, String value)
            throws DENOPTIMException
    {
        if (value == null || value.trim().isEmpty())
        {
            return current;
        }
        List<MutationType> next = new ArrayList<MutationType>(current);
        next.add(mutationType(value));
        return next;
    }

    /**
     * Parser for {@link #INCLUDE_MUTATION_TYPE}. Drops the named type from
     * the excluded-mutation list.
     */
    private static Boolean parseIncludedMutation(RunTimeParameters owner,
            Boolean current, String value) throws DENOPTIMException
    {
        if (value == null || value.trim().isEmpty())
        {
            return Boolean.TRUE;
        }
        GAParameters ga = (GAParameters) owner;
        List<MutationType> next = new ArrayList<MutationType>(
                ga.get(EXCLUDED_MUTATION_TYPES));
        next.remove(mutationType(value));
        ga.set(EXCLUDED_MUTATION_TYPES, next);
        return Boolean.TRUE;
    }

    /**
     * @param value the mutation type name from a parameter line
     * @return the matching type
     * @throws DENOPTIMException when the name is not a mutation type
     */
    private static MutationType mutationType(String value) throws DENOPTIMException
    {
        try
        {
            return MutationType.valueOf(value.trim().toUpperCase());
        }
        catch (IllegalArgumentException e)
        {
            throw new DENOPTIMException("Unknown mutation type '"
                    + value.trim() + "'.");
        }
    }

    /**
     * The relative weight at which construction from scratch is performed
     */
    protected double builtAnewWeight = 1.0;

    /**
     * Parameter key for the relative weight at which construction from
     * scratch is performed.
     */
    public static final ParameterKey<Double> BUILT_ANEW_WEIGHT =
            gaDouble("builtAnewWeight", "CONSTRUCTIONWEIGHT=", 1.0);

    /**
     * Replacement strategy: 1) replace worst individuals with new ones that are
     * better than the worst, 2) no replacement (the population keeps growing).
     * Obviously, with strategy 2 we consume a lot of resources.
     */
    protected int replacementStrategy = 1;

    /**
     * Parameter key for the replacement strategy: 1) replace worst
     * individuals with new ones that are better than the worst, 2) no
     * replacement (the population keeps growing).
     */
    public static final ParameterKey<Integer> REPLACEMENT_STRATEGY =
            keyed("replacementStrategy", "REPLACEMENTSTRATEGY=",
                    Integer.valueOf(1), GAParameters::parseReplacement);

    /**
     * Parser for the replacement strategy: 1) replace worst individuals
     * with new ones that are better than the worst, 2) no replacement (the
     * population keeps growing).
     */
    private static Integer parseReplacement(RunTimeParameters owner,
            Integer current, String value) throws DENOPTIMException
    {
        switch (value.toUpperCase())
        {
            case "NONE":
                return Integer.valueOf(2);
            case "ELITIST":
                return Integer.valueOf(1);
            default:
                throw new DENOPTIMException("Unknown replacement strategy.");
        }
    }

    /**
     * Size of the population 
     */
    protected int populationSize = 50;

    /**
     * Parameter key for the size of the population.
     */
    public static final ParameterKey<Integer> POPULATION_SIZE =
            gaInt("populationSize", "POPULATIONSIZE=", 50);

    /**
     * Number of identical generations before convergence is reached
     */
    protected int numConvGen = 5;

    /**
     * Parameter key for the number of identical generations before
     * convergence is reached.
     */
    public static final ParameterKey<Integer> NUM_CONV_GEN =
            gaInt("numConvGen", "NUMCONVGEN=", 5);

    /**
     * Maximum number of rings added by a single mutation operation
     */
    protected int maxRingsAddedByMutation = 1;

    /**
     * Parameter key for the maximum number of rings added by a single
     * mutation operation.
     */
    public static final ParameterKey<Integer> MAX_RINGS_ADDED_BY_MUTATION =
            gaInt("maxRingsAddedByMutation", "MAXRINGSADDEDBYMUTATION=", 1);

    /**
     * Flag controlling the possibility of collecting cyclic graph systems that 
     * do NOT include a scaffold and save them as new template non-scaffold
     * building blocks.
     */
    protected boolean saveRingSystemsAsTemplatesNonScaff = false;

    /**
     * Parameter key for the flag controlling the possibility of collecting
     * cyclic graph systems that do NOT include a scaffold and save them as
     * new template non-scaffold building blocks.
     */
    public static final ParameterKey<Boolean> SAVE_RING_SYSTEMS_AS_TEMPLATES_NON_SCAFF =
            gaFlag("saveRingSystemsAsTemplatesNonScaff", "KEEPNEWRINGSYSTEMVERTEXES");

    /**
     * Flag controlling the possibility of collecting cyclic graph systems that 
     * include a scaffold and save them as new template scaffolds.
     */
    protected boolean saveRingSystemsAsTemplatesScaffolds = false;

    /**
     * Parameter key for the flag controlling the possibility of collecting
     * cyclic graph systems that include a scaffold and save them as new
     * template scaffolds.
     */
    public static final ParameterKey<Boolean> SAVE_RING_SYSTEMS_AS_TEMPLATES_SCAFFOLDS =
            gaFlag("saveRingSystemsAsTemplatesScaffolds", "KEEPNEWRINGSYSTEMSCAFFOLDS");

    /**
     * Fitness threshold for adding template to building block libraries. 
     * This is expressed as percentage, i.e., if the fitness is in the best X%
     * of the population, then the template is added to the scaffold/vertex
     * library.
     */
    protected double saveRingSystemsFitnessThreshold = 0.10;

    /**
     * Parameter key for the fitness threshold for adding template to
     * building block libraries.
     */
    public static final ParameterKey<Double> SAVE_RING_SYSTEMS_FITNESS_THRESHOLD =
            gaDouble("saveRingSystemsFitnessThreshold",
                    "KEEPNEWRINGSYSTEMFITNESSTRSH=", 0.10);

    /**
     * The weights of multi-site mutations
     */
    private double[] mutliSiteMutationWeights = new double[]{0,10,1};

    /**
     * Parameter key for the weights of multi-site mutations.
     */
    public static final ParameterKey<double[]> MULTI_SITE_MUTATION_WEIGHTS =
            keyed("mutliSiteMutationWeights", "MULTISITEMUTATIONWEIGHTS=",
                    new double[]{0, 10, 1}, GAParameters::parseMultiSiteWeights);

    /**
     * Parser for the weights of multi-site mutations.
     */
    private static double[] parseMultiSiteWeights(RunTimeParameters owner,
            double[] current, String value) throws DENOPTIMException
    {
        String[] ws = value.split(",|\\s+");
        List<Double> lst = new ArrayList<Double>();
        for (String w : ws)
        {
            if (!w.trim().equals(""))
            {
                lst.add(Double.valueOf(w));
            }
        }
        double[] weights = new double[lst.size()];
        for (int i = 0; i < lst.size(); i++)
        {
            weights[i] = lst.get(i).doubleValue();
        }
        return weights;
    }

    /**
     * Crossover parents selection strategy: integer code
     */
    protected int xoverSelectionMode = 3;

    /**
     * Parameter key for the crossover parents selection strategy: integer
     * code.
     */
    public static final ParameterKey<Integer> XOVER_SELECTION_MODE =
            keyed("xoverSelectionMode", "XOVERSELECTIONMODE=", Integer.valueOf(3),
                    GAParameters::parseXoverSelection);

    /**
     * Parser for the crossover parents selection strategy: integer code.
     */
    private static Integer parseXoverSelection(RunTimeParameters owner,
            Integer current, String value) throws DENOPTIMException
    {
        if (value == null || value.length() == 0)
        {
            return current;
        }
        int mode;
        String label;
        if (value.compareToIgnoreCase("TS") == 0)
        {
            mode = 1;
            label = "TOURNAMENT";
        }
        else if (value.compareToIgnoreCase("RW") == 0)
        {
            mode = 2;
            label = "ROULETTE WHEEL";
        }
        else if (value.compareToIgnoreCase("SUS") == 0)
        {
            mode = 3;
            label = "STOCHASTIC UNIVERSAL SAMPLING";
        }
        else if (value.compareToIgnoreCase("RANDOM") == 0)
        {
            mode = 4;
            label = "RANDOM";
        }
        else
        {
            throw new DENOPTIMException("ERROR! String '" + value
                    + "' cannot be interpreted as a parent selection strategy.");
        }
        owner.set(STR_XOVER_SELECTION_MODE, label);
        return Integer.valueOf(mode);
    }

    /**
     * Crossover parents selection strategy: string
     */
    protected String strXoverSelectionMode = xoverSelectionMode+"";

    /**
     * Parameter key for the crossover parents selection strategy: string.
     */
    public static final ParameterKey<String> STR_XOVER_SELECTION_MODE =
            keyed("strXoverSelectionMode", "INTERNAL_XOVER_SELECTION_MODE",
                    "3", ParameterKey.stringAlways());

    /**
     * Intensity for selecting high fitness parents. For tournament selection
     * acts as the size of the tournament pool. Default value is calculated 
     * from population size.
     */
    protected int selectivePressure = -1;

    /**
     * Parameter key for the intensity for selecting high fitness parents.
     */
    public static final ParameterKey<Integer> SELECTIVE_PRESSURE =
            gaInt("selectivePressure", "SELECTIVEPRESSURE=", -1);

    /**
     * Number of offspring that a single crossover operation can produce.
     */
    protected int maxOffsprintFromXover = 1;

    /**
     * Parameter key for the number of offspring that a single crossover
     * operation can produce.
     */
    public static final ParameterKey<Integer> MAX_OFFSPRINT_FROM_XOVER =
            keyed("maxOffsprintFromXover", "NUMOFFSPRINGFROMXOVER=",
                    Integer.valueOf(1), GAParameters::parseNumOffspring);

    /**
     * Parser for the number of offspring that a single crossover operation
     * can produce.
     */
    private static Integer parseNumOffspring(RunTimeParameters owner,
            Integer current, String value) throws DENOPTIMException
    {
        if (value == null || value.length() == 0)
        {
            return current;
        }
        int parsed = Integer.parseInt(value);
        if (parsed > 2)
        {
            throw new DENOPTIMException("ERROR! Can only generate "
                    + "up to 2 offspring from crossover, but you required "
                    + parsed);
        }
        return Integer.valueOf(parsed);
    }

    /**
     * Flag controlling if we choose the best sibling out of crossover.
     */
    protected boolean keepBestSibling = false;

    /**
     * Parameter key for the flag controlling if we choose the best sibling
     * out of crossover.
     */
    public static final ParameterKey<Boolean> KEEP_BEST_SIBLING =
            gaYesNo("keepBestSibling", "KEEPBESTSIBLING=", false, false);

    /**
     * Flag that enables the ignoring of mutated graphs that lead to a failure 
     * in the evaluation of graphs that generates SMILES, InChI and molecular
     * representation.
     */
    public boolean mutatedGraphFailedEvalTolerant = true;

    /**
     * Parameter key for the flag that enables the ignoring of mutated
     * graphs that lead to a failure in the evaluation of graphs that
     * generates SMILES, InChI and molecular representation.
     */
    public static final ParameterKey<Boolean> MUTATED_GRAPH_FAILED_EVAL_TOLERANT =
            gaYesNo("mutatedGraphFailedEvalTolerant",
                    "MUTATEDGRAPHCHECKFAILTOLERANT=", true, false);

    /**
     * Flag that enables the ignoring of crossover-ed graphs that lead to a
     * failure in the evaluation of graphs that generates SMILES, InChI and
     * molecular representation.
     */
    public boolean xoverGraphFailedEvalTolerant = true;

    /**
     * Parameter key for the flag that enables the ignoring of crossover-ed
     * graphs that lead to a failure in the evaluation of graphs that
     * generates SMILES, InChI and molecular representation.
     */
    public static final ParameterKey<Boolean> XOVER_GRAPH_FAILED_EVAL_TOLERANT =
            gaYesNo("xoverGraphFailedEvalTolerant",
                    "XOVERGRAPHCHECKFAILTOLERANT=", true, false);

    /**
     * Flag that enables the ignoring of mutation events triggering exceptions.
     * Such events will still be recorded in the GA run {@link Monitor}.
     */
    public boolean mutationFailureTolerant = true;

    /**
     * Parameter key for the flag that enables the ignoring of mutation
     * events triggering exceptions.
     */
    public static final ParameterKey<Boolean> MUTATION_FAILURE_TOLERANT =
            gaYesNo("mutationFailureTolerant", "MUTATIONFAILURETOLERANT=",
                    true, false);

    /**
     * Flag that enables the ignoring of crossover events triggering exceptions.
     * Such events will still be recorded in the GA run {@link Monitor}.
     */
    public boolean xoverFailureTolerant = true;

    /**
     * Parameter key for the flag that enables the ignoring of crossover
     * events triggering exceptions.
     */
    public static final ParameterKey<Boolean> XOVER_FAILURE_TOLERANT =
            gaYesNo("xoverFailureTolerant", "XOVERFAILURETOLERANT=", true, false);

    /**
     * Flag that enables the ignoring of construction from scratch events 
     * triggering exceptions.
     * Such events will still be recorded in the GA run {@link Monitor}.
     */
    public boolean buildAnewFailureTolerant = true;

    /**
     * Parameter key for the flag that enables the ignoring of construction
     * from scratch events triggering exceptions.
     */
    public static final ParameterKey<Boolean> BUILD_ANEW_FAILURE_TOLERANT =
            gaYesNo("buildAnewFailureTolerant", "BUILDFAILURETOLERANT=",
                    true, false);

    /**
     * Limit to the size of subgraphs that are exchanged during crossover.
     */
    public int maxXOverableSubGraphSize = 20;

    /**
     * Parameter key for the limit to the size of subgraphs that are
     * exchanged during crossover.
     */
    public static final ParameterKey<Integer> MAX_XOVERABLE_SUBGRAPH_SIZE =
            gaInt("maxXOverableSubGraphSize", "MAXXOVERSUBGRAPHSIZE=", 20);

    /**
     * Limit to the number of compatible vertex pairs to consider for crossover.
     * When more pairs are found, a random subset of this size is retained.
     */
    public int maxCompatibleVrtxPairs = 20;

    /**
     * Parameter key for the limit to the number of compatible vertex pairs
     * to consider for crossover.
     */
    public static final ParameterKey<Integer> MAX_COMPATIBLE_VRTX_PAIRS =
            gaInt("maxCompatibleVrtxPairs", "MAXXOVERCOMPATVRTXPAIRS=", 20);

    /**
     * Limit to the number of combinations of subgraph end points considered
     * when locating crossover sites.
     */
    public int maxXoverEndPointsCombinations = 50;

    /**
     * Parameter key for the limit to the number of combinations of
     * subgraph end points considered when locating crossover sites.
     */
    public static final ParameterKey<Integer> MAX_XOVER_END_POINTS_COMBINATIONS =
            gaInt("maxXoverEndPointsCombinations",
                    "MAXXOVERENDPOINTSCOMBINATIONS=", 50);

    /**
     * Limit to the number of permutations of subgraph end points considered
     * for each combination when locating crossover sites.
     */
    public int maxXoverEndPointsPermutations = 10;

    /**
     * Parameter key for the limit to the number of permutations of
     * subgraph end points considered for each combination when locating
     * crossover sites.
     */
    public static final ParameterKey<Integer> MAX_XOVER_END_POINTS_PERMUTATIONS =
            gaInt("maxXoverEndPointsPermutations",
                    "MAXXOVERENDPOINTSPERMUTATIONS=", 10);

    /**
     * Limit to the number of AP-AP mapping combinations considered by
     * {@link denoptim.fragspace.APMapFinder} (e.g., during crossover).
     */
    public int maxAPMappingCombinations = 250;

    /**
     * Parameter key for the limit to the number of AP-AP mapping
     * combinations considered by {@link denoptim.fragspace.APMapFinder}
     * (e.g., during crossover).
     */
    public static final ParameterKey<Integer> MAX_AP_MAPPING_COMBINATIONS =
            gaInt("maxAPMappingCombinations", "MAXAPMAPPINGCOMBINATIONS=", 250);

    /**
     * Limit to the number of distinct bridge candidates considered in a single
     * {@link denoptim.utils.MutationType#ADDFUSEDRING} mutation. When more
     * bridges are found, a random subset of this size is retained before
     * ring-size biasing. Default is no practical limit
     * ({@link Integer#MAX_VALUE}).
     */
    public int maxAddFusedRingBridges = Integer.MAX_VALUE;

    /**
     * Parameter key for the limit to the number of distinct bridge
     * candidates considered in a single {@link
     * denoptim.utils.MutationType#ADDFUSEDRING} mutation.
     */
    public static final ParameterKey<Integer> MAX_ADD_FUSED_RING_BRIDGES =
            gaInt("maxAddFusedRingBridges", "MAXADDFUSEDRINGBRIDGES=",
                    Integer.MAX_VALUE);

    /**
     * Limit to the number of ring-fusion site combinations considered in a
     * single {@link denoptim.utils.MutationType#ADDFUSEDRING} mutation (and
     * when scanning mutable sites that may host that mutation). When more
     * sites are found, a random subset of this size is retained before
     * ring-size biasing. Default is no practical limit
     * ({@link Integer#MAX_VALUE}).
     */
    public int maxAddFusedRingSites = Integer.MAX_VALUE;

    /**
     * Parameter key for the limit to the number of ring-fusion site
     * combinations considered in a single {@link
     * denoptim.utils.MutationType#ADDFUSEDRING} mutation (and when
     * scanning mutable sites that may host that mutation).
     */
    public static final ParameterKey<Integer> MAX_ADD_FUSED_RING_SITES =
            gaInt("maxAddFusedRingSites", "MAXADDFUSEDRINGSITES=",
                    Integer.MAX_VALUE);

    /**
     * Pathname to file where to record requests sent to the SMILES generator Server.
     * If <code>null</code>, no file is written.
     */
    protected String smiGeneratorServerRequestsPathname = null;

    /**
     * Parameter key for the pathname to file where to record requests sent
     * to the SMILES generator Server.
     */
    public static final ParameterKey<String> SMIGENERATOR_SERVER_REQUESTS_PATHNAME =
            gaString("smiGeneratorServerRequestsPathname",
                    "RECORDSMIGENERATORREQUESTSTOFILE=", null);

    /**
     * Flag requesting to use the SMILES generator engine for generating the initial population.
     */
    protected boolean useSMIGeneratorForConstruction = false;

    /**
     * Parameter key for the flag requesting to use the SMILES generator engine for
     * generating the initial population.
     */
    public static final ParameterKey<Boolean> USE_SMIGENERATOR_FOR_CONSTRUCTION =
            gaYesNo("useSMIGeneratorForConstruction", "USESMIGENERATORFORCONSTRUCTION=",
                    false, false);

    /**
     * When {@code true}, a missing SMILES generator server is acceptable because
     * answers come from {@code GENOPS-PrecomputedSMIGeneratorAnswerFile}.
     */
    private boolean smiGeneratorServersOptional = false;

    /**
     * SMILES generator de novo server, stored as {@code hostname:port}.
     */
    protected String smiGeneratorDeNovoServer = "127.0.0.1:5973";

    /**
     * Parameter key for the SMILES generator de novo server ({@code hostname:port}).
     */
    public static final ParameterKey<String> SMIGENERATOR_DE_NOVO_SERVER =
            keyed("smiGeneratorDeNovoServer", "SMIGENERATORDENOVOSERVER=",
                    "127.0.0.1:5973", GAParameters::parseSMIGeneratorServer);

    /**
     * Parser for a SMILES generator server given as {@code hostname:port}.
     */
    private static String parseSMIGeneratorServer(RunTimeParameters owner,
            String current, String value) throws DENOPTIMException
    {
        if (value == null || value.trim().isEmpty())
        {
            return current;
        }
        String trimmed = value.trim();
        int colon = trimmed.lastIndexOf(':');
        if (colon <= 0 || colon == trimmed.length() - 1)
        {
            throw new DENOPTIMException("SMILES generator server must be given as "
                    + "hostname:port. Unable to understand value '"
                    + value + "'");
        }
        String host = trimmed.substring(0, colon).trim();
        String portText = trimmed.substring(colon + 1).trim();
        if (host.isEmpty())
        {
            throw new DENOPTIMException("SMILES generator server must be given as "
                    + "hostname:port. Unable to understand value '"
                    + value + "'");
        }
        try
        {
            int port = Integer.parseInt(portText);
            if (port < 1 || port > 65535)
            {
                throw new NumberFormatException("port out of range");
            }
            return host + ":" + port;
        }
        catch (NumberFormatException e)
        {
            throw new DENOPTIMException("SMILES generator server port must be an "
                    + "integer from 1 to 65535. Unable to understand value '"
                    + value + "'");
        }
    }

    /**
     * Optional JSON file for the de novo request. {@code request.template}
     * is copied into each request, {@code request.form} gives the JSON
     * Pointers for {@code rnd_seed}, {@code response_size}, and {@code inputs},
     * {@code request.form} {@code warheads} is the format of one linker input,
     * and {@code response.form} gives the JSON Pointers for {@code scaffold}
     * and {@code warheads} in each returned molecule.
     */
    protected String smiGeneratorDeNovoConfigPathname = null;

    /**
     * Parameter key for the pathname to file where to store the
     * configuration for the SMILES generator de novo engine.
     */
    public static final ParameterKey<String> SMIGENERATOR_DE_NOVO_CONFIG_PATHNAME =
            gaString("smiGeneratorDeNovoConfigPathname", "SMIGENERATORDENOVOCONFIGFILE=",
                    null);

    /**
     * Flag requesting to use the SMILES generator graph growth engine.
     */
    protected boolean useSMIGeneratorForGrowth = false;

    /**
     * Parameter key for the flag requesting to use the SMILES generator graph
     * growth engine.
     */
    public static final ParameterKey<Boolean> USE_SMIGENERATOR_FOR_GROWTH =
            gaYesNo("useSMIGeneratorForGrowth", "USESMIGENERATORFORGROWTH=", false, false);

    /**
     * SMILES generator growth server, stored as {@code hostname:port}.
     */
    protected String smiGeneratorGrowthServer = "127.0.0.1:5974";

    /**
     * Parameter key for the SMILES generator growth server ({@code hostname:port}).
     */
    public static final ParameterKey<String> SMIGENERATOR_GROWTH_SERVER =
            keyed("smiGeneratorGrowthServer", "SMIGENERATORGROWTHSERVER=",
                    "127.0.0.1:5974", GAParameters::parseSMIGeneratorServer);

    /**
     * Optional JSON file for the growth request. Same structure as the de novo
     * configuration file.
     */
    protected String smiGeneratorGrowthConfigPathname = null;

    /**
     * Parameter key for the pathname to file where to store the
     * configuration for the SMILES generator graph growth engine.
     */
    public static final ParameterKey<String> SMIGENERATOR_GROWTH_CONFIG_PATHNAME =
            gaString("smiGeneratorGrowthConfigPathname", "SMIGENERATORGROWTHCONFIGFILE=",
                    null);

    /**
     * Flag requesting to use the SMILES generator linker substitution engine.
     */
    protected boolean useSMIGeneratorForLinkers = false;

    /**
     * Parameter key for the flag requesting to use the SMILES generator linker
     * substitution engine.
     */
    public static final ParameterKey<Boolean> USE_SMIGENERATOR_FOR_LINKERS =
            gaYesNo("useSMIGeneratorForLinkers", "USESMIGENERATORFORLINKERS=", false,
                    false);

    /**
     * SMILES generator linker server, stored as {@code hostname:port}.
     */
    protected String smiGeneratorLinkersServer = "127.0.0.1:5975";

    /**
     * Parameter key for the SMILES generator linker server ({@code hostname:port}).
     */
    public static final ParameterKey<String> SMIGENERATOR_LINKERS_SERVER =
            keyed("smiGeneratorLinkersServer", "SMIGENERATORLINKERSSERVER=",
                    "127.0.0.1:5975", GAParameters::parseSMIGeneratorServer);

    /**
     * Optional JSON file for the linker request. Same structure as the de novo
     * configuration file.
     */
    protected String smiGeneratorLinkersConfigPathname = null;

    /**
     * Parameter key for the pathname to file where to store the
     * configuration for the SMILES generator linker substitution engine.
     */
    public static final ParameterKey<String> SMIGENERATOR_LINKERS_CONFIG_PATHNAME =
            gaString("smiGeneratorLinkersConfigPathname",
                    "SMIGENERATORLINKERSCONFIGFILE=", null);

    /**
     * Flag requesting to write a SDF file that collects all the population 
     * members each time we report the population details on file.
     */
    protected boolean writePopOnDisk = false;

    /**
     * Parameter key for the flag requesting to write a SDF file that
     * collects all the population members each time we report the
     * population details on file.
     */
    public static final ParameterKey<Boolean> WRITE_POP_ON_DISK =
            gaFlag("writePopOnDisk", "WRITEPOPULATIONTOFILE");

    /**
     * Pathname to the working directory for the current run
     */
    private String dataDir = System.getProperty("user.dir");

    /**
     * Parameter key for the pathname to the working directory for the
     * current run.
     */
    public static final ParameterKey<String> DATA_DIR =
            keyed("dataDir", "INTERNAL_DATA_DIR",
                    System.getProperty("user.dir"), ParameterKey.stringAlways());

    /**
     * Pathname to the interface directory for the current run. This is the
     * pathname that is watched for external instructions
     */
    private String interfaceDir = dataDir 
    		+ System.getProperty("file.separator") + "interface";

    /**
     * Parameter key for the pathname to the interface directory for the
     * current run.
     */
    public static final ParameterKey<String> INTERFACE_DIR =
            keyed("interfaceDir", "INTERNAL_INTERFACE_DIR", null,
                    ParameterKey.stringAlways());

    /**
     * Time stamp identifying this run
     */
    public String timeStamp = "NOTIMESTAMP";

    /**
     * Parameter key for the time stamp identifying this run.
     */
    public static final ParameterKey<String> TIME_STAMP =
            keyed("timeStamp", "INTERNAL_TIME_STAMP", "NOTIMESTAMP",
                    ParameterKey.stringAlways());

    /**
     * Convert each SMILES generator SMILES into a 3D model before fragmentation.
     */
    protected boolean smiGeneratorSmilesTo3D = false;

    /**
     * Parameter key for converting SMILES generator SMILES into a 3D model.
     */
    public static final ParameterKey<Boolean> SMIGENERATOR_SMILES_TO_3D =
            gaYesNo("smiGeneratorSmilesTo3D", "SMIGENERATORSMILESTO3D=", false, false);

    /**
     * Engine to use for converting SMILES to 3D.
     */
    protected SmilesTo3DConverter.Engine smiGeneratorSmilesTo3DEngine =
            SmilesTo3DConverter.Engine.RDKIT;

    /**
     * Parameter key for the engine selected by
     * {@code GA-SMIGeneratorSmilesTo3DEngine}.
     */
    public static final ParameterKey<SmilesTo3DConverter.Engine> SMIGENERATOR_SMILES_TO_3D_ENGINE =
            keyed("smiGeneratorSmilesTo3DEngine",
                    "SMIGENERATORSMILESTO3DENGINE=",
                    SmilesTo3DConverter.Engine.RDKIT,
                    GAParameters::parseSmilesTo3DEngine);

    /**
     * Parser for the engine to use for converting SMILES to 3D.
     */
    private static SmilesTo3DConverter.Engine parseSmilesTo3DEngine(RunTimeParameters owner,
            SmilesTo3DConverter.Engine current, String value) throws DENOPTIMException
    {
        return SmilesTo3DConverter.Engine.valueOf(value.toUpperCase());
    }

    /**
     * Default name of the UIDFileOut
     */
    private final String DEFUIDFILEOUTNAME = "MOLUID.txt";

    /**
     * Pathname to the file containing the list of previously visited graph
     */
    protected String visitedGraphsFile = "GRAPHS.txt";
    
    /**
     * Minimal standard deviation accepted in the fitness values of the initial population
     */
    protected double minFitnessSD = 0.000001;

    /**
     * Maximum number of unique identifiers kept in memory. Beyond this value
     * the identifiers are dealt with using a file on disk.
     */
    public int maxUIDMemory = 1000000;

    /**
     * Text file used to store unique identifiers beyond the limits of the
     * memory (see {@link GAParameters#maxUIDMemory}).
     */
    public String uidMemoryOnDisk = "memory_UIDs.txt";

//------------------------------------------------------------------------------
    
    /**
     * Constructor
     * @param paramType
     */
    public GAParameters()
    {
        super(ParametersType.GA_PARAMS);
        set(EXCLUDED_MUTATION_TYPES, excludedMutationTypes);
        set(DATA_DIR, dataDir);
        set(INTERFACE_DIR, interfaceDir);
        set(TIME_STAMP, timeStamp);
        set(STR_XOVER_SELECTION_MODE, strXoverSelectionMode);
    }

//------------------------------------------------------------------------------

    public String getUIDFileIn()
    {
        return uidFileIn;
    }

//------------------------------------------------------------------------------

    public String getUIDFileOut()
    {
        return uidFileOut;
    }

//------------------------------------------------------------------------------

    public String getVisitedGraphsFile()
    {
        return visitedGraphsFile;
    }
    
//------------------------------------------------------------------------------
    
    public String getInterfaceDir()
    {
        return interfaceDir;
    }
    
//------------------------------------------------------------------------------

    public String getMonitorFile()
    {
        return monitorFile;
    }
    
//------------------------------------------------------------------------------
    
    public int getMonitorDumpStep()
    {
        return monitorDumpStep;
    }
  
//------------------------------------------------------------------------------

    /**
     * @return <code>true</code> if we are asked to print the selected mates to 
     * file.
     */
    public boolean recordMateSelection()
    {
        return recordMateSelection;
    } 

//------------------------------------------------------------------------------

    public int getPrecisionLevel()
    {
        return precisionLevel;
    }
    
//------------------------------------------------------------------------------

    public int getNumberOfCPU()
    {
        return numParallelTasks;
    }    

//------------------------------------------------------------------------------

    public boolean isSortOrderDecreasing()
    {
        return sortOrderDecreasing;
    }   

//------------------------------------------------------------------------------

    public boolean isNanFitnessKillsExperiment()
    {
        return nanFitnessKillsExperiment;
    }
    
//------------------------------------------------------------------------------

    public int getMaxTriesFactor()
    {
        return maxTriesPerPop;
    }
    
//------------------------------------------------------------------------------

    public int getMaxGeneticOpAttempts()
    {
        return maxGeneticOpAttempts;
    }

//------------------------------------------------------------------------------

    public String getDataDirectory()
    {
        return dataDir;
    }
    
//------------------------------------------------------------------------------
    
    public void setWorkingDirectory(String pathName)
    {
        set(DATA_DIR, pathName);
        set(MONITOR_FILE, pathName + ".eaMonitor");
        set(INTERFACE_DIR, pathName + DENOPTIMConstants.FSEP + "interface");

        logFile = pathName + ".log";

        if (get(UID_FILE_OUT).equals(""))
        {
            set(UID_FILE_OUT, pathName + DENOPTIMConstants.FSEP + DEFUIDFILEOUTNAME);
        }
    }

//------------------------------------------------------------------------------

    public int getReplacementStrategy()
    {
        return replacementStrategy;
    }
    
//------------------------------------------------------------------------------
    
    /**
     * @return the flag controlling if parents are allowed to survive multiple
     * generation or not.
     */
    public boolean parentsSurvive()
    {
        return parentsSurvive;
    }

//------------------------------------------------------------------------------

    public double getCrowdingFactorSteepSigma()
    {
        return crowdingSigmaSteepness;
    }

//------------------------------------------------------------------------------

    public double getCrowdingFactorMiddleSigma()
    {
        return crowdingSigmaMiddle;
    }

//------------------------------------------------------------------------------

    public double getCrowdingMultiplier()
    {
        return crowdingMultiplier;
    }

//------------------------------------------------------------------------------

    public int getCrowdingProbabilityScheme()
    {
        return crowdingProbabilityScheme;
    }
    
//------------------------------------------------------------------------------

    public double getGrowthFactorSteepSigma()
    {
        return lvlGrowthSigmaSteepness;
    }

//------------------------------------------------------------------------------

    public double getGrowthFactorMiddleSigma()
    {
        return lvlGrowthSigmaMiddle;
    }

//------------------------------------------------------------------------------

    public double getGrowthMultiplier()
    {
        return lvlGrowthMultiplier;
    }

//------------------------------------------------------------------------------

    public int getGrowthProbabilityScheme()
    {
        return lvlGrowthProbabilityScheme;
    }
    
//------------------------------------------------------------------------------

    public double getMolGrowthFactorSteepSigma()
    {
        return molGrowthSigmaSteepness;
    }

//------------------------------------------------------------------------------

    public double getMolGrowthFactorMiddleSigma()
    {
        return molGrowthSigmaMiddle;
    }

//------------------------------------------------------------------------------

    public double getMolGrowthMultiplier()
    {
        return molGrowthMultiplier;
    }

//------------------------------------------------------------------------------

    public int getMolGrowthProbabilityScheme()
    {
        return molGrowthProbabilityScheme;
    }

//------------------------------------------------------------------------------

    public void setPopulationSize(int size)
    {
        populationSize = size;
    }
    
//------------------------------------------------------------------------------

    public int getPopulationSize()
    {
        return populationSize;
    }

//------------------------------------------------------------------------------

    public int getNumberOfGenerations()
    {
        return numGenerations;
    }

//------------------------------------------------------------------------------

    public String getSelectionStrategy()
    {
        return strXoverSelectionMode;
    }
    
 //------------------------------------------------------------------------------

    public int getSelectivePressure()
    {
        return selectivePressure;
    }
    
//------------------------------------------------------------------------------
    
    public List<MutationType> getExcludedMutationTypes()
    {
        return excludedMutationTypes;
    }

//------------------------------------------------------------------------------

    public int getSelectionStrategyType()
    {
        return xoverSelectionMode;
    }

//------------------------------------------------------------------------------

    public int getNumberOfConvergenceGenerations()
    {
        return numConvGen;
    }

//------------------------------------------------------------------------------

    public int getNumberOfChildren()
    {
        return numOfChildren;
    }
    
//------------------------------------------------------------------------------
    
    public double getCrossoverWeight()
    {
        return crossoverWeight;
    }
    
//------------------------------------------------------------------------------
    
    /**
     * @return the maximum number of offspring produced by a single crossover
     * operation.
     */
    public int maxOffsprintFromXover()
    {
        return maxOffsprintFromXover;
    }
    
//------------------------------------------------------------------------------
    
    /**
     * @return <code>true</code> if we want to keep only the best among the two 
     * sibling that result from a single crossover.
     */
    public boolean keepBestSibling()
    {
        return keepBestSibling;
    }

//------------------------------------------------------------------------------

    public double getMutationWeight()
    {
        return mutationWeight;
    }
    
//------------------------------------------------------------------------------

    public double getConstructionWeight()
    {
        return builtAnewWeight;
    }

//------------------------------------------------------------------------------

    public double getSymmetryProbability()
    {
        return symmetricSubProbability;
    }
    
//------------------------------------------------------------------------------

    public String getInitialPopulationFile()
    {
        return initPoplnFile;
    }
    
//------------------------------------------------------------------------------
    
    /**
     * @return the pathname to the file defining molecules to convert into 
     * candidates by fragmentation.
     */
    public String getInitMolsToFragmentFile()
    {
        return initMolsToFragmentFile;
    }

//------------------------------------------------------------------------------
      
    public double[] getMultiSiteMutationWeights()
    {
        return mutliSiteMutationWeights;
    }

//------------------------------------------------------------------------------
   
    public boolean useMolSizeBasedProb()
    {
        return useMolSizeBasedProb;
    }
    
//------------------------------------------------------------------------------
   
    public boolean useLevelBasedProb()
    {
        return useLevelBasedProb;
    }
    
//-----------------------------------------------------------------------------
    
    public int getParallelizationScheme()
    {
        return parallelizationScheme;
    }
    
//-----------------------------------------------------------------------------
    
    public double getMinFitnessSD()
    {
        return minFitnessSD;
    }
    
//-----------------------------------------------------------------------------
    
    public boolean dumpMonitor()
    {
        return dumpMonitor;
    }
    
//-----------------------------------------------------------------------------
    
    public double getSaveRingSystemsFitnessThreshold()
    {
        return saveRingSystemsFitnessThreshold;
    }
    
//-----------------------------------------------------------------------------
    
    public boolean getSaveRingSystemsAsTemplatesNonScaff()
    {
        return saveRingSystemsAsTemplatesNonScaff;
    }
    
//-----------------------------------------------------------------------------
    
    public boolean getSaveRingSystemsAsTemplatesScaff()
    {
        return saveRingSystemsAsTemplatesScaffolds;
    }
    
//-----------------------------------------------------------------------------

    /**
     * @return <code>true</code> if we want mutation to occur on offspring that
     * result from crossover, 
     * otherwise we want to mutate population members irrespectively on 
     * crossover.
     */
    public boolean coupleMutationAndCrossover()
    {
        return coupleMutationAndCrossover;
    }
    
//------------------------------------------------------------------------------
    
    /**
     * @return <code>true</code> if we are configures to save all population
     * members each time we report the population details on file.
     */
    public boolean savePopFile()
    {
        return writePopOnDisk;
    }

//------------------------------------------------------------------------------

    /**
     * Return the value of the number of rings that we are allowed to add in a 
     * single {@link MutationType#ADDRING} mutation.
     * @return the maximum number of rings added in a single mutation.
     */
    public int getMaxRingsAddedByMutation()
    {
        return maxRingsAddedByMutation;
    }

//------------------------------------------------------------------------------

    /**
     * Records that {@code GENOPS-PrecomputedSMIGeneratorAnswerFile} is set, so
     * the SMILES generator server keywords may be left unset.
     */
    public void acceptOmittedSMIGeneratorServers()
    {
        smiGeneratorServersOptional = true;
    }

//------------------------------------------------------------------------------

    /**
     * @return {@code true} when a precomputed SMILES generator answer file is
     * configured on the embedded gene-operations parameters
     */
    public boolean hasPrecomputedSMIGeneratorAnswer()
    {
        if (smiGeneratorServersOptional)
        {
            return true;
        }
        if (!containsParameters(ParametersType.GO_PARAMS))
        {
            return false;
        }
        GeneOpsRunnerParameters goParams = getParameters(ParametersType.GO_PARAMS);
        String answerFile = goParams.getPrecomputedSMIGeneratorAnswerFile();
        return answerFile != null && !answerFile.trim().isEmpty();
    }

//------------------------------------------------------------------------------

    public String getSMIGeneratorDeNovoServerHostname()
    {
        return smiGeneratorServerHost(smiGeneratorDeNovoServer);
    }

//------------------------------------------------------------------------------

    public Integer getSMIGeneratorDeNovoServerPort()
    {
        return smiGeneratorServerPort(smiGeneratorDeNovoServer);
    }

//------------------------------------------------------------------------------

    public String getSMIGeneratorGrowthServerHostname()
    {
        return smiGeneratorServerHost(smiGeneratorGrowthServer);
    }

//------------------------------------------------------------------------------

    public Integer getSMIGeneratorGrowthServerPort()
    {
        return smiGeneratorServerPort(smiGeneratorGrowthServer);
    }

//------------------------------------------------------------------------------

    public String getSMIGeneratorLinkersServerHostname()
    {
        return smiGeneratorServerHost(smiGeneratorLinkersServer);
    }

//------------------------------------------------------------------------------

    public Integer getSMIGeneratorLinkersServerPort()
    {
        return smiGeneratorServerPort(smiGeneratorLinkersServer);
    }

//------------------------------------------------------------------------------

    private static String smiGeneratorServerHost(String server)
    {
        return server.substring(0, server.lastIndexOf(':'));
    }

//------------------------------------------------------------------------------

    private static Integer smiGeneratorServerPort(String server)
    {
        return Integer.valueOf(server.substring(server.lastIndexOf(':') + 1));
    }

//------------------------------------------------------------------------------

    public String getSMIGeneratorRequestsPathname() 
    {
        return smiGeneratorServerRequestsPathname;
    } 

//------------------------------------------------------------------------------

    public boolean useSMIGeneratorForConstruction() 
    {
        return useSMIGeneratorForConstruction;
    }

//------------------------------------------------------------------------------

    public String getSMIGeneratorDeNovoConfigPathname() 
    {
        return smiGeneratorDeNovoConfigPathname;
    } 

//------------------------------------------------------------------------------

    public boolean useSMIGeneratorForGrowth() 
    {
        return useSMIGeneratorForGrowth;
    }

//------------------------------------------------------------------------------

    public String getSMIGeneratorGrowthConfigPathname() 
    {
        return smiGeneratorGrowthConfigPathname;
    } 

//------------------------------------------------------------------------------

    public boolean useSMIGeneratorForLinkers() 
    {
        return useSMIGeneratorForLinkers;
    }

//------------------------------------------------------------------------------

    public String getSMIGeneratorLinkersConfigPathname() 
    {
        return smiGeneratorLinkersConfigPathname;
    }

//------------------------------------------------------------------------------

    /**
     * Processes a keyword/value pair and assign the related parameters.
     * @param key the keyword as string
     * @param value the value as a string
     * @throws DENOPTIMException
     */

    public void interpretKeyword(String key, String value) throws DENOPTIMException
    {
        if (!applyRegisteredKeyword(key, value))
        {
            throw new DENOPTIMException("Keyword " + key
                    + " is not a known GeneticAlgorithm-"
                    + "related keyword. Check input files.");
        }
    }

//------------------------------------------------------------------------------

    public static int convertProbabilityScheme(String option) 
    		throws DENOPTIMException 
    {
        int res = 0;
    	switch (option.toUpperCase())
        {
            case "EXP_DIFF":
                res = 0;
                break;
            case "TANH":
                res = 1;
                break;
            case "SIGMA":
                res = 2;
                break;
            case "UNRESTRICTED":
                res = 3;
                break;
            default:
                throw new DENOPTIMException(
                		"Unknown growth probability scheme.");
        }
		return res;
	}
    
//-----------------------------------------------------------------------------

	/**
     * Create the directory that will store the output of the GA run
     * @throws DENOPTIMException 
     */

    private void createWorkingDirectory() throws DENOPTIMException
    {
        String cdataDir = dataDir;
        boolean success = false;
        while (!success)
        {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMddkkmmss");
            set(TIME_STAMP, sdf.format(new Date()));
            String str = "RUN" + get(TIME_STAMP);
            dataDir = cdataDir + DENOPTIMConstants.FSEP + str;
            success = denoptim.files.FileUtils.createDirectory(dataDir);
        }
        setWorkingDirectory(dataDir);
        if (!denoptim.files.FileUtils.createDirectory(interfaceDir))
        {
        	throw new DENOPTIMException("ERROR! Unable to make interface "
        			+ "folder '" + interfaceDir + "'");
        }
        denoptim.files.FileUtils.addToRecentFiles(dataDir, FileFormat.GA_RUN);
    }

//------------------------------------------------------------------------------

    /** 
     * Processes currently loaded fields.  
     * @throws DENOPTIMException typically due to I/O exception.
     */

    public void processParameters() throws DENOPTIMException
    {
        if (isMaster)
            createWorkingDirectory();

        if (seed == 0)
        {
            startRandomizer();
            set(SEED, Long.valueOf(getRandomSeed()));
        } else {
            startRandomizer(seed);
        }

        int nproc = Runtime.getRuntime().availableProcessors();
        if (numParallelTasks == 0)
        {
            set(NUM_PARALLEL_TASKS, Integer.valueOf(nproc));
        }
        
        if (selectivePressure<0)
            set(SELECTIVE_PRESSURE, Integer.valueOf(
                    (int) Math.round(populationSize * 0.2)));
        
        processOtherParameters();
        
        if (containsParameters(ParametersType.RC_PARAMS))
        {
            RingClosureParameters rcParams = getParameters(
                    ParametersType.RC_PARAMS);
            if (!rcParams.allowRingClosures())
            {
                excludedMutationTypes.add(MutationType.ADDRING);
                excludedMutationTypes.add(MutationType.ADDFUSEDRING);
            }
        }
        
        if (isMaster)
        {    
            staticLogger.log(Level.INFO, "Program log file: " 
                    + logFile + DENOPTIMConstants.EOL 
                    + "Output files associated with the current run are "
                    + "located in " + dataDir);
        }
    }

//------------------------------------------------------------------------------

    public void checkParameters() throws DENOPTIMException
    {
        String error = "";
        if (numOfChildren <= 0)
        {
            error = "Number of children must be a positive number.";
            throw new DENOPTIMException(error);
        }
        if (numGenerations <= 0)
        {
            error = "Number of generations must be a positive number.";
            throw new DENOPTIMException(error);
        }
        
        if (numConvGen <= 0)
        {
            error = "Number of convergence iterations must be a positive "
                    + "number.";
            throw new DENOPTIMException(error);
        }
        
        if (symmetricSubProbability < 0. ||
                            symmetricSubProbability > 1.)
        {
            error = "Symmetric molecule probability must be between 0 and 1.";
            throw new DENOPTIMException(error);
        }
        
        if (mutationWeight < 0.)
        {
            error = "Weight of mutation must be a positive number";
            throw new DENOPTIMException(error);
        }
        
        if (crossoverWeight < 0.)
        {
            error = "Weight of crossover must be a positive number";
            throw new DENOPTIMException(error);
        }
        
        if (builtAnewWeight < 0.)
        {
            error = "Weight of construction must be a positive number";
            throw new DENOPTIMException(error);
        }

        if (initPoplnFile.length() > 0)
        {
            if (!denoptim.files.FileUtils.checkExists(initPoplnFile))
            {
                error = "Cannot find initial population data: " + initPoplnFile;
                throw new DENOPTIMException(error);
            }
        }
        
        if (initMolsToFragmentFile!=null && initMolsToFragmentFile.length() > 0)
        {
            if (!denoptim.files.FileUtils.checkExists(initMolsToFragmentFile))
            {
                throw new DENOPTIMException("Cannot find initial molecules to "
                        + "fragment: " + initMolsToFragmentFile);
            }
        }

        if (replacementStrategy < 0 || replacementStrategy > 2)
        {
            error = "Allowed values for replacementStrategy (1-2)";
            throw new DENOPTIMException(error);
        }
        
        if (useMolSizeBasedProb && useLevelBasedProb)
        {
            error = "Cannot use both graph level or molecular size as criterion "
                    + "for controlling the growth of graphs. "
                    + "Please, use either of them.";
            throw new DENOPTIMException(error);
        } else if (!useMolSizeBasedProb && !useLevelBasedProb) {
            set(USE_MOL_SIZE_BASED_PROB, Boolean.TRUE);
        }
        if (!hasPrecomputedSMIGeneratorAnswer())
        {
            if (useSMIGeneratorForConstruction)
            {
                requireSMIGeneratorServer(smiGeneratorDeNovoServer,
                        "SMIGENERATORDENOVOSERVER=");
            }
            if (useSMIGeneratorForGrowth)
            {
                requireSMIGeneratorServer(smiGeneratorGrowthServer,
                        "SMIGENERATORGROWTHSERVER=");
            }
            if (useSMIGeneratorForLinkers)
            {
                requireSMIGeneratorServer(smiGeneratorLinkersServer,
                        "SMIGENERATORLINKERSSERVER=");
            }
        }
        checkOtherParameters();
    }

//------------------------------------------------------------------------------

    /**
     * Rejects a SMILES generator engine that has no server address. A blank value is
     * the same as an omitted keyword. The documented defaults are not blank.
     */
    private void requireSMIGeneratorServer(String server, String keyword)
            throws DENOPTIMException
    {
        if (server == null || server.trim().isEmpty())
        {
            throw new DENOPTIMException("SMILES generator server is missing. Add GA-"
                    + keyword + " unless GENOPS-PrecomputedSMIGeneratorAnswerFile "
                    + "is set.");
        }
    }

//------------------------------------------------------------------------------
}
