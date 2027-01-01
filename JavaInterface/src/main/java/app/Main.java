package app;

import gui.MainController;
import gui.MainGui;
import javafx.application.Application;
import javafx.stage.Stage;

/**
 * Einstiegspunkt der Teleskopsteuerung.
 *
 * <p>
 * JavaFX ruft {@link #start(Stage)} auf dem JavaFX Application Thread auf.
 * Diese Klasse enthält keine Kommunikations- oder Steuerungslogik: Sie erzeugt
 * die Komponenten, verknüpft ihre Referenzen und zeigt die Oberfläche.</p>
 */
public final class Main extends Application {

    /**
     * Controller wird als Feld gespeichert, damit stop() ihn schließen kann.
     */
    private MainController mainController;

    /**
     * Initialisiert die Anwendung und verknüpft die Komponenten. JavaFX führt
     * diese Methode auf dem JavaFX Application Thread aus.
     *
     * @param stage das von JavaFX erzeugte Hauptfenster
     */
    @Override
    public void start(Stage stage) {
        MainGui gui = new MainGui(stage);
        mainController = new MainController(gui);
        gui.setMainController(mainController);
        gui.show();
    }

    /**
     * Schließt den COM-Port, bevor JavaFX die Anwendung beendet.
     */
    @Override
    public void stop() {
        if (mainController != null) {
            mainController.disconnectTelescope();
        }
    }

    /**
     * Startet JavaFX und damit die Anwendung.
     */
    public static void main(String[] args) {
        launch(args);
    }
}
