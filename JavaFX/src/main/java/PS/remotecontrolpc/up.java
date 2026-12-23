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
import java.awt.*;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;

public class up extends Application {
    @Override
    public void start(Stage stage) throws URISyntaxException, IOException {
        ButtonType foo = new ButtonType("Download", ButtonBar.ButtonData.OK_DONE);
        ButtonType bar = new ButtonType("Remind later", ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert alert = new Alert(Alert.AlertType.INFORMATION, "PCOID latest version 6.0 is available. Download now.", foo, bar);
        alert.setHeaderText("New version 6.0 is available.");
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
        if (result.get() == foo){
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                      Desktop.getDesktop().browse(new URI("https://pcoid.github.io/pcoid/"));
                 }
        }
        else {
            System.out.println("done");
        }
    }
}