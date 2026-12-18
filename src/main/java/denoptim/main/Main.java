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

package denoptim.main;

import java.awt.EventQueue;
import java.io.File;
import java.io.IOException;
import java.io.StringWriter;
import java.lang.reflect.Constructor;
import java.util.List;
import java.util.concurrent.ExecutionException;

import org.apache.commons.cli.CommandLine;
import org.apache.commons.cli.CommandLineParser;
import org.apache.commons.cli.DefaultParser;
import org.apache.commons.cli.ParseException;
import org.apache.commons.cli.help.HelpFormatter;
import org.apache.commons.cli.help.TextHelpAppendable;

import denoptim.constants.DENOPTIMConstants;
import denoptim.exception.ExceptionUtils;
import denoptim.files.FileFormat;
import denoptim.files.FileUtils;
import denoptim.gui.GUI;
import denoptim.integration.python.Py4JGetawayServer;
import denoptim.logging.Version;
import denoptim.programs.combinatorial.FragSpaceExplorer;
import denoptim.programs.denovo.GARunner;
import denoptim.programs.fitnessevaluator.FitnessRunner;
import denoptim.programs.fragmenter.Fragmenter;
import denoptim.programs.genetweeker.GeneOpsRunner;
import denoptim.programs.grapheditor.GraphEditor;
import denoptim.programs.graphlisthandler.GraphListsHandler;
import denoptim.programs.isomorphism.Isomorphism;
import denoptim.programs.mol2graph.Mol2Graph;
import denoptim.programs.moldecularmodelbuilder.MolecularModelBuilder;
import denoptim.task.ProgramTask;
import denoptim.task.StaticTaskManager;

/**
 * Entry point of any kind of run of the DENOPTIM program.
 */
public class Main
{
    /**
     * Types of runs that can be requested to the DENOPTIM Main class.
     */
    public static enum RunType {
        /**
         * Launch the graphical user interface {@link denoptim.gui.GUI}
         */
        GUI, 
        
        /**
         * Run the genetic algorithm with GA run
         */
        GA, 
        
        /**
         * Run a combinatorial generation of candidates with 
         * {@link FragSpaceExplorer}.
         */
        FSE, 
        
        /**
         * stand-alone fitness evaluation
         */
        FIT,
        
        /**
         * Run the stand-alone conversion of graph into a three-dimensional 
         * molecular model
         */
        B3D,
        
        /**
         * Only prints help or version and close program.
         */
        DRY,
        
        /**
         * Run a stand-alone genetic operation
         */
        GO,
        
        /**
         * Run a stand-alone graph editing task
         */
        GE,
        
        /**
         * Run a stand-alone test for graph isomorphism
         */
        GI,
        
        /**
         * Run a comparison of lists of graphs.
         */
        CLG,
        
        /**
         * Run a fragmentation task
         */
        FRG,
        
        /**
         * Run a conversion of molecules to graphs
         */
        M2G,
        
        /**
         * Starts a listener to Python;
         */
        PY4J;
        
        // NB: to define a new run type: 
        //  1) add the enum alternative. The order is somewhat related to the
        //     importance (i.e., common use) of a run type.
        //  2) set the value of "description" in the static block below
        //  3) set the value of "isCLIEnabled" in the static block below
        //  4) set the value of "needsInputFile" in the static block below
        //  5) set the value of "programTaskImpl" in the static block below
        //  6) consider whether a new parameter file format should be added
        //     in FileFormats.
        
        /**
         * The implementation of {@link ProgramTask} capable of this run type.
         */
        private Class<?> programTaskImpl;
        
        /**
         * A short description of the run type.
         */
        private String description = "";
        
        /**
         * Flag indicating if this run type can be called from CLI.
         */
        private boolean isCLIEnabled = true;
        
        /**
         * Flag indicating if this run type needs any input file when called
         * from CLI.
         */
        private boolean needsInputFile = false;
        
        static {
            DRY.description = "Dry run";
            FSE.description = "Combinatorial Fragment Space Exploration";
            FIT.description = "Stand-alone FITness evaluation";
            GA.description = "Genetic Algorithm";
            GE.description = "Stand-alone Graph Editing task";
            GI.description = "Stand-alone Graph Isomorphism analysis";
            GO.description = "Stand-alone Genetic Operation";
            GUI.description = "Graphycal User Interface";
            CLG.description = "Comparison of Lists of Graphs";
            B3D.description = "Stand-alone build a 3D molecular model from a "
                    + "graph";
            FRG.description = "Fragmentation and managment of fragments";
            M2G.description = "Convert Molecules to Graphs.";
            PY4J.description = "Starts a server listening to Python";
            
            DRY.isCLIEnabled = false;
            FSE.isCLIEnabled = true;
            FIT.isCLIEnabled = true;
            GA.isCLIEnabled = true;
            GE.isCLIEnabled = true;
            GI.isCLIEnabled = true;
            GO.isCLIEnabled = true;
            GUI.isCLIEnabled = false;
            CLG.isCLIEnabled = true;
            B3D.isCLIEnabled = true;
            FRG.isCLIEnabled = true;
            M2G.isCLIEnabled = true;
            PY4J.isCLIEnabled = true;
            
            DRY.needsInputFile = false;
            FSE.needsInputFile = true;
            FIT.needsInputFile = true;
            GA.needsInputFile = true;
            GE.needsInputFile = true;
            GI.needsInputFile = true;
            GO.needsInputFile = true;
            GUI.needsInputFile = false;
            CLG.needsInputFile = true;
            B3D.needsInputFile = true;
            FRG.needsInputFile = true;
            M2G.needsInputFile = true;
            PY4J.needsInputFile = false;
            
            DRY.programTaskImpl = null;
            FSE.programTaskImpl = FragSpaceExplorer.class;
            FIT.programTaskImpl = FitnessRunner.class;
            GA.programTaskImpl = GARunner.class;
            GE.programTaskImpl = GraphEditor.class;
            GI.programTaskImpl = Isomorphism.class;
            GO.programTaskImpl = GeneOpsRunner.class;
            GUI.programTaskImpl = GUI.class;
            CLG.programTaskImpl = GraphListsHandler.class;
            B3D.programTaskImpl = MolecularModelBuilder.class;
            FRG.programTaskImpl = Fragmenter.class;
            M2G.programTaskImpl = Mol2Graph.class;
            PY4J.programTaskImpl = null;
        }

        /**
         * Returns the class that implements the program with this type of run.
         * @return the class that implements the program with this type of run.
         */
        public Class<?> getProgramTaskImpl()
        {
            return programTaskImpl;
        }
        
        /**
         * Returns a string that contains a textual list (e.g., "A, B, and C")
         * of the possible types that can be requested by a user.
         * @return a textual list (e.g., "A, B, and C").
         */
        public static String getRunTypesForUser()
        {
            String s = "";
            String separator = DENOPTIMConstants.EOL;
            String last = ""; //in case the last entry should use " and "
            for (int i=0; i<RunType.values().length; i++)
            {
                RunType rt = RunType.values()[i];
                if (!rt.isCLIEnabled)
                    continue; //This run type should not be visible by the user
                if (i>0 && i < RunType.values().length-2)
                    s = s + " '" + rt.toString() + "' for "+rt.description+ ",";
                else if (i==0)
                    s = "'" + rt.toString() + "' for "+rt.description+",";
                else
                    s = s + last+"'"+rt.toString()+"' for "+rt.description+".";
                s = s + separator;
            }
            return s;
        }

        /**
         * Returns <code>true</code> if this run type can be requested from the 
         * CLI.
         * @return <code>true</code> if this run type can be requested from the 
         * CLI.
         */
        boolean isCLIEnabled()
        {
            return isCLIEnabled;
        }
        
        /**
         * Returns <code>true</code> if this run type needs an input file when
         * requested from CLI.
         * @return <code>true</code> if this run type needs an input file when
         * requested from CLI.
         */
        boolean needsInputFile()
        {
            return needsInputFile;
        }
    };
    
//------------------------------------------------------------------------------
    
    /**
     * Launches the appropriate program according to the arguments given. Use
     * "-h" to print usage instructions.
     * @param args the list of arguments.
     */
    
    public static void main(String[] args)
    {
        // First, we try to understand what the user wants to do.
        Behavior behavior = defineProgramBehavior(args);
        
        // In case of inconsistent requests, we report the error and stop
        if (behavior.exitStatus!=0)
            reportError(behavior);
        
        // Deal with simple requests for information
        if (RunType.DRY.equals(behavior.runType))
        {
            System.out.println(behavior.helpMsg);
            System.exit(0);
        }
        
        // Deal with deamon/server launches
        if (RunType.PY4J.equals(behavior.runType))
        {
            try
            {
                Py4JGetawayServer.launch();
            } catch (Throwable e)
            {
                e.printStackTrace();
                reportError("Could not start J2PyServer. Hint on problem: " 
                        + e.getMessage(), 1);
            }
            return;
        }
        
        List<String> inputFiles = behavior.inputPathnames();
        
        // We instantiate also the task manager, even if it might not be used.
        // This is to pre-start the tasks and get a more reliable queue status
        // at any given time after this point.
        StaticTaskManager.getInstance();
        
        // Now, we deal with proper program runs
        if (ProgramTask.class.isAssignableFrom(
                behavior.runType.getProgramTaskImpl()))
        {
            String problem = configurationProblem(behavior);
            if (problem != null)
            {
                reportError(problem, 1);
            }
            File inpFile = null;
            File wDir = null;
            if (inputFiles.size()==1)
            {
                inpFile = new File(inputFiles.get(0));
                wDir = inpFile.getParentFile();
                if (wDir==null)
                {
                    wDir = new File(System.getProperty("user.dir"));
                }
            }
            else if (hasInlineParameters(behavior))
            {
                wDir = new File(System.getProperty("user.dir"));
            }
            runProgramTask(behavior.runType.getProgramTaskImpl(), inpFile, wDir,
                    behavior.inlineParameters);
            terminate();
        } else if (RunType.GUI.equals(behavior.runType)) {
            EventQueue.invokeLater(new GUI(behavior.cmd));
        } else {
            reportError("You requested a run of type '" + behavior.runType 
                    + "', but I found no such implementation. "
                    + "Please, report this to the authors.", 1);
        }
    }

//------------------------------------------------------------------------------
    
    /**
     * Creates a task for the given class.
     * @param taskClass
     * @param inputFile
     * @param workDir
     * @throws SecurityException 
     * @throws NoSuchMethodException 
     */
    private static void runProgramTask(Class<?> taskClass, File inputFile,
            File workDir, String inlineParameters)
    {
        if (!ProgramTask.class.isAssignableFrom(taskClass))
        {
            reportError("Attempt to create a program task for class '" 
                    + taskClass.getSimpleName() + "', but such class is not a "
                    + "extension of '" + ProgramTask.class.getSimpleName() 
                    + "'.", 1);
        }

        ProgramTask task = null;
        try
        {
            Constructor<?> taskBuilder = taskClass.getConstructor(File.class,
                    File.class);
            task = (ProgramTask) taskBuilder.newInstance(inputFile,workDir);
            task.setInlineParameters(inlineParameters);
        } catch (Exception e)
        {
            reportError("Could not create a program task for " 
                    + taskClass.getSimpleName() + DENOPTIMConstants.EOL
                    + ". Details: " + DENOPTIMConstants.EOL
                    + ExceptionUtils.getStackTraceAsString(e), 1);
        }
        
        try
        {
            StaticTaskManager.submitAndWait(task);
        } catch (InterruptedException e)
        {
            e.printStackTrace();
        } catch (ExecutionException e)
        {
            e.printStackTrace();
        }
    }

//------------------------------------------------------------------------------
    
    /**
     * Checks the file exists and format is recognized.
     * @param file file to check.
     * @param behavior this is where we write error messages.
     */
    private static Behavior ensureFileExistsAndIsReadable(File file, 
            Behavior behavior)
    {
        if (!file.exists())
        {
            return new Behavior(behavior.runType, behavior.cmd, 1, null,
                    "File '"+ file.getAbsolutePath() +"' not found.");
        }
        FileFormat format = FileFormat.UNRECOGNIZED;
        try {
            format = FileUtils.detectFileFormat(file);
        } catch (Throwable t) {
            // Ignore: if anything goes wrong, will still get UNRECOGNIZED which
            // triggers the error.
        }
        if (FileFormat.UNRECOGNIZED.equals(format))
        {
            return new Behavior(behavior.runType, behavior.cmd, 1, null,
                    "Could not open file '" + file.getAbsolutePath() 
                    + "' because its format is not recognized.");
        }
        return behavior;
    }

//------------------------------------------------------------------------------
    
    /**
     * Does the processing of the application arguments and decides what the
     * program should do. Note that this method already checks if the pathname
     * given for the {@link CLIOptions#input} option is valid.
     * @param args the arguments to process
     * @return the behavior of the program as inferred from the given arguments.
     */
    protected static Behavior defineProgramBehavior(String[] args)
    {   
        InlineParameterStream inline = InlineParameterStream.from(args);
        CommandLineParser parser = new DefaultParser();
        CommandLine cmd = null;
        
        try {
            cmd = parser.parse(CLIOptions.getInstance(), inline.launcherArgs);
        } catch (ParseException e) {
            String helpMsg = getHelpString();
            String errMsg = "Unable to parse command-line arguments. "
                    + "Please, check your input! " + DENOPTIMConstants.EOL
                    + "Details: " + e.getMessage();
            return new Behavior(null, null, 1, helpMsg, errMsg);
        }
        
        if (cmd.hasOption(CLIOptions.help))
        {
            String helpMsg = getHelpString();
            return new Behavior(RunType.DRY, null, 0, helpMsg, null);
        }
        
        if (cmd.hasOption(CLIOptions.version))
        {
            return new Behavior(RunType.DRY, null, 0, Version.VERSION, null);
        }

        if (!inline.text.isEmpty() && !cmd.hasOption(CLIOptions.run))
        {
            return new Behavior(null, null, 1, null,
                    "Command-line parameters (--KEYWORD) require the "
                    + "-r/--run option.");
        }
        
        Behavior result = null;
        if (cmd.getOptions().length==0)
            result = new Behavior(RunType.GUI, cmd, 0, null, null);
        else {
            if (cmd.hasOption(CLIOptions.run))
            {
                String rts = cmd.getOptionValue(CLIOptions.run).toString();
                File runOptionFile = new File(rts);
                if (runOptionFile.isFile())
                {
                    RunType rt = null;
                    try
                    {
                        rt = runTypeInParameterFile(runOptionFile);
                    } catch (IOException e)
                    {
                        return new Behavior(null, null, 1, null,
                                "Could not read parameter file '"
                                + runOptionFile.getAbsolutePath() + "'.");
                    }
                    if (rt == null)
                    {
                        return new Behavior(null, null, 1, null,
                                "No run type found in parameter file '"
                                + runOptionFile.getAbsolutePath()
                                + "'. The file needs a keyword that identifies "
                                + "the task, for example GA-, FSE-, GENOPS-, "
                                + "GRAPHEDIT-, ISOMORPHISM-, GRAPHLISTS-, FR-, "
                                + "FRG-, M2G-, or 3DB-.");
                    }
                    if (!rt.isCLIEnabled())
                    {
                        return new Behavior(null, null, 1, null,
                                "RunType '"+rt+"' is not enabled from CLI. "
                                + "Please, contacts the developers.");
                    }
                    result = new Behavior(rt, cmd);
                    result.runOptionFile = rts;
                }
                else
                {
                    RunType rt = null;
                    try
                    {
                        rt = RunType.valueOf(rts.toUpperCase());
                    } catch (Exception e)
                    {
                        String errMsg = "Unacceptable value for "
                                + CLIOptions.run.getLongOpt() + " option: "
                                + "'" + rts + "'. Please, modify "
                                + "your command. ";
                        return new Behavior(null, null, 1, null, errMsg);
                    }

                    if (rt.isCLIEnabled())
                    {
                        result = new Behavior(rt, cmd);
                    } else {
                        result = new Behavior(null, null, 1, null,
                                "RunType '"+rt+"' is not enabled from CLI. "
                                + "Please, contacts the developers.");
                    }
                }
            } else {
                reportError("Command line has no " + CLIOptions.run + " option, "
                        + "but more than zero options. Please, contact the "
                        + "developers.", 1);
            }
        }

        if (result != null)
        {
            result.inlineParameters = inline.text;
        }

        List<String> inputFiles = cmd.getArgList();
        for (String pathname : inputFiles)
            result = ensureFileExistsAndIsReadable(new File(pathname), result);
        
        return result;
    }

//------------------------------------------------------------------------------

    /**
     * Reads a parameter file and returns the run type identified by its
     * keywords. The same priority as {@link FileUtils#detectKindOfParameterFile}
     * applies, so a file that sets both {@code GENOPS-} and {@code GA-} is a
     * genetic-operation run.
     * @param file an existing parameter file
     * @return the run type, or {@code null} when the file names none
     * @throws IOException when the file cannot be read
     */
    private static RunType runTypeInParameterFile(File file) throws IOException
    {
        FileFormat format = FileUtils.detectKindOfParameterFile(
                file.getAbsolutePath());
        if (format == null)
        {
            return null;
        }
        switch (format)
        {
            case GA_PARAM:
                return RunType.GA;
            case FSE_PARAM:
                return RunType.FSE;
            case FR_PARAM:
                return RunType.FIT;
            case GO_PARAM:
                return RunType.GO;
            case GE_PARAM:
                return RunType.GE;
            case GI_PARAM:
                return RunType.GI;
            case CLG_PARAM:
                return RunType.CLG;
            case B3D_PARAM:
                return RunType.B3D;
            case FRG_PARAM:
                return RunType.FRG;
            case M2G_PARAM:
                return RunType.M2G;
            default:
                return null;
        }
    }

//------------------------------------------------------------------------------

    /**
     * Reports why a program run cannot start from this behavior, or
     * {@code null} when the arguments are enough. A parameter file or
     * {@code --KEYWORD} arguments satisfy a run that needs configuration.
     * Applies only to {@link ProgramTask} runs.
     * @param behavior the behavior inferred from the command line
     * @return the error text, or {@code null} when the run can start
     */
    protected static String configurationProblem(Behavior behavior)
    {
        if (behavior == null || behavior.cmd == null || behavior.runType == null
                || behavior.runType.getProgramTaskImpl() == null
                || !ProgramTask.class.isAssignableFrom(
                        behavior.runType.getProgramTaskImpl()))
        {
            return null;
        }
        List<String> inputFiles = behavior.inputPathnames();
        if (inputFiles.size() > 1)
        {
            return "Only one input file allowed when requesting run "
                    + behavior.runType + ". Found " + inputFiles.size()
                    + " files: " + inputFiles;
        }
        if (behavior.runType.needsInputFile() && inputFiles.isEmpty()
                && !hasInlineParameters(behavior))
        {
            return "Need an input parameter file (for example, input.params) "
                    + "or --KEYWORD arguments when requesting run "
                    + behavior.runType + ".";
        }
        return null;
    }

//------------------------------------------------------------------------------

    private static boolean hasInlineParameters(Behavior behavior)
    {
        return behavior.inlineParameters != null
                && !behavior.inlineParameters.isEmpty();
    }
    
//------------------------------------------------------------------------------
    
    /**
     * Prints the help message on a string.
     * @return the string ready to be printed.
     */
    private static String getHelpString()
    {
        StringWriter out = new StringWriter();
        TextHelpAppendable appendable = new TextHelpAppendable(out);
        appendable.setMaxWidth(80);
        appendable.setLeftPad(1);
        // A wrapped line that fills the width is printed without this indent,
        // so a non-zero indent makes the left margin jump from line to line.
        appendable.setIndent(0);
        HelpFormatter formatter = HelpFormatter.builder()
                .setShowSince(false)
                .setHelpAppendable(appendable)
                .get();
        try
        {
            formatter.printHelp("denoptim [input_file]", "",
                    CLIOptions.getInstance(),
                    DENOPTIMConstants.EOL +
                    "Run without arguments to launch the graphical user "
                    + "interface (GUI) without opening any file." + DENOPTIMConstants.EOL
                    + "With -r, settings come from a parameter file "
                    + "(for example, input.params), from --KEYWORD arguments, "
                    + "or from both. -r accepts a run type (denoptim -r GA "
                    + "input.params) or a parameter file (denoptim -r "
                    + "input.params). When the value is a file, the run type is "
                    + "read from the keywords in that file. Each --KEYWORD is "
                    + "one parameter-file line. "
                    + "--KEYWORD VALUE and --KEYWORD=VALUE become KEYWORD=VALUE. "
                    + "VALUE is one argument and can contain spaces and any "
                    + "characters. Command-line lines are read after the file, "
                    + "by the same parser. Put the parameter file before "
                    + "--KEYWORD arguments, or after -- ." + DENOPTIMConstants.EOL
                    + "Example: "  
                    + DENOPTIMConstants.EOL 
                    + "\u00A0" + DENOPTIMConstants.EOL
                    + "denoptim -r GA --GA-PopulationSize 20 "
                    + " --FP-Source \"score.sh\"", true);
        }
        catch (IOException e)
        {
            throw new IllegalStateException("Could not format the help message.", e);
        }
        return out.toString();
    }
    
//------------------------------------------------------------------------------

    /**
     * Prints an error message on standard output and then stops the Virtual 
     * Machine with an exit code.
     * @param msg the message explaining the type of error. This string will be
     * printed after "ERROR! ". 
     * @param exitCode the exit code for the virtual machine.
     */
    private static void reportError(String msg, int exitCode)
    {
        System.out.println(DENOPTIMConstants.EOL
                + "ERROR! " + msg 
                + DENOPTIMConstants.EOL);
        System.exit(exitCode);
    }
    
//------------------------------------------------------------------------------
    
    /**
     * Prints an error message on standard output, possibly after the help
     * message, and then stops the Virtual Machine with an exit code.
     */
    private static void reportError(Behavior behavior)
    {
        if (behavior.helpMsg!=null)
            System.out.println(behavior.helpMsg);
        reportError(behavior.errorMsg, behavior.exitStatus);
    }
    
//------------------------------------------------------------------------------
    
    /**
     * Stops services and halts the Virtual Machine.
     */
    private static void terminate()
    {
        try {
            StaticTaskManager.stopAll();
        } catch (Exception e) {
            e.printStackTrace();
            System.out.println("StaticTaskManager had problems stopping. "
                    + "Forcing termination.");
        }
        Runtime.getRuntime().halt(0);
    }
    
//------------------------------------------------------------------------------

}
