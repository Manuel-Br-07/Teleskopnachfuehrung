package app;

import gui.Gui;
import gui.MainController;
import javafx.application.Application;
import javafx.stage.Stage;

/**
 * Einstiegspunkt der Teleskopsteuerung.
 *
 * <p>JavaFX ruft {@link #start(Stage)} auf dem JavaFX Application Thread auf.
 * Diese Klasse enthält keine Kommunikations- oder Steuerungslogik: Sie
 * erzeugt die Komponenten, verknüpft ihre Referenzen und zeigt die Oberfläche.</p>
 */
public final class Main extends Application {

    /**
     * Initialisiert die Anwendung und verknüpft die Komponenten. JavaFX führt
     * diese Methode auf dem JavaFX Application Thread aus.
     *
     * @param stage das von JavaFX erzeugte Hauptfenster
     */
    @Override
    public void start(Stage stage) {
        Gui gui = new Gui(stage);
        MainController mainController = new MainController(gui);
        gui.setMainController(mainController);
        gui.show();
    }

    /** Startet JavaFX und damit die Anwendung. */
    public static void main(String[] args) {
        launch(args);
    }
}
