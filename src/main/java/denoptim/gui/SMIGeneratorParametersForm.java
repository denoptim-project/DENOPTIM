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

package denoptim.gui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JSeparator;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

import denoptim.molecularmodeling.SmilesTo3DConverter;
import denoptim.programs.RunTimeParameters;


/**
 * Form collecting the SMILES generator settings of a genetic algorithm run.
 */

public class SMIGeneratorParametersForm extends ParametersForm
{
    /**
     * Version
     */
    private static final long serialVersionUID = 1L;

    private static final String DEFAULT_DE_NOVO_SERVER = "127.0.0.1:5973";
    private static final String DEFAULT_GROWTH_SERVER = "127.0.0.1:5974";
    private static final String DEFAULT_LINKERS_SERVER = "127.0.0.1:5975";

    /**
     * Map connecting the parameter keyword and the field containing its value.
     */
    private Map<String,Object> mapKeyFieldToValueField;

    /**
     * Keywords stored as yes/no radio buttons rather than bare flags.
     */
    private Set<String> yesNoKeys;

    private JPanel block;
    private JPanel localBlock1;
    private JPanel localBlock2;

    private JRadioButton rdbSrcOrNew;
    private JTextField txtSource;

    private final String keyUseConstruction = "GA-UseSMIGeneratorForConstruction";
    private JRadioButton rdbUseConstruction;

    private final String keyDeNovoServer = "GA-SMIGeneratorDeNovoServer";
    private JTextField txtDeNovoServer;

    private final String keyDeNovoConfig = "GA-SMIGeneratorDeNovoConfigFile";
    private JTextField txtDeNovoConfig;

    private final String keyUseGrowth = "GA-UseSMIGeneratorForGrowth";
    private JRadioButton rdbUseGrowth;

    private final String keyGrowthServer = "GA-SMIGeneratorGrowthServer";
    private JTextField txtGrowthServer;

    private final String keyGrowthConfig = "GA-SMIGeneratorGrowthConfigFile";
    private JTextField txtGrowthConfig;

    private final String keyUseLinkers = "GA-UseSMIGeneratorForLinkers";
    private JRadioButton rdbUseLinkers;

    private final String keyLinkersServer = "GA-SMIGeneratorLinkersServer";
    private JTextField txtLinkersServer;

    private final String keyLinkersConfig = "GA-SMIGeneratorLinkersConfigFile";
    private JTextField txtLinkersConfig;

    private final String keySmilesTo3D = "GA-SMIGeneratorSmilesTo3D";
    private JRadioButton rdbSmilesTo3D;

    private final String keySmilesTo3DEngine = "GA-SMIGeneratorSmilesTo3DEngine";
    private JComboBox<String> cmbSmilesTo3DEngine;

    private final String keyRecordRequests = "GA-RecordSMIGeneratorRequestsToFile";
    private JTextField txtRecordRequests;

    private final String NL = System.getProperty("line.separator");

//------------------------------------------------------------------------------

    /**
     * @param d size offered by the enclosing panel. Kept for the same
     * constructor shape as {@link GAParametersForm}.
     */
    public SMIGeneratorParametersForm(Dimension d)
    {
        mapKeyFieldToValueField = new HashMap<String,Object>();
        yesNoKeys = new HashSet<String>();

        this.setLayout(new BorderLayout());

        block = new JPanel();
        JScrollPane scrollablePane = new JScrollPane(block);
        block.setLayout(new BoxLayout(block, SwingConstants.VERTICAL));

        localBlock1 = new JPanel();
        localBlock1.setVisible(false);
        localBlock1.setLayout(new BoxLayout(localBlock1,
                SwingConstants.VERTICAL));

        localBlock2 = new JPanel();
        localBlock2.setVisible(true);
        localBlock2.setLayout(new BoxLayout(localBlock2,
                SwingConstants.VERTICAL));

        String toolTipSrcOrNew = "Tick here to use settings from file.";
        JPanel lineSrcOrNew = new JPanel(new FlowLayout(FlowLayout.LEFT));
        rdbSrcOrNew = new JRadioButton("Use parameters from existing file");
        rdbSrcOrNew.setToolTipText(toolTipSrcOrNew);
        rdbSrcOrNew.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                localBlock1.setVisible(rdbSrcOrNew.isSelected());
                localBlock2.setVisible(!rdbSrcOrNew.isSelected());
            }
        });
        lineSrcOrNew.add(rdbSrcOrNew);
        block.add(lineSrcOrNew);
        block.add(localBlock1);
        block.add(localBlock2);

        String toolTipSource = "<html>Pathname of a DENOPTIM parameter file "
                + "with SMILES generator settings.</html>";
        JPanel lineSource = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JLabel lblSource = new JLabel("Use parameters from file:",
                SwingConstants.LEFT);
        lblSource.setToolTipText(toolTipSource);
        txtSource = new JTextField();
        txtSource.setToolTipText(toolTipSource);
        txtSource.setPreferredSize(fileFieldSize);
        JButton btnSource = new JButton("Browse");
        btnSource.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                GUIFileOpener.pickFileForTxtField(txtSource, btnSource);
            }
        });
        JButton btnLoadSource = new JButton("Load...");
        btnLoadSource.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                try
                {
                    importParametersFromDenoptimParamsFile(txtSource.getText());
                }
                catch (Exception e1)
                {
                    String message = e1.getMessage();
                    if (message == null || message.equals(""))
                    {
                        e1.printStackTrace();
                        message = "<html>Exception occurred while importing "
                                + "parameters.<br>Please, report this to the "
                                + "DENOPTIM team.</html>";
                    }
                    JOptionPane.showMessageDialog(btnLoadSource,
                            message,
                            "Error",
                            JOptionPane.ERROR_MESSAGE,
                            UIManager.getIcon("OptionPane.errorIcon"));
                }
            }
        });
        lineSource.add(lblSource);
        lineSource.add(txtSource);
        lineSource.add(btnSource);
        lineSource.add(btnLoadSource);
        localBlock1.add(lineSource);

        addSectionTitle(localBlock2, "Construction:");
        rdbUseConstruction = addYesNo(localBlock2, keyUseConstruction,
                "Use SMILES generator for construction",
                "<html>Use <code>true</code> to build the initial population "
                + "with the SMILES generator de novo engine.</html>");
        txtDeNovoServer = addText(localBlock2, keyDeNovoServer,
                "Server:",
                "SMILES generator server for de novo construction, as hostname:port.",
                DEFAULT_DE_NOVO_SERVER, false);
        txtDeNovoConfig = addText(localBlock2, keyDeNovoConfig,
                "Configuration file:",
                "<html>Optional JSON file. <code>request.template</code> is copied "
                + "into each de novo request. <code>request.form</code> maps "
                + "<code>rnd_seed</code>, <code>response_size</code>, and "
                + "<code>inputs</code> to JSON Pointers in that request. "
                + "<code>warheads</code> is the format of one linker input. "
                + "<code>response.form</code> maps <code>scaffold</code> and "
                + "<code>warheads</code> to JSON Pointers in each returned "
                + "molecule.</html>",
                "", true);

        localBlock2.add(new JSeparator());
        addSectionTitle(localBlock2, "Growth:");
        rdbUseGrowth = addYesNo(localBlock2, keyUseGrowth,
                "Use SMILES generator for growth",
                "<html>Use <code>true</code> to extend graphs with the "
                + "SMILES generator growth engine.</html>");
        txtGrowthServer = addText(localBlock2, keyGrowthServer,
                "Server:",
                "SMILES generator server for graph growth, as hostname:port.",
                DEFAULT_GROWTH_SERVER, false);
        txtGrowthConfig = addText(localBlock2, keyGrowthConfig,
                "Configuration file:",
                "<html>Optional JSON file. <code>request.template</code> is copied "
                + "into each growth request. <code>request.form</code> maps "
                + "<code>rnd_seed</code>, <code>response_size</code>, and "
                + "<code>inputs</code> to JSON Pointers in that request. "
                + "<code>warheads</code> is the format of one linker input. "
                + "<code>response.form</code> maps <code>scaffold</code> and "
                + "<code>warheads</code> to JSON Pointers in each returned "
                + "molecule.</html>",
                "", true);

        localBlock2.add(new JSeparator());
        addSectionTitle(localBlock2, "Linkers:");
        rdbUseLinkers = addYesNo(localBlock2, keyUseLinkers,
                "Use SMILES generator for linkers",
                "<html>Use <code>true</code> to replace linkers with the "
                + "SMILES generator linker engine.</html>");
        txtLinkersServer = addText(localBlock2, keyLinkersServer,
                "Server:",
                "SMILES generator server for linker substitution, as hostname:port.",
                DEFAULT_LINKERS_SERVER, false);
        txtLinkersConfig = addText(localBlock2, keyLinkersConfig,
                "Configuration file:",
                "<html>Optional JSON file. <code>request.template</code> is copied "
                + "into each linker request. <code>request.form</code> maps "
                + "<code>rnd_seed</code>, <code>response_size</code>, and "
                + "<code>inputs</code> to JSON Pointers in that request. "
                + "<code>warheads</code> is the format of one linker input. "
                + "<code>response.form</code> maps <code>scaffold</code> and "
                + "<code>warheads</code> to JSON Pointers in each returned "
                + "molecule.</html>",
                "", true);

        ChangeListener useSwitchListener = new ChangeListener() {
            public void stateChanged(ChangeEvent e) {
                adaptVisibility();
            }
        };
        rdbUseConstruction.addChangeListener(useSwitchListener);
        rdbUseGrowth.addChangeListener(useSwitchListener);
        rdbUseLinkers.addChangeListener(useSwitchListener);

        localBlock2.add(new JSeparator());
        addSectionTitle(localBlock2, "SMILES to 3D");
        rdbSmilesTo3D = addYesNo(localBlock2, keySmilesTo3D,
                "Convert SMILES generator SMILES to 3D",
                "<html>Use <code>true</code> to convert each SMILES generator SMILES "
                + "into a 3D model before fragmentation.</html>");
        cmbSmilesTo3DEngine = addEngineChoice(localBlock2);
        rdbSmilesTo3D.addChangeListener(useSwitchListener);
        adaptVisibility();

        localBlock2.add(new JSeparator());
        txtRecordRequests = addText(localBlock2, keyRecordRequests,
                "Record requests to file:",
                "<html>Pathname where requests sent to the SMILES generator server "
                + "are recorded. Leave empty to write no such file.</html>",
                "", true);

        localBlock2.add(super.getPanelForUnformattedInput());
        this.add(scrollablePane);
    }

//------------------------------------------------------------------------------

    private void addSectionTitle(JPanel parent, String title)
    {
        JPanel line = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JLabel label = new JLabel(title, SwingConstants.LEFT);
        line.add(label);
        parent.add(line);
    }

//------------------------------------------------------------------------------

    private JRadioButton addYesNo(JPanel parent, String key, String label,
            String toolTip)
    {
        JPanel line = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JRadioButton button = new JRadioButton(label);
        button.setToolTipText(toolTip);
        button.setSelected(false);
        button.addChangeListener(rdbFieldChange);
        mapKeyFieldToValueField.put(key.toUpperCase(), button);
        yesNoKeys.add(key.toUpperCase());
        line.add(button);
        parent.add(line);
        return button;
    }

//------------------------------------------------------------------------------

    private JTextField addText(JPanel parent, String key, String label,
            String toolTip, String initialValue, boolean browseForFile)
    {
        JPanel line = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JLabel lbl = new JLabel(label, SwingConstants.LEFT);
        lbl.setPreferredSize(fileLabelSize);
        lbl.setToolTipText(toolTip);
        JTextField field = new JTextField();
        field.setToolTipText(toolTip);
        field.setText(initialValue);
        field.setPreferredSize(browseForFile ? fileFieldSize
                : new Dimension(180, preferredHeight));
        field.getDocument().addDocumentListener(fieldListener);
        mapKeyFieldToValueField.put(key.toUpperCase(), field);
        line.add(lbl);
        line.add(field);
        if (browseForFile)
        {
            JButton browse = new JButton("Browse");
            browse.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    GUIFileOpener.pickFileForTxtField(field, browse);
                }
            });
            line.add(browse);
        }
        parent.add(line);
        return field;
    }

//------------------------------------------------------------------------------

    private JComboBox<String> addEngineChoice(JPanel parent)
    {
        String toolTip = "<html>Engine used when SMILES-to-3D conversion is "
                + "enabled. <code>CACTVS</code> calls the NCI Chemical "
                + "Identifier Resolver and needs a network connection.</html>";
        JPanel line = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JLabel lbl = new JLabel("SMILES-to-3D engine:", SwingConstants.LEFT);
        lbl.setPreferredSize(fileLabelSize);
        lbl.setToolTipText(toolTip);
        JComboBox<String> combo = new JComboBox<String>(new String[] {
                SmilesTo3DConverter.Engine.RDKIT.name(),
                SmilesTo3DConverter.Engine.CDK.name(),
                SmilesTo3DConverter.Engine.CACTVS.name()});
        combo.setToolTipText(toolTip);
        combo.setSelectedItem(SmilesTo3DConverter.Engine.RDKIT.name());
        combo.addActionListener(cmbFieldChange);
        mapKeyFieldToValueField.put(keySmilesTo3DEngine.toUpperCase(), combo);
        line.add(lbl);
        line.add(combo);
        parent.add(line);
        return combo;
    }

//------------------------------------------------------------------------------

    @Override
    protected void adaptVisibility()
    {
        setRowEnabled(txtDeNovoServer, rdbUseConstruction.isSelected());
        setRowEnabled(txtDeNovoConfig, rdbUseConstruction.isSelected());
        setRowEnabled(txtGrowthServer, rdbUseGrowth.isSelected());
        setRowEnabled(txtGrowthConfig, rdbUseGrowth.isSelected());
        setRowEnabled(txtLinkersServer, rdbUseLinkers.isSelected());
        setRowEnabled(txtLinkersConfig, rdbUseLinkers.isSelected());
        setRowEnabled(cmbSmilesTo3DEngine, rdbSmilesTo3D.isSelected());
    }

//------------------------------------------------------------------------------

    /**
     * Enables or disables a field together with the other controls on the
     * same row.
     */
    private void setRowEnabled(JComponent field, boolean enabled)
    {
        Container row = field.getParent();
        if (row == null)
        {
            field.setEnabled(enabled);
            return;
        }
        for (Component child : row.getComponents())
        {
            child.setEnabled(enabled);
        }
    }

//------------------------------------------------------------------------------

    @Override
    protected void preliminatyTasksUponImportingParams()
    {
        rdbUseConstruction.setSelected(false);
        rdbUseGrowth.setSelected(false);
        rdbUseLinkers.setSelected(false);
        rdbSmilesTo3D.setSelected(false);
        txtDeNovoServer.setText(DEFAULT_DE_NOVO_SERVER);
        txtGrowthServer.setText(DEFAULT_GROWTH_SERVER);
        txtLinkersServer.setText(DEFAULT_LINKERS_SERVER);
        txtDeNovoConfig.setText("");
        txtGrowthConfig.setText("");
        txtLinkersConfig.setText("");
        txtRecordRequests.setText("");
        cmbSmilesTo3DEngine.setSelectedItem(
                SmilesTo3DConverter.Engine.RDKIT.name());
        clearUnformattedTxtArea();
    }

//------------------------------------------------------------------------------

    @SuppressWarnings("unchecked")
    @Override
    public void importSingleParameter(String key, String value) throws Exception
    {
        String upperKey = key.toUpperCase();
        if (!mapKeyFieldToValueField.containsKey(upperKey))
        {
            if (upperKey.contains("SMIGENERATOR"))
            {
                addToUnformattedTxt(key, value);
            }
            return;
        }
        Object valueField = mapKeyFieldToValueField.get(upperKey);
        if (valueField instanceof JTextField)
        {
            ((JTextField) valueField).setText(value);
        }
        else if (valueField instanceof JRadioButton)
        {
            boolean selected = true;
            if (yesNoKeys.contains(upperKey))
            {
                selected = RunTimeParameters.readYesNoTrueFalse(
                        value == null ? "" : value);
            }
            ((JRadioButton) valueField).setSelected(selected);
        }
        else if (valueField instanceof JComboBox)
        {
            String engine = value == null ? "" : value.trim().toUpperCase();
            ((JComboBox<String>) valueField).setSelectedItem(engine);
            if (!engine.equals(String.valueOf(
                    ((JComboBox<String>) valueField).getSelectedItem())))
            {
                throw new Exception("<html>Unknown value '" + value
                        + "' for " + key + ".</html>");
            }
        }
        else
        {
            throw new Exception("<html>Unexpected type for parameter: "
                    + key + ".<br>Please report this to "
                    + "the DENOPTIM team.</html>");
        }
    }

//------------------------------------------------------------------------------

    @Override
    public void putParametersToString(StringBuilder sb) throws Exception
    {
        StringBuilder sbSMIGenerator = new StringBuilder();
        if (rdbSrcOrNew.isSelected())
        {
            if (txtSource.getText() == null || txtSource.getText().equals(""))
            {
                throw new Exception("<html>No source specified for SMILES generator "
                        + "parameters.<br>Please, specify the file name."
                        + "</html>");
            }
            importParametersFromDenoptimParamsFile(txtSource.getText());
        }

        if (rdbUseConstruction.isSelected())
        {
            sbSMIGenerator.append(keyUseConstruction).append("=true").append(NL);
            sbSMIGenerator.append(keyDeNovoServer).append("=").append(txtDeNovoServer.getText()).append(NL);
            sbSMIGenerator.append(keyDeNovoConfig).append("=").append(txtDeNovoConfig.getText()).append(NL);
        }
        if (rdbUseGrowth.isSelected())
        {
            sbSMIGenerator.append(keyUseGrowth).append("=true").append(NL);
            sbSMIGenerator.append(keyGrowthServer).append("=").append(txtGrowthServer.getText()).append(NL);
            sbSMIGenerator.append(keyGrowthConfig).append("=").append(txtGrowthConfig.getText()).append(NL);
        }
        if (rdbUseLinkers.isSelected())
        {
            sbSMIGenerator.append(keyUseLinkers).append("=true").append(NL);
            sbSMIGenerator.append(keyLinkersServer).append("=").append(txtLinkersServer.getText()).append(NL);
            sbSMIGenerator.append(keyLinkersConfig).append("=").append(txtLinkersConfig.getText()).append(NL);
        }
        if (rdbSmilesTo3D.isSelected())
        {
            sbSMIGenerator.append(keySmilesTo3D).append("=true").append(NL);
            sbSMIGenerator.append(keySmilesTo3DEngine).append("=").append(cmbSmilesTo3DEngine.getSelectedItem()).append(NL);
        }
        String extra = getTextForUnformattedSettings();
        if (!extra.isEmpty())
        {
            sbSMIGenerator.append(extra).append(NL);
        }
        if (sbSMIGenerator.length() > 0)
        {
            sb.append("# SMILES generator - parameters").append(NL);
            sb.append(sbSMIGenerator.toString());
        }
    }

//------------------------------------------------------------------------------

    @Override
    public void importParametersFromDenoptimParamsFile(String fileName)
            throws Exception
    {
        foundCLIOnlyContent = false;
        clearUnformattedTxtArea();
        importParametersFromDenoptimParamsFile(fileName, "GA-");
        rdbSrcOrNew.setSelected(false);
        localBlock1.setVisible(false);
        localBlock2.setVisible(true);
        showUnknownKeyWarning(this, "SMILES generator");
    }

//------------------------------------------------------------------------------
}
