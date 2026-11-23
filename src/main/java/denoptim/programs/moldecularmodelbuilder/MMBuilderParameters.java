/*
 *   DENOPTIM
 *   Copyright (C) 2019 Vishwesh Venkatraman <vishwesh.venkatraman@ntnu.no> and
 *   Marco Foscato <marco.foscato@uib.no>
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

package denoptim.programs.moldecularmodelbuilder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import denoptim.exception.DENOPTIMException;
import denoptim.integration.tinker.TinkerUtils;
import denoptim.molecularmodeling.MMBuilderUtils;
import denoptim.programs.ParameterKey;
import denoptim.programs.RunTimeParameters;

/**
 * Parameters for the conformer generator (3D builder).
 *
 * @author Vishwesh Venkatraman
 * @author Marco Foscato
 */
public class MMBuilderParameters extends RunTimeParameters
{
    /**
     * Pathname to Tinker's pssrot executable.
     */
    public static final ParameterKey<String> TOOL_PSSROT =
            ParameterKey.<String>replace(ParametersType.MMB_PARAM,
                    "TOOLPSSROT=", null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((MMBuilderParameters) owner).toolPSSROT = value);

    /**
     * Pathname to Tinker's xyzint executable.
     */
    public static final ParameterKey<String> TOOL_XYZINT =
            ParameterKey.<String>replace(ParametersType.MMB_PARAM,
                    "TOOLXYZINT=", null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((MMBuilderParameters) owner).toolXYZINT = value);

    /**
     * Pathname to Tinker's intxyz executable.
     */
    public static final ParameterKey<String> TOOL_INTXYZ =
            ParameterKey.<String>replace(ParametersType.MMB_PARAM,
                    "TOOLINTXYZ=", null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((MMBuilderParameters) owner).toolINTXYZ = value);

    /**
     * Pathname to the force-field parameters file.
     */
    public static final ParameterKey<String> FORCE_FIELD_FILE =
            ParameterKey.<String>replace(ParametersType.MMB_PARAM,
                    "FORCEFIELDFILE=", null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((MMBuilderParameters) owner).forceFieldFile = value);

    /**
     * Pathname to the keywords file for conformational search.
     */
    public static final ParameterKey<String> KEY_FILE =
            ParameterKey.<String>replace(ParametersType.MMB_PARAM, "KEYFILE=",
                    null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((MMBuilderParameters) owner).keyFile = value);

    /**
     * Pathname to the keywords file for ring-closing conformational search.
     */
    public static final ParameterKey<String> RC_KEY_FILE =
            ParameterKey.<String>replace(ParametersType.MMB_PARAM, "RCKEYFILE=",
                    null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((MMBuilderParameters) owner).rsKeyFile = value);

    /**
     * Verbosity of the 3D builder.
     */
    public static final ParameterKey<Integer> VERBOSITY =
            ParameterKey.verbosity(ParametersType.MMB_PARAM);

    /**
     * Turn debug output on. The text after the keyword is ignored.
     */
    public static final ParameterKey<Boolean> DEBUG =
            ParameterKey.replace(ParametersType.MMB_PARAM, "DEBUG=",
                    Boolean.FALSE, (owner, current, value) -> Boolean.TRUE)
            .mirroredBy((owner, value) ->
                    ((MMBuilderParameters) owner).debug = value.booleanValue());

    /**
     * Pathname to the PSSROT parameters file.
     */
    public static final ParameterKey<String> PSSROT_PARAMS_FILE =
            ParameterKey.<String>replace(ParametersType.MMB_PARAM,
                    "PSSROTPARAMS=", null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((MMBuilderParameters) owner).pssrotFile = value);

    /**
     * Pathname to the ring-closing PSSROT parameters file.
     */
    public static final ParameterKey<String> RC_PSSROT_PARAMS_FILE =
            ParameterKey.<String>replace(ParametersType.MMB_PARAM,
                    "RCPSSROTPARAMS=", null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((MMBuilderParameters) owner).rsPssrotFile = value);

    /**
     * Keep dummy atoms in the output geometry.
     */
    public static final ParameterKey<Boolean> KEEP_DUMMY_ATOMS =
            ParameterKey.flag(ParametersType.MMB_PARAM, "KEEPDUMMYATOMS")
            .mirroredBy((owner, value) ->
                    ((MMBuilderParameters) owner).keepDummy =
                            value.booleanValue());

    /**
     * Criterion used to reorder atom lists. 1 is branch-oriented, 2 is
     * layer-oriented.
     */
    public static final ParameterKey<Integer> ATOM_ORDERING_SCHEME =
            ParameterKey.replace(ParametersType.MMB_PARAM,
                    "ATOMORDERINGSCHEME=", Integer.valueOf(1),
                    (owner, current, value) -> parseIntKeyword(
                            "ATOMORDERINGSCHEME=", value))
            .mirroredBy((owner, value) ->
                    ((MMBuilderParameters) owner).atomOrderingScheme =
                            value.intValue());

    /**
     * Pathname of the input SDF file.
     */
    public static final ParameterKey<String> INPUT_SDF =
            ParameterKey.<String>replace(ParametersType.MMB_PARAM, "INPSDF=",
                    null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((MMBuilderParameters) owner).inpSDFFile = value);

    /**
     * Pathname of the output SDF file.
     */
    public static final ParameterKey<String> OUTPUT_SDF =
            ParameterKey.<String>replace(ParametersType.MMB_PARAM, "OUTSDF=",
                    null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((MMBuilderParameters) owner).outSDFFile = value);

    /**
     * Working directory.
     */
    public static final ParameterKey<String> WORK_DIRECTORY =
            ParameterKey.replace(ParametersType.MMB_PARAM, "WORKDIR=",
                    System.getProperty("user.dir"),
                    (owner, current, value) -> {
                        owner.setWorkDirectory(value);
                        return value;
                    }).mirroredBy((owner, value) -> owner.setWorkDirectory(value));

    /**
     * Hostname of the ring-closure optimization server.
     */
    public static final ParameterKey<String> RCO_SERVER_HOSTNAME =
            ParameterKey.replace(ParametersType.MMB_PARAM, "RCOSERVERHOSTNAME=",
                    "localhost", ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((MMBuilderParameters) owner).rcoServerHostname = value);

    /**
     * Port of the ring-closure optimization server.
     */
    public static final ParameterKey<Integer> RCO_SERVER_PORT =
            ParameterKey.replace(ParametersType.MMB_PARAM, "RCOSERVERPORT=",
                    Integer.valueOf(5972),
                    (owner, current, value) -> Integer.valueOf(value))
            .mirroredBy((owner, value) ->
                    ((MMBuilderParameters) owner).rcoServerPort = value);

    /**
     * Pathname of the file that records requests sent to the RCO server.
     */
    public static final ParameterKey<String> RECORD_RCO_SERVER_REQUESTS =
            ParameterKey.<String>replace(ParametersType.MMB_PARAM,
                    "RECORDRCOSERVERREQUESTSTOFILE=", null,
                    ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((MMBuilderParameters) owner).rcoServerRequestsFileName =
                            value);

    /**
     * Parameters for the PSS part of Tinker's PSSROT step.
     */
    public static final ParameterKey<List<String>> PSSROT_PARAMS_INIT =
            ParameterKey.<List<String>>replace(ParametersType.MMB_PARAM,
                    "INTERNAL_PSSROT_PARAMS_INIT", null,
                    (owner, current, value) -> current)
            .mirroredBy((owner, value) ->
                    ((MMBuilderParameters) owner).pssrotParams_Init = value);

    /**
     * Parameters for the linear-search part of Tinker's PSSROT step.
     */
    public static final ParameterKey<List<String>> PSSROT_PARAMS_REST =
            ParameterKey.<List<String>>replace(ParametersType.MMB_PARAM,
                    "INTERNAL_PSSROT_PARAMS_REST", null,
                    (owner, current, value) -> current)
            .mirroredBy((owner, value) ->
                    ((MMBuilderParameters) owner).pssrotParams_Rest = value);

    /**
     * Keywords for Tinker's conformational search.
     */
    public static final ParameterKey<List<String>> KEY_FILE_PARAMS =
            ParameterKey.<List<String>>replace(ParametersType.MMB_PARAM,
                    "INTERNAL_KEY_FILE_PARAMS", null,
                    (owner, current, value) -> current)
            .mirroredBy((owner, value) ->
                    ((MMBuilderParameters) owner).keyFileParams = value);

    /**
     * Parameters for the PSS part of the ring-closing PSSROT step.
     */
    public static final ParameterKey<List<String>> RS_PSSROT_PARAMS_INIT =
            ParameterKey.<List<String>>replace(ParametersType.MMB_PARAM,
                    "INTERNAL_RS_PSSROT_PARAMS_INIT", null,
                    (owner, current, value) -> current)
            .mirroredBy((owner, value) ->
                    ((MMBuilderParameters) owner).rsPssrotParams_Init = value);

    /**
     * Parameters for the linear-search part of the ring-closing PSSROT step.
     */
    public static final ParameterKey<List<String>> RS_PSSROT_PARAMS_REST =
            ParameterKey.<List<String>>replace(ParametersType.MMB_PARAM,
                    "INTERNAL_RS_PSSROT_PARAMS_REST", null,
                    (owner, current, value) -> current)
            .mirroredBy((owner, value) ->
                    ((MMBuilderParameters) owner).rsPssrotParams_Rest = value);

    /**
     * Keywords for Tinker's ring-closing conformational search.
     */
    public static final ParameterKey<List<String>> RS_KEY_FILE_PARAMS =
            ParameterKey.<List<String>>replace(ParametersType.MMB_PARAM,
                    "INTERNAL_RS_KEY_FILE_PARAMS", null,
                    (owner, current, value) -> current)
            .mirroredBy((owner, value) ->
                    ((MMBuilderParameters) owner).rsKeyFileParams = value);

    /**
     * Atom-type map read from the force-field file.
     */
    public static final ParameterKey<HashMap<String, Integer>> TINKER_MAP =
            ParameterKey.<HashMap<String, Integer>>replace(
                    ParametersType.MMB_PARAM, "INTERNAL_TINKER_MAP", null,
                    (owner, current, value) -> current)
            .mirroredBy((owner, value) ->
                    ((MMBuilderParameters) owner).tinkerMap = value);

    /**
     * Flag controlling debug verbosity
     */
    protected boolean debug = false;

    /**
     * Pathname to Tinker's pssrot executable
     */
    protected String toolPSSROT;

    /**
     * Pathname to Tinker's xyzint executable
     */
    protected String toolXYZINT;

    /**
     * Pathname to Tinker's intxyz executable
     */
    protected String toolINTXYZ;

    /**
     * Flag controlling removal of dummy atoms from output geometry
     */
    protected boolean keepDummy = false;

    /**
     * Pathname to force field parameters file for Tinker
     */
    protected String forceFieldFile;

    /**
     * Pathname to parameters file for PSS part of Tinker's PSSROT
     */
    protected String pssrotFile;

    /**
     * Pathname to parameters file for PSS part of Tinker's ring-closing PSSROT
     */
    protected String rsPssrotFile;

    /**
     * Pathname to keywords file for Tinker's conformational search
     */
    protected String keyFile;

    /**
     * Pathname to keywords file for Tinker's ring-closing conformational search
     */
    protected String rsKeyFile;

    /**
     * Parameters for PSS part of Tinker's PSSROT step
     */
    protected List<String> pssrotParams_Init;

    /**
     * Parameters for linear search part of Tinker's PSSROT step
     */
    protected List<String> pssrotParams_Rest;

    /**
     * Keywords for Tinker's conformational search
     */
    protected List<String> keyFileParams;

    /**
     * Parameters for PSS part of Tinker's ring-closing PSSROT step
     */
    protected List<String> rsPssrotParams_Init;

    /**
     * Parameters for linear search part of Tinker's ring-closing PSSROT step
     */
    protected List<String> rsPssrotParams_Rest;

    /**
     * Keywords for Tinker's ring-closing conformational search
     */
    protected List<String> rsKeyFileParams;

    /**
     * Flag controlling the criterion used to reorder atom lists.
     * 1: branch-oriented (completes a branch before moving to the next one).
     * 2: layer-oriented) completes a layer before moving to the next one).
     */
    protected int atomOrderingScheme = 1;

    /**
     * Atom type map for Tinker
     */    
    protected HashMap<String, Integer> tinkerMap;

    /**
     * Unique task identifier
     */
    protected int taskID;

    /**
     * Pathname of input SDF file
     */
    protected String inpSDFFile;

    /**
     * Pathname of output SDF file
     */
    protected String outSDFFile;

    /**
     * Hostname of the RCOServer
     */
    protected String rcoServerHostname = "localhost";

    /**
     * Port of the RCOServer
     */
    protected Integer rcoServerPort = 5972;

    /**
     * Pathname to file where to record requests sent to the RCOServer.
     * If <code>null</code>, no file is written.
     */
    protected String rcoServerRequestsFileName = null;

//------------------------------------------------------------------------------
    
    /**
     * Constructor
     */
    public MMBuilderParameters()
    {
        super(ParametersType.MMB_PARAM);
    }

//------------------------------------------------------------------------------

    public int getTaskID()
    {
        return taskID;
    }

//------------------------------------------------------------------------------

    public String getInputSDFFile()
    {
        return inpSDFFile;
    }

//------------------------------------------------------------------------------

    public String getOutputSDFFile()
    {
        return outSDFFile;
    }

//------------------------------------------------------------------------------

    public String getPSSROTTool()
    {
        return toolPSSROT;
    }

//------------------------------------------------------------------------------

    public String getXYZINTTool()
    {
        return toolXYZINT;
    }

//------------------------------------------------------------------------------

    public String getINTXYZTool()
    {
        return toolINTXYZ;
    }

//------------------------------------------------------------------------------

    public String getParamFile()
    {
        return forceFieldFile;
    }

//------------------------------------------------------------------------------

    public List<String> getInitPSSROTParams()
    {
        return pssrotParams_Init;
    }

//------------------------------------------------------------------------------

    public List<String> getRSInitPSSROTParams()
    {
        return rsPssrotParams_Init;
    }

//------------------------------------------------------------------------------

    public List<String> getRestPSSROTParams()
    {
        return pssrotParams_Rest;
    }

//------------------------------------------------------------------------------

    public List<String> getRSRestPSSROTParams()
    {
        return rsPssrotParams_Rest;
    }

//------------------------------------------------------------------------------

    public List<String> getKeyFileParams()
    {
        return keyFileParams;
    }

//------------------------------------------------------------------------------

    public boolean getKeepDummyFlag()
    {
        return keepDummy;
    }

//------------------------------------------------------------------------------

    public List<String> getRSKeyFileParams()
    {
        return rsKeyFileParams;
    }

//------------------------------------------------------------------------------

    public boolean debug()
    {
        return debug;
    }

//------------------------------------------------------------------------------

    public int getAtomOrderingScheme()
    {
        return atomOrderingScheme;
    }

//------------------------------------------------------------------------------

    public HashMap<String, Integer> getTinkerMap()
    {
        return tinkerMap;
    }

//------------------------------------------------------------------------------

    public String getWorkingDirectory()
    {
        return workDir;
    }

//------------------------------------------------------------------------------

    public String getRCOServerHostname() {
        return rcoServerHostname;
    }

//------------------------------------------------------------------------------

    public Integer getRCOServerPort() {
        return rcoServerPort;
    }

//------------------------------------------------------------------------------

    public String getPathnameForRecordingRCOServerRequests() {
        return rcoServerRequestsFileName;
    }

//-----------------------------------------------------------------------------

    /**
     * Processes a keyword/value pair and assign the related parameters.
     * @param key the keyword as string
     * @param value the value as a string
     * @throws DENOPTIMException
     */

    public void interpretKeyword(String key, String value)
        throws DENOPTIMException
    {
        if (!applyRegisteredKeyword(key, value))
        {
            throw new DENOPTIMException("Keyword " + key
                    + " is not a known keyword for the "
                    + "3d-molecular model builder. Check input files.");
        }
    }

//------------------------------------------------------------------------------

    private static Integer parseIntKeyword(String keyword, String value)
            throws DENOPTIMException
    {
        try
        {
            return Integer.valueOf(value);
        }
        catch (Throwable t)
        {
            throw new DENOPTIMException("Unable to understand value " + keyword
                    + "'" + value + "'");
        }
    }

//------------------------------------------------------------------------------

    /**
     * Check all parameters.
     */ 

    public void checkParameters() throws DENOPTIMException
    {
		ensureNotNull("wrkDir",workDir,"WORKDIR");
		ensureFileExists(workDir);

        ensureNotNull("inpSDFFile",inpSDFFile,"INPSDF");
        ensureFileExists(inpSDFFile);

        ensureNotNull("outSDFFile",outSDFFile,"OUTSDF");

        if (atomOrderingScheme < 1 || atomOrderingScheme > 2)
        {
            throw new Error("ERROR! Parameter 'atomOrderingScheme' can only "
				+ "be 1 or 2");
        }

        checkOtherParameters();
    }
    
//------------------------------------------------------------------------------
    /**
     * Returns the list of parameters in a string with newline characters as
     * delimiters.
     * @return the list of parameters in a string with newline characters as
     * delimiters.
     */
    
//------------------------------------------------------------------------------

    public void processParameters() throws DENOPTIMException
    {
        List<String> pssrotInit = new ArrayList<String>();
        List<String> pssrotRest = new ArrayList<String>();
        List<String> keyParams = new ArrayList<String>();
        List<String> rsPssrotInit = new ArrayList<String>();
        List<String> rsPssrotRest = new ArrayList<String>();
        List<String> rsKeyParams = new ArrayList<String>();
        set(PSSROT_PARAMS_INIT, pssrotInit);
        set(PSSROT_PARAMS_REST, pssrotRest);
        set(KEY_FILE_PARAMS, keyParams);
        set(RS_PSSROT_PARAMS_INIT, rsPssrotInit);
        set(RS_PSSROT_PARAMS_REST, rsPssrotRest);
        set(RS_KEY_FILE_PARAMS, rsKeyParams);
        
        if (keyFile!=null)
        {
            MMBuilderUtils.readKeyFileParams(keyFile, keyFileParams);
        }
        if (pssrotFile!=null)
        {
            TinkerUtils.readPSSROTParams(pssrotFile, pssrotParams_Init, 
                    pssrotParams_Rest);
        }
        if (forceFieldFile!=null)
        {
            set(TINKER_MAP, TinkerUtils.readTinkerAtomTypes(forceFieldFile));
        }

        if (containsParameters(ParametersType.RC_PARAMS))
        {
            if (rsPssrotFile!=null)
            {
                TinkerUtils.readPSSROTParams(rsPssrotFile, rsPssrotParams_Init, 
                                                           rsPssrotParams_Rest);
            }
            if (rsKeyFile!=null)
            {
                MMBuilderUtils.readKeyFileParams(rsKeyFile, rsKeyFileParams);
            }
        }
        processOtherParameters();
    }

//------------------------------------------------------------------------------
}
