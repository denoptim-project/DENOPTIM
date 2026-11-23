/*
 *   DENOPTIM
 *   Copyright (C) 2022 Marco Foscato <marco.foscato@uib.no>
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

package denoptim.programs.graphlisthandler;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import denoptim.exception.DENOPTIMException;
import denoptim.files.FileFormat;
import denoptim.files.FileUtils;
import denoptim.graph.DGraph;
import denoptim.io.DenoptimIO;
import denoptim.programs.ParameterKey;
import denoptim.programs.RunTimeParameters;


/**
 * Parameters controlling execution of GraphEditor.
 *
 * @author Marco Foscato
 */

public class GraphListsHandlerParameters extends RunTimeParameters
{
    /**
     * Working directory.
     */
    public static final ParameterKey<String> WORK_DIRECTORY =
            ParameterKey.replace(ParametersType.GLH_PARAMS, "WORKDIR=",
                    System.getProperty("user.dir"),
                    (owner, current, value) -> {
                        owner.setWorkDirectory(value);
                        return value;
                    }).mirroredBy((owner, value) -> owner.setWorkDirectory(value));

    /**
     * File with the first list of input graphs.
     */
    public static final ParameterKey<String> INPUT_GRAPHS_FILE_A =
            ParameterKey.<String>replace(ParametersType.GLH_PARAMS,
                    "INPUTGRAPHS-A=", null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((GraphListsHandlerParameters) owner).inGraphsFileA = value);

    /**
     * File with the second list of input graphs.
     */
    public static final ParameterKey<String> INPUT_GRAPHS_FILE_B =
            ParameterKey.<String>replace(ParametersType.GLH_PARAMS,
                    "INPUTGRAPHS-B=", null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((GraphListsHandlerParameters) owner).inGraphsFileB = value);

    /**
     * Graphs loaded from {@link #INPUT_GRAPHS_FILE_A}.
     */
    public static final ParameterKey<List<DGraph>> LOADED_GRAPHS_A =
            ParameterKey.<List<DGraph>>replace(ParametersType.GLH_PARAMS,
                    "INTERNAL_INPUT_GRAPHS_A", Collections.<DGraph>emptyList(),
                    (owner, current, value) -> current)
            .mirroredBy((owner, value) ->
                    ((GraphListsHandlerParameters) owner).inGraphsA = value);

    /**
     * Graphs loaded from {@link #INPUT_GRAPHS_FILE_B}.
     */
    public static final ParameterKey<List<DGraph>> LOADED_GRAPHS_B =
            ParameterKey.<List<DGraph>>replace(ParametersType.GLH_PARAMS,
                    "INTERNAL_INPUT_GRAPHS_B", Collections.<DGraph>emptyList(),
                    (owner, current, value) -> current)
            .mirroredBy((owner, value) ->
                    ((GraphListsHandlerParameters) owner).inGraphsB = value);

    /**
     * File with output graphs.
     */
    public static final ParameterKey<String> OUTPUT_GRAPHS =
            ParameterKey.<String>replace(ParametersType.GLH_PARAMS,
                    "OUTPUTGRAPHS=", null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((GraphListsHandlerParameters) owner).outGraphsFile = value);

    /**
     * Format of {@link #OUTPUT_GRAPHS}.
     */
    public static final ParameterKey<FileFormat> OUTPUT_GRAPHS_FORMAT =
            ParameterKey.replace(ParametersType.GLH_PARAMS,
                    "OUTPUTGRAPHSFORMAT=", FileFormat.GRAPHSDF,
                    (owner, current, value) ->
                            FileFormat.valueOf(value.toUpperCase()))
            .mirroredBy((owner, value) ->
                    ((GraphListsHandlerParameters) owner).outGraphsFormat = value);

    /**
     * Log file.
     */
    public static final ParameterKey<String> LOG_FILE =
            ParameterKey.replace(ParametersType.GLH_PARAMS, "LOGFILE=",
                    "unset", (owner, current, value) -> {
                        ((GraphListsHandlerParameters) owner).logFile = value;
                        return value;
                    }).mirroredBy((owner, value) ->
                            ((GraphListsHandlerParameters) owner).logFile = value);

    /**
     * Verbosity of the graph-list handler.
     */
    public static final ParameterKey<Integer> VERBOSITY =
            ParameterKey.verbosity(ParametersType.GLH_PARAMS);

    /**
     * File with input graphs
     */
    private String inGraphsFileA = null;
    private String inGraphsFileB = null;

    /**
     * Input graphs: first list
     */
    protected List<DGraph> inGraphsA =
                             new ArrayList<DGraph>();
    
    /**
     * Input graphs: second list
     */
    protected List<DGraph> inGraphsB =
                             new ArrayList<DGraph>();

    /**
     * File with output graphs
     */
    private String outGraphsFile = null;
    private FileFormat outGraphsFormat = FileFormat.GRAPHSDF; //Default
    
//-----------------------------------------------------------------------------
    
    /**
     * Constructor
     */
    public GraphListsHandlerParameters()
    {
        super(ParametersType.GLH_PARAMS);
    }

//-----------------------------------------------------------------------------

    public String getOutFile()
    {
        return outGraphsFile;
    }

//-----------------------------------------------------------------------------

    public FileFormat getOutFormat()
    {
        return outGraphsFormat;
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
                    + " is not a known GraphListHandler-"
                    + "related keyword. Check input files.");
        }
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

        if (inGraphsFileA == null || inGraphsFileB == null)
        {
            msg = "Input file with graphs to edit not define. Check you input.";
            throw new DENOPTIMException(msg);
        }
        else if (inGraphsFileA != null 
                && !FileUtils.checkExists(inGraphsFileA))
        {
            msg = "File with input graphs not found. Check " + inGraphsFileA;
            throw new DENOPTIMException(msg);
        }
        else if (inGraphsFileB != null 
                && !FileUtils.checkExists(inGraphsFileB))
        {
            msg = "File with input graphs not found. Check " + inGraphsFileB;
            throw new DENOPTIMException(msg);
        }

        if (outGraphsFile != null && FileUtils.checkExists(outGraphsFile))
        {
            msg = "Output file '" + outGraphsFile + "' exists aleary!";
            throw new DENOPTIMException(msg);
        }

        checkOtherParameters();
    }

//------------------------------------------------------------------------------

    /**
     * Processes all parameters and initialize related objects.
     * @throws DENOPTIMException
     */
    public void processParameters() throws DENOPTIMException
    {
        processOtherParameters();

        if (outGraphsFile == null)
        {
            set(OUTPUT_GRAPHS, "graphListHandler.output");
            if (FileUtils.checkExists(outGraphsFile))
            {
                String msg = "Output file '" + outGraphsFile +
                                                             "' exists aleary!";
                throw new DENOPTIMException(msg);
            }
        }

        try
        {
            set(LOADED_GRAPHS_A, DenoptimIO.readDENOPTIMGraphsFromFile(
                    new File(inGraphsFileA)));
            set(LOADED_GRAPHS_B, DenoptimIO.readDENOPTIMGraphsFromFile(
                    new File(inGraphsFileB)));
        }
        catch (Throwable t)
        {
            throw new Error("Cannot read in graphs from " + inGraphsFileA +" or " 
                    + inGraphsFileB);
        }
    }

//------------------------------------------------------------------------------

}
