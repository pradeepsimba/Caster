package PS.remotecontrolpc;

import PS.*;
import PS.config.TerminalConfig;
import com.dustinredmond.fxtrayicon.FXTrayIcon;
import com.github.sarxos.webcam.Webcam;
import java.awt.*;
import java.io.*;
import java.net.*;
import java.util.ResourceBundle;
import java.util.Stack;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.jfoenix.controls.JFXButton;
import javafx.application.Platform;
import javafx.concurrent.Service;
import javafx.concurrent.Task;
import javafx.embed.swing.SwingFXUtils;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.ImageCursor;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;
import java.awt.image.BufferedImage;
import java.net.URL;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.image.Image;
import PS.ipaddress.GetFreePort;
import PS.ipaddress.GetMyIpAddress;

public class MainScreenController implements Initializable {



    porthe pc;



    @FXML ComboBox<WebCamInfo> cbCameraOptions;

    private Webcam selWebCam = null;
    private boolean stopCamera = false;
    private ObjectProperty<Image> imageProperty = new SimpleObjectProperty<Image>();
    private String cameraListPromptText = "Select Camera";
    private int port;
    public static MainScreenController mainScreenController;
    public static volatile ServerSocket serverSocket = null;
    public static volatile Socket clientSocket = null;
    public static volatile ObjectOutputStream objectOutputStream = null;
    private Stack<String> pathStack;

    @FXML
    private TextArea connectionStatusLabel;
    @FXML
    private JFXButton resetButton;
    @FXML
    private JFXButton appu;
    @FXML
    private Label messageLabel;
    @FXML
    private AnchorPane acid;

    Stage stage = null;

    @FXML Button d1;

    @FXML Button d2;

    @FXML Button d3;

    @FXML Button d4;

    @FXML Button d5;



    public TabPane tabPane;

    static TerminalTab terminal;

    public static void dfd(String dh){
        if (terminal == null) {
            return;
        }
        terminal.onTerminalFxReady(() -> {
            terminal.getTerminal().command(dh+"\r");
        });
    }

    public MainScreenController() {
        pathStack = new Stack<>();
    }

    public MainScreenController getMainScreenController() {
        return MainScreenController.mainScreenController;
    }

    public void setMainScreenController(MainScreenController mainScreenController) {
        MainScreenController.mainScreenController = mainScreenController;
    }
    
    @FXML
    private void resetConnection(ActionEvent event) {
        closeControlConnection();
        setConnectionDetails();
    }

    private void setConnectionDetails() {
        String ipAddresses[] = new GetMyIpAddress().ipAddress();
        String connectionStatus = "Waiting for a new request..\n";
        String ipAddress = ipAddresses[0];
        if (ipAddresses[1] != null) {
            ipAddress = ipAddress + " | " + ipAddresses[1];

        }
        connectionStatusLabel.appendText(connectionStatus);
   //     connectionStatusLabel.setStyle("-fx-control-inner-background:#000000; -fx-font-family: Consolas; -fx-highlight-fill: #00ff00; -fx-highlight-text-fill: #000000; -fx-text-fill: #00ff00;");
        connectionStatusLabel.appendText("IP Address : "+ipAddress+"\n");
        connectionStatusLabel.appendText("Port : "+port+"\n");
        connectionStatusLabel.appendText("Pairing PIN : "+PairingPin.get()+"\n");


        if (ipAddresses[0].equals("127.0.0.1")) {

        } else {
            try {
                // only phones that present the pairing PIN get through accept()
                serverSocket = new PairingServerSocket(port);
                startServer(serverSocket);
            } catch (Exception e) {
                connectionStatusLabel.appendText("Could not start the connection on port " + port + "\n");
                e.printStackTrace();
            }
        }
    }

    private void startServer(ServerSocket listener) throws Exception {
        new Service<Void>() {
            @Override
            protected Task<Void> createTask() {
                return new Task<Void>() {
                    @Override
                    protected Void call() throws Exception {
                        new Server().connect(resetButton, connectionStatusLabel,
                                messageLabel, listener);
                        return null;
                    }
                };
            }
        }.start();
    }

    public void showMessage(String message) {
        Platform.runLater(() -> {
            messageLabel.setText(message);
        });
    }

    static void openScreenShareInBrowser(InetAddress phone) throws URISyntaxException, IOException {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            Desktop.getDesktop().browse(new URI("http", null, phone.getHostAddress(), 21166, "/", null, null));
        }
    }

    public void b() throws URISyntaxException, IOException {
        if (clientSocket == null) {
            return;
        }
        InetAddress a=  clientSocket.getInetAddress();
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            Desktop.getDesktop().browse(new URI("http://"+a.getHostAddress()+":16216"));
        }
    }

    public void drive1(ActionEvent event) throws IOException {
        final DirectoryChooser chooser=new DirectoryChooser();
        Stage stage = (Stage) acid.getScene().getWindow();
        File file = chooser.showDialog(null);
        if(file!=null){
            connectionStatusLabel.appendText("Drive A Path : "+file+"\n");
            pc = new porthe();
            Drive1 a= new Drive1( 13211+pc.getPo(), file);
            d1.setDisable(true);
        }
    }

    public void drive2(ActionEvent event) throws IOException {
        final DirectoryChooser chooser=new DirectoryChooser();
        Stage stage = (Stage) acid.getScene().getWindow();
        File file = chooser.showDialog(null);
        if(file!=null){
            connectionStatusLabel.appendText("Drive B Path : "+file+"\n");
            pc = new porthe();
            drive2 b=new drive2(14212+pc.getPo(),file);
            d2.setDisable(true);
        }
    }

    public void drive3(ActionEvent event) throws IOException {
        final DirectoryChooser chooser=new DirectoryChooser();
        Stage stage = (Stage) acid.getScene().getWindow();
        File file = chooser.showDialog(null);
        if(file!=null){
            connectionStatusLabel.appendText("Drive C Path : "+file+"\n");
            pc = new porthe();
            drive3 b=new drive3(15213+pc.getPo(),file);
            d3.setDisable(true);
        }
    }

    public void drive4(ActionEvent event) throws IOException {
        final DirectoryChooser chooser=new DirectoryChooser();
        Stage stage = (Stage) acid.getScene().getWindow();
        File file = chooser.showDialog(null);
        if(file!=null){
            connectionStatusLabel.appendText("Drive D Path : "+file+"\n");
            pc = new porthe();
            drive4 b=new drive4(16214+pc.getPo(),file);
            d4.setDisable(true);
        }
    }

    public void drive5(ActionEvent event) throws IOException {
        final DirectoryChooser chooser=new DirectoryChooser();
        Stage stage = (Stage) acid.getScene().getWindow();
        File file = chooser.showDialog(null);
        if(file!=null){
            connectionStatusLabel.appendText("Drive E Path : "+file+"\n");
            pc = new porthe();
            drive5 b=new drive5(17215+pc.getPo(),file);
            d5.setDisable(true);
        }
    }

    public void exit(ActionEvent event){
        stage = (Stage) acid.getScene().getWindow();
        stage.close();
    }
    public void min(ActionEvent event){
        stage = (Stage) acid.getScene().getWindow();
        stage.setIconified(true);
    }

    public void rest(ActionEvent event) throws IOException {

        closeControlConnection();
        Stage stage = (Stage) appu.getScene().getWindow();
        stage.close();
        Platform.runLater( () -> {
            try {
                new PCOID().start( new Stage() );
            } catch (IOException e) {
                e.printStackTrace();
            }
        });
          }

    public void game(ActionEvent event){
        game a= new game();
        a.fulls();

    }

    public void QR(ActionEvent event) throws IOException {
        Stage stage = new Stage();
        QRCodeWriter qrCodeWriter = new QRCodeWriter();
        String ipAddresses[] = new GetMyIpAddress().ipAddress();
        String ipAddress = ipAddresses[0];
        if (ipAddresses[1] != null) {
            ipAddress = ipAddress ;
        }
        String data = ipAddress +":"+ port +":"+ PairingPin.get();
        int width = 300;
        int height = 300;
        BufferedImage bufferedImage = null;
        try {
            BitMatrix byteMatrix = qrCodeWriter.encode(data, BarcodeFormat.QR_CODE, width, height);
            bufferedImage = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            bufferedImage.createGraphics();
            Graphics2D image = (Graphics2D) bufferedImage.getGraphics();
            image.setColor(Color.WHITE);
            image.fillRect(0, 0, width, height);
            image.setColor(Color.BLACK);
            for (int i = 0; i < height; i++) {
                for (int j = 0; j < width; j++) {
                    if (byteMatrix.get(i, j)) {
                        image.fillRect(i, j, 1, 1);
                    }
                }
            }
        } catch (WriterException ex) {
            System.out.println("Not done.");
            return; // no image to show (bufferedImage would be null below)
        }
        ImageView qr = new ImageView();
        qr.setImage(SwingFXUtils.toFXImage(bufferedImage, null));
        StackPane obj = new StackPane();
        obj.getChildren().add(qr);
        Scene scene = new Scene( obj,400, 400);
        stage.setTitle("scan qrcode to connect.");
        stage.getIcons().add(new Image("PCOID.png"));
        stage.setScene(scene);
        Image image = new Image("cui.png");
        scene.setCursor(new ImageCursor(image));
        stage.show();
    }

    public void qr2(ActionEvent event) throws IOException {
        Stage stage = new Stage();
        QRCodeWriter qrCodeWriter = new QRCodeWriter();
        String ipAddresses[] = new GetMyIpAddress().ipAddress();
        String ipAddress = ipAddresses[0];
        if (ipAddresses[1] != null) {
            ipAddress = ipAddresses[1] ;
        }
        String data = ipAddress +":"+ port +":"+ PairingPin.get();
        int width = 300;
        int height = 300;
        BufferedImage bufferedImage = null;
        try {
            BitMatrix byteMatrix = qrCodeWriter.encode(data, BarcodeFormat.QR_CODE, width, height);
            bufferedImage = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            bufferedImage.createGraphics();
            Graphics2D image = (Graphics2D) bufferedImage.getGraphics();
            image.setColor(Color.WHITE);
            image.fillRect(0, 0, width, height);
            image.setColor(Color.BLACK);
            for (int i = 0; i < height; i++) {
                for (int j = 0; j < width; j++) {
                    if (byteMatrix.get(i, j)) {
                        image.fillRect(i, j, 1, 1);
                    }
                }
            }
        } catch (WriterException ex) {
            System.out.println("Not done.");
            return; // no image to show (bufferedImage would be null below)
        }
        ImageView qr = new ImageView();
        qr.setImage(SwingFXUtils.toFXImage(bufferedImage, null));
        StackPane obj = new StackPane();
        obj.getChildren().add(qr);
        Scene scene = new Scene( obj,400, 400);
        stage.setTitle("scan qrcode to connect.");
        stage.getIcons().add(new Image("PCOID.png"));
        stage.setScene(scene);
        Image image = new Image("cui.png");
        scene.setCursor(new ImageCursor(image));
        stage.show();
    }

    @Override
    public void initialize(URL arg0, ResourceBundle arg1) {
        PairingPin.setRotationListener(newPin -> Platform.runLater(() ->
                connectionStatusLabel.appendText("Too many wrong PINs - new pairing PIN : " + newPin + " (use the QR code again)\n")));
        File tmpDir = new File("player1.json");
        boolean exists = tmpDir.exists();
        System.out.println(exists);
        if(exists) {
            System.out.println("file is found buddy");
        }
        else {
            System.out.println("file not found");
        }
        connectionStatusLabel.setText("PCOID - version 5.0\n");
        connectionStatusLabel.setEditable(false);
     //   connectionStatusLabel.setFocusTraversable(false);
        connectionStatusLabel.setWrapText(true);
      //  connectionStatusLabel.setMouseTransparent(true);
        port = new GetFreePort().getFreePort();
        pc = new porthe();
        pc.setPo(port);
        start();
        TerminalConfig cygwinConfig = new TerminalConfig();
        cygwinConfig.setWindowsTerminalStarter("C:\\cygwin64\\bin\\bash -i");
        cygwinConfig.setFontSize(14);

        TerminalConfig defaultConfig = new TerminalConfig();

        TerminalBuilder terminalBuilder = new TerminalBuilder(defaultConfig);
        terminal = terminalBuilder.newTerminal();

        tabPane.getTabs().add(terminal);
        setConnectionDetails();

        ObservableList<WebCamInfo> options = FXCollections.observableArrayList();
        int webCamCounter = 0;
        try {
            for(Webcam webcam:Webcam.getWebcams())
            {
                WebCamInfo webCamInfo = new WebCamInfo();
                webCamInfo.setWebCamIndex(webCamCounter);
                webCamInfo.setWebCamName(webcam.getName());
                options.add(webCamInfo);
                webCamCounter ++;
            }
        } catch (Throwable t) {
            // webcam driver missing/failing must not abort the whole UI initialisation
            t.printStackTrace();
        }
        cbCameraOptions.setItems(options);
        cbCameraOptions.setPromptText(cameraListPromptText);
        cbCameraOptions.getSelectionModel().selectedItemProperty().addListener(new  ChangeListener<WebCamInfo>() {

            @Override
            public void changed(ObservableValue<? extends WebCamInfo> arg0, WebCamInfo arg1, WebCamInfo arg2) {
                if (arg2 != null) {

              //      System.out.println("WebCam Index: " + arg2.getWebCamIndex()+": WebCam Name:"+ arg2.getWebCamName());
                    connectionStatusLabel.appendText("Camera Selected : "+arg2.getWebCamName()+"\n");
                    switch(arg2.getWebCamIndex()) {

                        default:
                            start0();
                            camid a=new camid();
                            a.setCams(arg2.getWebCamIndex());
                         //   cbCameraOptions.setDisable(true);

                    }
                }
            }
        });

        // version check: network access must not block the FX thread
        Thread versionCheck = new Thread(() -> {
            try {
                int i = fetchLatestVersion();
                if (i > 5) {
                    Platform.runLater(() -> {
                        try {
                            new up().start(null);
                        } catch (Exception e) {
                            e.printStackTrace();
                        }
                    });
                } else {
                    System.out.println("done!!!");
                }
            } catch (IOException e) {
                System.out.println("internet error");
            }
        }, "version-check");
        versionCheck.setDaemon(true);
        versionCheck.start();

    }

    private static int fetchLatestVersion() throws IOException {
        URL link = new URL("https://raw.githubusercontent.com/pcoid/pcoid/main/v.txt");
        URLConnection connection = link.openConnection();
        connection.setConnectTimeout(4000);
        connection.setReadTimeout(4000);
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(connection.getInputStream()))) {
            String line = reader.readLine();
            try {
                return Integer.parseInt(line.trim());
            } catch (RuntimeException e) { // null line or a non-numeric body (e.g. an HTTP error page)
                throw new IOException("unexpected version string", e);
            }
        }
    }

    class WebCamInfo
    {
        private String webCamName ;
        private int webCamIndex ;

        public String getWebCamName() {
            return webCamName;
        }
        public void setWebCamName(String webCamName) {
            this.webCamName = webCamName;
        }
        public int getWebCamIndex() {
            return webCamIndex;
        }
        public void setWebCamIndex(int webCamIndex) {
            this.webCamIndex = webCamIndex;
        }

        @Override
        public String toString() {
            return webCamName;
        }
    }

    public static void start0() {
        camerast obj = new camerast();
        obj.start();
    }

    public void update(ActionEvent event) throws URISyntaxException, IOException {

        try {
            int i = fetchLatestVersion();
            Stage stage=null;
            if(i>5){
                up fg=new up();
                fg.start(stage);
            }
            else {
                au fgh=new au();
                fgh.start(stage);
            }
        } catch (IOException e) {
            Stage stage=null;

            noi fgf=new noi();
            fgf.start(stage);
        }
    }

    public static void start() {
        pcscreen obj = new pcscreen();
        obj.start();
    }

    public static void shutdownResources() {
        try {
            if (terminal != null && terminal.getProcess() != null) {
                terminal.getProcess().destroy();
            }
        } catch (Exception ignored) {
        }
        closeControlConnection();
    }

    private static void closeControlConnection() {
        ServerSocket listener = serverSocket;
        if (listener == null) {
            return;
        }
        synchronized (listener) {
            try {
                listener.close();
            } catch (IOException e) {
                e.printStackTrace();
            }
            Socket client = clientSocket;
            objectOutputStream = null;
            clientSocket = null;
            if (client != null) {
                try {
                    client.close();
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
        }
    }

    static synchronized void sendPhoneControl(Socket expectedClient, String message) {
        if (clientSocket == expectedClient && !expectedClient.isClosed()) {
            sendMessageToAndroid(message);
        }
    }

    public static synchronized void sendMessageToAndroid(String message) {
        ObjectOutputStream output = objectOutputStream;
        if (output != null) {
            try {
                // writeUnshared: writeObject() would keep every message in the stream's handle table forever
                output.writeUnshared(message.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                output.flush();
            } catch(Exception e) {
                e.printStackTrace();
            }
        }
    }


}


class pcscreen extends Thread {

    protected static Thread mainThread = Thread.currentThread();

    static porthe pc=new porthe();
    protected static int port = 12109+pc.getPo();

    protected static HttpStreamServer httpStreamService;

    public void run() {

        mainThread.setName("ServerMain");

        try (
                ServerSocket serverSocket = new ServerSocket(port);
        ) {

            serverSocket.setSoTimeout(5000); // short timeout delay for checking if a thread interrupted main
            Socket socket;
            Thread httpThread = null;

            clientLoop:
            while (!mainThread.isInterrupted()) {

                while(true) { // make the accept interruptable to get messages from others
                    try {
                        socket = serverSocket.accept(); // wait and accept connection with the assigned socket
                        break; // made the connection so stop waiting and continue on to start the thread
                        // check for request to interrupt in the last timeout period and if so bailout
                    } catch(SocketTimeoutException e) {if(mainThread.isInterrupted()) break clientLoop;}
                }

                httpStreamService = new HttpStreamServer(socket); // define the server to the socket
                httpThread = new Thread(httpStreamService); // define the thread
                httpThread.setName("ServerHTTP");
                httpThread.start(); // start the thread
            }

            if(httpThread != null) httpThread.interrupt();
        }
        catch (IOException e) {
            e.printStackTrace();
        }
    }
}


class camerast extends Thread {

    protected static Thread mainThread = Thread.currentThread();

    static porthe pc = new porthe();
    protected static int port = 11108+ pc.getPo();

    protected static camerastream cam;

    public void run() {

        mainThread.setName("ServerMain");

        try (
                ServerSocket serverSocket = new ServerSocket(port);
        ) {

            serverSocket.setSoTimeout(5000); // short timeout delay for checking if a thread interrupted main
            Socket socket;
            Thread httpThread = null;

            clientLoop:
            while (!mainThread.isInterrupted()) {

                while(true) { // make the accept interruptable to get messages from others
                    try {
                        socket = serverSocket.accept(); // wait and accept connection with the assigned socket
                        break; // made the connection so stop waiting and continue on to start the thread
                        // check for request to interrupt in the last timeout period and if so bailout
                    } catch(SocketTimeoutException e) {if(mainThread.isInterrupted()) break clientLoop;}
                }

                cam = new camerastream(socket); // define the server to the socket
                httpThread = new Thread(cam); // define the thread
                httpThread.setName("ServerHTTP");
                httpThread.start(); // start the thread
            }

            if(httpThread != null) httpThread.interrupt();
        }
        catch (IOException e) {
            e.printStackTrace();
        }
    }
}