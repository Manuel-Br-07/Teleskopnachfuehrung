package gui;

import java.util.Objects;

import com.fazecast.jSerialComm.SerialPort;

import communication.serial.SerialInterpreter;
import communication.stellarium.StellariumAPI;
import javafx.application.Platform;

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

    private boolean isConnectedSerial = false;
    private boolean isConnectedStellarium = false;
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
    private final MainGui gui;

    /**
     * Schnittstelle zur seriellen Kommunikation.
     */
    private SerialInterpreter serialInterpreter;

    /**
     * Schnittstelle zur Stellarium-Kommunikation.
     */
    private StellariumAPI stellariumAPI;

    /**
     * Controller für die eingebundenen Tabs.
     */
    private SetupTabController setupTabController;
    private StellariumControllTabController stellariumControllTabController;

    /**
     * Erstellt den Vermittler für die angegebene Ansicht.
     *
     * @param gui die JavaFX-Ansicht der Anwendung
     */
    public MainController(MainGui gui) {
        this.gui = gui;
        serialInterpreter = new SerialInterpreter(this);
        stellariumAPI = new StellariumAPI(this);
    }

    /**
     * Verknüpft den Setup-Tab-Controller mit diesem Vermittler.
     */
    public void setSetupTabController(SetupTabController setupTabController) {
        this.setupTabController = Objects.requireNonNull(setupTabController,
                "setupTabController darf nicht null sein");
    }

    /**
     * Verknüpft den Stellarium-Tab-Controller mit diesem Vermittler.
     */
    public void setStellariumControllTabController(
            StellariumControllTabController stellariumControllTabController) {
        this.stellariumControllTabController = Objects.requireNonNull(
                stellariumControllTabController,
                "stellariumControllTabController darf nicht null sein");
    }

    // -------------------------------------------------------------------------
    // Initialisierung der Verbindungen zu Stellarium und ESP
    // -------------------------------------------------------------------------
    // sendet den VErbindungsbefehl mit Port an SerialInterpreter
    public boolean connectTelescope(SerialPort port) {
        boolean connected = serialInterpreter.connect(port);
        isConnectedSerial = connected;
        return connected;
    }

    /**
     * Schließt die serielle Verbindung beim Beenden der Anwendung.
     */
    public void disconnectTelescope() {
        serialInterpreter.disconnect();
        isConnectedSerial = false;
        isHomed = false;
    }

    public void recieveVerbindungsabbruchTeleskop() {
        isConnectedSerial = false;
        isHomed = false;
        Platform.runLater(gui::handleVerbindungsabbruchTeleskop);
    }

    // -------------------------------------------------------------------------
    // Kommunikation der parameter und Statusmeldungen zwischen Serial Interpreter und GUI
    // -------------------------------------------------------------------------
    // sendet und setzt die Parameter nach empfang der Parameter vom SerialInterpreter
    public void recieveParams(double maxSpeed, double speed, double acceleration, double minPosPan, double maxPosPan,
            double minPosTilt, double maxPosTilt, double stepPerDegree) {
        Platform.runLater(()
                -> gui.initTelescopeParams(maxSpeed, speed, minPosPan, maxPosPan, minPosTilt, maxPosTilt));
        isConnectedSerial = true;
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
    public void recieveStatus(boolean homed, boolean gotoActive, boolean moveActive, boolean followActive, boolean homingActive) {
        int status = homed ? 1 : 0;
        if (gotoActive || moveActive) {
            status = 4;
        }
        if (followActive) {
            status = 3;
        }
        if (homingActive) {
            status = 2;
        }
        final int statusForGui = status;
        Platform.runLater(() -> {
            gui.statSetStatus(statusForGui);
            gui.statReferenziert(homed);
        });
        isHomed = homed;
    }

    public void recievePosition(double alt, double az) {
        Platform.runLater(() -> gui.setPosition(alt, az));
    }

    public void recieveFehler(String fehlermeldung) {
        Platform.runLater(() -> gui.appendFeedback("FEHLER: " + fehlermeldung));
    }

    // sendet und bearbeitet den E-Stop befehl an GUI und SerialInterpreter
    public void eStop() {
        serialInterpreter.sendEStop();
        Platform.runLater(() -> {
            gui.statSetStatus(0);
            gui.statReferenziert(false);
            gui.enablePositionen(false);
            gui.enableTabs(false);
            gui.enableSteuerkreuz(false);
        });
    }

    public void startHoming() {
        Platform.runLater(() -> gui.statSetStatus(2));
        serialInterpreter.startHoming();
        gui.statSetStatus(2);
    }

    public void recieveHomingFinished() {
        Platform.runLater(() -> {
            gui.statSetStatus(1);
            gui.enableAllControls(true);
            gui.statReferenziert(true);
        });
        isHomed = true;
    }

    public void sendGoto(double alt, double az, double speed) {
        serialInterpreter.sendGoto(alt, az, speed);
    }

    public void moveDirection(String direction, double speed) {
        switch (direction) {
            case "links":
                serialInterpreter.sendLinks(speed);
                break;
            case "rechts":
                serialInterpreter.sendRechts(speed);
                break;
            case "auf":
                serialInterpreter.sendAuf(speed);
                break;
            case "ab":
                serialInterpreter.sendAb(speed);
                break;
            case "stop":
                serialInterpreter.sendStop();
                break;
            default:
                gui.appendFeedback("Ungültige Richtung: " + direction);
        }
    }

    // -------------------------------------------------------------------------
    // get- & setmethoden
    // -------------------------------------------------------------------------
    public boolean isConnectedSerial() {
        return isConnectedSerial;
    }

    public boolean isConnectedStellarium() {
        return isConnectedStellarium;
    }
}
