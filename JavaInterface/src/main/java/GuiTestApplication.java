import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;

/**
 * Minimaler Einstiegspunkt zum Testen der JavaFX-/FXML-Konfiguration.
 */
public class GuiTestApplication extends Application {

    @Override
    public void start(Stage stage) throws IOException {
        FXMLLoader loader = new FXMLLoader(
                GuiTestApplication.class.getResource("/fxml/test-view.fxml"));
        Scene scene = new Scene(loader.load(), 640, 400);
        scene.getStylesheets().add(
                GuiTestApplication.class.getResource("/css/test-style.css").toExternalForm());

        stage.setTitle("Teleskopnachführung – JavaFX-Test");
        stage.setScene(scene);
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
