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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.StringReader;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import denoptim.exception.DENOPTIMException;
import denoptim.graph.rings.RingClosureParameters;
import denoptim.io.DenoptimIO;
import denoptim.logging.Version;
import denoptim.main.Main.RunType;
import denoptim.programs.RunTimeParameters.ParametersType;
import denoptim.programs.denovo.GAParameters;


public class MainTest
{
    private final String SEP = System.getProperty("file.separator");

    @TempDir
    File tempDir;
    
//------------------------------------------------------------------------------

    @Test
    public void testDefineProgramBehavior() throws Exception 
    {
        assertTrue(this.tempDir.isDirectory(),"Should be a directory");
        String inputPathName = tempDir.getAbsolutePath() + SEP + "input.par";
        DenoptimIO.writeData(inputPathName, 
                ParametersType.GA_PARAMS.getKeywordRoot(), false);
        String inputPathName2 = tempDir.getAbsolutePath() + SEP + "input2.par";
        DenoptimIO.writeData(inputPathName2, 
                ParametersType.GA_PARAMS.getKeywordRoot(), false);

        //
        // Simplest call (launch GUI)
        //
        Behavior b = Main.defineProgramBehavior(new String[] {});
        assertEquals(0, b.exitStatus, "Exit status");
        assertEquals(RunType.GUI, b.runType, "Type of run");
        
        //
        // Single argument call with no further program run.
        //
        b = Main.defineProgramBehavior(new String[] {
                "-"+CLIOptions.help.getOpt() });
        assertEquals(0, b.exitStatus, "Exit status");
        assertTrue(b.helpMsg.contains("usage:"), "Help Msg");
        b = Main.defineProgramBehavior(new String[] {
                "--"+CLIOptions.version.getLongOpt() });
        assertEquals(0, b.exitStatus, "Exit status");
        assertTrue(b.helpMsg.startsWith(Version.VERSION), "Version msg");
        
        //
        // Testing the request for a specific type of run
        //
        b = Main.defineProgramBehavior(new String[] {
                "-"+CLIOptions.run.getOpt(), "GA", inputPathName});
        assertEquals(0, b.exitStatus, "Exit status");
        assertEquals(RunType.GA, b.runType, "Type of run");
        assertTrue(b.cmd.getArgList().contains(inputPathName),"Input file");

        b = Main.defineProgramBehavior(new String[] {
                "-"+CLIOptions.run.getOpt(), "gA", inputPathName});
        assertEquals(0, b.exitStatus, "Exit status");
        assertEquals(RunType.GA, b.runType, "Type of run");
        
        b = Main.defineProgramBehavior(new String[] { 
                "-"+CLIOptions.run.getOpt(), "GUI"});
        assertEquals(1, b.exitStatus, "Exit status");
        assertTrue(b.errorMsg.contains("not enabled from CLI"), "Error Msg");
        
        
        b = Main.defineProgramBehavior(new String[] {inputPathName, 
                "-"+CLIOptions.run.getOpt(), "FSE"});
        assertEquals(0, b.exitStatus, "Exit status");
        assertEquals(RunType.FSE, b.runType, "Type of run");
        assertTrue(b.cmd.getArgList().contains(inputPathName),"Input file");
        
        //
        // Testing the request for a specific type of run (wrong request)
        //
        b = Main.defineProgramBehavior(new String[] {
                "-"+CLIOptions.run.getOpt(), "GAG", inputPathName});
        assertEquals(1, b.exitStatus, "Exit status");
        assertTrue(b.errorMsg.contains(CLIOptions.run.getLongOpt() + " option"),
                "Illegal run type");
        
        //
        // Test unrecognized launcher options. --KEYWORD is a parameter line.
        //
        b = Main.defineProgramBehavior(new String[] {inputPathName, 
                "-"+CLIOptions.run.getOpt(), "FSE", "-z"});
        assertEquals(1, b.exitStatus, "Exit status");
        assertTrue(b.helpMsg.contains("usage:"), "Help Msg");
        assertTrue(b.errorMsg.contains("Unrecognized option"), "Error Msg");

        b = Main.defineProgramBehavior(new String[] {inputPathName,
                "-"+CLIOptions.run.getOpt(), "FSE", "--something"});
        assertEquals(0, b.exitStatus, "Exit status");
        assertEquals("SOMETHING", b.inlineParameters, "Flag line");
        
        //
        // Test non-existing input file
        //
        b = Main.defineProgramBehavior(new String[] {inputPathName+"_missing"});
        assertEquals(1, b.exitStatus, "Exit status");
        assertTrue(b.errorMsg.contains("not found"), "Error Msg");
        
        b = Main.defineProgramBehavior(new String[] {inputPathName+"_missing"});
        assertEquals(1, b.exitStatus, "Exit status");
        assertTrue(b.errorMsg.contains("not found"), "Error Msg");
        
        //
        //Test multiple input files
        //
        b = Main.defineProgramBehavior(new String[] {inputPathName,
                inputPathName2});
        assertEquals(0, b.exitStatus, "Exit status");
        assertEquals(RunType.GUI, b.runType, "Type of run");
        assertTrue(b.cmd.getArgList().contains(inputPathName),"Input file");
        assertTrue(b.cmd.getArgList().contains(inputPathName2),"Input file");

    }

//------------------------------------------------------------------------------

    @Test
    public void testCommandLineParametersMatchParameterFile() throws Exception
    {
        String inputPathName = tempDir.getAbsolutePath() + SEP + "input.par";
        DenoptimIO.writeData(inputPathName,
                ParametersType.GA_PARAMS.getKeywordRoot(), false);
        String nasty = "VALUE possibly long and including nasty characters "
                + "8[*@%&#=\"";
        String smarts = "C1[C,O]CC[C,O]1";
        String[] args = new String[] {
                "-r", "GA",
                "--GA-POPULATIONSIZE", "12",
                "--GA-UIDFILEIN", nasty,
                "--GA-WRITEPOPULATIONTOFILE",
                "--RC-CLOSERINGS",
                "--RC-CLOSABLERINGSMARTS", smarts,
                "--RC-CLOSABLERINGSMARTS=C1[C,O]CCC[C,O]1",
                "--GA-POPULATIONSIZE", "-3"
        };

        Behavior b = Main.defineProgramBehavior(args);
        assertEquals(0, b.exitStatus, "Exit status");
        assertEquals(RunType.GA, b.runType, "Type of run");
        assertTrue(b.cmd.getArgList().isEmpty(), "No parameter file");
        assertNull(Main.configurationProblem(b), "CLI settings are enough");
        assertEquals("GA-POPULATIONSIZE=12" + "\n"
                + "GA-UIDFILEIN=" + nasty + "\n"
                + "GA-WRITEPOPULATIONTOFILE" + "\n"
                + "RC-CLOSERINGS" + "\n"
                + "RC-CLOSABLERINGSMARTS=" + smarts + "\n"
                + "RC-CLOSABLERINGSMARTS=C1[C,O]CCC[C,O]1" + "\n"
                + "GA-POPULATIONSIZE=-3",
                b.inlineParameters, "Parameter text");

        String path = tempDir.getAbsolutePath() + SEP + "from-cli.params";
        DenoptimIO.writeData(path, b.inlineParameters, false);
        GAParameters fromFile = new GAParameters();
        fromFile.readParameterFile(path);
        GAParameters fromCli = new GAParameters();
        fromCli.readParameters(new StringReader(b.inlineParameters));

        assertEquals(fromFile.get(GAParameters.POPULATION_SIZE),
                fromCli.get(GAParameters.POPULATION_SIZE), "Population");
        assertEquals(Integer.valueOf(-3),
                fromCli.get(GAParameters.POPULATION_SIZE), "Last population");
        assertEquals(nasty, fromCli.get(GAParameters.UID_FILE_IN), "Nasty value");
        assertEquals(Boolean.TRUE, fromCli.get(GAParameters.WRITE_POP_ON_DISK),
                "Flag");
        assertEquals(Boolean.TRUE, fromCli.getParameter(ParametersType.RC_PARAMS,
                RingClosureParameters.CLOSE_RINGS), "Ring flag");
        assertEquals(fromFile.getParameter(ParametersType.RC_PARAMS,
                RingClosureParameters.CLOSABLE_RING_SMARTS),
                fromCli.getParameter(ParametersType.RC_PARAMS,
                        RingClosureParameters.CLOSABLE_RING_SMARTS),
                "Repeated keyword");

        b = Main.defineProgramBehavior(new String[] {
                "--GA-POPULATIONSIZE", "3"});
        assertEquals(1, b.exitStatus, "Exit status");
        assertTrue(b.errorMsg.contains("-r/--run"), "Requires run type");

        b = Main.defineProgramBehavior(new String[] {"-r", "GA"});
        assertEquals(0, b.exitStatus, "Exit status");
        String problem = Main.configurationProblem(b);
        assertTrue(problem.contains("input.params"), "Needs settings");
        assertTrue(problem.contains("--KEYWORD"), "Mentions keywords");

        b = Main.defineProgramBehavior(new String[] {
                "-h", "--GA-POPULATIONSIZE", "1"});
        assertEquals(0, b.exitStatus, "Exit status");
        assertTrue(b.helpMsg.contains("--KEYWORD"), "Help mentions keywords");

        b = Main.defineProgramBehavior(new String[] {
                inputPathName, "--r", "GA", "--GA-VERBOSITY", "2"});
        assertEquals(0, b.exitStatus, "Exit status");
        assertEquals(RunType.GA, b.runType, "Partial --run");
        assertEquals("GA-VERBOSITY=2", b.inlineParameters, "Verbosity keyword");
        assertTrue(b.cmd.getArgList().contains(inputPathName), "File kept");

        b = Main.defineProgramBehavior(new String[] {
                "-r", "GA", "--GA-WRITEPOPULATIONTOFILE", "--", inputPathName});
        assertEquals(0, b.exitStatus, "Exit status");
        assertEquals("GA-WRITEPOPULATIONTOFILE", b.inlineParameters, "Flag");
        assertTrue(b.cmd.getArgList().contains(inputPathName),
                "File after --");

        b = Main.defineProgramBehavior(new String[] {
                "-r", "GA",
                "--rc-closerings",
                "--ga-populationsize", "7",
                "--Ga-UidFileIn", "MyFile.TXT"});
        assertEquals(0, b.exitStatus, "Exit status");
        assertEquals("RC-CLOSERINGS" + "\n"
                + "GA-POPULATIONSIZE=7" + "\n"
                + "GA-UIDFILEIN=MyFile.TXT",
                b.inlineParameters, "Keywords folded to upper case");
        GAParameters folded = new GAParameters();
        folded.readParameters(new StringReader(b.inlineParameters));
        assertEquals(Integer.valueOf(7), folded.get(GAParameters.POPULATION_SIZE),
                "Lower-case keyword");
        assertEquals("MyFile.TXT", folded.get(GAParameters.UID_FILE_IN),
                "Value keeps its case");
        assertEquals(Boolean.TRUE, folded.getParameter(ParametersType.RC_PARAMS,
                RingClosureParameters.CLOSE_RINGS), "Lower-case flag");

        GAParameters badKey = new GAParameters();
        DENOPTIMException error = assertThrows(DENOPTIMException.class,
                () -> badKey.readParameters(new StringReader(
                        "GA-POPULATIONSIZ=3")));
        assertTrue(error.getMessage().contains("not a known"), "Unknown keyword");
    }

//------------------------------------------------------------------------------

    @Test
    public void testRunTypeReadFromParameterFile() throws Exception
    {
        String gaOnly = tempDir.getAbsolutePath() + SEP + "ga-only.params";
        DenoptimIO.writeData(gaOnly, "GA-POPULATIONSIZE=4" + System.lineSeparator()
                + "FS-scaffoldLibFile=scaff.sdf", false);
        String geneOps = tempDir.getAbsolutePath() + SEP + "geneops.params";
        DenoptimIO.writeData(geneOps, "GENOPS-OP=MUTATION" + System.lineSeparator()
                + "GA-randomSeed=1", false);
        String molToGraph = tempDir.getAbsolutePath() + SEP + "m2g.params";
        DenoptimIO.writeData(molToGraph, "M2G-INPUTFILE=mol.sdf" + System.lineSeparator()
                + "FRG-VERBOSITY=1", false);
        String noRunType = tempDir.getAbsolutePath() + SEP + "space-only.params";
        DenoptimIO.writeData(noRunType, "FS-scaffoldLibFile=scaff.sdf" + System.lineSeparator()
                + "RC-CLOSERINGS", false);

        Behavior b = Main.defineProgramBehavior(new String[] {"-r", gaOnly});
        assertEquals(0, b.exitStatus, "Exit status");
        assertEquals(RunType.GA, b.runType, "Run type from GA- keyword");
        assertEquals(gaOnly, b.runOptionFile, "File given to -r");
        assertTrue(b.inputPathnames().contains(gaOnly), "File is the input");
        assertNull(Main.configurationProblem(b), "The file supplies the settings");

        b = Main.defineProgramBehavior(new String[] {"-r", geneOps,
                "--GA-VERBOSITY", "2"});
        assertEquals(0, b.exitStatus, "Exit status");
        assertEquals(RunType.GO, b.runType,
                "GENOPS- wins over a GA- setting in the same file");
        assertEquals("GA-VERBOSITY=2", b.inlineParameters, "CLI keyword kept");

        b = Main.defineProgramBehavior(new String[] {"-r", molToGraph});
        assertEquals(0, b.exitStatus, "Exit status");
        assertEquals(RunType.M2G, b.runType, "M2G- wins over FRG-");

        b = Main.defineProgramBehavior(new String[] {"-r", "GA", gaOnly});
        assertEquals(0, b.exitStatus, "Exit status");
        assertEquals(RunType.GA, b.runType, "Explicit run type");
        assertNull(b.runOptionFile, "-r value is the run type");
        assertTrue(b.cmd.getArgList().contains(gaOnly), "File stays positional");

        b = Main.defineProgramBehavior(new String[] {"-r", noRunType});
        assertEquals(1, b.exitStatus, "Exit status");
        assertTrue(b.errorMsg.contains("No run type found"), "Missing run type");

        b = Main.defineProgramBehavior(new String[] {"-h"});
        String help = b.helpMsg.replaceAll("\\s+", " ");
        assertTrue(help.contains("denoptim -r input.params"),
                "Help shows a file as the -r value");
    }
}
