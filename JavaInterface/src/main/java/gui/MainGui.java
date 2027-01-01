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
public final class MainGui {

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
    @FXML
    private Button homingRoutine;

    // -------------------------------------------------------------------------
    // Bereiche und Navigation
    // -------------------------------------------------------------------------
    @FXML
    private TabPane tabPane;
    @FXML
    private SetupTabController setupTabController;
    @FXML
    private StellariumControllTabController stellariumControllTabController;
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
    @FXML
    private Button setStellariumPos;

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
    public MainGui(Stage stage) {
        this.stage = Objects.requireNonNull(stage, "stage darf nicht null sein");
    }

    /**
     * Lädt die FXML-Oberfläche und zeigt das Hauptfenster an.
     */
    public void show() {
        stage.setTitle("Teleskopsteuerung");
        try {
            FXMLLoader loader = new FXMLLoader(
                    Objects.requireNonNull(MainGui.class.getResource("/fxml/MainGUI.fxml"),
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
    /**
     * Richtet alle von Java-Code verwalteten GUI-Elemente ein.
     */
    private void initializeGui() {
        initializeTabControllers();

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

    /**
     * Verknüpft die Controller der eingebundenen Tab-FXML-Dateien mit dem
     * zentralen MainController.
     */
    private void initializeTabControllers() {
        Objects.requireNonNull(mainController, "mainController wurde nicht gesetzt");
        Objects.requireNonNull(setupTabController,
                "SetupTabController wurde nicht von FXMLLoader injiziert");
        Objects.requireNonNull(stellariumControllTabController,
                "StellariumControllTabController wurde nicht von FXMLLoader injiziert");

        setupTabController.setMainController(mainController);
        stellariumControllTabController.setMainController(mainController);
        mainController.setSetupTabController(setupTabController);
        mainController.setStellariumControllTabController(
                stellariumControllTabController);
    }

    // -------------------------------------------------------------------------
    // Button-Handler
    // -------------------------------------------------------------------------
    /**
     * Verknüpft alle FXML-Buttons mit ihren Handler-Methoden.
     *
     * <p>
     * Die Lambdas sind nur die Verknüpfungspunkte. Die eigentliche Logik liegt
     * in benannten Methoden, sodass sie später übersichtlich erweitert oder
     * durch Controller-Aufrufe ersetzt werden kann.</p>
     */
    private void initializeButtonHandlers() {
        reloadCom.setOnAction(event -> handleReloadCom());
        TeleskopVerbinden.setOnAction(event -> handleTeleskopVerbinden());
        stellariumVerbinden.setOnAction(event -> handleStellariumVerbinden());
        homingRoutine.setOnAction(event -> handleHomingRoutine());
        notStop.setOnAction(event -> handleNotStop());
        auf.setOnAction(event -> mainController.moveDirection("auf", geschwindigkeitAuswahl.getValue()));
        ab.setOnAction(event -> mainController.moveDirection("ab", geschwindigkeitAuswahl.getValue()));
        stop.setOnAction(event -> mainController.moveDirection("stop", geschwindigkeitAuswahl.getValue()));
        rechts.setOnAction(event -> mainController.moveDirection("rechts", geschwindigkeitAuswahl.getValue()));
        links.setOnAction(event -> mainController.moveDirection("links", geschwindigkeitAuswahl.getValue()));
        setSollPos.setOnAction(event -> handleSetSollPos());
    }

    /**
     * Lädt die verfügbaren COM-Ports neu und aktualisiert die ComboBox.
     */
    private void handleReloadCom() {
        fillComPorts(SerialPort.getCommPorts());
        appendFeedback("COM-Ports neu geladen.");
    }

    /**
     * Öffnet den ausgewählten COM-Port oder meldet eine fehlende Auswahl.
     */
    public void handleTeleskopVerbinden() {
        SerialPort selectedPort = comPortsTeleskop.getSelectionModel().getSelectedItem();
        if (selectedPort == null) {
            appendFeedback("Kein COM-Port ausgewählt.");
            statTeleskopVerbunden.setFill(ROT);
            return;
        }

        if (mainController.connectTelescope(selectedPort)) {
            statTeleskopVerbunden.setFill(GRUEN);
            appendFeedback(selectedPort.getSystemPortName() + " wurde geöffnet.");
        } else {
            statTeleskopVerbunden.setFill(ROT);
            appendFeedback(selectedPort.getSystemPortName() + " konnte nicht geöffnet werden.");
            enableAllControls(false);
        }
    }

    /**
     * Bearbeitet einen verlorenen COM-Port.
     *
     * <p>
     * Der alte Port wird nicht automatisch erneut verbunden. Zuerst wird die
     * Portliste neu geladen, damit die Auswahl nur noch aktuelle
     * jSerialComm-Portobjekte enthält.</p>
     */
    public void handleVerbindungsabbruchTeleskop() {
        statTeleskopVerbunden.setFill(ROT);
        appendFeedback("Verbindung zum Teleskop wurde verloren.");
        enableAllControls(false);
        fillComPorts(SerialPort.getCommPorts());
    }

    /**
     * Platzhalter für die spätere Stellarium-Verbindung.
     */
    private void handleStellariumVerbinden() {
        appendFeedback("Stellarium-Verbindung ist noch nicht implementiert.");
    }

    /**
     * Platzhalter für die spätere Not-Stop-Aktion.
     */
    private void handleNotStop() {
        mainController.eStop();
        appendFeedback("Not-Stop wurde ausgelöst.");
    }

    private void handleHomingRoutine() {
        mainController.startHoming();
        appendFeedback("Homing gestartet.");
        statSetStatus(2);
    }

    private void handleSetSollPos() {
        double alt = sollPosAlt.getValue();
        double az = sollPosAz.getValue();
        double speed = geschwindigkeitAuswahl.getValue();
        mainController.sendGoto(alt, az, speed);
    }

    /**
     * Fügt eine Meldung am Ende des Feedback-Bereichs ein.
     */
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
        this.mainController = mainController;
    }

    // -------------------------------------------------------------------------
    // COM-Port-Initialisierung
    // -------------------------------------------------------------------------
    /**
     * Konfiguriert die Anzeige der COM-Port-ComboBox.
     *
     * <p>
     * Der StringConverter verändert nicht die gespeicherten Elemente:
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
     * <p>
     * Bei null oder einem leeren Array wird die Liste geleert und die bisherige
     * Auswahl entfernt. Enthaltene null-Einträge werden übersprungen; alle
     * gültigen SerialPort-Objekte bleiben unverändert in der Liste.</p>
     *
     * @param ports verfügbare COM-Ports; darf null oder leer sein
     */
    public void fillComPorts(SerialPort[] ports) {

        // Merkt sich den bisherigen Gerätenamen. Nach einem Refresh wird die
        // Auswahl nur wiederhergestellt, wenn derselbe Port noch vorhanden ist.
        SerialPort selectedPort = comPortsTeleskop.getSelectionModel().getSelectedItem();
        String selectedPortName = selectedPort == null ? null : selectedPort.getSystemPortName();

        ObservableList<SerialPort> portList = FXCollections.observableArrayList();
        if (ports != null) {
            for (SerialPort port : ports) {
                if (port != null && port.getSystemPortName() != null
                        && !portList.stream().anyMatch(existingPort
                                -> port.getSystemPortName().equals(existingPort.getSystemPortName()))) {
                    portList.add(port);
                }
            }
        }

        // Die alte Liste wird explizit geleert, damit ComboBox und Popup keine
        // bereits entfernten Ports weiter anzeigen.
        comPortsTeleskop.getItems().clear();
        comPortsTeleskop.setItems(portList);
        comPortsTeleskop.getSelectionModel().clearSelection();
        comPortsTeleskop.setValue(null);

        // Alte Auswahl nur wiederherstellen, wenn der Port weiterhin existiert.
        if (selectedPortName != null) {
            for (SerialPort port : portList) {
                if (selectedPortName.equals(port.getSystemPortName())) {
                    comPortsTeleskop.getSelectionModel().select(port);
                    break;
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Teleskop-Initialisierung
    // -------------------------------------------------------------------------
    public void initTelescopeParams(double maxSpeed, double speed, double minPosPan, double maxPosPan, double minPosTilt, double maxPosTilt) {

        initDoubleSpinner(sollPosAlt, minPosTilt, maxPosTilt, 0.0, 0.1);
        initDoubleSpinner(sollPosAz, minPosPan, maxPosPan, 0.0, 0.1);
        geschwindigkeitAuswahl.setMin(0.1);
        geschwindigkeitAuswahl.setMax(maxSpeed);
        geschwindigkeitAuswahl.setValue(speed);

        enableStopHomeButtons(true);
    }

    // -------------------------------------------------------------------------
    // Positionsanzeige
    // -------------------------------------------------------------------------
    public void setPosition(double alt, double az) {

        Platform.runLater(() -> {
            istPosAlt.setText(String.format(Locale.GERMANY, "%.6f", alt));
            istPosAz.setText(String.format(Locale.GERMANY, "%.6f", az));
        });
    }

    // -------------------------------------------------------------------------
    // Disable/Enable von GUI-Elementen
    // -------------------------------------------------------------------------
    public void enablePositionen(boolean enabled) {
        sollPosAlt.setDisable(!enabled);
        sollPosAz.setDisable(!enabled);
        setSollPos.setDisable(!enabled);
        if (mainController.isConnectedSerial() && mainController.isConnectedStellarium()) {
            setStellariumPos.setDisable(!enabled);
        }
    }

    public void enableSteuerkreuz(boolean enabled) {
        steuerkreuz.setDisable(!enabled);
    }

    public void enableTabs(boolean enabled) {
        if (mainController.isConnectedSerial() && mainController.isConnectedStellarium()) {
            tabPane.setDisable(!enabled);
        }
    }

    public void enableStopHomeButtons(boolean enabled) {
        notStop.setDisable(!enabled);
        homingRoutine.setDisable(!enabled);
    }

    public void enableAllControls(boolean enabled) {
        enablePositionen(enabled);
        enableSteuerkreuz(enabled);
        enableTabs(enabled);
        enableStopHomeButtons(enabled);
    }

    // -------------------------------------------------------------------------
    // Statusanzeigen
    // -------------------------------------------------------------------------
    public void statReferenziert(boolean active) {
        statHomed.setFill(active ? GRUEN : ROT);
    }

    public void statSetStatus(int status) {
        statIdle.setFill(status == 1 ? GRUEN : ROT);
        statHoming.setFill(status == 2 ? GRUEN : ROT);
        statFollow.setFill(status == 3 ? GRUEN : ROT);
        statBewegung.setFill(status == 4 ? GRUEN : ROT);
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
