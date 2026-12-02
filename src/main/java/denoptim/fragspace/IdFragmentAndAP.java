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


import denoptim.graph.Vertex.BBType;


/**
 * Data structure containing information that identifies a single AP of 
 * a vertex/fragment.
 *
 * @author Marco Foscato
 */

public class IdFragmentAndAP
{
    /**
     * the ID of the vertex containing the fragment.
     */
    private long vId = -1;

    /**
     * the index of the fragment in that library. 
     */
    private int molIdx = -1;

    /**
     * the type of library containing the fragment. 
     */
    private BBType molTyp = BBType.UNDEFINED;

    /**
     * the index of a specific attachment point.
     */
    private int apIdx = -1;

    /**
     * the index of the symmetric set the vertex belongs to.
     */
    private int vSymSetIdx = -1;

    /**
     * the index of the symmetric set the AP belongs to.
     */
    private int apSymSetIdx = -1;

//------------------------------------------------------------------------------

    public IdFragmentAndAP()
    {
    }

//------------------------------------------------------------------------------

    public IdFragmentAndAP(long vIdx, int molIdx, BBType molTyp, int apIdx,
            int vSymSetIdx, int apSymSetIdx)
    {
        this.vId = vIdx;
        this.molIdx = molIdx;
        this.molTyp = molTyp;
        this.apIdx = apIdx;
    	this.vSymSetIdx = vSymSetIdx;
    	this.apSymSetIdx = apSymSetIdx;
    }

//------------------------------------------------------------------------------

    public long getVertexId()
    {
        return vId;
    }

//------------------------------------------------------------------------------

    public int getVertexMolIdx()
    {
        return molIdx;
    }

//------------------------------------------------------------------------------

    public BBType getVertexMolType()
    {
        return molTyp;
    }

//------------------------------------------------------------------------------

    public int getApIdx()
    {
        return apIdx;
    }

//------------------------------------------------------------------------------

    public int getVrtSymSetIdx()
    {
        return vSymSetIdx;
    }

//------------------------------------------------------------------------------

    public int getApSymSetIdx()
    {
        return apSymSetIdx;
    }

//------------------------------------------------------------------------------

    public void setVrtSymSetIdx(int vSymSetIdx)
    {
        this.vSymSetIdx = vSymSetIdx;
    }
    
//------------------------------------------------------------------------------
    
    /**
     * Compares this and another identifier considering solely the fragment index
     * in the type-specific fragment library, and the attachment point index in
     * that fragment.
     * @param other the other identifier to be compared with this.
     * @return <code>true</code> if this and the other identify the same fragment
     * and AP index.
     */
    public boolean sameFragAndAp(IdFragmentAndAP other)
    {
    	if (this.getApIdx()==other.getApIdx() 
    			&& this.getVertexMolIdx()==other.getVertexMolIdx()
    			&& this.getVertexMolType()==other.getVertexMolType())
    	{
    		return true;
    	}
    	return false;
    }

//------------------------------------------------------------------------------

    @Override
    public String toString()
    {
        StringBuilder sb = new StringBuilder();
        sb.append("IdFragmentAndAP [vId=").append(vId);
    	sb.append(", molIdx=").append(molIdx);
    	sb.append(", molTyp=").append(molTyp);
    	sb.append(", apIdx=").append(apIdx);
    	sb.append(", vSymSetIdx=").append(vSymSetIdx);
    	sb.append(", aSymSetIdx=").append(apSymSetIdx).append("]");
    	return sb.toString();
    }

//------------------------------------------------------------------------------

}
