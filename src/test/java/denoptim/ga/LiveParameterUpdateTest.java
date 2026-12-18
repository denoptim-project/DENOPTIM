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

package denoptim.ga;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import javax.vecmath.Point3d;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openscience.cdk.Atom;

import denoptim.fragspace.FragmentSpace;
import denoptim.graph.APClass;
import denoptim.graph.Fragment;
import denoptim.graph.Vertex;
import denoptim.io.DenoptimIO;
import denoptim.programs.RunTimeParameters.ParametersType;
import denoptim.programs.denovo.GAParameters;
import denoptim.programs.fragmenter.FragmenterParameters;


/**
 * Unit tests for parameter changes requested while a GA is running.
 *
 * @author Marco Foscato
 */
public class LiveParameterUpdateTest
{
    @TempDir
    File tempDir;

//------------------------------------------------------------------------------

    @Test
    public void testInlineKeywordAndIgnoredKeywords() throws Exception
    {
        GAParameters settings = new GAParameters();
        String dataDir = settings.getDataDirectory();
        boolean sortDecreasing = settings.isSortOrderDecreasing();
        denoptim.fitness.FitnessParameters fitness = settings.getParameters(
                ParametersType.FIT_PARAMS);
        String equation = fitness.getFitnessExpression();

        LiveParameterUpdate.apply(settings, "GA-NUMGENERATIONS=7");
        LiveParameterUpdate.apply(settings, "GA-INTERNAL_DATA_DIR=" + tempDir);
        LiveParameterUpdate.apply(settings, "GA-SORTBYINCREASINGFITNESS");
        LiveParameterUpdate.apply(settings, "FP-EQUATION=${1}");
        LiveParameterUpdate.apply(settings, "FP-SOURCE=/tmp/score.sh");
        LiveParameterUpdate.apply(settings, "FP-DONTWRITECANDIDATESONDISK");

        assertEquals(7, settings.getNumberOfGenerations());
        assertEquals(dataDir, settings.getDataDirectory());
        assertEquals(sortDecreasing, settings.isSortOrderDecreasing());
        fitness = settings.getParameters(ParametersType.FIT_PARAMS);
        assertEquals(equation, fitness.getFitnessExpression());
        assertEquals("", fitness.get(denoptim.fitness.FitnessParameters.SOURCE));
        assertTrue(fitness.writeCandidatesOnDisk());
    }

//------------------------------------------------------------------------------

    @Test
    public void testFileReloadsFragmentLibraryWithoutTouchingScaffolds()
            throws Exception
    {
        GAParameters settings = new GAParameters();
        FragmentSpace space = settings.getFragmentSpace();
        List<Vertex> scaffolds = new ArrayList<Vertex>();
        scaffolds.add(fragment("scaffold"));
        space.setScaffoldLibrary(scaffolds);
        int cappingBefore = space.getCappingLibrary().size();

        File library = new File(tempDir, "frags.sdf");
        List<Vertex> fragments = new ArrayList<Vertex>();
        fragments.add(fragment("one"));
        fragments.add(fragment("two"));
        DenoptimIO.writeVertexesToSDF(library, fragments, false);

        LiveParameterUpdate.apply(settings,
                "FS-FRAGMENTLIBFILE=" + library.getAbsolutePath());

        assertEquals(2, space.getFragmentLibrary().size());
        assertEquals(1, space.getScaffoldLibrary().size());
        assertEquals(cappingBefore, space.getCappingLibrary().size());
    }

//------------------------------------------------------------------------------

    @Test
    public void testParameterFileAndCuttingRulesAndSymmetry() throws Exception
    {
        GAParameters settings = new GAParameters();
        File rules = new File(tempDir, "rules.txt");
        Files.write(rules.toPath(),
                "CTR OnlyRule 7 [C] [O] -\n".getBytes(StandardCharsets.UTF_8));
        File params = new File(tempDir, "update.par");
        Files.write(params.toPath(),
                ("GA-NUMCHILDREN=3\n"
                + "FS-CONSTRAINSYMMETRY=c:0 0.25\n"
                + "FRG-CUTTINGRULESFILE=" + rules.getAbsolutePath() + "\n")
                .getBytes(StandardCharsets.UTF_8));

        LiveParameterUpdate.apply(settings, params.getAbsolutePath());

        assertEquals(3, settings.getNumberOfChildren());
        FragmentSpace space = settings.getFragmentSpace();
        assertTrue(space.hasSymmetryConstrain(APClass.make("c:0")));
        assertEquals(0.25, space.getSymmetryConstrain(APClass.make("c:0")),
                0.0);
        FragmenterParameters frgParams = settings.getParameters(
                ParametersType.FRG_PARAMS);
        assertEquals(1, frgParams.getCuttingRules().size());
        assertEquals("OnlyRule", frgParams.getCuttingRules().get(0).getName());
    }

//------------------------------------------------------------------------------

    @Test
    public void testLibraryUpdateWaitsForReaders() throws Exception
    {
        GAParameters settings = new GAParameters();
        FragmentSpace space = settings.getFragmentSpace();
        List<Vertex> initial = new ArrayList<Vertex>();
        initial.add(fragment("kept"));
        space.setFragmentLibrary(initial);

        File library = new File(tempDir, "replacement.sdf");
        List<Vertex> replacement = new ArrayList<Vertex>();
        replacement.add(fragment("a"));
        replacement.add(fragment("b"));
        DenoptimIO.writeVertexesToSDF(library, replacement, false);

        space.lockForUse();
        Thread updater = new Thread(new Runnable()
        {
            @Override
            public void run()
            {
                LiveParameterUpdate.apply(settings, "FS-FRAGMENTLIBFILE="
                        + library.getAbsolutePath());
            }
        });
        updater.start();
        long deadline = System.currentTimeMillis() + 3000;
        while (updater.getState() != Thread.State.WAITING
                && updater.getState() != Thread.State.TIMED_WAITING)
        {
            if (System.currentTimeMillis() > deadline)
            {
                space.unlockForUse();
                updater.join(1000);
                throw new AssertionError("Library update did not wait for "
                        + "the reader. Thread state: " + updater.getState());
            }
            Thread.sleep(10);
        }
        assertEquals(1, space.getFragmentLibrary().size());
        space.unlockForUse();
        updater.join(5000);
        assertFalse(updater.isAlive());
        assertEquals(2, space.getFragmentLibrary().size());
    }

//------------------------------------------------------------------------------

    private static Fragment fragment(String label) throws Exception
    {
        Fragment fragment = new Fragment();
        Atom atom = new Atom("C", new Point3d(0.0, 0.0, 0.0));
        fragment.addAtom(atom);
        fragment.addAPOnAtom(atom, APClass.make(label + ":0"),
                new Point3d(1.0, 0.0, 0.0));
        fragment.projectAPsToProperties();
        return fragment;
    }
}
