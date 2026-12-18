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

import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

import denoptim.exception.DENOPTIMException;
import denoptim.fragspace.FragmentSpace;
import denoptim.fragspace.FragmentSpaceParameters;
import denoptim.io.DenoptimIO;
import denoptim.programs.RunTimeParameters.ParametersType;
import denoptim.programs.denovo.GAParameters;
import denoptim.programs.fragmenter.FragmenterParameters;


/**
 * Applies one {@code SET_PARAMETERS} instruction to the settings of a running
 * genetic algorithm. The text is either an existing parameter file or one
 * parameter line. Keywords that identify the run, or that were already
 * consumed, are left unchanged and reported. Library, matrix, cutting-rule,
 * and symmetry-constraint keywords are read into the structures the algorithm
 * uses, under the locks those structures expose.
 *
 * @author Marco Foscato
 */
public final class LiveParameterUpdate
{
    private static final Set<String> IGNORED_GROUPS = ignoredGroups();

    /**
     * GA keywords that must not change after the run has started. Compared
     * without a trailing {@code =}.
     */
    private static final Set<String> FROZEN_GA = setOf(
            "INTERNAL_DATA_DIR",
            "INTERNAL_INTERFACE_DIR",
            "INTERNAL_TIME_STAMP",
            "PARALLELIZATION",
            "NUMPARALLELTASKS",
            "RANDOMSEED",
            "INITPOPLNFILE",
            "INITMOLSTOFRAGMENTFILE",
            "UIDFILEIN",
            "UIDFILEOUT",
            "VERBOSITY");

    /**
     * Keywords that are accepted by the parser but must not take effect on a
     * running algorithm.
     */
    private static final Set<String> INEFFECTIVE = setOf(
            "GA-SORTBYINCREASINGFITNESS",
            "FP-EQUATION",
            "FP-SOURCE",
            "FP-DONTWRITECANDIDATESONDISK");

    private static final Set<String> LIBRARY_PARTS = setOf(
            "SCAFFOLDLIBFILE",
            "FRAGMENTLIBFILE",
            "CAPPINGFRAGMENTLIBFILE",
            "COMPMATRIXFILE",
            "RCCOMPMATRIXFILE");

//------------------------------------------------------------------------------

    private LiveParameterUpdate()
    {
    }

//------------------------------------------------------------------------------

    /**
     * @param settings the parameters of the running algorithm
     * @param payload a pathname of a parameter file, or one parameter line
     */
    public static void apply(GAParameters settings, String payload)
    {
        Logger logger = settings.getLogger();
        List<String> lines;
        try
        {
            lines = resolve(payload);
        }
        catch (DENOPTIMException e)
        {
            logger.log(Level.WARNING, "SET_PARAMETERS ignored. "
                    + e.getMessage());
            return;
        }

        Set<String> libraries = new HashSet<String>();
        boolean symmetry = false;
        String cuttingRulesFile = null;
        for (String line : lines)
        {
            if (line == null)
            {
                continue;
            }
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#"))
            {
                continue;
            }
            try
            {
                Instruction instruction = Instruction.from(trimmed);
                if (instruction == null)
                {
                    logger.log(Level.WARNING, "SET_PARAMETERS ignored '"
                            + trimmed + "'. The line is not a known parameter.");
                    continue;
                }
                if (instruction.ignore)
                {
                    logger.log(Level.WARNING, "SET_PARAMETERS ignored "
                            + instruction.label + ". " + instruction.reason);
                    continue;
                }
                if (instruction.ineffective)
                {
                    logger.log(Level.WARNING, "SET_PARAMETERS left "
                            + instruction.label
                            + " unchanged. It does not take effect on a "
                            + "running GA.");
                    continue;
                }
                if (instruction.libraryPart != null && instruction.value.isEmpty())
                {
                    logger.log(Level.WARNING, "SET_PARAMETERS ignored "
                            + instruction.label
                            + ". The pathname is empty, so the loaded data "
                            + "is left unchanged.");
                    continue;
                }
                if (instruction.cuttingRules && instruction.value.isEmpty())
                {
                    logger.log(Level.WARNING, "SET_PARAMETERS ignored "
                            + instruction.label
                            + ". The pathname is empty, so the cutting rules "
                            + "are left unchanged.");
                    continue;
                }
                settings.readParameterLine(trimmed);
                if (instruction.libraryPart != null)
                {
                    libraries.add(instruction.libraryPart);
                }
                if (instruction.symmetry)
                {
                    symmetry = true;
                }
                if (instruction.cuttingRules)
                {
                    cuttingRulesFile = instruction.value;
                }
                logger.log(Level.INFO, "SET_PARAMETERS applied "
                        + instruction.label + ".");
            }
            catch (DENOPTIMException e)
            {
                logger.log(Level.WARNING, "SET_PARAMETERS ignored '"
                        + trimmed + "'. " + e.getMessage());
            }
        }

        try
        {
            publishStructuralChanges(settings, libraries, symmetry,
                    cuttingRulesFile);
        }
        catch (DENOPTIMException e)
        {
            logger.log(Level.WARNING, "SET_PARAMETERS could not reload "
                    + "fragment-space data. " + e.getMessage());
        }
    }

//------------------------------------------------------------------------------

    private static void publishStructuralChanges(GAParameters settings,
            Set<String> libraries, boolean symmetry, String cuttingRulesFile)
            throws DENOPTIMException
    {
        boolean touchSpace = !libraries.isEmpty() || symmetry;
        boolean touchRules = cuttingRulesFile != null;
        if (!touchSpace && !touchRules)
        {
            return;
        }
        FragmentSpace space = null;
        FragmenterParameters rules = null;
        if (touchSpace)
        {
            space = settings.getFragmentSpace();
            space.lockForUpdate();
        }
        try
        {
            if (touchRules)
            {
                rules = settings.getParameters(ParametersType.FRG_PARAMS);
                rules.lockCuttingRulesForUpdate();
            }
            try
            {
                if (touchSpace)
                {
                    FragmentSpaceParameters fsParams = settings.getParameters(
                            ParametersType.FS_PARAMS);
                    fsParams.reloadLibraries(libraries, symmetry);
                }
                if (touchRules)
                {
                    rules.replaceCuttingRulesFromFile(
                            new File(cuttingRulesFile));
                }
            }
            finally
            {
                if (touchRules)
                {
                    rules.unlockCuttingRulesForUpdate();
                }
            }
        }
        finally
        {
            if (touchSpace)
            {
                space.unlockForUpdate();
            }
        }
    }

//------------------------------------------------------------------------------

    private static List<String> resolve(String payload) throws DENOPTIMException
    {
        if (payload == null || payload.trim().isEmpty())
        {
            throw new DENOPTIMException("The instruction has no parameter text.");
        }
        String text = payload.trim();
        File file = new File(text);
        if (file.isFile())
        {
            return DenoptimIO.readList(file.getAbsolutePath(), true);
        }
        if (looksLikeParameterLine(text))
        {
            return java.util.Collections.singletonList(text);
        }
        throw new DENOPTIMException("'" + text + "' is not an existing "
                + "parameter file and not a parameter line.");
    }

//------------------------------------------------------------------------------

    private static boolean looksLikeParameterLine(String text)
    {
        String upper = text.toUpperCase(Locale.ROOT);
        for (ParametersType type : ParametersType.values())
        {
            if (upper.startsWith(type.getKeywordRoot().toUpperCase(Locale.ROOT)))
            {
                return true;
            }
        }
        return false;
    }

//------------------------------------------------------------------------------

    private static Set<String> ignoredGroups()
    {
        Set<String> groups = new HashSet<String>();
        groups.add(ParametersType.CEBL_PARAMS.getKeywordRoot());
        groups.add(ParametersType.GO_PARAMS.getKeywordRoot());
        groups.add(ParametersType.GE_PARAMS.getKeywordRoot());
        groups.add(ParametersType.GLH_PARAMS.getKeywordRoot());
        groups.add(ParametersType.ISO_PARAMS.getKeywordRoot());
        groups.add(ParametersType.M2G_PARAMS.getKeywordRoot());
        groups.add(ParametersType.MMB_PARAM.getKeywordRoot());
        groups.add(ParametersType.FR_PARAMS.getKeywordRoot());
        return groups;
    }

//------------------------------------------------------------------------------

    private static Set<String> setOf(String... values)
    {
        Set<String> set = new HashSet<String>();
        for (String value : values)
        {
            set.add(value);
        }
        return set;
    }

//------------------------------------------------------------------------------

    /**
     * One parameter line classified for a running GA.
     */
    private static final class Instruction
    {
        private final String label;
        private final String value;
        private final boolean ignore;
        private final String reason;
        private final boolean ineffective;
        private final String libraryPart;
        private final boolean symmetry;
        private final boolean cuttingRules;

        private Instruction(String label, String value, boolean ignore,
                String reason, boolean ineffective, String libraryPart,
                boolean symmetry, boolean cuttingRules)
        {
            this.label = label;
            this.value = value;
            this.ignore = ignore;
            this.reason = reason;
            this.ineffective = ineffective;
            this.libraryPart = libraryPart;
            this.symmetry = symmetry;
            this.cuttingRules = cuttingRules;
        }

        private static Instruction from(String line)
        {
            String upper = line.toUpperCase(Locale.ROOT);
            ParametersType group = null;
            for (ParametersType type : ParametersType.values())
            {
                String root = type.getKeywordRoot().toUpperCase(Locale.ROOT);
                if (upper.startsWith(root))
                {
                    group = type;
                    break;
                }
            }
            if (group == null)
            {
                return null;
            }
            String root = group.getKeywordRoot();
            String rest = line.substring(root.length()).trim();
            String value = "";
            int equals = rest.indexOf('=');
            String keyword;
            if (equals >= 0)
            {
                keyword = rest.substring(0, equals).trim();
                value = rest.substring(equals + 1).trim();
            }
            else
            {
                keyword = rest.trim();
            }
            String keywordUpper = keyword.toUpperCase(Locale.ROOT);
            String label = root + keywordUpper;
            if (IGNORED_GROUPS.contains(root))
            {
                return new Instruction(label, value, true,
                        "That parameter group is not part of the running GA.",
                        false, null, false, false);
            }
            if (group == ParametersType.GA_PARAMS
                    && FROZEN_GA.contains(keywordUpper))
            {
                return new Instruction(label, value, true,
                        "It identifies this run or was already consumed.",
                        false, null, false, false);
            }
            if (INEFFECTIVE.contains(label))
            {
                return new Instruction(label, value, false, "", true, null,
                        false, false);
            }
            if (group == ParametersType.FS_PARAMS
                    && LIBRARY_PARTS.contains(keywordUpper))
            {
                return new Instruction(label, value, false, "", false,
                        keywordUpper, false, false);
            }
            if (group == ParametersType.FS_PARAMS
                    && "CONSTRAINSYMMETRY".equals(keywordUpper))
            {
                return new Instruction(label, value, false, "", false, null,
                        true, false);
            }
            if (group == ParametersType.FRG_PARAMS
                    && "CUTTINGRULESFILE".equals(keywordUpper))
            {
                return new Instruction(label, value, false, "", false, null,
                        false, true);
            }
            return new Instruction(label, value, false, "", false, null,
                    false, false);
        }
    }
}
