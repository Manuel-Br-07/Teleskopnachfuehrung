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
 * die zwei Worker-Threads und koordiniert deren Beendigung.</p>
 */
public final class Main extends Application {

    /** Vermittelt zwischen GUI und Kommunikationskomponenten. */
    private MainController mainController;

    /** Worker für die spätere ESP32-Kommunikation. */
    private SerialInterpreter serialInterpreter;

    /** Worker für die spätere Stellarium-Kommunikation. */
    private StellariumAPI stellariumAPI;

    /** Der normale Java-Thread, auf dem der SerialInterpreter läuft. */
    private Thread serialThread;

    /** Der normale Java-Thread, auf dem die StellariumAPI läuft. */
    private Thread stellariumThread;

    /** Verhindert einen doppelten Shutdown durch Fensterschließen und {@link #stop()}. */
    private boolean shutdownRequested;

    /**
     * Initialisiert die Anwendung, verknüpft die Komponenten und startet ihre
     * Hintergrundthreads. JavaFX führt diese Methode auf dem JavaFX Application
     * Thread aus.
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

        serialThread = new Thread(serialInterpreter, "serial-interpreter");
        stellariumThread = new Thread(stellariumAPI, "stellarium-api");
        serialThread.setDaemon(true);
        stellariumThread.setDaemon(true);

        stage.setOnCloseRequest(event -> shutdown());
        gui.show();
        serialThread.start();
        stellariumThread.start();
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

    /**
     * Fordert Controller und beide Worker zum Beenden auf. Die Worker
     * unterbrechen ihr blockierendes Warten selbst; als Daemon-Threads können
     * sie die JavaFX-Anwendung außerdem niemals offen halten.
     */
    private synchronized void shutdown() {
        if (shutdownRequested) {
            return;
        }
        shutdownRequested = true;
        if (mainController != null) {
            mainController.shutdown();
        }
        if (serialInterpreter != null) {
            serialInterpreter.shutdown();
        }
        if (stellariumAPI != null) {
            stellariumAPI.shutdown();
        }
    }
}
