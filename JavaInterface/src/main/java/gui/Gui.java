package gui;

import java.io.IOException;
import java.util.Objects;

import javafx.application.Platform;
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
import javafx.scene.shape.Circle;
import javafx.stage.Stage;

/**
 * JavaFX-Ansicht der Anwendung.
 *
 * <p>Die Klasse lädt die Oberfläche aus der FXML-Datei und verwaltet ihre
 * JavaFX-Steuerelemente. {@link MainController} ist der Vermittler zwischen
 * Ansicht und Kommunikationskomponenten.</p>
 */
public final class Gui {

    private final Stage stage;

    /** Wird nach der Erzeugung von MainController gesetzt. */
    private MainController mainController;

    // -------------------------------------------------------------------------
    // Verbindungsbereich
    // -------------------------------------------------------------------------
    @FXML private Circle statTeleskopVerbunden;
    @FXML private ComboBox<String> comPortsTeleskop;
    @FXML private Button TeleskopVerbinden;
    @FXML private Circle statStellariumVerbunden;
    @FXML private Button stellariumVerbinden;
    @FXML private Circle statHomed;
    @FXML private Button notStop;

    // -------------------------------------------------------------------------
    // Bereiche und Navigation
    // -------------------------------------------------------------------------
    @FXML private TabPane tabPane;
    @FXML private TextArea feedbackPanel;
    @FXML private AnchorPane status;

    // -------------------------------------------------------------------------
    // Statusanzeigen
    // -------------------------------------------------------------------------
    @FXML private Circle statIdle;
    @FXML private Circle statFollow;
    @FXML private Circle statHoming;
    @FXML private Circle statBewegung;

    // -------------------------------------------------------------------------
    // Soll-/Ist-Positionen
    // -------------------------------------------------------------------------
    @FXML private AnchorPane positionen;
    @FXML private Spinner<Double> sollPosAlt;
    @FXML private Label istPosAlt;
    @FXML private Spinner<Double> sollPosAz;
    @FXML private Label istPosAz;

    // -------------------------------------------------------------------------
    // Steuerkreuz und Geschwindigkeit
    // -------------------------------------------------------------------------
    @FXML private AnchorPane steuerkreuz;
    @FXML private Button auf;
    @FXML private Button ab;
    @FXML private Button stop;
    @FXML private Button rechts;
    @FXML private Button links;
    @FXML private Slider geschwindigkeitAuswahl;
    @FXML private Label geschwindigkeitRückgabe;

    public Gui(Stage stage) {
        this.stage = Objects.requireNonNull(stage, "stage darf nicht null sein");
    }

    /**
     * Verbindet die Ansicht mit dem zentralen Controller.
     * Diese Methode wird einmal nach der Erstellung beider Objekte aufgerufen.
     */
    public void setMainController(MainController mainController) {
        this.mainController = Objects.requireNonNull(
                mainController,
                "mainController darf nicht null sein");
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

    /** Wird nach dem Laden der FXML-Datei aufgerufen und richtet die Elemente ein. */
    private void initializeGui() {
        requireApplicationThread();

        // Positionsbereiche: sinnvolle Startwerte können später projektspezifisch angepasst werden.
        initDoubleSpinner(sollPosAlt, -90.0, 90.0, 0.0);
        initDoubleSpinner(sollPosAz, 0.0, 360.0, 0.0);

        // Der Wert des Sliders wird sofort in das zugehörige Label geschrieben.
        bindSliderToLabel(geschwindigkeitAuswahl, geschwindigkeitRückgabe, "%.0f");
        geschwindigkeitRückgabe.setText(
                String.format("%.0f", geschwindigkeitAuswahl.getValue()));
    }

    void showSerialDataReceived(String data) {
        Objects.requireNonNull(data, "data darf nicht null sein");
        requireApplicationThread();
        stage.setTitle("Teleskopsteuerung – serielle Daten empfangen");
    }

    void showStellariumInformationReceived(String information) {
        Objects.requireNonNull(information, "information darf nicht null sein");
        requireApplicationThread();
        stage.setTitle("Teleskopsteuerung – Stellarium-Daten empfangen");
    }

    private void requireApplicationThread() {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("GUI-Zugriff ist nur auf dem JavaFX Application Thread erlaubt");
        }
    }

    // -------------------------------------------------------------------------
    // Hilfsmethoden
    // -------------------------------------------------------------------------
    private void initIntegerSpinner(Spinner<Integer> spinner, int min, int max, int startwert) {
        SpinnerValueFactory<Integer> factory =
                new SpinnerValueFactory.IntegerSpinnerValueFactory(min, max, startwert);
        spinner.setValueFactory(factory);
    }

    private void initDoubleSpinner(Spinner<Double> spinner, double min, double max, double startwert) {
        SpinnerValueFactory<Double> factory =
                new SpinnerValueFactory.DoubleSpinnerValueFactory(min, max, startwert);
        spinner.setValueFactory(factory);
    }

    @FXML
    public void bindSliderToLabel(Slider slider, Label label, String format) {
        slider.valueProperty().addListener((obs, oldVal, newVal) ->
                label.setText(String.format(format, newVal.doubleValue())));
    }
}
