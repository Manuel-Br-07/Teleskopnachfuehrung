package communication.serial;

import java.util.Objects;

import com.fazecast.jSerialComm.SerialPort;

import gui.MainController;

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

    /** Der aktuell verwendete serielle Port. */
    private SerialPort serialPort;

    /**
     * Erstellt den Interpreter und verbindet ihn mit dem zentralen
     * Controller.
     *
     */
    public SerialInterpreter(MainController mainController) {
        this.mainController = mainController;
    }

    /**
     * Konfiguriert und öffnet den angegebenen COM-Port.
     *
     * @param port zu öffnender COM-Port
     * @return {@code true}, wenn der Port geöffnet wurde
     */
    public boolean connect(SerialPort port) {
        Objects.requireNonNull(port, "port darf nicht null sein");

        if (serialPort != null) {
            if (serialPort.isOpen()) {
                serialPort.closePort();
            }
        }

        serialPort = port;
        serialPort.setBaudRate(115200);
        serialPort.setNumDataBits(8);
        serialPort.setNumStopBits(SerialPort.ONE_STOP_BIT);
        serialPort.setParity(SerialPort.NO_PARITY);
        if (!serialPort.openPort()) {
            serialPort = null;
            return false;
        }

        return true;
    }

    /**
     * Prüft, ob der aktuell verwendete Port geöffnet ist.
     *
     * @return {@code true}, wenn eine Verbindung besteht
     */
    public boolean isConnected() {
        return serialPort != null && serialPort.isOpen();
    }

    /** Schließt die aktuelle Verbindung, falls vorhanden. */
    public void disconnect() {
        if (serialPort != null) {
            if (serialPort.isOpen()) {
                serialPort.closePort();
            }
        }
        serialPort = null;
    }

    // -------------------------------------------------------------------------
    // Befehle, die an den ESP gesendet werden
    // -------------------------------------------------------------------------

    public void sendEStop() {
        
    }
    
    public void startHoming() {

    }
}
