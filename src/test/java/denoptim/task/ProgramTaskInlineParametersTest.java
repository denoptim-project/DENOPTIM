/*
 *   DENOPTIM
 *   Copyright (C) 2026 Marco Foscato <marco.foscato@uib.no>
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.File;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import denoptim.exception.DENOPTIMException;
import denoptim.io.DenoptimIO;
import denoptim.programs.RunTimeParameters;
import denoptim.programs.denovo.GAParameters;


/**
 * Command-line parameter text is read by the same path as a parameter file.
 */

public class ProgramTaskInlineParametersTest
{
    @TempDir
    File tempDir;

//------------------------------------------------------------------------------

    @Test
    public void testCommandLineOverridesFile() throws Exception
    {
        File params = new File(tempDir, "input.params");
        DenoptimIO.writeData(params.getAbsolutePath(),
                "GA-POPULATIONSIZE=5" + System.lineSeparator()
                + "GA-UIDFILEIN=from-file", false);

        Probe task = new Probe(params, tempDir);
        task.setInlineParameters("GA-POPULATIONSIZE=9");
        GAParameters settings = new GAParameters();
        task.load(settings);

        assertEquals(Integer.valueOf(9),
                settings.get(GAParameters.POPULATION_SIZE), "CLI overrides file");
        assertEquals("from-file", settings.get(GAParameters.UID_FILE_IN),
                "File setting kept");
    }

//------------------------------------------------------------------------------

    @Test
    public void testCommandLineOnly() throws Exception
    {
        String nasty = "VALUE possibly long and including nasty characters "
                + "8[*@%&#=\"";
        Probe task = new Probe(null, tempDir);
        task.setInlineParameters("GA-POPULATIONSIZE=12" + "\n"
                + "GA-UIDFILEIN=" + nasty + "\n"
                + "GA-WRITEPOPULATIONTOFILE");
        GAParameters settings = new GAParameters();
        task.load(settings);

        assertEquals(Integer.valueOf(12),
                settings.get(GAParameters.POPULATION_SIZE));
        assertEquals(nasty, settings.get(GAParameters.UID_FILE_IN));
        assertEquals(Boolean.TRUE, settings.get(GAParameters.WRITE_POP_ON_DISK));
    }

//------------------------------------------------------------------------------

    @Test
    public void testMissingConfiguration()
    {
        Probe task = new Probe(null, tempDir);
        assertThrows(DENOPTIMException.class,
                () -> task.load(new GAParameters()));
    }

//------------------------------------------------------------------------------

    private static final class Probe extends ProgramTask
    {
        Probe(File configFile, File workDir)
        {
            super(configFile, workDir);
        }

        @Override
        protected void runProgram()
        {
        }

        void load(RunTimeParameters settings) throws DENOPTIMException
        {
            readConfiguration(settings);
        }
    }

//------------------------------------------------------------------------------

}
