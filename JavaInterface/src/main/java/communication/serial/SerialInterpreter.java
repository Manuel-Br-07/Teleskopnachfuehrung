package communication.serial;

import gui.MainController;

import java.util.Objects;

/**
 * Schnittstelle für die spätere Kommunikation mit dem ESP32.
 *
 * <p>Eingehende Daten werden direkt an den {@link MainController} weitergegeben.
 * Eine spätere serielle Verbindung kann gelesene Daten über
 * {@link #acceptReceivedData(String)} einreichen.</p>
 */
public final class SerialInterpreter {

    /** Empfänger für Daten- und Statusmeldungen in Richtung Anwendung. */
    private final MainController mainController;

    /**
     * Erstellt den Interpreter und verbindet ihn mit dem zentralen
     * Controller.
     *
     * @param mainController Empfänger von eingehenden seriellen Daten
     */
    public SerialInterpreter(MainController mainController) {
        this.mainController = Objects.requireNonNull(mainController, "mainController darf nicht null sein");
    }

    /**
     * Übergibt von einer späteren seriellen Verbindung gelesene Rohdaten an
     * den Interpreter.
     *
     * @param data die unverändert gelesenen Daten
     */
    public void acceptReceivedData(String data) {
        mainController.onSerialDataReceived(
                Objects.requireNonNull(data, "data darf nicht null sein"));
    }
}
