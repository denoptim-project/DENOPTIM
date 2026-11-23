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

package denoptim.programs.grapheditor;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.logging.Level;

import org.openscience.cdk.interfaces.IAtomContainer;

import denoptim.exception.DENOPTIMException;
import denoptim.files.FileFormat;
import denoptim.files.FileUtils;
import denoptim.graph.DGraph;
import denoptim.io.DenoptimIO;
import denoptim.logging.StaticLogger;
import denoptim.programs.ParameterKey;
import denoptim.programs.RunTimeParameters;
import denoptim.utils.GraphEdit;


/**
 * Parameters controlling execution of GraphEditor.
 * 
 * @author Marco Foscato
 */

public class GraphEdParameters extends RunTimeParameters
{
    /**
     * Working directory.
     */
    public static final ParameterKey<String> WORK_DIRECTORY =
            ParameterKey.replace(ParametersType.GE_PARAMS, "WORKDIR=",
                    System.getProperty("user.dir"),
                    (owner, current, value) -> {
                        owner.setWorkDirectory(value);
                        return value;
                    }).mirroredBy((owner, value) -> owner.setWorkDirectory(value));

    /**
     * File with input graphs.
     */
    public static final ParameterKey<String> INPUT_GRAPHS_FILE =
            ParameterKey.<String>replace(ParametersType.GE_PARAMS,
                    "INPUTGRAPHS=", null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((GraphEdParameters) owner).inGraphsFile = value);

    /**
     * Graphs loaded from {@link #INPUT_GRAPHS_FILE}.
     */
    public static final ParameterKey<List<DGraph>> INPUT_GRAPHS =
            ParameterKey.<List<DGraph>>replace(ParametersType.GE_PARAMS,
                    "INTERNAL_INPUT_GRAPHS", Collections.<DGraph>emptyList(),
                    (owner, current, value) -> current)
            .mirroredBy((owner, value) ->
                    ((GraphEdParameters) owner).inGraphs = value);

    /**
     * Keep constitutional symmetry when the value is YES or Y.
     */
    public static final ParameterKey<Boolean> ENFORCE_SYMMETRY =
            ParameterKey.replace(ParametersType.GE_PARAMS, "ENFORCESYMMETRY=",
                    Boolean.FALSE, GraphEdParameters::parseEnforceSymmetry)
            .mirroredBy((owner, value) ->
                    ((GraphEdParameters) owner).symmetry = value.booleanValue());

    /**
     * File with the list of edit tasks.
     */
    public static final ParameterKey<String> GRAPH_EDITS_FILE =
            ParameterKey.<String>replace(ParametersType.GE_PARAMS,
                    "GRAPHSEDITSFILE=", null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((GraphEdParameters) owner).graphEditsFile = value);

    /**
     * Editing tasks loaded from {@link #GRAPH_EDITS_FILE}.
     */
    public static final ParameterKey<List<GraphEdit>> GRAPH_EDITS =
            ParameterKey.<List<GraphEdit>>replace(ParametersType.GE_PARAMS,
                    "INTERNAL_GRAPH_EDITS", null,
                    (owner, current, value) -> current)
            .mirroredBy((owner, value) ->
                    ((GraphEdParameters) owner).graphEdits = value);

    /**
     * File with output graphs.
     */
    public static final ParameterKey<String> OUTPUT_GRAPHS =
            ParameterKey.<String>replace(ParametersType.GE_PARAMS,
                    "OUTPUTGRAPHS=", null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((GraphEdParameters) owner).outGraphsFile = value);

    /**
     * Format of {@link #OUTPUT_GRAPHS}.
     */
    public static final ParameterKey<FileFormat> OUTPUT_GRAPHS_FORMAT =
            ParameterKey.replace(ParametersType.GE_PARAMS,
                    "OUTPUTGRAPHSFORMAT=", FileFormat.GRAPHSDF,
                    GraphEdParameters::parseOutputFormat)
            .mirroredBy((owner, value) ->
                    ((GraphEdParameters) owner).outGraphsFormat = value);

    /**
     * Log file.
     */
    public static final ParameterKey<String> LOG_FILE =
            ParameterKey.replace(ParametersType.GE_PARAMS, "LOGFILE=", "unset",
                    (owner, current, value) -> {
                        ((GraphEdParameters) owner).logFile = value;
                        return value;
                    }).mirroredBy((owner, value) ->
                            ((GraphEdParameters) owner).logFile = value);

    /**
     * Verbosity of the graph editor.
     */
    public static final ParameterKey<Integer> VERBOSITY =
            ParameterKey.verbosity(ParametersType.GE_PARAMS);

    /**
     * File with input graphs
     */
    private String inGraphsFile = null;

    /**
     * Input graphs
     */
    private List<DGraph> inGraphs = new ArrayList<DGraph>();

    /**
     * Input molecular objects
     */
    private List<IAtomContainer> inMols;

    /**
     * File with list of edit tasks
     */
    private String graphEditsFile = null;

    /**
     * Graph's editing tasks
     */
    private List<GraphEdit> graphEdits;

    /**
     * File with output graphs
     */
    private String outGraphsFile = null;
    private FileFormat outGraphsFormat = FileFormat.GRAPHSDF;

    /**
     * Flag controlling strategy with respect to symmetry
     */
    private boolean symmetry = false;

//-----------------------------------------------------------------------------
    
    /**
     * Constructor
     */
    public GraphEdParameters()
    {
        super(ParametersType.GE_PARAMS);
    }

//-----------------------------------------------------------------------------

    public List<GraphEdit> getGraphEditTasks()
    {
        return graphEdits;
    }
    
//-----------------------------------------------------------------------------

    public List<DGraph> getInputGraphs()
    {
        return inGraphs;
    }

//-----------------------------------------------------------------------------

    public IAtomContainer getInpMol(int i)
    {
        return inMols.get(i);
    }

//-----------------------------------------------------------------------------

    public String getOutFile()
    {
        return outGraphsFile;
    }

//-----------------------------------------------------------------------------

    public boolean symmetryFlag()
    {
        return symmetry;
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
                    + " is not a known GraphEditor-"
                    + "related keyword. Check input files.");
        }
    }

//------------------------------------------------------------------------------

    private static Boolean parseEnforceSymmetry(RunTimeParameters owner,
            Boolean current, String value)
    {
        if (value.toUpperCase().equals("YES")
                || value.toUpperCase().equals("Y"))
        {
            return Boolean.TRUE;
        }
        return current;
    }

//------------------------------------------------------------------------------

    private static FileFormat parseOutputFormat(RunTimeParameters owner,
            FileFormat current, String value)
    {
        switch (value.toUpperCase())
        {
            case "SDF":
                return FileFormat.GRAPHSDF;
            case "JSON":
                return FileFormat.GRAPHJSON;
            default:
                return FileFormat.valueOf(value.toUpperCase());
        }
    }

//------------------------------------------------------------------------------

    /**
     * Returns the list of parameters in a string with newline characters as
     * delimiters.
     * @return the list of parameters in a string with newline characters as
     * delimiters.
     */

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

        if (inGraphsFile == null)
        {
            msg = "Input file with graphs to edit not defined. Check you input.";
            throw new DENOPTIMException(msg);
	    }
        else if (inGraphsFile != null && !FileUtils.checkExists(inGraphsFile))
        {
            msg = "File with input graphs not found. Check " + inGraphsFile;
            throw new DENOPTIMException(msg);
        }

        if (graphEditsFile != null && !FileUtils.checkExists(graphEditsFile))
        {
            msg = "File with graph editing tasks not found. Check " + 
                                                                 graphEditsFile;
            throw new DENOPTIMException(msg);
        }

        if (outGraphsFile != null && FileUtils.checkExists(outGraphsFile))
        {
            msg = "Output file '" + outGraphsFile + "' exists already!";
            throw new DENOPTIMException(msg);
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
        
        if (outGraphsFile == null)
        {
            set(OUTPUT_GRAPHS, inGraphsFile + ".mod");
            if (FileUtils.checkExists(outGraphsFile))
            {
                String msg = "Output file '" + outGraphsFile + "' exists already!";
                throw new DENOPTIMException(msg);
            }
        }

        if (graphEditsFile != null)
        {
            try
            {
                set(GRAPH_EDITS, DenoptimIO.readDENOPTIMGraphEditFromFile(
                                                               graphEditsFile));
            }
            catch (Throwable t)
            {
                throw new Error("Cannot read in graph editing tasks from " 
            + graphEditsFile);
            }
        }
    }
    
//-----------------------------------------------------------------------------
    
    protected void readInputGraphs() throws DENOPTIMException
    {
        try
        {
            set(INPUT_GRAPHS, DenoptimIO.readDENOPTIMGraphsFromFile(new File(
                    inGraphsFile)));
        }
        catch (Throwable t)
        {
            String msg = "Cannot read in graphs from " + inGraphsFile;
            StaticLogger.appLogger.log(Level.INFO,msg);
            throw new DENOPTIMException(msg,t);
        }
    }
    
//-----------------------------------------------------------------------------

}
