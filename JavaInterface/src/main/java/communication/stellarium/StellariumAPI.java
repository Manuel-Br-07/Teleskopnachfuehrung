package communication.stellarium;

import gui.MainController;

/**
 * Schnittstelle für die spätere Kommunikation mit Stellarium.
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
        this.mainController = mainController;
    }


}
