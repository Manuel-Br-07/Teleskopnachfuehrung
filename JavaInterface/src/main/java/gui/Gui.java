package gui;

import java.io.IOException;
import java.util.Locale;
import java.util.Objects;

import com.fazecast.jSerialComm.SerialPort;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.layout.AnchorPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.stage.Stage;
import javafx.util.StringConverter;

/**
 * JavaFX-Ansicht der Anwendung.
 *
 * <p>
 * Die Klasse lädt die Oberfläche aus der FXML-Datei und verwaltet ihre
 * JavaFX-Steuerelemente. {@link MainController} ist der Vermittler zwischen
 * Ansicht und Kommunikationskomponenten.</p>
 */
public final class Gui {

    private final Stage stage;

    /**
     * Wird nach der Erzeugung von MainController gesetzt.
     */
    private MainController mainController;

    // Farben für Statusanzeigen und spätere Zustandswechsel.
    private static final Color ROT = Color.RED;
    private static final Color GRUEN = Color.valueOf("#00ff00");

    // -------------------------------------------------------------------------
    // Verbindungsbereich
    // -------------------------------------------------------------------------
    @FXML
    private Circle statTeleskopVerbunden;
    @FXML
    private ComboBox<SerialPort> comPortsTeleskop;
    @FXML
    private Button TeleskopVerbinden;
    @FXML
    private Button reloadCom;
    @FXML
    private Circle statStellariumVerbunden;
    @FXML
    private Button stellariumVerbinden;
    @FXML
    private Circle statHomed;
    @FXML
    private Button notStop;

    // -------------------------------------------------------------------------
    // Bereiche und Navigation
    // -------------------------------------------------------------------------
    @FXML
    private TabPane tabPane;
    @FXML
    private TextArea feedbackPanel;
    @FXML
    private AnchorPane status;

    // -------------------------------------------------------------------------
    // Statusanzeigen
    // -------------------------------------------------------------------------
    @FXML
    private Circle statIdle;
    @FXML
    private Circle statFollow;
    @FXML
    private Circle statHoming;
    @FXML
    private Circle statBewegung;

    // -------------------------------------------------------------------------
    // Soll-/Ist-Positionen
    // -------------------------------------------------------------------------
    @FXML
    private AnchorPane positionen;
    @FXML
    private Spinner<Double> sollPosAlt;
    @FXML
    private Label istPosAlt;
    @FXML
    private Spinner<Double> sollPosAz;
    @FXML
    private Label istPosAz;
    @FXML
    private Button setSollPos;

    // -------------------------------------------------------------------------
    // Steuerkreuz und Geschwindigkeit
    // -------------------------------------------------------------------------
    @FXML
    private AnchorPane steuerkreuz;
    @FXML
    private Button auf;
    @FXML
    private Button ab;
    @FXML
    private Button stop;
    @FXML
    private Button rechts;
    @FXML
    private Button links;
    @FXML
    private Slider geschwindigkeitAuswahl;
    @FXML
    private Label geschwindigkeitRückgabe;

    // -------------------------------------------------------------------------
    // Konstruktion und Lebenszyklus
    // -------------------------------------------------------------------------
    public Gui(Stage stage) {
        this.stage = Objects.requireNonNull(stage, "stage darf nicht null sein");
    }

    /** Lädt die FXML-Oberfläche und zeigt das Hauptfenster an. */
    public void show() {
        requireApplicationThread();
        stage.setTitle("Teleskopsteuerung");
        try {
            FXMLLoader loader = new FXMLLoader(
                    Objects.requireNonNull(
                            Gui.class.getResource("/fxml/MainGUI.fxml"),
                            "FXML-Ressource /fxml/MainGUI.fxml wurde nicht gefunden"));
            // Die @FXML-Felder gehören zu diesem bereits bestehenden Gui-Objekt.
            loader.setController(this);
            Parent root = loader.load();
            stage.setScene(new Scene(root));
        } catch (IOException exception) {
            throw new IllegalStateException("FXML-Datei /fxml/MainGUI.fxml konnte nicht geladen werden", exception);
        }
        initializeGui();
        stage.show();
    }

    // -------------------------------------------------------------------------
    // GUI-Initialisierung
    // -------------------------------------------------------------------------
    /** Richtet alle von Java-Code verwalteten GUI-Elemente ein. */
    private void initializeGui() {
        requireApplicationThread();

        // Die ComboBox zeigt weiterhin SerialPort-Objekte an, wandelt deren
        // Darstellung aber ausschließlich in den vom Betriebssystem vergebenen
        // Portnamen um.
        configureComPortComboBox();
        fillComPorts(SerialPort.getCommPorts());

        // Positionsbereiche: sinnvolle Startwerte können später projektspezifisch angepasst werden.
        initDoubleSpinner(sollPosAlt, -90.0, 90.0, 0.0, 0.1);
        initDoubleSpinner(sollPosAz, 0.0, 360.0, 0.0, 0.1);

        // Der Wert des Sliders wird sofort in das zugehörige Label geschrieben.
        bindSliderToLabel(geschwindigkeitAuswahl, geschwindigkeitRückgabe, "%.001f");

        // Die Ereignisbehandlung wird erst eingerichtet, nachdem alle
        // @FXML-Felder durch FXMLLoader geladen wurden.
        initializeButtonHandlers();
    }

    // -------------------------------------------------------------------------
    // Button-Handler
    // -------------------------------------------------------------------------
    /**
     * Verknüpft alle FXML-Buttons mit ihren Handler-Methoden.
     *
     * <p>Die Lambdas sind nur die Verknüpfungspunkte. Die eigentliche Logik
     * liegt in benannten Methoden, sodass sie später übersichtlich erweitert
     * oder durch Controller-Aufrufe ersetzt werden kann.</p>
     */
    private void initializeButtonHandlers() {
        reloadCom.setOnAction(event -> handleReloadCom());
        TeleskopVerbinden.setOnAction(event -> handleTeleskopVerbinden());
        stellariumVerbinden.setOnAction(event -> handleStellariumVerbinden());
        notStop.setOnAction(event -> handleNotStop());
        auf.setOnAction(event -> appendFeedback("Steuerung: Auf"));
        ab.setOnAction(event -> appendFeedback("Steuerung: Ab"));
        stop.setOnAction(event -> appendFeedback("Steuerung: Stop"));
        rechts.setOnAction(event -> appendFeedback("Steuerung: Rechts"));
        links.setOnAction(event -> appendFeedback("Steuerung: Links"));
    }

    /** Lädt die verfügbaren COM-Ports neu und aktualisiert die ComboBox. */
    private void handleReloadCom() {
        fillComPorts(SerialPort.getCommPorts());
        appendFeedback("COM-Ports neu geladen.");
    }

    /** Öffnet den ausgewählten COM-Port oder meldet eine fehlende Auswahl. */
    private void handleTeleskopVerbinden() {
        SerialPort selectedPort = comPortsTeleskop.getSelectionModel().getSelectedItem();
        if (selectedPort == null) {
            appendFeedback("Kein COM-Port ausgewählt.");
            statTeleskopVerbunden.setFill(ROT);
            return;
        }

        if (selectedPort.openPort()) {
            statTeleskopVerbunden.setFill(GRUEN);
            appendFeedback(selectedPort.getSystemPortName() + " wurde geöffnet.");
        } else {
            statTeleskopVerbunden.setFill(ROT);
            appendFeedback(selectedPort.getSystemPortName() + " konnte nicht geöffnet werden.");
        }
    }

    /** Platzhalter für die spätere Stellarium-Verbindung. */
    private void handleStellariumVerbinden() {
        appendFeedback("Stellarium-Verbindung ist noch nicht implementiert.");
    }

    /** Platzhalter für die spätere Not-Stop-Aktion. */
    private void handleNotStop() {
        appendFeedback("Not-Stop wurde ausgelöst.");
    }

    /** Fügt eine Meldung am Ende des Feedback-Bereichs ein. */
    public void appendFeedback(String text) {
        if (feedbackPanel != null) {
            feedbackPanel.appendText(text + System.lineSeparator());
        }
    }

    // -------------------------------------------------------------------------
    // Kommunikation zwischen Klassen
    // -------------------------------------------------------------------------
    /**
     * Verbindet die Ansicht mit dem zentralen Controller. Diese Methode wird
     * einmal nach der Erstellung beider Objekte aufgerufen.
     */
    public void setMainController(MainController mainController) {
        this.mainController = Objects.requireNonNull(
                mainController,
                "mainController darf nicht null sein");
    }

    /** Zeigt eine Meldung aus der seriellen Kommunikation an. */
    void showSerialDataReceived(String data) {
        Objects.requireNonNull(data, "data darf nicht null sein");
        requireApplicationThread();
        stage.setTitle("Teleskopsteuerung – serielle Daten empfangen");
    }

    /** Zeigt eine Meldung aus der Stellarium-Kommunikation an. */
    void showStellariumInformationReceived(String information) {
        Objects.requireNonNull(information, "information darf nicht null sein");
        requireApplicationThread();
        stage.setTitle("Teleskopsteuerung – Stellarium-Daten empfangen");
    }

    // -------------------------------------------------------------------------
    // JavaFX-Threadprüfung
    // -------------------------------------------------------------------------
    private void requireApplicationThread() {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("GUI-Zugriff ist nur auf dem JavaFX Application Thread erlaubt");
        }
    }

    // -------------------------------------------------------------------------
    // COM-Port-Initialisierung
    // -------------------------------------------------------------------------
    /**
     * Konfiguriert die Anzeige der COM-Port-ComboBox.
     *
     * <p>Der StringConverter verändert nicht die gespeicherten Elemente:
     * {@code comPortsTeleskop.getSelectionModel().getSelectedItem()} liefert
     * weiterhin das ursprüngliche SerialPort-Objekt.</p>
     */
    private void configureComPortComboBox() {
        comPortsTeleskop.setConverter(new StringConverter<SerialPort>() {
            @Override
            public String toString(SerialPort port) {
                return port == null ? "" : port.getSystemPortName();
            }

            @Override
            public SerialPort fromString(String text) {
                // Für eine nicht editierbare Auswahl-ComboBox wird dieser Wert
                // nicht benötigt. Die Methode ist Teil von StringConverter.
                return null;
            }
        });
    }

    /**
     * Befüllt die COM-Port-ComboBox aus einem SerialPort-Array.
     *
     * <p>Bei null oder einem leeren Array wird die Liste geleert und die
     * bisherige Auswahl entfernt. Enthaltene null-Einträge werden übersprungen;
     * alle gültigen SerialPort-Objekte bleiben unverändert in der Liste.</p>
     *
     * @param ports verfügbare COM-Ports; darf null oder leer sein
     */
    public void fillComPorts(SerialPort[] ports) {
        requireApplicationThread();

        ObservableList<SerialPort> portList = FXCollections.observableArrayList();
        if (ports != null) {
            for (SerialPort port : ports) {
                if (port != null) {
                    portList.add(port);
                }
            }
        }

        comPortsTeleskop.setItems(portList);
        comPortsTeleskop.getSelectionModel().clearSelection();
    }

    // -------------------------------------------------------------------------
    // Hilfsmethoden
    // -------------------------------------------------------------------------
    private void initIntegerSpinner(Spinner<Integer> spinner, int min, int max, int startwert, int step) {
        SpinnerValueFactory<Integer> factory
                = new SpinnerValueFactory.IntegerSpinnerValueFactory(min, max, startwert, step);
        spinner.setValueFactory(factory);
    }

    private void initDoubleSpinner(Spinner<Double> spinner, double min, double max, double startwert, double step) {
        SpinnerValueFactory<Double> factory
                = new SpinnerValueFactory.DoubleSpinnerValueFactory(min, max, startwert, step);
        spinner.setValueFactory(factory);
    }

    @FXML
    public void bindSliderToLabel(Slider slider, Label label, String format) {
        label.setText(String.format(Locale.GERMANY, format, slider.getValue()));
        slider.valueProperty().addListener((obs, oldVal, newVal)
                -> label.setText(String.format(Locale.GERMANY, format, newVal.doubleValue())));
    }
}
