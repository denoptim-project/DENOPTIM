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
 *   along with this program. If not, see <http://www.gnu.org/licenses/>.
 */

package denoptim.programs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import denoptim.exception.DENOPTIMException;

import denoptim.fragspace.FragmentSpace;
import denoptim.fragspace.FragmentSpaceParameters;
import denoptim.graph.DGraph;
import denoptim.graph.Fragment;
import denoptim.graph.Vertex.BBType;
import denoptim.programs.RunTimeParameters.ParametersType;
import denoptim.programs.combinatorial.CEBLParameters;
import denoptim.programs.denovo.GAParameters;
import denoptim.programs.fragmenter.FragmenterParameters;
import denoptim.programs.genetweeker.GeneOpsRunnerParameters;
import denoptim.utils.Randomizer;


/**
 * Behavior of the parameter tree: defaults, explicit groups, and copies.
 * 
 * @author Marco Foscato
 */

public class RunTimeParametersTest
{
//------------------------------------------------------------------------------

    @Test
    public void testGetParametersMaterializesOneGroup()
    {
        GAParameters settings = new GAParameters();

        assertFalse(settings.containsParameters(ParametersType.FS_PARAMS));

        FragmentSpaceParameters first = settings.getParameters(
                ParametersType.FS_PARAMS);
        FragmentSpaceParameters second = settings.getParameters(
                ParametersType.FS_PARAMS);

        assertSame(first, second);
        assertSame(first.getFragmentSpace(), settings.getFragmentSpace());
        assertFalse(settings.containsParameters(ParametersType.FS_PARAMS));

        settings.setParameters(first);
        assertTrue(settings.containsParameters(ParametersType.FS_PARAMS));
    }

//------------------------------------------------------------------------------

    @Test
    public void testRotSpaceFileDefaultsAndParses() throws Exception
    {
        GAParameters settings = new GAParameters();

        assertEquals("", settings.getParameter(ParametersType.FS_PARAMS,
                FragmentSpaceParameters.ROT_SPACE_FILE));
        assertFalse(settings.containsParameters(ParametersType.FS_PARAMS));

        settings.readParameterLine("FS-ROTBONDSDEFFILE=/tmp/rot.def");

        assertEquals("/tmp/rot.def", settings.getParameter(
                ParametersType.FS_PARAMS, FragmentSpaceParameters.ROT_SPACE_FILE));
        assertTrue(settings.containsParameters(ParametersType.FS_PARAMS));
    }

//------------------------------------------------------------------------------

    @Test
    public void testGetParameterReadsThisGroupWhenTypesMatch() throws Exception
    {
        GAParameters settings = new GAParameters();
        settings.readParameterLine("GA-SMIGENERATORSMILESTO3D=true");

        assertTrue(settings.getParameter(ParametersType.GA_PARAMS,
                GAParameters.SMIGENERATOR_SMILES_TO_3D));
        assertFalse(settings.containsParameters(ParametersType.GA_PARAMS));
    }

//------------------------------------------------------------------------------

    @Test
    public void testCopyKeepsEditedLibraryAndIsolatesAppends()
    {
        FragmentSpaceParameters source = new FragmentSpaceParameters();
        source.set(FragmentSpaceParameters.FRAGMENT_LIB_FILE,
                "does-not-exist.sdf");
        Fragment kept = new Fragment();
        source.getFragmentSpace().setFragmentLibrary(
                Collections.singletonList(kept));

        FragmentSpaceParameters copy =
                (FragmentSpaceParameters) source.copy();
        FragmentSpace copiedSpace = copy.getFragmentSpace();

        assertEquals("does-not-exist.sdf", copy.getFragmentLibFile());
        assertEquals(1, copiedSpace.getFragmentLibrary().size());
        assertSame(kept, copiedSpace.getFragmentLibrary().get(0));
        assertFalse(copiedSpace.getFragmentLibrary()
                == source.getFragmentSpace().getFragmentLibrary());

        Fragment added = new Fragment();
        copiedSpace.appendVertexToLibrary(added, BBType.FRAGMENT,
                copiedSpace.getFragmentLibrary());

        assertEquals(1, source.getFragmentSpace().getFragmentLibrary().size());
        assertEquals(2, copiedSpace.getFragmentLibrary().size());
        assertSame(added, copiedSpace.getFragmentLibrary().get(1));
    }

//------------------------------------------------------------------------------

    @Test
    public void testCeblFitnessFlagFollowsExplicitGroup() throws Exception
    {
        CEBLParameters bare = new CEBLParameters();
        bare.checkParameters();
        assertFalse(bare.submitFitnessTask());
        assertNotNull(bare.getParameters(ParametersType.FIT_PARAMS));

        CEBLParameters withFitness = new CEBLParameters();
        withFitness.readParameterLine("FP-CHECKUIDBEFOREFITNESS=true");
        withFitness.checkParameters();
        assertTrue(withFitness.submitFitnessTask());
    }

//------------------------------------------------------------------------------

    @Test
    public void testBackEdgeSharesRandomizerOnce()
    {
        GeneOpsRunnerParameters settings = new GeneOpsRunnerParameters();
        GAParameters gaParams = settings.getParameters(ParametersType.GA_PARAMS);
        gaParams.setParameters(settings);

        Randomizer created = gaParams.getRandomizer();

        assertSame(created, settings.getRandomizer());
        assertSame(created, gaParams.getRandomizer());
        assertNotNull(gaParams.getPrintedList());

        GAParameters copied = (GAParameters) gaParams.copy();
        assertSame(created, copied.getRandomizer());
        assertSame(copied, copied.getParameters(ParametersType.GO_PARAMS)
                .getParameters(ParametersType.GA_PARAMS));
    }

//------------------------------------------------------------------------------

    @Test
    public void testFragmenterCopyKeepsSettingsAndIsolatesTemplates()
    {
        GAParameters settings = new GAParameters();
        FragmenterParameters frgParams = settings.getParameters(
                ParametersType.FRG_PARAMS);
        frgParams.setLinearAngleLimit(155.0);
        DGraph originalTemplate = new DGraph();
        frgParams.setFragmentationTmpls(new ArrayList<DGraph>(
                Collections.singletonList(originalTemplate)));
        int ruleCount = frgParams.getCuttingRules().size();

        GAParameters copiedSettings = (GAParameters) settings.copy();
        FragmenterParameters copied = copiedSettings.getParameters(
                ParametersType.FRG_PARAMS);

        assertEquals(155.0, copied.getLinearAngleLimit(), 0.0);
        assertEquals(ruleCount, copied.getCuttingRules().size());
        assertFalse(copied.getCuttingRules() == frgParams.getCuttingRules());
        assertEquals(1, copied.getFragmentationTmpls().size());
        assertSame(originalTemplate, copied.getFragmentationTmpls().get(0));
        assertFalse(copied.getFragmentationTmpls()
                == frgParams.getFragmentationTmpls());

        DGraph scaffold = new DGraph();
        copied.setFragmentationTmpls(Collections.singletonList(scaffold));

        assertSame(originalTemplate, frgParams.getFragmentationTmpls().get(0));
        assertEquals(1, frgParams.getFragmentationTmpls().size());
        assertSame(scaffold, copied.getFragmentationTmpls().get(0));
    }

//------------------------------------------------------------------------------

    @Test
    public void testMissingSMIGeneratorServerIsRejectedUnlessAnswerIsPrecomputed()
            throws Exception
    {
        GAParameters missingServer = new GAParameters();
        missingServer.set(GAParameters.USE_SMIGENERATOR_FOR_GROWTH, Boolean.TRUE);
        missingServer.set(GAParameters.SMIGENERATOR_GROWTH_SERVER, null);

        DENOPTIMException error = assertThrows(DENOPTIMException.class,
                missingServer::checkParameters);
        assertTrue(error.getMessage().contains("GA-SMIGENERATORGROWTHSERVER="));

        GAParameters missingConfig = new GAParameters();
        missingConfig.set(GAParameters.USE_SMIGENERATOR_FOR_GROWTH, Boolean.TRUE);
        missingConfig.checkParameters();

        File input = File.createTempFile("smigenerator-answer", ".sdf");
        input.deleteOnExit();

        GAParameters withAnswer = new GAParameters();
        withAnswer.set(GAParameters.USE_SMIGENERATOR_FOR_GROWTH, Boolean.TRUE);
        withAnswer.set(GAParameters.SMIGENERATOR_GROWTH_SERVER, null);
        GeneOpsRunnerParameters embedded = new GeneOpsRunnerParameters();
        embedded.interpretKeyword("OP=", "MUTATION");
        embedded.interpretKeyword("INPFILE=", input.getAbsolutePath());
        embedded.interpretKeyword("PRECOMPUTEDSMIGENERATORANSWERFILE=",
                "answers.json");
        withAnswer.setParameters(embedded);
        withAnswer.checkParameters();

        GeneOpsRunnerParameters goParams = new GeneOpsRunnerParameters();
        goParams.interpretKeyword("OP=", "MUTATION");
        goParams.interpretKeyword("INPFILE=", input.getAbsolutePath());
        goParams.interpretKeyword("PRECOMPUTEDSMIGENERATORANSWERFILE=",
                "answers.json");
        GAParameters child = goParams.getParameters(ParametersType.GA_PARAMS);
        child.set(GAParameters.USE_SMIGENERATOR_FOR_LINKERS, Boolean.TRUE);
        child.set(GAParameters.SMIGENERATOR_LINKERS_SERVER, null);
        goParams.checkParameters();
    }

//------------------------------------------------------------------------------

}
