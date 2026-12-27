package gui;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

import communication.serial.SerialInterpreter;
import communication.stellarium.StellariumAPI;
import javafx.application.Platform;

/**
 * Vermittelt zwischen der JavaFX-Ansicht und den beiden
 * Kommunikationskomponenten.
 *
 * <p>Spätere GUI-Aktionen erhalten über diese Klasse Zugriff auf
 * {@link SerialInterpreter} und {@link StellariumAPI}. Umgekehrt rufen die
 * beiden Worker-Threads die öffentlichen Benachrichtigungsmethoden dieser
 * Klasse auf. Diese leitet GUI-Änderungen mit {@link Platform#runLater(Runnable)}
 * auf den JavaFX Application Thread weiter.</p>
 */
public final class MainController {

    /** Die Ansicht, die ausschließlich auf dem JavaFX Application Thread geändert wird. */
    private final Gui gui;

    /**
     * Atomar veröffentlichte Referenzen auf beide Kommunikationskomponenten.
     * Sie werden genau einmal vor dem Start der Worker-Threads gesetzt.
     */
    private volatile CommunicationComponents communicationComponents;

    /** Verhindert, dass beim Schließen weitere GUI-Aufgaben eingeplant werden. */
    private final AtomicBoolean acceptsGuiUpdates = new AtomicBoolean(true);

    /**
     * Erstellt den Vermittler für die angegebene Ansicht.
     *
     * @param gui die JavaFX-Ansicht der Anwendung
     */
    public MainController(Gui gui) {
        this.gui = Objects.requireNonNull(gui, "gui darf nicht null sein");
    }

    /**
     * Verbindet den Controller einmalig mit den bereits erzeugten
     * Kommunikationskomponenten. {@code Main} ruft diese Methode während der
     * Initialisierung und vor dem Start ihrer Threads auf.
     *
     * @param serialInterpreter Schnittstelle zur ESP32-Kommunikation
     * @param stellariumAPI Schnittstelle zur Stellarium-Kommunikation
     * @throws IllegalStateException wenn die Komponenten bereits verbunden sind
     */
    public synchronized void connectCommunicationComponents(
            SerialInterpreter serialInterpreter, StellariumAPI stellariumAPI) {
        if (communicationComponents != null) {
            throw new IllegalStateException("Kommunikationskomponenten wurden bereits verbunden");
        }
        communicationComponents = new CommunicationComponents(
                Objects.requireNonNull(serialInterpreter, "serialInterpreter darf nicht null sein"),
                Objects.requireNonNull(stellariumAPI, "stellariumAPI darf nicht null sein"));
    }

    /**
     * Liefert die Komponente, an die eine spätere GUI Befehle für den ESP32
     * direkt übergeben kann. Der Aufruf erfolgt typischerweise auf dem JavaFX
     * Application Thread; die zurückgegebene Komponente ist selbst
     * threadsicher für ihre öffentlichen Übergabemethoden.
     *
     * @return der verbundene SerialInterpreter
     */
    public SerialInterpreter serialInterpreter() {
        return components().serialInterpreter();
    }

    /**
     * Liefert die Komponente, an die eine spätere GUI Stellarium-Anfragen
     * direkt übergeben kann.
     *
     * @return die verbundene StellariumAPI
     */
    public StellariumAPI stellariumAPI() {
        return components().stellariumAPI();
    }

    /**
     * Nimmt unveränderte Daten aus dem SerialInterpreter entgegen.
     *
     * <p>Der Aufruf findet auf dessen Hintergrundthread statt. Die eigentliche
     * GUI-Aktualisierung wird deshalb auf dem JavaFX Application Thread
     * eingeplant.</p>
     *
     * @param data die empfangenen seriellen Daten
     */
    public void onSerialDataReceived(String data) {
        Objects.requireNonNull(data, "data darf nicht null sein");
        updateGui(() -> gui.showSerialDataReceived(data));
    }

    /**
     * Nimmt Informationen aus der StellariumAPI entgegen.
     *
     * <p>Der Aufruf findet auf deren Hintergrundthread statt. Die eigentliche
     * GUI-Aktualisierung wird deshalb auf dem JavaFX Application Thread
     * eingeplant.</p>
     *
     * @param information die von Stellarium gelieferte Information
     */
    public void onStellariumInformationReceived(String information) {
        Objects.requireNonNull(information, "information darf nicht null sein");
        updateGui(() -> gui.showStellariumInformationReceived(information));
    }

    /**
     * Schließt die GUI-Seite des Controllers. {@code Main} ruft dies beim
     * Anwendungsende auf, bevor die Worker-Komponenten beendet werden.
     */
    public void shutdown() {
        acceptsGuiUpdates.set(false);
    }

    /** Führt eine GUI-Änderung sofort oder über die JavaFX-Ereigniswarteschlange aus. */
    private void updateGui(Runnable update) {
        if (!acceptsGuiUpdates.get()) {
            return;
        }
        if (Platform.isFxApplicationThread()) {
            update.run();
            return;
        }
        try {
            Platform.runLater(() -> {
                if (acceptsGuiUpdates.get()) {
                    update.run();
                }
            });
        } catch (IllegalStateException ignored) {
            // JavaFX wurde bereits beendet; eine Anzeige ist dann nicht mehr möglich.
        }
    }

    /** Liefert die während der Initialisierung atomar gesetzten Komponenten. */
    private CommunicationComponents components() {
        CommunicationComponents components = communicationComponents;
        if (components == null) {
            throw new IllegalStateException("Kommunikationskomponenten sind noch nicht verbunden");
        }
        return components;
    }

    /** Bündelt beide Referenzen, damit sie für Leser nur gemeinsam sichtbar werden. */
    private record CommunicationComponents(SerialInterpreter serialInterpreter, StellariumAPI stellariumAPI) {
    }

 








}
