/*
 *   DENOPTIM
 *   Copyright (C) 2020 Marco Foscato <marco.foscato@uib.no>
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

package denoptim.gui;


import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.UIManager;
import javax.swing.event.TableModelEvent;
import javax.swing.event.TableModelListener;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;
import javax.vecmath.Point3d;

import org.jmol.api.JmolSelectionListener;
import org.jmol.viewer.Viewer;

import javajs.util.BS;
import org.openscience.cdk.exception.CDKException;
import org.openscience.cdk.interfaces.IAtom;
import org.openscience.cdk.interfaces.IAtomContainer;
import org.openscience.cdk.interfaces.IChemObjectBuilder;
import org.openscience.cdk.io.MDLV2000Reader;
import org.openscience.cdk.silent.SilentChemObjectBuilder;

import denoptim.constants.DENOPTIMConstants;
import denoptim.exception.DENOPTIMException;
import denoptim.graph.AttachmentPoint;
import denoptim.graph.Fragment;
import denoptim.graph.Vertex;
import denoptim.io.DenoptimIO;
import denoptim.molecularmodeling.SmilesTo3DConverter;
import denoptim.molecularmodeling.SmilesTo3DConverter.Engine;
import denoptim.utils.MathUtils;
import denoptim.utils.MoleculeUtils;


/**
 * A panel with a 3D molecular viewer and attachment point table.
 * 
 * @author Marco Foscato
 */

public class FragmentViewPanel extends JSplitPane implements IVertexAPSelection
{
	/**
	 * Version UID
	 */
	private static final long serialVersionUID = 912850110991449553L;
	
	/**
	 * The currently loaded fragment
	 */
	private Fragment fragment;
	
	/**
	 * Temporary list of attachment points of the current fragment
	 */
	protected Map<Integer,AttachmentPoint> mapAPs = null;
	
	/**
	 * Flag signalling that data about APs has been changed in the GUI
	 */
	public boolean alteredAPData = false;
	
	private JmolPanel jmolPanel;

    /**
     * Listeners told when the Jmol atom selection changes. The atoms are
     * those of the fragment loaded in this viewer.
     */
    private final List<AtomSelectionListener> atomSelectionListeners =
            new ArrayList<AtomSelectionListener>();

    /**
     * Notified with the atoms currently selected in this 3D viewer.
     */
    @FunctionalInterface
    public interface AtomSelectionListener
    {
        /**
         * @param selectedAtoms atoms of the loaded fragment. The list is a
         * copy.
         */
        void selectionChanged(List<IAtom> selectedAtoms);
    }
	private JScrollPane tabPanel;
	protected DefaultTableModel apTabModel;
	protected JTable apTable;
	
	private boolean editableAPTable = false;
	
	private final String NL = System.getProperty("line.separator");
	
	private JComponent parent;
	

//-----------------------------------------------------------------------------

	/**
	 * Constructor that allows to specify whether the AP table is editable or 
	 * not.
	 * @param editableTable use <code>true</code> to make the AP table editable
	 */
	public FragmentViewPanel(boolean editableTable)
	{
		this(null, editableTable);
	}
	
//-----------------------------------------------------------------------------

	/**
	 * Constructor that allows to specify whether the AP table is editable or 
	 * not.
	 * @param parent the parent component
	 * @param editableTable use <code>true</code> to make the AP table editable
	 */
	public FragmentViewPanel(JComponent parent, boolean editableTable)
	{
		this.parent = parent;
		editableAPTable = editableTable;
		initialize();
	}
	
//-----------------------------------------------------------------------------

	@SuppressWarnings("serial")
	private void initialize()
	{	
		this.setOrientation(JSplitPane.VERTICAL_SPLIT);
		this.setOneTouchExpandable(true);
		this.setResizeWeight(0.75);
		// Proportional divider location only works once the split pane has a
		// real size (e.g. after a CardLayout shows this panel).
		this.addComponentListener(new ComponentAdapter() {
		    private boolean dividerInitialized = false;
            @Override
            public void componentResized(ComponentEvent e)
            {
                if (!dividerInitialized && getHeight() > 0)
                {
                    setDividerLocation(0.75);
                    dividerInitialized = true;
                }
            }
        });
        
        // Jmol viewer panel
        jmolPanel = new JmolPanel();
        jmolPanel.viewer.addSelectionListener(new JmolSelectionListener() {
            @Override
            public void selectionChanged(BS selection)
            {
                List<IAtom> selectedAtoms = atomsIn(selection);
                SwingUtilities.invokeLater(new Runnable() {
                    @Override
                    public void run()
                    {
                        notifyAtomSelectionListeners(selectedAtoms);
                    }
                });
            }
        });
        this.setTopComponent(jmolPanel);
        
		// List of attachment points
		apTabModel = new DefaultTableModel() {
			@Override
		    public boolean isCellEditable(int row, int column) {
				if (column == 0)
				{
					return false;
				}
				else
			    {
					return editableAPTable;
			    }
		    }
		};
		apTabModel.setColumnCount(2);
		String column_names[]= {"<html><b>AP#</b></html>", "<html><b>APClass</b></html>"};
		apTabModel.setColumnIdentifiers(column_names);
		apTable = new JTable(apTabModel);
		apTable.putClientProperty("terminateEditOnFocusLost", true);
		apTable.getColumnModel().getColumn(0).setMaxWidth(75);
		apTable.setGridColor(Color.LIGHT_GRAY);
		JTableHeader apTabHeader = apTable.getTableHeader();
		apTabHeader.setPreferredSize(new Dimension(100, 20));
		apTabModel.addTableModelListener(new PausableTableModelListener());
		tabPanel = new JScrollPane(apTable);
		tabPanel.setMinimumSize(new Dimension(100,30));
		this.setBottomComponent(tabPanel);
	}
	
//-----------------------------------------------------------------------------
	
	/**
	 * Check for unsaved edits to the AP data
	 * @return <code>true</code> if there are unsaved edits
	 */
	public boolean hasUnsavedAPEdits()
	{
		return alteredAPData;
	}
	
//-----------------------------------------------------------------------------
	
	/**
	 * Overrides the flag signaling unsaved edits to saying that there are no
	 * altered data. Use this after processing/saving the changes.
	 */
	public void deprotectEdits()
	{
		alteredAPData = false;
	}
	
//-----------------------------------------------------------------------------
	
	/**
	 * Waits until Jmol is finished.
	 * @param milliSecFirst
	 */
	private void waitForJmolViewer(int milliSecFirst, String cause)
	{
		if (parent!=null)
		{
			parent.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
		} else {
			this.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
		}
		
		// We wait
		try {
			Thread.sleep(milliSecFirst);
		} catch (InterruptedException e) {
			e.printStackTrace();
		}
		
		// Waiting cycles
		Date date = new Date();
		long startTime = date.getTime();
		long wallTime = startTime + 5000; // 5 seconds
		while (jmolPanel.viewer.isScriptExecuting())
		{	
			Date newDate = new Date();
			long now = newDate.getTime();
			System.out.println("Waiting for Jmol (timespot "+now+")");
			if (now > wallTime)
			{
				if (parent!=null)
				{
					parent.setCursor(Cursor.getPredefinedCursor(
							Cursor.DEFAULT_CURSOR));
				} else {
					this.setCursor(Cursor.getPredefinedCursor(
							Cursor.DEFAULT_CURSOR));
				}
				String[] options = new String[]{"Yes","No"};
				int res = JOptionPane.showOptionDialog(this,
		                "<html>" + cause + ".<br>Keep waiting? (5 sec)</html>",
		                "Should we wait for another 5 seconds?",
		                JOptionPane.DEFAULT_OPTION,
		                JOptionPane.QUESTION_MESSAGE,
		                UIManager.getIcon("OptionPane.warningIcon"),
		                options,
		                options[1]);
				if (res == 1)
				{
					System.out.println("Give up waiting");
					jmolPanel.viewer.haltScriptExecution();
					//no data is coming, so we have to 'zap'
					clearMolecularViewer(false);
					if (parent!=null)
					{
						parent.setCursor(Cursor.getPredefinedCursor(
								Cursor.DEFAULT_CURSOR));
					} else {
						this.setCursor(Cursor.getPredefinedCursor(
								Cursor.DEFAULT_CURSOR));
					}
					break;
				}
				else
				{
					System.out.println("Keep waiting...");
					if (parent!=null)
					{
						parent.setCursor(Cursor.getPredefinedCursor(
								Cursor.WAIT_CURSOR));
					} else {
						this.setCursor(Cursor.getPredefinedCursor(
								Cursor.WAIT_CURSOR));
					}
					newDate = new Date();
					wallTime = newDate.getTime() + 5000; // 5 seconds
				}
			}
			try {
				Thread.sleep(500);
			} catch (InterruptedException e) {
				e.printStackTrace();
			}
		}
	}
	
//-----------------------------------------------------------------------------
	
	private IAtomContainer make3DStructureLocally(String smiles, Engine engine) 
        throws CDKException, 
	CloneNotSupportedException, IOException, DENOPTIMException
	{
		IAtomContainer mol = SmilesTo3DConverter.getInstance()
            .smilesTo3DMolecule(smiles, engine);
        if (engine == Engine.CDK) {
            jmolPanel.viewer.evalString("minimize");
            waitForJmolViewer(1500,
                "Energy minimization is taking some time.");
            try {
                mol = getStructureFromJmolViewer();
            } catch (DENOPTIMException e) {
                e.printStackTrace();
                //no data is coming, so we have to 'zap'
                clearMolecularViewer(false);
            }
        }
        return mol;
	}
	
//-----------------------------------------------------------------------------
	
	public String getDataFromJmol()
	{
	    String data = jmolPanel.viewer.getData("*", "txt");
	    data = data.replaceAll(" Xx  ", 
	            " " + DENOPTIMConstants.DUMMYATMSYMBOL + "  ");
		return data;
	}
	
//-----------------------------------------------------------------------------

	private IAtomContainer getStructureFromJmolViewer() 
			throws DENOPTIMException
	{
	    IChemObjectBuilder builder = SilentChemObjectBuilder.getInstance();
		
		String strData = getDataFromJmol();
		if (strData.trim().equals(""))
		{
			throw new DENOPTIMException("Attempt to get data from viewer, but data is empty");
		}
		strData = strData.replaceAll("[0-9] \\s+ 999 V2000", 
				"0  0  0  0  0999 V2000");
		String[] lines = strData.split("\\n");
		if (lines.length < 5)
		{
		    //no data is coming, so we have to 'zap'
			clearMolecularViewer(false);
			clearAPTable();
			throw new DENOPTIMException("Unexpected format in Jmol molecular "
					+ "data: '" + strData + "'");
		}
		if (!lines[3].matches(".*999 V2000.*"))
		{
		    //no data is coming, so we have to 'zap'
			clearMolecularViewer(false);
			clearAPTable();
			throw new DENOPTIMException("Unexpected format in Jmol molecular "
					+ "data: " + strData);
		}
		int nAtms = Integer.parseInt(lines[3].substring(0,3).trim());
		int nBonds = Integer.parseInt(lines[3].substring(3,6).trim());
		
		StringBuilder sb = new StringBuilder();
		sb.append("Structure in JmolViewer").append(NL);
		sb.append("Jmol").append(NL).append(NL);
		sb.append(lines[3]).append(NL);
		for (int i=0; i<nAtms; i++)
		{
			sb.append(lines[3+i+1]).append("  0  0  0  0  0  0").append(NL);
		}
		for (int i=0; i<nBonds; i++)
		{
			sb.append(lines[3+nAtms+i+1]).append("  0").append(NL);
		}
		sb.append("M  END").append(NL).append("$$$$");

		MDLV2000Reader reader = null;
		try {
			reader = new MDLV2000Reader(new StringReader(sb.toString()));
			return reader.read(builder.newAtomContainer());
		} catch (CDKException e) {
			clearMolecularViewer(false);
			clearAPTable();
			throw new DENOPTIMException("Could not parse molecular data from "
					+ "Jmol viewer: " + e.getMessage(), e);
		} finally {
			if (reader != null)
			{
				try {
					reader.close();
				} catch (IOException e) {
					// ignore
				}
			}
		}
	}
	
//-----------------------------------------------------------------------------
	
	/**
	 * Returns the chemical representation of the currently loaded chemical
	 * object. In case of mismatch between the system loaded into the Jmol
	 * viewer and the one in the local memory, we take that from Jmol and
	 * made it be The 'current fragment'. Previously set references to the
	 * previous 'current fragment' will make no sense anymore.
	 * @return the chemical representation of what is currently visualised.
	 * Can be empty and null.
	 */
	public Fragment getLoadedStructure()
	{
		Fragment fromViewer = new Fragment();
		try {
			fromViewer = new Fragment(getStructureFromJmolViewer(),
			        Vertex.BBType.FRAGMENT);
			putAPsFromTableIntoIAtomContainer(fromViewer);
		} catch (DENOPTIMException e) {
			//e.printStackTrace();
			return fragment;
		}
		
		// NB: APs cannot be added directly into Jmol, so the only thing
		// that can change there is the molecular structure
		if (fromViewer.getAtomCount() != fragment.getAtomCount())
		{
			fragment = fromViewer;
			return fragment;
		}
		
		boolean sameSMILES = false;
		try {
		    Logger logger = Logger.getLogger(GUI.GUILOGGER);
			sameSMILES = MoleculeUtils.getSMILESForMolecule(
					fromViewer.getIAtomContainer(),logger)
					.equals(MoleculeUtils.getSMILESForMolecule(
							fragment.getIAtomContainer(), logger));
		} catch (DENOPTIMException e) {
			// we get false
		}
		if (!sameSMILES)
		{
			fragment = fromViewer;
			return fragment;
		}
		
		//Maybe the geometry is different
		double thrld = 0.0001;
		for (int i=0; i<fragment.getAtomCount(); i++)
		{
			Point3d pA = MoleculeUtils.getPoint3d(
			        fromViewer.getAtom(i));
			Point3d pB = MoleculeUtils.getPoint3d(
			        fragment.getAtom(i));
			if (pA.distance(pB)>thrld)
			{
				fragment = fromViewer;
				return fragment;
			}
		}

		setJmolViewer();

		return fragment;
	}
	
//-----------------------------------------------------------------------------
	
	private void putAPsFromTableIntoIAtomContainer(Fragment mol) 
			throws DENOPTIMException 
	{
		if (mapAPs == null || mapAPs.isEmpty())
		{
			return;
		}
		
		if (mol.getNumberOfAPs() == mapAPs.size())
		{
			return;
		}
		
        for (int apIdx : mapAPs.keySet())
        {
        	AttachmentPoint ap = mapAPs.get(apIdx);
        	int srcAtmIdx = ap.getAtomPositionNumber();
        	
        	//NB here the inequity considers two completely disjoint indexes
        	//but is the only thing that seems valid at the stage were the atoms
        	//contained in the Jmol viewer may vary freely from the APs 
        	//collected in mapAPs
        	if (srcAtmIdx > mol.getAtomCount())
        	{
        		throw new DENOPTIMException("The atom list has changed and is "
        				+ "no longer compatible with the list of attachment "
        				+ "points. Cannot convert the current system to a "
        				+ "valid fragment. "
        				+ "srcAtmIdx:" + srcAtmIdx 
        				+ " #atms:" + mol.getAtomCount());
        	}
        	mol.addAP(srcAtmIdx, ap.getAPClass(), 
        	        new Point3d(ap.getDirectionVector()));
        }
	}

//-----------------------------------------------------------------------------
	
	/**
	 * Loads a structure in the Jmol viewer.
	 * @param mol the structure to load
	 * @return the atom container created to visualize the molecular content.
	 * This is needed for operations involving the identification by means of 
	 * reference to the atoms selected/present in the viewer.
	 */
	public void loadPlainStructure(IAtomContainer mol)
	{
		try {
			fragment = new Fragment(mol, Vertex.BBType.UNDEFINED);
	        loadStructure();
		} catch (DENOPTIMException e) {
			//Should never happen
			e.printStackTrace();
		}
	}
		
//-----------------------------------------------------------------------------
    
    /**
     * Loads the structure of the currently loaded 'fragment' (i.e., our member)
     * into the molecular structure and node viewers.
     */
    private void loadStructure()
    {		
		if (fragment == null)
		{
			JOptionPane.showMessageDialog(this,
	                "<html>No structure loaded.<br>This is most likely a bug "
			        + "in FragmentViewPanel. "
	                + "Please report it to the development team.</html>",
	                "Error",
	                JOptionPane.PLAIN_MESSAGE,
	                UIManager.getIcon("OptionPane.errorIcon"));
			return;			
		}

        IAtomContainer mol = fragment.getIAtomContainer();
        waitForJmolIdle();
		try {
			String sdf = DenoptimIO.getSDFString(mol);
			jmolPanel.viewer.openStringInline(sdf);
		} catch (DENOPTIMException e) {
			System.out.println("Could not serialize molecular representation "
					+ "to SDF string. Thus, could not load it into Jmol viewer.");
			e.printStackTrace();
			return;
		}

		setJmolViewer();

        jmolPanel.viewer.evalString("zoom OUT");
	}

//-----------------------------------------------------------------------------

	private void waitForJmolIdle()
	{
		// This is often needed to wait for the 'zap' script to finish.
        while (jmolPanel.viewer.isScriptExecuting())
        {
            try
            {
                Thread.sleep(100);
            } catch (InterruptedException e)
            {
                // should never happen
                e.printStackTrace();
            }
        }
	}

//-----------------------------------------------------------------------------
	
	/**
	 * Loads the given fragments to this viewer.
	 * The molecular data is loaded in the Jmol viewer,
	 * and the attachment point (AP) information in the the list of APs.
	 * Jmol is not aware of AP-related information, so this also launches
	 * the generation of the graphical objects representing the APs.
	 * @param frag the fragment to visualize
	 */
	public void loadFragmentToViewer(Fragment frag)
	{	
		this.fragment = frag;			
		loadStructure();		
		updateAPsMapAndTable();        
        updateAPsInJmolViewer();        
        preSelectAPs();
	}
	
//-----------------------------------------------------------------------------
	
	/**
	 * Uses the AP of the {@link Fragment} to create a new map and 
	 * table of APs.
	 */
	private void updateAPsMapAndTable()
	{
		clearAPTable();
		mapAPs = new HashMap<Integer,AttachmentPoint>();
		
		List<AttachmentPoint> lstAPs = fragment.getCurrentAPs();		
        if (lstAPs.size() == 0)
        {
			return;
        }
        
        activateTabEditsListener(false);
        int arrIdx = 0;
	    for (AttachmentPoint ap : lstAPs)
	    {
	    	arrIdx++;
	    	apTabModel.addRow(new Object[]{arrIdx, ap.getAPClass()});
	    	mapAPs.put(arrIdx,ap);
	    }
	    activateTabEditsListener(true);
	}
	
//-----------------------------------------------------------------------------
	
	private void preSelectAPs()
	{
		String PRESELPROP = GUIVertexSelector.PRESELECTEDAPSFIELD;
		String PRESELPROPSEP = GUIVertexSelector.PRESELECTEDAPSFIELDSEP;
		
		if (fragment.getProperty(PRESELPROP) == null)
		{
			return;
		}
		
		String prop = fragment.getProperty(PRESELPROP).toString();
		String[] parts =prop.split(PRESELPROPSEP);
		
		activateTabEditsListener(false);
		for (int i=0; i<parts.length; i++)
		{
			int apIdx = Integer.parseInt(parts[i]); //0-based
			apTable.getSelectionModel().addSelectionInterval(apIdx, apIdx);
		}
		activateTabEditsListener(true);
	}

//-----------------------------------------------------------------------------

	/**
	 * Removes the currently visualized molecule and AP table
	 * @param dataIsComing set <code>true</code> when there is incoming 
     * molecular data to visualize. In such case we do not run the very slow
     * <code>zap</code> script in JMol because the molecular data will be 
     * overwritten anyway.
	 */
	public void clearAll(boolean dataIsComing)
	{
		clearAPTable();
		clearMolecularViewer(dataIsComing);
	}
	
//-----------------------------------------------------------------------------
	
	/**
	 * Clears the table of attachment points
	 */
	public void clearAPTable()
	{
		activateTabEditsListener(false);
		int initRowCount = apTabModel.getRowCount();
        for (int i=0; i<initRowCount; i++) 
        {
        	//Always remove the first to avoid dealing with changing row ids
        	apTabModel.removeRow(0);
        }
        activateTabEditsListener(true);
	}
	
//-----------------------------------------------------------------------------
	
	/**
	 * Clears the molecular viewer. <b>WARNING:</b> this is VERY SLOW: do not do
     * it unless you are sure you really need to clear the data. Typically,
     * if there is incoming data, you do not need to run this, as the old data 
     * will be overwritten anyway.
     * @param dataIsComing set <code>true</code> when there is incoming 
     * molecular data to visualize.
	 */
	public void clearMolecularViewer(boolean dataIsComing)
	{
	    if (!dataIsComing)
            jmolPanel.viewer.evalString("zap");
	}

//-----------------------------------------------------------------------------
	
	private void updateAPsInJmolViewer()
	{   
		if (mapAPs == null || mapAPs.isEmpty())
		{
			return;
		}
		
		StringBuilder sb = new StringBuilder();
        for (int arrIdx : mapAPs.keySet())
        {
        	AttachmentPoint ap = mapAPs.get(arrIdx);
        	int srcAtmIdx = ap.getAtomPositionNumber();
        	Point3d srcAtmPlace = MoleculeUtils.getPoint3d(
        			fragment.getAtom(srcAtmIdx));
        	double[] startArrow = new double[]{
        			srcAtmPlace.x,
        			srcAtmPlace.y,
        			srcAtmPlace.z};
        	double[] endArrow = new double[]{ap.getDirectionVector().x,
        	        ap.getDirectionVector().y, ap.getDirectionVector().z};
        	
        	if (startArrow == null || endArrow==null)
        	{
        	    System.out.println("WARNING: AP without geometrical data will "
        	            + "be ignored! Ignoring ap "+ap);
        	    continue;
        	}
        	
        	double[] offSet = MathUtils.scale(
        			MathUtils.subtract(endArrow,startArrow), 0.2);
        	double[] positionLabel = MathUtils.add(endArrow,offSet); 
        	sb.append("draw arrow").append(arrIdx).append(" arrow ");
        	sb.append(getJmolPositionStr(startArrow));
        	sb.append(getJmolPositionStr(endArrow));
        	sb.append(" width 0.1");
        	sb.append(NL);
        	sb.append("set echo apLab").append(arrIdx);
        	sb.append(getJmolPositionStr(positionLabel));
        	sb.append("; echo ").append(arrIdx);
        	sb.append("; color echo yellow");
        	sb.append(NL);
        }
        jmolPanel.viewer.evalString(sb.toString());
	}
	
//-----------------------------------------------------------------------------
	
	private String getJmolPositionStr(double[] position)
	{
		StringBuilder sb = new StringBuilder();
    	sb.append(" {");
    	sb.append(position[0]).append(" ");
    	sb.append(position[1]).append(" ");
    	sb.append(position[2]).append("} ");
		return sb.toString();
	}
	
//-----------------------------------------------------------------------------
	
    /**
     * Sets the Jmol viewer to the default state.
     */
	private void setJmolViewer()
	{
		StringBuilder sb = new StringBuilder();		
		sb.append("select none").append(NL); 
		sb.append("SelectionHalos ON").append(NL);
		sb.append("set picking ATOMS").append(NL);
		jmolPanel.viewer.evalString(sb.toString());
	}
	
//-----------------------------------------------------------------------------

	/**
	 * Identifies which attachment points are selected in the visualized table
	 * @return the list of attachment points
	 */
	public List<AttachmentPoint> getSelectedAPs()
	{
		List<AttachmentPoint> selected = 
				new ArrayList<AttachmentPoint>();
		
		for (int rowId : apTable.getSelectedRows())
		{
			selected.add(mapAPs.get(apTable.getValueAt(rowId, 0)));
		}
		return selected;
	}
	
//-----------------------------------------------------------------------------

	/**
	 * Identifies which attachment points are selected in the visualized table
	 * @return the list of attachment points indexes
	 */
	public List<Integer> getSelectedAPIDs()
	{
		List<Integer> selected = new ArrayList<Integer>();
		for (int rowId : apTable.getSelectedRows())
		{
			selected.add(rowId);
		}
		return selected;
	}

//-----------------------------------------------------------------------------
    
	/**
	 * Identifies the atoms that are selected in the Jmol viewer
	 * @return the list of selected atoms
	 */
    public List<IAtom> getAtomsSelectedFromJMol()
    {
    	List<IAtom> selectedAtms = new ArrayList<IAtom>();
    	
    	if (fragment == null || fragment.getAtomCount()==0)
    	{
    		return selectedAtms;
    	}
    	
		for (int i=0; i< fragment.getAtomCount(); i++)
		{
			if (((Viewer) jmolPanel.viewer).slm.isSelected(i))
			{
				selectedAtms.add(fragment.getAtom(i));
			}
		}
		
		return selectedAtms;
    }

//-----------------------------------------------------------------------------

    /**
     * @return the fragment currently drawn, or {@code null}.
     */
    public Fragment getLoadedFragment()
    {
        return fragment;
    }

//-----------------------------------------------------------------------------

    /**
     * Replaces the Jmol atom selection. The atoms must belong to the fragment
     * loaded in this viewer. Buttons such as "Atoms to AP" read this
     * selection.
     */
    public void setAtomSelection(List<IAtom> atoms)
    {
        if (jmolPanel == null || jmolPanel.viewer == null)
        {
            return;
        }
        StringBuilder command = new StringBuilder();
        boolean any = false;
        if (atoms != null && fragment != null)
        {
            for (IAtom atom : atoms)
            {
                int index = fragment.indexOf(atom);
                if (index < 0)
                {
                    continue;
                }
                if (any)
                {
                    command.append(" or ");
                }
                else
                {
                    command.append("select ");
                }
                command.append("@").append(index + 1);
                any = true;
            }
        }
        if (!any)
        {
            command.append("select none");
        }
        jmolPanel.viewer.evalString(command.toString());
    }

//-----------------------------------------------------------------------------

    /**
     * @param listener notified after the Jmol atom selection changes.
     */
    public void addAtomSelectionListener(AtomSelectionListener listener)
    {
        if (listener != null)
        {
            atomSelectionListeners.add(listener);
        }
    }

//-----------------------------------------------------------------------------

    /**
     * @param listener a listener previously passed to
     * {@link #addAtomSelectionListener(AtomSelectionListener)}.
     */
    public void removeAtomSelectionListener(AtomSelectionListener listener)
    {
        atomSelectionListeners.remove(listener);
    }

//-----------------------------------------------------------------------------

    private List<IAtom> atomsIn(BS selection)
    {
        List<IAtom> selectedAtoms = new ArrayList<IAtom>();
        if (fragment == null || selection == null)
        {
            return selectedAtoms;
        }
        for (int i = selection.nextSetBit(0); i >= 0; i = selection.nextSetBit(i + 1))
        {
            if (i < fragment.getAtomCount())
            {
                selectedAtoms.add(fragment.getAtom(i));
            }
        }
        return selectedAtoms;
    }

//-----------------------------------------------------------------------------

    private void notifyAtomSelectionListeners(List<IAtom> selectedAtoms)
    {
        for (AtomSelectionListener listener : new ArrayList<AtomSelectionListener>(
                atomSelectionListeners))
        {
            listener.selectionChanged(selectedAtoms);
        }
    }

//-----------------------------------------------------------------------------

    /**
     * Highlights the given atoms in the Jmol viewer using colored halos
     * (the same ring style as selection halos).
     * @param atoms the atoms to highlight
     * @param color the Jmol color name or RGB value for the halo
     */
    public void setColorOfAtoms(List<IAtom> atoms, String color)
    {
        if (atoms == null || atoms.isEmpty())
        {
            return;
        }

        StringBuilder selectExpr = new StringBuilder();
        for (IAtom atom : atoms)
        {
            int atomIndex = fragment.indexOf(atom);
            if (atomIndex != -1)
            {
                if (selectExpr.length() > 0)
                {
                    selectExpr.append(" or ");
                }
                selectExpr.append("@").append(atomIndex + 1);
            }
        }

        if (selectExpr.length() == 0)
        {
            return;
        }

        jmolPanel.viewer.evalString(
                "select " + selectExpr + "; halos on; color halos " + color + "; select none");
    }
 	
//-----------------------------------------------------------------------------
	
	private class PausableTableModelListener implements TableModelListener
	{	
		private boolean isActive = false;
		
		public PausableTableModelListener() 
		{};

		@Override
		public void tableChanged(TableModelEvent e) 
		{
            if (isActive && !alteredAPData 
            		&& e.getType() == TableModelEvent.UPDATE)
            {
                alteredAPData = true;
                firePropertyChange(IVertexAPSelection.APDATACHANGEEVENT, false, 
                        true);
            }
		}
        
		public void setActive(boolean var)
		{
			isActive = var;
		}
	}
	
//-----------------------------------------------------------------------------

	/**
	 * Allows to activate and deactivate the listener.
	 * @param var use <code>true</code> to activate the listener
	 */
    public void activateTabEditsListener(boolean var)
    {
		try
		{
			PausableTableModelListener l = (PausableTableModelListener) 
					apTabModel.getTableModelListeners()[0];
    	    l.setActive(var);
		} catch (Throwable t) {
			//t.printStackTrace();
			System.out.println("Bad attempt to contro listener: " 
					+ t.getMessage());
			System.out.println(t.getCause());
		}
    }

//-----------------------------------------------------------------------------
    
    /*
     * This is needed to stop Jmol threads
     */
	public void dispose() 
	{
		jmolPanel.dispose();
	}
	
//-----------------------------------------------------------------------------
    
    @Override
    public Map<Integer, AttachmentPoint> getMapOfAPsInTable()
    {
        return mapAPs;
    }
    
//-----------------------------------------------------------------------------

    @Override
    public DefaultTableModel getAPTableModel()
    {
        return apTabModel;
    }
  	
//-----------------------------------------------------------------------------

}
