package communication.stellarium;

import gui.MainController;

import java.util.Objects;

/**
 * Schnittstelle für die spätere Kommunikation mit Stellarium.
 *
 * <p>Die Klasse legt absichtlich weder Endpunkte noch Anfrage- oder
 * Antwortformate fest. Spätere Stellarium-Kommunikation meldet erhaltene
 * Informationen über
 * {@link #reportReceivedInformation(String)} an den Controller.</p>
 */
public final class StellariumAPI {

    /** Empfänger von Stellarium-Informationen in Richtung JavaFX-Anwendung. */
    private final MainController mainController;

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

}
