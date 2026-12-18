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

package denoptim.integration.molgenerators;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.vecmath.Point3d;

import org.apache.commons.lang3.StringUtils;
import org.junit.jupiter.api.Test;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import org.openscience.cdk.Atom;
import org.openscience.cdk.DefaultChemObjectBuilder;
import org.openscience.cdk.interfaces.IAtom;
import org.openscience.cdk.interfaces.IAtomContainer;
import org.openscience.cdk.interfaces.IChemObjectBuilder;
import org.openscience.cdk.smiles.SmilesParser;

import denoptim.exception.DENOPTIMException;
import denoptim.fragspace.FragmentSpace;
import denoptim.fragspace.FragmentSpaceParameters;
import denoptim.graph.APClass;
import denoptim.graph.AttachmentPoint;
import denoptim.graph.DGraph;
import denoptim.graph.EmptyVertex;
import denoptim.graph.Fragment;
import denoptim.graph.Vertex;
import denoptim.graph.Vertex.BBType;
import denoptim.molecularmodeling.ThreeDimTreeBuilder;
import denoptim.programs.denovo.GAParameters;
import denoptim.programs.fragmenter.CuttingRule;
import denoptim.programs.fragmenter.FragmenterParameters;
import denoptim.utils.MoleculeUtils;
import denoptim.utils.Randomizer;

/**
 * Unit test for {@link SMIGeneratorServerClient}.
 * 
 * @author Marco Foscato
 */

public class SMIGeneratorServerClientTest
{
    private static IChemObjectBuilder cdkBuilder = 
        DefaultChemObjectBuilder.getInstance();

    private static SmilesParser smilesParser = new SmilesParser(cdkBuilder);

    private static final String CCRULENAME = "C-C";
    private static final String SCAFFOLDAPCLASSNAME = "scaffold";

//------------------------------------------------------------------------------

    @Test
    public void testGetScaffoldsSMILES_noFragmentSpace() throws Exception
    {
        SMIGeneratorServerClient client = newClient();
        GAParameters settings = new GAParameters();

        assertNull(client.getSMILESToDGraphMapForScaffolds(settings));
    }

//------------------------------------------------------------------------------

    @Test
    public void testGetScaffoldsSMILES_emptyLibrary() throws Exception
    {
        SMIGeneratorServerClient client = newClient();
        GAParameters settings = settingsWithScaffolds(new ArrayList<Vertex>());

        assertNull(client.getSMILESToDGraphMapForScaffolds(settings));
    }

//------------------------------------------------------------------------------

    @Test
    public void testGetScaffoldsSMILES_skipsScaffoldWithoutAtoms() throws Exception
    {
        SMIGeneratorServerClient client = newClient();
        EmptyVertex empty = new EmptyVertex();
        empty.setBuildingBlockType(BBType.SCAFFOLD);
        List<Vertex> scaffolds = new ArrayList<Vertex>();
        scaffolds.add(empty);
        GAParameters settings = settingsWithScaffolds(scaffolds);

        assertNull(client.getSMILESToDGraphMapForScaffolds(settings));
    }

//------------------------------------------------------------------------------

    @Test
    public void testGetScaffoldsSMILES_returnsRequestedCount() throws Exception
    {
        SMIGeneratorServerClient client = newClient();
        List<Vertex> scaffolds = new ArrayList<Vertex>();
        scaffolds.add(makeSingleAtomVertex("C", 4));
        scaffolds.add(makeSingleAtomVertex("O", 2));
        GAParameters settings = settingsWithScaffolds(scaffolds);
        settings.getRandomizer().initialiseRNG(1L);
        setField(client, "gaSettings", settings);
        client.installThreeDimTreeBuilder();

        Map<String, List<DGraph>> smilesDGraphMap = 
            client.getSMILESToDGraphMapForScaffolds(settings);
        List<String> smiles = new ArrayList<>(smilesDGraphMap.keySet());

        assertNotNull(smiles);
        assertEquals(2, smiles.size());
        int nC = 0;
        int nO = 0;
        for (String one : smiles)
        {
            assertNotNull(one);
            assertFalse(one.isBlank());
            boolean containsEither = false;
            if (one.contains("C"))
            {
                nC++;
                containsEither = true;
                assertEquals(4, StringUtils.countMatches(one, "*"));
                assertEquals(1, StringUtils.countMatches(one, "C"));
            }
            if (one.contains("O"))
            {
                nO++;
                containsEither = true;
                assertEquals(2, StringUtils.countMatches(one, "*"));
                assertEquals(1, StringUtils.countMatches(one, "O"));
            }
            assertTrue(containsEither, "SMILES string contains no carbon or oxygen: " + one);
        }
        assertEquals(1, nC);
        assertEquals(1, nO);
    }

//------------------------------------------------------------------------------

    @Test
    public void testFormulateRequestKeepsOnlyNumSmilesUnlessOverlayAddsMore()
            throws Exception
    {
        int randomSeed = 1234567890;

        SMIGeneratorServerClient client = newClient();
        Gson gson = new Gson();

        JsonObject bare = gson.fromJson(client.formulateRequest(null, 7, randomSeed),
                JsonObject.class);
        assertEquals(2, bare.size());
        assertTrue(bare.has("seed"));
        assertFalse(bare.has("num_smiles"));
        assertFalse(bare.has("smiles"));
        JsonObject bareParameters = bare.getAsJsonObject("parameters");
        assertEquals(1, bareParameters.size());
        assertEquals(7, bareParameters.get("num_smiles").getAsInt());

        setFormulation(client, new JsonObject());
        JsonObject emptyConfig = gson.fromJson(
                client.formulateRequest(Arrays.asList("C", "O"), 5, randomSeed),
                JsonObject.class);
        assertEquals(2, emptyConfig.size());
        assertFalse(emptyConfig.has("num_smiles"));
        assertFalse(emptyConfig.has("smiles"));
        JsonObject createdParameters = emptyConfig.getAsJsonObject("parameters");
        assertEquals(2, createdParameters.size());
        assertEquals(3, createdParameters.get("num_smiles").getAsInt());
        assertEquals("C", createdParameters.getAsJsonArray("smiles").get(0)
                .getAsString());
        assertEquals("O", createdParameters.getAsJsonArray("smiles").get(1)
                .getAsString());
        assertFalse(emptyConfig.has("input_strings"));

        JsonObject overlay = new JsonObject();
        overlay.addProperty("temperature", 0.2);
        setFormulation(client, overlay);
        JsonObject withOverlay = gson.fromJson(
                client.formulateRequest(new ArrayList<String>(), 4, randomSeed),
                JsonObject.class);
        assertEquals(0.2, withOverlay.get("temperature").getAsDouble(), 0.0);
        assertFalse(withOverlay.has("num_smiles"));
        assertFalse(withOverlay.has("smiles"));
        JsonObject overlayParameters = withOverlay.getAsJsonObject("parameters");
        assertEquals(1, overlayParameters.size());
        assertEquals(4, overlayParameters.get("num_smiles").getAsInt());

        JsonObject configWithParameters = new JsonObject();
        JsonObject existingParameters = new JsonObject();
        existingParameters.addProperty("model_file", "model.prior");
        configWithParameters.add("parameters", existingParameters);
        setFormulation(client, configWithParameters);
        JsonObject merged = gson.fromJson(
                client.formulateRequest(Arrays.asList("N"), 2, randomSeed),
                JsonObject.class);
        assertFalse(merged.has("num_smiles"));
        assertFalse(merged.has("smiles"));
        JsonObject mergedParameters = merged.getAsJsonObject("parameters");
        assertEquals("model.prior",
                mergedParameters.get("model_file").getAsString());
        assertEquals(2, mergedParameters.get("num_smiles").getAsInt());
        assertEquals("N", mergedParameters.getAsJsonArray("smiles").get(0)
                .getAsString());
    }

//------------------------------------------------------------------------------

    @Test
    public void testFormulateRequestUsesTemplateAndJsonPointerForm()
            throws Exception
    {
        SMIGeneratorServerClient client = newClient();
        JsonObject template = new JsonObject();
        template.addProperty("model", "m.prior");
        JsonObject form = new JsonObject();
        form.addProperty("rnd_seed", "/rng");
        form.addProperty("response_size", "/count");
        form.addProperty("inputs", "/in/list");
        JsonObject request = new JsonObject();
        request.add("template", template);
        request.add("form", form);
        JsonObject root = new JsonObject();
        root.add("request", request);
        setFormulation(client, root);

        JsonObject sent = new Gson().fromJson(
                client.formulateRequest(Arrays.asList("C", "O"), 5, 42),
                JsonObject.class);
        assertEquals("m.prior", sent.get("model").getAsString());
        assertEquals(42, sent.get("rng").getAsInt());
        assertEquals(3, sent.get("count").getAsInt());
        assertEquals("C", sent.getAsJsonObject("in").getAsJsonArray("list")
                .get(0).getAsString());
        assertEquals("O", sent.getAsJsonObject("in").getAsJsonArray("list")
                .get(1).getAsString());
        assertFalse(sent.has("seed"));
        assertFalse(sent.has("parameters"));

        JsonObject templateOnly = new JsonObject();
        JsonObject nested = new JsonObject();
        nested.addProperty("model_file", "model.prior");
        templateOnly.add("parameters", nested);
        JsonObject requestOnly = new JsonObject();
        requestOnly.add("template", templateOnly);
        JsonObject rootOnly = new JsonObject();
        rootOnly.add("request", requestOnly);
        setFormulation(client, rootOnly);
        JsonObject withDefaultForm = new Gson().fromJson(
                client.formulateRequest(Arrays.asList("N"), 2, 1),
                JsonObject.class);
        JsonObject parameters = withDefaultForm.getAsJsonObject("parameters");
        assertEquals("model.prior", parameters.get("model_file").getAsString());
        assertEquals(2, parameters.get("num_smiles").getAsInt());
        assertEquals("N", parameters.getAsJsonArray("smiles").get(0)
                .getAsString());
    }

//------------------------------------------------------------------------------

    @Test
    public void testExplicitFormOmitsFieldsThatAreNotListed() throws Exception
    {
        SMIGeneratorServerClient client = newClient();
        JsonObject form = new JsonObject();
        form.addProperty("rnd_seed", "/seed");
        JsonObject request = new JsonObject();
        request.add("form", form);
        JsonObject root = new JsonObject();
        root.add("request", request);
        setFormulation(client, root);

        JsonObject sent = new Gson().fromJson(
                client.formulateRequest(Arrays.asList("C"), 4, 7),
                JsonObject.class);
        assertEquals(1, sent.size());
        assertEquals(7, sent.get("seed").getAsInt());
    }

//------------------------------------------------------------------------------

    @Test
    public void testRequestFormRejectsDotPathsAndUnknownFields()
    {
        JsonObject form = new JsonObject();
        form.addProperty("response_size", "parameters.num_smiles");
        JsonObject request = new JsonObject();
        request.add("form", form);
        JsonObject root = new JsonObject();
        root.add("request", request);
        IllegalArgumentException badPointer = assertThrows(
                IllegalArgumentException.class,
                () -> SMIGeneratorServerClient.RequestFormulation.fromJson(root));
        assertTrue(badPointer.getMessage().contains("JSON Pointer"));

        JsonObject unknown = new JsonObject();
        unknown.addProperty("batch", "/batch");
        JsonObject unknownRequest = new JsonObject();
        unknownRequest.add("form", unknown);
        JsonObject unknownRoot = new JsonObject();
        unknownRoot.add("request", unknownRequest);
        IllegalArgumentException badField = assertThrows(
                IllegalArgumentException.class,
                () -> SMIGeneratorServerClient.RequestFormulation.fromJson(
                        unknownRoot));
        assertTrue(badField.getMessage().contains("batch"));
    }

//------------------------------------------------------------------------------

    @Test
    public void testJsonPointerUnescapesSlashInMemberName() throws Exception
    {
        SMIGeneratorServerClient client = newClient();
        JsonObject form = new JsonObject();
        form.addProperty("rnd_seed", "/a~1b");
        JsonObject request = new JsonObject();
        request.add("form", form);
        JsonObject root = new JsonObject();
        root.add("request", request);
        setFormulation(client, root);

        JsonObject sent = new Gson().fromJson(
                client.formulateRequest(null, 1, 9), JsonObject.class);
        assertEquals(9, sent.get("a/b").getAsInt());
    }

//------------------------------------------------------------------------------

    @Test
    public void testResponseFormLocatesScaffoldAndWarheads()
    {
        SMIGeneratorServerClient.RequestFormulation defaults =
                SMIGeneratorServerClient.RequestFormulation.defaults();
        JsonObject scaffoldAnswer = new JsonObject();
        scaffoldAnswer.addProperty("Scaffold", "C*");
        assertEquals("C*", defaults.reportedInput(scaffoldAnswer));

        JsonObject warheadAnswer = new JsonObject();
        warheadAnswer.addProperty("Warheads", "C*|N*");
        assertEquals("C*|N*", defaults.reportedInput(warheadAnswer));

        JsonObject both = new JsonObject();
        both.addProperty("Scaffold", "C*");
        both.addProperty("Warheads", "C*|N*");
        assertEquals("C*", defaults.reportedInput(both));

        JsonObject form = new JsonObject();
        form.addProperty("scaffold", "/context/core");
        form.addProperty("warheads", "/context/pair");
        JsonObject response = new JsonObject();
        response.add("form", form);
        JsonObject root = new JsonObject();
        root.add("response", response);
        SMIGeneratorServerClient.RequestFormulation custom =
                SMIGeneratorServerClient.RequestFormulation.fromJson(root);
        JsonObject context = new JsonObject();
        context.addProperty("pair", "O*|S*");
        JsonObject nested = new JsonObject();
        nested.add("context", context);
        assertEquals("O*|S*", custom.reportedInput(nested));
        assertNull(custom.reportedInput(scaffoldAnswer));
    }

//------------------------------------------------------------------------------

    @Test
    public void testRequestFormDefinesWarheadsInput() throws Exception
    {
        SMIGeneratorServerClient.RequestFormulation defaults =
                SMIGeneratorServerClient.RequestFormulation.defaults();
        assertEquals("C*|N*", defaults.formatWarheads("C*", "N*"));
        assertEquals("C*", defaults.splitWarheads("C*|N*")[0]);
        assertEquals("N*", defaults.splitWarheads("C*|N*")[1]);
        assertNull(defaults.splitWarheads("C*"));

        SMIGeneratorServerClient client = newClient();
        assertEquals("C*|N*", client.formatWarheadsInput("C*", "N*"));

        JsonObject form = new JsonObject();
        form.addProperty("inputs", "/parameters/smiles");
        form.addProperty("warheads", "{child}::{parent}");
        JsonObject request = new JsonObject();
        request.add("form", form);
        JsonObject root = new JsonObject();
        root.add("request", request);
        setFormulation(client, root);
        assertEquals("N*::C*", client.formatWarheadsInput("C*", "N*"));

        SMIGeneratorServerClient.RequestFormulation custom =
                SMIGeneratorServerClient.RequestFormulation.fromJson(root);
        assertEquals("C*", custom.splitWarheads("N*::C*")[0]);
        assertEquals("N*", custom.splitWarheads("N*::C*")[1]);
        assertNull(custom.splitWarheads("C*|N*"));

        JsonObject sent = new Gson().fromJson(
                client.formulateRequest(Arrays.asList("N*::C*"), 2, 3),
                JsonObject.class);
        assertEquals("N*::C*", sent.getAsJsonObject("parameters")
                .getAsJsonArray("smiles").get(0).getAsString());

        JsonObject bad = new JsonObject();
        bad.addProperty("warheads", "{parent}{child}");
        JsonObject badRequest = new JsonObject();
        badRequest.add("form", bad);
        JsonObject badRoot = new JsonObject();
        badRoot.add("request", badRequest);
        IllegalArgumentException missingSeparator = assertThrows(
                IllegalArgumentException.class,
                () -> SMIGeneratorServerClient.RequestFormulation.fromJson(
                        badRoot));
        assertTrue(missingSeparator.getMessage().contains("warheads"));
    }

//------------------------------------------------------------------------------

    private static SMIGeneratorServerClient newClient() throws Exception
    {
        Constructor<SMIGeneratorServerClient> ctor = SMIGeneratorServerClient.class
                .getDeclaredConstructor(
                    SMIGeneratorServerClient.ServiceType.class,
                        String.class, Integer.class);
        ctor.setAccessible(true);
        return ctor.newInstance(SMIGeneratorServerClient.ServiceType.DE_NOVO,
                "127.0.0.1", 1);
    }

//------------------------------------------------------------------------------

    private static GAParameters settingsWithScaffolds(List<Vertex> scaffolds)
            throws DENOPTIMException
    {
        FragmentSpaceParameters fsp = new FragmentSpaceParameters();
        FragmentSpace fragmentSpace = fsp.getFragmentSpace();
        fragmentSpace.setScaffoldLibrary(scaffolds);
        GAParameters settings = new GAParameters();
        settings.setParameters(fsp);
        settings.setRandomizer(new Randomizer(1L));
        return settings;
    }

//------------------------------------------------------------------------------

    private static Vertex makeSingleAtomVertex(String elSymbol, int nAPs) throws DENOPTIMException
    {
        Fragment scaffold = new Fragment();
        IAtom atm = new Atom(elSymbol, new Point3d(new double[]{0.0, 0.0, 0.0}));
        scaffold.addAtom(atm);
        for (int i = 0; i < nAPs; i++)
        {
            scaffold.addAP(0, APClass.make("scaffold", i),
                    new Point3d(new double[]{0.0, 0.0, 1.0 + i}));
        }
        scaffold.projectAPsToProperties();
        return scaffold;
    }

//------------------------------------------------------------------------------

    @Test
    public void testCalculateNumMoleculesRequested() throws Exception
    {
        List<String> inputs = null;

        int n = 10;
        assertEquals(10, SMIGeneratorServerClient.calculateResponseSizePerRequest(inputs, n));

        inputs = new ArrayList<String>();
        assertEquals(10, SMIGeneratorServerClient.calculateResponseSizePerRequest(inputs, n));

        inputs.add("foo");
        inputs.add("bar");
        inputs.add("bar");
        assertEquals(4, SMIGeneratorServerClient.calculateResponseSizePerRequest(inputs, n));

        inputs.add("foo");
        inputs.add("bar"); // 5 input in total
        assertEquals(1, SMIGeneratorServerClient.calculateResponseSizePerRequest(inputs, 1));
    }

//------------------------------------------------------------------------------

    @Test
    public void testParseSmilesToGraph_invalidSmiles() throws Exception
    {
        SMIGeneratorServerClient client = clientReadyToFragment();

        assertNull(client.parseSmilesToGraph("not a smiles", null, 0));
    }

//------------------------------------------------------------------------------

    @Test
    public void testParseSmilesToGraph_ethane() throws Exception
    {
        SMIGeneratorServerClient client = clientReadyToFragment();

        DGraph graph = client.parseSmilesToGraph("CC", null, 0);

        assertNotNull(graph);
        // NB: there is a C-C cutting rule in action!
        assertEquals(2, graph.getVertexCount());
        assertEquals(1, graph.getEdgeCount());
    }

//------------------------------------------------------------------------------

    @Test
    public void testParseSmilesToGraph_w_scaffold() throws Exception
    {
        SMIGeneratorServerClient client = clientReadyToFragment();

        // Create the scaffold graph
        DGraph scaffoldGraph = new DGraph();
        IAtomContainer scaffoldIAC = smilesParser.parseSmiles("CC1C=CC1");
        MoleculeUtils.explicitHydrogens(scaffoldIAC);
        // Replace the first H with an AP
        IAtom hAtom = null;
        IAtom cAtom = null;
        for (IAtom atom : scaffoldIAC.atoms())
        {
            if (atom.getSymbol().equals("H"))
            {
                hAtom = atom;
                cAtom = scaffoldIAC.getConnectedAtomsList(hAtom).get(0);
                break;
            }
        }
        scaffoldIAC.removeAtom(hAtom);
        Fragment scaffoldFragment = new Fragment(scaffoldIAC, BBType.SCAFFOLD);
        scaffoldFragment.addAP(scaffoldIAC.indexOf(cAtom), 
            APClass.make(SCAFFOLDAPCLASSNAME, 0), 
            new Point3d(0.0, 0.0, 0.0));
        scaffoldFragment.projectAPsToProperties();
        scaffoldGraph.addVertex(scaffoldFragment);
        scaffoldGraph.addCapOnAllFreeAPs(Arrays.asList(scaffoldFragment), 
            SMIGeneratorServerClient.getAPPlaceHolder(0));

        DGraph graph = client.parseSmilesToGraph("CC(=O)CCC1C=CC1", 
            Arrays.asList(scaffoldGraph), 0);

        assertNotNull(graph);
        // NB: there is a C-C cutting rule in action!
        assertEquals(4, graph.getVertexCount());
        assertEquals(3, graph.getEdgeCount());

        int numScaffolds = 0;
        int numFragments = 0;
        int numCaps = 0;
        for (Vertex v : graph.getVertexList())
        {
            switch (v.getBuildingBlockType())
            {
                case SCAFFOLD:
                    numScaffolds++;
                    break;
                case FRAGMENT:
                    numFragments++;
                    break;
                case CAP:
                    numCaps++;
                    break;
            }
        }
        assertEquals(1, numScaffolds);
        assertEquals(3, numFragments);
        assertEquals(0, numCaps);
        
        int numCCAPClass = 0;
        int numScaffAPClass = 0;
        int numPlaceholderAPClass = 0;
        int numUnmixableAPClass = 0;
        for (AttachmentPoint ap : graph.getAttachmentPoints())
        {
            if (ap.getAPClass().getRule().equals(CCRULENAME))
            {
                numCCAPClass++;
            } else if (ap.getAPClass().getRule().equals(SCAFFOLDAPCLASSNAME))
            {
                numScaffAPClass++;
            } else if (ap.getAPClass().getRule().startsWith(
                SMIGeneratorServerClient.PLACEHOLDERAPCLASSNAME))
            {
                numPlaceholderAPClass++;
            } else if (ap.getAPClass().equals(APClass.UNMIXABLE_APCLASS))
            {
                numUnmixableAPClass++;
            }
        }
        assertEquals(4, numCCAPClass);
        // The C-C class is not listed as compatible with the scaffold class,
        // so the placeholding AP on that bond becomes unmixable.
        assertEquals(1, numScaffAPClass);
        assertEquals(0, numPlaceholderAPClass);
        assertEquals(1, numUnmixableAPClass);
    }

//------------------------------------------------------------------------------

    @Test
    public void testParseSmilesToGraph_linkerBetweenTwoWarheads() throws Exception
    {
        SMIGeneratorServerClient client = clientReadyToFragment();
        APClass junctionClass = APClass.make(CCRULENAME, 0);

        IAtomContainer parentIAC = smilesParser.parseSmiles("C");
        MoleculeUtils.explicitHydrogens(parentIAC);
        IAtom parentHydrogen = null;
        IAtom parentCarbon = null;
        for (IAtom atom : parentIAC.atoms())
        {
            if (atom.getSymbol().equals("H"))
            {
                parentHydrogen = atom;
                parentCarbon = parentIAC.getConnectedAtomsList(parentHydrogen).get(0);
                break;
            }
        }
        parentIAC.removeAtom(parentHydrogen);
        Fragment parentFragment = new Fragment(parentIAC, BBType.FRAGMENT);
        AttachmentPoint parentAp = parentFragment.addAP(
                parentIAC.indexOf(parentCarbon), new Point3d(0.0, 0.0, 0.0),
                junctionClass);
        parentFragment.projectAPsToProperties();
        DGraph parentWarhead = new DGraph();
        parentWarhead.addVertex(parentFragment);
        parentWarhead.addCapOnAllFreeAPs(Arrays.asList(parentFragment),
                SMIGeneratorServerClient.getAPPlaceHolder(0));

        IAtomContainer childIAC = smilesParser.parseSmiles("C");
        MoleculeUtils.explicitHydrogens(childIAC);
        IAtom childHydrogen = null;
        IAtom childCarbon = null;
        for (IAtom atom : childIAC.atoms())
        {
            if (atom.getSymbol().equals("H"))
            {
                childHydrogen = atom;
                childCarbon = childIAC.getConnectedAtomsList(childHydrogen).get(0);
                break;
            }
        }
        childIAC.removeAtom(childHydrogen);
        Fragment childFragment = new Fragment(childIAC, BBType.FRAGMENT);
        AttachmentPoint childAp = childFragment.addAP(
                childIAC.indexOf(childCarbon), new Point3d(0.0, 0.0, 0.0),
                junctionClass);
        childFragment.projectAPsToProperties();
        DGraph childWarhead = new DGraph();
        childWarhead.addVertex(childFragment);
        childWarhead.addCapOnAllFreeAPs(Arrays.asList(childFragment),
                SMIGeneratorServerClient.getAPPlaceHolder(1));

        DGraph graph = client.parseSmilesToGraph("CCC",
                Arrays.asList(parentWarhead, childWarhead), 0);

        assertNotNull(graph);
        // The two methyl warheads are attached only while APClasses are
        // assigned, then removed. The middle carbon remains.
        assertEquals(1, graph.getVertexCount());
        assertEquals(0, graph.getEdgeCount());
        assertEquals(2, graph.getAttachmentPoints().size());
        for (AttachmentPoint ap : graph.getAttachmentPoints())
        {
            assertEquals(CCRULENAME, ap.getAPClass().getRule());
            Object matched = ap.getProperty(AttachmentPoint.APPROPMATCHEDAP);
            assertTrue(matched == parentAp || matched == childAp);
        }
    }

//------------------------------------------------------------------------------

    @Test
    public void testAssignAPClasses_replacesPlaceholderOnCarbon() throws Exception
    {
        CuttingRule rule = carbonOxygenRule();
        APClass partnerClass = APClass.make("unitPartner", 0);
        APClass placeholderClass = APClass.make(
                SMIGeneratorServerClient.PLACEHOLDERAPCLASSNAME + "_C", 0);
        DGraph graph = bondedPair("C", placeholderClass, new Point3d(0, 0, 0),
                new Point3d(1.5, 0, 0), "O", partnerClass,
                new Point3d(1.5, 0, 0), new Point3d(0, 0, 0));
        AttachmentPoint placeholder = graph.getVertexAtPosition(0)
                .getAttachmentPoints().get(0);
        AttachmentPoint partner = placeholder.getLinkedAP();

        DGraph returned = clientReadyToFragment().assignAPClassesToPlaceholders(
                graph, spaceCompatibleWith(rule.getAPClass0(), partnerClass),
                parametersWith(rule));

        assertSame(graph, returned);
        assertEquals(rule.getAPClass0(), placeholder.getAPClass());
        assertEquals(partnerClass, partner.getAPClass());
    }

//------------------------------------------------------------------------------

    @Test
    public void testAssignAPClasses_replacesPlaceholderOnOxygen() throws Exception
    {
        CuttingRule rule = carbonOxygenRule();
        APClass anchorClass = APClass.make("unitAnchor", 0);
        APClass placeholderClass = APClass.make(
                SMIGeneratorServerClient.PLACEHOLDERAPCLASSNAME + "_O", 0);
        DGraph graph = bondedPair("C", anchorClass, new Point3d(0, 0, 0),
                new Point3d(1.5, 0, 0), "O", placeholderClass,
                new Point3d(1.5, 0, 0), new Point3d(0, 0, 0));
        AttachmentPoint anchor = graph.getVertexAtPosition(0)
                .getAttachmentPoints().get(0);
        AttachmentPoint placeholder = anchor.getLinkedAP();

        DGraph returned = clientReadyToFragment().assignAPClassesToPlaceholders(
                graph, spaceCompatibleWith(rule.getAPClass1(), anchorClass),
                parametersWith(rule));

        assertSame(graph, returned);
        assertEquals(rule.getAPClass1(), placeholder.getAPClass());
        assertEquals(anchorClass, anchor.getAPClass());
    }

//------------------------------------------------------------------------------

    @Test
    public void testAssignAPClasses_usesComplementaryClassOfMatchedBond()
            throws Exception
    {
        CuttingRule matchedRule = carbonOxygenRule();
        CuttingRule otherRule = new CuttingRule("unitAltCO", "[#6]", "[#8]",
                "-", 0, new ArrayList<String>());
        APClass placeholderClass = APClass.make(
                SMIGeneratorServerClient.PLACEHOLDERAPCLASSNAME + "_complement", 0);

        // Placeholder on carbon. The oxygen AP already carries class 1 of the
        // matched bond, so the placeholder must take class 0. The matrix would
        // otherwise assign the other rule's class 0.
        APClass oxygenClass = matchedRule.getAPClass1();
        DGraph carbonPlaceholder = bondedPair("C", placeholderClass,
                new Point3d(0, 0, 0), new Point3d(1.5, 0, 0), "O", oxygenClass,
                new Point3d(1.5, 0, 0), new Point3d(0, 0, 0));
        AttachmentPoint placeholderOnCarbon = carbonPlaceholder
                .getVertexAtPosition(0).getAttachmentPoints().get(0);
        Map<APClass, List<APClass>> preferOtherOnCarbon =
                new HashMap<APClass, List<APClass>>();
        preferOtherOnCarbon.put(otherRule.getAPClass0(),
                Arrays.asList(oxygenClass));

        clientReadyToFragment().assignAPClassesToPlaceholders(carbonPlaceholder,
                spaceWith(preferOtherOnCarbon),
                parametersWith(matchedRule, otherRule));

        assertEquals(matchedRule.getAPClass0(),
                placeholderOnCarbon.getAPClass());
        assertEquals(oxygenClass,
                placeholderOnCarbon.getLinkedAP().getAPClass());

        // Placeholder on oxygen. The carbon AP already carries class 0 of the
        // matched bond, so the placeholder must take class 1.
        APClass carbonClass = matchedRule.getAPClass0();
        DGraph oxygenPlaceholder = bondedPair("C", carbonClass,
                new Point3d(0, 0, 0), new Point3d(1.5, 0, 0), "O",
                placeholderClass, new Point3d(1.5, 0, 0), new Point3d(0, 0, 0));
        AttachmentPoint placeholderOnOxygen = oxygenPlaceholder
                .getVertexAtPosition(0).getAttachmentPoints().get(0)
                .getLinkedAP();
        Map<APClass, List<APClass>> preferOtherOnOxygen =
                new HashMap<APClass, List<APClass>>();
        preferOtherOnOxygen.put(otherRule.getAPClass1(),
                Arrays.asList(carbonClass));

        clientReadyToFragment().assignAPClassesToPlaceholders(oxygenPlaceholder,
                spaceWith(preferOtherOnOxygen),
                parametersWith(matchedRule, otherRule));

        assertEquals(matchedRule.getAPClass1(),
                placeholderOnOxygen.getAPClass());
        assertEquals(carbonClass,
                placeholderOnOxygen.getLinkedAP().getAPClass());
    }

//------------------------------------------------------------------------------

    @Test
    public void testAssignAPClasses_setsUnmixableWhenIncompatible()
            throws Exception
    {
        CuttingRule rule = carbonOxygenRule();
        APClass partnerClass = APClass.make("unitPartnerIncompat", 0);
        APClass placeholderClass = APClass.make(
                SMIGeneratorServerClient.PLACEHOLDERAPCLASSNAME + "_incompat", 0);
        DGraph graph = bondedPair("C", placeholderClass, new Point3d(0, 0, 0),
                new Point3d(1.5, 0, 0), "O", partnerClass,
                new Point3d(1.5, 0, 0), new Point3d(0, 0, 0));
        AttachmentPoint placeholder = graph.getVertexAtPosition(0)
                .getAttachmentPoints().get(0);

        DGraph returned = clientReadyToFragment().assignAPClassesToPlaceholders(
                graph, new FragmentSpaceParameters().getFragmentSpace(),
                parametersWith(rule));

        assertSame(graph, returned);
        // The cutting rule matches, but its APClass is not compatible with
        // the partner, so the placeholder is marked unmixable.
        assertEquals(APClass.UNMIXABLE_APCLASS, placeholder.getAPClass());
        assertEquals(partnerClass, placeholder.getLinkedAP().getAPClass());
    }

//------------------------------------------------------------------------------

    @Test
    public void testAssignAPClasses_setsUnmixableWhenRuleDoesNotMatch()
            throws Exception
    {
        CuttingRule rule = new CuttingRule("unitNN", "[#7]", "[#7]", "-", 0,
                new ArrayList<String>());
        APClass partnerClass = APClass.make("unitPartnerNoMatch", 0);
        APClass placeholderClass = APClass.make(
                SMIGeneratorServerClient.PLACEHOLDERAPCLASSNAME + "_nomatch", 0);
        DGraph graph = bondedPair("C", placeholderClass, new Point3d(0, 0, 0),
                new Point3d(1.5, 0, 0), "O", partnerClass,
                new Point3d(1.5, 0, 0), new Point3d(0, 0, 0));
        AttachmentPoint placeholder = graph.getVertexAtPosition(0)
                .getAttachmentPoints().get(0);

        DGraph returned = clientReadyToFragment().assignAPClassesToPlaceholders(
                graph, spaceCompatibleWith(rule.getAPClass0(), partnerClass),
                parametersWith(rule));

        assertSame(graph, returned);
        // No cutting rule matches this bond, so the preset unmixable class stays.
        assertEquals(APClass.UNMIXABLE_APCLASS, placeholder.getAPClass());
        assertEquals(partnerClass, placeholder.getLinkedAP().getAPClass());
    }

//------------------------------------------------------------------------------

    @Test
    public void testAssignAPClasses_assignsEveryPlaceholderOnTheSameAtom()
            throws Exception
    {
        CuttingRule carbonOxygen = carbonOxygenRule();
        CuttingRule carbonNitrogen = new CuttingRule("unitCN", "[#6]", "[#7]",
                "-", 0, new ArrayList<String>());
        APClass partnerClass = APClass.make("unitPartnerMulti", 0);
        APClass towardOxygen = APClass.make(
                SMIGeneratorServerClient.PLACEHOLDERAPCLASSNAME + "_multiO", 0);
        APClass towardNitrogen = APClass.make(
                SMIGeneratorServerClient.PLACEHOLDERAPCLASSNAME + "_multiN", 0);

        Fragment carbon = new Fragment();
        carbon.addAtom(new Atom("C", new Point3d(0, 0, 0)));
        AttachmentPoint carbonToOxygen = carbon.addAP(0,
                new Point3d(1.5, 0, 0), towardOxygen);
        AttachmentPoint carbonToNitrogen = carbon.addAP(0,
                new Point3d(0, 1.5, 0), towardNitrogen);

        Fragment oxygen = new Fragment();
        oxygen.addAtom(new Atom("O", new Point3d(1.5, 0, 0)));
        AttachmentPoint oxygenAp = oxygen.addAP(0, new Point3d(0, 0, 0),
                partnerClass);

        Fragment nitrogen = new Fragment();
        nitrogen.addAtom(new Atom("N", new Point3d(0, 1.5, 0)));
        AttachmentPoint nitrogenAp = nitrogen.addAP(0, new Point3d(0, 0, 0),
                partnerClass);

        DGraph graph = new DGraph();
        graph.addVertex(carbon);
        graph.appendVertexOnAP(carbonToOxygen, oxygenAp);
        graph.appendVertexOnAP(carbonToNitrogen, nitrogenAp);

        Map<APClass, List<APClass>> matrix = new HashMap<APClass, List<APClass>>();
        matrix.put(carbonOxygen.getAPClass0(), Arrays.asList(partnerClass));
        matrix.put(carbonNitrogen.getAPClass0(), Arrays.asList(partnerClass));

        clientReadyToFragment().assignAPClassesToPlaceholders(graph,
                spaceWith(matrix),
                parametersWith(carbonOxygen, carbonNitrogen));

        assertEquals(carbonOxygen.getAPClass0(), carbonToOxygen.getAPClass());
        assertEquals(carbonNitrogen.getAPClass0(),
                carbonToNitrogen.getAPClass());
        assertEquals(partnerClass, oxygenAp.getAPClass());
        assertEquals(partnerClass, nitrogenAp.getAPClass());
    }

//------------------------------------------------------------------------------

    @Test
    public void testAssignAPClasses_freePlaceholderThrows() throws Exception
    {
        Fragment carbon = new Fragment();
        carbon.addAtom(new Atom("C", new Point3d(0, 0, 0)));
        carbon.addAP(0, new Point3d(1.5, 0, 0), APClass.make(
                SMIGeneratorServerClient.PLACEHOLDERAPCLASSNAME + "_free", 0));
        DGraph graph = new DGraph();
        graph.addVertex(carbon);

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> clientReadyToFragment().assignAPClassesToPlaceholders(
                        graph, new FragmentSpaceParameters().getFragmentSpace(),
                        parametersWith(carbonOxygenRule())));
        assertEquals("Unexpected free placeholding AP.", thrown.getMessage());
    }

//------------------------------------------------------------------------------

    @Test
    public void testAssignAPClasses_returnsNullWhen3DConversionFails()
            throws Exception
    {
        SMIGeneratorServerClient client = clientReadyToFragment();
        setField(client, "threeDimTreeBuilder", new ThreeDimTreeBuilder(
                null, null)
        {
            @Override
            public IAtomContainer convertGraphTo3DAtomContainer(DGraph graph,
                    boolean removeUsedRCAs) throws DENOPTIMException
            {
                throw new DENOPTIMException("forced conversion failure");
            }
        });
        Fragment carbon = new Fragment();
        carbon.addAtom(new Atom("C", new Point3d(0, 0, 0)));
        DGraph graph = new DGraph();
        graph.addVertex(carbon);

        DGraph returned = client.assignAPClassesToPlaceholders(graph,
                new FragmentSpaceParameters().getFragmentSpace(),
                parametersWith(carbonOxygenRule()));

        assertNull(returned);
    }

//------------------------------------------------------------------------------

    private static CuttingRule carbonOxygenRule()
    {
        return new CuttingRule("unitCO", "[#6]", "[#8]", "-", 0,
                new ArrayList<String>());
    }

//------------------------------------------------------------------------------

    private static FragmenterParameters parametersWith(CuttingRule... rules)
    {
        FragmenterParameters parameters = new FragmenterParameters();
        parameters.setCuttingRules(new ArrayList<CuttingRule>(
                Arrays.asList(rules)));
        return parameters;
    }

//------------------------------------------------------------------------------

    private static FragmentSpace spaceCompatibleWith(APClass candidate,
            APClass partner)
    {
        Map<APClass, List<APClass>> matrix = new HashMap<APClass, List<APClass>>();
        matrix.put(candidate, Arrays.asList(partner));
        return spaceWith(matrix);
    }

//------------------------------------------------------------------------------

    private static FragmentSpace spaceWith(Map<APClass, List<APClass>> matrix)
    {
        FragmentSpace space = new FragmentSpaceParameters().getFragmentSpace();
        space.setCompatibilityMatrix(matrix);
        return space;
    }

//------------------------------------------------------------------------------

    private static DGraph bondedPair(String leftElement, APClass leftClass,
            Point3d leftAtomPosition, Point3d leftDirection,
            String rightElement, APClass rightClass, Point3d rightAtomPosition,
            Point3d rightDirection) throws DENOPTIMException
    {
        Fragment left = new Fragment();
        left.addAtom(new Atom(leftElement, leftAtomPosition));
        AttachmentPoint leftAp = left.addAP(0, leftDirection, leftClass);

        Fragment right = new Fragment();
        right.addAtom(new Atom(rightElement, rightAtomPosition));
        AttachmentPoint rightAp = right.addAP(0, rightDirection, rightClass);

        DGraph graph = new DGraph();
        graph.addVertex(left);
        graph.appendVertexOnAP(leftAp, rightAp);
        return graph;
    }

//------------------------------------------------------------------------------

    private static SMIGeneratorServerClient clientReadyToFragment() throws Exception
    {
        SMIGeneratorServerClient client = newClient();

        GAParameters settings = new GAParameters();

        FragmentSpaceParameters fsp = new FragmentSpaceParameters();
        settings.setParameters(fsp);

        FragmenterParameters frgParams = new FragmenterParameters();
        List<CuttingRule> rules = new ArrayList<CuttingRule>();
        rules.add(new CuttingRule(CCRULENAME, "[#6]", "[#6]", "-", 0,
                new ArrayList<String>()));
        frgParams.setCuttingRules(rules);
        settings.setParameters(frgParams);

        setField(client, "gaSettings", settings);
        client.installThreeDimTreeBuilder();
        return client;
    }

//------------------------------------------------------------------------------

    private static void setFormulation(SMIGeneratorServerClient client,
            JsonObject config) throws Exception
    {
        setField(client, "requestFormulation",
                SMIGeneratorServerClient.RequestFormulation.fromJson(config));
    }

//------------------------------------------------------------------------------

    private static void setField(Object target, String name, Object value)
            throws Exception
    {
        Field field = SMIGeneratorServerClient.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

//------------------------------------------------------------------------------
}
