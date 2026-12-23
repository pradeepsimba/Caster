package PS.remotecontrolpc;

import javafx.application.Application;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.ImageCursor;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import java.io.IOException;
import java.net.URISyntaxException;

public class au extends Application {

    @Override
    public void start(Stage stage) throws URISyntaxException, IOException {

        Alert alert = new Alert(Alert.AlertType.NONE, "You are already using the latest version.",  ButtonType.OK);
        alert.setHeaderText("Already updated.");

        DialogPane pane = alert.getDialogPane();

        ObjectProperty<ButtonType> result = new SimpleObjectProperty<>();
        for (ButtonType type : pane.getButtonTypes()) {
            ButtonType resultValue = type;
            ((Button) pane.lookupButton(type)).setOnAction(e -> {
                result.set(resultValue);
                pane.getScene().getWindow().hide();
            });
        }

        pane.getScene().setRoot(new Label());
        Scene scene = new Scene(pane);
        Stage dialog = new Stage();
        dialog.setScene(scene);
        Image image = new Image("cui.png");
        scene.setCursor(new ImageCursor(image));
        dialog.setResizable(false);
        dialog.setTitle("Update info");
        dialog.getIcons().add(new Image("PCOID.png"));
        result.set(null);
        dialog.showAndWait();

    }

}