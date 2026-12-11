package communication.serial;

import gui.MainController;

import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * Hintergrundkomponente für die spätere Kommunikation mit dem ESP32.
 *
 * <p>Die Klasse implementiert {@link Runnable}, damit {@code Main} sie auf
 * einem eigenen normalen Java-Thread ausführen kann. Dieser Thread wartet
 * blockierend auf Rohdaten und leitet jedes Element unverändert an den
 * {@link MainController} weiter. Eine spätere serielle Verbindung speist ihre
 * gelesenen Daten über {@link #acceptReceivedData(String)} ein. Dadurch bleibt
 * das JavaFX-GUI vollständig unabhängig von blockierenden Leseoperationen.</p>
 */
public final class SerialInterpreter implements Runnable {

    /** Thread-sichere Übergabe zwischen einer späteren seriellen Verbindung und dem Worker-Thread. */
    private final BlockingQueue<String> receivedData = new LinkedBlockingQueue<>();

    /** Empfänger für Daten- und Statusmeldungen in Richtung Anwendung. */
    private final MainController mainController;

    /** Steuert die Lebensdauer des Worker-Threads und ist threadübergreifend sichtbar. */
    private volatile boolean running = true;

    /** Der aktuell wartende Thread; wird beim Herunterfahren unterbrochen. */
    private volatile Thread workerThread;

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
     * Wartet blockierend auf eingehende Rohdaten und meldet sie an den
     * Controller. Diese Methode wird ausschließlich vom durch {@code Main}
     * gestarteten Serial-Thread ausgeführt.
     *
     * <p>Beim Herunterfahren unterbricht {@link #shutdown()} das Warten in
     * {@link BlockingQueue#take()}, sodass der Thread nicht hängen bleibt.</p>
     */
    @Override
    public void run() {
        workerThread = Thread.currentThread();
        try {
            while (running) {
                try {
                    String data = receivedData.take();
                    if (running) {
                        mainController.onSerialDataReceived(data);
                    }
                } catch (InterruptedException interrupted) {
                    if (running) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
            }
        } finally {
            workerThread = null;
        }
    }

    /**
     * Übergibt von einer späteren seriellen Verbindung gelesene Rohdaten an
     * den Interpreter. Die Methode kann gleichzeitig mit {@link #run()} und
     * von einem beliebigen Nicht-GUI-Thread aufgerufen werden.
     *
     * @param data die unverändert gelesenen Daten
     * @return {@code true}, wenn die Daten für die Verarbeitung angenommen
     *         wurden; {@code false} nach Beginn des Herunterfahrens
     */
    public boolean acceptReceivedData(String data) {
        Objects.requireNonNull(data, "data darf nicht null sein");
        if (!running) {
            return false;
        }
        return receivedData.offer(data);
    }

    /**
     * Fordert den Worker-Thread zum Beenden auf. Sie kann vom JavaFX
     * Application Thread während des Schließens aufgerufen werden und
     * unterbricht das blockierende Warten unverzüglich.
     */
    public void shutdown() {
        running = false;
        Thread thread = workerThread;
        if (thread != null) {
            thread.interrupt();
        }
    }
}
