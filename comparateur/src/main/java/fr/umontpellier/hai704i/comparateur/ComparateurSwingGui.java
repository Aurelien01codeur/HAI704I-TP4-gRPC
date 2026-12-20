package fr.umontpellier.hai704i.comparateur;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

public class ComparateurSwingGui extends JFrame {

    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "swing-grpc-io");
        t.setDaemon(true);
        return t;
    });

    private final JTextField agence1HostField = new JTextField("localhost", 10);
    private final JSpinner agence1PortSpinner = new JSpinner(new SpinnerNumberModel((int) Integer.getInteger("ag1.port", 9081), 1, 65535, 1));
    private final JTextField agence2HostField = new JTextField("localhost", 10);
    private final JSpinner agence2PortSpinner = new JSpinner(new SpinnerNumberModel((int) Integer.getInteger("ag2.port", 9082), 1, 65535, 1));
    private final JSpinner timeoutMsSpinner = new JSpinner(new SpinnerNumberModel(2500, 200, 30000, 100));

    private final JTextField destinationField = new JTextField("Montpellier", 14);
    private final JTextField arriveeField = new JTextField("2027-06-10", 11);
    private final JTextField departField = new JTextField("2027-06-15", 11);
    private final JSpinner personnesSpinner = new JSpinner(new SpinnerNumberModel(2, 1, 10, 1));

    private final DefaultTableModel offresModel = new DefaultTableModel(
            new Object[]{"Agence", "Hotel", "Cle Offre", "Chambre", "Prix (cts)", "Devise"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable offresTable = new JTable(offresModel);

    private final JTextField clientNomField = new JTextField("Dupont", 12);
    private final JTextField clientPrenomField = new JTextField("Jean", 12);
    private final JTextField referenceAnnulationField = new JTextField(18);

    private final JComboBox<String> hotelSaisonCombo = new JComboBox<>(new String[]{"HOTEL_A", "HOTEL_B"});
    private final JTextField saisonLibelleField = new JTextField("ETE_2027", 12);
    private final JSpinner chambresSaisonSpinner = new JSpinner(new SpinnerNumberModel(10, 0, 500, 1));
    private final JSpinner tarifCentimesSpinner = new JSpinner(new SpinnerNumberModel(12500, 0, 500000, 500));

    private final JTextArea logArea = new JTextArea(8, 80);

    public ComparateurSwingGui() {
        super("HAI704I - Comparateur gRPC (Partie E)");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setSize(1040, 680);
        setLocationRelativeTo(null);

        logArea.setEditable(false);
        setLayout(new BorderLayout(8, 8));

        add(construireBarreConnexion(), BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Recherche & Reservation", construireOngletRecherche());
        tabs.addTab("Disponibilites Saison (Partie B)", construireOngletSaison());
        add(tabs, BorderLayout.CENTER);

        JPanel logPanel = new JPanel(new BorderLayout());
        logPanel.setBorder(BorderFactory.createTitledBorder("Journal d'execution gRPC"));
        logPanel.add(new JScrollPane(logArea), BorderLayout.CENTER);
        add(logPanel, BorderLayout.SOUTH);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                ioExecutor.shutdownNow();
            }
        });
    }

    private ComparateurClient creerClient() {
        List<ComparateurClient.AgenceCible> agences = List.of(
                new ComparateurClient.AgenceCible(
                        "AG1", agence1HostField.getText().trim(), (Integer) agence1PortSpinner.getValue()),
                new ComparateurClient.AgenceCible(
                        "AG2", agence2HostField.getText().trim(), (Integer) agence2PortSpinner.getValue())
        );
        long timeoutMs = ((Integer) timeoutMsSpinner.getValue()).longValue();
        return new ComparateurClient(agences, timeoutMs);
    }

    private JPanel construireBarreConnexion() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        panel.setBorder(BorderFactory.createTitledBorder("Agences cibles"));
        panel.add(new JLabel("AG1 :"));
        panel.add(agence1HostField);
        panel.add(agence1PortSpinner);
        panel.add(new JLabel("AG2 :"));
        panel.add(agence2HostField);
        panel.add(agence2PortSpinner);
        panel.add(new JLabel("Timeout (ms) :"));
        panel.add(timeoutMsSpinner);
        return panel;
    }

    private JPanel construireOngletRecherche() {
        JPanel root = new JPanel(new BorderLayout(8, 8));

        JPanel filtres = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        filtres.add(new JLabel("Destination :"));
        filtres.add(destinationField);
        filtres.add(new JLabel("Arrivee :"));
        filtres.add(arriveeField);
        filtres.add(new JLabel("Depart :"));
        filtres.add(departField);
        filtres.add(new JLabel("Personnes :"));
        filtres.add(personnesSpinner);

        JButton rechercherBtn = new JButton("Comparer les offres");
        rechercherBtn.addActionListener(e -> lancerRecherche());
        filtres.add(rechercherBtn);

        root.add(filtres, BorderLayout.NORTH);
        root.add(new JScrollPane(offresTable), BorderLayout.CENTER);

        JPanel actions = new JPanel(new GridLayout(2, 1, 4, 4));

        JPanel resaPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        resaPanel.setBorder(BorderFactory.createTitledBorder("Reserver la ligne selectionnee"));
        resaPanel.add(new JLabel("Nom :"));
        resaPanel.add(clientNomField);
        resaPanel.add(new JLabel("Prenom :"));
        resaPanel.add(clientPrenomField);
        JButton reserverBtn = new JButton("Creer reservation");
        reserverBtn.addActionListener(e -> executerReservation());
        resaPanel.add(reserverBtn);

        JPanel cancelPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        cancelPanel.setBorder(BorderFactory.createTitledBorder("Reference / Annulation"));
        cancelPanel.add(new JLabel("Reference :"));
        cancelPanel.add(referenceAnnulationField);
        JButton annulerBtn = new JButton("Noter annulation");
        annulerBtn.addActionListener(e -> preparerAnnulation());
        cancelPanel.add(annulerBtn);

        actions.add(resaPanel);
        actions.add(cancelPanel);
        root.add(actions, BorderLayout.SOUTH);

        return root;
    }

    private JPanel construireOngletSaison() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 12));
        panel.add(new JLabel("Hotel :"));
        panel.add(hotelSaisonCombo);
        panel.add(new JLabel("Saison :"));
        panel.add(saisonLibelleField);
        panel.add(new JLabel("Chambres :"));
        panel.add(chambresSaisonSpinner);
        panel.add(new JLabel("Tarif (centimes) :"));
        panel.add(tarifCentimesSpinner);

        JButton publierBtn = new JButton("Apercu lot (flux cote agence)");
        publierBtn.addActionListener(e -> appendLog(String.format(
                "Lot prepare pour %s [%s] : %d chambres, %d cts (utiliser HotelClientPool.publierDisponibilitesSaison cote agence)",
                hotelSaisonCombo.getSelectedItem(),
                saisonLibelleField.getText().trim(),
                chambresSaisonSpinner.getValue(),
                tarifCentimesSpinner.getValue())));
        panel.add(publierBtn);
        return panel;
    }

    private void lancerRecherche() {
        String dest = destinationField.getText().trim();
        String arr = arriveeField.getText().trim();
        String dep = departField.getText().trim();
        int pers = (Integer) personnesSpinner.getValue();

        SwingUtilities.invokeLater(() -> offresModel.setRowCount(0));
        appendLog("Recherche en flux -> " + dest + " (" + arr + " -> " + dep + ", " + pers + " pers.)");

        ioExecutor.execute(() -> {
            try (ComparateurClient client = creerClient()) {
                List<OffreVue> classees = client.rechercherEnFlux(
                        dest, arr, dep, pers,
                        offre -> SwingUtilities.invokeLater(() -> offresModel.addRow(new Object[]{
                                offre.agence(),
                                offre.hotel(),
                                offre.cleOffre(),
                                offre.chambre(),
                                offre.prixCentimes(),
                                offre.devise()
                        })),
                        inc -> appendLog("[INCIDENT] " + inc.agence() + " : " + inc.categorie() + " (" + inc.detail() + ")")
                );
                SwingUtilities.invokeLater(() -> {
                    offresModel.setRowCount(0);
                    for (OffreVue offre : classees) {
                        offresModel.addRow(new Object[]{
                                offre.agence(),
                                offre.hotel(),
                                offre.cleOffre(),
                                offre.chambre(),
                                offre.prixCentimes(),
                                offre.devise()
                        });
                    }
                });
                appendLog("Recherche terminee : " + classees.size() + " offre(s) classee(s).");
            } catch (Exception ex) {
                appendLog("[ERREUR] Recherche : " + ex.getMessage());
            }
        });
    }

    private void executerReservation() {
        int row = offresTable.getSelectedRow();
        if (row < 0) {
            JOptionPane.showMessageDialog(this, "Selectionne d'abord une offre dans le tableau.",
                    "Aucune selection", JOptionPane.WARNING_MESSAGE);
            return;
        }
        String cleOffre = String.valueOf(offresModel.getValueAt(row, 2));
        String arr = arriveeField.getText().trim();
        String dep = departField.getText().trim();
        int pers = (Integer) personnesSpinner.getValue();
        String nom = clientNomField.getText().trim();
        String prenom = clientPrenomField.getText().trim();
        String reqId = "gui-" + UUID.randomUUID();

        appendLog("Reservation en cours pour " + cleOffre + " (" + prenom + " " + nom + ")...");
        ioExecutor.execute(() -> {
            try (ComparateurClient client = creerClient()) {
                String ref = client.reserver(cleOffre, reqId, arr, dep, pers, nom, prenom);
                SwingUtilities.invokeLater(() -> referenceAnnulationField.setText(ref));
                appendLog("Reservation confirmee -> reference : " + ref);
            } catch (Exception ex) {
                appendLog("[ERREUR] Reservation : " + ex.getMessage());
            }
        });
    }

    private void preparerAnnulation() {
        String ref = referenceAnnulationField.getText().trim();
        if (ref.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Saisis une reference de reservation.",
                    "Reference manquante", JOptionPane.WARNING_MESSAGE);
            return;
        }
        appendLog("Reference selectionnee pour annulation : " + ref);
    }

    private void appendLog(String message) {
        SwingUtilities.invokeLater(() -> {
            logArea.append(message + "\n");
            logArea.setCaretPosition(logArea.getDocument().getLength());
        });
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new ComparateurSwingGui().setVisible(true));
    }
}
