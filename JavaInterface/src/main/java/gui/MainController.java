package gui;

import com.fazecast.jSerialComm.SerialPort;

import communication.serial.SerialInterpreter;
import communication.stellarium.StellariumAPI;

/**
 * Vermittelt zwischen der JavaFX-Ansicht und den beiden
 * Kommunikationskomponenten.
 *
 * <p>
 * Spätere GUI-Aktionen erhalten über diese Klasse Zugriff auf
 * {@link SerialInterpreter} und {@link StellariumAPI}. Umgekehrt rufen die
 * Kommunikationskomponenten die öffentlichen Benachrichtigungsmethoden dieser
 * Klasse auf.</p>
 */
public class MainController {

    private boolean isConnected = false;
    private boolean isHomed = false;
    private double maxSpeed;
    private double speed;
    private double acceleration;
    private double minPosPan;
    private double maxPosPan;
    private double minPosTilt;
    private double maxPosTilt;
    private double stepPerDegree;

    /**
     * Die Ansicht, die ausschließlich auf dem JavaFX Application Thread
     * geändert wird.
     */
    private final Gui gui;

    /**
     * Schnittstelle zur seriellen Kommunikation.
     */
    private SerialInterpreter serialInterpreter;

    /**
     * Schnittstelle zur Stellarium-Kommunikation.
     */
    private StellariumAPI stellariumAPI;

    /**
     * Erstellt den Vermittler für die angegebene Ansicht.
     *
     * @param gui die JavaFX-Ansicht der Anwendung
     */
    public MainController(Gui gui) {
        this.gui = gui;
        serialInterpreter = new SerialInterpreter(this);
        stellariumAPI = new StellariumAPI(this);
    }

    // -------------------------------------------------------------------------
    // Initialisierung der Verbindungen zu Stellarium und ESP
    // -------------------------------------------------------------------------
    // sendet den VErbindungsbefehl mit Port an SerialInterpreter
    public boolean connectTelescope(SerialPort port) {
        boolean connected = serialInterpreter.connect(port);
        isConnected = connected; 
        return connected;
    }

    // -------------------------------------------------------------------------
    // Kommunikation der parameter und Statusmeldungen zwischen Serial Interpreter und GUI
    // -------------------------------------------------------------------------

    // sendet und setzt die Parameter nach empfang der Parameter vom SerialInterpreter
    public void recieveParams(double maxSpeed, double speed, double acceleration, double minPosPan, double maxPosPan,
            double minPosTilt, double maxPosTilt, double stepPerDegree) {
        gui.initTelescopeParams(maxSpeed, speed, minPosPan, maxPosPan, minPosTilt, maxPosTilt);
        isConnected = true;
        this.maxSpeed = maxSpeed;
        this.speed = speed;
        this.acceleration = acceleration;
        this.minPosPan = minPosPan;
        this.maxPosPan = maxPosPan;
        this.minPosTilt = minPosTilt;
        this.maxPosTilt = maxPosTilt;
        this.stepPerDegree = stepPerDegree;
    }

    // empfängt den Status und sendet ihn an die GUI
    public void recieveStatus(boolean homed, boolean gotoActive, boolean moveActive, boolean followActive) {
        int status = 1;
        if (gotoActive || moveActive) {
            status = 4;
        }
        if (followActive) {
            status = 3;
        }
        gui.statSetStatus(status);

        gui.statReferenziert(homed);
    }

    public void recievePosition(double alt, double az) {
        gui.setPosition(alt, az);
    }

    public void recieveFehler(String fehlermeldung) {
        gui.appendFeedback("FEHLER: " + fehlermeldung);
    }

    
    // sendet und bearbeitet den E-Stop befehl an GUI und SerialInterpreter
    public void eStop() {
        serialInterpreter.sendEStop();
        gui.statSetStatus(5);
        gui.statReferenziert(false);
        gui.enablePositionen(false);
        gui.enableTabs(false);
        gui.enableSteuerkreuz(false);
    }

    public void startHoming() {
        gui.statSetStatus(2);
        serialInterpreter.startHoming();
    }

    public void HomingFinished() {
        gui.statSetStatus(1);
        gui.enableAllControls(true);
        isHomed = true;
        gui.statReferenziert(true);
    }
}
