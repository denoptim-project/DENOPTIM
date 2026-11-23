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

package denoptim.programs.mol2graph;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

import org.openscience.cdk.interfaces.IAtomContainer;

import denoptim.exception.DENOPTIMException;
import denoptim.files.FileFormat;
import denoptim.files.FileUtils;
import denoptim.fragmenter.ScaffoldingPolicy;
import denoptim.graph.Template.ContractLevel;
import denoptim.io.DenoptimIO;
import denoptim.programs.ParameterKey;
import denoptim.programs.RunTimeParameters;
import denoptim.programs.fragmenter.CuttingRule;
import denoptim.programs.fragmenter.FragmenterParameters;


/**
 * Parameters controlling execution of GraphEditor.
 * 
 * @author Marco Foscato
 */

public class Mol2GraphParameters extends RunTimeParameters
{
    /**
     * File with input molecules.
     */
    public static final ParameterKey<String> INPUT_FILE =
            ParameterKey.<String>replace(ParametersType.M2G_PARAMS,
                    "INPUTFILE=", null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((Mol2GraphParameters) owner).inFile = value);

    /**
     * Molecules loaded from {@link #INPUT_FILE}.
     */
    public static final ParameterKey<List<IAtomContainer>> INPUT_MOLECULES =
            ParameterKey.<List<IAtomContainer>>replace(
                    ParametersType.M2G_PARAMS, "INTERNAL_INPUT_MOLECULES",
                    null, (owner, current, value) -> current)
            .mirroredBy((owner, value) ->
                    ((Mol2GraphParameters) owner).inMols = value);

    /**
     * Working directory.
     */
    public static final ParameterKey<String> WORK_DIRECTORY =
            ParameterKey.replace(ParametersType.M2G_PARAMS, "WORKDIR=",
                    System.getProperty("user.dir"),
                    (owner, current, value) -> {
                        owner.setWorkDirectory(value);
                        return value;
                    }).mirroredBy((owner, value) -> owner.setWorkDirectory(value));

    /**
     * File with output graphs.
     */
    public static final ParameterKey<String> OUTPUT_GRAPHS =
            ParameterKey.<String>replace(ParametersType.M2G_PARAMS,
                    "OUTPUTGRAPHS=", null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((Mol2GraphParameters) owner).outGraphsFile = value);

    /**
     * Format of {@link #OUTPUT_GRAPHS}.
     */
    public static final ParameterKey<FileFormat> OUTPUT_GRAPHS_FORMAT =
            ParameterKey.replace(ParametersType.M2G_PARAMS,
                    "OUTPUTGRAPHSFORMAT=", FileFormat.GRAPHSDF,
                    Mol2GraphParameters::parseOutputFormat)
            .mirroredBy((owner, value) ->
                    ((Mol2GraphParameters) owner).outGraphsFormat = value);

    /**
     * Log file.
     */
    public static final ParameterKey<String> LOG_FILE =
            ParameterKey.replace(ParametersType.M2G_PARAMS, "LOGFILE=",
                    "unset", (owner, current, value) -> {
                        ((Mol2GraphParameters) owner).logFile = value;
                        return value;
                    }).mirroredBy((owner, value) ->
                            ((Mol2GraphParameters) owner).logFile = value);

    /**
     * Verbosity of the molecule-to-graph conversion.
     */
    public static final ParameterKey<Integer> VERBOSITY =
            ParameterKey.verbosity(ParametersType.M2G_PARAMS);

    /**
     * File with input graphs
     */
    private String inFile;

    /**
     * Input molecular objects
     */
    private List<IAtomContainer> inMols;

    /**
     * File with output graphs
     */
    private String outGraphsFile = null;
    private FileFormat outGraphsFormat = FileFormat.GRAPHSDF;;

//-----------------------------------------------------------------------------
    
    /**
     * Constructor
     */
    public Mol2GraphParameters()
    {
        super(ParametersType.M2G_PARAMS);
    }

//-----------------------------------------------------------------------------

      public int getInputMolsCount()
      {
          return inMols.size();
      }

//-----------------------------------------------------------------------------

    public IAtomContainer getInputMol(int i)
    {
        return inMols.get(i);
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
    
    public List<CuttingRule> getCuttingRules()
    {
        FragmenterParameters frgParams = getParameters(ParametersType.FRG_PARAMS);
        return frgParams.getCuttingRules();
    }
    
//-----------------------------------------------------------------------------
    
    public ScaffoldingPolicy getScaffoldingPolicy()
    {
        FragmenterParameters frgParams = getParameters(ParametersType.FRG_PARAMS);
        return frgParams.getScaffoldingPolicy();
    }
    
//-----------------------------------------------------------------------------
    
    public boolean embedRingsInTemplate()
    {
        FragmenterParameters frgParams = getParameters(ParametersType.FRG_PARAMS);
        return frgParams.embedRingsInTemplate();
    }
    
//-----------------------------------------------------------------------------
    
    public ContractLevel getEmbeddedRingsContract()
    {
        FragmenterParameters frgParams = getParameters(ParametersType.FRG_PARAMS);
        return frgParams.getEmbeddedRingsContract();
    }
    
//-----------------------------------------------------------------------------
    
    public double getLinearAngleLimit()
    {
        FragmenterParameters frgParams = getParameters(ParametersType.FRG_PARAMS);
        return frgParams.getLinearAngleLimit();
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

        if (inFile == null)
        {
            msg = "Input file not defined. Check you input.";
            throw new DENOPTIMException(msg);
	    }
        else if (inFile != null && !FileUtils.checkExists(inFile))
        {
            msg = "File with input molecules not found. Check " + inFile;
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
        try {
            set(INPUT_MOLECULES, DenoptimIO.readAllAtomContainers(
                    new File(inFile)));
        } catch (Exception e) {
            throw new DENOPTIMException("Cannot import molecules from '" 
                    + inFile + "'.", e);
        }
        
        processOtherParameters();
    }
    
//-----------------------------------------------------------------------------

}
