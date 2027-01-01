package communication.serial;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;

import com.fazecast.jSerialComm.SerialPort;
import com.fazecast.jSerialComm.SerialPortDataListener;
import com.fazecast.jSerialComm.SerialPortEvent;

import gui.MainController;

/**
 * Schnittstelle für die spätere Kommunikation mit dem ESP32.
 *
 * <p>
 * Eingehende Daten werden direkt an den {@link MainController} weitergegeben.
 * Eine spätere serielle Verbindung kann gelesene Daten über
 * {@link #acceptReceivedData(String)} einreichen.</p>
 */
public final class SerialInterpreter {

    /**
     * Zustände für Antworten, bei denen mehrere Zeilen folgen.
     */
    private enum AntwortZustand {
        KEINE,
        STATUS,
        PARAMS
    }

    /**
     * Empfänger für Daten- und Statusmeldungen in Richtung Anwendung.
     */
    private final MainController mainController;

    /**
     * Der aktuell verwendete serielle Port.
     */
    private SerialPort serialPort;

    /**
     * Daten werden erst verarbeitet, wenn eine vollständige Zeile vorliegt.
     */
    private final StringBuilder zeilenPuffer = new StringBuilder();

    /**
     * Aktuelle mehrzeilige Antwort.
     */
    private AntwortZustand antwortZustand = AntwortZustand.KEINE;

    /**
     * Verhindert mehrere Meldungen für denselben Verbindungsabbruch.
     */
    private boolean verbindungVerlorenGemeldet = false;

    /**
     * Bereits empfangene Werte des Statusblocks.
     */
    private boolean statusHomed;
    private boolean statusGotoActive;
    private boolean statusMoveActive;
    private boolean statusFollowActive;
    private boolean statusHomingActive;
    private int statusZeile = 0;

    /**
     * Bereits empfangene Werte des Parameterblocks.
     */
    private double maxSpeed;
    private double speed;
    private double acceleration;
    private double minPosPan;
    private double maxPosPan;
    private double minPosTilt;
    private double maxPosTilt;
    private double stepPerDegree;
    private int parameterZeile = 0;

    /**
     * Erstellt den Interpreter und verbindet ihn mit dem zentralen Controller.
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
    public synchronized boolean connect(SerialPort port) {
        Objects.requireNonNull(port, "port darf nicht null sein");

        // Alte Daten dürfen nicht in eine neue Verbindung übernommen werden.
        zeilenPuffer.setLength(0);
        antwortZustand = AntwortZustand.KEINE;
        parameterZeile = 0;
        statusZeile = 0;

        if (serialPort != null) {
            SerialPort alterPort = serialPort;
            alterPort.removeDataListener();
            serialPort = null;
            alterPort.closePort();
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

        // Der Listener liest Daten und erkennt einen verlorenen COM-Port.
        SerialPort portForListener = serialPort;
        portForListener.addDataListener(new SerialPortDataListener() {
            @Override
            public int getListeningEvents() {
                return SerialPort.LISTENING_EVENT_DATA_AVAILABLE
                        | SerialPort.LISTENING_EVENT_PORT_DISCONNECTED;
            }

            @Override
            public void serialEvent(SerialPortEvent event) {
                if ((event.getEventType() & SerialPort.LISTENING_EVENT_PORT_DISCONNECTED) != 0) {
                    verbindungVerloren(portForListener);
                    return;
                }

                if ((event.getEventType() & SerialPort.LISTENING_EVENT_DATA_AVAILABLE) != 0) {
                    leseEmpfangeneDaten(portForListener);
                }
            }
        });

        // Nach dem Öffnen wird Params gesendet. Damit initialisiert sich die GUI
        // mit den aktuellen ESP-Parametern.
        if (!sendCommand("Params")) {
            serialPort.removeDataListener();
            serialPort.closePort();
            serialPort = null;
            return false;
        }

        verbindungVerlorenGemeldet = false;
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

    /**
     * Schließt die aktuelle Verbindung, falls vorhanden.
     */
    public synchronized void disconnect() {
        if (serialPort != null) {
            SerialPort portToClose = serialPort;
            serialPort = null;
            portToClose.removeDataListener();
            portToClose.closePort();
        }
        zeilenPuffer.setLength(0);
        antwortZustand = AntwortZustand.KEINE;
        parameterZeile = 0;
        statusZeile = 0;
    }

    // -------------------------------------------------------------------------
    // Befehle, die an den ESP gesendet werden
    // -------------------------------------------------------------------------
    /**
     * Stoppt sofort und löscht den Homing-Status.
     */
    public void sendEStop() {
        sendCommand("E-Stop");
    }

    /**
     * Startet die Referenzfahrt.
     */
    public void startHoming() {
        sendCommand("Home");
    }

    /**
     * Fährt zu einer Zielposition.
     *
     * @param alt Höhe in Grad
     * @param az Azimut in Grad
     * @param speed Geschwindigkeit in Grad/s
     */
    public void sendGoto(double alt, double az, double speed) {
        // Das Protokoll erwartet zuerst Azimut, dann Höhe.
        sendSpeed(speed);
        sendCommand("Goto " + number(az) + " " + number(alt));
    }

    /**
     * Fügt einen zeitgesteuerten Bewegungspunkt zur Warteschlange hinzu.
     */
    public void sendMove(double startzeit, double endzeit, double azimut, double hoehe) {
        sendCommand("Move " + number(startzeit) + " " + number(endzeit)
                + " " + number(azimut) + " " + number(hoehe));
    }

    /**
     * Fährt die TILT-Achse nach oben.
     */
    public void sendAuf(double geschwindigkeit) {
        sendCommand("Auf " + number(geschwindigkeit));
    }

    /**
     * Fährt die TILT-Achse nach unten.
     */
    public void sendAb(double geschwindigkeit) {
        sendCommand("Ab " + number(geschwindigkeit));
    }

    /**
     * Fährt die PAN-Achse nach links.
     */
    public void sendLinks(double geschwindigkeit) {
        sendCommand("Links " + number(geschwindigkeit));
    }

    /**
     * Fährt die PAN-Achse nach rechts.
     */
    public void sendRechts(double geschwindigkeit) {
        sendCommand("Rechts " + number(geschwindigkeit));
    }

    /**
     * Hält kontrolliert an und leert die Bewegungswarteschlange.
     */
    public void sendStop() {
        sendCommand("Stop");
    }

    /**
     * Fordert den aktuellen Parameterblock an.
     */
    public void sendParams() {
        sendCommand("Params");
    }

    /**
     * Setzt die Standardgeschwindigkeit für beide Achsen.
     */
    public void sendSpeed(double geschwindigkeit) {
        sendCommand("Speed " + number(geschwindigkeit));
        try {
            Thread.sleep(50); // ESP32 benötigt etwas Zeit, um den Befehl zu verarbeiten
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Wandelt eine Zahl immer mit Punkt als Dezimaltrennzeichen um.
     */
    private String number(double wert) {
        return String.format(Locale.US, "%.6f", wert);
    }

    /**
     * Sendet einen Befehl mit LF als Zeilenende.
     */
    private boolean sendCommand(String befehl) {
        if (serialPort == null || !serialPort.isOpen()) {
            mainController.recieveFehler("Keine Verbindung zum ESP.");
            return false;
        }

        byte[] daten = (befehl + "\n").getBytes(StandardCharsets.UTF_8);
        int gesendet = serialPort.writeBytes(daten, daten.length);
        if (gesendet != daten.length) {
            mainController.recieveFehler("Befehl konnte nicht gesendet werden: " + befehl);
            return false;
        }
        return true;
    }

    // -------------------------------------------------------------------------
    // Verarbeitung empfangender Daten
    // -------------------------------------------------------------------------
    /**
     * Wird vom jSerialComm-Listener aufgerufen, wenn Daten verfügbar sind.
     */
    private synchronized void leseEmpfangeneDaten(SerialPort portForListener) {
        if (serialPort != portForListener || !portForListener.isOpen()) {
            return;
        }

        int anzahl = portForListener.bytesAvailable();
        if (anzahl <= 0) {
            return;
        }

        byte[] daten = new byte[anzahl];
        int gelesen = portForListener.readBytes(daten, anzahl);
        if (gelesen > 0) {
            acceptReceivedData(new String(daten, 0, gelesen, StandardCharsets.UTF_8));
        }
    }

    /**
     * Wird aufgerufen, wenn jSerialComm den Portverlust erkennt.
     */
    private synchronized void verbindungVerloren(SerialPort portForListener) {
        if (serialPort != portForListener || verbindungVerlorenGemeldet) {
            return;
        }
        verbindungVerlorenGemeldet = true;
        // Eine teilweise empfangene Zeile ist nicht vollständig und wird ignoriert.
        // Für die bessere Nachvollziehbarkeit wird trotzdem eine Fehlermeldung angezeigt.
        if (zeilenPuffer.length() > 0) {
            mainController.recieveFehler("Unvollständige Rückmeldung beim Verbindungsabbruch.");
        }

        portForListener.removeDataListener();
        portForListener.closePort();
        serialPort = null;
        zeilenPuffer.setLength(0);
        antwortZustand = AntwortZustand.KEINE;
        mainController.recieveVerbindungsabbruchTeleskop();
    }

    /**
     * Nimmt beliebige Datenstücke entgegen und verarbeitet erst vollständige
     * Zeilen. Dadurch bleiben auch getrennte Serial-Chunks korrekt.
     */
    public void acceptReceivedData(String daten) {
        Objects.requireNonNull(daten, "daten darf nicht null sein");
        zeilenPuffer.append(daten);

        int zeilenende;
        while ((zeilenende = zeilenPuffer.indexOf("\n")) >= 0) {
            String zeile = zeilenPuffer.substring(0, zeilenende);
            zeilenPuffer.delete(0, zeilenende + 1);
            zeile = zeile.replace("\r", "").trim();

            if (zeile.length() > 95) {
                mainController.recieveFehler("Rückmeldung ist länger als 95 Zeichen.");
                continue;
            }
            if (!zeile.isEmpty()) {
                verarbeiteZeile(zeile);
            }
        }
    }

    /**
     * Verarbeitet eine vollständige Antwortzeile.
     */
    private void verarbeiteZeile(String zeile) {
        String klein = zeile.toLowerCase(Locale.ROOT);

        // Bewegungsfehler enden in der Regel mit "!". Auch -ERR ist ein
        // Syntax-/Befehlsfehler des ESP.
        if (klein.endsWith("!") || klein.equals("-err") || klein.equals("+err")) {
            mainController.recieveFehler(zeile);
            antwortZustand = AntwortZustand.KEINE;
            return;
        }

        // Ein neuer +PARAMS-Marker startet den Parameterblock neu.
        // Das zusätzliche Zeichen vor +PARAMS kann von einem alten Serial-Puffer
        // stammen. Ein zweites +PARAMS wird dadurch ebenfalls sauber akzeptiert.
        if (klein.endsWith("+params")) {
            antwortZustand = AntwortZustand.PARAMS;
            parameterZeile = 0;
            return;
        }

        // Ein neuer +STATUS-Marker startet den Statusblock neu.
        if (klein.endsWith("+status")) {
            antwortZustand = AntwortZustand.STATUS;
            statusZeile = 0;
            return;
        }

        // Mehrzeilige Statusantwort.
        if (antwortZustand == AntwortZustand.STATUS) {
            verarbeiteStatusZeile(klein);
            return;
        }

        // Mehrzeilige Parameterantwort.
        if (antwortZustand == AntwortZustand.PARAMS) {
            verarbeiteParameterZeile(klein);
            return;
        }

        if (klein.startsWith("pan:")) {
            verarbeitePosition(klein);
            return;
        }

        if (klein.equals("+homed")) {
            mainController.recieveHomingFinished();
            return;
        }

        // Noch keine Methode vorhanden: +OK ist die direkte Bestätigung.
        if (klein.equals("+ok")) {
            return;
        }

        // Noch keine Methode vorhanden: +DONE meldet Bewegungsende.
        if (klein.equals("+done")) {
            return;
        }

        // Unbekannte Antwort: Kommentarplatz für eine spätere Methode.
        // Noch keine Methode vorhanden für: " + zeile
    }

    /**
     * Wertet eine Zeile des Statusblocks aus.
     */
    private void verarbeiteStatusZeile(String klein) {
        statusZeile++;

        try {
            if (klein.startsWith("homed:")) {
                statusHomed = parseBool(klein, "homed");
            } else if (klein.startsWith("gotoactive:")) {
                statusGotoActive = parseBool(klein, "gotoactive");
            } else if (klein.startsWith("moveactive:")) {
                statusMoveActive = parseBool(klein, "moveactive");
            } else if (klein.startsWith("followactive:")) {
                statusFollowActive = parseBool(klein, "followactive");
            } else if (klein.startsWith("homingactive:")) {
                statusHomingActive = parseBool(klein, "homingactive");
            } else {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException fehler) {
            mainController.recieveFehler("Ungültige Statuszeile: " + klein);
            antwortZustand = AntwortZustand.KEINE;
            return;
        }

        if (statusZeile == 5) {
            mainController.recieveStatus(statusHomed, statusGotoActive,
                    statusMoveActive, statusFollowActive, statusHomingActive);
            antwortZustand = AntwortZustand.KEINE;
        }
    }

    /**
     * Wertet eine Zeile des Parameterblocks aus.
     */
    private void verarbeiteParameterZeile(String klein) {
        if (klein.equals("+ok")) {
            mainController.recieveParams(maxSpeed, speed, acceleration,
                    minPosPan, maxPosPan, minPosTilt, maxPosTilt, stepPerDegree);
            antwortZustand = AntwortZustand.KEINE;
            return;
        }

        parameterZeile++;
        try {
            if (klein.startsWith("max_speed:")) {
                maxSpeed = parseDouble(klein, "max_speed");
            } else if (klein.startsWith("speed:")) {
                speed = parseDouble(klein, "speed");
            } else if (klein.startsWith("acceleration:")) {
                acceleration = parseDouble(klein, "acceleration");
            } else if (klein.startsWith("minpospan:")) {
                minPosPan = parseDouble(klein, "minpospan");
            } else if (klein.startsWith("maxpospan:")) {
                maxPosPan = parseDouble(klein, "maxpospan");
            } else if (klein.startsWith("minpostilt:")) {
                minPosTilt = parseDouble(klein, "minpostilt");
            } else if (klein.startsWith("maxpostilt:")) {
                maxPosTilt = parseDouble(klein, "maxpostilt");
            } else if (klein.startsWith("stepperdegree:")) {
                stepPerDegree = parseDouble(klein, "stepperdegree");
            } else {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException fehler) {
            mainController.recieveFehler("Ungültiger Parameter: " + klein);
            antwortZustand = AntwortZustand.KEINE;
        }
    }

    /**
     * Wertet die Positionsantwort "Pan: ... Tilt: ..." aus.
     */
    private void verarbeitePosition(String klein) {
        try {
            int tiltStart = klein.indexOf("tilt:");
            if (tiltStart < 0) {
                throw new NumberFormatException();
            }

            String panText = klein.substring("pan:".length(), tiltStart).trim();
            String tiltText = klein.substring(tiltStart + "tilt:".length()).trim();
            double azimut = Double.parseDouble(panText.split("\\s+")[0]);
            double hoehe = Double.parseDouble(tiltText.split("\\s+")[0]);
            mainController.recievePosition(hoehe, azimut);
        } catch (NumberFormatException fehler) {
            mainController.recieveFehler("Ungültige Positionsantwort: " + klein);
        }
    }

    /**
     * Liest einen Boolean-Wert aus einer Statuszeile.
     */
    private boolean parseBool(String klein, String name) {
        String wert = klein.substring(name.length() + 1).trim();
        if ("0".equals(wert)) {
            return false;
        }
        if ("1".equals(wert)) {
            return true;
        }
        throw new NumberFormatException();
    }

    /**
     * Liest die erste Zahl hinter einem Doppelpunkt.
     */
    private double parseDouble(String klein, String name) {
        String wert = klein.substring(name.length() + 1).trim();
        return Double.parseDouble(wert.split("\\s+")[0]);
    }
}
