package gui;

import java.util.Objects;

/**
 * Controller für den in {@code StellariumControllTab.fxml} eingebundenen
 * Stellarium-Tab.
 *
 * <p>Der Controller erhält den zentralen {@link MainController}, um spätere
 * GUI-Aktionen an die Kommunikations- und Steuerungslogik weiterzugeben.</p>
 */
public final class StellariumControllTabController {

    private MainController mainController;

    /**
     * Setzt den zentralen Vermittler nach dem Laden der FXML-Datei.
     *
     * @param mainController der zentrale MainController
     */
    public void setMainController(MainController mainController) {
        this.mainController = Objects.requireNonNull(mainController,
                "mainController darf nicht null sein");
    }
}
