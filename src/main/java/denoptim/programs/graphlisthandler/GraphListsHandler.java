/*
 *   DENOPTIM
 *   Copyright (C) 2022 Marco Foscato <marco.foscato@uib.no>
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

package  denoptim.programs.graphlisthandler;

import java.io.File;
import java.util.HashSet;
import java.util.Set;
import java.util.logging.Level;

import denoptim.graph.DGraph;
import denoptim.task.ProgramTask;


/**
 * Tool for handling lists of graphs.
 *
 * @author Marco Foscato
 */

public class GraphListsHandler extends ProgramTask
{

//------------------------------------------------------------------------------
    
    /**
     * Creates and configures the program task.
     * @param configFile the file containing the configuration parameters.
     * @param workDir the file system location from which to run the program.
     */
    public GraphListsHandler(File configFile, File workDir)
    {
        super(configFile,workDir);
    }
    
//------------------------------------------------------------------------------

    @Override
    public void runProgram() throws Throwable
    {
        GraphListsHandlerParameters glhParams = new GraphListsHandlerParameters();
        glhParams.readParameterFile(configFilePathName.getAbsolutePath());
        glhParams.checkParameters();
        glhParams.processParameters();
        glhParams.startProgramSpecificLogger(loggerIdentifier,false); //to STDOUT
        glhParams.printParameters();

        Set<DGraph> matchedA = new HashSet<DGraph>();
        Set<DGraph> matchedB = new HashSet<DGraph>();
        
        int i = -1;
        for (DGraph gA :  glhParams.inGraphsA)
        {
            i++;
            int j = -1;
            for (DGraph gB :  glhParams.inGraphsB)
            {
                j++;
                StringBuilder localMsg = new StringBuilder();
                localMsg.append(NL).append("-> Comparing ").append(i).append(" and ").append(j);
                if (gA.isIsomorphicTo(gB))
                {
                    localMsg.append(" SAME!");
                    matchedA.add(gA);
                    matchedB.add(gB);
                } else {
                    localMsg.append(" Different");
                }
                glhParams.getLogger().log(Level.FINE, localMsg.toString());
            }
        }

        StringBuilder msg = new StringBuilder();
        msg.append(" #Matches in list A: ").append(matchedA.size());
        msg.append("/").append(glhParams.inGraphsA.size());
        msg.append(" #Matches in list B: ").append(matchedB.size());
        msg.append("/").append(glhParams.inGraphsB.size());
        
        StringBuilder unMatchedA = new StringBuilder();
        int ii = 0;
        for (DGraph gA : glhParams.inGraphsA)
        {
            if (matchedA.contains(gA))
            {
                continue;
            }
            unMatchedA.append(NL).append("#").append(ii).append(": ").append(gA.toString());
            ii++;
        }
        msg.append(NL).append(
            String.format(" ===> Un-matched in list A (%d): ", 
                glhParams.inGraphsA.size()-matchedA.size()))
            .append(unMatchedA.toString());

        StringBuilder unMatchedB = new StringBuilder();
        int jj = 0;
        for (DGraph gB : glhParams.inGraphsB)
        {
            if (matchedB.contains(gB))
            {
                continue;
            }
            unMatchedB.append(NL).append("#").append(jj).append(": ").append(gB.toString());
            jj++;
        }
        msg.append(NL).append(
            String.format(" ===> Un-matched in list B (%d): ", 
                glhParams.inGraphsB.size()-matchedB.size()))
            .append(unMatchedB.toString());

        glhParams.getLogger().log(Level.INFO, msg.toString());
    }
    
//------------------------------------------------------------------------------

}
