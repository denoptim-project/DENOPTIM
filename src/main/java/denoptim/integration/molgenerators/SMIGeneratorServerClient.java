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

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;

import javax.vecmath.Point3d;

import org.openscience.cdk.DefaultChemObjectBuilder;
import org.openscience.cdk.PseudoAtom;
import org.openscience.cdk.exception.InvalidSmilesException;
import org.openscience.cdk.interfaces.IAtom;
import org.openscience.cdk.interfaces.IAtomContainer;
import org.openscience.cdk.interfaces.IChemObjectBuilder;
import org.openscience.cdk.smiles.SmiFlavor;
import org.openscience.cdk.smiles.SmilesGenerator;
import org.openscience.cdk.smiles.SmilesParser;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSyntaxException;

import denoptim.constants.DENOPTIMConstants;
import denoptim.exception.DENOPTIMException;
import denoptim.fragmenter.FragmenterTools;
import denoptim.fragmenter.ScaffoldingPolicy;
import denoptim.fragspace.FragmentSpace;
import denoptim.graph.APClass;
import denoptim.graph.APClassQuery;
import denoptim.graph.APMapping;
import denoptim.graph.AttachmentPoint;
import denoptim.graph.AttachmentPointQuery;
import denoptim.graph.DGraph;
import denoptim.graph.Fragment;
import denoptim.graph.Vertex;
import denoptim.graph.Vertex.BBType;
import denoptim.io.DenoptimIO;
import denoptim.molecularmodeling.SmilesTo3DConverter;
import denoptim.molecularmodeling.ThreeDimTreeBuilder;
import denoptim.programs.RunTimeParameters.ParametersType;
import denoptim.programs.denovo.GAParameters;
import denoptim.programs.fragmenter.FragmenterParameters;
import denoptim.programs.fragmenter.MatchedBond;
import denoptim.programs.genetweeker.GeneOpsRunnerParameters;
import denoptim.utils.GraphUtils;
import denoptim.utils.MoleculeUtils;
import denoptim.utils.ObjectPair;
import denoptim.utils.Randomizer;


/**
 * Sends the molecular generation requests to a socket server running the 
 * SMILES generator service.
 * This class follows the singleton pattern, so all requests pass through the
 * same instance.
 */
public class SMIGeneratorServerClient
{
    /**
     * Kinds of service provided by SMILES generator servers.
     */
    public enum ServiceType {
        DE_NOVO,
        GROWTH,
        LINK,
    }

    /**
     * Singleton instances
     */
    private static Map<ServiceType, SMIGeneratorServerClient> instances = new HashMap<>();
    
    /**
     * Service type
     */
    @SuppressWarnings("unused")
    private ServiceType serviceType;
    
    /**
     * The name of the host or ID address used to communicate with the socket
     * server.
     */
    private String hostname;
    
    /**
     * The identifier of the port used to communicate with the socket server.
     */
    private Integer port;

    /**
     * Converter to and from JSON/Java objects. We use a singleton pattern.
     */
    private Gson jsonConverter = new GsonBuilder().create();

    /**
     * Pathname to file where to record requests sent to the server.
     * If <code>null</code>, no file is written.
     */
    private String requestFileName = null;

    /**
     * Randomizer to control pseudo-number generation at the Rainvent service
     */
    private Randomizer randomizer;

    /**
     * Utility for constructing CDK objects
     */
    private static IChemObjectBuilder cdkBuilder = 
        DefaultChemObjectBuilder.getInstance();

    /**
     * Parser of SMILES strings to IAtomContainer objects.
     */
    private static SmilesParser smilesParser = new SmilesParser(cdkBuilder);

    /**
     * Generator of canonical SMILES strings.
     */
    private static final SmilesGenerator CANONICAL_SMGEN = new SmilesGenerator(
        SmiFlavor.Canonical);

    /**
     * GA parameters to control the generation of molecules
     */
    private GAParameters gaSettings;

    /**
     * Converts graphs to atom containers without moving building blocks,
     * so the coordinates stored on the blocks are kept. Uses the logger and
     * randomizer of {@link #gaSettings}.
     */
    private ThreeDimTreeBuilder threeDimTreeBuilder;

    /**
     * Template copied into each request, where DENOPTIM writes the values it
     * chooses, and where each answer molecule reports the input it used.
     */
    private RequestFormulation requestFormulation;

    /**
     * Basename for APClass of placeholder vertexes
     */
    static final String PLACEHOLDERAPCLASSNAME = "PlaceholderAPForSMIGenerator";

//------------------------------------------------------------------------------
    
    /**
     * Private constructor for singleton pattern.
     */
    private SMIGeneratorServerClient(ServiceType serviceType, String hostname, Integer port) {
        this.serviceType = serviceType;
        this.hostname = hostname;
        this.port = port;
    }

//------------------------------------------------------------------------------

    /**
     * Sets the pathname to file where to record requests sent to the server.
     * @param requestFileName The pathname to file
     */
    public void setRecordRequestsFileName(String requestFileName) {
        this.requestFileName = requestFileName;
    }

//------------------------------------------------------------------------------

    /**
     * Builds {@link #threeDimTreeBuilder} from {@link #gaSettings}. Alignment
     * stays off, so atom coordinates already stored on the building blocks
     * are copied through unchanged.
     */
    void installThreeDimTreeBuilder()
    {
        threeDimTreeBuilder = new ThreeDimTreeBuilder(
                gaSettings.getLogger(), gaSettings.getRandomizer());
        threeDimTreeBuilder.setAlignBBsIn3D(false);
    }

//------------------------------------------------------------------------------

    /**
     * Gets the singleton instance of RCOSocketServerClient.
     * @param serviceType The service type
     * @param hostname The hostname or IP address of the socket server
     * @param port The port number of the socket server
     * @param randomizer The randomizer to control pseudo-number generation at the SMILES generator service
     * @return The singleton instance
     */
    public static synchronized SMIGeneratorServerClient getInstance(
        ServiceType serviceType, GAParameters gaSettings)
    {
        if (instances.get(serviceType) == null) {
            boolean precomputed = gaSettings.hasPrecomputedSMIGeneratorAnswer();
            String hostname = null;
            Integer port = null;
            if (!precomputed)
            {
                switch (serviceType) {
                    case DE_NOVO:
                        hostname = gaSettings.getSMIGeneratorDeNovoServerHostname();
                        port = gaSettings.getSMIGeneratorDeNovoServerPort();
                        break;
                    case GROWTH:
                        hostname = gaSettings.getSMIGeneratorGrowthServerHostname();
                        port = gaSettings.getSMIGeneratorGrowthServerPort();
                        break;
                    case LINK:
                        hostname = gaSettings.getSMIGeneratorLinkersServerHostname();
                        port = gaSettings.getSMIGeneratorLinkersServerPort();
                        break;
                    default:
                        throw new IllegalArgumentException(
                                "Unknown SMILES generator service " + serviceType);
                }
            }
            SMIGeneratorServerClient client = new SMIGeneratorServerClient(
                serviceType, hostname, port);
            client.randomizer = gaSettings.getRandomizer();
            client.gaSettings = gaSettings;
            client.installThreeDimTreeBuilder();
            String configPathname;
            switch (serviceType) {
                case DE_NOVO:
                    configPathname = gaSettings.getSMIGeneratorDeNovoConfigPathname();
                    break;
                case GROWTH:
                    configPathname = gaSettings.getSMIGeneratorGrowthConfigPathname();
                    break;
                case LINK:
                    configPathname = gaSettings.getSMIGeneratorLinkersConfigPathname();
                    break;
                default:
                    throw new IllegalArgumentException(
                            "Unknown SMILES generator service " + serviceType);
            }
            boolean configOmitted = configPathname == null
                    || configPathname.trim().isEmpty();
            if (!configOmitted)
            {
                client.requestFormulation = readSMIGeneratorConfigurationFile(
                        configPathname);
            }
            instances.put(serviceType, client);
        }
        return instances.get(serviceType);
    }

//------------------------------------------------------------------------------

    /**
     * Parses a SMILES generator configuration file. A {@code request} object
     * holds {@code template} (members copied into every request) and
     * {@code form} (JSON Pointers for the values DENOPTIM fills in). A file
     * with no {@code request} object is the template, and the default form
     * is used.
     * @param pathname the pathname of the JSON file.
     * @return the template and form from the file.
     */
    static RequestFormulation readSMIGeneratorConfigurationFile(String pathname)
    {
        File file = new File(pathname);
        if (!file.exists()) {
            throw new IllegalArgumentException(
                "SMILES generator configuration file does not exist: " + pathname);
        }
        try (BufferedReader reader = new BufferedReader(new FileReader(pathname)))
        {
            JsonObject config = new Gson().fromJson(reader, JsonObject.class);
            return RequestFormulation.fromJson(config);
        } catch (IOException | JsonSyntaxException e) {
            throw new IllegalArgumentException(
                "Failed to parse SMILES generator configuration file: "
                + pathname, e);
        }
    }

//------------------------------------------------------------------------------

    /**
     * Sets the hostname for the socket server connection.
     * @param hostname The hostname or IP address
     */
    public void setHostname(String hostname) 
    {
        this.hostname = hostname;
    }

//------------------------------------------------------------------------------

    /**
     * Sets the port for the socket server connection.
     * @param port The port number
     */
    public void setPort(Integer port) {
        this.port = port;
    }

//------------------------------------------------------------------------------

    /**
     * Gets the currently configured hostname.
     * @return The hostname
     */
    public String getHostname() {
        return hostname;
    }

//------------------------------------------------------------------------------

    /**
     * Gets the currently configured port.
     * @return The port number
     */
    public Integer getPort() {
        return port;
    }

//------------------------------------------------------------------------------

    /**
     * Generate graphs from the given mapping of SMILES requests and 
     * corresponding DGraph objects.
     * @param smilesDGraphMap the map of SMILES strings to DGraph objects.
     * @param n the total number of graphs to generate,
     * but the result may contain fewer graphs depending on the hitting of
     * invalid SMILES strings. If the amount of input in smilesDGraphMap is 
     * higher than n, then we randomy pick n results.
     * @return the list of generated graphs, which may be empty.
     * @throws IOException if an I/O error occurs.
     * @throws JsonSyntaxException if the JSON syntax is invalid.
     */

    // smilesDGraphMap.get(key) is called only if smilesDGraphMap is not null and has keys 
    @SuppressWarnings("null") 
    public List<DGraph> generateGraphs(Map<String, List<DGraph>> smilesDGraphMap, int n)
        throws IOException, JsonSyntaxException
    {
        List<String> inputSmiles = new ArrayList<>();
        if (smilesDGraphMap!=null && !smilesDGraphMap.isEmpty()) {
            inputSmiles.addAll(smilesDGraphMap.keySet());
        }

        // SMILES generator returns scaffolds SMILES that are not the same as those given as input.
        // So we generate canonical SMILES to use as keys.
        Map<String, List<DGraph>> canonicalSmilesDGraphMap = new HashMap<>();
        for (String scaffSMI : inputSmiles)
        {
            String scaffKey = getCanonicalSMILES(scaffSMI);
            canonicalSmilesDGraphMap.put(scaffKey, smilesDGraphMap.get(scaffSMI));
        }

        String requestAsJSONString = formulateRequest(inputSmiles, n, 
            randomizer.nextInt(1000000000));
        
        //This might be useful for debugging to get the actual request placed to the server
        gaSettings.getLogger().log(Level.FINE, 
            "Request to the server: " + requestAsJSONString);
        if (requestFileName != null) {
            try {
                DenoptimIO.writeData(requestFileName, 
                    requestAsJSONString+System.lineSeparator(), true);
            } catch (DENOPTIMException e) {
                // Not handled as meant only to debugging
                e.printStackTrace();
            }
        }

        /*
        Expected answer structure:

        {
            "status": "SUCCESS",
            "molecules": [
                {
                "SMILES": "O=C(Nc1c(O)ccc(C(=O)O)c1O)c1ccccc1O",
                "SMILES_state": "1",
                "Scaffold": "[*]Nc1c(O)c(C(O)=O)ccc1O",
                "R-groups": "c1ccc(C(=O)*)c(O)c1",
                "NLL": "7.25"
                },
                ...
            ]
        }

        or:

        {
            "status": "ERROR",
            "error_code": "PROCESSING_ERROR",
            "error_message": "Not enough molecules generated after..."
            ...
        }
        
        */
        
        JsonObject answer = null;
        
        try {
            answer = sendRequest(requestAsJSONString);
        } catch (ClientException e) {
            // We treat this as a failed attempt, which may be due to a temporary
            // condition, so we return an empty list but do not throw to allow 
            // further attempts.
            gaSettings.getLogger().log(Level.WARNING, 
                "Could not send request to server: " + e.getMessage());
            return new ArrayList<>();
        }

        // Handle any kind of bad/unsuccessful answer
        if (answer == null)
        {
            // We treat this as a failed attempt, but do not throw to allow 
            // further attempts.
            return new ArrayList<>();
        }
        if (!answer.has("status"))
        {
            throw new Error("server replied without "
                    + "including 'status' member. " 
                    + "Aborting! " + answer.toString());
        }
        if (answer.get("status").getAsString().equalsIgnoreCase("ERROR"))
        {
            String errorMessage = "Unknown error";
            if (answer.has("error_message")) {
                errorMessage = answer.get("error_message").getAsString();
            }

            if (errorMessage.contains("Not enough molecules generated after"))
            {
                // We treat this as a failed attempt, but do not throw to allow 
                // further attempts.
                return new ArrayList<>();
            }

            throw new Error("server replied with unhandled error: '" 
                + errorMessage + "'. Aborting! " + answer.toString());
        }
        if (!answer.get("status").getAsString().equalsIgnoreCase("SUCCESS"))
        {
            throw new Error("server replied with unexpected status=" 
                + answer.get("status").getAsString() + ". " 
                + "Aborting! " + answer.toString());
        }
        if (!answer.has("molecules"))
        {
            throw new Error("server replied without "
                    + "including 'molecules' member. " 
                    + "Aborting! " + answer.toString());
        }

        // Utility to generate pre-computed answers for testing purposes
        if (gaSettings.containsParameters(ParametersType.GO_PARAMS))
        {
            GeneOpsRunnerParameters goParams = (GeneOpsRunnerParameters)
                gaSettings.getParameters(ParametersType.GO_PARAMS);
            String answerFileName = goParams.getSMIGeneratorServerAnswersPathname();
            if (answerFileName != null && !answerFileName.isEmpty())
            {
                try {
                    DenoptimIO.writeData(answerFileName, answer.toString(), false);
                } catch (DENOPTIMException e) {
                    // Not handled as meant only to debugging
                    e.printStackTrace();
                }
            }
        }

        JsonArray molecules = answer.get("molecules").getAsJsonArray();
        while (molecules.size() > n)
        {
            int iii = randomizer.nextInt(molecules.size());
            molecules.remove(iii);
        }

        List<DGraph> graphs = new ArrayList<>();
        for (int i = 0; i < molecules.size(); i++)
        {
            JsonObject molecule = molecules.get(i).getAsJsonObject();
            String smiles = molecule.get("SMILES").getAsString();

            DGraph graph = null;
            RequestFormulation formulation = formulation();
            String reportedInput = formulation.reportedInput(molecule);
            if (reportedInput != null)
            {
                String inputKey = getCanonicalSMILES(reportedInput);
                if (!canonicalSmilesDGraphMap.containsKey(inputKey))
                {
                    continue;
                }
                graph = parseSmilesToGraph(smiles,
                    canonicalSmilesDGraphMap.get(inputKey), i);
            } else {
                graph = parseSmilesToGraph(smiles, null, i);
            }
            
            if (graph != null) {
                graphs.add(graph);
            }
        }
        if (graphs.isEmpty()) {
            gaSettings.getLogger().log(Level.WARNING, 
                "Failed to parse graphs from SMILES generator server response.");
            return new ArrayList<>();
        }
        
        return graphs;
    }

//------------------------------------------------------------------------------

    /**
     * Exception thrown when the server cannot be reached.
     */
    private class ClientException extends Exception
    {
        public ClientException(String message)
        {
            super(message);
        }

        public ClientException(String message, Throwable cause)
        {
            super(message, cause);
        }
    }

//------------------------------------------------------------------------------

    /**
     * Builds the input string for a linker request from the two warhead
     * SMILES. {@code request.form} {@code warheads} sets the format. When
     * that name is omitted, the format is {@code {parent}|{child}}.
     * @param parentSmiles SMILES of the parent warhead.
     * @param childSmiles SMILES of the child warhead.
     * @return the input string sent for this pair.
     */
    public String formatWarheadsInput(String parentSmiles, String childSmiles)
    {
        return formulation().formatWarheads(parentSmiles, childSmiles);
    }

//------------------------------------------------------------------------------

    /**
     * Gets the canonical SMILES string for a given SMILES string. Handles also
     * a linker input written with the configured {@code warheads} format.
     * @param smiles The SMILES string
     * @return The canonical SMILES string
     */
    private String getCanonicalSMILES(String smiles)
    {
        String[] warheadsSmiles = formulation().splitWarheads(smiles);
        if (warheadsSmiles != null) {
            return formulation().formatWarheads(
                    getCanonicalSMILES(warheadsSmiles[0]),
                    getCanonicalSMILES(warheadsSmiles[1]));
        }

        IAtomContainer iac = null;
        try {
            iac = smilesParser.parseSmiles(smiles);
        } catch (InvalidSmilesException e) {
            throw new IllegalArgumentException(
                "Invalid SMILES string for processing with SMILES generator: " + smiles, e);
        }
        String canonicalSmiles = null;
        try {
            canonicalSmiles = CANONICAL_SMGEN.create(iac);
        } catch (Exception e) {
            throw new IllegalArgumentException(
                "Error generating canonical SMILES string for: " + smiles, e);
        }
        return canonicalSmiles;
    }

//------------------------------------------------------------------------------

    /**
     * Converts a SMILES string to a {@link DGraph} considering the template 
     * graph/s, if given.
     * @param smiles The SMILES string
     * @param templateGraphs the template graph/s, if any.
     * @param index The index of the graph in the list of graphs. 
     * This is only meant for logging.
     * @return The graph, or <code>null</code> when the SMILES string cannot be
     * converted.
     */
    DGraph parseSmilesToGraph(String smiles, List<DGraph> templateGraphs, int index) 
    {
        // Get a CDK IAtomContainer object from the SMILES string
        IAtomContainer iac = null;
        try {
            iac = smilesParser.parseSmiles(smiles);
        } catch (InvalidSmilesException e) {
            // Skip results that cannot be converted for whatever reason
            return null;
        }
        if (iac == null) {
            // Skip results that cannot be converted for whatever reason
            return null;
        }

        // Prepare molecular fragmentation
        MoleculeUtils.explicitHydrogens(iac);
        Boolean convertTo3D = gaSettings.getParameter(ParametersType.GA_PARAMS,
            GAParameters.SMIGENERATOR_SMILES_TO_3D);
        if (convertTo3D != null && convertTo3D)
        {
            SmilesTo3DConverter.Engine engine = gaSettings.getParameter(
                    ParametersType.GA_PARAMS,
                    GAParameters.SMIGENERATOR_SMILES_TO_3D_ENGINE);
            SmilesTo3DConverter smilesTo3DConverter = SmilesTo3DConverter.getInstance();
            try {
                iac = smilesTo3DConverter.smilesTo3DMolecule(smiles, engine);
            } catch (DENOPTIMException e) {
                return null;
            }
        }

        FragmentSpace fragSpace = gaSettings.getFragmentSpace();
        FragmenterParameters frgParams = gaSettings.getParameters(
                ParametersType.FRG_PARAMS);

        DGraph graph = null;
        if (templateGraphs == null)
        {
            try {
                graph = FragmenterTools.makeGraphFromFragmentationOfMol(
                    iac, frgParams, fragSpace, false);
            } catch (DENOPTIMException e) {
                return null;
            }
        } else {
            if (templateGraphs.size() == 1) {
                graph = parseAtomContainerToGraph(iac, templateGraphs.get(0), 
                    index, fragSpace, frgParams);
            } else if (templateGraphs.size() == 2) {
                graph = parseAtomContainerToLinkedGraph(iac, 
                    templateGraphs.get(0), templateGraphs.get(1), 
                    index, fragSpace, frgParams);
            } else {
                throw new IllegalStateException(
                    "Unexpected number of template graphs: " + templateGraphs.size());
            }
        }
        return graph;
    }

//------------------------------------------------------------------------------

    /**
     * Converts the given {@link IAtomContainer} to a {@link DGraph}.
     * @param iac The {@link IAtomContainer} to convert
     * @param scaffoldGraph The pre-existing graph structures (not null!).
     * @param index The index of the graph in the list of graphs. 
     * This is only meant for logging.    
     * @param fragSpace The {@link FragmentSpace} to use
     * @param frgParams The {@link FragmenterParameters} to use
     * @return The graph, or <code>null</code> when the {@link IAtomContainer} 
     * cannot be converted.
     */
    private DGraph parseAtomContainerToGraph(IAtomContainer iac, DGraph scaffoldGraph, 
        int index, FragmentSpace fragSpace, FragmenterParameters frgParams)
    {
        DGraph graph = null;

        // Run a template-based fragmentation to identify any pre-existing
        // graph structure to build on.
        try {
            graph = makeTemplatedGraph(iac, scaffoldGraph);
        } catch (DENOPTIMException e) {
            return null;
        } 

        // Since the scaffoldGraph is decorated with placeholder fragments,
        // we can use the placeholder class to identify attachment points.
        AttachmentPointQuery apQuery = new AttachmentPointQuery(null, null, null, 
            new APClassQuery(null, PLACEHOLDERAPCLASSNAME, null, null),
            null, null, null);
        List<AttachmentPoint> prePlaceholdingAPs = graph.findAPs(apQuery, gaSettings.getLogger());

        // The scaffold may have been matched by more than one substructure in
        // the atom container, se we take only one as a fragment and threat 
        // the others as simple fragments
        Vertex scaffoldFragment = null;
        List<AttachmentPoint> placeholdingAPs = new ArrayList<>();
        for (AttachmentPoint prePlaceholdingAP : prePlaceholdingAPs)
        {
            if (scaffoldFragment == null) {
                placeholdingAPs.add(prePlaceholdingAP);
                scaffoldFragment = prePlaceholdingAP.getLinkedAP().getOwner();
                continue;
            }
            if (prePlaceholdingAP.getLinkedAP().getOwner().equals(scaffoldFragment)) {
                placeholdingAPs.add(prePlaceholdingAP);
            }
        }

        // TODO: improve efficiency. Ideally, we should run a single round of 
        // SMARTS queries and reuse the matches, but we are not there yet.
        // So, we rely on multiple fragmentations, at least two based on same 
        // set of cutting rules, but run at different stages. Also We have the 
        // template-based fragmentations to identify parent(child) warheads. All of 
        // this substructure matching should run once on the initial atom container,
        // but without causing any breaking of the container. Then, the matches should 
        // be used to build fragments and subgraphs. The problem with this, is the 
        // handling of template Vertices (i.e., vertices that embed graphs), which
        // is now deeply embedded into the FragmenterTools.fragmentation() method.

        // Each placeholdingAPs is on a SUBGRAPH that we must try to chop further
        // ignoring any attempts to match the template in that subgraph.
        Map<Vertex,DGraph> replacements = new HashMap<>();
        Set<Vertex> visitedBranchSeeds = new HashSet<>();
        for (AttachmentPoint placeholdingAP : placeholdingAPs)
        {
            Vertex branchSeed = placeholdingAP.getOwner();
            if (visitedBranchSeeds.contains(branchSeed)) {
                continue;
            }

            // Get the subgraph away from the scaffold fragment
            Set<Vertex> branchVertices = new HashSet<>();
            branchVertices.add(branchSeed);
            DGraph.exploreGraph(
                branchSeed,
                new HashSet<Vertex>(Arrays.asList(scaffoldFragment)),
                branchVertices);

            DGraph preFragBranchSubgraph = graph.buildSubgraphFromMembers(branchVertices);
            IAtomContainer branchIAC;
            try {
                branchIAC = threeDimTreeBuilder.convertGraphTo3DAtomContainer(preFragBranchSubgraph, true);
            } catch (DENOPTIMException e) {
                // Cannot convert to 3D: abbandon
                return null;
            }

            DGraph postFragBranchSubgraph = null;
            try {
                FragmenterParameters branchFrgParams = (FragmenterParameters) frgParams.copy();
                branchFrgParams.setScaffoldingPolicy(ScaffoldingPolicy.NONE);
                postFragBranchSubgraph = FragmenterTools.makeGraphFromFragmentationOfMol(
                    branchIAC, branchFrgParams, fragSpace, false);
            } catch (DENOPTIMException e) {
                // Keep the original un-fragmented fragment, so do nothing.
            }
            if (postFragBranchSubgraph != null && postFragBranchSubgraph.getVertexList().size() > 1) {
                replacements.put(branchSeed, postFragBranchSubgraph);
            }
            visitedBranchSeeds.add(branchSeed);
        }

        // Replace un-fragmented fragments with the graphs resulting from fragmentation.
        for (Map.Entry<Vertex,DGraph> e : replacements.entrySet()) 
        {
            Vertex fragToReplace = e.getKey();
            DGraph incomingGraph = e.getValue();

            List<AttachmentPoint> placeholdingAPsOnIncGraph = new ArrayList<>();
            AttachmentPointQuery apQueryPrefix = new AttachmentPointQuery(null, null, null, 
                new APClassQuery(null, PLACEHOLDERAPCLASSNAME, null, null),
                null, null, null);
            placeholdingAPsOnIncGraph = incomingGraph.findAPs(apQueryPrefix, gaSettings.getLogger());

            APMapping apMapOldToIncoming = new APMapping();
            for (AttachmentPoint apOnIncGraph : placeholdingAPsOnIncGraph)
            {
                for (AttachmentPoint placeholdingAP : placeholdingAPs)
                {
                    if (placeholdingAP.getAPClass().equals(apOnIncGraph.getAPClass()))
                    {
                        apMapOldToIncoming.put(placeholdingAP, apOnIncGraph);
                        break;
                    }
                }
            }

            try {
                graph.replaceSubGraph(Arrays.asList(fragToReplace), incomingGraph, 
                    apMapOldToIncoming, fragSpace);
            } catch (DENOPTIMException e2) {
                return null;
            }
        }

        // Try to match cutting ruls onto the new system to assign a sensible
        // APClass to the placeholding APs.
        return assignAPClassesToPlaceholders(graph, fragSpace, frgParams);
    }

//------------------------------------------------------------------------------

    /**
     * Try to match cutting rules onto the new system to assign a sensible
     * APClass to the placeholding APs.
     * @param graph The graph to assign APClasses to
     */
    public DGraph assignAPClassesToPlaceholders(DGraph graph, 
        FragmentSpace fragSpace,
        FragmenterParameters frgParams) 
    {
        Map<String, List<MatchedBond>> matchedBonds = new HashMap<>();
        IAtomContainer wholeSystemIAC;
        try {
            wholeSystemIAC = threeDimTreeBuilder.convertGraphTo3DAtomContainer(
                graph, true);
            matchedBonds = FragmenterTools.getMatchingBondsAllInOne(wholeSystemIAC, 
                    frgParams.getCuttingRules(), gaSettings.getLogger());
        } catch (DENOPTIMException e) {
            // Cannot convert to 3D: abbandon
            return null;
        }

        // Collected the 4-tuples of related objects:
        // 0: the atom hosting the placeholding AP, we here
        // 1: the placeholderAPs, 
        // 2: the atom hosting the AP linked to the placeholder AP, 
        // 3: the AP linked to the placeholder AP.
        Map<IAtom, List<List<Object>>> fourTuplesByAtoms = new HashMap<>();
        Map<AttachmentPoint, List<Object>> fourTuplesByPlhAPs = new HashMap<>();
        for (IAtom atom : wholeSystemIAC.atoms())
        {
            Object atomProperty = atom.getProperty(DENOPTIMConstants.ATMPROPAPS);
            if (atomProperty == null || !(atomProperty instanceof List<?>)) {
                continue;
            }
            List<List<Object>> fourTuplesOnAtm = new ArrayList<>();
            for (AttachmentPoint ap : (List<AttachmentPoint>) atomProperty) 
            {
                if (ap.getAPClass().getRule().startsWith(PLACEHOLDERAPCLASSNAME)) 
                {
                    AttachmentPoint lnkAp = ap.getLinkedAP();
                    if (lnkAp == null) {
                        throw new IllegalStateException(
                            "Unexpected free placeholding AP.");
                    }

                    IAtom lnkAtm = null;
                    for (IAtom nbr : atom.neighbors())
                    {
                        Object nbrProperty = nbr.getProperty(DENOPTIMConstants.ATMPROPAPS);
                        if (nbrProperty == null || !(nbrProperty instanceof List<?>)) {
                            continue;
                        }
                        if (((List<AttachmentPoint>) nbrProperty).contains(lnkAp)) {
                            lnkAtm = nbr;
                            break;
                        }
                    }
                    if (lnkAtm == null) {
                        throw new IllegalStateException(
                        "Unexpected inability to find linked AP src atom.");
                    }

                    List<Object> fourTupleForThisAP = new ArrayList<>(4);
                    fourTupleForThisAP.add(atom);
                    fourTupleForThisAP.add(ap);
                    fourTupleForThisAP.add(lnkAtm);
                    fourTupleForThisAP.add(lnkAp);

                    fourTuplesOnAtm.add(fourTupleForThisAP);
                    fourTuplesByPlhAPs.put(ap, fourTupleForThisAP);
                }
            }
            if (!fourTuplesOnAtm.isEmpty()) {
                fourTuplesByAtoms.put(atom, fourTuplesOnAtm);
            }
        }

        // Collect the APClass assignments for the placeholding APs.
        // We use a "unmixable" APClass to avoid potentially
        // incompatible chemical environments to be flagged as 
        // compatible by assigning an APClass that does not reflect
        // their chemistry. If below we find that the chemistry
        // corresponds to a cuttable bond, then we get the appropriate
        // APclass, otherwise we keep the unmixable APClass.
        Map<AttachmentPoint, APClass> apcReassignements = new HashMap<>();
        for (IAtom atm : fourTuplesByAtoms.keySet())
        {
            for (List<Object> fourTuple : fourTuplesByAtoms.get(atm))
            {
                AttachmentPoint plhAP = (AttachmentPoint) fourTuple.get(1);
                if (!apcReassignements.containsKey(plhAP)) {
                    apcReassignements.put(plhAP, APClass.UNMIXABLE_APCLASS);
                }
            }
        }
    
        // First, try the APClass complementary to that of the linked AP.
        for (AttachmentPoint plhAP : apcReassignements.keySet())
        {
            APClass lnkAPClass = plhAP.getLinkedAP().getAPClass();
            List<MatchedBond> matchedBondsForRule = matchedBonds.get(lnkAPClass.getRule());
            if (matchedBondsForRule == null) {
                continue;
            }
            for (MatchedBond matchedBond : matchedBondsForRule) 
            {
                IAtom atm0 = matchedBond.getAtmSubClass0();
                IAtom atm1 = matchedBond.getAtmSubClass1();

                List<Object> fourTuple = fourTuplesByPlhAPs.get(plhAP);
                IAtom plhApAtm = (IAtom) fourTuple.get(0);
                IAtom lnkApAtm = (IAtom) fourTuple.get(2);
                if (plhApAtm.equals(atm0) && lnkApAtm.equals(atm1)
                    && lnkAPClass.equals(matchedBond.getRule().getAPClass1())) 
                {
                    apcReassignements.put(plhAP, matchedBond.getRule().getAPClass0());
                    removeFourTuple(fourTuple, fourTuplesByAtoms, fourTuplesByPlhAPs);
                    break;
                } else if (plhApAtm.equals(atm1) && lnkApAtm.equals(atm0)
                    && lnkAPClass.equals(matchedBond.getRule().getAPClass0())) 
                {
                    apcReassignements.put(plhAP, matchedBond.getRule().getAPClass1());
                    removeFourTuple(fourTuple, fourTuplesByAtoms, fourTuplesByPlhAPs);
                    break;
                }
            }
        }

        // Then, try any other compatible APClass for any left-over placeholding APs.
        for (String rule : matchedBonds.keySet()) 
        {
            if (fourTuplesByAtoms.isEmpty()) {
                break;
            }
            List<MatchedBond> matchedBondsForRule = matchedBonds.get(rule);
            for (MatchedBond matchedBond : matchedBondsForRule) 
            {
                if (fourTuplesByAtoms.isEmpty()) {
                    break;
                }
                IAtom atm0 = matchedBond.getAtmSubClass0();
                IAtom atm1 = matchedBond.getAtmSubClass1();
                
                IAtom atomWithPlhAP = null;
                IAtom atomWithLnkAP = null;
                int idxOfAtomWithPlhAP = -1;
                if (fourTuplesByAtoms.keySet().contains(atm0))
                {
                    idxOfAtomWithPlhAP = 0;
                    atomWithPlhAP = atm0;
                    atomWithLnkAP = atm1;
                } else if (fourTuplesByAtoms.keySet().contains(atm1)) {
                    idxOfAtomWithPlhAP = 1;
                    atomWithPlhAP = atm1;
                    atomWithLnkAP = atm0;
                } else {
                    continue;
                }

                // Now, the matchedBond uses the atom holding the placeholder AP,
                // but might be connecting it to another atom than the intended one.

                List<List<Object>> fourTuplesOnAtm = fourTuplesByAtoms.get(atomWithPlhAP);
                Iterator<List<Object>> fourTuples = fourTuplesOnAtm.iterator();
                while (fourTuples.hasNext())
                {
                    List<Object> fourTuple = fourTuples.next();
                    // Index 2 is the atom holding the linked AP. Index 3 is
                    // the linked AP itself.
                    if (!fourTuple.get(2).equals(atomWithLnkAP)) {
                        continue;
                    }

                    // Now, the matchedBond and the fourTuple describe the same AP pair
                    AttachmentPoint plhAP = (AttachmentPoint) fourTuple.get(1);
                    AttachmentPoint lnkAP = (AttachmentPoint) fourTuple.get(3);

                    // The matched bond joins the placeholder atom to the
                    // atom that holds the linked AP, so the AP class on this
                    // side of the cutting rule can replace the placeholder.
                    APClass apcForPlaceholder = idxOfAtomWithPlhAP == 0
                            ? matchedBond.getRule().getAPClass0()
                            : matchedBond.getRule().getAPClass1();
                    if (!fragSpace.getCompatibleAPClasses(apcForPlaceholder)
                            .contains(lnkAP.getAPClass())) {
                        continue;
                    }
                    apcReassignements.put(plhAP, apcForPlaceholder);
                    fourTuples.remove();
                    if (fourTuplesOnAtm.isEmpty()) {
                        fourTuplesByAtoms.remove(atomWithPlhAP);
                    }
                    break;
                }
            }
        }

        // Assign the APClasses to the placeholding APs.
        for (Map.Entry<AttachmentPoint, APClass> e : apcReassignements.entrySet())
        {
            AttachmentPoint plhAP = e.getKey();
            APClass apc = e.getValue();
            plhAP.setAPClass(apc);
        }

        return graph;
    }

//------------------------------------------------------------------------------

    /**
     * Removes one four-tuple from both indexes. The atom index stores a list
     * of four-tuples per atom; that outer list is removed once it is empty.
     * @param fourTuple the four-tuple to remove. Index 0 is the atom hosting
     * the placeholding AP, index 1 is the placeholding AP.
     * @param fourTuplesByAtoms four-tuples grouped by the atom that hosts the
     * placeholding AP.
     * @param fourTuplesByPlhAPs four-tuples indexed by the placeholding AP.
     */
    private static void removeFourTuple(List<Object> fourTuple,
            Map<IAtom, List<List<Object>>> fourTuplesByAtoms,
            Map<AttachmentPoint, List<Object>> fourTuplesByPlhAPs)
    {
        fourTuplesByPlhAPs.remove((AttachmentPoint) fourTuple.get(1));

        IAtom plhApAtm = (IAtom) fourTuple.get(0);
        List<List<Object>> fourTuplesOnAtm = fourTuplesByAtoms.get(plhApAtm);
        if (fourTuplesOnAtm == null) {
            return;
        }
        fourTuplesOnAtm.removeIf(stored -> stored == fourTuple);
        if (fourTuplesOnAtm.isEmpty()) {
            fourTuplesByAtoms.remove(plhApAtm);
        }
    }

//------------------------------------------------------------------------------

    /**
     * Converts a SMILES string to a {@link DGraph} that doe NOT include the
     * warheads given as parameters.
     * @param smiles The SMILES string
     * @param parentWarhead part of the graph that acts as parent to the linker.
     * @param childWarwead part of the graph that acts as child ofthe linker.
     * @param index The index of the graph in the list of graphs. 
     * This is only meant for logging.
     * @return The graph, or <code>null</code> when the SMILES string cannot be
     * converted.
     */
    private DGraph parseAtomContainerToLinkedGraph(IAtomContainer iac,
        DGraph parentWarhead, DGraph childWarhead, int index,
        FragmentSpace fragSpace, FragmenterParameters frgParams)
    {
        // Run a template-based fragmentation to identify any pre-existing
        // graph structure on the parent side
        DGraph parentSideGraph = null;
        try {
            parentSideGraph = makeTemplatedGraph(iac, parentWarhead);
        } catch (DENOPTIMException e) {
            return null;
        }
        if (parentSideGraph == null) 
        {
            // Cannot identify parent warhead: abbandon
            return null;
        }

        // Identify the whole linker+child graph. 
        // Even though the constraint to two warheads suggests we should always
        // get two vertices (parent and linker+child), the parent warhead might 
        // be matched multiple times, so we take the first match and collaps all 
        // the rest into the linker+child atom container for further fragmentation.
        AttachmentPoint linkerApOnParentGraph = null;
        AttachmentPoint parentApOnParentGraph = null;
        AttachmentPoint parentWarheadAP = null;
        APClass parentSideAPClass = null;
        try {
            parentSideAPClass = APClass.make("parentSide" + PLACEHOLDERAPCLASSNAME,0);
        } catch (DENOPTIMException e) {
            // Not possible 
            throw new IllegalStateException("Not possible to make parentSideAPClass: " 
                + e.getMessage());
        }
        for (AttachmentPoint ap : parentSideGraph.getAttachmentPoints())
        {
            if (ap.getAPClass().getRule().startsWith(PLACEHOLDERAPCLASSNAME))
            {
                // Rename the APClass to avoid clashes with the fragmentation 
                // on the child side.
                ap.setAPClass(parentSideAPClass);
                // And keep track of the AP on the parent graph:
                // we'll need it to replace the placeholder APs with the linker graph.
                linkerApOnParentGraph = ap;
                parentApOnParentGraph = ap.getLinkedAP();
                parentWarheadAP = (AttachmentPoint) parentApOnParentGraph.getProperty(
                    AttachmentPoint.APPROPMATCHEDAP);
                break;
            }
        }
        if (linkerApOnParentGraph == null) {
            // Cannot identify the AP on the first linker vertex: abbandon
            return null;
        }

        // Remove all the vertexes on the "parent side" of the linker's AP:
        // This way, if there are multiple matches of the parent, those
        // after the first are collapsed into the linker+child side and 
        // further fragmented.
        Vertex parentLinkedToLinker = parentApOnParentGraph.getOwner();
        Set<Vertex> parentSideVertices = new HashSet<>();
        parentSideVertices.add(parentLinkedToLinker);
        DGraph.exploreGraph(
            parentLinkedToLinker,
            new HashSet<Vertex>(Arrays.asList(linkerApOnParentGraph.getOwner())),
            parentSideVertices);
        for (Vertex v : parentSideVertices)
            parentSideGraph.removeVertex(v);

        IAtomContainer linkerAndChildIAC;
        try {
            linkerAndChildIAC = threeDimTreeBuilder.convertGraphTo3DAtomContainer(
                parentSideGraph, true);
        } catch (DENOPTIMException e) {
            // Cannot convert to 3D: abbandon
            return null;
        }
        if (linkerAndChildIAC == null) {
            // Cannot convert to 3D: abbandon
            return null;
        }

        // Fragment the linker+child system to isolate the (first) child component.
        DGraph childSideGraph = null;
        try {
            FragmenterParameters frgParsChildSide = new FragmenterParameters();
            frgParsChildSide.setScaffoldingPolicy(ScaffoldingPolicy.NONE);
            frgParsChildSide.setFragmentationTmpls(Arrays.asList(childWarhead));
            childSideGraph = FragmenterTools.makeGraphFromFragmentationOfMol(
                linkerAndChildIAC, 
                frgParsChildSide, fragSpace, false);
        } catch (DENOPTIMException e) {
            // Cannot identify child warhead: abbandon
            return null;
        }
        if (childSideGraph == null) 
        {
            // Cannot identify child warhead: abbandon
            return null;
        }
        
        // Identify the whole linker side, which we further fragment.
        // Again, the child warhead might be matched multiple 
        // times, so we take the first match and collaps all the rest into the
        // linker atom container for further fragmentation.
        AttachmentPoint linkerApOnChildGraph = null;
        AttachmentPoint childApOnChildGraph = null;
        AttachmentPoint childWarheadAP = null;
        for (AttachmentPoint ap : childSideGraph.getAttachmentPoints())
        {
            // this is why we need to rename the APClass on the linker
            // otherwise we would match it here.
            if (ap.getAPClass().getRule().startsWith(PLACEHOLDERAPCLASSNAME))
            {
                // We take only the first, as others matches of the child
                // are collapsed into the linker+child vertex.
                linkerApOnChildGraph = ap;
                childApOnChildGraph = ap.getLinkedAP();
                childWarheadAP = (AttachmentPoint) childApOnChildGraph.getProperty(
                    AttachmentPoint.APPROPMATCHEDAP);
                break;
            }
        }
        if (linkerApOnChildGraph == null) {
            // Cannot identify the AP on the first linker vertex: abbandon
            return null;
        }
        
        // Remove all the vertexes on the "child side" of the linker's AP:
        // This way, if there are multiple matches of the child, those
        // after the first are collapsed into the linker side and 
        // further fragmented.
        @SuppressWarnings("null")
        Vertex childLinkedToLinker = childApOnChildGraph.getOwner();
        Set<Vertex> childSideVertices = new HashSet<>();
        childSideVertices.add(childLinkedToLinker);
        DGraph.exploreGraph(
            childLinkedToLinker,
            new HashSet<Vertex>(Arrays.asList(linkerApOnChildGraph.getOwner())),
            childSideVertices);
        for (Vertex v : childSideVertices)
            childSideGraph.removeVertex(v);

        IAtomContainer linkerIAC;
        try {
            linkerIAC = threeDimTreeBuilder.convertGraphTo3DAtomContainer(
                childSideGraph, true);
        } catch (DENOPTIMException e) {
            // Cannot convert to 3D: abbandon
            return null;
        }
        if (linkerIAC == null) {
            // Cannot convert to 3D: abbandon
            return null;
        }

        DGraph linkerGraph = null;
        try {
            FragmenterParameters frgParamsNoScaffolding = 
                new FragmenterParameters();
            frgParamsNoScaffolding.setCuttingRules(frgParams.getCuttingRules());
            frgParamsNoScaffolding.setScaffoldingPolicy(ScaffoldingPolicy.NONE);
            linkerGraph = FragmenterTools.makeGraphFromFragmentationOfMol(
                linkerIAC, frgParamsNoScaffolding, fragSpace, false);
        } catch (DENOPTIMException e) {
            // Keep the original un-fragmented fragment, so do nothing.
        }
        if (linkerGraph == null)
        {
            linkerGraph = new DGraph();
            try {
                linkerGraph.addVertex(new Fragment(linkerIAC, BBType.FRAGMENT));
            } catch (DENOPTIMException e) {
                throw new IllegalStateException("Not possible to clone vertex: " 
                    + e.getMessage());
            }
        }

        // Record the matched AP from the input warhead subgraphs (we'll
        // need it for installing the linker in the correct direction) and
        // attach temporary warheads so the junction bonds are real chemistry
        // that cutting rules can match when assigning APClasses.
        // The parent-side class was renamed only to keep it distinct during
        // child-side fragmentation. Assignment recognizes placeholding APs by
        // the placeholder prefix, so restore that prefix before attaching.
        List<Vertex> tmpWarheadVertices = new ArrayList<>();
        try {
            for (AttachmentPoint ap : linkerGraph.getAttachmentPoints())
            {
                if (ap.getAPClass().getRule().startsWith(PLACEHOLDERAPCLASSNAME))
                {
                    ap.setProperty(AttachmentPoint.APPROPMATCHEDAP, childWarheadAP);
                    List<Vertex> added = attachWarheadCopy(linkerGraph, ap,
                            childWarhead, childWarheadAP);
                    if (added == null) {
                        return null;
                    }
                    tmpWarheadVertices.addAll(added);
                } else if (ap.getAPClass().equals(parentSideAPClass))
                {
                    ap.setProperty(AttachmentPoint.APPROPMATCHEDAP, parentWarheadAP);
                    try {
                        ap.setAPClass(APClass.make(
                                PLACEHOLDERAPCLASSNAME + "_parent", 0));
                    } catch (DENOPTIMException e) {
                        throw new IllegalStateException(
                                "Not possible to make parent placeholder APClass: "
                                + e.getMessage());
                    }
                    List<Vertex> added = attachWarheadCopy(linkerGraph, ap,
                            parentWarhead, parentWarheadAP);
                    if (added == null) {
                        return null;
                    }
                    tmpWarheadVertices.addAll(added);
                }
            }

            if (assignAPClassesToPlaceholders(linkerGraph, fragSpace,
                    frgParams) == null) {
                return null;
            }
            return linkerGraph;
        } catch (DENOPTIMException e) {
            return null;
        } finally {
            for (Vertex tmpVertex : tmpWarheadVertices) {
                linkerGraph.removeVertex(tmpVertex);
            }
        }
    }

//------------------------------------------------------------------------------

    /**
     * Attaches a copy of a warhead to one attachment point of the linker.
     * The copy is connected at the warhead attachment point that corresponds
     * to {@code warheadAp}. A placeholder cap occupying that attachment point
     * is removed first, so the new bond joins the linker to the warhead atom.
     * @param linkerGraph graph that receives the warhead copy.
     * @param linkerAp attachment point on {@code linkerGraph} used for the
     * connection.
     * @param warhead warhead graph to copy. Not modified.
     * @param warheadAp attachment point on {@code warhead} that defines where
     * the copy is connected.
     * @return the vertices added to {@code linkerGraph}, or {@code null} when
     * the warhead attachment point cannot be used.
     * @throws DENOPTIMException when the copy cannot be appended.
     */
    private static List<Vertex> attachWarheadCopy(DGraph linkerGraph,
            AttachmentPoint linkerAp, DGraph warhead, AttachmentPoint warheadAp)
            throws DENOPTIMException
    {
        if (warhead == null || warheadAp == null || warheadAp.getOwner() == null) {
            return null;
        }
        DGraph warheadCopy = warhead.clone();
        Vertex ownerOnCopy = warheadCopy.getVertexWithId(
                warheadAp.getOwner().getVertexId());
        if (ownerOnCopy == null) {
            return null;
        }
        int apIndex = warheadAp.getIndexInOwner();
        if (apIndex < 0 || apIndex >= ownerOnCopy.getNumberOfAPs()) {
            return null;
        }
        AttachmentPoint connectionOnCopy = ownerOnCopy.getAP(apIndex);
        if (!connectionOnCopy.isAvailable()) {
            AttachmentPoint linked = connectionOnCopy.getLinkedAP();
            if (linked == null || !linked.getAPClass().getRule()
                    .startsWith(PLACEHOLDERAPCLASSNAME)) {
                return null;
            }
            warheadCopy.removeVertex(linked.getOwner());
        }
        if (!connectionOnCopy.isAvailable()) {
            return null;
        }
        List<Vertex> added = new ArrayList<>(warheadCopy.getVertexList());
        linkerGraph.appendGraphOnAP(linkerAp, connectionOnCopy,
                connectionOnCopy.getBondType());
        return added;
    }

//------------------------------------------------------------------------------

    /**
     * Produced a graph using the scaffoldGraph as a template.
     * Settings other than the fragmentation template are taken from the
     * {@link GAParameters} given when this client was created. The copy is
     * independent, so installing {@code scaffoldGraph} does not alter that
     * shared configuration.
     * @param iac the molecule to fragment
     * @param scaffoldGraph the graph template
     * @return the graph produced using the scaffoldGraph as a template.
     * @throws DENOPTIMException 
     */
    private DGraph makeTemplatedGraph(IAtomContainer iac, DGraph scaffoldGraph) 
        throws DENOPTIMException
    {
        GAParameters settingsCopy = (GAParameters) gaSettings.copy();
        FragmenterParameters frgParams = settingsCopy.getParameters(
                ParametersType.FRG_PARAMS);
        frgParams.setFragmentationTmpls(Arrays.asList(scaffoldGraph));

        // We need to make the matching of the temolate unique to avoid
        // ambiguity in deciding which match is the one to use.
        frgParams.setAllowMultipleMatches(false);
        frgParams.multiMatchSelectionCriteria.add(new ObjectPair(
                FragmenterParameters.MultiMatchSelectionCriterion.LARGEST_PLACEHOLDERS,
                new AttachmentPointQuery(null, null, 
                    new APClassQuery(null, 
                        PLACEHOLDERAPCLASSNAME, 
                        null,
                        null),
                    null, null, null)));

        // NB: we want to retain the AP properties because they give up the
        // mapping between APs in the template graph and APs in the resulting graph.
        return FragmenterTools.makeGraphFromFragmentationOfMol(iac, frgParams,
                settingsCopy.getFragmentSpace(), false);
    }

//------------------------------------------------------------------------------

    /**
     * Returns the configuration loaded for this client, or the defaults when
     * no configuration file was given.
     */
    private RequestFormulation formulation()
    {
        return requestFormulation == null
                ? RequestFormulation.defaults()
                : requestFormulation;
    }

//------------------------------------------------------------------------------

    /**
     * Formulates the request to be sent to the server.
     * {@code request.template} is copied first. {@code request.form} then
     * places {@code rnd_seed}, {@code response_size}, and, when {@code inputs} is
     * not empty, {@code inputs}. With no configuration file, those values
     * are written at {@code /seed}, {@code /parameters/num_smiles}, and
     * {@code /parameters/smiles}. A linker input is already formatted with
     * {@code warheads} before it reaches this method.
     * @param inputs SMILES strings with attachment points, or two warheads in
     * the case of linker generation. May be empty.
     * @param n the number of candidates to generate.
     * @param randomSeed the seed sent to the generator.
     * @return The request as a JSON string.
     */
    public String formulateRequest(List<String> inputs, int n, int randomSeed)
    {
        RequestFormulation formulation = formulation();
        JsonObject jsonObj = formulation.template.deepCopy();
        int totalNumMols = calculateResponseSizePerRequest(inputs, n);

        if (formulation.form.containsKey(RequestFormulation.RND_SEED))
        {
            RequestFormulation.addAtPointer(jsonObj,
                    formulation.form.get(RequestFormulation.RND_SEED),
                    new JsonPrimitive(randomSeed));
        }
        if (formulation.form.containsKey(RequestFormulation.RESPONSE_SIZE))
        {
            RequestFormulation.addAtPointer(jsonObj,
                    formulation.form.get(RequestFormulation.RESPONSE_SIZE),
                    new JsonPrimitive(totalNumMols));
        }
        if (formulation.form.containsKey(RequestFormulation.INPUTS)
                && inputs != null && !inputs.isEmpty())
        {
            JsonArray inputValues = new JsonArray();
            for (String oneInput : inputs)
            {
                inputValues.add(oneInput);
            }
            RequestFormulation.addAtPointer(jsonObj,
                    formulation.form.get(RequestFormulation.INPUTS), inputValues);
        }
        return jsonConverter.toJson(jsonObj);
    }

//------------------------------------------------------------------------------

    /**
     * Template and forms used to exchange one SMILES-generator call.
     * {@code form} maps a value DENOPTIM supplies ({@code rnd_seed},
     * {@code response_size}, {@code inputs}) to a
     * <a href="https://datatracker.ietf.org/doc/html/rfc6901">JSON Pointer</a>
     * in the request. {@code warheads} in that form is the format of one
     * linker input, with {@code {parent}} and {@code {child}} in place of
     * the two warhead SMILES. {@code responseForm} maps {@code scaffold} and
     * {@code warheads} to a JSON Pointer in each molecule of the answer.
     * An omitted request form uses {@code /seed},
     * {@code /parameters/num_smiles}, and {@code /parameters/smiles}.
     * An omitted {@code warheads} format is {@code {parent}|{child}}.
     * An omitted response form uses {@code /Scaffold} and {@code /Warheads}.
     * A form that is present lists only the pointer names to use.
     */
    static final class RequestFormulation
    {
        static final String RND_SEED = "rnd_seed";

        static final String RESPONSE_SIZE = "response_size";

        static final String INPUTS = "inputs";

        static final String SCAFFOLD = "scaffold";

        static final String WARHEADS = "warheads";

        static final String PARENT_PLACEHOLDER = "{parent}";

        static final String CHILD_PLACEHOLDER = "{child}";

        static final String DEFAULT_WARHEADS_FORMAT = "{parent}|{child}";

        private static final List<String> REQUEST_FIELDS = Arrays.asList(
                RND_SEED, RESPONSE_SIZE, INPUTS, WARHEADS);

        private static final List<String> RESPONSE_FIELDS = Arrays.asList(
                SCAFFOLD, WARHEADS);

        final JsonObject template;

        final Map<String, String> form;

        final Map<String, String> responseForm;

        final String warheadsFormat;

        private RequestFormulation(JsonObject template, Map<String, String> form,
                Map<String, String> responseForm, String warheadsFormat)
        {
            this.template = template;
            this.form = form;
            this.responseForm = responseForm;
            this.warheadsFormat = warheadsFormat;
        }

        static RequestFormulation defaults()
        {
            return new RequestFormulation(new JsonObject(), defaultForm(),
                    defaultResponseForm(), DEFAULT_WARHEADS_FORMAT);
        }

        static RequestFormulation fromJson(JsonObject root)
        {
            if (root == null || (!root.has("request") && !root.has("response")))
            {
                JsonObject template = root == null
                        ? new JsonObject()
                        : root.deepCopy();
                Map<String, String> form = defaultForm();
                checkFormAgainstTemplate(form, template);
                return new RequestFormulation(template, form,
                        defaultResponseForm(), DEFAULT_WARHEADS_FORMAT);
            }
            for (String key : root.keySet())
            {
                if (!"request".equals(key) && !"response".equals(key))
                {
                    throw new IllegalArgumentException(
                            "Unknown member '" + key
                            + "' in the SMILES generator configuration. "
                            + "Expected 'request' and 'response'.");
                }
            }
            JsonObject template = new JsonObject();
            Map<String, String> form = null;
            String warheadsFormat = DEFAULT_WARHEADS_FORMAT;
            if (root.has("request"))
            {
                if (!root.get("request").isJsonObject())
                {
                    throw new IllegalArgumentException(
                            "SMILES generator configuration member 'request' "
                            + "must be a JSON object.");
                }
                JsonObject request = root.getAsJsonObject("request");
                for (String key : request.keySet())
                {
                    if ("template".equals(key))
                    {
                        if (!request.get(key).isJsonObject())
                        {
                            throw new IllegalArgumentException(
                                    "SMILES generator configuration member "
                                    + "'request.template' must be a JSON object.");
                        }
                        template = request.getAsJsonObject(key).deepCopy();
                    }
                    else if ("form".equals(key))
                    {
                        form = parseRequestForm(request.get(key));
                        if (form.containsKey(WARHEADS))
                        {
                            warheadsFormat = form.remove(WARHEADS);
                        }
                    }
                    else
                    {
                        throw new IllegalArgumentException(
                                "Unknown member 'request." + key
                                + "' in the SMILES generator configuration. "
                                + "Expected 'template' and 'form'.");
                    }
                }
            }
            Map<String, String> responseForm = null;
            if (root.has("response"))
            {
                if (!root.get("response").isJsonObject())
                {
                    throw new IllegalArgumentException(
                            "SMILES generator configuration member 'response' "
                            + "must be a JSON object.");
                }
                JsonObject response = root.getAsJsonObject("response");
                for (String key : response.keySet())
                {
                    if ("form".equals(key))
                    {
                        responseForm = parseForm(response.get(key),
                                RESPONSE_FIELDS, "scaffold, warheads");
                    }
                    else
                    {
                        throw new IllegalArgumentException(
                                "Unknown member 'response." + key
                                + "' in the SMILES generator configuration. "
                                + "Expected 'form'.");
                    }
                }
            }
            if (form == null)
            {
                form = defaultForm();
            }
            if (responseForm == null)
            {
                responseForm = defaultResponseForm();
            }
            checkFormAgainstTemplate(form, template);
            return new RequestFormulation(template, form, responseForm,
                    warheadsFormat);
        }

        /**
         * Writes {@code parent} and {@code child} into {@link #warheadsFormat}.
         */
        String formatWarheads(String parent, String child)
        {
            return warheadsFormat
                    .replace(PARENT_PLACEHOLDER, parent)
                    .replace(CHILD_PLACEHOLDER, child);
        }

        /**
         * Splits a linker input into parent and child SMILES. Returns
         * {@code null} when {@code input} does not match {@link #warheadsFormat}.
         */
        String[] splitWarheads(String input)
        {
            if (input == null)
            {
                return null;
            }
            int parentAt = warheadsFormat.indexOf(PARENT_PLACEHOLDER);
            int childAt = warheadsFormat.indexOf(CHILD_PLACEHOLDER);
            boolean parentFirst = parentAt < childAt;
            String firstPlaceholder = parentFirst
                    ? PARENT_PLACEHOLDER : CHILD_PLACEHOLDER;
            String secondPlaceholder = parentFirst
                    ? CHILD_PLACEHOLDER : PARENT_PLACEHOLDER;
            int firstAt = warheadsFormat.indexOf(firstPlaceholder);
            int secondAt = warheadsFormat.indexOf(secondPlaceholder);
            String prefix = warheadsFormat.substring(0, firstAt);
            String separator = warheadsFormat.substring(
                    firstAt + firstPlaceholder.length(), secondAt);
            String suffix = warheadsFormat.substring(
                    secondAt + secondPlaceholder.length());
            if (!input.startsWith(prefix) || !input.endsWith(suffix)
                    || input.length() < prefix.length() + suffix.length())
            {
                return null;
            }
            String middle = input.substring(prefix.length(),
                    input.length() - suffix.length());
            int separatorAt = middle.indexOf(separator);
            if (separatorAt < 0)
            {
                return null;
            }
            String first = middle.substring(0, separatorAt);
            String second = middle.substring(separatorAt + separator.length());
            if (first.isEmpty() || second.isEmpty())
            {
                return null;
            }
            if (parentFirst)
            {
                return new String[] {first, second};
            }
            return new String[] {second, first};
        }

        /**
         * Returns the input string a molecule reports, or {@code null} when
         * neither the scaffold nor the warheads pointer is present. The
         * scaffold pointer is used when both are present.
         */
        String reportedInput(JsonObject molecule)
        {
            String scaffold = stringAt(molecule, responseForm.get(SCAFFOLD));
            if (scaffold != null)
            {
                return scaffold;
            }
            return stringAt(molecule, responseForm.get(WARHEADS));
        }

        private String stringAt(JsonObject molecule, String pointer)
        {
            if (pointer == null)
            {
                return null;
            }
            JsonElement value = getAtPointer(molecule, pointer);
            if (value == null || value.isJsonNull())
            {
                return null;
            }
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
            {
                throw new IllegalArgumentException(
                        "JSON Pointer '" + pointer
                        + "' in a SMILES generator answer must be a string.");
            }
            return value.getAsString();
        }

        private static Map<String, String> defaultForm()
        {
            Map<String, String> form = new HashMap<>();
            form.put(RND_SEED, "/seed");
            form.put(RESPONSE_SIZE, "/parameters/num_smiles");
            form.put(INPUTS, "/parameters/smiles");
            return form;
        }

        private static Map<String, String> defaultResponseForm()
        {
            Map<String, String> form = new HashMap<>();
            form.put(SCAFFOLD, "/Scaffold");
            form.put(WARHEADS, "/Warheads");
            return form;
        }

        private static Map<String, String> parseRequestForm(JsonElement formElement)
        {
            Map<String, String> form = parseForm(formElement, REQUEST_FIELDS,
                    "rnd_seed, response_size, inputs, warheads", true);
            return form;
        }

        private static Map<String, String> parseForm(JsonElement formElement,
                List<String> accepted, String acceptedNames)
        {
            return parseForm(formElement, accepted, acceptedNames, false);
        }

        private static Map<String, String> parseForm(JsonElement formElement,
                List<String> accepted, String acceptedNames,
                boolean warheadsIsFormat)
        {
            if (formElement == null || !formElement.isJsonObject())
            {
                throw new IllegalArgumentException(
                        "A SMILES generator form must be a JSON object.");
            }
            Map<String, String> form = new HashMap<>();
            for (Map.Entry<String, JsonElement> entry
                    : formElement.getAsJsonObject().entrySet())
            {
                String field = entry.getKey();
                if (!accepted.contains(field))
                {
                    throw new IllegalArgumentException(
                            "Unknown field '" + field
                            + "' in a SMILES generator form. Expected one of "
                            + acceptedNames + ".");
                }
                JsonElement pointerElement = entry.getValue();
                if (pointerElement == null || !pointerElement.isJsonPrimitive()
                        || !pointerElement.getAsJsonPrimitive().isString())
                {
                    throw new IllegalArgumentException(
                            "JSON Pointer for '" + field + "' must be a string.");
                }
                String value = pointerElement.getAsString();
                if (warheadsIsFormat && WARHEADS.equals(field))
                {
                    checkWarheadsFormat(value);
                }
                else
                {
                    pointerTokens(value);
                }
                form.put(field, value);
            }
            return form;
        }

        private static void checkWarheadsFormat(String format)
        {
            int parentAt = format.indexOf(PARENT_PLACEHOLDER);
            int childAt = format.indexOf(CHILD_PLACEHOLDER);
            if (parentAt < 0 || childAt < 0
                    || format.indexOf(PARENT_PLACEHOLDER,
                            parentAt + PARENT_PLACEHOLDER.length()) >= 0
                    || format.indexOf(CHILD_PLACEHOLDER,
                            childAt + CHILD_PLACEHOLDER.length()) >= 0)
            {
                throw new IllegalArgumentException(
                        "Request form 'warheads' must contain '{parent}' and "
                        + "'{child}' once each. Found '" + format + "'.");
            }
            String withoutPlaceholders = format
                    .replace(PARENT_PLACEHOLDER, "")
                    .replace(CHILD_PLACEHOLDER, "");
            if (withoutPlaceholders.contains("{")
                    || withoutPlaceholders.contains("}"))
            {
                throw new IllegalArgumentException(
                        "Request form 'warheads' may use only '{parent}' and "
                        + "'{child}'. Found '" + format + "'.");
            }
            int firstAt = Math.min(parentAt, childAt);
            int secondAt = Math.max(parentAt, childAt);
            String firstPlaceholder = parentAt < childAt
                    ? PARENT_PLACEHOLDER : CHILD_PLACEHOLDER;
            String separator = format.substring(
                    firstAt + firstPlaceholder.length(), secondAt);
            if (separator.isEmpty())
            {
                throw new IllegalArgumentException(
                        "Request form 'warheads' must separate '{parent}' and "
                        + "'{child}'. Found '" + format + "'.");
            }
        }

        private static void checkFormAgainstTemplate(Map<String, String> form,
                JsonObject template)
        {
            for (String pointer : form.values())
            {
                assertPointerFits(template, pointer);
            }
        }

        /**
         * Returns the value at {@code pointer}, or {@code null} when any
         * object along the path is missing.
         */
        static JsonElement getAtPointer(JsonObject root, String pointer)
        {
            List<String> tokens = pointerTokens(pointer);
            JsonElement current = root;
            for (String key : tokens)
            {
                if (current == null || !current.isJsonObject()
                        || !current.getAsJsonObject().has(key)
                        || current.getAsJsonObject().get(key).isJsonNull())
                {
                    return null;
                }
                current = current.getAsJsonObject().get(key);
            }
            return current;
        }

        /**
         * Writes {@code value} at {@code pointer}, creating missing objects
         * along the path. The pointer must be a JSON Pointer to an object
         * member.
         */
        static void addAtPointer(JsonObject root, String pointer,
                JsonElement value)
        {
            List<String> tokens = pointerTokens(pointer);
            JsonObject current = root;
            for (int i = 0; i < tokens.size() - 1; i++)
            {
                String key = tokens.get(i);
                if (!current.has(key) || current.get(key).isJsonNull())
                {
                    JsonObject child = new JsonObject();
                    current.add(key, child);
                    current = child;
                }
                else if (!current.get(key).isJsonObject())
                {
                    throw new IllegalArgumentException(
                            "JSON Pointer '" + pointer
                            + "' crosses a value that is not a JSON object.");
                }
                else
                {
                    current = current.getAsJsonObject(key);
                }
            }
            current.add(tokens.get(tokens.size() - 1), value);
        }

        private static void assertPointerFits(JsonObject template, String pointer)
        {
            List<String> tokens = pointerTokens(pointer);
            JsonObject current = template;
            for (int i = 0; i < tokens.size() - 1; i++)
            {
                String key = tokens.get(i);
                if (!current.has(key) || current.get(key).isJsonNull())
                {
                    return;
                }
                if (!current.get(key).isJsonObject())
                {
                    throw new IllegalArgumentException(
                            "JSON Pointer '" + pointer
                            + "' crosses a value that is not a JSON object "
                            + "in request.template.");
                }
                current = current.getAsJsonObject(key);
            }
        }

        private static List<String> pointerTokens(String pointer)
        {
            if (pointer == null || !pointer.startsWith("/") || pointer.equals("/"))
            {
                throw new IllegalArgumentException(
                        "Request form value must be a JSON Pointer to a member, "
                        + "for example '/parameters/num_smiles'. Found '"
                        + pointer + "'.");
            }
            String[] raw = pointer.substring(1).split("/", -1);
            List<String> tokens = new ArrayList<>();
            for (String token : raw)
            {
                if (token.isEmpty())
                {
                    throw new IllegalArgumentException(
                            "JSON Pointer '" + pointer
                            + "' contains an empty token.");
                }
                tokens.add(unescapePointerToken(token, pointer));
            }
            return tokens;
        }

        private static String unescapePointerToken(String token, String pointer)
        {
            StringBuilder unescaped = new StringBuilder();
            for (int i = 0; i < token.length(); i++)
            {
                char c = token.charAt(i);
                if (c != '~')
                {
                    unescaped.append(c);
                    continue;
                }
                if (i + 1 >= token.length())
                {
                    throw new IllegalArgumentException(
                            "JSON Pointer '" + pointer
                            + "' ends with an incomplete escape.");
                }
                char next = token.charAt(++i);
                if (next == '0')
                {
                    unescaped.append('~');
                }
                else if (next == '1')
                {
                    unescaped.append('/');
                }
                else
                {
                    throw new IllegalArgumentException(
                            "JSON Pointer '" + pointer
                            + "' contains an invalid escape '~" + next + "'.");
                }
            }
            return unescaped.toString();
        }
    }

//------------------------------------------------------------------------------

    /**
     * Calculates the number of molecules to request to the server.
     * Since SMILES generator generates a number of molecules per each input, we want to 
     * adjust the request to the number of inputs to avoid generating too many
     * molecules just to trash them.
     * @param inputs the input strings based on SMILES with attachment points
     * @param n the number of candidates to generate.
     * @return the number of molecules to request.
     */
    static int calculateResponseSizePerRequest(List<String> inputs, int n)
    {
        if (inputs == null || inputs.isEmpty())
        {
            return n;
        }
        int numInputs = inputs.size();
        return (int) (((long) n + numInputs - 1) / numInputs);
    }

//------------------------------------------------------------------------------

    /**
     * Sends the given request to the socket server and waits for the answer, 
     * which is then processed and returned.
     * @param requestAsJSONString the request as a JSON string.
     * @return the answer from the socket server as a JSON object, or 
     * <code>null</code> if we did not get an answer, for example because the 
     * server looses connection or gets shut down.
     * @throws IOException if an I/O error occurs
     * @throws ClientException 
     */
    private JsonObject sendRequest(String requestAsJSONString) 
            throws IOException, JsonSyntaxException, ClientException
    {
        JsonObject answer = null;
        if (gaSettings.containsParameters(ParametersType.GO_PARAMS)) 
        {
            // For testing purposes, this bypasses the actual call to SMILES generator's 
            // server by retrieving the answer from the file specified in the settings.
            GeneOpsRunnerParameters goParams = (GeneOpsRunnerParameters) 
                gaSettings.getParameters(ParametersType.GO_PARAMS);
            String answerFileName = goParams.getPrecomputedSMIGeneratorAnswerFile();
            if (answerFileName != null && !answerFileName.isEmpty()) 
            {
                File answerFile = new File(answerFileName);
                answer = jsonConverter.fromJson(new FileReader(answerFile), 
                    JsonObject.class);
                return answer;
            }
        }

        Socket socket;
        try
        {
            socket = new Socket(hostname, port);
        } catch (IOException e1)
        {
            throw new ClientException("Could not connect to socket", e1);
        }
        
        Runtime.getRuntime().addShutdownHook(new Thread(){public void run(){
            try {
                socket.close();
            } catch (IOException e) { /* failed */ }
        }});
        
        PrintWriter writerToSocket;
        try
        {
            OutputStream outputSocket = socket.getOutputStream();
            writerToSocket = new PrintWriter(outputSocket, true);
        } catch (IOException e1)
        {
            try
            {
                socket.close();
            } catch (IOException e)
            {
                e.printStackTrace();
            }
            throw new ClientException("Could not connect to socket",e1);
        }
        
        BufferedReader readerFromSocket;
        try
        {
            InputStream inputFromSocket = socket.getInputStream();
            readerFromSocket = new BufferedReader(new InputStreamReader(inputFromSocket));
        } catch (IOException e1)
        {
            try
            {
                socket.close();
            } catch (IOException e)
            {
                e.printStackTrace();
            }
            throw new ClientException("Could not read from socket",e1);
        }

        // Here we send the request to the socket
        writerToSocket.println(requestAsJSONString);
        try
        {
            socket.shutdownOutput();
        } catch (IOException e1)
        {
            try
            {
                socket.close();
            } catch (IOException e)
            {
                // At this point the socket is probably closed already...
            }
            throw new ClientException("Could not half-close socket from "
                    + this.getClass().getName(),e1);
        }
        
        // Read and process the answer from the socket
        try {
            answer = jsonConverter.fromJson(readerFromSocket.readLine(), 
                    JsonObject.class);

            // Answer may be null if the server looses connection or gets shut down.
            // We behave as a filed attempt, but do not throw to allow further attempts.
            if (answer != null)
            {
                if (!(answer.has("status")))
                {
                    throw new Error("Socket server replied without "
                            + "including " + "status" + " member. " 
                            + "Something is badly wrong: aborting! " + answer.toString());
                }
                if (!answer.get("status").getAsString().equalsIgnoreCase("SUCCESS")
                    && !answer.get("status").getAsString().equalsIgnoreCase("ERROR"))
                {
                    // Only when the status is neither SUCCESS nor ERROR, we throw an error.
                    throw new Error("Socket server replied but with status=" 
                            + answer.get("status") + ". " 
                            + "Something is badly wrong: aborting! " + answer.toString());
                }
            }
        } catch (JsonSyntaxException e) {
            throw new Error("Socket server replied with invalid JSON: " + e.getMessage());
        } catch (IOException e) {
            throw new ClientException("Error reading from socket.", e);
        }
        
        try
        {
            socket.close();
        } catch (IOException e) {
            throw new ClientException("Could not close socket.", e);
        }
        return answer;
    }

//------------------------------------------------------------------------------

    /**
     * Gets the scaffolds SMILES strings from the GA settings.
     * @param settings the GA settings.
     * @return the scaffolds SMILES strings or null if no scaffolds are available.
     */
    public Map<String, List<DGraph>> getSMILESToDGraphMapForScaffolds(GAParameters settings)
    {
        FragmentSpace fragSpace = settings.getFragmentSpace();

        Map<String, List<DGraph>> smilesDGraphMap = new HashMap<String, List<DGraph>>();
        if (fragSpace != null && fragSpace.getScaffoldLibrary() != null 
                && !fragSpace.getScaffoldLibrary().isEmpty()) 
        {
            List<Vertex> scaffolds = fragSpace.getScaffoldLibrary();
            for (int i = 0; i < scaffolds.size(); i++)
            {
                Vertex scafVertex = fragSpace.makeVertexFromLLibrary( 
                        BBType.SCAFFOLD, i);

                if (!scafVertex.containsAtoms())
                    continue;

                // Make a graph where all APs on the scaffold are saturated with
                // attachment point placeholder pseudoatom R.
                DGraph graph = new DGraph();
                String smiles = null;
                try {
                    graph.addVertex(scafVertex);
                    smiles = addAPPlaceHoldersAndGetSMILES(graph, settings);
                    smilesDGraphMap.put(smiles, Arrays.asList(graph));
                } catch (Exception e) {
                    settings.getLogger().log(Level.WARNING, 
                        "Scaffold decorated with AP placeholders "
                        + "could not be converted to SMILES. Skipping scaffold "
                        + "for de novo generation with SMILES generator.");
                    continue;
                }
            }
        }

        if (smilesDGraphMap.size() > 0) {
            return smilesDGraphMap;
        }
        return null;
    }

//------------------------------------------------------------------------------

    /**
     * Gets the SMILES strings for the corresponding graph.
     * @param graph the graph to convert to SMILES.
     * @param settings the GA settings.
     * @return the scaffolds SMILES strings or null if no scaffolds are available.
     */
    public String addAPPlaceHoldersAndGetSMILES(DGraph graph, GAParameters settings)
        throws DENOPTIMException
    {
        addCapOnAllFreeAPs(graph);

        IAtomContainer mol = threeDimTreeBuilder.convertGraphTo3DAtomContainer(graph,true);
        
        return MoleculeUtils.getSMILESForMolecule(mol, true, settings.getLogger());
    }

//------------------------------------------------------------------------------

    private void addCapOnAllFreeAPs(DGraph graph) throws DENOPTIMException
    {
        int apId = -1;
        // NB: we add vertexes, so work on the initial list of vertexes
        List<Vertex> vertices = new ArrayList<>(graph.getVertexList());
        for (Vertex curVertex : vertices)
        {
            for (AttachmentPoint curDap : curVertex.getAttachmentPoints())
            {
                if (curDap.isAvailableThroughout())
                {
                    Vertex capVrtx = getAPPlaceHolder(apId++);
                    curVertex.getGraphOwner().appendVertexOnAP(curDap, capVrtx.getAP(0));
                }
            }
        }
    }

//------------------------------------------------------------------------------

    /**
     * Gets a placeholder vertex for attachment points.
     * @return the placeholder vertex.
     */
    static Vertex getAPPlaceHolder(int apId)
    {
        Fragment placeHolderFrag = new Fragment();
        PseudoAtom atm = new PseudoAtom("R", 
            new Point3d(new double[]{0.0, 0.0, 0.0}));
        placeHolderFrag.addAtom(atm);
        try {
            // Use apID in the "rule" part of the APClass to avoid having to 
            // match also the subclass.
            placeHolderFrag.addAPOnAtom(atm, APClass.make(
                PLACEHOLDERAPCLASSNAME+"_"+apId,0), 
                new Point3d(new double[]{0.0, 0.0, 1.0}));
        } catch (DENOPTIMException e) {
            // This cannot happen unless there are unforeseen changed to APClass
            // basename syntax.
            throw new IllegalArgumentException(
                "Illegal APClass built form '" 
                + PLACEHOLDERAPCLASSNAME + "'"
                + " with apId=" + apId + ". "
                + "Report this to the developers.", e);
        }
        placeHolderFrag.setVertexId(GraphUtils.getUniqueVertexIndex());
        return placeHolderFrag;
    }

//------------------------------------------------------------------------------

}
