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

package denoptim.programs.genetweeker;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import denoptim.exception.DENOPTIMException;
import denoptim.files.FileUtils;
import denoptim.programs.ParameterKey;
import denoptim.programs.RunTimeParameters;
import denoptim.programs.denovo.GAParameters;
import denoptim.utils.CrossoverType;
import denoptim.utils.MutationType;


/**
 * Parameters controlling a stand-alone genetic-operator run.
 * 
 * @author Marco Foscato
 */

public class GeneOpsRunnerParameters extends RunTimeParameters
{
    /**
     * Chosen operator
     */
    protected Operator operatorToTest = Operator.XOVER;

    /**
     * Testable Operators. {@link #XOVER} is an alias for {@link #CROSSOVER}
     */
    protected enum Operator {MUTATION, XOVER, CROSSOVER}

    /**
     * Chosen operator.
     */
    public static final ParameterKey<Operator> OPERATOR =
            ParameterKey.replace(ParametersType.GO_PARAMS, "OP=",
                    Operator.XOVER,
                    (owner, current, value) ->
                            Operator.valueOf(value.toUpperCase()))
            .mirroredBy((owner, value) ->
                    ((GeneOpsRunnerParameters) owner).operatorToTest = value);

    /**
     * Input File male
     */
    protected String inpFileM;

    /**
     * Input file. Alias of {@link #INPUT_FILE_MALE}.
     */
    public static final ParameterKey<String> INPUT_FILE =
            ParameterKey.<String>replace(ParametersType.GO_PARAMS, "INPFILE=",
                    null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((GeneOpsRunnerParameters) owner).inpFileM = value);

    /**
     * Output file male
     */
    protected String outFileM;

    /**
     * Output file. Alias of {@link #OUTPUT_FILE_MALE}.
     */
    public static final ParameterKey<String> OUTPUT_FILE =
            ParameterKey.<String>replace(ParametersType.GO_PARAMS, "OUTFILE=",
                    null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((GeneOpsRunnerParameters) owner).outFileM = value);

    /**
     * Target vertex ID for mutation. Multiple values indicate embedding into 
     * nested graphs.
     */
    protected int[] mutationTarget;

    /**
     * Target vertex id for mutation. Comma-separated ids mark embedding.
     */
    public static final ParameterKey<int[]> MUTATION_TARGET =
            ParameterKey.<int[]>replace(ParametersType.GO_PARAMS,
                    "MUTATIONTARGET=", null, GeneOpsRunnerParameters::parseIdPath)
            .mirroredBy((owner, value) ->
                    ((GeneOpsRunnerParameters) owner).mutationTarget = value);

    /**
     * Parser for {@link #MUTATION_TARGET}, {@link #VERTEX_MALE}, and
     * {@link #VERTEX_FEMALE}.
     */
    private static int[] parseIdPath(RunTimeParameters owner, int[] current,
            String value)
    {
        String[] parts = value.split(",");
        int[] ids = new int[parts.length];
        for (int i = 0; i < parts.length; i++)
        {
            ids[i] = Integer.parseInt(parts[i].trim());
        }
        return ids;
    }

    /**
     * Target attachment point ID for mutation (AP belonging already to the 
     * graph). Zero-based index.
     */
    protected int idTargetAP = -1;

    /**
     * Attachment point already on the mutation target. Zero-based.
     */
    public static final ParameterKey<Integer> AP_ID_ON_TARGET_VERTEX =
            ParameterKey.replace(ParametersType.GO_PARAMS,
                    "APIDONTARGETVERTEX=", Integer.valueOf(-1),
                    (owner, current, value) -> Integer.valueOf(value))
            .mirroredBy((owner, value) ->
                    ((GeneOpsRunnerParameters) owner).idTargetAP =
                            value.intValue());

    /**
     * Type of mutation to perform
     */
    protected MutationType mutationType;

    /**
     * Type of mutation to perform.
     */
    public static final ParameterKey<MutationType> MUTATION_TYPE =
            ParameterKey.<MutationType>replace(ParametersType.GO_PARAMS,
                    "MUTATIONTYPE=", null,
                    (owner, current, value) -> MutationType.valueOf(value))
            .mirroredBy((owner, value) ->
                    ((GeneOpsRunnerParameters) owner).mutationType = value);

    /**
     * The given vertex index. Zero-based index.
     * Used whenever a vertex id has to be given. For
     * example, when specifying how to mutate a graph. 
     */
    protected int idNewVrt = -1;

    /**
     * Vertex id supplied to the mutation. Zero-based.
     */
    public static final ParameterKey<Integer> NEW_VERTEX_MOL_ID =
            ParameterKey.replace(ParametersType.GO_PARAMS, "NEWVERTEXMOLID=",
                    Integer.valueOf(-1),
                    (owner, current, value) -> Integer.valueOf(value))
            .mirroredBy((owner, value) ->
                    ((GeneOpsRunnerParameters) owner).idNewVrt =
                            value.intValue());

    /**
     * The given attachment point index. 
     * Used whenever an AP id has to be given. 
     * For example, when specifying how to mutate a graph. Zero-based index.
     */
    protected int idNewAP = -1;

    /**
     * Attachment-point id supplied to the mutation. Zero-based.
     */
    public static final ParameterKey<Integer> NEW_AP_ID =
            ParameterKey.replace(ParametersType.GO_PARAMS, "NEWAPID=",
                    Integer.valueOf(-1),
                    (owner, current, value) -> Integer.valueOf(value))
            .mirroredBy((owner, value) ->
                    ((GeneOpsRunnerParameters) owner).idNewAP =
                            value.intValue());

    /**
     * Working directory.
     */
    public static final ParameterKey<String> WORK_DIRECTORY =
            ParameterKey.replace(ParametersType.GO_PARAMS, "WORKDIR=",
                    System.getProperty("user.dir"),
                    (owner, current, value) -> {
                        owner.setWorkDirectory(value);
                        return value;
                    }).mirroredBy((owner, value) -> owner.setWorkDirectory(value));

    /**
     * Male input file. Alias of {@link #INPUT_FILE}.
     */
    public static final ParameterKey<String> INPUT_FILE_MALE =
            ParameterKey.<String>replace(ParametersType.GO_PARAMS,
                    "INPFILEMALE=", null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((GeneOpsRunnerParameters) owner).inpFileM = value);

    /**
     * Input File female
     */
    protected String inpFileF;

    /**
     * Female input file.
     */
    public static final ParameterKey<String> INPUT_FILE_FEMALE =
            ParameterKey.<String>replace(ParametersType.GO_PARAMS,
                    "INPFILEFEMALE=", null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((GeneOpsRunnerParameters) owner).inpFileF = value);

    /**
     * Male VertedID (not index) on which perform xover. 
     * Multiple values indicate embedding into nested graphs.
     */
    protected int[] xoverSrcMale;

    /**
     * Male vertex id for crossover. Comma-separated ids mark embedding.
     */
    public static final ParameterKey<int[]> VERTEX_MALE =
            ParameterKey.<int[]>replace(ParametersType.GO_PARAMS, "VERTEXMALE=",
                    null, GeneOpsRunnerParameters::parseIdPath)
            .mirroredBy((owner, value) ->
                    ((GeneOpsRunnerParameters) owner).xoverSrcMale = value);

    /**
     * Male VertedID (not index) that represent the end of the subgraph that
     * is swapped by crossover.
     * Multiple values indicate embedding into nested graphs.
     */
    protected List<int[]> xoverSubGraphEndMale = new ArrayList<int[]>();

    /**
     * End of the male subgraph swapped by crossover. Repeated keywords add
     * endpoints.
     */
    public static final ParameterKey<List<int[]>> SUBGRAPH_END_MALE =
            ParameterKey.<List<int[]>>accumulate(ParametersType.GO_PARAMS,
                    "SUBGRAPHENDMALE=", Collections.<int[]>emptyList(),
                    GeneOpsRunnerParameters::addSubGraphEnd)
            .mirroredBy((owner, value) ->
                    ((GeneOpsRunnerParameters) owner).xoverSubGraphEndMale =
                            value);

    /**
     * Parser for {@link #SUBGRAPH_END_MALE} and {@link
     * #SUBGRAPH_END_FEMALE}.
     */
    private static List<int[]> addSubGraphEnd(RunTimeParameters owner,
            List<int[]> current, String value)
    {
        List<int[]> next = new ArrayList<int[]>(current);
        next.add(parseIdPath(owner, null, value));
        return next;
    }

    /**
     * Female VertedID (not index) that represent the end of the subgraph that
     * is swapped by crossover.
     * Multiple values indicate embedding into nested graphs.
     */
    protected List<int[]> xoverSubGraphEndFemale = new ArrayList<int[]>();

    /**
     * End of the female subgraph swapped by crossover. Repeated keywords add
     * endpoints.
     */
    public static final ParameterKey<List<int[]>> SUBGRAPH_END_FEMALE =
            ParameterKey.<List<int[]>>accumulate(ParametersType.GO_PARAMS,
                    "SUBGRAPHENDFEMALE=", Collections.<int[]>emptyList(),
                    GeneOpsRunnerParameters::addSubGraphEnd)
            .mirroredBy((owner, value) ->
                    ((GeneOpsRunnerParameters) owner).xoverSubGraphEndFemale =
                            value);

    /**
     * Male AP index on which perform xover
     */
    protected int mapid;

    /**
     * Male attachment-point index for crossover.
     */
    public static final ParameterKey<Integer> AP_MALE =
            ParameterKey.replace(ParametersType.GO_PARAMS, "APMALE=",
                    Integer.valueOf(0),
                    (owner, current, value) -> Integer.valueOf(value))
            .mirroredBy((owner, value) ->
                    ((GeneOpsRunnerParameters) owner).mapid = value.intValue());

    /**
     * Type of crossover to perform
     */
    protected CrossoverType xoverType = CrossoverType.BRANCH;

    /**
     * Type of crossover to perform.
     */
    public static final ParameterKey<CrossoverType> XOVER_TYPE =
            ParameterKey.replace(ParametersType.GO_PARAMS, "XOVERTYPE=",
                    CrossoverType.BRANCH,
                    (owner, current, value) -> CrossoverType.valueOf(value))
            .mirroredBy((owner, value) ->
                    ((GeneOpsRunnerParameters) owner).xoverType = value);

    /**
     * Type of crossover to perform. Alias of {@link #XOVER_TYPE}.
     */
    public static final ParameterKey<CrossoverType> CROSSOVER_TYPE =
            ParameterKey.replace(ParametersType.GO_PARAMS, "CROSSOVERTYPE=",
                    CrossoverType.BRANCH,
                    (owner, current, value) -> CrossoverType.valueOf(value))
            .mirroredBy((owner, value) ->
                    ((GeneOpsRunnerParameters) owner).xoverType = value);

    /**
     * Female VertexID (not index) on which perform xover.
     * Multiple values indicate embedding into nested graphs.
     */
    protected int[] xoverSrcFemale;

    /**
     * Female vertex id for crossover. Comma-separated ids mark embedding.
     */
    public static final ParameterKey<int[]> VERTEX_FEMALE =
            ParameterKey.<int[]>replace(ParametersType.GO_PARAMS,
                    "VERTEXFEMALE=", null, GeneOpsRunnerParameters::parseIdPath)
            .mirroredBy((owner, value) ->
                    ((GeneOpsRunnerParameters) owner).xoverSrcFemale = value);

    /**
     * Female AP index on which perform xover
     */
    protected int fapid;

    /**
     * Female attachment-point index for crossover.
     */
    public static final ParameterKey<Integer> AP_FEMALE =
            ParameterKey.replace(ParametersType.GO_PARAMS, "APFEMALE=",
                    Integer.valueOf(0),
                    (owner, current, value) -> Integer.valueOf(value))
            .mirroredBy((owner, value) ->
                    ((GeneOpsRunnerParameters) owner).fapid = value.intValue());

    /**
     * Male output file. Alias of {@link #OUTPUT_FILE}.
     */
    public static final ParameterKey<String> OUTPUT_FILE_MALE =
            ParameterKey.<String>replace(ParametersType.GO_PARAMS,
                    "OUTFILEMALE=", null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((GeneOpsRunnerParameters) owner).outFileM = value);

    /**
     * Output file female
     */
    protected String outFileF;

    /**
     * Female output file.
     */
    public static final ParameterKey<String> OUTPUT_FILE_FEMALE =
            ParameterKey.<String>replace(ParametersType.GO_PARAMS,
                    "OUTFILEFEMALE=", null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((GeneOpsRunnerParameters) owner).outFileF = value);

    /**
     * File containing precomputed answer from Reinvent's server (for testing purposes)
     */
    protected String precomputedReinventAnswerFile;

    /**
     * File of precomputed Reinvent answers, used by tests.
     */
    public static final ParameterKey<String> PRECOMPUTED_REINVENT_ANSWER_FILE =
            ParameterKey.<String>replace(ParametersType.GO_PARAMS,
                    "PRECOMPUTEDREINVENTANSWERFILE=", null,
                    ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((GeneOpsRunnerParameters) owner)
                            .precomputedReinventAnswerFile = value);

    /**
     * Pathname to file where to record answers from the Reinvent Server.
     * If <code>null</code>, no file is written.
     */
    protected String reinventServerAnswersPathname = null;

    /**
     * Pathname where answers from the Reinvent server are recorded. An empty
     * value leaves the current pathname in place.
     */
    public static final ParameterKey<String> RECORD_REINVENT_ANSWERS =
            ParameterKey.<String>replace(ParametersType.GO_PARAMS,
                    "RECORDREINVENTANSWERSTOFILE=", null,
                    ParameterKey.stringOrKeep())
            .mirroredBy((owner, value) ->
                    ((GeneOpsRunnerParameters) owner)
                            .reinventServerAnswersPathname = value);

    
    /**
     * Maximum length of the subgraph that is swapped in a crossover operation
     */
    protected int maxSwappableChainLength = Integer.MAX_VALUE;
    
//-----------------------------------------------------------------------------
    
    /**
     * Constructor
     */
    public GeneOpsRunnerParameters()
    {
        super(ParametersType.GO_PARAMS);
    }

//-----------------------------------------------------------------------------

    /**
     * Returns the file containing precomputed answer from Reinvent's server
     * meant to be used for testing purposes.
     * @return the file containing precomputed answer from Reinvent's server
     */
    public String getPrecomputedReinventAnswerFile()
    {
        return precomputedReinventAnswerFile;
    }

//-----------------------------------------------------------------------------

    /**
     * Returns the pathname of the file where answers from the Reinvent server
     * are recorded. <code>null</code> when recording is disabled.
     * @return the pathname, or <code>null</code>
     */
    public String getReinventServerAnswersPathname()
    {
        return reinventServerAnswersPathname;
    }

//-----------------------------------------------------------------------------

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
            throw new DENOPTIMException("Keyword " + key
                    + " is not a known GENOPS-"
                    + "related keyword. Check input files.");
        }
    }

//-----------------------------------------------------------------------------

    /**
     * Evaluate consistency of input parameters.
     * @throws DENOPTIMException
     */

    public void checkParameters() throws DENOPTIMException
    {
        String msg = "";
    	if (!workDir.equals(".") && !FileUtils.checkExists(workDir))
    	{
    	   msg = "Directory " + workDir + " not found. Please specify an "
    		 + "existing directory.";
    	   throw new DENOPTIMException(msg);
    	}

        if (!FileUtils.checkExists(inpFileM))
        {
            msg = "Input file '" + inpFileM + "' not found.";
            throw new DENOPTIMException(msg);
        }

        if (operatorToTest == Operator.XOVER
                && !FileUtils.checkExists(inpFileF))
        {
            msg = "Input file '" + inpFileF + "' not found.";
            throw new DENOPTIMException(msg);
        }

        if (mutationType == MutationType.ADDLINK)
        {
            if (idTargetAP<0)
            {
                msg = "ID of target AP is negative. "
                    + "For mutation " + mutationType + " you should specify also "
                    + "the index of the AP on the mutation target as "
                    + "GENOPS-APIDONTARGETVERTEX.";
                throw new DENOPTIMException(msg);
            }
        }

        if (precomputedReinventAnswerFile != null
                && !precomputedReinventAnswerFile.trim().isEmpty())
        {
            GAParameters gaParams = getParameters(ParametersType.GA_PARAMS);
            gaParams.acceptOmittedReinventServers();
        }

        checkOtherParameters();
    }

//----------------------------------------------------------------------------

    /**
     * Processes all parameters and initialize related objects.
     * @throws DENOPTIMException
     */

    public void processParameters() throws DENOPTIMException
    {
        processOtherParameters();
    }
    
//------------------------------------------------------------------------------

    /**
     * Returns the list of parameters in a string with newline characters as
     * delimiters.
     * @return the list of parameters in a string with newline characters as
     * delimiters.
     */

//----------------------------------------------------------------------------
}
