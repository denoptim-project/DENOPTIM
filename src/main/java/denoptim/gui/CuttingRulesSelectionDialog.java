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

package denoptim.gui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.awt.event.InputEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Vector;

import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JSeparator;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.table.DefaultTableModel;

import org.apache.batik.swing.JSVGCanvas;
import org.apache.batik.swing.gvt.AbstractImageZoomInteractor;
import org.apache.batik.swing.gvt.AbstractPanInteractor;
import org.apache.batik.swing.gvt.AbstractResetTransformInteractor;
import org.openscience.cdk.interfaces.IAtom;
import org.openscience.cdk.interfaces.IAtomContainer;

import denoptim.exception.DENOPTIMException;
import denoptim.files.FileAndFormat;
import denoptim.files.FileFormat;
import denoptim.files.FileUtils;
import denoptim.graph.APClass;
import denoptim.graph.DGraph;
import denoptim.graph.Fragment;
import denoptim.graph.Vertex.BBType;
import denoptim.io.DenoptimIO;
import denoptim.programs.fragmenter.CuttingRule;
import denoptim.programs.fragmenter.FragmenterParameters;
import denoptim.utils.GeneralUtils;



/**
 * A modal dialog to define parameters for fragmentation and fragment filtering.
 * This dialog allows to control only a limited set of parameters compared to
 * the full capacity of {@link FragmenterParameters}. This because many of the
 * parameters in the latter have no sense to exist in an interactive, 
 * GUI-controlled fragmentation.
 */

class CuttingRulesSelectionDialog extends GUIModalDialog
{

    /**
     * Version ID
     */
    private static final long serialVersionUID = 1L;
    
    /**
     * The panel in the central part of the dialog. This is where main content
     * goes.
     */
    protected JPanel centralPanel = new JPanel(new BorderLayout()); 
    
    protected JRadioButton tmplGrphUse;
    protected JRadioButton rdbUseDefault;
    protected JRadioButton rdbUseCustom;
    protected JRadioButton rdbManualCuts;

    /**
     * Groups the mutually exclusive ways of turning a structure into fragments
     * or a graph. Subclasses may add further choices.
     */
    protected ButtonGroup rdbGroup;

    private JLabel lblTmplGrphSource;
    private JTextField txtTmplGrphSource;
    private JButton btnTmplGrphSource;
    
    private DefaultTableModel defaultRulesTabModel;
    private DefaultTableModel customRulesTabModel;

    /**
     * Default-rules table and the scroll pane that shows it. The pane is kept
     * scrolled to the first rule when the dialog opens.
     */
    private JTable defaultRulesTable;
    private JScrollPane defaultRulesScrollPane;
    private JPanel defaultRulesPanel;
    private JPanel tmplGrphPanel;
    private JPanel manualCutsPanel;
    private JTable manualCutsTable;
    private DefaultTableModel manualCutsTabModel;

    /**
     * Molecules the user can pick cuts on.
     */
    private Iterator<IAtomContainer> molIterator;

    /**
     * Molecules for which manual cuts were recorded, in the same order as the
     * outer lists on {@link FragmenterParameters}.
     */
    private final List<IAtomContainer> manualCutMolecules =
            new ArrayList<IAtomContainer>();

    /**
     * Table row to {@code [molecule index, cut index]}. Rebuilt with the table.
     */
    private final List<int[]> manualCutRowLocation = new ArrayList<int[]>();

    /**
     * Radio selected by the pre-selection logic. Restored after the dialog
     * opens, because the manual-cuts table would otherwise take the initial
     * focus and become the selected option.
     */
    private JRadioButton optionSelectedOnOpen;

    /**
     * Focus on the manual-cuts table selects that option only after the
     * dialog has finished opening.
     */
    private boolean manualCutFocusSelectsRadio;

    private JSplitPane masterPane;

    /**
     * How many default cutting rules are kept in view when the dialog opens.
     */
    private static final int VISIBLE_DEFAULT_RULES = 10;

    /**
     * Upper bound on the custom-rules viewport so a long list cannot squeeze
     * the default-rules pane off the top of the dialog.
     */
    private static final int MAX_VISIBLE_CUSTOM_RULES = 8;
    
    /**
     * The file where we last saved cutting rules different from the default.
     */
    protected File lastUsedCutRulFile = null;
    
    /**
     * The file where we will save next edited list of cutting rules
     */
    private File nextWrittenCutRulFile = null;
    
    /**
     * Default text field height
     */
    protected final int preferredHeight = 
            (int) (new JTextField()).getPreferredSize().getHeight();

    /**
     * Default sizes for mid-long text
     */
    protected final Dimension strFieldSize = new Dimension(200, preferredHeight);
    
    /**
     * User-controlled definition of the linearity limit.
     */
    protected JTextField txtLinearity;
    
    /**
     * Chosen set of rules
     */
    protected List<CuttingRule> chosenOnes;
    
    /**
     * Parameter storage were we store parameters
     */
    protected FragmenterParameters frgParams;

    
//-----------------------------------------------------------------------------
    
    /**
     * Constructor 
     * @throws DENOPTIMException 
     */
    public CuttingRulesSelectionDialog(List<CuttingRule> defaultCuttingRules,
        List<CuttingRule> customCuttingRules, boolean preselectDefault,
        Component refForPlacement, FragmenterParameters settings) 
    {
        this(null, defaultCuttingRules, customCuttingRules, preselectDefault, refForPlacement, settings);
    }
    
//-----------------------------------------------------------------------------
    
    /**
     * Constructor 
     * @throws DENOPTIMException 
     */
    public CuttingRulesSelectionDialog(
            Iterator<IAtomContainer> molIterator,
            List<CuttingRule> defaultCuttingRules,
            List<CuttingRule> customCuttingRules, boolean preselectDefault,
            Component refForPlacement, FragmenterParameters settings) 
    {
        super(refForPlacement);
        this.frgParams = settings;
        this.molIterator = molIterator;
        setTitle("Choose Cutting Rules");

        tmplGrphUse = new JRadioButton("Use template graph.");
        tmplGrphUse.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (tmplGrphUse.isSelected()) {
                    txtTmplGrphSource.setEnabled(true);
                    btnTmplGrphSource.setEnabled(true);
                }
            }
        });
        rdbUseDefault = new JRadioButton("Use default cutting rules.");
        rdbUseCustom = new JRadioButton(
                "Use the following curtomized cutting rules.");

        rdbGroup = new ButtonGroup();
        rdbGroup.add(tmplGrphUse);
        rdbGroup.add(rdbUseDefault);
        rdbGroup.add(rdbUseCustom);
        if (preselectDefault)
        {
            rdbUseDefault.setSelected(true);
        } else {
            rdbUseCustom.setSelected(true);
        }
        optionSelectedOnOpen = rdbUseDefault.isSelected()
                ? rdbUseDefault : rdbUseCustom;

        if (molIterator != null)
        {
            rdbManualCuts = new JRadioButton("Manual definition of cuts.");
            rdbGroup.add(rdbManualCuts);
        }

        lblTmplGrphSource = new JLabel("Graph to be used as fragmentation template:", 
            SwingConstants.LEFT);
        String toolTipTmplGrphSource = "<html>Pathname of a graph file to be used as template.</html>";
        lblTmplGrphSource.setToolTipText(toolTipTmplGrphSource);
        txtTmplGrphSource = new JTextField();
        txtTmplGrphSource.setToolTipText(toolTipTmplGrphSource);
        txtTmplGrphSource.setPreferredSize(strFieldSize);
        txtTmplGrphSource.setEnabled(false);
        btnTmplGrphSource = new JButton("Browse");
        btnTmplGrphSource.setEnabled(false);
        btnTmplGrphSource.addActionListener(new ActionListener() {
        public void actionPerformed(ActionEvent e) {
                GUIFileOpener.pickFileForTxtField(txtTmplGrphSource,
                        btnTmplGrphSource);
            }
        });
        
        defaultRulesTabModel = new DefaultTableModel();
        defaultRulesTabModel.setColumnCount(7);
        String column_names[]= {"<html><b>Rule Name</b></html>", 
                "<html><b>Order of Use</b></html>",
                "<html><b>SMARTS Atom 1</b></html>",
                "<html><b>SMARTS Bond 1-2</b></html>",
                "<html><b>SMARTS Atom 2</b></html>",
                "<html><b>Options</b></html>"};
        defaultRulesTabModel.setColumnIdentifiers(column_names);
        defaultRulesTable = new JTable(defaultRulesTabModel);
        try
        {
            nextWrittenCutRulFile = getTmpFileForCuttingRules();
        } catch (DENOPTIMException e2)
        {
            e2.printStackTrace();
            nextWrittenCutRulFile = new File("edited_cuttingrules");
        }
        defaultRulesTable.setToolTipText("<html>"
                + "Double click to edit any entry. <br>"
                + "Edited lists are saved in '" 
                + nextWrittenCutRulFile.getAbsolutePath() + "'</html>");
        defaultRulesTable.putClientProperty("terminateEditOnFocusLost", 
                Boolean.TRUE);
        defaultRulesTable.addFocusListener(new FocusListener() {

            @Override
            public void focusGained(FocusEvent e)
            {
                rdbUseDefault.setSelected(true);
            }

            @Override
            public void focusLost(FocusEvent e) {}
        });
        for (CuttingRule cr : defaultCuttingRules)
        {
            String[] values = new String[6];
            values[0] = cr.getName();
            values[1] = String.valueOf(cr.getPriority());
            values[2] = cr.getSMARTSAtom0();
            values[3] = cr.getSMARTSBnd();
            values[4] = cr.getSMARTSAtom1();
            StringBuilder sb = new StringBuilder();
            cr.getOptions().stream().forEach(s -> sb.append(" " + s));
            values[5] = sb.toString();
            defaultRulesTabModel.addRow(values);
        }
        int visibleDefaultRows = Math.max(1, Math.min(VISIBLE_DEFAULT_RULES,
                defaultRulesTable.getRowCount()));
        int defaultRulesViewportHeight = defaultRulesTable.getRowHeight()
                * visibleDefaultRows;
        defaultRulesTable.setPreferredScrollableViewportSize(new Dimension(
                640, defaultRulesViewportHeight));
        defaultRulesScrollPane = new JScrollPane(defaultRulesTable);
        defaultRulesTable.getTableHeader().setPreferredSize(
                new Dimension(640, 40));
        int minDefaultRulesHeight = defaultRulesTable.getRowHeight() * 4
                + defaultRulesTable.getTableHeader().getPreferredSize().height;
        defaultRulesScrollPane.setMinimumSize(
                new Dimension(320, minDefaultRulesHeight));
        
        String[] emptyRow = new String[] {
                "double click to edit...","","","","",""};
        
        JButton btnAddDefaultRule = new JButton("Add Rule");
        btnAddDefaultRule.addActionListener(new ActionListener() {

            @Override
            public void actionPerformed(ActionEvent e)
            {
                defaultRulesTabModel.addRow(emptyRow);
            }
        });
        JButton btnRemoveDefaultRule = new JButton("Remove Selected");
        btnRemoveDefaultRule.addActionListener(new ActionListener() {

            @Override
            public void actionPerformed(ActionEvent e)
            {
                if (defaultRulesTable.getRowCount() > 0) 
                {
                    if (defaultRulesTable.getSelectedRowCount() > 0) 
                    {
                        int selectedRowIdxs[] = 
                                defaultRulesTable.getSelectedRows();
                        Arrays.sort(selectedRowIdxs);
                        for (int i=(selectedRowIdxs.length-1); i>-1; i--) 
                        {
                            defaultRulesTabModel.removeRow(
                                    selectedRowIdxs[i]);
                        }
                    }
                }
            }
        });
        JButton btnViewSelectedDefaultRule = new SMARTSVisualizationButton(
                defaultRulesTable, defaultRulesTabModel);
        
        customRulesTabModel = new DefaultTableModel();
        customRulesTabModel.setColumnCount(6);
        customRulesTabModel.setColumnIdentifiers(column_names);
        @SuppressWarnings("serial")
        JTable customRulesTable = new JTable(customRulesTabModel) {
            @Override
            public Dimension getPreferredScrollableViewportSize() {
                int rows = Math.max(1, Math.min(getRowCount(),
                        MAX_VISIBLE_CUSTOM_RULES));
                return new Dimension(super.getPreferredSize().width,
                    getRowHeight() * rows);
            }
        };
        customRulesTable.setToolTipText("<html>"
                + "Double click to edit any entry. <br>"
                + "Edited lists are saved in '" 
                + nextWrittenCutRulFile.getAbsolutePath() + "'</html>");
        customRulesTable.putClientProperty("terminateEditOnFocusLost", 
                Boolean.TRUE);
        customRulesTable.addFocusListener(new FocusListener() {

            @Override
            public void focusGained(FocusEvent e)
            {
                rdbUseCustom.setSelected(true);
            }

            @Override
            public void focusLost(FocusEvent e) {}
        });
        buildCustomRulesTable(customCuttingRules, emptyRow);
        
        JButton btnAddCustomRule = new JButton("Add Rule");
        btnAddCustomRule.addActionListener(new ActionListener() {

            @Override
            public void actionPerformed(ActionEvent e)
            {
                customRulesTabModel.addRow(emptyRow);
            }
        });
        JButton btnRemoveCustomRule = new JButton("Remove Selected");
        btnRemoveCustomRule.addActionListener(new ActionListener() {

            @Override
            public void actionPerformed(ActionEvent e)
            {
                if (customRulesTable.getRowCount() > 0) 
                {
                    if (customRulesTable.getSelectedRowCount() > 0) 
                    {
                        int selectedRowIdxs[] = 
                                customRulesTable.getSelectedRows();
                        Arrays.sort(selectedRowIdxs);
                        for (int i=(selectedRowIdxs.length-1); i>-1; i--) 
                        {
                            customRulesTabModel.removeRow(
                                    selectedRowIdxs[i]);
                        }
                    }
                }
            }
        });
        JButton btnViewSelectedCustomRule = new SMARTSVisualizationButton(
                customRulesTable, customRulesTabModel);
        JButton btnImportRules = new JButton("Import Rules...");
        btnImportRules.addActionListener(new ActionListener() {

            @Override
            public void actionPerformed(ActionEvent e)
            {
                customCuttingRules.clear();
                File cutRulFile = GUIFileOpener.pickFile(btnImportRules);
                if (cutRulFile == null) {
                    return;
                }
                try
                {
                    DenoptimIO.readCuttingRules(cutRulFile, customCuttingRules);
                    lastUsedCutRulFile = cutRulFile;
                } catch (DENOPTIMException e1)
                {
                    JOptionPane.showMessageDialog(btnImportRules,String.format(
                            "<html><body width='%1s'"
                            + "Could not read cutting rules from '" 
                            + cutRulFile.getAbsolutePath() + "'. Hint: "
                            + e1.getMessage() + "</html>", 400),
                            "Error",
                            JOptionPane.ERROR_MESSAGE,
                            UIManager.getIcon("OptionPane.errorIcon"));
                    return;
                }
                buildCustomRulesTable(customCuttingRules, emptyRow);
                rdbUseCustom.setSelected(true);
                pack();
            }
        });
        

        JButton btnSaveRules = new JButton("Save Rules...");
        btnSaveRules.addActionListener(new ActionListener() {

            @Override
            public void actionPerformed(ActionEvent e)
            {
                List<CuttingRule> rules = new ArrayList<CuttingRule>();
                if (customRulesTabModel.getRowCount() > 0) 
                {
                    for (int i=0; i<customRulesTabModel.getRowCount(); i++) 
                    {
                        Vector rowdat = customRulesTabModel.getDataVector()
                                .elementAt(i);
                        try
                        {
                            String optsStr = (String) rowdat.elementAt(5);
                            rules.add(new CuttingRule(
                                (String) rowdat.elementAt(0),
                                (String) rowdat.elementAt(2),
                                (String) rowdat.elementAt(4),
                                (String) rowdat.elementAt(3),
                                Integer.valueOf((String) rowdat.elementAt(1)),
                                new ArrayList<String>(
                                        Arrays.asList(optsStr.split("\\s+")))));
                        } catch (Exception ecr)
                        {
                            JOptionPane.showMessageDialog(btnSaveRules,
                                    String.format("<html><body width='%1s'>"
                                            + "Could not create cutting rule "
                                            + "from these"
                                            + "values: "
                                            + rowdat.elementAt(i)
                                            + ". Hint: " + ecr.getMessage()
                                            + ". Skipping this line!</html>",
                                            400),
                                    "Error",
                                    JOptionPane.PLAIN_MESSAGE,
                                    UIManager.getIcon("OptionPane.errorIcon"));
                            continue;
                        }
                        String name = (String) customRulesTabModel
                                .getValueAt(i, 0);
                        System.out.println("Name: "+name);
                    }
                }
                
                FileAndFormat fileAndFormat = 
                        GUIFileSaver.pickFileForSavingCuttingRules(btnSaveRules);
                if (fileAndFormat == null)
                {
                    return;
                }
                try
                {
                    DenoptimIO.writeCuttingRules(fileAndFormat.file, rules);
                    FileUtils.addToRecentFiles(fileAndFormat.file, 
                            FileFormat.CUTRULE);
                }
                catch (Exception ex)
                {
                    ex.printStackTrace();
                    JOptionPane.showMessageDialog(btnSaveRules,
                            "Could not write to '" + fileAndFormat.file + "'! "
                            + "Hint: "+ex.getMessage(),
                            "Error",
                            JOptionPane.PLAIN_MESSAGE,
                            UIManager.getIcon("OptionPane.errorIcon"));
                    return;
                }
                FileUtils.addToRecentFiles(fileAndFormat.file,
                        fileAndFormat.format);
            }
        });
        
        
        JScrollPane customRulesScrollPane = new JScrollPane(customRulesTable);
        customRulesTable.getTableHeader().setPreferredSize(
                new Dimension(customRulesScrollPane.getWidth(), 40));
        
        tmplGrphPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        tmplGrphPanel.setToolTipText(toolTipTmplGrphSource);
        tmplGrphPanel.add(tmplGrphUse);
        tmplGrphPanel.add(lblTmplGrphSource);
        tmplGrphPanel.add(txtTmplGrphSource);
        tmplGrphPanel.add(btnTmplGrphSource);

        String toolTipManualCutsSource = "<html>Manual definition of cuts.</html>";
        if (rdbManualCuts != null)
        {
            manualCutsTabModel = new DefaultTableModel();
            manualCutsTabModel.setColumnIdentifiers(new String[] {
                    "<html><b>Molecule</b></html>",
                    "<html><b>Atoms A</b></html>",
                    "<html><b>APClass APs on AtomsA</b></html>",
                    "<html><b>Atoms B</b></html>",
                    "<html><b>APClass APs on AtomsB</b></html>"});
            manualCutsTabModel.addRow(new String[] {"", "", "", "", ""});
            manualCutsTable = new JTable(manualCutsTabModel);
            manualCutsTable.setToolTipText(
                    "<html>Double click to edit any entry.</html>");
            manualCutsTable.putClientProperty("terminateEditOnFocusLost",
                    Boolean.TRUE);
            manualCutsTable.addFocusListener(new FocusListener() {

                @Override
                public void focusGained(FocusEvent e)
                {
                    if (manualCutFocusSelectsRadio)
                    {
                        rdbManualCuts.setSelected(true);
                    }
                }

                @Override
                public void focusLost(FocusEvent e) {}
            });
            int manualCutsViewportHeight = manualCutsTable.getRowHeight() * 5;
            manualCutsTable.setPreferredScrollableViewportSize(new Dimension(
                    640, manualCutsViewportHeight));
            JScrollPane manualCutsScrollPane = new JScrollPane(manualCutsTable);
            manualCutsTable.getTableHeader().setPreferredSize(
                    new Dimension(640, 40));
            manualCutsScrollPane.setMinimumSize(new Dimension(320,
                    manualCutsViewportHeight
                            + manualCutsTable.getTableHeader()
                                    .getPreferredSize().height));

            JButton btnAddCuts = new JButton("Add cuts...");
            btnAddCuts.addActionListener(new ActionListener() {
                @Override
                public void actionPerformed(ActionEvent e)
                {
                    addManualCuts(btnAddCuts);
                }
            });
            JButton btnRemoveCuts = new JButton("Remove selected");
            btnRemoveCuts.addActionListener(new ActionListener() {
                @Override
                public void actionPerformed(ActionEvent e)
                {
                    removeSelectedManualCuts();
                }
            });
            JPanel pnlButtonsManualCuts = new JPanel(
                    new FlowLayout(FlowLayout.LEFT));
            pnlButtonsManualCuts.add(btnAddCuts);
            pnlButtonsManualCuts.add(btnRemoveCuts);

            JPanel headerManualBlock = new JPanel(new BorderLayout());
            headerManualBlock.add(rdbManualCuts, BorderLayout.WEST);
            headerManualBlock.add(pnlButtonsManualCuts, BorderLayout.CENTER);

            manualCutsPanel = new JPanel(new BorderLayout());
            manualCutsPanel.setToolTipText(toolTipManualCutsSource);
            manualCutsPanel.add(headerManualBlock, BorderLayout.NORTH);
            manualCutsPanel.add(manualCutsScrollPane, BorderLayout.CENTER);
            appendToCentralPanel(manualCutsPanel);
        }

        // Do it here only to keep the possibility to have manual cuts before
        appendToCentralPanel(tmplGrphPanel);
        
        JPanel pnlButtonsDefaultRules = new JPanel(new FlowLayout(FlowLayout.LEFT));
        pnlButtonsDefaultRules.add(btnAddDefaultRule);
        pnlButtonsDefaultRules.add(btnRemoveDefaultRule);
        pnlButtonsDefaultRules.add(btnViewSelectedDefaultRule);
        
        JPanel headerDefaultBlock = new JPanel(new BorderLayout());
        headerDefaultBlock.add(rdbUseDefault, BorderLayout.WEST);
        headerDefaultBlock.add(pnlButtonsDefaultRules, BorderLayout.CENTER);
        
        defaultRulesPanel = new JPanel(new BorderLayout());
        defaultRulesPanel.add(headerDefaultBlock, BorderLayout.NORTH);
        defaultRulesPanel.add(defaultRulesScrollPane, BorderLayout.CENTER);
        defaultRulesPanel.setMinimumSize(new Dimension(320,
                headerDefaultBlock.getPreferredSize().height
                        + minDefaultRulesHeight));
        
        
        JPanel pnlButtonsCustomRules = new JPanel(new FlowLayout(FlowLayout.LEFT));
        pnlButtonsCustomRules.add(btnAddCustomRule);
        pnlButtonsCustomRules.add(btnRemoveCustomRule);
        pnlButtonsCustomRules.add(btnViewSelectedCustomRule);
        pnlButtonsCustomRules.add(btnImportRules);
        pnlButtonsCustomRules.add(btnSaveRules);

        JPanel headerCustomBlock = new JPanel(new BorderLayout());
        headerCustomBlock.add(rdbUseCustom, BorderLayout.WEST);
        headerCustomBlock.add(pnlButtonsCustomRules, BorderLayout.CENTER);
        
        JPanel customRulesPanel = new JPanel(new BorderLayout());
        customRulesPanel.add(headerCustomBlock, BorderLayout.NORTH);
        customRulesPanel.add(customRulesScrollPane, BorderLayout.CENTER);
        
        
        masterPane = new JSplitPane(JSplitPane.VERTICAL_SPLIT);
        masterPane.setTopComponent(defaultRulesPanel);
        masterPane.setBottomComponent(customRulesPanel);
        masterPane.setResizeWeight(0.0);
        
        // This is a further level of embedding created so that we can add stuff
        // in addition to what is already in the masterPane
        centralPanel.setLayout(new BoxLayout(centralPanel, 
                BoxLayout.Y_AXIS));
        appendToCentralPanel(masterPane);
        
        addToCentralPane(centralPanel);
        
        appendToCentralPanel(new JSeparator());
        
        String toolTipLinearity = String.format("<html><body width='%1s'>"
                + "Defines the max bond angle before considering the bond "
                + "angle close to linear and, thus, adding a "
                + "linearity-breaking dummy atom. Setting a value larger than "
                + "180 prevents addition of any linearity-breaking dummy atom."
                + "</html>", 400);
        JPanel lineLinearity = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JLabel lblLinearity = new JLabel(
                "Non-linearity limit for bond angles (DEG): ");
        lblLinearity.setToolTipText(toolTipLinearity); 
        txtLinearity = new JTextField(GeneralUtils.getEnglishFormattedDecimal(
                "###.#",
                frgParams.getLinearAngleLimit()));
        txtLinearity.setPreferredSize(strFieldSize);
        txtLinearity.setToolTipText(toolTipLinearity);
        lineLinearity.setToolTipText(toolTipLinearity);
        lineLinearity.add(lblLinearity);
        lineLinearity.add(txtLinearity);
        appendToCentralPanel(lineLinearity);
        
        
        btnDone.setText("Start Fragmentation");
        btnDone.setToolTipText(String.format("<html><body width='%1s'>"
                + "Uses the selected rules to produce fragments.</html>",400));
        
        // NB: Assumption: 1 action listener inherited from superclass.
        // We want to remove it because we need to acquire full control over
        // when the modal panel has to be closed.
        btnDone.removeActionListener(btnDone.getActionListeners()[0]);
        btnDone.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) 
            {   
                if (interceptDoneAction())
                {
                    return;
                }

                frgParams.setLinearAngleLimit(
                    Double.parseDouble(txtLinearity.getText()));
                    
                if (tmplGrphUse.isSelected()) 
                {
                    String tmplGrphSource = txtTmplGrphSource.getText();
                    if (tmplGrphSource.isBlank()) {
                        JOptionPane.showMessageDialog(btnDone, 
                            "Please specify a file with graphs to be used as fragmentation templates.", 
                            "Error", 
                            JOptionPane.ERROR_MESSAGE);
                        return;
                    }
                    List<DGraph> tmplGraphs = new ArrayList<DGraph>();
                    try {
                        tmplGraphs = DenoptimIO.readDENOPTIMGraphsFromFile(new File(tmplGrphSource));
                    } catch (Exception e1) {
                        e1.printStackTrace();
                        JOptionPane.showMessageDialog(btnDone, 
                            "Could not read graphs from file '" + tmplGrphSource + "'.", 
                            "Error", 
                            JOptionPane.ERROR_MESSAGE,
                            UIManager.getIcon("OptionPane.errorIcon"));
                        return;
                    }
                    if (tmplGraphs.isEmpty()) {
                        JOptionPane.showMessageDialog(btnDone, 
                            "No graphs found in file '" + tmplGrphSource + "'.", 
                            "Error", 
                            JOptionPane.ERROR_MESSAGE,
                            UIManager.getIcon("OptionPane.errorIcon"));
                        return;
                    }
                    result = new ArrayList<CuttingRule>();
                    frgParams.setFragmentationTmpls(tmplGraphs);
                } else if (rdbManualCuts.isSelected()) {
                    result = new ArrayList<CuttingRule>();
                } else { 
                    DefaultTableModel chosenTab = defaultRulesTabModel;
                    if (rdbUseCustom.isSelected())
                        chosenTab = customRulesTabModel;
                    
                    boolean setOfCuttingRulesHasBeenModified = false;
                        
                    chosenOnes = new ArrayList<CuttingRule>();
                    for (int iRow=0; iRow<chosenTab.getRowCount(); iRow++)
                    {
                        String[] values = new String[5];
                        for (int iCol=0; iCol<5; iCol++)
                        {
                            values[iCol] = chosenTab.getValueAt(iRow,iCol)
                                    .toString().trim();
                        }
                        List<String> opts = new ArrayList<String>();
                        if (!chosenTab.getValueAt(iRow,5).toString().trim().isBlank())
                            opts.addAll(Arrays.asList(chosenTab.getValueAt(iRow,5)
                                        .toString().trim().split("\\s+")));
                        
                        int prioIdx = 0;
                        try {
                            prioIdx = Integer.parseInt(values[1]);
                        } catch (Throwable t)
                        {
                            JOptionPane.showMessageDialog(btnDone,String.format(
                                    "<html><body width='%1s'>"
                                    + "Could not convert string '" + values[1]
                                    + "' into an integer. Ignoring row " + iRow 
                                    + " in table of custom cutting rules.</html>",
                                        400),
                                    "Error",
                                    JOptionPane.ERROR_MESSAGE,
                                    UIManager.getIcon("OptionPane.errorIcon"));
                            continue;
                        }
                        
                        CuttingRule newCuttingRule = new CuttingRule(values[0], 
                                values[2], values[4], values[3], prioIdx, opts);
                        chosenOnes.add(newCuttingRule);
                        
                        // Verify introduction of differences
                        if (!setOfCuttingRulesHasBeenModified)
                        {
                            boolean fromDefault = false;
                            if (defaultCuttingRules.size() > iRow)
                            {
                                fromDefault = defaultCuttingRules.get(iRow).equals(
                                        newCuttingRule);
                            }
                            boolean fromCustom = false;
                            if (customCuttingRules.size() > iRow)
                            {
                                fromCustom = customCuttingRules.get(iRow).equals(
                                        newCuttingRule);
                            }
                            if (!fromDefault && !fromCustom)
                            {
                                setOfCuttingRulesHasBeenModified = true;
                            }
                        }
                    }
                    
                    // Verify shortening of the list of rules (case not covered above)
                    if (chosenOnes.size() != defaultCuttingRules.size()
                            && chosenOnes.size() != customCuttingRules.size())
                    {
                        setOfCuttingRulesHasBeenModified = true;
                    }
                    
                    //Store a copy of the modified/customized rules
                    if (setOfCuttingRulesHasBeenModified)
                    {
                        try
                        {
                            lastUsedCutRulFile = nextWrittenCutRulFile;
                            DenoptimIO.writeCuttingRules(lastUsedCutRulFile, 
                                    chosenOnes);
                            FileUtils.addToRecentFiles(lastUsedCutRulFile, 
                                    FileFormat.CUTRULE);
                        } catch (DENOPTIMException e1)
                        {
                            e1.printStackTrace();
                        }
                    }
                    
                    saveResults();
                }
                close();
            }
        });
        getRootPane().setDefaultButton(btnDone);
        
        this.btnCanc.setToolTipText("Exit without running fragmentation.");

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e)
            {
                showStartOfDefaultRules();
                SwingUtilities.invokeLater(() -> {
                    if (manualCutsTable != null)
                    {
                        manualCutsTable.clearSelection();
                        if (manualCutsTable.isFocusOwner())
                        {
                            btnDone.requestFocusInWindow();
                        }
                    }
                    if (optionSelectedOnOpen != null)
                    {
                        optionSelectedOnOpen.setSelected(true);
                    }
                    manualCutFocusSelectsRadio = true;
                });
            }
        });
    }

//-----------------------------------------------------------------------------

    /**
     * Keeps the dialog on screen and gives the default-rules pane enough
     * height to show the first rules.
     */
    @Override
    public void pack()
    {
        super.pack();
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment()
                .getMaximumWindowBounds();
        int width = Math.min(getWidth(), screen.width);
        int height = Math.min(getHeight(), screen.height);
        setSize(width, height);
        int x = getX();
        int y = getY();
        if (x + width > screen.x + screen.width)
        {
            x = screen.x + screen.width - width;
        }
        if (y + height > screen.y + screen.height)
        {
            y = screen.y + screen.height - height;
        }
        if (x < screen.x)
        {
            x = screen.x;
        }
        if (y < screen.y)
        {
            y = screen.y;
        }
        setLocation(x, y);
    }

//-----------------------------------------------------------------------------

    /**
     * Places the divider so the default-rules pane keeps its explicit height,
     * and scrolls that pane to the first rule.
     */
    private void showStartOfDefaultRules()
    {
        int divider = defaultRulesPanel.getPreferredSize().height;
        int available = masterPane.getHeight() - masterPane.getDividerSize();
        if (available > 0)
        {
            int minTop = defaultRulesPanel.getMinimumSize().height;
            int minBottom = customRulesPanelMinimumHeight();
            if (minTop + minBottom > available)
            {
                divider = Math.max(0, available - minBottom);
            } else {
                divider = Math.min(divider, available - minBottom);
                divider = Math.max(divider, minTop);
            }
        }
        masterPane.setDividerLocation(divider);
        SwingUtilities.invokeLater(() -> {
            defaultRulesScrollPane.getViewport().setViewPosition(new Point(0, 0));
            if (defaultRulesTable.getRowCount() > 0)
            {
                defaultRulesTable.scrollRectToVisible(
                        defaultRulesTable.getCellRect(0, 0, true));
            }
        });
    }

//-----------------------------------------------------------------------------

    private int customRulesPanelMinimumHeight()
    {
        if (masterPane.getBottomComponent() == null)
        {
            return 0;
        }
        return masterPane.getBottomComponent().getMinimumSize().height;
    }
    
//-----------------------------------------------------------------------------

    /**
     * Hook for subclasses that add further mutually exclusive choices.
     * Called when the user confirms the dialog, before template-graph or
     * cutting-rule handling.
     * @return {@code true} when the subclass has dealt with the confirmation.
     * The dialog is then left as the subclass left it, and is not closed here.
     */
    protected boolean interceptDoneAction()
    {
        return false;
    }

//-----------------------------------------------------------------------------

    protected void saveResults()
    {
        result = chosenOnes;
        if (lastUsedCutRulFile!=null)
        {
            frgParams.setCuttingRulesFilePathname(
                lastUsedCutRulFile.getAbsolutePath());
        }
        frgParams.setCuttingRules(chosenOnes);
        frgParams.setLinearAngleLimit(
                Double.parseDouble(txtLinearity.getText()));
    }

//-----------------------------------------------------------------------------

    /**
     * Opens the bond-selection dialog for every molecule and appends that
     * molecule's cuts as one outer-list entry on the settings.
     * The molecule iterator is left at its start.
     */
    private void addManualCuts(JComponent parent)
    {
        if (molIterator == null || !molIterator.hasNext())
        {
            JOptionPane.showMessageDialog(parent,
                    "No molecule is available to define cuts on.",
                    "Error",
                    JOptionPane.ERROR_MESSAGE,
                    UIManager.getIcon("OptionPane.errorIcon"));
            return;
        }
        List<IAtomContainer> molecules = new ArrayList<IAtomContainer>();
        while (molIterator.hasNext())
        {
            molecules.add(molIterator.next());
        }
        try
        {
            List<List<List<List<IAtom>>>> storedPairs = manualCutPairs();
            List<List<List<APClass>>> storedClasses = manualCutClasses();
            for (IAtomContainer molecule : molecules)
            {
                manualCutMolecules.add(molecule);
                List<List<List<IAtom>>> moleculePairs =
                        new ArrayList<List<List<IAtom>>>();
                List<List<APClass>> moleculeClasses =
                        new ArrayList<List<APClass>>();
                Fragment viewedStructure = null;
                try
                {
                    viewedStructure = new Fragment(molecule, BBType.FRAGMENT);
                } catch (DENOPTIMException e)
                {
                    JOptionPane.showMessageDialog(parent, String.format(
                            "<html><body width='%1s'>Could not prepare a molecule "
                            + "for selecting cuts. Hint: " + e.getMessage()
                            + "</html>", 400),
                            "Error",
                            JOptionPane.ERROR_MESSAGE,
                            UIManager.getIcon("OptionPane.errorIcon"));
                }
                if (viewedStructure != null)
                {
                    boolean goon = true;
                    while (goon)
                    {
                        List<List<List<IAtom>>> newPairs =
                                new ArrayList<List<List<IAtom>>>();
                        List<List<APClass>> newClasses =
                                new ArrayList<List<APClass>>();
                        GUIVertexInspector.dialogToDefineBondsToCut(parent,
                                viewedStructure, newPairs, newClasses);
                        if (newPairs.isEmpty()
                                || newClasses.size() != newPairs.size())
                        {
                            goon = false;
                            continue;
                        }
                        IAtomContainer viewed =
                                viewedStructure.getIAtomContainer();
                        for (int i = 0; i < newPairs.size(); i++)
                        {
                            List<List<IAtom>> mappedPair =
                                    new ArrayList<List<IAtom>>();
                            for (List<IAtom> side : newPairs.get(i))
                            {
                                List<IAtom> mappedSide = new ArrayList<IAtom>();
                                for (IAtom atom : side)
                                {
                                    int index = viewed.indexOf(atom);
                                    mappedSide.add(index < 0 ? atom
                                            : molecule.getAtom(index));
                                }
                                mappedPair.add(mappedSide);
                            }
                            moleculePairs.add(mappedPair);
                            moleculeClasses.add(newClasses.get(i));
                        }
                    }
                }
                storedPairs.add(moleculePairs);
                storedClasses.add(moleculeClasses);
            }
            rdbManualCuts.setSelected(true);
            refreshManualCutsTable();
        }
        finally
        {
            molIterator = molecules.iterator();
        }
    }

//-----------------------------------------------------------------------------

    /**
     * Drops the selected table rows and the cuts stored at those positions.
     * The outer list keeps one entry per molecule.
     */
    private void removeSelectedManualCuts()
    {
        if (manualCutsTable == null
                || manualCutsTable.getSelectedRowCount() == 0)
        {
            return;
        }
        int[] selectedRows = manualCutsTable.getSelectedRows();
        Arrays.sort(selectedRows);
        List<List<List<List<IAtom>>>> storedPairs =
                frgParams.getSelectedConnections();
        List<List<List<APClass>>> storedClasses =
                frgParams.getSelectedConnectionsAPClasses();
        for (int i = selectedRows.length - 1; i >= 0; i--)
        {
            int row = selectedRows[i];
            if (row < 0 || row >= manualCutRowLocation.size())
            {
                continue;
            }
            int moleculeIndex = manualCutRowLocation.get(row)[0];
            int cutIndex = manualCutRowLocation.get(row)[1];
            if (storedPairs != null && moleculeIndex < storedPairs.size()
                    && cutIndex < storedPairs.get(moleculeIndex).size())
            {
                storedPairs.get(moleculeIndex).remove(cutIndex);
            }
            if (storedClasses != null && moleculeIndex < storedClasses.size()
                    && cutIndex < storedClasses.get(moleculeIndex).size())
            {
                storedClasses.get(moleculeIndex).remove(cutIndex);
            }
        }
        rdbManualCuts.setSelected(true);
        refreshManualCutsTable();
    }

//-----------------------------------------------------------------------------

    private List<List<List<List<IAtom>>>> manualCutPairs()
    {
        List<List<List<List<IAtom>>>> pairs = frgParams.getSelectedConnections();
        if (pairs == null)
        {
            pairs = new ArrayList<List<List<List<IAtom>>>>();
            frgParams.setSelectedConnections(pairs);
        }
        return pairs;
    }

//-----------------------------------------------------------------------------

    private List<List<List<APClass>>> manualCutClasses()
    {
        List<List<List<APClass>>> classes =
                frgParams.getSelectedConnectionsAPClasses();
        if (classes == null)
        {
            classes = new ArrayList<List<List<APClass>>>();
            frgParams.setSelectedConnectionsAPClasses(classes);
        }
        return classes;
    }

//-----------------------------------------------------------------------------

    /**
     * Rebuilds the manual-cuts table from the cuts stored in the settings.
     * Atom columns show atom indexes. An empty settings list leaves one blank
     * row.
     */
    private void refreshManualCutsTable()
    {
        if (manualCutsTabModel == null)
        {
            return;
        }
        while (manualCutsTabModel.getRowCount() > 0)
        {
            manualCutsTabModel.removeRow(0);
        }
        manualCutRowLocation.clear();
        List<List<List<List<IAtom>>>> pairs = frgParams.getSelectedConnections();
        List<List<List<APClass>>> classes =
                frgParams.getSelectedConnectionsAPClasses();
        boolean anyCut = false;
        if (pairs != null)
        {
            for (int moleculeIndex = 0; moleculeIndex < pairs.size();
                    moleculeIndex++)
            {
                List<List<List<IAtom>>> moleculePairs = pairs.get(moleculeIndex);
                if (moleculePairs == null)
                {
                    continue;
                }
                IAtomContainer molecule = moleculeIndex < manualCutMolecules.size()
                        ? manualCutMolecules.get(moleculeIndex) : null;
                List<List<APClass>> moleculeClasses = null;
                if (classes != null && moleculeIndex < classes.size())
                {
                    moleculeClasses = classes.get(moleculeIndex);
                }
                for (int cutIndex = 0; cutIndex < moleculePairs.size();
                        cutIndex++)
                {
                    List<List<IAtom>> pair = moleculePairs.get(cutIndex);
                    String atomsA = "";
                    String atomsB = "";
                    if (pair != null && pair.size() > 0)
                    {
                        atomsA = formatAtomIndexes(molecule, pair.get(0));
                    }
                    if (pair != null && pair.size() > 1)
                    {
                        atomsB = formatAtomIndexes(molecule, pair.get(1));
                    }
                    String classA = "";
                    String classB = "";
                    if (moleculeClasses != null && cutIndex < moleculeClasses.size()
                            && moleculeClasses.get(cutIndex) != null)
                    {
                        List<APClass> cutClasses = moleculeClasses.get(cutIndex);
                        if (!cutClasses.isEmpty() && cutClasses.get(0) != null)
                        {
                            classA = cutClasses.get(0).toString();
                        }
                        if (cutClasses.size() > 1 && cutClasses.get(1) != null)
                        {
                            classB = cutClasses.get(1).toString();
                        }
                    }
                    manualCutsTabModel.addRow(new String[] {
                            String.valueOf(moleculeIndex), atomsA, classA,
                            atomsB, classB});
                    manualCutRowLocation.add(
                            new int[] {moleculeIndex, cutIndex});
                    anyCut = true;
                }
            }
        }
        if (!anyCut)
        {
            manualCutsTabModel.addRow(new String[] {"", "", "", "", ""});
        }
    }

//-----------------------------------------------------------------------------

    private String formatAtomIndexes(IAtomContainer molecule, List<IAtom> atoms)
    {
        if (atoms == null || atoms.isEmpty() || molecule == null)
        {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < atoms.size(); i++)
        {
            if (i > 0)
            {
                sb.append(", ");
            }
            sb.append(molecule.indexOf(atoms.get(i)));
        }
        return sb.toString();
    }

//-----------------------------------------------------------------------------

    protected void appendToCentralPanel(JComponent panel)
    {
        panel.setAlignmentX(Component.CENTER_ALIGNMENT);
        centralPanel.add(panel); 
    }

//-----------------------------------------------------------------------------
    
    /**
     * A button that opens a modal dialog displaying the PNGs with a visual
     * representation of SMARTS queries that are selected in the table given
     * upon construction.
     */
    @SuppressWarnings("serial")
    private class SMARTSVisualizationButton extends JButton
    {
        /**
         * A reference to this very instance. Only needed to place child dialogs.
         */
        private Component refToThis;
        
        private String templateURL = "https://smarts.plus/smartsview/"
                + "download_rest?smarts="
                + "SMARTS;"
                + "filetype=svg;"
                + "vmode=0;"
                + "textdesc=1;"
                + "depsymbols=1;"
                + "smartsheading=0"; //makes text size too small for long SMARTS
        
        public SMARTSVisualizationButton(JTable table, 
                DefaultTableModel tabModel)
        {
            super("Visualize Selected...");
            refToThis = this;
            addActionListener(new ActionListener() {

                @Override
                public void actionPerformed(ActionEvent e)
                {
                    if (table.getRowCount()==0 
                            || table.getSelectedRowCount()==0) 
                    {
                        JOptionPane.showMessageDialog(refToThis, 
                                "No SMARTS selected.", 
                                "Visualization of SMARTS", 
                                JOptionPane.PLAIN_MESSAGE);
                        return;
                    }
                    
                    JPanel masterPanel = new JPanel();
                    masterPanel.setLayout(new BoxLayout(masterPanel, 
                            BoxLayout.PAGE_AXIS));

                    int selectedRowIdxs[] = table.getSelectedRows();
                    Arrays.sort(selectedRowIdxs);
                    for (int i=0; i<selectedRowIdxs.length; i++) 
                    {
                        String smarts = tabModel.getValueAt(
                                        selectedRowIdxs[i],2).toString()
                                + tabModel.getValueAt(
                                        selectedRowIdxs[i],3).toString()
                                + tabModel.getValueAt(
                                        selectedRowIdxs[i],4).toString();

                        smarts = escapeCharactersForSMARTSViewer(smarts);
                        String url = templateURL.replace("SMARTS", smarts);

                        JPanel header = new JPanel(new FlowLayout(FlowLayout.LEFT));
                        header.add(new JLabel(tabModel.getValueAt(
                                selectedRowIdxs[i],0).toString() + " - "));
                        
                        JLabel link = new JLabel("Download SVG");
                        link.setForeground(Color.BLUE.darker());
                        link.setCursor(Cursor.getPredefinedCursor(
                                Cursor.HAND_CURSOR));
                        link.addMouseListener(new MouseAdapter() {
                            
                            @Override
                            public void mouseClicked(MouseEvent e) {
                                try {
                                    Desktop.getDesktop().browse(new URI(url));
                                } catch (IOException | URISyntaxException e1) {
                                    e1.printStackTrace();
                                }
                            }
                        });
                        header.add(link);
                        
                        // This is a trick to set the minimal size of the frame
                        header.add(new JLabel("                             "
                                + "                                         "));
                        
                        masterPanel.add(header);
                        
                        MyJSVGCanvas svgCanvas = new MyJSVGCanvas();
                        svgCanvas.setURI(url);
                        masterPanel.add(svgCanvas);
                    }
                    GUIModalDialog dialog = new GUIModalDialog(refToThis,true);
                    dialog.addToCentralPane(masterPanel);
                    dialog.btnCanc.setVisible(false);
                    dialog.btnExtra.setText("?");
                    dialog.btnExtra.addActionListener(new ActionListener() {

                        @Override
                        public void actionPerformed(ActionEvent e)
                        {
                            JOptionPane.showMessageDialog(dialog.btnExtra, 
                                    String.format("<html><body width='%1s'>"
                    + "<p>Visual representations of SMARTS are depicted by the "
                    + "SMARTSview service offered "
                    + "by the ZBH - Center for Bioinformatics of the "
                    + "University of Hamburg (visit https://smarts.plus/).</p>"
                    + "<br><ul>"
                    + "<li>Use the 'Download SVG' button to download the "
                    + "figure.</li>"
                    + "<li>Pan the image in any direction by dragging the mouse "
                    + "(left button).</li>"
                    + "<li>Zoom in/out by holding the SHIFT key while dragging "
                    + "down-/up-wards.</li></ul></html>", 400), 
                                    "Visualization of SMARTS - Instructions", 
                                    JOptionPane.PLAIN_MESSAGE);
                            return;
                        }
                    });
                    dialog.showDialog();
                }
            });
        }
    }
    
//-----------------------------------------------------------------------------
    
    /**
     * Special canvas that overrides the set interpretation of mouse+key input
     * to achieve a simplified zoom/pan capability using only BUTTON1 and
     * SHIFT or CTRL keys.
     */
    private class MyJSVGCanvas extends JSVGCanvas
    {
        /**
         * Version ID
         */
        private static final long serialVersionUID = 1L;

        public MyJSVGCanvas()
        {
            super();
            
            // To change the interaction modes. First, disable the defaults
            setEnableZoomInteractor(false);
            setEnableImageZoomInteractor(false);
            setEnablePanInteractor(false);
            setEnableRotateInteractor(false);
            setEnableResetTransformInteractor(false);
            
            // Override the  disabled default interactors that are still saved 
            // as fields.
            
            // Then, we add our own interpreters of the mouse+key input
            
            /**
             * Excluded because it does only zoom-in, no zoom-out.
             */
            zoomInteractor = null;
            
            /**
             * Zoom view in/out as a response to SHIFT+BUTTON1 drag down/up
             */
            imageZoomInteractor = new AbstractImageZoomInteractor() {
                public boolean startInteraction(InputEvent ie) {
                    int mods = ie.getModifiersEx();
                    return
                            ie.getID() == MouseEvent.MOUSE_PRESSED &&
                            (mods & InputEvent.BUTTON1_DOWN_MASK) != 0 &&
                            (mods & InputEvent.SHIFT_DOWN_MASK) != 0;
                }
            };
            
            /**
             * Pan view with BUTTON1 drag
             */
            panInteractor = new AbstractPanInteractor() {
                public boolean startInteraction(InputEvent ie) {
                    int mods = ie.getModifiersEx();
                    return
                        ie.getID() == MouseEvent.MOUSE_PRESSED &&
                        (mods & InputEvent.BUTTON1_DOWN_MASK) != 0;
                }
                
                /**
                 * Prevents the action from being interrupted when mouse exits 
                 * the component.
                 */
                @Override
                public void mouseExited(MouseEvent e) {}
            };

            /**
             * No reason to allow rotation of imae containing text.
             */
            rotateInteractor = null;
            
            /**
             * Reset view with CTRL+BUTTON1
             */
            resetTransformInteractor = new AbstractResetTransformInteractor() {
                public boolean startInteraction(InputEvent ie) {
                    int mods = ie.getModifiersEx();
                    return
                        ie.getID() == MouseEvent.MOUSE_PRESSED &&
                        (mods & InputEvent.CTRL_DOWN_MASK) != 0;
                }
            };
            // Finally, enable the desired interactors. It is crucial to do this
            // in the right order because the interactors are added to a List
            // that retains the order and the events are interpreted so that
            // the first interactor that returns true from startInteraction
            // does the action, the others are not tested. Therefore, pan
            // interactor, which has the less restrictive mask, must go last.
            setEnableImageZoomInteractor(true);
            setEnableResetTransformInteractor(true);
            setEnablePanInteractor(true);
        }
    }
    
//-----------------------------------------------------------------------------
    
    /**
     * Escaping some characters as explained in 
     * <a href="https://smarts.plus/rest">https://smarts.plus/rest</a>.
     */
    private String escapeCharactersForSMARTSViewer(String smarts)
    {
        String escapedSmarts = smarts;
        escapedSmarts = escapedSmarts.replaceAll("%", "%25");
        escapedSmarts = escapedSmarts.replaceAll("&", "%26");
        escapedSmarts = escapedSmarts.replaceAll("\\+", "%2B");
        escapedSmarts = escapedSmarts.replaceAll("#", "%23");
        escapedSmarts = escapedSmarts.replaceAll(";", "%3B");
        
        return escapedSmarts;
    }

//-----------------------------------------------------------------------------
    
    private void buildCustomRulesTable(List<CuttingRule> customCuttingRules,
            String[] emptyRow)
    {
        for (int iRow=(customRulesTabModel.getRowCount()-1); iRow>-1; iRow--)
        {
            customRulesTabModel.removeRow(iRow);
        }
        if (customCuttingRules.size()==0)
        {
            customRulesTabModel.addRow(emptyRow);
        } else {
            for (CuttingRule cr : customCuttingRules)
            {
                String[] values = new String[6];
                values[0] = cr.getName();
                values[1] = String.valueOf(cr.getPriority());
                values[2] = cr.getSMARTSAtom0();
                values[3] = cr.getSMARTSBnd();
                values[4] = cr.getSMARTSAtom1();
                StringBuilder sb = new StringBuilder();
                cr.getOptions().stream().forEach(s -> sb.append(" " + s));
                values[5] = sb.toString();
                customRulesTabModel.addRow(values);
            }
        }
    }
    
//-----------------------------------------------------------------------------
    
    private File getTmpFileForCuttingRules() throws DENOPTIMException
    {
        File parent = new File(GUIPreferences.tmpSpace);
        return FileUtils.getAvailableFileName(parent, "cuttingRules");
    }
	
//-----------------------------------------------------------------------------

}