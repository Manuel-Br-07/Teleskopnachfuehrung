package gui;

import javafx.application.Platform;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.util.Objects;

/**
 * Minimaler JavaFX-Teil der Anwendung.
 *
 * <p>Die Klasse erzeugt bewusst nur ein leeres Fenster. Sie ist der Ort, an
 * dem später Darstellung und Benutzerinteraktion ergänzt werden, während
 * {@link MainController} die Vermittlung zur Kommunikation übernimmt.</p>
 *
 * <p>Alle Methoden dieser Klasse werden auf dem JavaFX Application Thread
 * ausgeführt. Der {@code MainController} stellt dies für Benachrichtigungen
 * aus Hintergrundthreads sicher.</p>
 */
public final class Gui {

    /** Das von JavaFX bereitgestellte Hauptfenster der Anwendung. */
    private final Stage stage;

    /**
     * Erstellt die noch leere Ansicht für das gegebene Hauptfenster.
     *
     * @param stage das von {@code Application.start} erhaltene JavaFX-Fenster
     */
    public Gui(Stage stage) {
        this.stage = Objects.requireNonNull(stage, "stage darf nicht null sein");
    }

    /**
     * Zeigt das leere Grundfenster an.
     *
     * <p>Diese Methode wird beim Start durch {@code Main} auf dem JavaFX
     * Application Thread aufgerufen. Die leere {@link Group} ist lediglich
     * die technisch erforderliche Wurzel einer {@link Scene}; sie enthält
     * absichtlich keine Steuerelemente oder Layouts.</p>
     */
    public void show() {
        requireApplicationThread();
        stage.setTitle("Teleskopsteuerung");
        stage.setScene(new Scene(new Group(), 800, 600));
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
