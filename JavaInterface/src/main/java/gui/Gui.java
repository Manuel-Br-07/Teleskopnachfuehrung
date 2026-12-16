package gui;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;
import java.util.Objects;

/**
 * Minimaler JavaFX-Teil der Anwendung.
 *
 * <p>Die Klasse lädt die Oberfläche aus der FXML-Datei und stellt sie in der
 * von JavaFX bereitgestellten Stage dar. {@link MainController} übernimmt
 * weiterhin die Vermittlung zur Kommunikation.</p>
 *
 * <p>Alle Methoden dieser Klasse werden auf dem JavaFX Application Thread
 * ausgeführt. Der {@code MainController} stellt dies für Benachrichtigungen
 * aus Hintergrundthreads sicher.</p>
 */
public final class Gui {

    /** Das von JavaFX bereitgestellte Hauptfenster der Anwendung. */
    private final Stage stage;

    /**
     * Erstellt die Ansicht für das gegebene Hauptfenster.
     *
     * @param stage das von {@code Application.start} erhaltene JavaFX-Fenster
     */
    public Gui(Stage stage) {
        this.stage = Objects.requireNonNull(stage, "stage darf nicht null sein");
    }

    /**
     * Lädt {@code MainGUI.fxml} und zeigt dessen Wurzelkomponente an.
     *
     * <p>Diese Methode wird beim Start durch {@code Main} auf dem JavaFX
     * Application Thread aufgerufen.</p>
     */
    public void show() {
        requireApplicationThread();
        stage.setTitle("Teleskopsteuerung");
        try {
            FXMLLoader loader = new FXMLLoader(
                    Objects.requireNonNull(
                            Gui.class.getResource("/fxml/MainGUI.fxml"),
                            "FXML-Ressource /fxml/MainGUI.fxml wurde nicht gefunden"));
            Parent root = loader.load();
            stage.setScene(new Scene(root));
        } catch (IOException exception) {
            throw new IllegalStateException("FXML-Datei /fxml/MainGUI.fxml konnte nicht geladen werden", exception);
        }
        stage.show();
    }

    /**
     * Macht einen Eingang von der seriellen Kommunikation am Fenstertitel
     * sichtbar. Die Daten selbst werden nicht interpretiert oder dargestellt,
     * weil dafür noch kein Protokoll und kein GUI festgelegt sind.
     *
     * @param data die vom SerialInterpreter unverändert gemeldeten Daten
     */
    void showSerialDataReceived(String data) {
        Objects.requireNonNull(data, "data darf nicht null sein");
        requireApplicationThread();
        stage.setTitle("Teleskopsteuerung – serielle Daten empfangen");
    }

    /**
     * Macht einen Eingang von Stellarium am Fenstertitel sichtbar. Die Daten
     * bleiben unverändert, bis eine konkrete Stellarium-Anbindung und ein GUI
     * festgelegt sind.
     *
     * @param information die von der StellariumAPI gemeldete Information
     */
    void showStellariumInformationReceived(String information) {
        Objects.requireNonNull(information, "information darf nicht null sein");
        requireApplicationThread();
        stage.setTitle("Teleskopsteuerung – Stellarium-Daten empfangen");
    }

    /** Stellt sicher, dass JavaFX-Elemente nicht aus einem Worker-Thread geändert werden. */
    private void requireApplicationThread() {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("GUI-Zugriff ist nur auf dem JavaFX Application Thread erlaubt");
        }
    }
}
