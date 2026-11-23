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

package denoptim.programs.fitnessevaluator;

import java.io.File;
import java.util.logging.Level;
import java.util.logging.Logger;

import denoptim.exception.DENOPTIMException;
import denoptim.files.FileFormat;
import denoptim.files.FileUtils;
import denoptim.programs.ParameterKey;
import denoptim.programs.RunTimeParameters;


/**
 * Parameters controlling execution of FitnessRunner.
 * 
 * @author Marco Foscato
 */

public class FRParameters extends RunTimeParameters
{
    /**
     * Logger meant to escape configured logging.
     */
    public static final Logger staticLogger = Logger.getLogger(
            FRParameters.class.getName());

    /**
     * Working directory for this fitness run.
     */
    public static final ParameterKey<String> WORK_DIRECTORY =
            ParameterKey.replace(ParametersType.FR_PARAMS, "WORKDIR=",
                    System.getProperty("user.dir"),
                    (owner, current, value) -> {
                        owner.setWorkDirectory(value);
                        return value;
                    }).mirroredBy((owner, value) -> owner.setWorkDirectory(value));

    /**
     * File with input for the fitness provider.
     */
    public static final ParameterKey<File> INPUT_FILE =
            ParameterKey.<File>replace(ParametersType.FR_PARAMS, "INPUT=",
                    null, (owner, current, value) -> new File(value))
            .mirroredBy((owner, value) ->
                    ((FRParameters) owner).inpFile = value);

    /**
     * File where the results of the fitness evaluation are printed.
     */
    public static final ParameterKey<File> OUTPUT_FILE =
            ParameterKey.replace(ParametersType.FR_PARAMS, "OUTPUT=",
                    new File("output.sdf"),
                    (owner, current, value) -> new File(value))
            .mirroredBy((owner, value) ->
                    ((FRParameters) owner).outFile = value);

    /**
     * Maximum number of seconds to wait for the fitness provider.
     */
    public static final ParameterKey<Integer> WALL_TIME =
            ParameterKey.replace(ParametersType.FR_PARAMS, "WALLTIME=",
                    Integer.valueOf(5),
                    (owner, current, value) -> Integer.valueOf(value))
            .mirroredBy((owner, value) ->
                    ((FRParameters) owner).walltime = value.intValue());

    /**
     * Attempt to add templates to the building-block libraries.
     */
    public static final ParameterKey<Boolean> EXTRACT_TEMPLATES =
            ParameterKey.flag(ParametersType.FR_PARAMS, "EXTRACTTEMPLATES")
            .mirroredBy((owner, value) ->
                    ((FRParameters) owner).addTemplatesToLibraries =
                            value.booleanValue());

    /**
     * Verbosity of this fitness run.
     */
    public static final ParameterKey<Integer> VERBOSITY =
            ParameterKey.verbosity(ParametersType.FR_PARAMS);

    /**
     * File with input for fitness provider
     */
    private File inpFile = null;
    
    /**
     * File where the results of the fitness evaluation will be printed
     */
    private File outFile = new File("output.sdf");
    
    /**
     * Flag controlling attempt to add templates to building block libraries
     */
    protected boolean addTemplatesToLibraries = false;
    
    /**
     * The maximum number of seconds we wait for the fitness provider to return
     * a result.
     */
    private int walltime = 5;
    
//-----------------------------------------------------------------------------
    
    /**
     * Constructor
     * @param paramType
     */
    public FRParameters()
    {
        super(ParametersType.FR_PARAMS);
    }
   
//-----------------------------------------------------------------------------

    public File getInputFile()
    {
        return inpFile;
    }
    
//-----------------------------------------------------------------------------

    public File getOutputFile()
    {
        return outFile;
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
                    + " is not a known "
                    + "related keyword for FitnessRunner. Check input files.");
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
    	   msg = "Directory '" + workDir + "' not found. Please specify an "
    		 + "existing directory.";
    	   throw new DENOPTIMException(msg);
    	}

    	if (inpFile != null && !inpFile.exists())
    	{
    	    msg = "File with input data not found. Check " + inpFile;
                throw new DENOPTIMException(msg);
    	}
        
        if (outFile != null && outFile.exists())
        {
            msg = "File meant for output ("
                    + outFile.getAbsolutePath()
                    + ")already exists and we do not overwrite.";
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
        FileUtils.addToRecentFiles(outFile, FileFormat.GRAPHSDF);
        processOtherParameters();
        
        staticLogger.log(Level.INFO, "Output files associated with "
                + "the current run are located in " + workDir);
    }
    
//------------------------------------------------------------------------------

    /**
     * Returns the list of parameters in a string with newline characters as
     * delimiters.
     * @return the list of parameters in a string with newline characters as
     * delimiters.
     */

//----------------------------------------------------------------------------

    /**
     * Returns the maximum number of seconds to wait for the fitness provider to 
     * deliver a result.
     * @return the wall time.
     */
    public long getWallTime()
    {
        return walltime;
    }

//----------------------------------------------------------------------------

}
