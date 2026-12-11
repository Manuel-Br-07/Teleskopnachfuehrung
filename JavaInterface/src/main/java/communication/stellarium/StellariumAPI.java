package communication.stellarium;

import gui.MainController;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Hintergrundkomponente für die spätere Kommunikation mit Stellarium.
 *
 * <p>Die Klasse implementiert {@link Runnable}, damit alle späteren
 * Stellarium-Aufgaben auf einem eigenen normalen Java-Thread laufen und das
 * JavaFX-GUI nicht blockieren. Einzelne Aufgaben werden über
 * {@link #submitRequest(Runnable)} eingereiht. Eine optionale periodische
 * Aufgabe wird vom selben Worker ausgeführt; dafür wird kein weiterer Thread
 * erzeugt.</p>
 *
 * <p>Die Klasse legt absichtlich weder Endpunkte noch Anfrage- oder
 * Antwortformate fest. Spätere Stellarium-Kommunikation wird als konkrete
 * Aufgabe eingereiht und meldet erhaltene Informationen über
 * {@link #reportReceivedInformation(String)} an den Controller.</p>
 */
public final class StellariumAPI implements Runnable {

    /** Warteschlange für einzelne, vom GUI oder anderer Anwendungslogik ausgelöste Arbeiten. */
    private final BlockingQueue<Runnable> requests = new LinkedBlockingQueue<>();

    /** Empfänger von Stellarium-Informationen in Richtung JavaFX-Anwendung. */
    private final MainController mainController;

    /** Steuert die Lebensdauer des Worker-Threads und ist threadübergreifend sichtbar. */
    private volatile boolean running = true;

    /** Aktuelle periodische Aufgabe einschließlich ihres Intervalls; {@code null} bedeutet deaktiviert. */
    private volatile Polling polling;

    /** Der wartende Worker-Thread; wird beim Herunterfahren unterbrochen. */
    private volatile Thread workerThread;

    /**
     * Erstellt die Stellarium-Komponente und verbindet sie mit dem zentralen
     * Controller.
     *
     * @param mainController Empfänger später eingehender Stellarium-Daten
     */
    public StellariumAPI(MainController mainController) {
        this.mainController = Objects.requireNonNull(mainController, "mainController darf nicht null sein");
    }

    /**
     * Verarbeitet einzelne und, falls konfiguriert, periodische Aufgaben auf
     * dem Stellarium-Hintergrundthread. Das blockierende Warten mit
     * {@link BlockingQueue#poll(long, TimeUnit)} vermeidet Busy Waiting.
     */
    @Override
    public void run() {
        workerThread = Thread.currentThread();
        long nextPollingNanos = Long.MAX_VALUE;
        Polling activePolling = null;
        try {
            while (running) {
                Polling configuredPolling = polling;
                if (configuredPolling != activePolling) {
                    activePolling = configuredPolling;
                    nextPollingNanos = activePolling == null
                            ? Long.MAX_VALUE
                            : System.nanoTime() + activePolling.intervalNanos();
                }

                RequestWait requestWait = waitForRequest(nextPollingNanos);
                if (!running) {
                    break;
                }
                if (requestWait.interrupted()) {
                    // Eine Konfigurationsänderung wurde gemeldet; die neue Konfiguration wird oben eingelesen.
                    continue;
                }
                Runnable request = requestWait.request();
                if (request != null) {
                    execute(request);
                    continue;
                }
                if (activePolling != null) {
                    execute(activePolling.action());
                    nextPollingNanos = System.nanoTime() + activePolling.intervalNanos();
                }
            }
        } finally {
            workerThread = null;
        }
    }

    /**
     * Reiht eine einzelne spätere Stellarium-Anfrage ein. Die Aufgabe läuft
     * auf dem Stellarium-Hintergrundthread, niemals auf dem JavaFX Application
     * Thread.
     *
     * @param request auszuführende Anfrage einschließlich ihrer späteren
     *                Verbindungs- und Antwortbehandlung
     * @return {@code true}, wenn die Anfrage angenommen wurde; {@code false}
     *         nach Beginn des Herunterfahrens
     */
    public boolean submitRequest(Runnable request) {
        Objects.requireNonNull(request, "request darf nicht null sein");
        if (!running) {
            return false;
        }
        return requests.offer(request);
    }

    /**
     * Aktiviert oder ersetzt eine regelmäßige Stellarium-Aufgabe. Sie wird
     * auf demselben Hintergrundthread wie Einzelanfragen ausgeführt.
     *
     * @param interval Abstand zwischen zwei Ausführungen; muss positiv sein
     * @param request die später zu implementierende Abfrageaufgabe
     * @throws IllegalArgumentException wenn {@code interval} nicht positiv ist
     */
    public void setPeriodicRequest(Duration interval, Runnable request) {
        Objects.requireNonNull(interval, "interval darf nicht null sein");
        Objects.requireNonNull(request, "request darf nicht null sein");
        if (interval.isZero() || interval.isNegative()) {
            throw new IllegalArgumentException("interval muss positiv sein");
        }
        polling = new Polling(request, interval.toNanos());
        wakeWorker();
    }

    /**
     * Deaktiviert eine zuvor gesetzte regelmäßige Stellarium-Aufgabe. Bereits
     * laufende Einzelanfragen bleiben davon unberührt.
     */
    public void stopPeriodicRequest() {
        polling = null;
        wakeWorker();
    }

    /**
     * Leitet eine später aus einer Stellarium-Antwort gewonnene Information an
     * den MainController weiter. Der Controller sorgt für den Wechsel auf den
     * JavaFX Application Thread.
     *
     * @param information unverändert übermittelte Stellarium-Information
     */
    public void reportReceivedInformation(String information) {
        mainController.onStellariumInformationReceived(
                Objects.requireNonNull(information, "information darf nicht null sein"));
    }

    /**
     * Fordert den Hintergrundthread zum Beenden auf. Eine blockierende Warte-
     * operation wird mittels Interrupt beendet; so kann das Schließen der
     * Anwendung nicht an der Warteschlange hängen bleiben.
     */
    public void shutdown() {
        running = false;
        Thread thread = workerThread;
        if (thread != null) {
            thread.interrupt();
        }
    }

    /** Wartet höchstens bis zum nächsten periodischen Termin oder bis eine Einzelaufgabe vorliegt. */
    private RequestWait waitForRequest(long nextPollingNanos) {
        try {
            if (nextPollingNanos == Long.MAX_VALUE) {
                return new RequestWait(requests.take(), false);
            }
            long waitNanos = Math.max(0, nextPollingNanos - System.nanoTime());
            return new RequestWait(requests.poll(waitNanos, TimeUnit.NANOSECONDS), false);
        } catch (InterruptedException interrupted) {
            return new RequestWait(null, true);
        }
    }

    /** Führt eine Arbeitsaufgabe aus, ohne dass ein fehlerhafter Auftrag den Worker-Thread beendet. */
    private void execute(Runnable request) {
        try {
            request.run();
        } catch (RuntimeException exception) {
            System.getLogger(StellariumAPI.class.getName()).log(
                    System.Logger.Level.WARNING, "Stellarium-Aufgabe konnte nicht ausgeführt werden", exception);
        }
    }

    /** Weckt den Worker nach einer geänderten Perioden-Konfiguration auf. */
    private void wakeWorker() {
        Thread thread = workerThread;
        if (thread != null) {
            thread.interrupt();
        }
    }

    /** Unveränderliche, atomar veröffentlichte Konfiguration für regelmäßige Anfragen. */
    private record Polling(Runnable action, long intervalNanos) {
    }

    /** Ergebnis eines blockierenden Wartens einschließlich eines absichtlichen Aufweckens. */
    private record RequestWait(Runnable request, boolean interrupted) {
    }
}
