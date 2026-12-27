package app;

import communication.serial.SerialInterpreter;
import communication.stellarium.StellariumAPI;
import gui.Gui;
import gui.MainController;
import javafx.application.Application;
import javafx.stage.Stage;

/**
 * Einstiegspunkt der Teleskopsteuerung.
 *
 * <p>JavaFX ruft {@link #start(Stage)} auf dem JavaFX Application Thread auf.
 * Diese Klasse enthält keine Kommunikations- oder Steuerungslogik: Sie
 * erzeugt ausschließlich die Komponenten, verknüpft ihre Referenzen, startet
 * die Oberfläche und koordiniert deren Beendigung.</p>
 */
public final class Main extends Application {

    /** Vermittelt zwischen GUI und Kommunikationskomponenten. */
    private MainController mainController;

    /** Schnittstelle für die spätere ESP32-Kommunikation. */
    private SerialInterpreter serialInterpreter;

    /** Schnittstelle für die spätere Stellarium-Kommunikation. */
    private StellariumAPI stellariumAPI;

    /** Verhindert einen doppelten Shutdown durch Fensterschließen und {@link #stop()}. */
    private boolean shutdownRequested;

    /**
     * Initialisiert die Anwendung und verknüpft die Komponenten. JavaFX führt
     * diese Methode auf dem JavaFX Application Thread aus.
     *
     * @param stage das von JavaFX erzeugte Hauptfenster
     */
    @Override
    public void start(Stage stage) {
        Gui gui = new Gui(stage);
        mainController = new MainController(gui);
        gui.setMainController(mainController);
        serialInterpreter = new SerialInterpreter(mainController);
        stellariumAPI = new StellariumAPI(mainController);
        mainController.connectCommunicationComponents(serialInterpreter, stellariumAPI);

        stage.setOnCloseRequest(event -> shutdown());
        gui.show();
    }

    /**
     * Wird von JavaFX beim Beenden der Anwendung aufgerufen und führt dieselbe
     * koordinierte Shutdown-Logik wie das Schließen des Hauptfensters aus.
     */
    @Override
    public void stop() {
        shutdown();
    }

    /** Startet JavaFX und damit die Anwendung. */
    public static void main(String[] args) {
        launch(args);
    }

    /** Beendet die Anwendungskomponenten in einer kontrollierten Reihenfolge. */
    private synchronized void shutdown() {
        if (shutdownRequested) {
            return;
        }
        shutdownRequested = true;
        if (mainController != null) {
            mainController.shutdown();
        }
    }
}
