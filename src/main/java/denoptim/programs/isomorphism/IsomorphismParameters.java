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

package denoptim.programs.isomorphism;

import denoptim.exception.DENOPTIMException;
import denoptim.files.FileUtils;
import denoptim.programs.ParameterKey;
import denoptim.programs.RunTimeParameters;


/**
 * Parameters controlling execution of Isomorphism main class.
 * 
 * @author Marco Foscato
 */

public class IsomorphismParameters extends RunTimeParameters
{
    /**
     * Input file containing graph A.
     */
    public static final ParameterKey<String> INP_GRAPH_A =
            ParameterKey.<String>replace(ParametersType.ISO_PARAMS,
                    "INPGRAPHA=", null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((IsomorphismParameters) owner).inpFileGraphA = value);

    /**
     * Input file containing graph B.
     */
    public static final ParameterKey<String> INP_GRAPH_B =
            ParameterKey.<String>replace(ParametersType.ISO_PARAMS,
                    "INPGRAPHB=", null, ParameterKey.stringAlways())
            .mirroredBy((owner, value) ->
                    ((IsomorphismParameters) owner).inpFileGraphB = value);

    /**
     * Input file containing graph A
     */
    protected String inpFileGraphA;

    /**
     * Input file containing graph B
     */
    protected String inpFileGraphB;

//-----------------------------------------------------------------------------
    
    /**
     * Constructor
     */
    public IsomorphismParameters()
    {
        super(ParametersType.ISO_PARAMS);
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
                    + " is not a known Isomorphism-"
                    + "related keyword. Check input files.");
        }
    }

//-----------------------------------------------------------------------------

    /**
     * Evaluate consistency of input parameters.
     * @throws DENOPTIMException
     */

    public void checkParameters() throws DENOPTIMException
    {
        String msg = "";

        if (!FileUtils.checkExists(inpFileGraphA))
        {
            msg = "Input file '" + inpFileGraphA + "' not found.";
            throw new DENOPTIMException(msg);
        }
        
        if (!FileUtils.checkExists(inpFileGraphB))
        {
            msg = "Input file '" + inpFileGraphB + "' not found.";
            throw new DENOPTIMException(msg);
        }

        checkOtherParameters();
    }

//----------------------------------------------------------------------------

    /**
     * Processes all parameters and initialize related objects.
     * @throws DENOPTIMException
     */

    public void processParameters() throws DENOPTIMException
    {   
        processOtherParameters();
    }
    
//------------------------------------------------------------------------------

    /**
     * Returns the list of parameters in a string with newline characters as
     * delimiters.
     * @return the list of parameters in a string with newline characters as
     * delimiters.
     */

//----------------------------------------------------------------------------

}
