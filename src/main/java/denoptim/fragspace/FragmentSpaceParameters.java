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
 *   along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package denoptim.fragspace;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;

import denoptim.exception.DENOPTIMException;
import denoptim.files.FileUtils;
import denoptim.files.UndetectedFileFormatException;
import denoptim.graph.APClass;
import denoptim.graph.Vertex;
import denoptim.graph.Vertex.BBType;
import denoptim.io.DenoptimIO;
import denoptim.programs.ParameterKey;
import denoptim.programs.RunTimeParameters;
import denoptim.programs.RunTimeParameters.ParametersType;
import denoptim.programs.fragmenter.FragmenterParameters;


/**
 * Parameters defining the fragment space
 * 
 * @author Marco Foscato
 */

public class FragmentSpaceParameters extends RunTimeParameters
{
    /**
     * Pathname of the rotatable-bonds definition file.
     */
    public static final ParameterKey<String> ROT_SPACE_FILE = ParameterKey.replace(
            ParametersType.FS_PARAMS, "ROTBONDSDEFFILE=", "",
            ParameterKey.stringAlways());

    /**
     * Pathname of the rotatable-bond constraints definition file.
     */
    public static final ParameterKey<String> ROT_CONSTRAINTS_FILE =
            ParameterKey.replace(ParametersType.FS_PARAMS, "ROTCONSTRDEFFILE=",
                    "", ParameterKey.stringAlways());

    /**
     * Pathname of the scaffold library.
     */
    public static final ParameterKey<String> SCAFFOLD_LIB_FILE =
            ParameterKey.replace(ParametersType.FS_PARAMS, "SCAFFOLDLIBFILE=",
                    "", ParameterKey.stringAlways());

    /**
     * Pathname of the fragment library.
     */
    public static final ParameterKey<String> FRAGMENT_LIB_FILE =
            ParameterKey.replace(ParametersType.FS_PARAMS, "FRAGMENTLIBFILE=",
                    "", ParameterKey.stringAlways());

    /**
     * Pathname of the capping-group library. An empty value keeps the library
     * already installed on the fragment space. That library is the one bundled
     * in {@code data/capping_groups.sdf}, unless the space was created empty
     * for manual construction.
     */
    public static final ParameterKey<String> CAPPING_LIB_FILE =
            ParameterKey.replace(ParametersType.FS_PARAMS,
                    "CAPPINGFRAGMENTLIBFILE=", "", ParameterKey.stringAlways());

    /**
     * Pathname of the compatibility matrix. An empty value keeps the rules
     * already installed on the fragment space. Those rules are the ones
     * bundled in {@code data/compatibility_matrix}, unless the space was
     * created empty for manual construction.
     */
    public static final ParameterKey<String> COMP_MATRIX_FILE =
            ParameterKey.replace(ParametersType.FS_PARAMS, "COMPMATRIXFILE=",
                    "", ParameterKey.stringAlways());

    /**
     * Pathname of the ring-closure compatibility matrix.
     */
    public static final ParameterKey<String> RC_COMP_MATRIX_FILE =
            ParameterKey.replace(ParametersType.FS_PARAMS, "RCCOMPMATRIXFILE=",
                    "", ParameterKey.stringAlways());

    /**
     * Maximum number of heavy atoms accepted.
     */
    public static final ParameterKey<Integer> MAX_HEAVY_ATOM =
            ParameterKey.replace(ParametersType.FS_PARAMS, "MAXHEAVYATOM=",
                    Integer.valueOf(100), ParameterKey.integerOrKeep());

    /**
     * Maximum number of rotatable bonds accepted.
     */
    public static final ParameterKey<Integer> MAX_ROTATABLE_BOND =
            ParameterKey.replace(ParametersType.FS_PARAMS, "MAXROTATABLEBOND=",
                    Integer.valueOf(20), ParameterKey.integerOrKeep());

    /**
     * Maximum molecular weight accepted.
     */
    public static final ParameterKey<Double> MAX_MW = ParameterKey.replace(
            ParametersType.FS_PARAMS, "MAXMW=", Double.valueOf(500),
            ParameterKey.doubleOrKeep());

    /**
     * Enforce constitutional symmetry.
     */
    public static final ParameterKey<Boolean> ENFORCE_SYMMETRY =
            ParameterKey.flag(ParametersType.FS_PARAMS, "ENFORCESYMMETRY");

    /**
     * Apply the constitutional-symmetry constraints collected by
     * {@link #SYMMETRY_CONSTRAINTS}.
     */
    public static final ParameterKey<Boolean> USE_SYMMETRY_CONSTRAINTS =
            ParameterKey.flag(ParametersType.FS_PARAMS,
                    "INTERNAL_USE_SYMMETRY_CONSTRAINTS");

    /**
     * AP-class probabilities that constrain constitutional symmetry.
     * Each occurrence of the keyword adds one entry.
     */
    public static final ParameterKey<Map<APClass, Double>> SYMMETRY_CONSTRAINTS =
            ParameterKey.accumulate(ParametersType.FS_PARAMS, "CONSTRAINSYMMETRY=",
                    Collections.<APClass, Double>emptyMap(),
                    FragmentSpaceParameters::parseSymmetryConstraint);

    /**
     * Parser for the AP-class probabilities that constrain constitutional
     * symmetry.
     */
    private static Map<APClass, Double> parseSymmetryConstraint(
            RunTimeParameters owner, Map<APClass, Double> current, String value)
            throws DENOPTIMException
    {
        owner.set(USE_SYMMETRY_CONSTRAINTS, Boolean.TRUE);
        String msg = "";
        try
        {
            if (value != null && value.length() > 0)
            {
                String[] words = value.trim().split("\\s+");
                if (words.length != 2)
                {
                    msg = "Keyword CONSTRAINSYMMETRY= requires two arguments: "
                          + "[APClass (String)] [probability (Double)].";
                    throw new DENOPTIMException(msg);
                }
                APClass apClass = APClass.make(words[0]);
                double prob = 0.0;
                try
                {
                    prob = Double.parseDouble(words[1]);
                }
                catch (Throwable t2)
                {
                    msg = "Unable to convert '" + words[1] + "' into a "
                          + "double.";
                    throw new DENOPTIMException(msg);
                }
                Map<APClass, Double> updated = new HashMap<APClass, Double>();
                if (current != null)
                {
                    updated.putAll(current);
                }
                updated.put(apClass, Double.valueOf(prob));
                return updated;
            }
            msg = "Keyword 'CONSTRAINSYMMETRY=' requires two arguments: "
                    + "[APClass (String)] [probability (Double)].";
            throw new DENOPTIMException(msg);
        }
        catch (Throwable t)
        {
            if (msg.equals(""))
            {
                msg = "Unable to understand value '" + value + "'";
            }
            throw new DENOPTIMException(msg);
        }
    }

    /**
     * Verbosity of logs produced while handling this fragment space.
     */
    public static final ParameterKey<Integer> VERBOSITY =
            ParameterKey.verbosity(ParametersType.FS_PARAMS);

    /**
     * Fragment space linked to these parameters.
     */
    private FragmentSpace buildingBlocksSpace = null;

    /**
     * Bundled capping groups from {@code data/capping_groups.sdf}.
     * Read once, when this class is initialized, after the bundled cutting
     * rules and before the compatibility matrix. The list cannot be edited.
     * Callers receive clones.
     */
    private static final List<Vertex> BUNDLED_CAPPING_GROUPS;

    /**
     * Bundled compatibility, capping, and forbidden-end rules from
     * {@code data/compatibility_matrix}. Read once, when this class is
     * initialized, after the cutting rules and capping groups. The maps
     * cannot be edited. Callers of {@link #getDefaultCompatibilityRules()}
     * receive copies.
     */
    private static final CompatibilityRules BUNDLED_COMPATIBILITY_RULES;

    static
    {
        try
        {
            FragmenterParameters.ensureBundledCuttingRulesLoaded();
            ClassLoader classLoader =
                    FragmentSpaceParameters.class.getClassLoader();
            BUNDLED_CAPPING_GROUPS = Collections.unmodifiableList(
                    readBundledCappingGroups(classLoader));
            BUNDLED_COMPATIBILITY_RULES =
                    readBundledCompatibilityRules(classLoader).freeze();
        }
        catch (IOException | DENOPTIMException e)
        {
            throw new ExceptionInInitializerError(e);
        }
    }

//------------------------------------------------------------------------------

    /**
     * Constructor
     */
    private FragmentSpaceParameters(ParametersType paramType,
            boolean installBundledDefaults)
    {
        super(paramType);
        buildingBlocksSpace = new FragmentSpace(this);
        if (installBundledDefaults)
        {
            buildingBlocksSpace.setCappingLibrary(getDefaultCappingGroups());
            CompatibilityRules rules = getDefaultCompatibilityRules();
            buildingBlocksSpace.setCompatibilityMatrix(
                    rules.getCompatibilityMatrix());
            buildingBlocksSpace.setCappingMap(rules.getCappingRules());
            buildingBlocksSpace.setForbiddenEndList(rules.getForbiddenEnds());
        }
        else
        {
            // An empty map, not null, so processing parameters keeps this
            // space empty instead of installing the bundled rules.
            buildingBlocksSpace.setCompatibilityMatrix(
                    new HashMap<APClass, List<APClass>>());
        }
    }

//------------------------------------------------------------------------------

    /**
     * Constructor. The capping-group library is the one bundled in
     * {@code data/capping_groups.sdf}, and the compatibility, capping, and
     * forbidden-end rules are those bundled in {@code data/compatibility_matrix}.
     */
    public FragmentSpaceParameters()
    {
        this(ParametersType.FS_PARAMS, true);
    }

//------------------------------------------------------------------------------

    /**
     * Constructor. Optionally, the bundled capping-group library and compatibility
     * matrix are not installed.
     * @param installBundledDefaults whether to install the bundled defaults
     * @return a fragment space ready to be filled
     */
    public FragmentSpaceParameters(boolean installBundledDefaults)
    {
        this(ParametersType.FS_PARAMS, installBundledDefaults);
    }

//------------------------------------------------------------------------------

    /**
     * Parameters whose libraries and maps start empty, so the GUI can fill
     * them by hand. The bundled capping-group library and compatibility
     * matrix are not installed.
     * @return an empty fragment space ready to be filled
     */
    public static FragmentSpaceParameters createEmptyForManualConstruction()
    {
        return new FragmentSpaceParameters(ParametersType.FS_PARAMS, false);
    }

//------------------------------------------------------------------------------

    public int getMaxHeavyAtom()
    {
        return get(MAX_HEAVY_ATOM);
    }

//------------------------------------------------------------------------------

    public int getMaxRotatableBond()
    {
        return get(MAX_ROTATABLE_BOND);
    }

//------------------------------------------------------------------------------

    public double getMaxMW()
    {
        return get(MAX_MW);
    }

//------------------------------------------------------------------------------

    public boolean enforceSymmetry()
    {
        return get(ENFORCE_SYMMETRY);
    }

//------------------------------------------------------------------------------

    public boolean symmetryConstraints()
    {
        return get(USE_SYMMETRY_CONSTRAINTS);
    }

//------------------------------------------------------------------------------

    public String getRotSpaceDefFile()
    {
        return get(ROT_SPACE_FILE);
    }

//------------------------------------------------------------------------------

    public String getRotConstraintDefFile()
    {
        return get(ROT_CONSTRAINTS_FILE);
    }

//------------------------------------------------------------------------------

    public String getScaffoldLibFile()
    {
        return get(SCAFFOLD_LIB_FILE);
    }

//------------------------------------------------------------------------------

    public String getFragmentLibFile()
    {
        return get(FRAGMENT_LIB_FILE);
    }

//------------------------------------------------------------------------------

    public String getCappingLibFile()
    {
        return get(CAPPING_LIB_FILE);
    }

//------------------------------------------------------------------------------

    public String getCompMatrixFile()
    {
        return get(COMP_MATRIX_FILE);
    }

//------------------------------------------------------------------------------

    public String getRCCompMatrixFile()
    {
        return get(RC_COMP_MATRIX_FILE);
    }

//------------------------------------------------------------------------------

    public String getPathnameToAppendedFragments()
    {
        File libFile = new File(get(FRAGMENT_LIB_FILE));
        return libFile.getAbsolutePath() + "_addedFragments.sdf";
    }

//------------------------------------------------------------------------------

    public String getPathnameToAppendedScaffolds()
    {
        File libFile = new File(get(SCAFFOLD_LIB_FILE));
        return libFile.getAbsolutePath() + "_addedScaffolds.sdf";
    }

//------------------------------------------------------------------------------

    /**
     * This is the only way to get the {@link FragmentSpace} instance.
     * This constraint ensure that the {@link FragmentSpaceParameters} are
     * associated with a single {@link FragmentSpace} instance, even if the
     * content of the fragment space, may be altered (usually for testing
     * purposes only).
     * @return the fragment space linked to these parameters.
     */
    public FragmentSpace getFragmentSpace()
    {
        return buildingBlocksSpace;
    }

//------------------------------------------------------------------------------

    @Override
    public void interpretKeyword(String key, String value)
            throws DENOPTIMException
    {
        if (!applyRegisteredKeyword(key, value))
        {
            String msg = "Keyword " + key + " is not a known fragment space-"
                    + "related keyword. Check input files.";
            throw new DENOPTIMException(msg);
        }
    }

//------------------------------------------------------------------------------

    @Override
    public void checkParameters() throws DENOPTIMException
    {
        String msg = "";
        String scaffoldLibFile = get(SCAFFOLD_LIB_FILE);
        String fragmentLibFile = get(FRAGMENT_LIB_FILE);
        String cappingLibFile = get(CAPPING_LIB_FILE);
        String compMatrixFile = get(COMP_MATRIX_FILE);
        String rcCompMatrixFile = get(RC_COMP_MATRIX_FILE);
        String rotBndsFile = get(ROT_SPACE_FILE);
        String rotConstraintsFile = get(ROT_CONSTRAINTS_FILE);
        if (scaffoldLibFile.length() == 0)
        {
            getLogger().log(Level.WARNING,"No scaffolds library file specified.");
        } else {
            if (!FileUtils.checkExists(scaffoldLibFile))
            {
                msg = "Cannot find the scaffold library: " + scaffoldLibFile;
                throw new DENOPTIMException(msg);
            }
        }

        if (fragmentLibFile.length() == 0)
        {
            getLogger().log(Level.WARNING,"No fragment library file specified.");
        } else {
            if (!FileUtils.checkExists(fragmentLibFile))
            {
                msg = "Cannot find the fragment library: " +  fragmentLibFile;
                throw new DENOPTIMException(msg);
            }
        }

        if (cappingLibFile.length() > 0)
        {
            if (!FileUtils.checkExists(cappingLibFile))
            {
                msg = "Cannot find the library of capping groups: "
                      + cappingLibFile;
                throw new DENOPTIMException(msg);
            }
        }

        if (compMatrixFile.length() > 0)
        {
            if (!FileUtils.checkExists(compMatrixFile))
            {
                msg = "Cannot find the compatibility matrix file: "
                      + compMatrixFile;
                throw new DENOPTIMException(msg);
            }
        }

        if (rcCompMatrixFile.length() > 0)
        {
            if (!FileUtils.checkExists(rcCompMatrixFile))
            {
                msg = "Cannot find the ring-closures compatibility matrix "
                      + "file: " + rcCompMatrixFile;
                throw new DENOPTIMException(msg);
            }
        }

        if (rotBndsFile.length()>0 && !FileUtils.checkExists(rotBndsFile))
        {
            msg = "Cannot find file with definitions of rotatable bonds: "
                  + rotBndsFile;
            throw new DENOPTIMException(msg);
        }

        if (rotConstraintsFile.length()>0 && !FileUtils.checkExists(rotConstraintsFile))
        {
            msg = "Cannot find file with definitions of constrained rotatable bonds: "
                  + rotConstraintsFile;
            throw new DENOPTIMException(msg);
        }

        checkOtherParameters();
    }

//------------------------------------------------------------------------------

    /**
     * Read the information collected in the parameters stored in this class
     * and create the fragment space accordingly.
     * @throws DENOPTIMException
     */
    @Override
    public void processParameters() throws DENOPTIMException
    {
        String compMatrixFile = get(COMP_MATRIX_FILE);
        String rcCompMatrixFile = get(RC_COMP_MATRIX_FILE);
        String cappingLibFile = get(CAPPING_LIB_FILE);
        String fragmentLibFile = get(FRAGMENT_LIB_FILE);
        String scaffoldLibFile = get(SCAFFOLD_LIB_FILE);
        Map<APClass, Double> symmConstraintsMap = get(SYMMETRY_CONSTRAINTS);

        Map<APClass, List<APClass>> cpMap;
        Map<APClass, APClass> capMap;
        Set<APClass> forbEnds;
        if (compMatrixFile.length() > 0)
        {
            cpMap = new HashMap<APClass, List<APClass>>();
            capMap = new HashMap<APClass, APClass>();
            forbEnds = new HashSet<APClass>();
            DenoptimIO.readCompatibilityMatrix(compMatrixFile, cpMap, capMap,
                    forbEnds);
        }
        else
        {
            // Keep the rules installed at construction: the bundled default,
            // or the empty maps prepared for manual construction.
            cpMap = buildingBlocksSpace.getCompatibilityMatrix();
            capMap = buildingBlocksSpace.getCappingMap();
            forbEnds = buildingBlocksSpace.getForbiddenEndList();
            if (cpMap == null)
            {
                CompatibilityRules rules = getDefaultCompatibilityRules();
                cpMap = rules.getCompatibilityMatrix();
                capMap = rules.getCappingRules();
                forbEnds = rules.getForbiddenEnds();
            }
            else
            {
                if (capMap == null)
                {
                    capMap = new HashMap<APClass, APClass>();
                }
                if (forbEnds == null)
                {
                    forbEnds = new HashSet<APClass>();
                }
            }
        }

        HashMap<APClass, List<APClass>> rcCpMap =
                new HashMap<APClass, List<APClass>>();
        if (rcCompMatrixFile != null && rcCompMatrixFile.length() > 0)
        {
            DenoptimIO.readRCCompatibilityMatrix(rcCompMatrixFile, rcCpMap);
        }

        List<Vertex> cappLib;
        if (cappingLibFile.length() > 0)
        {
            try
            {
                cappLib = DenoptimIO.readVertexes(new File(cappingLibFile),
                        BBType.CAP);
                for (int i=0; i<cappLib.size(); i++)
                {
                    cappLib.get(i).setBuildingBlockIdx(i);
                }
            } catch (IllegalArgumentException | UndetectedFileFormatException
                    | IOException | DENOPTIMException e)
            {
                throw new DENOPTIMException("Cound not read library of capping "
                        + "groups from file '" + cappingLibFile + "'.", e);
            }
        }
        else
        {
            // Keep the library installed at construction: the bundled default,
            // or the empty list prepared for manual construction.
            cappLib = buildingBlocksSpace.getCappingLibrary();
            if (cappLib == null)
            {
                cappLib = getDefaultCappingGroups();
            }
        }

        List<Vertex> fragLib = new ArrayList<Vertex>();
        if (fragmentLibFile != null && fragmentLibFile.length() > 0)
        {
            try
            {
                fragLib = DenoptimIO.readVertexes(new File(fragmentLibFile),
                        BBType.FRAGMENT);
                for (int i=0; i<fragLib.size(); i++)
                {
                    fragLib.get(i).setBuildingBlockIdx(i);
                }
            } catch (IllegalArgumentException | UndetectedFileFormatException
                    | IOException | DENOPTIMException e)
            {
                throw new DENOPTIMException("Cound not read library of fragments "
                        + "from file '" + fragmentLibFile + "'.", e);
            }
        }

        List<Vertex> scaffLib = new ArrayList<Vertex>();
        if (scaffoldLibFile != null && scaffoldLibFile.length() > 0)
        {
            try
            {
                scaffLib = DenoptimIO.readVertexes(new File(scaffoldLibFile),
                        BBType.SCAFFOLD);
                for (int i=0; i<scaffLib.size(); i++)
                {
                    scaffLib.get(i).setBuildingBlockIdx(i);
                }
            } catch (IllegalArgumentException | UndetectedFileFormatException
                    | IOException | DENOPTIMException e)
            {
                throw new DENOPTIMException("Cound not read library of scaffolds "
                        + "from file '" + scaffoldLibFile + "'.", e);
            }
        }

        Map<APClass, Double> isolatedSymCnstrMap = new HashMap<APClass, Double>();
        if (symmConstraintsMap != null && !symmConstraintsMap.isEmpty())
        {
            for (APClass apClass : symmConstraintsMap.keySet())
            {
                isolatedSymCnstrMap.put(apClass, symmConstraintsMap.get(apClass));
            }
        }

        buildingBlocksSpace.define(scaffLib, fragLib, cappLib, cpMap, capMap, forbEnds,
                rcCpMap, isolatedSymCnstrMap);
        processOtherParameters();
    }

//------------------------------------------------------------------------------

    /**
     * Default capping groups bundled in {@code data/capping_groups.sdf}.
     * The groups are the shared list read when this class is initialized.
     * The returned list is a new list of clones, so callers can edit the
     * vertices without affecting the shared groups or other parameter objects.
     * @return a mutable list of the default capping groups
     */
    public List<Vertex> getDefaultCappingGroups()
    {
        List<Vertex> copy = new ArrayList<Vertex>(BUNDLED_CAPPING_GROUPS.size());
        for (Vertex vertex : BUNDLED_CAPPING_GROUPS)
        {
            copy.add(vertex.clone());
        }
        return copy;
    }

//------------------------------------------------------------------------------

    private static List<Vertex> readBundledCappingGroups(ClassLoader classLoader)
            throws IOException, DENOPTIMException
    {
        InputStream in = classLoader.getResourceAsStream(
                "data/capping_groups.sdf");
        if (in == null)
        {
            throw new IOException("Cannot find bundled capping groups "
                    + "data/capping_groups.sdf");
        }
        // readDENOPTIMVertexesFromSDF closes the reader.
        return DenoptimIO.readDENOPTIMVertexesFromSDF(new InputStreamReader(in),
                "bundled jar", BBType.CAP);
    }

//------------------------------------------------------------------------------

    /**
     * Default compatibility, capping, and forbidden-end rules bundled in
     * {@code data/compatibility_matrix}. The rules are the shared object
     * read when this class is initialized, after cutting rules and capping
     * groups. The returned rules are copies, so callers can edit the maps
     * without affecting the shared rules or other parameter objects.
     * @return mutable copies of the default rules
     */
    public CompatibilityRules getDefaultCompatibilityRules()
    {
        return BUNDLED_COMPATIBILITY_RULES.copy();
    }

//------------------------------------------------------------------------------

    private static CompatibilityRules readBundledCompatibilityRules(
            ClassLoader classLoader) throws IOException, DENOPTIMException
    {
        InputStream in = classLoader.getResourceAsStream(
                "data/compatibility_matrix");
        if (in == null)
        {
            throw new IOException("Cannot find bundled compatibility matrix "
                    + "data/compatibility_matrix");
        }
        Map<APClass, List<APClass>> compatMap =
                new HashMap<APClass, List<APClass>>();
        Map<APClass, APClass> cappingMap = new HashMap<APClass, APClass>();
        Set<APClass> forbiddenEnds = new HashSet<APClass>();
        // readCompatibilityMatrix closes the reader.
        DenoptimIO.readCompatibilityMatrix(new InputStreamReader(in),
                "bundled jar", compatMap, cappingMap, forbiddenEnds);
        return new CompatibilityRules(compatMap, cappingMap, forbiddenEnds);
    }

//------------------------------------------------------------------------------

    /**
     * AP-class compatibility rules, capping rules, and forbidden ends read
     * from one compatibility-matrix source.
     */
    public static final class CompatibilityRules
    {
        private final Map<APClass, List<APClass>> compatibilityMatrix;
        private final Map<APClass, APClass> cappingRules;
        private final Set<APClass> forbiddenEnds;

        private CompatibilityRules(Map<APClass, List<APClass>> compatibilityMatrix,
                Map<APClass, APClass> cappingRules, Set<APClass> forbiddenEnds)
        {
            this.compatibilityMatrix = compatibilityMatrix;
            this.cappingRules = cappingRules;
            this.forbiddenEnds = forbiddenEnds;
        }

        /**
         * @return the AP-class compatibility matrix. Callers may edit this map.
         */
        public Map<APClass, List<APClass>> getCompatibilityMatrix()
        {
            return compatibilityMatrix;
        }

        /**
         * @return the capping rules. Callers may edit this map.
         */
        public Map<APClass, APClass> getCappingRules()
        {
            return cappingRules;
        }

        /**
         * @return the forbidden ends. Callers may edit this set.
         */
        public Set<APClass> getForbiddenEnds()
        {
            return forbiddenEnds;
        }

        private CompatibilityRules copy()
        {
            Map<APClass, List<APClass>> compatCopy =
                    new HashMap<APClass, List<APClass>>();
            for (Map.Entry<APClass, List<APClass>> entry
                    : compatibilityMatrix.entrySet())
            {
                List<APClass> values = entry.getValue() == null
                        ? null : new ArrayList<APClass>(entry.getValue());
                compatCopy.put(entry.getKey(), values);
            }
            return new CompatibilityRules(compatCopy,
                    new HashMap<APClass, APClass>(cappingRules),
                    new HashSet<APClass>(forbiddenEnds));
        }

        /**
         * @return these rules with maps and lists that cannot be edited.
         * The shared bundle is stored in this form. {@link #copy()} still
         * returns editable maps.
         */
        private CompatibilityRules freeze()
        {
            Map<APClass, List<APClass>> compat =
                    new HashMap<APClass, List<APClass>>();
            for (Map.Entry<APClass, List<APClass>> entry
                    : compatibilityMatrix.entrySet())
            {
                List<APClass> values = entry.getValue() == null
                        ? null
                        : Collections.unmodifiableList(
                                new ArrayList<APClass>(entry.getValue()));
                compat.put(entry.getKey(), values);
            }
            return new CompatibilityRules(
                    Collections.unmodifiableMap(compat),
                    Collections.unmodifiableMap(
                            new HashMap<APClass, APClass>(cappingRules)),
                    Collections.unmodifiableSet(
                            new HashSet<APClass>(forbiddenEnds)));
        }
    }

//------------------------------------------------------------------------------

    /**
     * Reloads libraries, matrices, and symmetry constraints from the pathnames
     * and constraint map stored on this object. {@code parts} names the
     * keywords to honor, without the {@code FS-} prefix and without {@code =}.
     * The fragment-space write lock is held from the first read until every
     * requested replacement is published, so a use or another update waits.
     * @param parts keywords such as {@code FRAGMENTLIBFILE}
     * @param replaceSymmetry when {@code true}, the stored symmetry-constraint
     * map replaces the one in the fragment space
     * @throws DENOPTIMException when a requested file cannot be read
     */
    public void reloadLibraries(Set<String> parts, boolean replaceSymmetry)
            throws DENOPTIMException
    {
        if ((parts == null || parts.isEmpty()) && !replaceSymmetry)
        {
            return;
        }
        FragmentSpace space = buildingBlocksSpace;
        space.lockForUpdate();
        try
        {
            if (parts != null && parts.contains("SCAFFOLDLIBFILE"))
            {
                space.setScaffoldLibrary(readVertexLibrary(
                        get(SCAFFOLD_LIB_FILE), BBType.SCAFFOLD));
            }
            if (parts != null && parts.contains("CAPPINGFRAGMENTLIBFILE"))
            {
                space.setCappingLibrary(readVertexLibrary(
                        get(CAPPING_LIB_FILE), BBType.CAP));
            }
            if (parts != null && parts.contains("FRAGMENTLIBFILE"))
            {
                space.clearFragmentClassification();
                space.setFragmentLibrary(readVertexLibrary(
                        get(FRAGMENT_LIB_FILE), BBType.FRAGMENT));
            }
            if (parts != null && parts.contains("COMPMATRIXFILE"))
            {
                Map<APClass, List<APClass>> cpMap =
                        new HashMap<APClass, List<APClass>>();
                Map<APClass, APClass> capMap = new HashMap<APClass, APClass>();
                Set<APClass> forbEnds = new HashSet<APClass>();
                DenoptimIO.readCompatibilityMatrix(get(COMP_MATRIX_FILE),
                        cpMap, capMap, forbEnds);
                space.setCompatibilityMatrix(cpMap);
                space.setCappingMap(capMap);
                space.setForbiddenEndList(forbEnds);
            }
            if (parts != null && parts.contains("RCCOMPMATRIXFILE"))
            {
                Map<APClass, List<APClass>> rcCpMap =
                        new HashMap<APClass, List<APClass>>();
                DenoptimIO.readRCCompatibilityMatrix(get(RC_COMP_MATRIX_FILE),
                        rcCpMap);
                space.setRCCompatibilityMatrix(rcCpMap);
            }
            if (replaceSymmetry)
            {
                Map<APClass, Double> stored = get(SYMMETRY_CONSTRAINTS);
                Map<APClass, Double> copy = new HashMap<APClass, Double>();
                if (stored != null)
                {
                    copy.putAll(stored);
                }
                space.setSymmConstraints(copy);
            }
            if (parts != null && (parts.contains("FRAGMENTLIBFILE")
                    || parts.contains("COMPMATRIXFILE")
                    || parts.contains("RCCOMPMATRIXFILE")))
            {
                Map<APClass, List<APClass>> compat =
                        space.getCompatibilityMatrix();
                Map<APClass, List<APClass>> rings =
                        space.getRCCompatibilityMatrix();
                boolean apClassBased = (compat != null && !compat.isEmpty())
                        || (rings != null && !rings.isEmpty());
                space.setAPclassBasedApproach(apClassBased);
                space.groupAndClassifyFragments(apClassBased);
            }
        }
        finally
        {
            space.unlockForUpdate();
        }
    }

//------------------------------------------------------------------------------

    private static List<Vertex> readVertexLibrary(String pathname, BBType type)
            throws DENOPTIMException
    {
        try
        {
            List<Vertex> library = DenoptimIO.readVertexes(new File(pathname),
                    type);
            for (int i = 0; i < library.size(); i++)
            {
                library.get(i).setBuildingBlockIdx(i);
            }
            return library;
        }
        catch (IllegalArgumentException | UndetectedFileFormatException
                | IOException | DENOPTIMException e)
        {
            throw new DENOPTIMException("Could not read " + type
                    + " library from file '" + pathname + "'.", e);
        }
    }

//------------------------------------------------------------------------------

    @Override
    protected void copyOwnValues(RunTimeParameters source)
    {
        FragmentSpaceParameters src = (FragmentSpaceParameters) source;
        buildingBlocksSpace.copyContentFrom(src.buildingBlocksSpace);
    }

//------------------------------------------------------------------------------
}
