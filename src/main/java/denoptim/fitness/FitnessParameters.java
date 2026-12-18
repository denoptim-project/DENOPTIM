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

package denoptim.fitness;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import denoptim.exception.DENOPTIMException;
import denoptim.files.FileUtils;
import denoptim.programs.ParameterKey;
import denoptim.programs.RunTimeParameters;

/**
 * Settings defining the calculation of fitness.
 * 
 * @author Marco Foscato
 */

public class FitnessParameters extends RunTimeParameters
{
    /**
     * Flag indication we want to use external fitness provider
     */
    private boolean useExternalFitness = true;

    /**
     * Use an external fitness provider. Cleared when {@link #EQUATION} is read.
     */
    public static final ParameterKey<Boolean> USE_EXTERNAL_FITNESS =
            ParameterKey.replace(ParametersType.FIT_PARAMS,
                    "INTERNAL_USE_EXTERNAL_FITNESS", Boolean.TRUE,
                    (owner, current, value) -> current)
            .mirroredBy((owner, value) ->
                    ((FitnessParameters) owner).useExternalFitness =
                            value.booleanValue());

    /**
     * Pathname of an external fitness provider executable
     */
    private String externalExe = "";

    /**
     * Pathname of an external fitness provider executable. A recognized script
     * extension also selects {@link #INTERPRETER}: {@code .sh} uses bash and
     * {@code .py} uses python. An {@code INTERPRETER} keyword read afterwards
     * replaces that choice.
     */
    public static final ParameterKey<String> SOURCE =
            ParameterKey.replace(ParametersType.FIT_PARAMS, "SOURCE=", "",
                    FitnessParameters::parseSource)
            .mirroredBy((owner, value) ->
                    ((FitnessParameters) owner).externalExe = value);

    /**
     * Stores the source pathname and, when its extension identifies a script,
     * the interpreter that runs it.
     */
    private static String parseSource(RunTimeParameters owner, String current,
            String value)
    {
        String path = value == null ? "" : value.trim();
        String interpreter = interpreterForScript(path);
        if (interpreter != null)
        {
            owner.set(INTERPRETER, interpreter);
        }
        return path;
    }

    /**
     * @param pathname a fitness-provider path
     * @return the interpreter for a recognized script extension, or
     * {@code null} when the path has none
     */
    private static String interpreterForScript(String pathname)
    {
        int slash = Math.max(pathname.lastIndexOf('/'),
                pathname.lastIndexOf('\\'));
        String name = slash >= 0 ? pathname.substring(slash + 1) : pathname;
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1)
        {
            return null;
        }
        switch (name.substring(dot + 1).toLowerCase(Locale.ROOT))
        {
            case "sh":
            case "bash":
                return "bash";
            case "py":
            case "pyw":
                return "python";
            case "rb":
                return "ruby";
            case "pl":
            case "pm":
                return "perl";
            case "js":
            case "mjs":
            case "cjs":
                return "node";
            case "r":
                return "Rscript";
            case "jl":
                return "julia";
            case "lua":
                return "lua";
            case "php":
                return "php";
            case "groovy":
            case "gvy":
                return "groovy";
            case "ksh":
                return "ksh";
            case "zsh":
                return "zsh";
            case "csh":
                return "csh";
            case "tcsh":
                return "tcsh";
            case "ps1":
                return "powershell";
            case "bat":
            case "cmd":
                return "cmd";
            case "tcl":
                return "tclsh";
            case "awk":
                return "awk";
            case "scala":
                return "scala";
            case "fish":
                return "fish";
            default:
                return null;
        }
    }

    /**
     * Interpreter for the external fitness provider
     */
    private String interpreterExternalExe = "bash";

    /**
     * Interpreter for the external fitness provider. {@link #SOURCE} fills this
     * from the script extension when the extension is recognized.
     */
    public static final ParameterKey<String> INTERPRETER =
            ParameterKey.replace(ParametersType.FIT_PARAMS, "INTERPRETER=",
                    "bash", ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((FitnessParameters) owner).interpreterExternalExe = value);

    /**
     * Formulation of the internally provided fitness
     */
    private String fitnessExpression = "";

    /**
     * Formulation of the internally provided fitness. Also selects the
     * internal provider.
     */
    public static final ParameterKey<String> EQUATION =
            ParameterKey.replace(ParametersType.FIT_PARAMS, "EQUATION=", "",
                    FitnessParameters::parseEquation)
            .mirroredBy((owner, value) ->
                    ((FitnessParameters) owner).fitnessExpression = value);

    /**
     * Parser for the formulation of the internally provided fitness.
     */
    private static String parseEquation(RunTimeParameters owner, String current,
            String value)
    {
        owner.set(USE_EXTERNAL_FITNESS, Boolean.FALSE);
        return value;
    }

    /**
     * List of custom variable definitions read from input. 
     * These lines are the definition of atom/bond specific 
     * descriptors, and custom parametrised descriptors.
     */
	private List<String> customVarDescExpressions = 
			new ArrayList<String>();

    /**
     * Custom variable definitions. Each occurrence of the keyword adds one
     * line.
     */
    public static final ParameterKey<List<String>> DESCRIPTOR_SPECS =
            ParameterKey.<List<String>>accumulate(ParametersType.FIT_PARAMS,
                    "DESCRIPTORSPECS=", Collections.<String>emptyList(),
                    FitnessParameters::addDescriptorSpec)
            .mirroredBy((owner, value) ->
                    ((FitnessParameters) owner).customVarDescExpressions = value);

    /**
     * Parser for the list of custom variable definitions read from input.
     */
    private static List<String> addDescriptorSpec(RunTimeParameters owner,
            List<String> current, String value)
    {
        List<String> next = new ArrayList<String>(current);
        next.add(value);
        return next;
    }

    /**
     * The list of descriptors needed to calculate the variables that are
     * used to calculate the fitness with the internal fitness provider.
     */
    private List<DescriptorForFitness> descriptors = 
            new ArrayList<DescriptorForFitness>();

    /**
     * Descriptors produced while processing {@link #EQUATION}.
     */
    public static final ParameterKey<List<DescriptorForFitness>> DESCRIPTORS =
            ParameterKey.<List<DescriptorForFitness>>replace(
                    ParametersType.FIT_PARAMS, "INTERNAL_DESCRIPTORS",
                    Collections.<DescriptorForFitness>emptyList(),
                    (owner, current, value) -> current)
            .mirroredBy((owner, value) ->
                    ((FitnessParameters) owner).descriptors = value);

    /**
     * Flag requesting the generation of a 3d-tree model instead of a plain
     * collection of 3d building blocks. In the latter, the coordinated of each
     * fragment are not changed when building the molecular representation that
     * is sent to the fitness provider. Setting this to <code>true</code> asks
     * for roto-translation of each fragment, but does not perform any 
     * energy-driven refinement of the geometry.
     */
    private boolean make3DTrees = true;

    /**
     * Skip the 3D-tree molecular model.
     */
    public static final ParameterKey<Boolean> NO_3D_TREE_MODEL =
            ParameterKey.replace(ParametersType.FIT_PARAMS, "NO3DTREEMODEL",
                    Boolean.TRUE, (owner, current, value) -> Boolean.FALSE)
            .mirroredBy((owner, value) ->
                    ((FitnessParameters) owner).make3DTrees =
                            value.booleanValue());

    /**
     * Flag requesting to write a file that collects all info on an evaluated
     * candidate, i.e., the "FIT" file, even in case of internal fitness. 
     * When this is <code>true</code>, we write one file for each evaluated 
     * candidate. Note that in case of external fitness provider this file is
     * created by the external fitness provider and this flag has no effect.
     */
    private boolean writeCandidatesOnDisk = true;

    /**
     * Do not write one file per evaluated candidate.
     */
    public static final ParameterKey<Boolean> DONT_WRITE_CANDIDATES_ON_DISK =
            ParameterKey.replace(ParametersType.FIT_PARAMS,
                    "DONTWRITECANDIDATESONDISK", Boolean.TRUE,
                    (owner, current, value) -> Boolean.FALSE)
            .mirroredBy((owner, value) ->
                    ((FitnessParameters) owner).writeCandidatesOnDisk =
                            value.booleanValue());

    /**
     * Flag recording that we have explicitly expressed the choice of 
     * checkPreFitnessUID.
     */
    private boolean checkPreFitnessUIDFromInput = false;

    /**
     * The choice of {@link #CHECK_PRE_FITNESS_UID} was written in the input.
     */
    public static final ParameterKey<Boolean> CHECK_UID_FROM_INPUT =
            ParameterKey.replace(ParametersType.FIT_PARAMS,
                    "INTERNAL_CHECK_PRE_FITNESS_UID_FROM_INPUT", Boolean.FALSE,
                    (owner, current, value) -> current)
            .mirroredBy((owner, value) ->
                    ((FitnessParameters) owner).checkPreFitnessUIDFromInput =
                            value.booleanValue());

    /**
     * Flag requesting to test for uniqueness of a candidate based on the 
     * unique identifier (UID) generated by conversion of the graph into
     * a molecular entity. 
     */
    private boolean checkPreFitnessUID = true;

    /**
     * Test uniqueness from the molecular UID before calling the fitness
     * provider.
     */
    public static final ParameterKey<Boolean> CHECK_PRE_FITNESS_UID =
            ParameterKey.replace(ParametersType.FIT_PARAMS,
                    "CHECKUIDBEFOREFITNESS=", Boolean.TRUE,
                    FitnessParameters::parseCheckUid)
            .mirroredBy((owner, value) ->
                    ((FitnessParameters) owner).checkPreFitnessUID =
                            value.booleanValue());

    /**
     * Parser for the flag requesting to test for uniqueness of a candidate
     * based on the unique identifier (UID) generated by conversion of the
     * graph into a molecular entity.
     */
    private static Boolean parseCheckUid(RunTimeParameters owner,
            Boolean current, String value)
    {
        owner.set(CHECK_UID_FROM_INPUT, Boolean.TRUE);
        return Boolean.valueOf(RunTimeParameters.readYesNoTrueFalse(value));
    }

    
    
//------------------------------------------------------------------------------

    /**
     * Constructor
     */
    public FitnessParameters()
    {
        super(ParametersType.FIT_PARAMS);
    }

//------------------------------------------------------------------------------

    /**
     * @return <code>true</code> if we are asked to execute an external fitness 
     * provider.
     */
    public boolean useExternalFitness()
    {
        return useExternalFitness;
    }
    
//------------------------------------------------------------------------------
    
    /**
     * @return <code>true</code> if we are asked to make a tree-like 3d 
     * molecular model prior fitness evaluation. The model is built by aligning
     * 3d-building blocks to the attachment point vectors, so there is no 
     * energy refinement.
     */
    public boolean make3dTree()
    {
    	return make3DTrees;
    }

//------------------------------------------------------------------------------
    
    /**
     * @return <code>true</code> if we want to check the unique identifier (UID)
     * of candidates prior to submitting them to the fitness provider.
     */
    public boolean checkPreFitnessUID()
    {
        return checkPreFitnessUID;
    }
    
//------------------------------------------------------------------------------

    /**
     * Gets the pathname of the external executable file.
     * @return the pathname to the external fitness provider.
     */
    public String getExternalFitnessProvider()
    {
        return externalExe;
    }
    
//------------------------------------------------------------------------------

    /**
     * Gets the interpreter used to run the external fitness provider.
     * @return the interpreter name.
     */
    public String getExternalFitnessProviderInterpreter()
    {
        return interpreterExternalExe;
    }
    
//------------------------------------------------------------------------------
    
    /**
     * @return the expression used to calculate the fitness with the internal
     * fitness provider
     */
    public String getFitnessExpression()
    {
    	return fitnessExpression;
    }
    
//------------------------------------------------------------------------------
    
    /**
     * @return list of descriptors needed to calculate the fitness
     */
    public List<DescriptorForFitness> getDescriptors()
    {
    	return descriptors;
    }

//------------------------------------------------------------------------------

    public void interpretKeyword(String key, String value) throws DENOPTIMException
    {
        if (!applyRegisteredKeyword(key, value))
        {
            throw new DENOPTIMException("Keyword " + key
                    + " is not a known fitness-related "
                    + "keyword. Check input files.");
        }
    }

//------------------------------------------------------------------------------

    public void checkParameters() throws DENOPTIMException
    {
        String msg = "";
        if ((externalExe.length() != 0) 
        	&& (!FileUtils.checkExists(externalExe)))
        {
            msg = "Cannot find the fitness provider: " + externalExe;
            throw new DENOPTIMException(msg);
        }
        checkOtherParameters();
    }

//------------------------------------------------------------------------------

    public void processParameters() throws DENOPTIMException
    {
    	if (!fitnessExpression.equals(""))
    	{
	        FitnessExpressionParser fep = new FitnessExpressionParser();
    	    fep.parse(fitnessExpression, customVarDescExpressions);
    	    set(DESCRIPTORS, fep.getDescriptors());
    	}
    	if (!checkPreFitnessUIDFromInput && useExternalFitness)
    	    set(CHECK_PRE_FITNESS_UID, Boolean.FALSE);
    	    
    	processOtherParameters();
    }
    
//------------------------------------------------------------------------------

    /**
     * Returns the list of parameters in a string with newline characters as
     * delimiters.
     * @return the list of parameters in a string with newline characters as
     * delimiters.
     */
    
//------------------------------------------------------------------------------

    /**
     * @return <code>true</code> if we are asked to write on disk every 
     * candidate that has been evaluated.
     */
    public boolean writeCandidatesOnDisk()
    {
        return writeCandidatesOnDisk;
    }
    
//------------------------------------------------------------------------------
}
