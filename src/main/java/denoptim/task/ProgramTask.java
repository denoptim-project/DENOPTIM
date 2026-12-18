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

package denoptim.task;

import java.io.File;
import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.Logger;

import denoptim.exception.DENOPTIMException;
import denoptim.files.FileFormat;
import denoptim.files.FileUtils;
import denoptim.io.DenoptimIO;
import denoptim.logging.StaticLogger;
import denoptim.programs.RunTimeParameters;
import denoptim.utils.TaskUtils;

/**
 * Task structure for any of the main programs in the denoptim project, such as 
 * genetic algorithm and combinatorial exploration of fragment spaces. 
 * Any implementation of this class must define a {@link #runProgram()} method
 * that runs the actual program implementation.
 */

public abstract class ProgramTask extends Task
{
    /**
     * File containing configuration parameters for the program task.
     */
    protected File configFilePathName;

    /**
     * Parameter-file text taken from {@code --KEYWORD} arguments. Empty when
     * the command line did not set any. This is not a user-facing file.
     */
    private String inlineParameters = "";
    
    /**
     * Identifier of this program's logger
     */
    protected String loggerIdentifier = "none";
    
//------------------------------------------------------------------------------
    
    /**
     * Creates and configures the program task.
     * @param configFile the file containing the configuration parameters.
     * @param workDir the file system location from which to run the program.
     */
    public ProgramTask(File configFile, File workDir)
    {
        super(TaskUtils.getUniqueTaskIndex());
        this.configFilePathName = configFile;
        this.workDir = workDir;
        loggerIdentifier = this.getClass().getSimpleName() + "-" + id;
    }

//------------------------------------------------------------------------------

    /**
     * Stores parameter-file text collected from {@code --KEYWORD} arguments.
     * @param parameterText lines in parameter-file syntax, or null
     */
    public void setInlineParameters(String parameterText)
    {
        if (parameterText == null)
        {
            inlineParameters = "";
        }
        else
        {
            inlineParameters = parameterText;
        }
    }

//------------------------------------------------------------------------------

    /**
     * Reads the parameter file, when one was given, and then the in-memory
     * command-line parameter text. The command-line text is opened as a
     * character stream and read by {@link RunTimeParameters#readParameters}.
     * Later lines replace earlier settings the same way a single parameter
     * file does when a keyword is repeated.
     * @param settings the parameter collection of this run
     * @throws DENOPTIMException when no settings were given or a line cannot
     * be interpreted
     */
    protected void readConfiguration(RunTimeParameters settings)
            throws DENOPTIMException
    {
        if (configFilePathName == null && !hasInlineParameters())
        {
            throw new DENOPTIMException(
                    "No configuration parameters provided.");
        }
        if (configFilePathName != null)
        {
            settings.readParameterFile(configFilePathName.getAbsolutePath());
        }
        if (hasInlineParameters())
        {
            settings.readParameters(new StringReader(inlineParameters));
        }
    }

//------------------------------------------------------------------------------

    private boolean hasInlineParameters()
    {
        return inlineParameters != null && !inlineParameters.isEmpty();
    }

//------------------------------------------------------------------------------

    private String describeConfigurationSource()
    {
        boolean file = configFilePathName != null;
        boolean inline = hasInlineParameters();
        if (file && inline)
        {
            return configFilePathName + " + command line";
        }
        if (file)
        {
            return configFilePathName.toString();
        }
        if (inline)
        {
            return "command line";
        }
        return "none";
    }
    
//------------------------------------------------------------------------------

    /**
     * This method redirects the callable functionality to an abstract method
     * (namely {@link ProgramTask#runProgram()}) to be specified by the 
     * implementations of this abstract class.
     */
    @Override
    public Object call()
    {	
    	StaticLogger.appLogger.log(Level.INFO, "Starting " + loggerIdentifier 
    	        + " (input="
    			+ describeConfigurationSource() + ", workSpace=" + workDir + ")");
		try
        {
            runProgram();
            StaticLogger.appLogger.log(Level.INFO, "Completed " 
                    + loggerIdentifier);
        } catch (Throwable t)
        {
            thrownExc = t;
            handleThrowable();
        }
		
    	if (notifyGlobalTaskManager)
    	{
    		StaticTaskManager.subtractDoneTask();
    	}
    	
		return null;
    }
    
//------------------------------------------------------------------------------
    
    /**
     * Method to handle any {@link Throwable} originated from the 
     * {@link #runProgram()} method. This method can be overwritten to alter the
     * behavior in case of specific needs.
     */
    protected void handleThrowable()
    {
        thrownExc.printStackTrace();
        printErrorToFile();
        stopLogger();
    }
    
//------------------------------------------------------------------------------
    
    /**
     * Stops the program-specific logger and releases the lock file on the 
     * logfile.
     */
    protected void stopLogger()
    {
        // The logger is garbage-collected once we leave this thread, but we 
        // must stop the file handler gracefully.
        Logger logger = Logger.getLogger(loggerIdentifier);
        for (Handler h : logger.getHandlers())
            h.close();
    }
    
//------------------------------------------------------------------------------
    
    /**
     * Method that can be called to create a text file with the error triggered 
     * by any {@link Throwable} that can be thrown by the execution of the 
     * program. The file names "ERROR" will be created in the working directory
     * specified to this {@link ProgramTask}.
     */
    public void printErrorToFile()
    {
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        thrownExc.printStackTrace(pw);
        String errFile = workDir + SEP + "ERROR";
        
        try {
            DenoptimIO.writeData(errFile, sw.toString(), false);
            StaticLogger.appLogger.log(Level.SEVERE, 
                    "ERROR occurred in " + loggerIdentifier + ". "
                    + "Details in "+errFile);
        } catch (DENOPTIMException e) {
            StaticLogger.appLogger.log(Level.SEVERE, 
                    "ERROR occurred in " + loggerIdentifier + ". Details are "
                            + "reported here since we could not write to file '"
                            + errFile + "'. ");
            thrownExc.printStackTrace();
        }
        FileUtils.addToRecentFiles(errFile, FileFormat.TXT);
    }
    
//------------------------------------------------------------------------------ 

    protected abstract void runProgram() throws Throwable;
    
//------------------------------------------------------------------------------

}
