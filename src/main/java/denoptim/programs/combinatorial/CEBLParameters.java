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

package denoptim.programs.combinatorial;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import denoptim.combinatorial.CEBLUtils;
import denoptim.combinatorial.CheckPoint;
import denoptim.constants.DENOPTIMConstants;
import denoptim.exception.DENOPTIMException;
import denoptim.files.FileFormat;
import denoptim.files.FileUtils;
import denoptim.graph.DGraph;
import denoptim.io.DenoptimIO;
import denoptim.programs.ParameterKey;
import denoptim.programs.RunTimeParameters;


/**
 * Parameters controlling execution of the combinatorial algorithm for 
 * exploration of a fragment space by layer (CEBL).
 * 
 * @author Marco Foscato
 */

public class CEBLParameters extends RunTimeParameters
{
    /**
     * Logger meant to escape configured logging.
     */
    public static final Logger staticLogger = Logger.getLogger(
            CEBLParameters.class.getName());

    /**
     * Working directory. A master run replaces this with a timestamped folder.
     */
    public static final ParameterKey<String> WORK_DIRECTORY =
            ParameterKey.replace(ParametersType.CEBL_PARAMS, "WORKDIR=",
                    System.getProperty("user.dir"),
                    (owner, current, value) -> {
                        owner.setWorkDirectory(value);
                        return value;
                    }).mirroredBy((owner, value) -> owner.setWorkDirectory(value));

    /**
     * Flag declaring that generation of graphs will use a given list of graphs 
     * as starting points for the exploration.
     */
    private boolean useGivenRoots = false;

    /**
     * Exploration starts from the graphs in this file.
     */
    public static final ParameterKey<Boolean> USE_GIVEN_ROOTS =
            ParameterKey.replace(ParametersType.CEBL_PARAMS,
                    "INTERNAL_USE_GIVEN_ROOTS", Boolean.FALSE,
                    (owner, current, value) -> current)
            .mirroredBy((owner, value) ->
                    ((CEBLParameters) owner).useGivenRoots =
                            value.booleanValue());

    /**
     * File with user defined list of root graphs
     */
    private String rootGraphsFile = null;

    /**
     * File with the user-defined list of root graphs. Also selects
     * {@link #USE_GIVEN_ROOTS}.
     */
    public static final ParameterKey<String> ROOT_GRAPHS_FILE =
            ParameterKey.<String>replace(ParametersType.CEBL_PARAMS,
                    "ROOTGRAPHS=", null, CEBLParameters::parseRootGraphs)
            .mirroredBy((owner, value) ->
                    ((CEBLParameters) owner).rootGraphsFile = value);

    /**
     * Parser for the file with user defined list of root graphs.
     */
    private static String parseRootGraphs(RunTimeParameters owner,
            String current, String value)
    {
        owner.set(USE_GIVEN_ROOTS, Boolean.TRUE);
        return value;
    }

    /**
     * User defined list of root graphs
     */
    private List<DGraph> rootGraphs;

    /**
     * Root graphs loaded from {@link #ROOT_GRAPHS_FILE}.
     */
    public static final ParameterKey<List<DGraph>> ROOT_GRAPHS =
            ParameterKey.<List<DGraph>>replace(ParametersType.CEBL_PARAMS,
                    "INTERNAL_ROOT_GRAPHS", null,
                    (owner, current, value) -> current)
            .mirroredBy((owner, value) ->
                    ((CEBLParameters) owner).rootGraphs = value);

    /**
     * Unique identifier file
     */
    private String uidFile = "UID.txt";

    /**
     * Unique-identifier file.
     */
    public static final ParameterKey<String> UID_FILE =
            ParameterKey.replace(ParametersType.CEBL_PARAMS, "UIDFILE=",
                    "UID.txt", ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((CEBLParameters) owner).uidFile = value);

    /**
     * Flag defining a restart from checkpoint file
     */
    private boolean chkptRestart = false;

    /**
     * Restart from the checkpoint named by this keyword.
     */
    public static final ParameterKey<Boolean> RESTART_FROM_CHECKPOINT =
            ParameterKey.replace(ParametersType.CEBL_PARAMS,
                    "INTERNAL_RESTART_FROM_CHECKPOINT", Boolean.FALSE,
                    (owner, current, value) -> current)
            .mirroredBy((owner, value) ->
                    ((CEBLParameters) owner).chkptRestart =
                            value.booleanValue());

    /**
     * Name of checkpoint file for restarting an interrupted FSE run
     */
    private String chkptFile = null;

    /**
     * Checkpoint file. When the keyword is read, restart is enabled.
     */
    public static final ParameterKey<String> CHECKPOINT_FILE =
            ParameterKey.<String>replace(ParametersType.CEBL_PARAMS,
                    "RESTARTFROMCHECKPOINT=", null,
                    CEBLParameters::parseRestart)
            .mirroredBy((owner, value) ->
                    ((CEBLParameters) owner).chkptFile = value);

    /**
     * Parser for the name of checkpoint file for restarting an interrupted
     * FSE run.
     */
    private static String parseRestart(RunTimeParameters owner, String current,
            String value)
    {
        owner.set(RESTART_FROM_CHECKPOINT, Boolean.TRUE);
        return value;
    }

    /**
     * Checkpoint for restarting an interrupted FSE run
     */
    private CheckPoint chkpt = null;

    /**
     * Checkpoint restored or created for this run.
     */
    public static final ParameterKey<CheckPoint> CHECKPOINT =
            ParameterKey.<CheckPoint>replace(ParametersType.CEBL_PARAMS,
                    "INTERNAL_CHECKPOINT", null,
                    (owner, current, value) -> current)
            .mirroredBy((owner, value) ->
                    ((CEBLParameters) owner).chkpt = value);

    /**
     * Flag requiring generation of the checkpoint files for the testing suite.
     * When <code>true</code> allows to stop the asyncronous, parallelized 
     * exploration of a fragment space so that checkpoint files and 
     * serialized graphs can be generated and used to prepare the test suite.
     */
    private boolean prepareChkAndSerForTests = false;

    /**
     * Prepare checkpoint and serialized-graph files for the test suite.
     * The text after the keyword is ignored.
     */
    public static final ParameterKey<Boolean> PREPARE_FILES_FOR_TESTS =
            ParameterKey.replace(ParametersType.CEBL_PARAMS,
                    "DEVEL-PREPAREFILESFORTESTS=", Boolean.FALSE,
                    (owner, current, value) -> Boolean.TRUE)
            .mirroredBy((owner, value) ->
                    ((CEBLParameters) owner).prepareChkAndSerForTests =
                            value.booleanValue());

    /**
     * Number of combinations between every check out of the current position
     * into a checkpoint file.
     */
    private int chkptStep = 100;

    /**
     * Number of combinations between checkpoint writes.
     */
    public static final ParameterKey<Integer> CHECKPOINT_STEP_LENGTH =
            ParameterKey.replace(ParametersType.CEBL_PARAMS,
                    "CHECKPOINTSTEPLENGTH=", Integer.valueOf(100),
                    (owner, current, value) -> parseIntKeyword(
                            "CHECKPOINTSTEPLENGTH=", value))
            .mirroredBy((owner, value) ->
                    ((CEBLParameters) owner).chkptStep = value.intValue());

    /**
     * Folder containing <code>DENOPTIMGraph</code>s sorted by level
     * and reported as <code>String</code>s.
     */
    private String dbRootDir = ".";

    /**
     * Folder that stores generated graphs sorted by level.
     */
    public static final ParameterKey<String> DB_ROOT_FOLDER =
            ParameterKey.replace(ParametersType.CEBL_PARAMS, "DBROOTFOLDER=",
                    ".", ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((CEBLParameters) owner).dbRootDir = value);

    /**
     * Number of processors
     */
    private int numCPU = 1;

    /**
     * Number of processors.
     */
    public static final ParameterKey<Integer> NUMBER_OF_PROCESSORS =
            ParameterKey.replace(ParametersType.CEBL_PARAMS,
                    "NUMOFPROCESSORS=", Integer.valueOf(1),
                    (owner, current, value) -> parseIntKeyword(
                            "NUMOFPROCESSORS=", value))
            .mirroredBy((owner, value) ->
                    ((CEBLParameters) owner).numCPU = value.intValue());

    /**
     * Maximum wait for completion of a level (millisec)
     */
    private long maxWait = 600000L; //Default 10 min

    /**
     * Maximum wait for completion of a level, in milliseconds. The keyword
     * value is a number of seconds.
     */
    public static final ParameterKey<Long> MAX_WAIT =
            ParameterKey.replace(ParametersType.CEBL_PARAMS, "MAXWAIT=",
                    Long.valueOf(600000L),
                    (owner, current, value) -> parseSecondsAsMillis(
                            "MAXWAIT=", value))
            .mirroredBy((owner, value) ->
                    ((CEBLParameters) owner).maxWait = value.longValue());

    /**
     * Time step between each check for completion of a level (millisec)
     */
    private long waitStep = 5000L; //Default 5 sec

    /**
     * Time between checks for completion of a level, in milliseconds. The
     * keyword value is a number of seconds.
     */
    public static final ParameterKey<Long> WAIT_STEP =
            ParameterKey.replace(ParametersType.CEBL_PARAMS, "WAITSTEP=",
                    Long.valueOf(5000L),
                    (owner, current, value) -> parseSecondsAsMillis(
                            "WAITSTEP=", value))
            .mirroredBy((owner, value) ->
                    ((CEBLParameters) owner).waitStep = value.longValue());

    /**
     * Maximum level accepted: number of frag-frag bond from the origin 
     * (i.e., the scaffolds)
     */
    private int maxLevel = 2;

    /**
     * Maximum level, counted as fragment-fragment bonds from the scaffold.
     */
    public static final ParameterKey<Integer> MAX_LEVEL =
            ParameterKey.replace(ParametersType.CEBL_PARAMS, "MAXLEVEL=",
                    Integer.valueOf(2),
                    (owner, current, value) -> parseIntKeyword("MAXLEVEL=",
                            value))
            .mirroredBy((owner, value) ->
                    ((CEBLParameters) owner).maxLevel = value.intValue());

    /**
     * Flag: optionally perform an evaluation of the fitness/descriptors on
     *  each accepted graph
     */
    private boolean runFitnessTask = false;

    /**
     * Run a fitness evaluation on each accepted graph.
     */
    public static final ParameterKey<Boolean> RUN_FITNESS_TASK =
            ParameterKey.replace(ParametersType.CEBL_PARAMS,
                    "INTERNAL_RUN_FITNESS_TASK", Boolean.FALSE,
                    (owner, current, value) -> current)
            .mirroredBy((owner, value) ->
                    ((CEBLParameters) owner).runFitnessTask =
                            value.booleanValue());

    /**
     * Verbosity of the combinatorial exploration.
     */
    public static final ParameterKey<Integer> VERBOSITY =
            ParameterKey.verbosity(ParametersType.CEBL_PARAMS);

//-----------------------------------------------------------------------------
    
    /**
     * Constructor
     */
    public CEBLParameters()
    {
        super(ParametersType.CEBL_PARAMS);
    }

//-----------------------------------------------------------------------------

    public List<DGraph> getRootGraphs()
    {
        return rootGraphs;
    }

//-----------------------------------------------------------------------------

    public String getUIDFileName()
    {
        return uidFile;
    }

//-----------------------------------------------------------------------------

    public boolean submitFitnessTask()
    {
	    return runFitnessTask;
    }

//-----------------------------------------------------------------------------

    public String getDBRoot()
    {
	    return dbRootDir;
    }
    
//-----------------------------------------------------------------------------
    
    public void setDBRoot(String pathname)
    {
        set(DB_ROOT_FOLDER, pathname);
    }

//-----------------------------------------------------------------------------

    public int getNumberOfCPU()
    {
        return numCPU;
    }

//-----------------------------------------------------------------------------

    public long getMaxWait()
    {
	    return maxWait;
    }

//-----------------------------------------------------------------------------

    public long getWaitStep()
    {
	    return waitStep;
    }

//-----------------------------------------------------------------------------

    public int getMaxLevel()
    {
        return maxLevel;
    }

//-----------------------------------------------------------------------------

    public boolean useGivenRoots()
    {
	    return useGivenRoots;
    }

//-----------------------------------------------------------------------------

    public int getCheckPointStep()
    {
	    return chkptStep;
    }

//-----------------------------------------------------------------------------

    public String getCheckPointName()
    {
        return chkptFile;
    }

//-----------------------------------------------------------------------------

    public CheckPoint getCheckPoint()
    {
	    return chkpt;
    }

//-----------------------------------------------------------------------------

    public boolean restartFromCheckPoint()
    {
	    return chkptRestart;
    }

//-----------------------------------------------------------------------------

    public boolean prepareFilesForTests()
    {
	    return prepareChkAndSerForTests;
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
                    + " is not a known FragmentSpaceExplorer-"
                    + "related keyword. Check input files.");
        }
    }

//------------------------------------------------------------------------------

    private static Integer parseIntKeyword(String keyword, String value)
            throws DENOPTIMException
    {
        try
        {
            return Integer.valueOf(value);
        }
        catch (Throwable t)
        {
            throw new DENOPTIMException("Unable to understand value " + keyword
                    + "'" + value + "'");
        }
    }

//------------------------------------------------------------------------------

    private static Long parseSecondsAsMillis(String keyword, String value)
            throws DENOPTIMException
    {
        try
        {
            return Long.valueOf(Long.parseLong(value, 10) * 1000L);
        }
        catch (Throwable t)
        {
            throw new DENOPTIMException("Unable to understand value " + keyword
                    + "'" + value + "'");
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

        if (containsParameters(ParametersType.FIT_PARAMS))
        {
            set(RUN_FITNESS_TASK, Boolean.TRUE);
        }

    	if (!workDir.equals(".") && !FileUtils.checkExists(workDir))
    	{
    	    msg = "Directory '" + workDir + "' not found. Please specify an "
    	 	 + "existing directory.";
    	    throw new DENOPTIMException(msg);
    	}
    
    	if (!dbRootDir.equals(workDir) && !FileUtils.checkExists(dbRootDir))
    	{
    	    msg = "Directory '" + dbRootDir + "' not found. "
    		  + "Please specify an existing directory where to put "
                      + "the DB of generated DENOPTIMGraphs.";
    	   throw new DENOPTIMException(msg);
    	}
    
    	if (rootGraphsFile != null && !FileUtils.checkExists(rootGraphsFile))
    	{
    	    msg = "File with root graphs not found. Check " + rootGraphsFile;
                throw new DENOPTIMException(msg);
    	}
    
    	if (numCPU <= 0 )
    	{
    	    msg = "Number of processors (" + numCPU + ") is not valid. "
    		  + "Setting its value to 1.";
    	    set(NUMBER_OF_PROCESSORS, Integer.valueOf(1));
    	    staticLogger.info(msg);
    	}

        if (maxLevel < 0)
        {
            msg = "The maximum level must be larger than zero.";
            throw new DENOPTIMException(msg);
        }

	    if (chkptFile != null && !FileUtils.checkExists(chkptFile))
        {
            msg = "Checkpoint file " + chkptFile + " not found. ";
            throw new DENOPTIMException(msg);
        }

    	if (chkptStep < 2)
    	{
            msg = "The minimum acceptable value for the number of submitted "
		        + "tasks between two checkpoint files is 2. Change your "
		        + "input";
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
        if (isMaster)
            createWorkingDirectory();
		
        processOtherParameters();
        
		if (useGivenRoots)
		{
            try
            {
                set(ROOT_GRAPHS, DenoptimIO.readDENOPTIMGraphsFromFile(
                        new File(rootGraphsFile)));
            }
            catch (Throwable t)
            {
                String msg = "Cannot read root graphs from " + rootGraphsFile;
                throw new Error(msg,t);
            }
		}
	
		if (chkptRestart)
		{
		    set(CHECKPOINT, CEBLUtils.deserializeCheckpoint(chkptFile));
		}
        else
        {
            set(CHECKPOINT, new CheckPoint());
            set(CHECKPOINT_FILE, workDir + ".chk");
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
            String str = "FSE" + sdf.format(new Date());
            set(WORK_DIRECTORY, curDir + fileSep + str);
            success = FileUtils.createDirectory(workDir);
        }
        FileUtils.addToRecentFiles(workDir, FileFormat.FSE_RUN);
        if (dbRootDir.equals(".") || dbRootDir.equals(""))
        {
            set(DB_ROOT_FOLDER, workDir);
        }
        logFile = workDir + ".log";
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
