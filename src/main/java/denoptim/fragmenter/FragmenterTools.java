package denoptim.fragmenter;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.vecmath.Point3d;
import javax.vecmath.Vector3d;

import org.openscience.cdk.Atom;
import org.openscience.cdk.Bond;
import org.openscience.cdk.DefaultChemObjectBuilder;
import org.openscience.cdk.PseudoAtom;
import org.openscience.cdk.config.Isotopes;
import org.openscience.cdk.exception.CDKException;
import org.openscience.cdk.geometry.alignment.KabschAlignment;
import org.openscience.cdk.interfaces.IAtom;
import org.openscience.cdk.interfaces.IAtomContainer;
import org.openscience.cdk.interfaces.IBond;
import org.openscience.cdk.interfaces.IIsotope;
import org.openscience.cdk.io.iterator.IteratingSDFReader;
import org.openscience.cdk.isomorphism.Mappings;
import org.openscience.cdk.silent.SilentChemObjectBuilder;
import org.openscience.cdk.tools.manipulator.AtomContainerManipulator;

import denoptim.constants.DENOPTIMConstants;
import denoptim.exception.DENOPTIMException;
import denoptim.files.FileFormat;
import denoptim.files.UndetectedFileFormatException;
import denoptim.fragspace.FragmentSpace;
import denoptim.fragspace.FragmentSpaceParameters;
import denoptim.graph.APClass;
import denoptim.graph.AttachmentPoint;
import denoptim.graph.AttachmentPointQuery;
import denoptim.graph.DGraph;
import denoptim.graph.Edge;
import denoptim.graph.Edge.BondType;
import denoptim.graph.Fragment;
import denoptim.graph.GraphPattern;
import denoptim.graph.Ring;
import denoptim.graph.Template;
import denoptim.graph.Template.ContractLevel;
import denoptim.graph.Vertex;
import denoptim.graph.Vertex.BBType;
import denoptim.graph.rings.RingClosingAttractor;
import denoptim.io.DenoptimIO;
import denoptim.io.IteratingAtomContainerReader;
import denoptim.molecularmodeling.ThreeDimTreeBuilder;
import denoptim.programs.RunTimeParameters.ParametersType;
import denoptim.programs.fragmenter.CuttingRule;
import denoptim.programs.fragmenter.FragmenterParameters;
import denoptim.programs.fragmenter.FragmenterParameters.MultiMatchSelectionCriterion;
import denoptim.programs.fragmenter.MatchedBond;
import denoptim.utils.CartesianSpaceUtils;
import denoptim.utils.DummyAtomHandler;
import denoptim.utils.FormulaUtils;
import denoptim.utils.ManySMARTSQuery;
import denoptim.utils.MathUtils;
import denoptim.utils.MoleculeUtils;
import denoptim.utils.ObjectPair;

public class FragmenterTools
{

//------------------------------------------------------------------------------
    
    /**
     * Processes all molecules analyzing the composition of the structure in
     * the chemical representation as compared to the molecular formula 
     * declared in the
     * {@link DENOPTIMConstants#FORMULASTR} property, and extracts those 
     * molecules where the declared formula matches the composition of
     * the chemical representation.
     * @param input the source of chemical structures.
     * @param output the file where to write extracted structures.
     * @param logger a task-dedicated logger where we print messages for the 
     * user.
     * @throws DENOPTIMException
     * @throws IOException
     */
    public static void checkElementalAnalysisAgainstFormula(File input,
            File output, Logger logger) 
                    throws DENOPTIMException, IOException
    {
        FileInputStream fis = new FileInputStream(input);
        IteratingSDFReader reader = new IteratingSDFReader(fis, 
                DefaultChemObjectBuilder.getInstance());

        int index = -1;
        int maxBufferSize = 2000;
        List<IAtomContainer> buffer = new ArrayList<IAtomContainer>(500);
        try {
            while (reader.hasNext())
            {
                index++;
                if (logger!=null)
                {
                    logger.log(Level.FINE,"Checking elemental analysis of "
                            + "structure " + index);
                }
                IAtomContainer mol = reader.next();
                if (mol.getProperty(DENOPTIMConstants.FORMULASTR)==null)
                {
                    throw new Error("Property '" + DENOPTIMConstants.FORMULASTR 
                            + "' not found in molecule " + index + " in file "
                            + input + ". Cannot compare formula with elemental"
                            + "analysis.");
                }
                String formula = mol.getProperty(DENOPTIMConstants.FORMULASTR)
                        .toString();
                
                if (FormulaUtils.compareFormulaAndElementalAnalysis(formula, 
                        mol, logger))
                {
                    buffer.add(mol);
                } else {
                    if (logger!=null)
                    {
                        logger.log(Level.INFO,"Inconsistency between elemental "
                                + "analysis of structure and molecular formula."
                                + " Rejecting structure " + index + ": " 
                                + mol.getTitle());
                    }
                }
                
                // If max buffer size is reached, then bump to file
                if (buffer.size() >= maxBufferSize)
                {
                    DenoptimIO.writeSDFFile(output.getAbsolutePath(), buffer, 
                            true);
                    buffer.clear();
                }
            }
        }
        finally {
            reader.close();
        }
        if (buffer.size() < maxBufferSize)
        {
            DenoptimIO.writeSDFFile(output.getAbsolutePath(), buffer, true);
            buffer.clear();
        }
    }
    
//------------------------------------------------------------------------------
    

    /** 
     * Do any pre-processing on a {@link IAtomContainer} meant to be fragmented.
     * These are DENOPTIM specific manipulations, in particular meant to
     * comply to requirements to write SDF files: unset bond orders 
     * can only be used in query-type files. So types 4 and 8 are not
     * expected to be found (but CSD uses them...).
     * Also, it deals with implicit H formalism according to the given settings.
     * 
     * @param mol the system that this method prepares to fragmentation.
     * @param settings the settings controlling how the molecule is prepared.
     * @param index identifies the given {@link IAtomContainer} in a collection
     * of systems to work on. This is used only for logging.
     */
    public static boolean prepareMolToFragmentation(IAtomContainer mol, 
            FragmenterParameters settings, int index)
    {
        try
        {
            if (settings.addExplicitH())
            {
                MoleculeUtils.explicitHydrogens(mol);
            } else {
                MoleculeUtils.setZeroImplicitHydrogensToAllAtoms(mol);
            }
            MoleculeUtils.ensureNoUnsetBondOrders(mol);
        } catch (CDKException e)
        {
            if (e.getMessage().contains("Cannot assign Kekulé structure"))
            {
                if (!settings.acceptUnsetToSingeBO())
                {
                    settings.getLogger().log(Level.WARNING,"Some bond order "
                            + "are unset and attempt to kekulize the "
                            + "system has failed "
                            + "for structure " + index + ". "
                            + "This hampers use of SMARTS queries, which "
                            + "may very well "
                            + "not work as expected. Structure " + index 
                            + " will be rejected. "
                            + "You can avoid rejection by using "
                            + "keyword " 
                            + ParametersType.FRG_PARAMS.getKeywordRoot() 
                            + "UNSETTOSINGLEBO, but you'll "
                            + "still be using a peculiar connectivity "
                            + "table were "
                            + "many bonds are artificially marked as "
                            + "single to "
                            + "avoid use of 'UNSET' bond order. "
                            + "Further details on the problem: " 
                            + e.getMessage());
                    return false;
                } else {
                    settings.getLogger().log(Level.WARNING,"Failed "
                            + "kekulization "
                            + "for structure " + index 
                            + " but UNSETTOSINGLEBO "
                            + "keyword used. Forcing use of single bonds to "
                            + "replace bonds with unset order.");
                    for (IBond bnd : mol.bonds())
                    {
                        if (bnd.getOrder().equals(IBond.Order.UNSET)) 
                        {
                            bnd.setOrder(IBond.Order.SINGLE);
                        }
                    }
                }
            }
        }
        return true;
    }
    
//------------------------------------------------------------------------------
    
    /**
     * Removes from the structures anyone that matches any of the given SMARTS 
     * queries.
     * @param input the source of chemical structures.
     * @param smarts the queries leading to rejection.
     * @param output the file where to write extracted structures.
     * @param logger a task-dedicated logger where we print messages for the 
     * user.
     * @throws DENOPTIMException
     * @throws IOException
     */
    public static void filterStrucutresBySMARTS(File input, Set<String> smarts,
            File output, Logger logger) 
                    throws DENOPTIMException, IOException
    {
        FileInputStream fis = new FileInputStream(input);
        IteratingSDFReader reader = new IteratingSDFReader(fis, 
                DefaultChemObjectBuilder.getInstance());

        int i = -1;
        Map<String, String> smartsMap = new HashMap<String, String>();
        for (String s : smarts)
        {
            i++;
            smartsMap.put("prefilter-"+i, s);
        }
        
        int index = -1;
        int maxBufferSize = 2000;
        List<IAtomContainer> buffer = new ArrayList<IAtomContainer>(500);
        try {
            while (reader.hasNext())
            {
                index++;
                if (logger!=null)
                {
                    logger.log(Level.FINE,"Prefiltering structure " + index);
                }
                IAtomContainer mol = reader.next();
                
                ManySMARTSQuery msq = new ManySMARTSQuery(mol, smartsMap);
                if (msq.hasProblems())
                {
                    String msg = "WARNING! Problems while searching for "
                            + "specific atoms/bonds using SMARTS: " 
                            + msq.getMessage();
                    throw new DENOPTIMException(msg,msq.getProblem());
                }
                Map<String, Mappings> allMatches = msq.getAllMatches();
                
                if (allMatches.size()==0)
                {
                    buffer.add(mol);
                } else {
                    String hits = "";
                    for (String s : allMatches.keySet())
                        hits = hits + DenoptimIO.NL + smartsMap.get(s);
                    if (logger!=null)
                    {
                        logger.log(Level.INFO,"Found match for " + hits
                                + "Rejecting structure " + index + ": " 
                                + mol.getTitle());
                    }
                }
                
                // If max buffer size is reached, then bump to file
                if (buffer.size() >= maxBufferSize)
                {
                    DenoptimIO.writeSDFFile(output.getAbsolutePath(), buffer, 
                            true);
                    buffer.clear();
                }
            }
        } finally {
            reader.close();
        }
        if (buffer.size() < maxBufferSize)
        {
            DenoptimIO.writeSDFFile(output.getAbsolutePath(), buffer, true);
            buffer.clear();
        }
    }

//------------------------------------------------------------------------------

    /**
     * Performs fragmentation from graphs, i.e., extracts existing fragments 
     * from graphs (stored in a file). No cutting rule is applied.
     * @param input the source of graphs.
     * @param settings configurations including filtration criteria.
     * @param output the file where to write extracted structures. 
     * @param logger where to direct log messages. This is typically different 
     * from the logger registered in the {@link FragmenterParameters}, which is
     * the master logger, as we want thread-specific logging.
     * @return <code>true</code> if the extraction produced at least one 
     * fragment that survived post filtering, i.e., the <code>output</code> file
     * does contain something.
     * @throws Exception 
     * @throws DENOPTIMException 
     */
    public static boolean fragmentationFromGraphs(File input, 
        FragmenterParameters settings, File output, Logger logger) 
        throws DENOPTIMException, Exception
    {
        int totalProd = 0;
        for (DGraph graph : DenoptimIO.readDENOPTIMGraphsFromFile(input))
        {
            List<Vertex> fragments = graph.getVertexList();

            // Post-fragmentation processing of fragments
            List<Vertex> keptFragments = new ArrayList<Vertex>();
            int fragCounter = 0;
            for (Vertex frag : fragments)
            {
                // Add metadata
                fragCounter++;
                manageFragmentCollection(frag, fragCounter, settings,
                        keptFragments, logger);
            }
            if (logger!=null)
            {
                logger.log(Level.FINE,"Fragments surviving post-"
                        + "processing: " + keptFragments.size());
            }

            if (keptFragments.size()>0)
            {
                totalProd += keptFragments.size();
                DenoptimIO.writeVertexesToFile(output, FileFormat.VRTXSDF, 
                    keptFragments, true);
            }
        }
        return totalProd>0;
    }

//------------------------------------------------------------------------------

    /**
     * Performs fragmentation according to the given settings
     * @param mol the molecule to fragment
     * @param settings the parameters controlling the fragmentation
     * @return the list of fragments
     * @throws DENOPTIMException 
     */
    public static List<Vertex> fragmentation(IAtomContainer mol, 
            FragmenterParameters settings) 
            throws DENOPTIMException
    {
        return fragmentation(mol, settings, null);
    }

//------------------------------------------------------------------------------

    /**
     * Performs fragmentation according to the given settings.
     * @param mol the molecule to fragment
     * @param settings the parameters controlling the fragmentation
     * @param fragSpace fragment space used when a template vertex is itself
     * a template and its content is fragmented. May be {@code null}.
     * @return the list of fragments
     * @throws DENOPTIMException
     */
    public static List<Vertex> fragmentation(IAtomContainer mol, 
            FragmenterParameters settings, FragmentSpace fragSpace) 
            throws DENOPTIMException
    {
        List<Vertex> fragments = new ArrayList<Vertex>();
        List<List<List<IAtom>>> moleculeCuts = null;
        List<List<APClass>> moleculeCutClasses = null;
        List<List<List<List<IAtom>>>> selectedConnections =
                settings.getSelectedConnections();
        int moleculeIndex = settings.getSelectedConnectionsMoleculeIndex();
        if (selectedConnections != null && moleculeIndex >= 0
                && moleculeIndex < selectedConnections.size())
        {
            moleculeCuts = selectedConnections.get(moleculeIndex);
            List<List<List<APClass>>> selectedClasses =
                    settings.getSelectedConnectionsAPClasses();
            if (selectedClasses != null && moleculeIndex < selectedClasses.size())
            {
                moleculeCutClasses = selectedClasses.get(moleculeIndex);
            }
        }
        if (moleculeCuts != null && moleculeCuts.size()>0)
        {
            // Fragmentation of specific bonds
            fragments = fragmentation(mol, moleculeCuts, moleculeCutClasses);
        } else if (settings.getFragmentationTmpls().size()>0)
        {
            // Fragmentation by template graphs
            fragments = fragmentation(mol, settings.getFragmentationTmpls(), 
                settings, fragSpace);
        } else {
            // Fragmentation by cutting rules
            fragments = fragmentation(mol, settings.getCuttingRules(), 
                settings.getLogger());
        }
        return fragments;
    }

//-----------------------------------------------------------------------------
    
    /**
     * Performs fragmentation according to the given settings.
     * @param input the source of chemical structures.
     * @param settings configurations including cutting rules, template graphs,
     * and filtration criteria.
     * @param output the file where to write extracted structures. 
     * @param logger where to direct log messages. This is typically different 
     * from the logger registered in the {@link FragmenterParameters}, which is
     * the master logger, as we want thread-specific logging.
     * @throws DENOPTIMException
     * @throws IOException
     * @throws UndetectedFileFormatException 
     * @throws IllegalArgumentException 
     * @throws CDKException 
     * @return <code>true</code> if the fragmentation produced at least one 
     * fragment that survived post filtering, i.e., the <code>output</code> file
     * does contain something.
     */
    
    public static boolean fragmentation(File input, FragmenterParameters settings,
            File output, Logger logger) throws CDKException, IOException, 
    DENOPTIMException, IllegalArgumentException, UndetectedFileFormatException
    {
        IteratingAtomContainerReader iterator = 
                new IteratingAtomContainerReader(input);

        int totalProd = 0;
        int totalKept = 0;
        int index = -1;
        try {
            while (iterator.hasNext())
            {
                index++;
                if (logger!=null)
                {
                    logger.log(Level.FINE,"Fragmenting structure " + index);
                }
                IAtomContainer mol = iterator.next();
                String molName = "noname-mol" + index;
                if (mol.getTitle()!=null && !mol.getTitle().isBlank())
                    molName = mol.getTitle();
                
                // Generate the fragments
                settings.setSelectedConnectionsMoleculeIndex(index);
                List<Vertex> fragments = fragmentation(mol, settings);
                if (logger!=null)
                {
                    logger.log(Level.FINE,"Fragmentation produced " 
                            + fragments.size() + " fragments.");
                }
                if (settings.getFragmentationTmpls().size()>0)
                {
                    // Fragmentation by template records the template AP in
                    // the properties of the produced APs. Here, we remove 
                    // that information.
                    for (Vertex v : fragments)
                    {
                        v.clearAPProperty(AttachmentPoint.APPROPMATCHEDAP);
                    }
                }
                totalProd += fragments.size();
                
                // Post-fragmentation processing of fragments
                List<Vertex> keptFragments = new ArrayList<Vertex>();
                int fragCounter = 0;
                for (Vertex frag : fragments)
                {
                    // Add metadata
                    String fragIdStr = "From_" + molName + "_" + fragCounter;
                    frag.setProperty("cdk:Title", fragIdStr);
                    fragCounter++;
                    manageFragmentCollection(frag, fragCounter, settings,
                            keptFragments, logger);
                }
                if (logger!=null)
                {
                    logger.log(Level.FINE,"Fragments surviving post-"
                            + "processing: " + keptFragments.size());
                }
                totalKept += keptFragments.size();
                if (!settings.doManageIsomorphicFamilies() && totalKept>0)
                {
                    DenoptimIO.writeVertexesToFile(output, FileFormat.VRTXSDF, 
                            keptFragments,true);
                }
            }
        } finally {
            iterator.close();
        }
        
        // Did we actually produce anything? We might not...
        if (totalProd==0)
        {
            if (logger!=null)
            {
                logger.log(Level.WARNING,"No fragment produced. Cutting rules "
                        + "were ineffective on the given structures.");
            }
            return false;
        } else if (totalKept==0)
        {
            if (logger!=null)
            {
                logger.log(Level.WARNING,"No fragment kept out of " + totalProd 
                        + " produced fragments. Filtering criteria might be "
                        + "too restrictive.");
            }
            return false;
        }
        return true;
    }
    
//------------------------------------------------------------------------------
    
    public static List<Vertex> fragmentation(IAtomContainer mol, 
            List<DGraph> templates, FragmenterParameters frgParams) 
            throws DENOPTIMException
    {
        return fragmentation(mol, templates, frgParams, null);
    }

//------------------------------------------------------------------------------

    /**
     * Chops one chemical structure by applying the given fragmentation templates.
     * @param mol the molecule to fragment
     * @param templates the template graphs to use for fragmentation
     * @param frgParams the parameters controlling the fragmentation
     * @param fragSpace fragment space used when fragmenting the content of a
     * template vertex. May be {@code null}, in which case an empty space is
     * used for that nested fragmentation.
     * @return the list of fragments
     * @throws DENOPTIMException 
     */
    public static List<Vertex> fragmentation(IAtomContainer mol, 
            List<DGraph> templates, FragmenterParameters frgParams,
            FragmentSpace fragSpace) 
            throws DENOPTIMException
    { 
        // The best set of fragments is the one preferred by the ordered
        // multi-match selection criteria. The first criterion is the number
        // of fragments isomorphic to the template.
        List<Vertex> fragments = new ArrayList<Vertex>();
        List<Integer> bestScores = null;
        DGraph usedTemplate = null;
        for (DGraph templateGraph : templates)
        {
            // Check if the template is connected
            if (!templateGraph.isConnected())
            {
                // This limitation derives from the fact that to speed up substructure
                // search we reduce the template graph to the smallest set of atoms that
                // identify the topology of APs. The 
                // can identify the matching topology. This is not possible for disconnected
                // graphs.
                throw new DENOPTIMException("Template graph is not connected. "
                        + "Cannot use it for fragmentation. Please check the "
                        + "template graph and make sure it is connected.");
            }

            ThreeDimTreeBuilder tb = new ThreeDimTreeBuilder(frgParams.getLogger(), 
                frgParams.getRandomizer());
            IAtomContainer templateMol = tb.convertGraphTo3DAtomContainer(templateGraph, 
                true, true, true);
        
            // Optimized creation of a reduced templateMol for faster isomorphism search
            // Keep full templateMol for exploreDGraphForMappings
            TopoTemplateProducer ttp = new TopoTemplateProducer(templateMol);
            
            // The best set of fragments from this template may not be perfect.
            // Candidates are compared by the ordered selection criteria.
            List<Vertex> fragsFromThisTemplate = new ArrayList<>();
            List<Integer> bestScoresFromThisTmpl = null;

            // Define the maximum theoretical score considering that the template may
            // be matched multiple times in the molecule
            List<Vertex> templateVertexes = templateGraph.getVertexAnyLevel();
            int maxTheoreticalScorePerMapping = 0;
            for (int iva=0; iva<templateVertexes.size(); iva++)
            {
                Vertex va = templateVertexes.get(iva);
                if (!(va instanceof Fragment))
                {
                    continue;
                }
                for (int ivb=0; ivb<templateVertexes.size(); ivb++)
                {
                    Vertex vb = templateVertexes.get(ivb);
                    if (!(vb instanceof Fragment))
                    {
                        continue;
                    }
                    if (iva == ivb)
                    {
                        // we know that the same
                        maxTheoreticalScorePerMapping++;
                    } else if (((Fragment) va).isIsomorphicTo(vb))
                    {
                        maxTheoreticalScorePerMapping++;
                    }
                }
            }

            if (frgParams.getNextCutIdGenerator() == null)
            {
                frgParams.restartNextCutId();
            }

            // Use the smallest possible template (Fastest match) needed to 
            // identify the graph topology in the molecular structure, but 
            // avoid trivial templates that match very many hits that would
            // lead to combinatorial explosion.
            List<Map<IAtom,IAtom>> redTmplToMolPlacements = 
                MoleculeUtils.bestPlacementPerTargetAtomSet(
                    ttp.getTemplateWithBufferShell(0), 
                    mol, 
                    frgParams.getLogger());
            for (int bufferShellSize = 1; // 0 was done above
                bufferShellSize < frgParams.getMaxBufferShellSize(); bufferShellSize++)
            {
                IAtomContainer tmplForBS = ttp.getTemplateWithBufferShell(bufferShellSize);
                List<Map<IAtom,IAtom>> placementsForBS = 
                    MoleculeUtils.bestPlacementPerTargetAtomSet(
                        tmplForBS, mol, frgParams.getLogger());

                if (placementsForBS.isEmpty())
                {
                    // The current topological template that is too demanding
                    // so it produced no mappings. Therefore, we stop making 
                    // the template more large and we adopt the previous one.
                    break;
                }
                if (placementsForBS.size() < redTmplToMolPlacements.size())
                {
                    // The current template leads to fewer mappings than the
                    // previous one, which simplifies the matching process.
                    // Therefore, we adopt it!
                    redTmplToMolPlacements = placementsForBS;
                }
            }

            // Decide how to handle multiple matches: keep only one, or group them.
            boolean singlePlacements = !frgParams.allowMultipleMatches();

            // Identify the actual matches of atoms which will later break bonds
            List<List<Map<IAtom,IAtom>>> redTmpltoMolMappings = 
                MoleculeUtils.maximumDisjointPlacementPacks(
                    redTmplToMolPlacements, singlePlacements);

            // Convert mappings from reducedTemplateMol:mol to templateMol:mol using 
            // stored indices.
            // Levels in tmplToMolMappings are:
            // 1. (outermost) list of combinations of matches of template graph
            // 2. (intermediate) combination of matches of template graph
            // 3. (innermost) single match of template graph
            List<List<Map<IAtom,IAtom>>> tmplToMolMappings = new ArrayList<>();
            for (List<Map<IAtom,IAtom>> redMapping : redTmpltoMolMappings)
            {
                List<Map<IAtom,IAtom>> tmplMapping = new ArrayList<>();
                for (Map<IAtom,IAtom> redSingleMatch : redMapping)
                {
                    Map<IAtom,IAtom> singleMatch = new HashMap<>();
                    for (Map.Entry<IAtom,IAtom> redEntry : redSingleMatch.entrySet())
                    {
                        IAtom reducedAtom = redEntry.getKey();
                        IAtom molAtom = redEntry.getValue();
                        
                        // Get original atom index from reduced atom property
                        Object indexObj = reducedAtom.getProperty(
                            "DENOPTIM_ORIGINAL_ATOM_INDEX");
                        if (indexObj != null)
                        {
                            int originalIndex = ((Number) indexObj).intValue();
                            IAtom tmplAtom = templateMol.getAtom(originalIndex);
                            if (tmplAtom != null)
                            {
                                singleMatch.put(tmplAtom, molAtom);
                            }
                        }
                    }
                    if (!singleMatch.isEmpty())
                    {
                        tmplMapping.add(singleMatch);
                    }
                }
                if (!tmplMapping.isEmpty())
                {
                    tmplToMolMappings.add(tmplMapping);
                }
            }
            
            // Try to apply each mapping independently, and score them to choose 
            // the best one according to how well the resulting fragments match 
            // the template
            for (List<Map<IAtom,IAtom>> atomMappings : tmplToMolMappings)
            {
                // Here we consider one of the potentially many combinations 
                // of potentially multiple matches of the template graph onto
                // the molecule.

                // Data structures collecting fragmented system
                Fragment masterFrag = new Fragment(mol, BBType.UNDEFINED);
                IAtomContainer masterFragIAC = masterFrag.getIAtomContainer();

                // For each atom mapping, replace bonds corresponding to edges 
                // with attachment points. Do not enter graph embeddings!
                for (Map<IAtom,IAtom> atomMapping : atomMappings)
                {
                    try {
                        exploreDGraphForMappings(templateGraph, templateMol,
                            masterFrag, masterFragIAC, mol, atomMapping, frgParams.getNextCutIdGenerator());
                    } catch (Throwable e) {
                        e.printStackTrace();
                        frgParams.getLogger().log(Level.WARNING, 
                            "Error while exploring the template graph: " + e.getMessage());
                        continue;
                    }
                }

                // Extract isolated fragments
                List<Vertex> locfragments = new ArrayList<Vertex>();
                Set<Integer> doneAlready = new HashSet<Integer>();
                for (int idx=0 ; idx<masterFrag.getAtomCount(); idx++)
                {
                    if (doneAlready.contains(idx))
                        continue;
                    
                    Fragment cloneOfMaster = masterFrag.clone();
                    IAtomContainer iac = cloneOfMaster.getIAtomContainer();
                    Set<IAtom> atmsToKeep = exploreConnectivity(iac.getAtom(idx), iac);
                    atmsToKeep.stream().forEach(atm -> doneAlready.add(iac.indexOf(atm)));
                    
                    Set<IAtom> atmsToRemove = new HashSet<IAtom>();
                    for (IAtom atm : cloneOfMaster.atoms())
                    {
                        if (!atmsToKeep.contains(atm))
                        {
                            atmsToRemove.add(atm);
                        }
                    }
                    cloneOfMaster.removeAtoms(atmsToRemove);

                    // Inherit buildong block type from info stored in atoms, if any
                    cloneOfMaster.setBuildingBlockType(BBType.UNDEFINED);
                    for (AttachmentPoint ap : cloneOfMaster.getAttachmentPoints())
                    {
                        Object objProp = ap.getProperty(AttachmentPoint.APPROPMATCHEDAP);
                        if (objProp != null)
                        {
                            cloneOfMaster.setBuildingBlockType(
                                ((AttachmentPoint) objProp).getOwner().getBuildingBlockType());
                            break;
                        }
                    }

                    if (cloneOfMaster.getAttachmentPoints().size()>0)
                        locfragments.add(cloneOfMaster);
                }
            
                List<Integer> localScores = scoreCandidateFragments(locfragments,
                        templateGraph, frgParams.multiMatchSelectionCriteria);

                if (compareCandidateScores(localScores, bestScoresFromThisTmpl) > 0)
                {
                    bestScoresFromThisTmpl = localScores;
                    fragsFromThisTemplate = locfragments;
                    if (reachedMaximumIsomorphismScore(localScores,
                            frgParams.multiMatchSelectionCriteria,
                            maxTheoreticalScorePerMapping, atomMappings.size()))
                    {
                        break;
                    }
                }
            }

            if (compareCandidateScores(bestScoresFromThisTmpl, bestScores) > 0)
            {
                bestScores = bestScoresFromThisTmpl;
                fragments = fragsFromThisTemplate;
                usedTemplate = templateGraph;
            }
        }

        if (usedTemplate != null)
        {
            // Consider subgraphs embedding
            Map<Vertex, Vertex> fragsAndReplacingTemplates = new HashMap<>();

            for (Vertex fragToReplace : fragments)
            {
                // Identify the template graph's vertex matched by this new fragment
                Vertex matchedVrtx = null;
                for (AttachmentPoint ap : fragToReplace.getAttachmentPoints())
                {
                    Object originalAPObj = ap.getProperty(AttachmentPoint.APPROPMATCHEDAP);
                    if (originalAPObj != null)
                    {
                        AttachmentPoint originalAP = (AttachmentPoint) originalAPObj;
                        // RCVs are matched by aything, so ignore them
                        if (originalAP.getOwner().isRCV())
                        {
                            continue;
                        }
                        if (matchedVrtx!=null)
                        {
                            if (matchedVrtx != originalAP.getOwner())
                            {
                                frgParams.getLogger().log(Level.WARNING, 
                                    "Multiple matched vertices found for the same fragment. "
                                    + "This is not allowed.");
                                return new ArrayList<>();
                            }
                        } else {
                            matchedVrtx = (Vertex) originalAP.getOwner();
                        }
                    }
                }

                if (matchedVrtx !=null && matchedVrtx instanceof Template)
                {
                    Template matchedVrtxTmpl = (Template) matchedVrtx;
                    DGraph innerGraphTmpl = matchedVrtxTmpl.getInnerGraph();
                    // NB: APs of fragToReplace are projected onto mol property DENOPTIMConstants.APSTAG
                    // and re-created from scratch on the fragments generated from innerMol.
                    // To be able to trace them across the transformation that may
                    // change their order, we temporarily change their APClass to
                    // make them unique. 
                    int idx = -1;
                    final String UNIQUIFIER_SEPARATOR = "_UNIQUIFIER_";
                    Map<String,AttachmentPoint> unqApToApOnTmplGraph = new HashMap<>();
                    Map<String,Integer> unqApToCutId = new HashMap<>();
                    for (AttachmentPoint ap : fragToReplace.getAttachmentPoints())
                    {
                        idx++;
                        String unqApClass = idx + UNIQUIFIER_SEPARATOR + ap.getAPClass().toString();
                        ap.setAPClass(unqApClass);
                        unqApToApOnTmplGraph.put(unqApClass, (AttachmentPoint) ap.getProperty(
                            AttachmentPoint.APPROPMATCHEDAP));
                        unqApToCutId.put(unqApClass, ap.getCutId());
                    }
                    IAtomContainer innerMol = fragToReplace.getIAtomContainer();

                    FragmenterParameters innerFrgParams =
                            (FragmenterParameters) frgParams.copy();
                    innerFrgParams.setSelectedConnections(null);
                    innerFrgParams.setSelectedConnectionsAPClasses(null);
                    innerFrgParams.setFragmentationTmpls(
                            Arrays.asList(innerGraphTmpl));
                    innerFrgParams.setNextCutIdGenerator(
                            frgParams.getNextCutIdGenerator());

                    FragmentSpace innerFragSpace = fragSpace;
                    if (innerFragSpace == null)
                    {
                        FragmentSpaceParameters innerFsp =
                                new FragmentSpaceParameters();
                        innerFragSpace = innerFsp.getFragmentSpace();
                    }

                    DGraph innerGraph = makeGraphFromFragmentationOfMol(innerMol, innerFrgParams, 
                        innerFragSpace, false);

                    Template replacingTemplate = new Template(matchedVrtx.getBuildingBlockType());
                    replacingTemplate.setInnerGraph(innerGraph);
                    replacingTemplate.setContractLevel(matchedVrtxTmpl.getContractLevel());

                    // Project ref AP info onto surface APs, which are those that were previously 
                    // uniquified, so their APClass needs to be restored.
                    for (AttachmentPoint surfaceAP : replacingTemplate.getAttachmentPoints())
                    {
                        AttachmentPoint innerAP = replacingTemplate.getInnerAPFromOuterAP(surfaceAP);

                        // Restore the APClass from the uniquified one
                        String uniquifiedAPClass = surfaceAP.getAPClass().toString();
                        String restoredApClass = uniquifiedAPClass.split(UNIQUIFIER_SEPARATOR)[1];
                        surfaceAP.setAPClass(restoredApClass);
                        innerAP.setAPClass(restoredApClass);

                        // Map template AP onto the surface AP for edge creation
                        surfaceAP.setProperty(AttachmentPoint.APPROPMATCHEDAP, 
                            unqApToApOnTmplGraph.get(uniquifiedAPClass));
                        surfaceAP.setCutId(unqApToCutId.get(uniquifiedAPClass));
                    }

                    // Store the pair of vertices to be swapped
                    fragsAndReplacingTemplates.put(fragToReplace, replacingTemplate);
                }
            }

            // Replace fragments with templates
            for (Map.Entry<Vertex, Vertex> entry : fragsAndReplacingTemplates.entrySet())
            {
                Vertex fragToBeReplaced = entry.getKey();
                Vertex replacingTemplate = entry.getValue();

                int idx = fragments.indexOf(fragToBeReplaced);
                fragments.remove(idx);
                fragments.add(idx, replacingTemplate);
            }
        }

        return fragments;
    }

//------------------------------------------------------------------------------

    /**
     * Scores one fragmentation candidate with every configured criterion.
     * The returned list follows {@code criteria}: earlier entries outrank
     * later ones in {@link #compareCandidateScores(List, List)}.
     * @param fragments fragments produced by one template placement
     * @param templateGraph template those fragments are matched against
     * @param criteria selection criteria, in evaluation order. A missing list
     * uses only {@link MultiMatchSelectionCriterion#NUMBER_ISOMORPHICS}.
     * @return one score per criterion. Higher is better.
     */
    static List<Integer> scoreCandidateFragments(List<Vertex> fragments,
            DGraph templateGraph, List<ObjectPair> criteria)
    {
        List<Integer> scores = new ArrayList<Integer>();
        if (criteria == null || criteria.isEmpty())
        {
            scores.add(scoreByCriterion(
                    MultiMatchSelectionCriterion.NUMBER_ISOMORPHICS, null,
                    fragments, templateGraph));
            return scores;
        }
        for (ObjectPair criterion : criteria)
        {
            MultiMatchSelectionCriterion kind =
                    (MultiMatchSelectionCriterion) criterion.getFirst();
            scores.add(scoreByCriterion(kind, criterion.getSecond(),
                    fragments, templateGraph));
        }
        return scores;
    }

//------------------------------------------------------------------------------

    /**
     * Compares score lists from {@link #scoreCandidateFragments}. The first
     * entry decides. A later entry is used only when every earlier entry is
     * equal. Higher is better.
     * @param candidate scores of the candidate being considered
     * @param incumbent scores of the candidate kept so far, or {@code null}
     * when none has been kept
     * @return a positive value when {@code candidate} is better, a negative
     * value when {@code incumbent} is better, and zero when they are tied
     */
    static int compareCandidateScores(List<Integer> candidate,
            List<Integer> incumbent)
    {
        if (candidate == null)
        {
            return incumbent == null ? 0 : -1;
        }
        if (incumbent == null)
        {
            return 1;
        }
        int shared = Math.min(candidate.size(), incumbent.size());
        for (int i = 0; i < shared; i++)
        {
            int comparison = Integer.compare(candidate.get(i), incumbent.get(i));
            if (comparison != 0)
            {
                return comparison;
            }
        }
        return 0;
    }

//------------------------------------------------------------------------------

    /**
     * @return {@code true} when the isomorphism count has reached the largest
     * value this mapping can produce and no later criterion remains to break
     * a tie.
     */
    private static boolean reachedMaximumIsomorphismScore(List<Integer> scores,
            List<ObjectPair> criteria, int maxTheoreticalScorePerMapping,
            int mappingCount)
    {
        if (scores == null || scores.isEmpty()
                || criteria == null || criteria.size() != 1)
        {
            return false;
        }
        if (criteria.get(0).getFirst()
                != MultiMatchSelectionCriterion.NUMBER_ISOMORPHICS)
        {
            return false;
        }
        return scores.get(0) == maxTheoreticalScorePerMapping * mappingCount;
    }

//------------------------------------------------------------------------------

    private static int scoreByCriterion(MultiMatchSelectionCriterion kind,
            Object setting, List<Vertex> fragments, DGraph templateGraph)
    {
        switch (kind)
        {
            case NUMBER_ISOMORPHICS:
                return numberOfIsomorphicFragments(fragments, templateGraph);
            case LARGEST_PLACEHOLDERS:
                if (!(setting instanceof AttachmentPointQuery))
                {
                    throw new IllegalArgumentException(
                            kind + " criterion requires an " 
                            + AttachmentPointQuery.class.getName() + " setting");
                }
                return largestPlaceholders(fragments, (AttachmentPointQuery) setting);
            default:
                throw new IllegalArgumentException(
                        "Unsupported multi-match selection criterion: " + kind);
        }
    }

//------------------------------------------------------------------------------

    /**
     * Counts fragment/template-vertex pairs that are isomorphic. A fragment
     * can contribute once for every template vertex it matches.
     */
    private static int numberOfIsomorphicFragments(List<Vertex> fragments,
            DGraph templateGraph)
    {
        int score = 0;
        for (Vertex frag : fragments)
        {
            if (!(frag instanceof Fragment))
            {
                continue;
            }
            for (Vertex templateVertex : templateGraph.getVertexList())
            {
                if (((Fragment) frag).isIsomorphicTo(templateVertex))
                {
                    score++;
                }
            }
        }
        return score;
    }

//------------------------------------------------------------------------------

    /**
     * Measures the size of the fragments identified by the given
     * attachment points query. The score is the sum of the sizes of the fragments.
     */
    private static int largestPlaceholders(List<Vertex> fragments, 
        AttachmentPointQuery apQuery)
    {
        int score = 0;
        for (Vertex frag : fragments)
        {
            if (!(frag instanceof Fragment))
            {
                continue;
            }
            for (AttachmentPoint ap : frag.getAttachmentPoints())
            {
                if (apQuery.matches(ap))
                {
                    score += ((Fragment) frag).getAtomCount();
                }
            }
        }
        return score;
    }

//------------------------------------------------------------------------------

    /**
     * Recursive function to process edges to 
     * remove the corresponding bonds and create the corresponding attachment points.
     * 
     * TODO: 
     * -> deal with multihapticity.
     */
    private static void exploreDGraphForMappings(DGraph graph, IAtomContainer graphIAC, 
        Fragment masterFrag, IAtomContainer masterFragIAC, IAtomContainer mol,
        Map<IAtom,IAtom> graphToMolMapping, AtomicInteger cutIdGenerator) 
        throws DENOPTIMException
    {
        // ID used to rebuild the edges following the graph used to identify bonds to cut.
        List<Vertex> usedRCVs = graph.getUsedRCVertices();
        Set<Vertex> visitedRCVs = new HashSet<>();
        int cutId = cutIdGenerator.getAndIncrement();
        for (Edge edge : graph.getEdgeList())
        {
            cutId = cutIdGenerator.getAndIncrement();

            // Since we do not add RCVs we must consider edges to used RCVs only once, or
            // we'll be adding APs twice: once per each RCV. So, to do it only once we
            // have to keep track of the RCVs that were already visited.
            if (allowOnlyOneRCVPErRing(edge.getSrcAP().getOwner(), graph, usedRCVs, visitedRCVs)
                || allowOnlyOneRCVPErRing(edge.getTrgAP().getOwner(), graph, usedRCVs, visitedRCVs))
            {
                continue;
            }

            ObjectPair srcPair = getAtomIdxforAP(edge.getSrcAP(), graph, usedRCVs);
            int srcAtmIdx = (Integer) srcPair.getFirst();
            AttachmentPoint srcAPPossiblyThroughRing = (AttachmentPoint) srcPair.getSecond();
            APClass srcAPClass = srcAPPossiblyThroughRing.getAPClass();

            ObjectPair trgPair = getAtomIdxforAP(edge.getTrgAP(), graph, usedRCVs);
            int trgAtmIdx = (Integer) trgPair.getFirst();
            AttachmentPoint trgAPPossiblyThroughRing = (AttachmentPoint) trgPair.getSecond();
            APClass trgAPClass = trgAPPossiblyThroughRing.getAPClass();

            IAtom graphAtmSrc = graphIAC.getAtom(srcAtmIdx);
            IAtom graphAtmTrg = graphIAC.getAtom(trgAtmIdx);

            if (!graphToMolMapping.containsKey(graphAtmSrc) || !graphToMolMapping.containsKey(graphAtmTrg))
            {
                break;
            }

            IAtom masterFragAtmSrc = masterFragIAC.getAtom(mol.indexOf(graphToMolMapping.get(graphAtmSrc)));
            IAtom masterFragAtmTrg = masterFragIAC.getAtom(mol.indexOf(graphToMolMapping.get(graphAtmTrg)));

            IBond bnd = masterFragIAC.getBond(masterFragAtmSrc, masterFragAtmTrg);
            if (bnd != null)
            {
                masterFragIAC.removeBond(bnd);
            }

            AttachmentPoint srcAP = masterFrag.addAPOnAtom(masterFragAtmSrc, 
                srcAPClass, 
                MoleculeUtils.getPoint3d(masterFragAtmTrg));
            srcAP.setCutId(cutId);
            srcAP.setProperty(AttachmentPoint.APPROPMATCHEDAP, srcAPPossiblyThroughRing);
            AttachmentPoint trgAP = masterFrag.addAPOnAtom(masterFragAtmTrg, 
                trgAPClass, 
                MoleculeUtils.getPoint3d(masterFragAtmSrc));
            trgAP.setCutId(cutId);
            trgAP.setProperty(AttachmentPoint.APPROPMATCHEDAP, trgAPPossiblyThroughRing);
        }

        for (Vertex v : graph.getVertexList())
        {
            // Deal with vertexes without edges, i.e., free APs
            for (AttachmentPoint ap : v.getAttachmentPoints())
            {
                if (!ap.isAvailableThroughout())
                {
                    continue;
                }
                IAtom graphAtmSrc = graphIAC.getAtom(ap.getAtomPositionNumberInMol());
                IAtom masterFragAtmSrc = masterFragIAC.getAtom(mol.indexOf(graphToMolMapping.get(graphAtmSrc)));

                // find the position of the AP head in 3D space by aligning geometry to template geometry
                Point3d apHead = findPointAlignedWithTmpl(ap, graphAtmSrc, 
                    graphIAC, masterFragIAC, mol, graphToMolMapping);

                // Make the free AP on the master
                AttachmentPoint apOnMasterFrag = masterFrag.addAPOnAtom(masterFragAtmSrc, ap.getAPClass(), apHead);
                apOnMasterFrag.setProperty(AttachmentPoint.APPROPMATCHEDAP, ap);
            }
        }
    }

//------------------------------------------------------------------------------

    /**
     * @return true if the vertex is a RCV and was already used, false otherwise
     */
    private static boolean allowOnlyOneRCVPErRing(Vertex vrtx, DGraph graph, 
        List<Vertex> usedRCVs, Set<Vertex> visitedRCVs)
    {
        if (usedRCVs.contains(vrtx))
        {
            if (visitedRCVs.contains(vrtx))
            {
                // Skip this edge as corresponding APs were already generated
                // by a previous Edge using the other RCV in the ring
                return true;
            }
            visitedRCVs.add(vrtx);
            Ring ring = graph.getRingsInvolvingVertex(vrtx).get(0);
            if (ring != null)
            {
                if (ring.getHeadVertex() == vrtx)
                {
                    visitedRCVs.add(ring.getTailVertex());
                } else {
                    visitedRCVs.add(ring.getHeadVertex());
                }
            }
        }
        return false;
    }

//------------------------------------------------------------------------------

    private static ObjectPair getAtomIdxforAP(
        AttachmentPoint ap, DGraph templateGraph, List<Vertex> usedRCVs)
    {
        int atmIdx = ap.getAtomPositionNumberInMol();
        AttachmentPoint apPossiblyThroughRing = ap;
        Vertex apOwnerVrt = ap.getOwner();
        if (apOwnerVrt.isRCV() && usedRCVs.contains(apOwnerVrt))
        {
            List<Ring> rings = templateGraph.getRingsInvolvingVertex(apOwnerVrt);
            if (rings.size() > 1)
            {
                throw new IllegalStateException("The RCV " + apOwnerVrt.getVertexId()
                    + " is used in multiple rings.");
            }
            Ring ring = rings.get(0);
            if (apOwnerVrt == ring.getHeadVertex())
            {
                AttachmentPoint linkedAP = ring.getTailVertex().getAttachmentPoints().get(
                    0).getLinkedAP();
                atmIdx = linkedAP.getAtomPositionNumberInMol();
                apPossiblyThroughRing = linkedAP;
            } else {
                AttachmentPoint linkedAP = ring.getHeadVertex().getAttachmentPoints().get(
                    0).getLinkedAP();
                atmIdx = linkedAP.getAtomPositionNumberInMol();
                apPossiblyThroughRing = linkedAP;
            }
        }
        return new ObjectPair(atmIdx, apPossiblyThroughRing);
    }

//------------------------------------------------------------------------------

    /**
     * Finds the point on the master fragment that is aligned with the template 
     * geometry.
     * @param ap the AP for which we do the alignement
     * @param graphAtmSrc the atom in the template graph that is the source of 
     * the AP. It belongs to graphIAC.
     * @param graphIAC the atom container corresonding to the template graph
     * @param masterFragIAC the fragment being created by fragmentation 
     * (may be discontinuous). Must be consistent with mol.
     * @param mol the molecule being fragmented
     * @param graphToMolMapping the mapping between the atoms in the template 
     * graph (graphIAC) and the atoms in the molecule being fragmented (mol).
     * @return the point on the master fragment that is aligned with the template 
     * geometry
     * @throws DENOPTIMException
     */
    private static Point3d findPointAlignedWithTmpl(AttachmentPoint ap, 
        IAtom graphAtmSrc, IAtomContainer graphIAC, IAtomContainer masterFragIAC, 
        IAtomContainer mol,
        Map<IAtom,IAtom> graphToMolMapping) throws DENOPTIMException
    {
        // Ensure assumptions
        if (!graphIAC.contains(graphAtmSrc))
        {
            throw new DENOPTIMException("The atom " + graphAtmSrc.getSymbol() + " is not in the graphIAC.");
        }
        if (mol.getAtomCount() != masterFragIAC.getAtomCount())
        {
            throw new DENOPTIMException("The number of atoms in the molecule and the master fragment are not the same.");
        }
        if (MoleculeUtils.allCoordinatesAreZero(mol)
                || MoleculeUtils.allCoordinatesAreZero(graphIAC))
        {
            return new Point3d(0.0, 0.0, 0.0);
        }

        // Work with cloned molecules
        IAtomContainer molA = MoleculeUtils.makeSameAs(masterFragIAC);
        IAtomContainer molB = MoleculeUtils.makeSameAs(graphIAC);

        // Analogue of graphAtmSrc (belongs to graphIAC) on molA, which is a clone of masterFragIAC
        // which is consistent with mol.
        IAtom graphAtmSrcOnMolA = molA.getAtom(mol.indexOf(graphToMolMapping.get(graphAtmSrc)));

        // Add the AP as a dummy atom to the molecule that will be rototranslated
        IAtom dummyAtm = new Atom("He"); //element is irrelevant
        dummyAtm.setPoint3d(ap.getDirectionVector());
        molB.addAtom(dummyAtm);

        List<IAtom> closestNeighborsOnGrphIAC = graphIAC.getConnectedAtomsList(graphAtmSrc);
        List<IAtom> closestNeighborsOnMolA = molA.getConnectedAtomsList(graphAtmSrcOnMolA);
        int minNumClosestNeighbors = Math.min(closestNeighborsOnGrphIAC.size(), closestNeighborsOnMolA.size());
        if (minNumClosestNeighbors < 1)
        {
            // We do not have enough atoms to do an alignement: use only distance
            // NB: the case of a biatomic fragment is handles below.
            double dist = graphAtmSrc.getPoint3d().distance(ap.getDirectionVector());
            Point3d apHead = new Point3d(
                graphAtmSrcOnMolA.getPoint3d().x + dist,
                graphAtmSrcOnMolA.getPoint3d().y,
                graphAtmSrcOnMolA.getPoint3d().z);
            return apHead;
        } else if (minNumClosestNeighbors == 1) {
            // For biatomic fragments
            double dist = graphAtmSrc.getPoint3d().distance(ap.getDirectionVector());
            double angle = MathUtils.angle(
                closestNeighborsOnGrphIAC.get(0).getPoint3d(), 
                graphAtmSrc.getPoint3d(), 
                ap.getDirectionVector());
            IAtom nbrAtmOnMolA = molA.getAtom(mol.indexOf(graphToMolMapping.get(closestNeighborsOnGrphIAC.get(0))));
            Point3d pSrc = graphAtmSrcOnMolA.getPoint3d();
            Point3d pNbr = nbrAtmOnMolA.getPoint3d();
            Point3d pSrcTmpl = graphAtmSrc.getPoint3d();
            Point3d pNbrTmpl = closestNeighborsOnGrphIAC.get(0).getPoint3d();
            Point3d pApTmpl = ap.getDirectionVector();

            Vector3d uMol = CartesianSpaceUtils.getVectorFromTo(pSrc, pNbr);
            uMol.normalize();
            Vector3d uTmpl = CartesianSpaceUtils.getVectorFromTo(pSrcTmpl, pNbrTmpl);
            uTmpl.normalize();
            Vector3d wTmpl = CartesianSpaceUtils.getVectorFromTo(pSrcTmpl, pApTmpl);
            wTmpl.normalize();

            double angleRad = Math.toRadians(angle);
            Vector3d apDir = new Vector3d();
            apDir.scale(Math.cos(angleRad), uMol);
            double sinAngle = Math.sin(angleRad);
            if (sinAngle > DENOPTIMConstants.FLOATCOMPARISONTOLERANCE)
            {
                Vector3d vRefTmpl = new Vector3d(wTmpl);
                vRefTmpl.scaleAdd(-uTmpl.dot(wTmpl), uTmpl, vRefTmpl);
                vRefTmpl.normalize();
                Vector3d rotAxis = new Vector3d();
                rotAxis.cross(uTmpl, uMol);
                double sinRot = rotAxis.length();
                double cosRot = uTmpl.dot(uMol);
                if (sinRot > DENOPTIMConstants.FLOATCOMPARISONTOLERANCE)
                {
                    rotAxis.normalize();
                    double rotAng = Math.toDegrees(Math.atan2(sinRot, cosRot));
                    CartesianSpaceUtils.rotatedVectorWAxisAngle(vRefTmpl, rotAxis, rotAng);
                }
                else if (cosRot < 0.0)
                {
                    Vector3d flipAxis = CartesianSpaceUtils.getNormalDirection(uMol);
                    CartesianSpaceUtils.rotatedVectorWAxisAngle(vRefTmpl, flipAxis, 180.0);
                }
                vRefTmpl.scale(sinAngle);
                apDir.add(vRefTmpl);
            }

            Point3d apHead = new Point3d(
                pSrc.x + dist * apDir.x,
                pSrc.y + dist * apDir.y,
                pSrc.z + dist * apDir.z);
            return apHead;
        } else {
            // Try to alogn atoms around AP sourc to get the position of the AP head
            Map<IAtom,IAtom> molToGraphMappingAroundAPSrc = new HashMap<>();
            Set<IAtom> atomsAlreadyUsed = new HashSet<>();
            for (Map.Entry<IAtom,IAtom> pair : graphToMolMapping.entrySet())
            {
                IAtom atmGraphIAC = pair.getKey();
                if (graphIAC.getConnectedAtomsList(graphAtmSrc).contains(atmGraphIAC)
                    || atmGraphIAC == graphAtmSrc)
                {
                    atomsAlreadyUsed.add(atmGraphIAC);
                    molToGraphMappingAroundAPSrc.put(
                        molA.getAtom(mol.indexOf(pair.getValue())),
                        molB.getAtom(graphIAC.indexOf(atmGraphIAC)));
                }
            }
            // When we have few atoms we take also the second shell of neighbors
            if (minNumClosestNeighbors<3)
            {
                for (Map.Entry<IAtom,IAtom> pair : graphToMolMapping.entrySet())
                {
                    IAtom atmGraphIAC = pair.getKey();
                    if (closestNeighborsOnGrphIAC.contains(atmGraphIAC) 
                        && !atomsAlreadyUsed.contains(atmGraphIAC))
                    {
                        atomsAlreadyUsed.add(atmGraphIAC);
                        molToGraphMappingAroundAPSrc.put(
                            molA.getAtom(mol.indexOf(pair.getValue())),
                            molB.getAtom(graphIAC.indexOf(atmGraphIAC)));
                    }
                }
            }

            // Make mapping in a format suitable for KabschAlignment
            IAtom[] lstA = new IAtom[molToGraphMappingAroundAPSrc.size()];
            IAtom[] lstB = new IAtom[molToGraphMappingAroundAPSrc.size()];
            int k = 0;
            for (Map.Entry<IAtom,IAtom> pair : molToGraphMappingAroundAPSrc.entrySet())
            {
                lstA[k] = pair.getKey();
                lstB[k] = pair.getValue();
                k++;
            }

            //Calculate rotational matrix and align
            KabschAlignment sa;
            try
            {
                sa = new KabschAlignment(lstA, lstB);
                sa.align();
            } catch (Throwable t) {
                throw new DENOPTIMException("KabschAlignment failed.", t);
            }

            //Rototranslation of molecule B (origin is in A's center of mass!!!)
            sa.rotateAtomContainer(molB);

            // Translate B to to actual coordinates of A (instead of c.o.m.)
            Point3d cm = sa.getCenterOfMass();
            for (int ib = 0; ib < molB.getAtomCount(); ib++)
            {
                IAtom a = molB.getAtom(ib);
                Point3d oldPlace = MoleculeUtils.getPoint3d(a);
                Point3d newPlace = new Point3d(oldPlace.x + cm.x,
                                                    oldPlace.y + cm.y,
                                                    oldPlace.z + cm.z);
                a.setPoint3d(newPlace);
            }
        }
        return MoleculeUtils.getPoint3d(dummyAtm);
    }

//------------------------------------------------------------------------------
    
    /**
     * Chops one chemical structure by applying the given cutting rules.
     * @param mol
     * @param rules
     * @param logger
     * @return the list of fragments
     * @throws DENOPTIMException 
     */
    public static List<Vertex> fragmentation(IAtomContainer mol, 
            List<CuttingRule> rules, Logger logger) throws DENOPTIMException
    {   
        Fragment masterFrag = new Fragment(mol,BBType.UNDEFINED);
        IAtomContainer fragsMol = masterFrag.getIAtomContainer();
        
        // Identify bonds
        Map<String, List<MatchedBond>> matchingBonds = 
            getMatchingBondsAllInOne(fragsMol, rules, logger);
        
        // Select bonds to cut and what rule to use for cutting them
        int cutId = -1;
        for (CuttingRule rule : rules) // NB: iterator follows rule's priority
        {
            String ruleName = rule.getName();

            // Skip unmatched rules
            if (!matchingBonds.keySet().contains(ruleName))
                continue;

            for (MatchedBond tb: matchingBonds.get(ruleName)) 
            {
                IAtom atmA = tb.getAtmSubClass0();
                IAtom atmB = tb.getAtmSubClass1();

                //ignore if bond already broken
                if (!fragsMol.getConnectedAtomsList(atmA).contains(atmB))
                { 
                    continue;
                }

                // Initialize the source atoms for the attachment points
                // but may be changed to handle hapticity
                IAtom srcAPA = atmA;
                IAtom srcAPB = atmB;

                //treatment of n-hapto ligands
                if (rule.isHAPTO())
                {
                    // Get central atom (i.e., the "mono-hapto" side, 
                    // typically the metal)
                    // As a convention the central atom has subclass '0'
                    IAtom centralAtm = atmA;

                    // Get list of candidates for hapto-system: 
                    // they have same cutting Rule and central metal
                    List<IAtom> candidatesForHapto = new ArrayList<IAtom>();
                    for (MatchedBond tbForHapto : matchingBonds.get(ruleName))
                    {
                        //Consider only bond involving same central atom
                        if (tbForHapto.getAtmSubClass0() == centralAtm)
                            candidatesForHapto.add(tbForHapto.getAtmSubClass1());
                    }

                    // Select atoms in n-hapto system: contiguous neighbors with  
                    // same type of bond with the same central atom.
                    Set<IAtom> atmsInHapto = new HashSet<IAtom>();
                    atmsInHapto.add(tb.getAtmSubClass1());
                    atmsInHapto = exploreHapticity(tb.getAtmSubClass1(), 
                            centralAtm, candidatesForHapto, fragsMol);
                    if (atmsInHapto.size() == 1)
                    {
                        logger.log(Level.WARNING,"Unable to find more than one "
                                + "bond involved in high-hapticity ligand! "
                                + "Bond ignored.");
                        continue;
                    }

                    // Check existence of all bonds involved in multi-hapto system
                    boolean isSystemIntact = true;
                    for (IAtom ligAtm : atmsInHapto)
                    {
                        List<IAtom> nbrsOfLigAtm = 
                                fragsMol.getConnectedAtomsList(ligAtm);
                        if (!nbrsOfLigAtm.contains(centralAtm))
                        {
                            isSystemIntact = false;
                            break;
                        }
                    } 

                    // If not, it means that another rule already acted on the  
                    // system thus kill this attempt without generating du-atom
                    if (!isSystemIntact)
                        continue;

                    srcAPA = centralAtm;
                    srcAPB = getAPSourceAtom(masterFrag, new ArrayList<>(atmsInHapto), Arrays.asList(centralAtm));
                }

                // Storage of info for AP creation
                List<List<List<IAtom>>> listOfAtomPairs = new ArrayList<>();
                List<List<APClass>> listOfAPClasses = new ArrayList<>();
                listOfAtomPairs.add(Arrays.asList(Arrays.asList(srcAPA), Arrays.asList(srcAPB)));
                listOfAPClasses.add(Arrays.asList(rule.getAPClass0(), rule.getAPClass1()));
                cutId++;
                makeAPPairs(masterFrag, listOfAtomPairs, listOfAPClasses, cutId);
            } //end of loop over matching bonds
        } //end of loop over rules
        
        return isolateFragments(masterFrag);
    }

//------------------------------------------------------------------------------

    /**
     * Chops one chemical structure by converting the given structure of atoms
     * into attachment points anre removing the corresponding bonds.
     * @param mol the chemical structure to be chopped.
     * @param atomPairs the list of atom "pairs" to be converted into attachment 
     * points. 
     * Each pair is a list that must have only two members, corresponding
     * to the two sides of the (possibly multihapto) bond to break. 
     * Each member of the "pair" may actually be a list of atoms in case
     * of hapticity>1.
     * @param apClasses the list of AP classes to be used for the attachment points.
     * @return the list of fragments
     * @throws DENOPTIMException if the fragmentation fails.
     */
    public static List<Vertex> fragmentation(IAtomContainer mol, 
        List<List<List<IAtom>>> atomPairs, List<List<APClass>> apClasses) 
        throws DENOPTIMException
    {   
        Fragment masterFrag = new Fragment(mol,BBType.UNDEFINED);
        IAtomContainer fragsMol = masterFrag.getIAtomContainer();

        // Project the list of atoms to the new atom container
        List<List<List<IAtom>>> projectedAtomPairs = new ArrayList<>();
        for (List<List<IAtom>> atomPair : atomPairs)
        {
            List<List<IAtom>> projectedAtomPair = new ArrayList<>();
            for (List<IAtom> leftOrRightMembers : atomPair)
            {
                List<IAtom> projectedLeftOrRightMembers = new ArrayList<>();
                for (IAtom atm : leftOrRightMembers)
                {
                    projectedLeftOrRightMembers.add(fragsMol.getAtom(mol.indexOf(atm)));
                }
                projectedAtomPair.add(projectedLeftOrRightMembers);
            }
            projectedAtomPairs.add(projectedAtomPair);
        }
        makeAPPairs(masterFrag, projectedAtomPairs, apClasses, 1);
        return isolateFragments(masterFrag);
    }

//------------------------------------------------------------------------------

    private static List<Vertex> isolateFragments(Fragment masterFrag) 
    throws DENOPTIMException
    {
        List<Vertex>  fragments = new ArrayList<Vertex>();
        Set<Integer> doneAlready = new HashSet<Integer>();
        for (int idx=0 ; idx<masterFrag.getAtomCount(); idx++)
        {
            if (doneAlready.contains(idx))
                continue;
            
            Fragment cloneOfMaster = masterFrag.clone();
            IAtomContainer iac = cloneOfMaster.getIAtomContainer();
            Set<IAtom> atmsToKeep = exploreConnectivity(iac.getAtom(idx), iac);
            atmsToKeep.stream().forEach(atm -> doneAlready.add(iac.indexOf(atm)));
            
            Set<IAtom> atmsToRemove = new HashSet<IAtom>();
            for (IAtom atm : cloneOfMaster.atoms())
            {
                if (!atmsToKeep.contains(atm))
                {
                    atmsToRemove.add(atm);
                }
            }
            cloneOfMaster.removeAtoms(atmsToRemove);
            if (cloneOfMaster.getAttachmentPoints().size()>0)
                fragments.add(cloneOfMaster);
        }
        return fragments;
    }

//------------------------------------------------------------------------------

    /**
     * Makes attachment points for the given atom pairs and AP classes.
     * @param masterFrag the fragment to work on.
     * @param atomPairs the list of atom "pairs" to be converted into attachment 
     * points. 
     * Each pair is a list that must have only two members, corresponding
     * to the two sides of the (possibly multihapto) bond to break. 
     * Each member of the "pair" may actually be a list of atoms in case
     * of hapticity>1.
     * @param apClasses the list of AP classes to be used for the attachment points.
     * @param cutId the ID of the cut to be used for the attachment points.
     * @throws DENOPTIMException if the attachment points cannot be created.
     */
    private static void  makeAPPairs(Fragment masterFrag, 
        List<List<List<IAtom>>> atomPairs, List<List<APClass>> apClasses, Integer cutId) 
        throws DENOPTIMException
    {
        for (int i = 0; i < atomPairs.size(); i++)
        {
            // "pair" in the sense that the list must have two items, but each 
            // item may actually be a list of atoms in case of hapticity>1.
            List<List<IAtom>> atomPair = atomPairs.get(i);
            APClass apClassA = apClasses.get(i).get(0);
            APClass apClassB = apClasses.get(i).get(1);

            IAtom srcAPA = getAPSourceAtom(masterFrag, atomPair.get(0), atomPair.get(1));
            IAtom srcAPB =  getAPSourceAtom(masterFrag, atomPair.get(1), atomPair.get(0));
            
            //treatment of mono-hapto ligands
            IBond bnd = masterFrag.getIAtomContainer().getBond(srcAPA,srcAPB);
            if (bnd != null)
            {
                masterFrag.removeBond(bnd);
            }

            AttachmentPoint apA = masterFrag.addAPOnAtom(srcAPA, apClassA, 
                MoleculeUtils.getPoint3d(srcAPB));
            AttachmentPoint apB = masterFrag.addAPOnAtom(srcAPB, apClassB, 
                MoleculeUtils.getPoint3d(srcAPA));

            cutId++;
            apA.setCutId(cutId);
            apB.setCutId(cutId);
        }
    }

//------------------------------------------------------------------------------

    /**
     * Returns the atom that will be used as the source of the attachment point
     * possibly handling a multy-hapto system.
     * @param masterFrag the fragment to work on.
     * @param atmsInHapto the atoms to be threatedas a hapto system.
     * @param atmsOutsideHapto the atoms outside the hapto system, typically
     * the central atom, but could theoretically be more than one atom.
     * @return the atom that will be used as the source of the attachment point
     * for the hapto system.
     * @throws DENOPTIMException
     */
    private static IAtom getAPSourceAtom(Fragment masterFrag, List<IAtom> atmsInHapto, 
        List<IAtom> atmsOutsideHapto) throws DENOPTIMException
    {
        // Not really a multihapto system: return the single atoms
        if (atmsInHapto.size() == 1)
        {
            return atmsInHapto.get(0);
        }

        IAtomContainer fragsMol = masterFrag.getIAtomContainer();
        // A dummy atom will be used to define attachment point of
        // ligand with high hapticity
        Point3d dummyP3d = new Point3d(); //Used also for 2D
        for (IAtom ligAtm : atmsInHapto)
        {
            Point3d ligP3d = MoleculeUtils.getPoint3d(ligAtm);
            dummyP3d.x = dummyP3d.x + ligP3d.x;
            dummyP3d.y = dummyP3d.y + ligP3d.y;
            dummyP3d.z = dummyP3d.z + ligP3d.z;
        }

        dummyP3d.x = dummyP3d.x / (double) atmsInHapto.size();
        dummyP3d.y = dummyP3d.y / (double) atmsInHapto.size();
        dummyP3d.z = dummyP3d.z / (double) atmsInHapto.size();

        //Add Dummy atom to molecular object
        //if no other Du is already in the same position
        IAtom dummyAtm = null;
        for (IAtom oldDu : fragsMol.atoms())
        {
            if (MoleculeUtils.getSymbolOrLabel(oldDu) 
                    == DENOPTIMConstants.DUMMYATMSYMBOL)
            {
                Point3d oldDuP3d = oldDu.getPoint3d();
                if (oldDuP3d.distance(dummyP3d) < 0.002)
                {
                    dummyAtm = oldDu;
                    break;
                }
            } 
        }
    
        // Make the dummy, since it is not there already
        if (dummyAtm==null)
        {
            dummyAtm = new PseudoAtom(DENOPTIMConstants.DUMMYATMSYMBOL);
            dummyAtm.setPoint3d(dummyP3d);
            fragsMol.addAtom(dummyAtm);
        }

        // Modify connectivity of atoms involved in high-hapticity 
        // coordination creation of Du-to-ATM bonds 
        // By internal convention the bond order is "SINGLE".
        IBond.Order border = IBond.Order.valueOf("SINGLE");
        
        for (IAtom ligAtm : atmsInHapto)
        {
            List<IAtom> nbrsOfDu = fragsMol.getConnectedAtomsList(
                    dummyAtm);
            if (!nbrsOfDu.contains(ligAtm))
            {
                // Add bond with dummy
                Bond bnd = new Bond(dummyAtm,ligAtm,border);
                fragsMol.addBond(bnd);
            }
            // Remove bonds between central and coordinating atoms
            for (IAtom atmOutsideHapto : atmsOutsideHapto)
            {
                IBond oldBnd = fragsMol.getBond(atmOutsideHapto,ligAtm);
                fragsMol.removeBond(oldBnd);
            }
        }
        return dummyAtm;
    }
    
//------------------------------------------------------------------------------
    /**
     * Identifies non-central atoms involved in the same n-hapto ligand as 
     * the seed atom.
     * @param seed atom acting as starting point.
     * @param centralAtom the central atom (typically the metal) to which the
     * seed is bonded as part of the multihapto system.
     * @param candidates atoms that may belong to the multihapto ligand (i.e., 
     * atoms that have matches the cutting rule).
     * @param mol the atom container that own all the atoms we work with.
     * @return list of atoms that is confirmed to belong the 
     * multihapto system.
     */

    static Set<IAtom> exploreHapticity(IAtom seed, IAtom centralAtom, 
            List<IAtom> candidates, IAtomContainer mol)
    {
        Set<IAtom> atmsInHapto = new HashSet<IAtom>();
        atmsInHapto.add(seed);
        List<IAtom> toVisitAtoms = new ArrayList<IAtom>();
        toVisitAtoms.add(seed);
        List<IAtom> visitedAtoms = new ArrayList<IAtom>();
        while (toVisitAtoms.size()>0)
        {
            List<IAtom> toVisitLater = new ArrayList<IAtom>();
            for (IAtom atomInFocus : toVisitAtoms)
            {
                if (visitedAtoms.contains(atomInFocus) 
                        || atomInFocus==centralAtom)
                    continue;
                else 
                    visitedAtoms.add(atomInFocus);
                
                if (candidates.contains(atomInFocus))
                {
                    atmsInHapto.add(atomInFocus);
                    toVisitLater.addAll(mol.getConnectedAtomsList(atomInFocus));
                }
            }
            toVisitAtoms.clear();
            toVisitAtoms.addAll(toVisitLater);
        }
        return atmsInHapto;
    }
    
//------------------------------------------------------------------------------
    /**
     * Explores the connectivity annotating which atoms have been visited.
     * @param seed atom acting as starting point.
     * @param mol the atom container that own all the atoms we work with.
     * @return list of atoms that is confirmed to belong the continuously 
     * connected system of the seed atom.
     */

    static Set<IAtom> exploreConnectivity(IAtom seed, IAtomContainer mol)
    {
        Set<IAtom> atmsReachableFromSeed = new HashSet<IAtom>();
        List<IAtom> toVisitAtoms = new ArrayList<IAtom>();
        toVisitAtoms.add(seed);
        List<IAtom> visitedAtoms = new ArrayList<IAtom>();
        while (toVisitAtoms.size()>0)
        {
            List<IAtom> toVisitLater = new ArrayList<IAtom>();
            for (IAtom atomInFocus : toVisitAtoms)
            {
                if (visitedAtoms.contains(atomInFocus))
                    continue;
                else 
                    visitedAtoms.add(atomInFocus);
                
                atmsReachableFromSeed.add(atomInFocus);
                toVisitLater.addAll(mol.getConnectedAtomsList(atomInFocus));
            }
            toVisitAtoms.clear();
            toVisitAtoms.addAll(toVisitLater);
        }
        return atmsReachableFromSeed;
    }
    
//-----------------------------------------------------------------------------

    /**
     * Identification of the bonds matching a list of SMARTS queries
     * @param mol chemical system to be analyzed
     * @param rules priority-sorted list of cutting rules.
     * @param logger
     * @return the list of matches.
     * @throws DENOPTIMException 
     */

    public static Map<String, List<MatchedBond>> getMatchingBondsAllInOne(
            IAtomContainer mol, List<CuttingRule> rules, Logger logger) 
            throws DENOPTIMException
    {
        // Collect all SMARTS queries
        Map<String,String> smarts = new HashMap<String,String>();
        for (CuttingRule rule : rules)
        {
            smarts.put(rule.getName(),rule.getWholeSMARTSRule());
        }

        // Prepare a data structure for the return value
        Map<String, List<MatchedBond>> bondsMatchingRules = 
                new HashMap<String, List<MatchedBond>>();

        // Get all the matches to the SMARTS queries
        ManySMARTSQuery msq = new ManySMARTSQuery(mol, smarts);
        if (msq.hasProblems())
        {
            if (logger!=null)
            {
                logger.log(Level.WARNING, "Problem matching SMARTS: " 
                        + msq.getMessage());
            }
            return bondsMatchingRules;
        }

        for (CuttingRule rule : rules)
        {
            String ruleName = rule.getName();

            if (msq.getNumMatchesOfQuery(ruleName) == 0)
            {
                continue;
            }
           
            // Get atoms matching cutting rule queries
            Mappings purgedPairs = msq.getMatchesOfSMARTS(ruleName);
            
            // Evaluate subclass membership and eventually store target bonds
            List<MatchedBond> bondsMatched = new ArrayList<MatchedBond>();
            for (int[] pair : purgedPairs) 
            {
                if (pair.length!=2)
                {
                    int[] idxs = rule.getMultiatomIdxs();
                    if (idxs==null || idxs.length!=2)
                    {
                        int indxCount = 0;
                        if (idxs!=null)
                        {
                            indxCount = idxs.length;
                        }
                        throw new DENOPTIMException("Cutting rule: " + ruleName 
                        + " has identified " + pair.length + " atoms "
                        + "but " + indxCount + " atom indices. "
                        + "Cutting rules using multiatom SMARTS must identify "
                        + "2 atoms by using the " 
                        + CuttingRule.ATOMIDXS_KEY + "=i,j option, "
                        + "where i and j are the indices of the atoms in the "
                        + "multiatom SMARTS. Modify rule to include the "
                        + CuttingRule.ATOMIDXS_KEY 
                        + "=i,j option or to make it find a pair of atoms.");
                    }
                    for (int idx : idxs)
                    {
                        if (idx > pair.length)
                        {
                            throw new DENOPTIMException("Cutting rule: " + ruleName 
                            + " has identified " + pair.length + " atoms "
                            + "but "+CuttingRule.ATOMIDXS_KEY+" option "
                            + "requires " + idx + " atoms. ");
                        }
                    }
                    int[] newPair = new int[2];
                    newPair[0] = pair[idxs[0]];
                    newPair[1] = pair[idxs[1]];
                    pair = newPair;
                }
                MatchedBond tb = new MatchedBond(mol.getAtom(pair[0]),
                        mol.getAtom(pair[1]), rule);

                //TODO-gg
                System.out.println("Matched bond: " 
                + MoleculeUtils.getAtomRef(mol.getAtom(pair[0]), mol) + " - " 
                + MoleculeUtils.getAtomRef(mol.getAtom(pair[1]), mol));
                
                // Apply any further option of the cutting rule
                if (tb.satisfiesRuleOptions(logger))
                    bondsMatched.add(tb);
            }

            if (!bondsMatched.isEmpty())
                bondsMatchingRules.put(ruleName, bondsMatched);
        }

        return bondsMatchingRules;
    }
    
//------------------------------------------------------------------------------
    
    /**
     * Management of fragments: includes application of fragment filters, 
     * rejection rules, and collection rules (also of isomorphic fragments, thus
     * management of duplicates) to manipulate collection of fragments.
     */
    public static void manageFragmentCollection(File input, 
            FragmenterParameters settings,
            File output, Logger logger) throws DENOPTIMException, IOException, 
                IllegalArgumentException, UndetectedFileFormatException
    {
        FileInputStream fis = new FileInputStream(input);
        IteratingSDFReader reader = new IteratingSDFReader(fis, 
                DefaultChemObjectBuilder.getInstance());

        int index = -1;
        int maxBufferSize = 2000;
        List<Vertex> buffer = new ArrayList<Vertex>(500);
        try {
            while (reader.hasNext())
            {
                index++;
                if (logger!=null)
                {
                    logger.log(Level.FINE,"Processing fragment " + index);
                }
                Vertex frag = new Fragment(reader.next(), BBType.UNDEFINED);
                manageFragmentCollection(frag, index, settings,
                        buffer, logger);
                
                // If max buffer size is reached, then bump to file
                if (buffer.size() >= maxBufferSize)
                {
                    DenoptimIO.writeVertexesToFile(output, FileFormat.VRTXSDF, 
                            buffer, true);
                    buffer.clear();
                }
            }
        } finally {
            reader.close();
        }
        if (buffer.size() < maxBufferSize)
        {
            DenoptimIO.writeVertexesToFile(output, FileFormat.VRTXSDF, 
                    buffer, true);
            buffer.clear();
        }
    }
    
//------------------------------------------------------------------------------
    
    /**
     * Management of fragments: includes application of fragment filters, 
     * rejection rules, and collection rules (also of isomorphic fragments, thus
     * management of duplicates) to manipulate collection of fragments.
     * @param frag the fragment to analyze now. This is a fragment that is 
     * candidates to enter the collection of fragments.
     * @param fragCounter fragment index. Used only for logging purposes.
     * @param settings configuration of the filters and methods uses throughout 
     * the fragmentation and pre-/post-processing of fragments.
     * @param collector where accepted fragments are collected. This is the 
     * collection of fragment where we want to put <code>frag</code>.
     * @param logger where to direct all log.
     * @throws DENOPTIMException
     * @throws IllegalArgumentException
     * @throws UndetectedFileFormatException
     * @throws IOException
     */
    public static void manageFragmentCollection(Vertex frag, int fragCounter, 
            FragmenterParameters settings, 
            List<Vertex> collector, Logger logger) 
                    throws DENOPTIMException, IllegalArgumentException, 
                    UndetectedFileFormatException, IOException
    {

        if (!filterFragment((Fragment) frag, settings, logger))
        {
            return;
        }
        
        //Compare with list of fragments to ignore
        if (settings.getIgnorableFragments().size() > 0)
        {
            if (settings.getIgnorableFragments().stream()
                    .anyMatch(ignorable -> ((Fragment)frag)
                            .isIsomorphicTo(ignorable)))
            {
                if (logger!=null)
                {
                    logger.log(Level.FINE,"Fragment " + fragCounter 
                            + " is ignorable.");
                }
                return;
            }
        }
        
        //Compare with list of fragments to retain
        if (settings.getTargetFragments().size() > 0)
        {
            if (!settings.getTargetFragments().stream()
                    .anyMatch(ignorable -> ((Fragment)frag)
                            .isIsomorphicTo(ignorable)))
            {
                if (logger!=null)
                {
                    logger.log(Level.FINE,"Fragment " + fragCounter 
                          + " doesn't match any target: rejected.");
                }
                return;
            }
        }
        
        // Add dummy atoms on linearities
        if (MoleculeUtils.getDimensions(frag.getIAtomContainer())==3 
                && settings.doAddDuOnLinearity())
        {
            DummyAtomHandler.addDummiesOnLinearities((Fragment) frag,
                    settings.getLinearAngleLimit());
        }
        
         // Management of duplicate fragments:
         // -> identify duplicates (isomorphic fragments), 
         // -> keep one (or more, if we want to sample the isomorphs),
         // -> reject the rest.
        if (settings.doManageIsomorphicFamilies())
        {
            synchronized (settings.MANAGEMWSLOTSSLOCK)
            {
                String mwSlotID = getMWSlotIdentifier(frag, 
                        settings.getMWSlotSize());

                File mwFileUnq = settings.getMWSlotFileNameUnqFrags(
                        mwSlotID);
                File mwFileAll = settings.getMWSlotFileNameAllFrags(
                        mwSlotID);
                
                // Compare this fragment with previously seen ones
                Vertex unqVersion = null;
                if (mwFileUnq.exists())
                {
                    List<Vertex> knownFrags = 
                            DenoptimIO.readVertexes(mwFileUnq,BBType.UNDEFINED);
                    unqVersion = knownFrags.stream()
                        .filter(knownFrag -> 
                            ((Fragment)frag).isIsomorphicTo(knownFrag))
                        .findAny()
                        .orElse(null);
                }
                if (unqVersion!=null)
                {
                    // Identify this unique fragment
                    String isoFamID = unqVersion.getProperty(
                            DENOPTIMConstants.ISOMORPHICFAMILYID)
                            .toString();
                    
                    // Do we already have enough isomorphic family members 
                    // for this fragment?
                    int sampleSize = settings.getIsomorphsCount()
                            .get(isoFamID);
                    if (sampleSize < settings.getIsomorphicSampleSize())
                    {
                        // Add this isomorphic version to the sample
                        frag.setProperty(
                                DENOPTIMConstants.ISOMORPHICFAMILYID,
                                isoFamID);
                        settings.getIsomorphsCount().put(isoFamID,
                                sampleSize+1);
                        DenoptimIO.writeVertexToFile(mwFileAll, 
                                FileFormat.VRTXSDF, frag, true);
                        collector.add(frag);
                    } else {
                        // This would be inefficient in the long run
                        // because it by-passes the splitting by MW. 
                        // Do not do it!
                        /*
                        if (logger!=null)
                        {
                            logger.log(Level.FINE,"Fragment " 
                                  + fragCounter 
                                  + " is isomorphic to unique fragment " 
                                  + unqVersionID + ", but we already "
                                  + "have a sample of " + sampleSize
                                  + ": ignoring this fragment from now "
                                  + "on.");
                        }
                        settings.getIgnorableFragments().add(frag);
                        */
                    }
                } else {
                    // This is a never-seen fragment
                    String isoFamID = settings.newIsomorphicFamilyID();
                    frag.setProperty(
                            DENOPTIMConstants.ISOMORPHICFAMILYID,
                            isoFamID);
                    settings.getIsomorphsCount().put(isoFamID, 1);
                    DenoptimIO.writeVertexToFile(mwFileUnq, 
                            FileFormat.VRTXSDF, frag, true);
                    DenoptimIO.writeVertexToFile(mwFileAll, 
                            FileFormat.VRTXSDF, frag, true);
                    collector.add(frag);
                }
            } // end synchronized block
        } else {
            //If we are here, we did not ask to remove duplicates
            collector.add(frag);
        }
    }

//------------------------------------------------------------------------------
    
    /**
     * Filter fragments according to the criteria defined in the settings. Log
     * is sent to logger in the {@link FragmenterParameters} argument.
     * @param frag the fragment to analyze. 
     * @param settings collection of settings including filtering criteria.
     * @return <code>true</code> if the fragment should be kept, or 
     * <code>false</code> if any of the filtering criteria is offended and,
     * therefore, the fragment should be rejected.
     */
    public static boolean filterFragment(Fragment frag, 
            FragmenterParameters settings)
    {
       return filterFragment(frag, settings, settings.getLogger());
    }

//------------------------------------------------------------------------------
    
    /**
     * Filter fragments according to the criteria defined in the settings.
     * @param frag the fragment to analyze. 
     * @param settings collection of settings including filtering criteria.
     * @param logger where to direct log messages. This is typically different 
     * from the logger registered in the {@link FragmenterParameters}, which is
     * the master logger, as we want thread-specific logging.
     * @return <code>true</code> if the fragment should be kept, or 
     * <code>false</code> if any of the filtering criteria is offended and,
     * therefore, the fragment should be rejected.
     */
    public static boolean filterFragment(Fragment frag, 
            FragmenterParameters settings, Logger logger)
    {
        // Default filtering criteria: get ring of R/*/X/Xx
        for (IAtom atm : frag.atoms())
        {
            if (MoleculeUtils.isElement(atm))
            {
                continue;
            }
            String smb = MoleculeUtils.getSymbolOrLabel(atm);
            if (DENOPTIMConstants.DUMMYATMSYMBOL.equals(smb))
            {
                continue;
            }
            logger.log(Level.FINE,"Removing fragment contains non-element '"
                    + smb + "'");
            return false;
        }

        if (settings.isWorkingIn3D()) 
        {   
            // Incomplete 3D fragmentation: an atom has the same coords of an AP.
            for (AttachmentPoint ap : frag.getAttachmentPoints())
            {
                Point3d ap3d = ap.getDirectionVector();
                if (ap3d!=null)
                {
                    for (IAtom atm : frag.atoms())
                    {
                        Point3d atm3d = MoleculeUtils.getPoint3d(atm);
                        double dist = ap3d.distance(atm3d);
                        if (dist < 0.0002)
                        {
                            logger.log(Level.FINE,"Removing fragment with AP"
                            + frag.getIAtomContainer().indexOf(atm)
                            + " and atom " + MoleculeUtils.getSymbolOrLabel(atm)
                            + " coincide.");
                            return false;
                        }   
                    }
                }
            }
        }
        if (settings.doRejectWeirdIsotopes())
        {
            for (IAtom atm : frag.atoms())
            {
                if (MoleculeUtils.isElement(atm))
                {
                    // Unconfigured isotope has null mass number
                    if (atm.getMassNumber() == null)
                        continue;
                    
                    String symb =  MoleculeUtils.getSymbolOrLabel(atm);
                    int a = atm.getMassNumber();
                    try {
                        IIsotope major = Isotopes.getInstance().getMajorIsotope(symb);
                        if (a != major.getMassNumber())
                        {
                            logger.log(Level.FINE,"Removing fragment containing "
                                    + "isotope "+symb+a+".");
                            return false;
                        }
                    } catch (Throwable t) {
                        logger.log(Level.WARNING,"Not able to perform Isotope"
                                + "detection.");
                    }
                }
                
            }
        }
        
        // User-controlled filtering criteria
        
        if (settings.getRejectedElements().size() > 0)
        {
            for (IAtom atm : frag.atoms())
            {
                String symb = MoleculeUtils.getSymbolOrLabel(atm);
                if (settings.getRejectedElements().contains(symb))
                {
                    logger.log(Level.FINE,"Removing fragment containing '" 
                            + symb + "'.");
                    return false;
                }
            }
        }
        
        if (settings.getRejectedFormulaLessThan().size() > 0
                || settings.getRejectedFormulaMoreThan().size() > 0)
        {
            Map<String,Double> eaMol = FormulaUtils.getElementalanalysis(
                    frag.getIAtomContainer());
            
            for (Map<String,Double> criterion : 
                settings.getRejectedFormulaMoreThan())
            {
                for (String el : criterion.keySet())
                {
                    if (eaMol.containsKey(el))
                    {
                        // -0.5 to make it strictly less-than
                        if (eaMol.get(el) - criterion.get(el) > 0.5)
                        {
                            logger.log(Level.FINE,"Removing fragment that "
                                    + "contains too much '" + el + "' "
                                    + "as requested by formula"
                                    + "-based (more-than) settings (" + el
                                    + eaMol.get(el)  + " > " + criterion + ").");
                            return false;
                        }
                    }
                }
            }
            
            Map<String,Double> criterion = settings.getRejectedFormulaLessThan();
            for (String el : criterion.keySet())
            {
                if (!eaMol.containsKey(el))
                {
                    logger.log(Level.FINE,"Removing fragment that does not "
                            + "contain '" + el + "' as requested by formula"
                            + "-based (less-than) settings.");
                    return false;
                } else {
                    // 0.5 to make it strictly more-than
                    if (eaMol.get(el) - criterion.get(el) < -0.5)
                    {
                        logger.log(Level.FINE,"Removing fragment that "
                                + "contains too little '" + el + "' "
                                + "as requested by formula"
                                + "-based settings (" + el
                                + eaMol.get(el)  + " < " + criterion + ").");
                        return false;
                    }
                }
            }
            
        }
        
        if (settings.getRejectedAPClasses().size() > 0)
        {
            for (APClass apc : frag.getAllAPClasses())
            {
                for (String s : settings.getRejectedAPClasses())
                {
                    if (apc.toString().startsWith(s))
                    {
                        logger.log(Level.FINE,"Removing fragment with APClass "
                                + apc);
                        return false;
                    }    
                }
            }
        }
        
        if (settings.getRejectedAPClassCombinations().size() > 0)
        {
            loopOverCombinations:
            for (String[] conditions : settings.getRejectedAPClassCombinations())
            {
                for (int ip=0; ip<conditions.length; ip++)
                {   
                    String condition = conditions[ip];
                    boolean found = false;
                    for (APClass apc : frag.getAllAPClasses())
                    {
                        if (apc.toString().startsWith(condition))
                        {
                            found = true;
                            continue;
                        }
                    }
                    if (!found)
                        continue loopOverCombinations;
                    // Here we do have at least one AP satisfying the condition.
                }
                // Here we manage or satisfy all conditions. Therefore, we can
                // reject this fragment
                
                String allCondsAsString = "";
                for (int i=0; i<conditions.length; i++)
                    allCondsAsString = allCondsAsString + " " + conditions[i];
                
                logger.log(Level.FINE,"Removing fragment with combination of "
                        + "APClasses matching '" + allCondsAsString + "'.");
                return false;
            }
        }
        
        if (settings.getMaxFragHeavyAtomCount()>0 
                || settings.getMinFragHeavyAtomCount()>0)
        {
            int totHeavyAtm = 0;
            for (IAtom atm : frag.atoms())
            {
                if (MoleculeUtils.isElement(atm))
                {
                    String symb = MoleculeUtils.getSymbolOrLabel(atm);
                    if ((!symb.equals("H")) && (!symb.equals(
                            DENOPTIMConstants.DUMMYATMSYMBOL)))
                        totHeavyAtm++;
                }
            }
            if (settings.getMaxFragHeavyAtomCount() > 0 
                    && totHeavyAtm > settings.getMaxFragHeavyAtomCount())
            {
                logger.log(Level.FINE,"Removing fragment with too many atoms (" 
                        + totHeavyAtm + " < " 
                        + settings.getMaxFragHeavyAtomCount() 
                        + ")");
                return false;
            }
            if (settings.getMinFragHeavyAtomCount() > 0 
                    && totHeavyAtm < settings.getMinFragHeavyAtomCount())
            {
                logger.log(Level.FINE,"Removing fragment with too few atoms (" 
                        + totHeavyAtm + " < " 
                        + settings.getMinFragHeavyAtomCount() 
                        + ")");
                return false;
            }
        }
        
        if (settings.getFragRejectionSMARTS().size() > 0)
        {
            ManySMARTSQuery msq = new ManySMARTSQuery(frag.getIAtomContainer(),
                    settings.getFragRejectionSMARTS());
            if (msq.hasProblems())
            {
                logger.log(Level.WARNING,"Problems evaluating SMARTS-based "
                        + "rejection criteria. " + msq.getMessage());
            }
        
            for (String criterion : settings.getFragRejectionSMARTS().keySet())
            {
                if (msq.getNumMatchesOfQuery(criterion)>0)
                {
                    logger.log(Level.FINE,"Removing fragment that matches "
                            + "SMARTS-based rejection criteria '" + criterion 
                            + "'.");
                    return false;
                }
            }
        }
        
        if (settings.getFragRetentionSMARTS().size() > 0)
        {
            ManySMARTSQuery msq = new ManySMARTSQuery(frag.getIAtomContainer(),
                    settings.getFragRetentionSMARTS());
            if (msq.hasProblems())
            {
                logger.log(Level.WARNING,"Problems evaluating SMARTS-based "
                        + "rejection criteria. " + msq.getMessage());
            }
        
            boolean matchesAny = false;
            for (String criterion : settings.getFragRetentionSMARTS().keySet())
            {
                if (msq.getNumMatchesOfQuery(criterion) > 0)
                {
                    matchesAny = true;
                    break;
                }
            }
            if (!matchesAny)
            {
                logger.log(Level.FINE,"Removing fragment that does not "
                        + "match any SMARTS-based retention criteria.");
                return false;
            }
        }
        return true;
    }
    
//------------------------------------------------------------------------------
  
    /**
     * Determines the name of the MW slot to use when comparing the given
     * fragment with previously stored fragments.
     * @param frag the fragment for which we want the MW slot identifier.
     * @param slotSize the size of the MW slot.
     * @return the MW slot identifier.
     */
    public static String getMWSlotIdentifier(Vertex frag, int slotSize)
    {
        for (IAtom a : frag.getIAtomContainer().atoms())
        {
            if (a.getImplicitHydrogenCount()==null)
                a.setImplicitHydrogenCount(0);
        }
        double mw = AtomContainerManipulator.getMass(frag.getIAtomContainer());
        int slotNum = (int) (mw / (Double.valueOf(slotSize)));
        return slotNum*slotSize + "-" + (slotNum+1)*slotSize;
    }
    
//------------------------------------------------------------------------------
    
    public static Vertex getRCVForAP(AttachmentPoint ap, APClass rcvApClass) 
            throws DENOPTIMException
    {
        IAtomContainer mol = SilentChemObjectBuilder.getInstance()
                .newAtomContainer();
        Point3d apv = ap.getDirectionVector();
        mol.addAtom(new PseudoAtom(RingClosingAttractor.RCALABELPERAPCLASS.get(
                    rcvApClass), 
                new Point3d(
                    Double.valueOf(apv.x),
                    Double.valueOf(apv.y),
                    Double.valueOf(apv.z))));
        
        Fragment rcv = new Fragment(mol, BBType.FRAGMENT);

        Point3d aps = MoleculeUtils.getPoint3d(
                ap.getOwner().getIAtomContainer().getAtom(
                        ap.getAtomPositionNumber()));
        rcv.addAP(0, rcvApClass, new Point3d(
                Double.valueOf(aps.x),
                Double.valueOf(aps.y),
                Double.valueOf(aps.z)));

        try {
            rcv.setAsRCV(true);
        } catch (DENOPTIMException e) {
            // Not possible, unless the code above is changed to add more than one AP
            throw new IllegalStateException(e);
        }
        return rcv;
    }
    
//------------------------------------------------------------------------------
    
    /**
     * Converts a molecule into a {@link DGraph} by fragmentation and 
     * re-assembling of the fragments.
     * @param mol the molecule to convert
     * @param frgParams the parameters for the fragmentation.
     * @param fragSpace the definition of the fragment space to consider when
     * generating fragments.
     * @param cleanupAPProperties if <code>true</code>, the AP properties are
     * cleaned up after the fragmentation.
     * @return the graph.
     * @throws DENOPTIMException 
     */

    public static DGraph makeGraphFromFragmentationOfMol(IAtomContainer mol,
        FragmenterParameters frgParams, FragmentSpace fragSpace,
        boolean cleanupAPProperties) 
            throws DENOPTIMException
    {
        double linearAngleLimit = frgParams.getLinearAngleLimit();
        boolean embedRingsInTemplates = frgParams.embedRingsInTemplate();
        ContractLevel ringTmplContract = frgParams.getEmbeddedRingsContract();
        ScaffoldingPolicy scaffoldingPolicy = frgParams.getScaffoldingPolicy();
        
        boolean fragmentationByTemplateGraph = frgParams.getFragmentationTmpls().size()>0;

        // Fragmentation also records properties in the APs and Atoms as to
        // allow reconstruction of the appropriate edges and assignation of
        // building block types.
        List<Vertex> fragments = fragmentation(mol, frgParams, fragSpace);

        for (Vertex v : fragments)
        {
            // For Templates this has been done in deeper recursions
            if (v instanceof Fragment)
            {
                Fragment frag = (Fragment) v;
                
                // This is done to set the symmetry relations in each vertex
                frag.updateAPs();
                
                // Add linearity-breaking dummy atoms
                DummyAtomHandler.addDummiesOnLinearities(frag, linearAngleLimit);
            }
        }
        if (fragments.size()==0)
        {
            throw new DENOPTIMException("Fragmentation of molecule with "
                    + mol.getAtomCount() + " atoms produced 0 fragments.");
        }
        
        // Define which fragment is the scaffold
        Vertex firstVertex = null;
        if (fragmentationByTemplateGraph)
        {
            for (Vertex v : fragments)
            {
                if (v.getBuildingBlockType() == BBType.SCAFFOLD)
                {
                    firstVertex = v;
                    break;
                }
            }
            if (firstVertex==null)
            {
                firstVertex = fragments.get(0);
            }
        } else {
            switch (scaffoldingPolicy)
            {
                case ELEMENT:
                {
                    for (Vertex v : fragments)
                    {
                        if (v instanceof Fragment)
                        {
                            boolean setAsScaffold = false;
                            IAtomContainer iac = v.getIAtomContainer();
                            for (IAtom atm : iac.atoms())
                            {
                                if (scaffoldingPolicy.label.equals(
                                        MoleculeUtils.getSymbolOrLabel(atm)))
                                {
                                    setAsScaffold = true;
                                    break;
                                }
                            }
                            if (setAsScaffold)
                            {
                                firstVertex = v;
                                firstVertex.setBuildingBlockType(BBType.SCAFFOLD);
                                break;
                            }
                        }
                    }
                    break;
                }

                case LARGEST_FRAGMENT:
                {
                    try {
                        firstVertex = fragments.stream()
                                .max(Comparator.comparing(
                                        Vertex::getHeavyAtomsCount))
                                .get();
                    } catch (Exception e)
                    {
                        throw new DENOPTIMException("Cannot get largest fragment "
                                + "among " + fragments.size() + " fragments.", e);
                    }
                    firstVertex.setBuildingBlockType(BBType.SCAFFOLD);
                    break;
                }

                case NONE:
                {
                    firstVertex = fragments.get(0);
                    firstVertex.setBuildingBlockType(BBType.FRAGMENT);
                    break;
                }
            }
            if (firstVertex==null)
            {
                throw new DENOPTIMException("No fragment matches criteria to be "
                        + "identified as the " 
                        + BBType.SCAFFOLD.toString().toLowerCase() + ".");
            }
        }
        
        // Build the graph
        DGraph graph = new DGraph();
        graph.addVertex(firstVertex);
        AtomicInteger vId = new AtomicInteger(1);
        for (int i=1; i<fragments.size(); i++)
        {
            appendVertexesToGraphFollowingCutIds(graph, vId, fragments);
        }

        // Set symmetry relations: these depend on which scaffold we have chosen
        graph.detectSymVertexSets();
        
        // Identify capping groups, i.e., fragments that reflect the capping 
        // groups found in the fragment space, if any.
        if (fragSpace!=null && fragSpace.getCappingMap()!=null)
        {
            for (Vertex v : graph.getVertexList())
            {
                if (v.getAttachmentPoints().size()!=1 || v.isRCV())
                    continue;
                
                if (v.getAP(0).getLinkedAPThroughout()==null) {
                    continue;
                }
                APClass srcAPC = v.getAP(0).getLinkedAPThroughout().getAPClass();
                APClass capAPC = fragSpace.getAPClassOfCappingVertex(srcAPC);
                Vertex cap = fragSpace.getCappingVertexWithAPClass(capAPC);
                if (cap==null)
                    continue;
                
                if (!(v instanceof Fragment && cap instanceof Fragment))
                    continue;
                    
                Fragment f = (Fragment) v;
                // NB: here we ignore APClasses and Du atoms
                if (f.isIsomorphicTo(cap, true))
                {
                    v.setBuildingBlockType(BBType.CAP);
                    v.getAP(0).setAPClass(capAPC);
                }
            }
        }

        if (embedRingsInTemplates && !fragmentationByTemplateGraph)
        {
            try {
                graph = graph.embedPatternsInTemplates(GraphPattern.RING, 
                        fragSpace, ringTmplContract);
            } catch (DENOPTIMException e) {
                graph.cleanup();
                throw new DENOPTIMException("Unable to embed patterns in templates.", e);
            }
        }

        if (cleanupAPProperties)
        {
            graph.clearAPProperty(AttachmentPoint.APPROPMATCHEDAP);
        }
        
        return graph;
    }
    
//------------------------------------------------------------------------------
    
    private static void appendVertexesToGraphFollowingCutIds(DGraph graph,
            AtomicInteger vId, List<Vertex> vertexes) throws DENOPTIMException
    {
        // We seek for the last and non-RCV vertex added to the graph
        Vertex lastlyAdded = null;
        for (int i=-1; i>-4; i--)
        {
            lastlyAdded = graph.getVertexList().get(
                    graph.getVertexList().size()+i);
            if (!lastlyAdded.isRCV())
                break;
        }
        for (AttachmentPoint apI : lastlyAdded.getAttachmentPoints())
        {
            if (!apI.isAvailable() || apI.getCutId()==-1)
                continue;

            for (int j=0; j<vertexes.size(); j++)
            {
                Vertex fragJ = vertexes.get(j);
                
                boolean ringClosure = false;
                if (graph.containsVertex(fragJ))
                {   
                    ringClosure = true;
                }
                for (AttachmentPoint apJ : fragJ.getAttachmentPoints())
                {
                    if (apI==apJ)
                        continue;

                    if (!apI.isAvailable() || !apJ.isAvailable())
                        continue;

                    if (apJ.getCutId()==-1)
                        continue;

                    if (apI.getCutId()==apJ.getCutId())
                    {
                        if (ringClosure)
                        {
                            Vertex rcvI = getRCVForAP(apI,
                                    APClass.make(APClass.ATPLUS, 0, 
                                            BondType.ANY));
                            rcvI.setBuildingBlockType(BBType.FRAGMENT);
                            rcvI.setVertexId(vId.getAndIncrement());
                            graph.appendVertexOnAP(apI, rcvI.getAP(0));
                            
                            Vertex rcvJ = getRCVForAP(apJ,
                                    APClass.RCACLASSMINUS);
                            rcvJ.setBuildingBlockType(BBType.FRAGMENT);
                            rcvJ.setVertexId(vId.getAndIncrement());
                            graph.appendVertexOnAP(apJ, rcvJ.getAP(0));
                            graph.addRing(rcvI, rcvJ);
                        } else {
                            fragJ.setBuildingBlockType(BBType.FRAGMENT);
                            fragJ.setVertexId(vId.getAndIncrement());
                            graph.appendVertexOnAP(apI, apJ);
                            
                            // Recursion into the branch of the graph that is
                            // rooted onto the lastly added vertex
                            appendVertexesToGraphFollowingCutIds(graph, vId, 
                                    vertexes);
                        }
                    }
                }
            }
        }
    }

//------------------------------------------------------------------------------

}
