package denoptim.fragmenter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.openscience.cdk.interfaces.IAtom;
import org.openscience.cdk.interfaces.IAtomContainer;
import org.openscience.cdk.interfaces.IBond;
import org.openscience.cdk.silent.SilentChemObjectBuilder;

import denoptim.constants.DENOPTIMConstants;
import denoptim.utils.MoleculeUtils;

public class TopoTemplateProducer 
{
    
    /**
     * Set of topology-critical atoms
     */
    Set<IAtom> topoCriticalAtoms = new HashSet<>();

    /**
     * The original {@link IAtomContainer} to produce a topology-critical template for.
     */
    IAtomContainer originalIAC;

    /**
     * Flag recording whether we could only produce a H-depleted template.
     */
    boolean produceHDepleted = false;

    /**
     * Logger.
     */
    private final Logger logger = Logger.getLogger(TopoTemplateProducer.class.getName());

    /**
     * Property used to trace vertex membership for atoms. Comes from the
     * action of {@link ThreeDimTreeBuilder}.
     */
    private final static String ATMPROPERTYUSEDASID = DENOPTIMConstants.ATMPROPVERTEXPATH;

    /**
     * Property used to store the original index of an atom in the original {@link IAtomContainer}.
     */
    public final static String ATMPROPORIGINALINDEX = "DENOPTIM_ORIGINAL_ATOM_INDEX";

//-----------------------------------------------------------------------------

    /**
     * Constructor.
     * @param originalIAC the original {@link IAtomContainer} to produce a 
     * topology-critical template for.
     */
    public TopoTemplateProducer(IAtomContainer originalIAC) 
    {
        this.originalIAC = originalIAC;
        initialize();
    }

//-----------------------------------------------------------------------------

    private void initialize() 
    {
        // Find all boundary atoms: atoms connected to atoms with different 
        // different vertex "paths" (IDs separated by commas, thus representing 
        // path from outernmost vertexes to innermost vertexes , across template 
        // barriers).
        Set<IAtom> boundaryAtoms = new HashSet<>();
        Map<IAtom, String> atomToVertexId = new HashMap<>();
        Set<String> visitedVertexIds = new HashSet<>();
        Set<String> visitedVertexIdsBoundaries = new HashSet<>();
        Set<IAtom> atomsWithAPs = new HashSet<>();

        // collect vertex IDs and identify boundary atoms
        for (IAtom atom : originalIAC.atoms())
        {
            Object pathProp = atom.getProperty(ATMPROPERTYUSEDASID);
            if (pathProp == null)
            {
                // If no vertex ID or path, keep all atoms (can't optimize)
                produceHDepleted = true;
                pathProp = -1L;
            }
            String vid = pathProp.toString();
            visitedVertexIds.add(vid);
            atomToVertexId.put(atom, vid);


            Object apsProp = atom.getProperty(DENOPTIMConstants.ATMPROPAPS);
            if (apsProp != null)
            {
                atomsWithAPs.add(atom);
            }

            // Check neighbors for different vertex IDs
            List<IAtom> neighbors = originalIAC.getConnectedAtomsList(atom);
            for (IAtom neighbor : neighbors)
            {
                Object nbrPathProp = neighbor.getProperty(ATMPROPERTYUSEDASID);
                if (nbrPathProp != null)
                {
                    String nbrVid = nbrPathProp.toString();
                    if (!vid.equals(nbrVid))
                    {
                        boundaryAtoms.add(atom);
                        boundaryAtoms.add(neighbor);
                        visitedVertexIdsBoundaries.add(vid);
                        visitedVertexIdsBoundaries.add(nbrVid);
                        break;
                    }
                }
            }
        }

        // NB: is we have a single vertex in the template, then there are no boundary atom!
        // We'll go forward with the H-depleted version.

        // Ensure we have visited all vertexes, or H-depleted version is needed
        visitedVertexIds.removeAll(visitedVertexIdsBoundaries);
        if (!visitedVertexIds.isEmpty())
        {
            produceHDepleted = true;
        }
        
        // If no boundary atoms found, all atoms have same vertex ID, 
        // fold to using H-depleted version
        if (boundaryAtoms.isEmpty())
        {
            produceHDepleted = true;
        }

        if (produceHDepleted)
        {
            // We did not manage to find a sensible subset possibly because the input
            // is a disconnected graph, or a single-vertex graph.
            // So, we make a simplified version removing all H and dummy atoms.
            topoCriticalAtoms.addAll(nonHydrogenSkeleton(atomsWithAPs));
        } else {
            // Use the boundaries to identify the smallest set of atoms needed
            // to identify matching topology. 
            // For each pair of boundary atoms, find shortest path
            List<IAtom> boundaryList = new ArrayList<>(boundaryAtoms);
            for (int i = 0; i < boundaryList.size(); i++)
            {
                for (int j = i + 1; j < boundaryList.size(); j++)
                {
                    IAtom start = boundaryList.get(i);
                    IAtom end = boundaryList.get(j);
                    
                    // Find shortest path between these boundary atoms
                    //
                    // WARNING: this method can be very costly for large molecules.
                    //
                    List<IAtom> path = MoleculeUtils.findShortestPath(originalIAC, 
                        start, end, atomToVertexId);
                    if (path != null)
                    {
                        topoCriticalAtoms.addAll(path);
                    }
                }
            }
            // A shortest-path skeleton can embed in the template in more than
            // one way. Add further non-H atoms, one bond-shell at a time, until
            // a single set of template atoms is matched, or every non-H atom
            // is included. A remaining multiplicity is symmetry of that skeleton.
            extendUntilUniqueSelfMatch(nonHydrogenSkeleton(atomsWithAPs));
        }

        // Log
        if (logger.isLoggable(Level.FINE))
        {
            StringBuilder sb = new StringBuilder();
            sb.append("Topologically critical atoms: " + topoCriticalAtoms.size() + "\n");
            for (IAtom atm : topoCriticalAtoms)
            {
                sb.append(MoleculeUtils.getAtomRef(atm, originalIAC) + "\n");
            }
            logger.fine(sb.toString());
        }
    }

//-----------------------------------------------------------------------------

    /**
     * Atoms kept by the hydrogen-depleted template: every non-hydrogen atom,
     * plus hydrogens and dummy atoms that carry an attachment point.
     */
    private Set<IAtom> nonHydrogenSkeleton(Set<IAtom> atomsWithAPs)
    {
        Set<IAtom> skeleton = new HashSet<>();
        for (IAtom atom : originalIAC.atoms())
        {
            if (MoleculeUtils.getSymbolOrLabel(atom).equals(
                    DENOPTIMConstants.DUMMYATMSYMBOL))
            {
                if (atomsWithAPs.contains(atom))
                {
                    skeleton.add(atom);
                }
                continue;
            }
            if (atom.getSymbol().equals("H"))
            {
                if (atomsWithAPs.contains(atom))
                {
                    skeleton.add(atom);
                }
            } else {
                skeleton.add(atom);
            }
        }
        return skeleton;
    }

//-----------------------------------------------------------------------------

    /**
     * Adds bond-shells of {@code ceiling} until the critical atoms match one
     * distinct set of atoms in {@link #originalIAC}. Several assignments that
     * occupy the same atoms count as one match. Growth stops when every ceiling
     * atom has been added, even if symmetry still leaves more than one match.
     */
    private void extendUntilUniqueSelfMatch(Set<IAtom> ceiling)
    {
        while (countDistinctSelfMatches() != 1
                && !topoCriticalAtoms.containsAll(ceiling))
        {
            if (addNextCeilingShell(ceiling).isEmpty())
            {
                topoCriticalAtoms.addAll(ceiling);
                break;
            }
        }
    }

//-----------------------------------------------------------------------------

    /**
     * Adds every ceiling atom bonded to the current critical set.
     * @return the atoms added, empty when the remaining ceiling atoms are not
     * neighbors of the current set
     */
    private Set<IAtom> addNextCeilingShell(Set<IAtom> ceiling)
    {
        Set<IAtom> added = new HashSet<>();
        for (IAtom atom : new ArrayList<>(topoCriticalAtoms))
        {
            for (IAtom neighbor : originalIAC.getConnectedAtomsList(atom))
            {
                if (ceiling.contains(neighbor)
                        && !topoCriticalAtoms.contains(neighbor))
                {
                    topoCriticalAtoms.add(neighbor);
                    added.add(neighbor);
                }
            }
        }
        return added;
    }

//-----------------------------------------------------------------------------

    /**
     * @return how many different sets of atoms in {@link #originalIAC} match
     * the current critical atoms. Assignments that cover the same atoms count
     * once. Zero when the comparison could not be made.
     */
    private int countDistinctSelfMatches()
    {
        if (topoCriticalAtoms.isEmpty())
        {
            return 0;
        }
        try
        {
            IAtomContainer query = getTemplateWithBufferShell(0);
            IAtomContainer target = MoleculeUtils.makeSameAs(originalIAC);
            List<List<Map<IAtom,IAtom>>> mappings =
                    MoleculeUtils.findMaximumDisjointPlacements(query, target, logger);
            Set<String> distinctSets = new HashSet<>();
            for (List<Map<IAtom,IAtom>> overall : mappings)
            {
                for (Map<IAtom,IAtom> placement : overall)
                {
                    List<Integer> targetIndices = new ArrayList<>();
                    for (IAtom targetAtom : placement.values())
                    {
                        targetIndices.add(target.indexOf(targetAtom));
                    }
                    Collections.sort(targetIndices);
                    distinctSets.add(targetIndices.toString());
                }
            }
            return distinctSets.size();
        }
        catch (Exception e)
        {
            logger.log(Level.WARNING, "Could not count self-matches of the "
                    + "topology template: " + e.getMessage());
            return 0;
        }
    }

//-----------------------------------------------------------------------------

    /**
     * Produced a new {@link IAtomContainer} containing all the atoms needed to
     * define the topology of the original graph plus all the atoms that are 
     * connected by the number of bonds defined by the buffer shell size.
     * @param bufferShellSize the number of bonds to consider when defining the
     * depth of the buffer shell around the topology-critical atoms.
     * @return a new {@link IAtomContainer} containing all the atoms needed to
     * define the topology of the original graph plus all the atoms that are 
     * connected by the number of bonds fedined by the buffer shell size.
     */
    public IAtomContainer getTemplateWithBufferShell(int bufferShellSize) 
    {
        IAtomContainer reduced = SilentChemObjectBuilder.getInstance().newAtomContainer();

        // Define the atoms to keep considering topology-critical atoms and the buffer shell
        Set<IAtom> atomsToKeep = new HashSet<>(topoCriticalAtoms);
        Set<IAtom> thisLevelAtoms = new HashSet<>(topoCriticalAtoms);
        for (int i = 0; i < bufferShellSize; i++)
        {
            if (atomsToKeep.size() == originalIAC.getAtomCount())
            {
                // No more atoms can be added
                break;
            }
            Set<IAtom> nextLevelAtoms = new HashSet<>();
            for (IAtom atm : thisLevelAtoms)
            {
                List<IAtom> neighbors = originalIAC.getConnectedAtomsList(atm);
                for (IAtom neighbor : neighbors)
                {
                    if (!atomsToKeep.contains(neighbor))
                    {
                        // Exclude any pseudo atom
                        if (!MoleculeUtils.isElement(neighbor))
                        {
                            continue;
                        }
                        atomsToKeep.add(neighbor);
                        nextLevelAtoms.add(neighbor);
                    }
                }
            }
            thisLevelAtoms = nextLevelAtoms;
        }
            
        // Emit atoms in container order. HashSet iteration follows identity
        // hash codes, which shift when an earlier hashCode() call runs.
        List<IAtom> orderedAtoms = new ArrayList<>(atomsToKeep);
        orderedAtoms.sort(Comparator.comparingInt(originalIAC::indexOf));

        // Add atoms with original index stored as property
        Map<IAtom, IAtom> originalToReduced = new HashMap<>(); // original atom -> reduced atom
        for (IAtom originalAtom : orderedAtoms)
        {
            IAtom reducedAtom = originalAtom.getBuilder().newInstance(
                IAtom.class, originalAtom);
            reduced.addAtom(reducedAtom);
            originalToReduced.put(originalAtom, reducedAtom);
            
            // Store the original atom index as a property
            int originalIndex = originalIAC.indexOf(originalAtom);
            reducedAtom.setProperty(ATMPROPORIGINALINDEX, originalIndex);
            
            // Copy all other properties
            for (Object key : originalAtom.getProperties().keySet())
            {
                if (!key.equals(ATMPROPORIGINALINDEX))
                {
                    reducedAtom.setProperty(key, originalAtom.getProperty(key));
                }
            }
        }
        
        // Add bonds between kept atoms
        for (IBond bond : originalIAC.bonds())
        {
            IAtom atom1 = bond.getAtom(0);
            IAtom atom2 = bond.getAtom(1);
            
            if (atomsToKeep.contains(atom1) && atomsToKeep.contains(atom2))
            {
                IBond newBond = bond.getBuilder().newInstance(IBond.class, 
                        originalToReduced.get(atom1), originalToReduced.get(atom2), bond.getOrder());
                reduced.addBond(newBond);
            }
        }
        
        return reduced; 
    }

//-----------------------------------------------------------------------------
}
