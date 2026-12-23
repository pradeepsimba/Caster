package PS;

import javafx.fxml.FXMLLoader;
import javafx.scene.ImageCursor;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

public class game {

    public void fulls(){
        try {
            Parent root = FXMLLoader.load(getClass().getResource("game.fxml"));
            Stage stage = new Stage();
            stage.setTitle("Game Settings");
            stage.getIcons().add(new Image("PCOID.png"));
            Image image = new Image("cui.png");
            root.setCursor(new ImageCursor(image));
            stage.setScene(new Scene(root));
            stage.show();
        } catch(Exception e) {
            e.printStackTrace();
        }
    }

}