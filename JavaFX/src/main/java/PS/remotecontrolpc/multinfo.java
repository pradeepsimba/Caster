package PS.remotecontrolpc;

import javafx.application.Application;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.ImageCursor;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.io.IOException;
import java.net.URISyntaxException;

public class multinfo extends Application {


    @Override
    public void start(Stage stage) throws URISyntaxException, IOException {

        Alert alert = new Alert(Alert.AlertType.NONE, "",  ButtonType.OK);
        alert.setHeaderText("For each player open new pcoid app on pc and connect and select player.");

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
        dialog.setTitle("Multi player info");
        dialog.getIcons().add(new Image("PCOID.png"));
        result.set(null);
        dialog.showAndWait();

    }


}
