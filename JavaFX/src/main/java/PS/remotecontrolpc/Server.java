package PS.remotecontrolpc;

import java.awt.*;
import java.io.*;

import PS.PCOID;
import PS.Toast;
import PS.gameconfig.precls;
import PS.gameconfig.relcls;
import PS.mousekeyboardcontrol.MouseKeyboardControl;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.file.Path;
import javafx.application.Platform;
import PS.poweroff.PowerOff;
import PS.platform.SystemControl;
import PS.platform.AppFiles;
import javafx.scene.control.TextArea;
import org.apache.commons.validator.routines.UrlValidator;

public class Server {

    private Label messageLabel;
    private static Q sharedQ;
    float[] n = { 0, 0, 0 };
    float[] o = { 0, 0, 0 };


    public void connect(Button resetButton, TextArea connectionStatusLabel,
            Label messageLabel, ServerSocket listener) {
        this.messageLabel = messageLabel;


        MouseKeyboardControl mouseControl = new MouseKeyboardControl();
        Dimension screenSize = Toolkit.getDefaultToolkit().getScreenSize();
        int screenWidth = (int) screenSize.getWidth();
        int screenHeight = (int) screenSize.getHeight();
        Socket acceptedClient = null;
        try (listener; Socket client = listener.accept()) {
            acceptedClient = client;
            synchronized (listener) {
                if (listener.isClosed() || MainScreenController.serverSocket != listener) {
                    return;
                }
                MainScreenController.clientSocket = client;
            }
            Platform.runLater(() -> {
                if (MainScreenController.serverSocket == listener) {
                    resetButton.setDisable(true);
                }
            });
            showMessage(client.getInetAddress().toString());

            client.setSoTimeout(5000);
            ObjectOutputStream output = new ObjectOutputStream(client.getOutputStream());
            output.flush();
            ObjectInputStream input = new ObjectInputStream(client.getInputStream());
            client.setSoTimeout(0);
            synchronized (listener) {
                if (listener.isClosed() || MainScreenController.serverSocket != listener) {
                    return;
                }
                MainScreenController.objectOutputStream = output;
            }
            // only plain java.lang values (String/Integer/Float/...) are ever expected from the phone
            input.setObjectInputFilter(
                    ObjectInputFilter.Config.createFilter("java.lang.*;maxdepth=5;maxarray=1048576;!*"));

            String message;

            PowerOff  powerOff = new PowerOff();
            SystemControl system = SystemControl.get();
            synchronized (Server.class) {
                if (sharedQ == null) {
                    sharedQ = new Q();
                    new Producer(sharedQ);
                    new Consumer(sharedQ);
                }
            }
            stickgs pos = new stickgs();
            precls p = new precls();
            relcls r = new relcls();
            Server su = new Server();
            itemscom ad = new itemscom();
            Robot robo = new Robot();
            while (true) {
                try {
                    message = (String) input.readObject();
                    int keyCode;
                    if (message != null) {
                        switch (message) {
                            case "volumeplus":
                                system.volumeUp();
                                break;
                            case "volumeminus":
                                system.volumeDown();
                                break;
                            case "volumemute":
                                system.volumeMute();
                                break;
                            case "previoustoplay":
                                system.mediaPrevious();
                                break;
                            case "mediapause":
                                system.mediaPlayPause();
                                break;
                            case "nexttoplay":
                                system.mediaNext();
                                break;
                            case "brightnessplus":
                                system.brightnessUp();
                                break;
                            case "brightnessminus":
                                system.brightnessDown();
                                break;
                            case "pcoidblankscreen":
                                system.blankScreen();
                                break;
                            case "pcoidlockscreen":
                                powerOff.lock();
                                break;
                            case "GetApplications":
                                DesktopStatistics.sendApplications();
                                break;
                            case "GetTaskManager":
                                DesktopStatistics.sendProcesses();
                                break;
                            case "getversioncodepcoid":
                                MainScreenController.sendMessageToAndroid("serverappversion 7");
                                break;
                            case "MOUSE_REMOTE":
                                Dimension screensize = Toolkit.getDefaultToolkit().getScreenSize();
                                float accX = (float) input.readObject();
                                float accY = (float) input.readObject();
                                Point pt = MouseInfo.getPointerInfo().getLocation();
                                mouseControl.mouseMove((int)(pt.x + accX*screensize.width / 100), (int)(pt.y + accY * 2 * screensize.height/100));
                                break;
                            case "MICROPHONE":
                                System.out.println("done");
                                int bufferSize = (int) input.readObject();
                                if (bufferSize > 0 && bufferSize <= 1048576) {
                                    Microphone microphone = new Microphone(bufferSize);
                                    microphone.run();
                                }
                                break;
                            case "mobview":
                                int castPort = (int) input.readObject();
                                String controlToken = (String) input.readObject();
                                PhoneScreenViewer.open(client, castPort, controlToken);
                                break;
                            case "mobviewclosed":
                                PhoneScreenViewer.revoke(client, (String) input.readObject());
                                break;
                            case "mobsend":
                                MainScreenController.openScreenShareInBrowser(client.getInetAddress());
                                break;
                            case "filesend":
                                MainScreenController b=new MainScreenController();
                                b.b();
                                break;
                            case "LEFT_CLICK":
                                mouseControl.leftClick();
                                break;
                            case "RIGHT_CLICK":
                                mouseControl.rightClick();
                                break;
                            case "DOUBLE_CLICK":
                                mouseControl.doubleClick();
                                break;
                            case "MOUSE_WHEEL":
                                int scrollAmount = 
                                        (int) input.readObject();
                                mouseControl.mouseWheel(scrollAmount);
                                break;
                            case "MOUSE_MOVE":
                                int x = (int) input.readObject();
                                int y = (int) input.readObject();
                                Point point = MouseInfo.getPointerInfo().getLocation();
                                float nowx = point.x;
                                float nowy = point.y;
                                mouseControl.mouseMove((int) (nowx + x), (int) (nowy + y));
                                break;
                            case "MOUSE_MOVE_LIVE":
                                float xCord = (float) input.readObject();
                                float yCord = (float) input.readObject();
                                xCord = xCord * screenWidth;
                                yCord = yCord * screenHeight;
                                mouseControl.mouseMove((int) xCord, (int) yCord);
                                break;
                            case "KEY_PRESS":
                                keyCode = (int) input.readObject();
                                mouseControl.keyPress(keyCode);
                                break;
                            case "KEY_RELEASE":
                                keyCode = (int) input.readObject();
                                mouseControl.keyRelease(keyCode);
                                break;
                            case "CTRL_ALT_T":
                                mouseControl.ctrlAltT();
                                break;
                            case "CTRL_SHIFT_Z":
                                mouseControl.ctrlShiftZ();
                                break;
                            case "ALT_F4":
                                mouseControl.altF4();
                                break;
                            case "TYPE_CHARACTER":
                                try {
                                    char ch = ((String) input.readObject()).charAt(0);
                                    mouseControl.typeCharacter(ch);
                                }
                                catch (StringIndexOutOfBoundsException e){
                                    System.out.println("error");
                                }
                                break;
                            case "TYPE_KEY": 
                                keyCode = (int) input.readObject();
                                mouseControl.typeCharacter(keyCode);
                                break;
                            case "LEFT_ARROW_KEY":
                                mouseControl.pressLeftArrowKey();
                                break;
                            case "DOWN_ARROW_KEY":
                                mouseControl.pressDownArrowKey();
                                break;
                            case "RIGHT_ARROW_KEY":
                                mouseControl.pressRightArrowKey();
                                break;
                            case "UP_ARROW_KEY":
                                mouseControl.pressUpArrowKey();
                                break;
                            case "F5_KEY":
                                mouseControl.pressF5Key();
                                break;
                            case "SHUTDOWN_PC":
                                powerOff.shutdown();
                                break;
                            case "RESTART_PC":
                                powerOff.restart();
                                break;
                            case "SLEEP_PC":
                                powerOff.suspend();
                                break;
                            case "LOCK_PC":
                                powerOff.lock();
                                break;
                            case "mup":
                                mouseControl.upa();
                                break;
                            case "mdown":
                                mouseControl.downa();
                                break;
                            case "draga":
                                mouseControl.draga();
                                break;
                            case "dragb":
                                mouseControl.dragb();
                                break;
                            case "winkeyp":
                                mouseControl.wink();
                                break;
                            case "selectpcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.getselect1());
                                    p.gamepre(a.getselect2());
                                    p.gamepre(a.getselect3());
                                    p.gamepre(a.getselect4());
                                    p.gamepre(a.getselect5());

                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "selectpcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.getselect1());
                                    r.gamerel(a.getselect2());
                                    r.gamerel(a.getselect3());
                                    r.gamerel(a.getselect4());
                                    r.gamerel(a.getselect5());

                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "startpcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.getstart1());
                                    p.gamepre(a.getstart2());
                                    p.gamepre(a.getstart3());
                                    p.gamepre(a.getstart4());
                                    p.gamepre(a.getstart5());

                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "startpcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.getstart1());
                                    r.gamerel(a.getstart2());
                                    r.gamerel(a.getstart3());
                                    r.gamerel(a.getstart4());
                                    r.gamerel(a.getstart5());

                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "apcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.geta1());
                                    p.gamepre(a.geta2());
                                    p.gamepre(a.geta3());
                                    p.gamepre(a.geta4());
                                    p.gamepre(a.geta5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "apcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.geta1());
                                    r.gamerel(a.geta2());
                                    r.gamerel(a.geta3());
                                    r.gamerel(a.geta4());
                                    r.gamerel(a.geta5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "bpcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.getb1());
                                    p.gamepre(a.getb2());
                                    p.gamepre(a.getb3());
                                    p.gamepre(a.getb4());
                                    p.gamepre(a.getb5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "bpcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.getb1());
                                    r.gamerel(a.getb2());
                                    r.gamerel(a.getb3());
                                    r.gamerel(a.getb4());
                                    r.gamerel(a.getb5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "cpcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.getc1());
                                    p.gamepre(a.getc2());
                                    p.gamepre(a.getc3());
                                    p.gamepre(a.getc4());
                                    p.gamepre(a.getc5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "cpcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.getc1());
                                    r.gamerel(a.getc2());
                                    r.gamerel(a.getc3());
                                    r.gamerel(a.getc4());
                                    r.gamerel(a.getc5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "dpcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.getd1());
                                    p.gamepre(a.getd2());
                                    p.gamepre(a.getd3());
                                    p.gamepre(a.getd4());
                                    p.gamepre(a.getd5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "dpcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.getd1());
                                    r.gamerel(a.getd2());
                                    r.gamerel(a.getd3());
                                    r.gamerel(a.getd4());
                                    r.gamerel(a.getd5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "epcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.gete1());
                                    p.gamepre(a.gete2());
                                    p.gamepre(a.gete3());
                                    p.gamepre(a.gete4());
                                    p.gamepre(a.gete5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "epcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.gete1());
                                    r.gamerel(a.gete2());
                                    r.gamerel(a.gete3());
                                    r.gamerel(a.gete4());
                                    r.gamerel(a.gete5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "fpcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.getf1());
                                    p.gamepre(a.getf2());
                                    p.gamepre(a.getf3());
                                    p.gamepre(a.getf4());
                                    p.gamepre(a.getf5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "fpcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.getf1());
                                    r.gamerel(a.getf2());
                                    r.gamerel(a.getf3());
                                    r.gamerel(a.getf4());
                                    r.gamerel(a.getf5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "gpcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.getg1());
                                    p.gamepre(a.getg2());
                                    p.gamepre(a.getg3());
                                    p.gamepre(a.getg4());
                                    p.gamepre(a.getg5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "gpcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.getg1());
                                    r.gamerel(a.getg2());
                                    r.gamerel(a.getg3());
                                    r.gamerel(a.getg4());
                                    r.gamerel(a.getg5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "hpcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.geth1());
                                    p.gamepre(a.geth2());
                                    p.gamepre(a.geth3());
                                    p.gamepre(a.geth4());
                                    p.gamepre(a.geth5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "hpcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.geth1());
                                    r.gamerel(a.geth2());
                                    r.gamerel(a.geth3());
                                    r.gamerel(a.geth4());
                                    r.gamerel(a.geth5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "ipcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.geti1());
                                    p.gamepre(a.geti2());
                                    p.gamepre(a.geti3());
                                    p.gamepre(a.geti4());
                                    p.gamepre(a.geti5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "ipcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.geti1());
                                    r.gamerel(a.geti2());
                                    r.gamerel(a.geti3());
                                    r.gamerel(a.geti4());
                                    r.gamerel(a.geti5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "jpcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.getj1());
                                    p.gamepre(a.getj2());
                                    p.gamepre(a.getj3());
                                    p.gamepre(a.getj4());
                                    p.gamepre(a.getj5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "jpcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.getj1());
                                    r.gamerel(a.getj2());
                                    r.gamerel(a.getj3());
                                    r.gamerel(a.getj4());
                                    r.gamerel(a.getj5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "kpcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.getk1());
                                    p.gamepre(a.getk2());
                                    p.gamepre(a.getk3());
                                    p.gamepre(a.getk4());
                                    p.gamepre(a.getk5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "kpcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.getk1());
                                    r.gamerel(a.getk2());
                                    r.gamerel(a.getk3());
                                    r.gamerel(a.getk4());
                                    r.gamerel(a.getk5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "lpcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.getl1());
                                    p.gamepre(a.getl2());
                                    p.gamepre(a.getl3());
                                    p.gamepre(a.getl4());
                                    p.gamepre(a.getl5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "lpcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.getl1());
                                    r.gamerel(a.getl2());
                                    r.gamerel(a.getl3());
                                    r.gamerel(a.getl4());
                                    r.gamerel(a.getl5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "mpcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.getm1());
                                    p.gamepre(a.getm2());
                                    p.gamepre(a.getm3());
                                    p.gamepre(a.getm4());
                                    p.gamepre(a.getm5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "mpcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.getm1());
                                    r.gamerel(a.getm2());
                                    r.gamerel(a.getm3());
                                    r.gamerel(a.getm4());
                                    r.gamerel(a.getm5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "npcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.getn1());
                                    p.gamepre(a.getn2());
                                    p.gamepre(a.getn3());
                                    p.gamepre(a.getn4());
                                    p.gamepre(a.getn5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "npcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.getn1());
                                    r.gamerel(a.getn2());
                                    r.gamerel(a.getn3());
                                    r.gamerel(a.getn4());
                                    r.gamerel(a.getn5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "opcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.geto1());
                                    p.gamepre(a.geto2());
                                    p.gamepre(a.geto3());
                                    p.gamepre(a.geto4());
                                    p.gamepre(a.geto5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "opcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.geto1());
                                    r.gamerel(a.geto2());
                                    r.gamerel(a.geto3());
                                    r.gamerel(a.geto4());
                                    r.gamerel(a.geto5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "ppcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.getp1());
                                    p.gamepre(a.getp2());
                                    p.gamepre(a.getp3());
                                    p.gamepre(a.getp4());
                                    p.gamepre(a.getp5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "ppcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.getp1());
                                    r.gamerel(a.getp2());
                                    r.gamerel(a.getp3());
                                    r.gamerel(a.getp4());
                                    r.gamerel(a.getp5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "qpcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.getq1());
                                    p.gamepre(a.getq2());
                                    p.gamepre(a.getq3());
                                    p.gamepre(a.getq4());
                                    p.gamepre(a.getq5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "qpcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.getq1());
                                    r.gamerel(a.getq2());
                                    r.gamerel(a.getq3());
                                    r.gamerel(a.getq4());
                                    r.gamerel(a.getq5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "rpcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.getr1());
                                    p.gamepre(a.getr2());
                                    p.gamepre(a.getr3());
                                    p.gamepre(a.getr4());
                                    p.gamepre(a.getr5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "rpcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.getr1());
                                    r.gamerel(a.getr2());
                                    r.gamerel(a.getr3());
                                    r.gamerel(a.getr4());
                                    r.gamerel(a.getr5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "spcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.gets1());
                                    p.gamepre(a.gets2());
                                    p.gamepre(a.gets3());
                                    p.gamepre(a.gets4());
                                    p.gamepre(a.gets5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "spcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.gets1());
                                    r.gamerel(a.gets2());
                                    r.gamerel(a.gets3());
                                    r.gamerel(a.gets4());
                                    r.gamerel(a.gets5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "tpcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.gett1());
                                    p.gamepre(a.gett2());
                                    p.gamepre(a.gett3());
                                    p.gamepre(a.gett4());
                                    p.gamepre(a.gett5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "tpcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.gett1());
                                    r.gamerel(a.gett2());
                                    r.gamerel(a.gett3());
                                    r.gamerel(a.gett4());
                                    r.gamerel(a.gett5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "upcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.getu1());
                                    p.gamepre(a.getu2());
                                    p.gamepre(a.getu3());
                                    p.gamepre(a.getu4());
                                    p.gamepre(a.getu5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "upcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.getu1());
                                    r.gamerel(a.getu2());
                                    r.gamerel(a.getu3());
                                    r.gamerel(a.getu4());
                                    r.gamerel(a.getu5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "vpcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.getv1());
                                    p.gamepre(a.getv2());
                                    p.gamepre(a.getv3());
                                    p.gamepre(a.getv4());
                                    p.gamepre(a.getv5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "vpcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.getv1());
                                    r.gamerel(a.getv2());
                                    r.gamerel(a.getv3());
                                    r.gamerel(a.getv4());
                                    r.gamerel(a.getv5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "wpcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.getw1());
                                    p.gamepre(a.getw2());
                                    p.gamepre(a.getw3());
                                    p.gamepre(a.getw4());
                                    p.gamepre(a.getw5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "wpcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.getw1());
                                    r.gamerel(a.getw2());
                                    r.gamerel(a.getw3());
                                    r.gamerel(a.getw4());
                                    r.gamerel(a.getw5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "xpcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.getx1());
                                    p.gamepre(a.getx2());
                                    p.gamepre(a.getx3());
                                    p.gamepre(a.getx4());
                                    p.gamepre(a.getx5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "xpcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.getx1());
                                    r.gamerel(a.getx2());
                                    r.gamerel(a.getx3());
                                    r.gamerel(a.getx4());
                                    r.gamerel(a.getx5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "ypcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.gety1());
                                    p.gamepre(a.gety2());
                                    p.gamepre(a.gety3());
                                    p.gamepre(a.gety4());
                                    p.gamepre(a.gety5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "ypcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.gety1());
                                    r.gamerel(a.gety2());
                                    r.gamerel(a.gety3());
                                    r.gamerel(a.gety4());
                                    r.gamerel(a.gety5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "zpcpsp" :
                                try {
                                    itemscom  a = su.readJSON();
                                    p.gamepre(a.getz1());
                                    p.gamepre(a.getz2());
                                    p.gamepre(a.getz3());
                                    p.gamepre(a.getz4());
                                    p.gamepre(a.getz5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            case "zpcpsr" :
                                try {
                                    itemscom  a = su.readJSON();
                                    r.gamerel(a.getz1());
                                    r.gamerel(a.getz2());
                                    r.gamerel(a.getz3());
                                    r.gamerel(a.getz4());
                                    r.gamerel(a.getz5());
                                }
                                catch(FileNotFoundException e) {
                                    e.printStackTrace();
                                }
                                break;
                            default:

                                String[] data = message.split(" ");

                                if(data[0].equals("simurp")){
                                    if (data.length > 1 && Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                                        if (urlValidator(data[1])) {
                                            try {
                                                Desktop.getDesktop().browse(new URI(data[1]));
                                            } catch (IOException | java.net.URISyntaxException e) {
                                                e.printStackTrace();
                                            }
                                        }
                                    }
                                }
                                else if (data[0].equals("StartApplicationmsg")){

                                    if (data.length > 2) {
                                        System.out.println(data[1]+" "+data[2]);
                                    }

                                }
                                else if (data[0].equals("KillAPPPID")){

                                    // only a numeric process id may reach the native code
                                    if (data.length > 1 && data[1].matches("[0-9]{1,10}")) {
                                        system.killProcess(data[1]);
                                    }

                                }
                                else if (data[0].equals("devn") && data.length > 2){
                                    Platform.runLater(()->{
                                        Toast.makeText(PCOID.getStage(),"Connected to "+data[1]+" "+data[2],Toast.LONG,Toast.SHORT,Toast.LONG);
                                    });

                                    PCOID dn = new PCOID();
                                    dn.devname("Connected to "+data[1]+" "+data[2]);

                                    Platform.runLater(() -> connectionStatusLabel.appendText("Connected to "+data[1]+" "+data[2]+"\n"));

                                }
                                else if(data[0].equals("stickMPCPS")){
                                    double x1 = Double.parseDouble(data[1]);
                                    double y1 = Double.parseDouble(data[2]);
                                    mousestk ff = new mousestk();
                                    ff.setdb(x1,y1);
                                }
                                else if(data[0].equals("stickRPCPS")){
                                    double x1 = Double.parseDouble(data[1]);
                                    double y1 = Double.parseDouble(data[2]);
                                    boolean cond1 = x1 > 0;
                                    boolean cond2 = y1 > 0;
                                    boolean cond3 = Math.abs(x1) > 2 * Math.abs(y1);
                                    boolean cond4 = Math.abs(y1) > 2 * Math.abs(x1);
                                    if (x1 == 0.0 && y1 == 0.0) {
                                        pos.setra(0);
                                        pos.setrb(0);
                                        pos.setrc(0);
                                        pos.setrd(0);
                                        pos.setre(0);
                                        pos.setrf(0);
                                        pos.setrg(0);
                                        pos.setrh(0);
                                        try {
                                            itemscom  a = su.readJSON();
                                            r.gamerel(a.getrsl1());
                                            r.gamerel(a.getrsl2());
                                            r.gamerel(a.getrsl3());
                                            r.gamerel(a.getrsl4());
                                            r.gamerel(a.getrsl5());
                                        }
                                        catch(FileNotFoundException e) {
                                            e.printStackTrace();
                                        }
                                        try {
                                            itemscom  a = su.readJSON();
                                            r.gamerel(a.getrsd1());
                                            r.gamerel(a.getrsd2());
                                            r.gamerel(a.getrsd3());
                                            r.gamerel(a.getrsd4());
                                            r.gamerel(a.getrsd5());
                                        }
                                        catch(FileNotFoundException e) {
                                            e.printStackTrace();
                                        }
                                        try {
                                            itemscom  a = su.readJSON();
                                            r.gamerel(a.getrsr1());
                                            r.gamerel(a.getrsr2());
                                            r.gamerel(a.getrsr3());
                                            r.gamerel(a.getrsr4());
                                            r.gamerel(a.getrsr5());
                                        }
                                        catch(FileNotFoundException e) {
                                            e.printStackTrace();
                                        }
                                        try {
                                            itemscom  a = su.readJSON();
                                            r.gamerel(a.getrsu1());
                                            r.gamerel(a.getrsu2());
                                            r.gamerel(a.getrsu3());
                                            r.gamerel(a.getrsu4());
                                            r.gamerel(a.getrsu5());
                                        }
                                        catch(FileNotFoundException e) {
                                            e.printStackTrace();
                                        }
                                        System.out.println("done");
                                        break;
                                    }
                                    else {
                                        if (!cond1 && !cond2 && !cond3 && !cond4) {
                                            pos.setra(0);
                                            pos.setrb(0);
                                            pos.setrc(0);
                                            pos.setrd(0);
                                            pos.setre(0);
                                            pos.setrg(0);
                                            pos.setrh(0);
                                            if(pos.getrf()==0) {
                                                pos.setrf(1);
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsl1());
                                                    r.gamerel(a.getrsl2());
                                                    r.gamerel(a.getrsl3());
                                                    r.gamerel(a.getrsl4());
                                                    r.gamerel(a.getrsl5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsd1());
                                                    r.gamerel(a.getrsd2());
                                                    r.gamerel(a.getrsd3());
                                                    r.gamerel(a.getrsd4());
                                                    r.gamerel(a.getrsd5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsr1());
                                                    r.gamerel(a.getrsr2());
                                                    r.gamerel(a.getrsr3());
                                                    r.gamerel(a.getrsr4());
                                                    r.gamerel(a.getrsr5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsu1());
                                                    r.gamerel(a.getrsu2());
                                                    r.gamerel(a.getrsu3());
                                                    r.gamerel(a.getrsu4());
                                                    r.gamerel(a.getrsu5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    p.gamepre(a.getrsl1());
                                                    p.gamepre(a.getrsl2());
                                                    p.gamepre(a.getrsl3());
                                                    p.gamepre(a.getrsl4());
                                                    p.gamepre(a.getrsl5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    p.gamepre(a.getrsu1());
                                                    p.gamepre(a.getrsu2());
                                                    p.gamepre(a.getrsu3());
                                                    p.gamepre(a.getrsu4());
                                                    p.gamepre(a.getrsu5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                System.out.println("F");
                                                break;
                                            }
                                        } else if ((!cond1 && !cond2 && !cond3 && cond4) || (cond1 && !cond2 && !cond3 && cond4)) {
                                            pos.setra(0);
                                            pos.setrb(0);
                                            pos.setrc(0);
                                            pos.setrd(0);
                                            pos.setrf(0);
                                            pos.setrg(0);
                                            pos.setrh(0);
                                            if(pos.getre()==0) {
                                                pos.setre(1);
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsl1());
                                                    r.gamerel(a.getrsl2());
                                                    r.gamerel(a.getrsl3());
                                                    r.gamerel(a.getrsl4());
                                                    r.gamerel(a.getrsl5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsd1());
                                                    r.gamerel(a.getrsd2());
                                                    r.gamerel(a.getrsd3());
                                                    r.gamerel(a.getrsd4());
                                                    r.gamerel(a.getrsd5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsr1());
                                                    r.gamerel(a.getrsr2());
                                                    r.gamerel(a.getrsr3());
                                                    r.gamerel(a.getrsr4());
                                                    r.gamerel(a.getrsr5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsu1());
                                                    r.gamerel(a.getrsu2());
                                                    r.gamerel(a.getrsu3());
                                                    r.gamerel(a.getrsu4());
                                                    r.gamerel(a.getrsu5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    p.gamepre(a.getrsu1());
                                                    p.gamepre(a.getrsu2());
                                                    p.gamepre(a.getrsu3());
                                                    p.gamepre(a.getrsu4());
                                                    p.gamepre(a.getrsu5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                System.out.println("E");
                                                break;
                                            }
                                        } else if ((!cond1 && !cond2 && cond3 && !cond4) || (!cond1 && cond2 && cond3 && !cond4)) {
                                            pos.setra(0);
                                            pos.setrb(0);
                                            pos.setrc(0);
                                            pos.setrd(0);
                                            pos.setre(0);
                                            pos.setrf(0);
                                            pos.setrh(0);
                                            if(pos.getrg()==0) {
                                                pos.setrg(1);
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsl1());
                                                    r.gamerel(a.getrsl2());
                                                    r.gamerel(a.getrsl3());
                                                    r.gamerel(a.getrsl4());
                                                    r.gamerel(a.getrsl5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsd1());
                                                    r.gamerel(a.getrsd2());
                                                    r.gamerel(a.getrsd3());
                                                    r.gamerel(a.getrsd4());
                                                    r.gamerel(a.getrsd5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsr1());
                                                    r.gamerel(a.getrsr2());
                                                    r.gamerel(a.getrsr3());
                                                    r.gamerel(a.getrsr4());
                                                    r.gamerel(a.getrsr5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsu1());
                                                    r.gamerel(a.getrsu2());
                                                    r.gamerel(a.getrsu3());
                                                    r.gamerel(a.getrsu4());
                                                    r.gamerel(a.getrsu5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    p.gamepre(a.getrsl1());
                                                    p.gamepre(a.getrsl2());
                                                    p.gamepre(a.getrsl3());
                                                    p.gamepre(a.getrsl4());
                                                    p.gamepre(a.getrsl5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                System.out.println("G");
                                                break;
                                            }
                                        } else if (!cond1 && cond2 && !cond3 && !cond4) {
                                            pos.setra(0);
                                            pos.setrb(0);
                                            pos.setrc(0);
                                            pos.setrd(0);
                                            pos.setre(0);
                                            pos.setrf(0);
                                            pos.setrg(0);
                                            if(pos.getrh()==0) {
                                                pos.setrh(1);
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsl1());
                                                    r.gamerel(a.getrsl2());
                                                    r.gamerel(a.getrsl3());
                                                    r.gamerel(a.getrsl4());
                                                    r.gamerel(a.getrsl5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsd1());
                                                    r.gamerel(a.getrsd2());
                                                    r.gamerel(a.getrsd3());
                                                    r.gamerel(a.getrsd4());
                                                    r.gamerel(a.getrsd5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsr1());
                                                    r.gamerel(a.getrsr2());
                                                    r.gamerel(a.getrsr3());
                                                    r.gamerel(a.getrsr4());
                                                    r.gamerel(a.getrsr5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsu1());
                                                    r.gamerel(a.getrsu2());
                                                    r.gamerel(a.getrsu3());
                                                    r.gamerel(a.getrsu4());
                                                    r.gamerel(a.getrsu5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    p.gamepre(a.getrsd1());
                                                    p.gamepre(a.getrsd2());
                                                    p.gamepre(a.getrsd3());
                                                    p.gamepre(a.getrsd4());
                                                    p.gamepre(a.getrsd5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    p.gamepre(a.getrsl1());
                                                    p.gamepre(a.getrsl2());
                                                    p.gamepre(a.getrsl3());
                                                    p.gamepre(a.getrsl4());
                                                    p.gamepre(a.getrsl5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                System.out.println("H");
                                                break;
                                            }
                                        } else if ((!cond1 && cond2 && !cond3 && cond4) || (cond1 && cond2 && !cond3 && cond4)) {
                                            pos.setrb(0);
                                            pos.setrc(0);
                                            pos.setrd(0);
                                            pos.setre(0);
                                            pos.setrf(0);
                                            pos.setrg(0);
                                            pos.setrh(0);
                                            if(pos.getra()==0) {
                                                pos.setra(1);
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsl1());
                                                    r.gamerel(a.getrsl2());
                                                    r.gamerel(a.getrsl3());
                                                    r.gamerel(a.getrsl4());
                                                    r.gamerel(a.getrsl5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsd1());
                                                    r.gamerel(a.getrsd2());
                                                    r.gamerel(a.getrsd3());
                                                    r.gamerel(a.getrsd4());
                                                    r.gamerel(a.getrsd5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsr1());
                                                    r.gamerel(a.getrsr2());
                                                    r.gamerel(a.getrsr3());
                                                    r.gamerel(a.getrsr4());
                                                    r.gamerel(a.getrsr5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsu1());
                                                    r.gamerel(a.getrsu2());
                                                    r.gamerel(a.getrsu3());
                                                    r.gamerel(a.getrsu4());
                                                    r.gamerel(a.getrsu5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    p.gamepre(a.getrsd1());
                                                    p.gamepre(a.getrsd2());
                                                    p.gamepre(a.getrsd3());
                                                    p.gamepre(a.getrsd4());
                                                    p.gamepre(a.getrsd5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                System.out.println("A");
                                                break;
                                            }
                                        } else if (cond1 && !cond2 && !cond3 && !cond4) {
                                            pos.setra(0);
                                            pos.setrb(0);
                                            pos.setrc(0);
                                            pos.setre(0);
                                            pos.setrf(0);
                                            pos.setrg(0);
                                            pos.setrh(0);
                                            if(pos.getrd()==0) {
                                                pos.setrd(1);
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsl1());
                                                    r.gamerel(a.getrsl2());
                                                    r.gamerel(a.getrsl3());
                                                    r.gamerel(a.getrsl4());
                                                    r.gamerel(a.getrsl5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsd1());
                                                    r.gamerel(a.getrsd2());
                                                    r.gamerel(a.getrsd3());
                                                    r.gamerel(a.getrsd4());
                                                    r.gamerel(a.getrsd5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsr1());
                                                    r.gamerel(a.getrsr2());
                                                    r.gamerel(a.getrsr3());
                                                    r.gamerel(a.getrsr4());
                                                    r.gamerel(a.getrsr5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsu1());
                                                    r.gamerel(a.getrsu2());
                                                    r.gamerel(a.getrsu3());
                                                    r.gamerel(a.getrsu4());
                                                    r.gamerel(a.getrsu5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    p.gamepre(a.getrsu1());
                                                    p.gamepre(a.getrsu2());
                                                    p.gamepre(a.getrsu3());
                                                    p.gamepre(a.getrsu4());
                                                    p.gamepre(a.getrsu5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    p.gamepre(a.getrsr1());
                                                    p.gamepre(a.getrsr2());
                                                    p.gamepre(a.getrsr3());
                                                    p.gamepre(a.getrsr4());
                                                    p.gamepre(a.getrsr5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                System.out.println("D");
                                                break;
                                            }
                                        } else if ((cond1 && !cond2 && cond3 && !cond4) || (cond1 && cond2 && cond3 && !cond4)) {
                                            pos.setra(0);
                                            pos.setrb(0);
                                            pos.setrd(0);
                                            pos.setre(0);
                                            pos.setrf(0);
                                            pos.setrg(0);
                                            pos.setrh(0);
                                            if (pos.getrc()==0) {
                                                pos.setrc(1);
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsl1());
                                                    r.gamerel(a.getrsl2());
                                                    r.gamerel(a.getrsl3());
                                                    r.gamerel(a.getrsl4());
                                                    r.gamerel(a.getrsl5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsd1());
                                                    r.gamerel(a.getrsd2());
                                                    r.gamerel(a.getrsd3());
                                                    r.gamerel(a.getrsd4());
                                                    r.gamerel(a.getrsd5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsr1());
                                                    r.gamerel(a.getrsr2());
                                                    r.gamerel(a.getrsr3());
                                                    r.gamerel(a.getrsr4());
                                                    r.gamerel(a.getrsr5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsu1());
                                                    r.gamerel(a.getrsu2());
                                                    r.gamerel(a.getrsu3());
                                                    r.gamerel(a.getrsu4());
                                                    r.gamerel(a.getrsu5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    p.gamepre(a.getrsr1());
                                                    p.gamepre(a.getrsr2());
                                                    p.gamepre(a.getrsr3());
                                                    p.gamepre(a.getrsr4());
                                                    p.gamepre(a.getrsr5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                System.out.println("C");
                                                break;
                                            }
                                        } else if (cond1 && cond2 && !cond3 && !cond4) {
                                            pos.setra(0);
                                            pos.setrc(0);
                                            pos.setrd(0);
                                            pos.setre(0);
                                            pos.setrf(0);
                                            pos.setrg(0);
                                            pos.setrh(0);
                                            if (pos.getrb()==0) {
                                                pos.setrb(1);
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsl1());
                                                    r.gamerel(a.getrsl2());
                                                    r.gamerel(a.getrsl3());
                                                    r.gamerel(a.getrsl4());
                                                    r.gamerel(a.getrsl5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsd1());
                                                    r.gamerel(a.getrsd2());
                                                    r.gamerel(a.getrsd3());
                                                    r.gamerel(a.getrsd4());
                                                    r.gamerel(a.getrsd5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsr1());
                                                    r.gamerel(a.getrsr2());
                                                    r.gamerel(a.getrsr3());
                                                    r.gamerel(a.getrsr4());
                                                    r.gamerel(a.getrsr5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getrsu1());
                                                    r.gamerel(a.getrsu2());
                                                    r.gamerel(a.getrsu3());
                                                    r.gamerel(a.getrsu4());
                                                    r.gamerel(a.getrsu5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    p.gamepre(a.getrsd1());
                                                    p.gamepre(a.getrsd2());
                                                    p.gamepre(a.getrsd3());
                                                    p.gamepre(a.getrsd4());
                                                    p.gamepre(a.getrsd5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }

                                                try {
                                                    itemscom a = su.readJSON();
                                                    p.gamepre(a.getrsr1());
                                                    p.gamepre(a.getrsr2());
                                                    p.gamepre(a.getrsr3());
                                                    p.gamepre(a.getrsr4());
                                                    p.gamepre(a.getrsr5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                System.out.println("B");
                                                break;
                                            }
                                        }
                                    }
                                }
                                else if(data[0].equals("stickLPCPS")){
                                    double x1 = Double.parseDouble(data[1]);
                                    double y1 = Double.parseDouble(data[2]);
                                    boolean cond1 = x1 > 0;
                                    boolean cond2 = y1 > 0;
                                    boolean cond3 = Math.abs(x1) > 2 * Math.abs(y1);
                                    boolean cond4 = Math.abs(y1) > 2 * Math.abs(x1);
                                    if (x1 == 0.0 && y1 == 0.0) {
                                        pos.setla(0);
                                        pos.setlb(0);
                                        pos.setlc(0);
                                        pos.setld(0);
                                        pos.setle(0);
                                        pos.setlf(0);
                                        pos.setlg(0);
                                        pos.setlh(0);
                                        try {
                                            itemscom  a = su.readJSON();
                                            r.gamerel(a.getlsl1());
                                            r.gamerel(a.getlsl2());
                                            r.gamerel(a.getlsl3());
                                            r.gamerel(a.getlsl4());
                                            r.gamerel(a.getlsl5());
                                        }
                                        catch(FileNotFoundException e) {
                                            e.printStackTrace();
                                        }
                                        try {
                                            itemscom  a = su.readJSON();
                                            r.gamerel(a.getlsd1());
                                            r.gamerel(a.getlsd2());
                                            r.gamerel(a.getlsd3());
                                            r.gamerel(a.getlsd4());
                                            r.gamerel(a.getlsd5());
                                        }
                                        catch(FileNotFoundException e) {
                                            e.printStackTrace();
                                        }
                                        try {
                                            itemscom  a = su.readJSON();
                                            r.gamerel(a.getlsr1());
                                            r.gamerel(a.getlsr2());
                                            r.gamerel(a.getlsr3());
                                            r.gamerel(a.getlsr4());
                                            r.gamerel(a.getlsr5());
                                        }
                                        catch(FileNotFoundException e) {
                                            e.printStackTrace();
                                        }
                                        try {
                                            itemscom  a = su.readJSON();
                                            r.gamerel(a.getlsu1());
                                            r.gamerel(a.getlsu2());
                                            r.gamerel(a.getlsu3());
                                            r.gamerel(a.getlsu4());
                                            r.gamerel(a.getlsu5());
                                        }
                                        catch(FileNotFoundException e) {
                                            e.printStackTrace();
                                        }
                                        System.out.println("done");
                                        break;
                                    }
                                    else {
                                        if (!cond1 && !cond2 && !cond3 && !cond4) {
                                            pos.setla(0);
                                            pos.setlb(0);
                                            pos.setlc(0);
                                            pos.setld(0);
                                            pos.setle(0);
                                            pos.setlg(0);
                                            pos.setlh(0);
                                            if(pos.getlf()==0) {
                                                pos.setlf(1);
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsl1());
                                                    r.gamerel(a.getlsl2());
                                                    r.gamerel(a.getlsl3());
                                                    r.gamerel(a.getlsl4());
                                                    r.gamerel(a.getlsl5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsd1());
                                                    r.gamerel(a.getlsd2());
                                                    r.gamerel(a.getlsd3());
                                                    r.gamerel(a.getlsd4());
                                                    r.gamerel(a.getlsd5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsr1());
                                                    r.gamerel(a.getlsr2());
                                                    r.gamerel(a.getlsr3());
                                                    r.gamerel(a.getlsr4());
                                                    r.gamerel(a.getlsr5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsu1());
                                                    r.gamerel(a.getlsu2());
                                                    r.gamerel(a.getlsu3());
                                                    r.gamerel(a.getlsu4());
                                                    r.gamerel(a.getlsu5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    p.gamepre(a.getlsl1());
                                                    p.gamepre(a.getlsl2());
                                                    p.gamepre(a.getlsl3());
                                                    p.gamepre(a.getlsl4());
                                                    p.gamepre(a.getlsl5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    p.gamepre(a.getlsu1());
                                                    p.gamepre(a.getlsu2());
                                                    p.gamepre(a.getlsu3());
                                                    p.gamepre(a.getlsu4());
                                                    p.gamepre(a.getlsu5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                System.out.println("F");
                                                break;
                                            }
                                        } else if ((!cond1 && !cond2 && !cond3 && cond4) || (cond1 && !cond2 && !cond3 && cond4)) {
                                            pos.setla(0);
                                            pos.setlb(0);
                                            pos.setlc(0);
                                            pos.setld(0);
                                            pos.setlf(0);
                                            pos.setlg(0);
                                            pos.setlh(0);
                                            if(pos.getle()==0) {
                                                pos.setle(1);
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsl1());
                                                    r.gamerel(a.getlsl2());
                                                    r.gamerel(a.getlsl3());
                                                    r.gamerel(a.getlsl4());
                                                    r.gamerel(a.getlsl5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsd1());
                                                    r.gamerel(a.getlsd2());
                                                    r.gamerel(a.getlsd3());
                                                    r.gamerel(a.getlsd4());
                                                    r.gamerel(a.getlsd5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsr1());
                                                    r.gamerel(a.getlsr2());
                                                    r.gamerel(a.getlsr3());
                                                    r.gamerel(a.getlsr4());
                                                    r.gamerel(a.getlsr5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsu1());
                                                    r.gamerel(a.getlsu2());
                                                    r.gamerel(a.getlsu3());
                                                    r.gamerel(a.getlsu4());
                                                    r.gamerel(a.getlsu5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    p.gamepre(a.getlsu1());
                                                    p.gamepre(a.getlsu2());
                                                    p.gamepre(a.getlsu3());
                                                    p.gamepre(a.getlsu4());
                                                    p.gamepre(a.getlsu5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                System.out.println("E");
                                                break;
                                            }
                                        } else if ((!cond1 && !cond2 && cond3 && !cond4) || (!cond1 && cond2 && cond3 && !cond4)) {
                                            pos.setla(0);
                                            pos.setlb(0);
                                            pos.setlc(0);
                                            pos.setld(0);
                                            pos.setle(0);
                                            pos.setlf(0);
                                            pos.setlh(0);
                                            if(pos.getlg()==0) {
                                                pos.setlg(1);
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsl1());
                                                    r.gamerel(a.getlsl2());
                                                    r.gamerel(a.getlsl3());
                                                    r.gamerel(a.getlsl4());
                                                    r.gamerel(a.getlsl5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsd1());
                                                    r.gamerel(a.getlsd2());
                                                    r.gamerel(a.getlsd3());
                                                    r.gamerel(a.getlsd4());
                                                    r.gamerel(a.getlsd5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsr1());
                                                    r.gamerel(a.getlsr2());
                                                    r.gamerel(a.getlsr3());
                                                    r.gamerel(a.getlsr4());
                                                    r.gamerel(a.getlsr5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsu1());
                                                    r.gamerel(a.getlsu2());
                                                    r.gamerel(a.getlsu3());
                                                    r.gamerel(a.getlsu4());
                                                    r.gamerel(a.getlsu5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    p.gamepre(a.getlsl1());
                                                    p.gamepre(a.getlsl2());
                                                    p.gamepre(a.getlsl3());
                                                    p.gamepre(a.getlsl4());
                                                    p.gamepre(a.getlsl5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                System.out.println("G");
                                                break;
                                            }
                                        } else if (!cond1 && cond2 && !cond3 && !cond4) {
                                            pos.setla(0);
                                            pos.setlb(0);
                                            pos.setlc(0);
                                            pos.setld(0);
                                            pos.setle(0);
                                            pos.setlf(0);
                                            pos.setlg(0);
                                            if(pos.getlh()==0) {
                                                pos.setlh(1);
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsl1());
                                                    r.gamerel(a.getlsl2());
                                                    r.gamerel(a.getlsl3());
                                                    r.gamerel(a.getlsl4());
                                                    r.gamerel(a.getlsl5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsd1());
                                                    r.gamerel(a.getlsd2());
                                                    r.gamerel(a.getlsd3());
                                                    r.gamerel(a.getlsd4());
                                                    r.gamerel(a.getlsd5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsr1());
                                                    r.gamerel(a.getlsr2());
                                                    r.gamerel(a.getlsr3());
                                                    r.gamerel(a.getlsr4());
                                                    r.gamerel(a.getlsr5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsu1());
                                                    r.gamerel(a.getlsu2());
                                                    r.gamerel(a.getlsu3());
                                                    r.gamerel(a.getlsu4());
                                                    r.gamerel(a.getlsu5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    p.gamepre(a.getlsd1());
                                                    p.gamepre(a.getlsd2());
                                                    p.gamepre(a.getlsd3());
                                                    p.gamepre(a.getlsd4());
                                                    p.gamepre(a.getlsd5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    p.gamepre(a.getlsl1());
                                                    p.gamepre(a.getlsl2());
                                                    p.gamepre(a.getlsl3());
                                                    p.gamepre(a.getlsl4());
                                                    p.gamepre(a.getlsl5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                System.out.println("H");
                                                break;
                                            }
                                        } else if ((!cond1 && cond2 && !cond3 && cond4) || (cond1 && cond2 && !cond3 && cond4)) {
                                            pos.setlb(0);
                                            pos.setlc(0);
                                            pos.setld(0);
                                            pos.setle(0);
                                            pos.setlf(0);
                                            pos.setlg(0);
                                            pos.setlh(0);
                                            if(pos.getla()==0) {
                                                pos.setla(1);
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsl1());
                                                    r.gamerel(a.getlsl2());
                                                    r.gamerel(a.getlsl3());
                                                    r.gamerel(a.getlsl4());
                                                    r.gamerel(a.getlsl5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsd1());
                                                    r.gamerel(a.getlsd2());
                                                    r.gamerel(a.getlsd3());
                                                    r.gamerel(a.getlsd4());
                                                    r.gamerel(a.getlsd5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsr1());
                                                    r.gamerel(a.getlsr2());
                                                    r.gamerel(a.getlsr3());
                                                    r.gamerel(a.getlsr4());
                                                    r.gamerel(a.getlsr5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsu1());
                                                    r.gamerel(a.getlsu2());
                                                    r.gamerel(a.getlsu3());
                                                    r.gamerel(a.getlsu4());
                                                    r.gamerel(a.getlsu5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    p.gamepre(a.getlsd1());
                                                    p.gamepre(a.getlsd2());
                                                    p.gamepre(a.getlsd3());
                                                    p.gamepre(a.getlsd4());
                                                    p.gamepre(a.getlsd5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                System.out.println("A");
                                                break;
                                            }
                                        } else if (cond1 && !cond2 && !cond3 && !cond4) {
                                            pos.setla(0);
                                            pos.setlb(0);
                                            pos.setlc(0);
                                            pos.setle(0);
                                            pos.setlf(0);
                                            pos.setlg(0);
                                            pos.setlh(0);
                                            if(pos.getld()==0) {
                                                pos.setld(1);
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsl1());
                                                    r.gamerel(a.getlsl2());
                                                    r.gamerel(a.getlsl3());
                                                    r.gamerel(a.getlsl4());
                                                    r.gamerel(a.getlsl5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsd1());
                                                    r.gamerel(a.getlsd2());
                                                    r.gamerel(a.getlsd3());
                                                    r.gamerel(a.getlsd4());
                                                    r.gamerel(a.getlsd5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsr1());
                                                    r.gamerel(a.getlsr2());
                                                    r.gamerel(a.getlsr3());
                                                    r.gamerel(a.getlsr4());
                                                    r.gamerel(a.getlsr5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsu1());
                                                    r.gamerel(a.getlsu2());
                                                    r.gamerel(a.getlsu3());
                                                    r.gamerel(a.getlsu4());
                                                    r.gamerel(a.getlsu5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    p.gamepre(a.getlsu1());
                                                    p.gamepre(a.getlsu2());
                                                    p.gamepre(a.getlsu3());
                                                    p.gamepre(a.getlsu4());
                                                    p.gamepre(a.getlsu5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    p.gamepre(a.getlsr1());
                                                    p.gamepre(a.getlsr2());
                                                    p.gamepre(a.getlsr3());
                                                    p.gamepre(a.getlsr4());
                                                    p.gamepre(a.getlsr5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                System.out.println("D");
                                                break;
                                            }
                                        } else if ((cond1 && !cond2 && cond3 && !cond4) || (cond1 && cond2 && cond3 && !cond4)) {
                                            pos.setla(0);
                                            pos.setlb(0);
                                            pos.setld(0);
                                            pos.setle(0);
                                            pos.setlf(0);
                                            pos.setlg(0);
                                            pos.setlh(0);
                                            if (pos.getlc()==0) {
                                                pos.setlc(1);
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsl1());
                                                    r.gamerel(a.getlsl2());
                                                    r.gamerel(a.getlsl3());
                                                    r.gamerel(a.getlsl4());
                                                    r.gamerel(a.getlsl5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsd1());
                                                    r.gamerel(a.getlsd2());
                                                    r.gamerel(a.getlsd3());
                                                    r.gamerel(a.getlsd4());
                                                    r.gamerel(a.getlsd5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsr1());
                                                    r.gamerel(a.getlsr2());
                                                    r.gamerel(a.getlsr3());
                                                    r.gamerel(a.getlsr4());
                                                    r.gamerel(a.getlsr5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsu1());
                                                    r.gamerel(a.getlsu2());
                                                    r.gamerel(a.getlsu3());
                                                    r.gamerel(a.getlsu4());
                                                    r.gamerel(a.getlsu5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    p.gamepre(a.getlsr1());
                                                    p.gamepre(a.getlsr2());
                                                    p.gamepre(a.getlsr3());
                                                    p.gamepre(a.getlsr4());
                                                    p.gamepre(a.getlsr5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                System.out.println("C");
                                                break;
                                            }
                                        } else if (cond1 && cond2 && !cond3 && !cond4) {
                                            pos.setla(0);
                                            pos.setlc(0);
                                            pos.setld(0);
                                            pos.setle(0);
                                            pos.setlf(0);
                                            pos.setlg(0);
                                            pos.setlh(0);
                                            if (pos.getlb()==0) {
                                                pos.setlb(1);
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsl1());
                                                    r.gamerel(a.getlsl2());
                                                    r.gamerel(a.getlsl3());
                                                    r.gamerel(a.getlsl4());
                                                    r.gamerel(a.getlsl5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsd1());
                                                    r.gamerel(a.getlsd2());
                                                    r.gamerel(a.getlsd3());
                                                    r.gamerel(a.getlsd4());
                                                    r.gamerel(a.getlsd5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsr1());
                                                    r.gamerel(a.getlsr2());
                                                    r.gamerel(a.getlsr3());
                                                    r.gamerel(a.getlsr4());
                                                    r.gamerel(a.getlsr5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    r.gamerel(a.getlsu1());
                                                    r.gamerel(a.getlsu2());
                                                    r.gamerel(a.getlsu3());
                                                    r.gamerel(a.getlsu4());
                                                    r.gamerel(a.getlsu5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                try {
                                                    itemscom a = su.readJSON();
                                                    p.gamepre(a.getlsd1());
                                                    p.gamepre(a.getlsd2());
                                                    p.gamepre(a.getlsd3());
                                                    p.gamepre(a.getlsd4());
                                                    p.gamepre(a.getlsd5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }

                                                try {
                                                    itemscom a = su.readJSON();
                                                    p.gamepre(a.getlsr1());
                                                    p.gamepre(a.getlsr2());
                                                    p.gamepre(a.getlsr3());
                                                    p.gamepre(a.getlsr4());
                                                    p.gamepre(a.getlsr5());
                                                } catch (FileNotFoundException e) {
                                                    e.printStackTrace();
                                                }
                                                System.out.println("B");
                                                break;
                                            }
                                        }
                                    }
                                }
                                else if (data[0].equals("acceleroMPCPS")){

                                    try {
                                        itemscom  a = su.readJSON();

                                        try {
                                            n[0] = new Float(data[1]);
                                            n[1] = new Float(data[2]);
                                            // System.out.println(data[1]);
                                            // System.out.println(data[2]);
                                            Thread mouse = new Thread(new Runnable() {

                                                @Override
                                                public void run() {
                                                    if("Mouse".equals(a.getaccelerometer())) {
                                                        Point am = MouseInfo.getPointerInfo().getLocation();
                                                        int x1 = (int) am.getX();
                                                        int y1 = (int) am.getY();

                                                        if(1.0>=a.getsensorse()){

                                                            double scale = 0.5;
                                                            int xnew = (int) (scale * n[1] + x1);
                                                            int ynew = (int) (scale * n[0] + y1);

                                                            robo.mouseMove(xnew, ynew);
                                                        }
                                                        else if ((2.0>=a.getsensorse())&&(1.0<a.getsensorse())){

                                                            double scale = 1;
                                                            int xnew = (int) (scale * n[1] + x1);
                                                            int ynew = (int) (scale * n[0] + y1);

                                                            robo.mouseMove(xnew, ynew);
                                                        }
                                                        else if((3.0>=a.getsensorse())&&(2.0<a.getsensorse())){

                                                            double scale = 2;
                                                            int xnew = (int) (scale * n[1] + x1);
                                                            int ynew = (int) (scale * n[0] + y1);

                                                            robo.mouseMove(xnew, ynew);
                                                        }  else if((4.0>=a.getsensorse())&&(3.0<a.getsensorse())){

                                                            double scale = 3;
                                                            int xnew = (int) (scale * n[1] + x1);
                                                            int ynew = (int) (scale * n[0] + y1);

                                                            robo.mouseMove(xnew, ynew);
                                                        }  else if((5.0>=a.getsensorse())&&(4.0<a.getsensorse())){

                                                            double scale = 4;
                                                            int xnew = (int) (scale * n[1] + x1);
                                                            int ynew = (int) (scale * n[0] + y1);

                                                            robo.mouseMove(xnew, ynew);
                                                        }  else if((6.0>=a.getsensorse())&&(5.0<a.getsensorse())){

                                                            double scale = 5;
                                                            int xnew = (int) (scale * n[1] + x1);
                                                            int ynew = (int) (scale * n[0] + y1);

                                                            robo.mouseMove(xnew, ynew);
                                                        }  else if((7.0>=a.getsensorse())&&(6.0<a.getsensorse())){

                                                            double scale = 6;
                                                            int xnew = (int) (scale * n[1] + x1);
                                                            int ynew = (int) (scale * n[0] + y1);

                                                            robo.mouseMove(xnew, ynew);
                                                        }  else if((8.0>=a.getsensorse())&&(7.0<a.getsensorse())){

                                                            double scale = 7;
                                                            int xnew = (int) (scale * n[1] + x1);
                                                            int ynew = (int) (scale * n[0] + y1);

                                                            robo.mouseMove(xnew, ynew);
                                                        }  else if((9.0>=a.getsensorse())&&(8.0<a.getsensorse())){

                                                            double scale = 8;
                                                            int xnew = (int) (scale * n[1] + x1);
                                                            int ynew = (int) (scale * n[0] + y1);

                                                            robo.mouseMove(xnew, ynew);
                                                        }else if(10.0==a.getsensorse()){

                                                            double scale = 10;
                                                            int xnew = (int) (scale * n[1] + x1);
                                                            int ynew = (int) (scale * n[0] + y1);

                                                            robo.mouseMove(xnew, ynew);
                                                        }


                                                    }
                                                }
                                            });
                                            mouse.run();
                                        } catch (Exception e) {
                                            // TODO Auto-generated catch block
                                        }
                                    }
                                    catch(FileNotFoundException e) {
                                        e.printStackTrace();
                                    }

                                }
                                else if (data[0].equals("acceleroKPCPS")){
                                    try {
                                        itemscom  a = su.readJSON();
                                        if("Keys".equals(a.getaccelerometer())){
                                            n[0] = new Float(data[1]);
                                            n[1] = new Float(data[2]);
                                            if (n[1] < -1) {
                                                r.gamerel(a.getarp1());
                                                r.gamerel(a.getarp2());
                                                r.gamerel(a.getarp3());
                                                r.gamerel(a.getarp4());
                                                r.gamerel(a.getarp5());

                                                p.gamepre(a.getalp1());
                                                p.gamepre(a.getalp2());
                                                p.gamepre(a.getalp3());
                                                p.gamepre(a.getalp4());
                                                p.gamepre(a.getalp5());

                                            } else if (n[1] > 1) {
                                                r.gamerel(a.getalp1());
                                                r.gamerel(a.getalp2());
                                                r.gamerel(a.getalp3());
                                                r.gamerel(a.getalp4());
                                                r.gamerel(a.getalp5());

                                                p.gamepre(a.getarp1());
                                                p.gamepre(a.getarp2());
                                                p.gamepre(a.getarp3());
                                                p.gamepre(a.getarp4());
                                                p.gamepre(a.getarp5());

                                            } else {
                                                r.gamerel(a.getalp1());
                                                r.gamerel(a.getalp2());
                                                r.gamerel(a.getalp3());
                                                r.gamerel(a.getalp4());
                                                r.gamerel(a.getalp5());

                                                r.gamerel(a.getarp1());
                                                r.gamerel(a.getarp2());
                                                r.gamerel(a.getarp3());
                                                r.gamerel(a.getarp4());
                                                r.gamerel(a.getarp5());

                                            }
                                            if (n[0] < -1) {
                                                r.gamerel(a.getadp1());
                                                r.gamerel(a.getadp2());
                                                r.gamerel(a.getadp3());
                                                r.gamerel(a.getadp4());
                                                r.gamerel(a.getadp5());

                                                p.gamepre(a.getaup1());
                                                p.gamepre(a.getaup2());
                                                p.gamepre(a.getaup3());
                                                p.gamepre(a.getaup4());
                                                p.gamepre(a.getaup5());

                                            } else if (n[0] > 1) {

                                                r.gamerel(a.getaup1());
                                                r.gamerel(a.getaup2());
                                                r.gamerel(a.getaup3());
                                                r.gamerel(a.getaup4());
                                                r.gamerel(a.getaup5());

                                                p.gamepre(a.getadp1());
                                                p.gamepre(a.getadp2());
                                                p.gamepre(a.getadp3());
                                                p.gamepre(a.getadp4());
                                                p.gamepre(a.getadp5());


                                            } else {
                                                r.gamerel(a.getadp1());
                                                r.gamerel(a.getadp2());
                                                r.gamerel(a.getadp3());
                                                r.gamerel(a.getadp4());
                                                r.gamerel(a.getadp5());

                                                r.gamerel(a.getaup1());
                                                r.gamerel(a.getaup2());
                                                r.gamerel(a.getaup3());
                                                r.gamerel(a.getaup4());
                                                r.gamerel(a.getaup5());

                                            }
                                        }
                                    }
                                    catch(FileNotFoundException e) {
                                        e.printStackTrace();
                                    }

                                }
                                else {
                                    MainScreenController ss=new MainScreenController();
                                    ss.dfd(message);
                                }
                                break;

                        }
                    } else {
                        break;
                    }
                } catch (EOFException e) {
                    break;
                } catch (ClassCastException | IndexOutOfBoundsException | NullPointerException | IllegalArgumentException e) {
                    e.printStackTrace();
                }
            }
        } catch (Exception e) {
            if (!(e instanceof java.net.SocketException)) {
                e.printStackTrace();
            }
        } finally {
            if (acceptedClient != null) PhoneScreenViewer.revoke(acceptedClient, null);
            synchronized (listener) {
                if (MainScreenController.serverSocket == listener) {
                    new mousestk().setdb(0.0, 0.0);
                    MainScreenController.clientSocket = null;
                    MainScreenController.objectOutputStream = null;
                }
            }
            Platform.runLater(() -> {
                if (MainScreenController.serverSocket == listener) {
                    resetButton.setDisable(false);
                    connectionStatusLabel.appendText("Disconnected\nStart Connection Again to connect\n");
                }
            });
        }
    }

    public static boolean urlValidator(String url)
    {
        UrlValidator defaultValidator = new UrlValidator();
        return defaultValidator.isValid(url);
    }

    private void showMessage(String message) {
        Platform.runLater(() -> {
            messageLabel.setText(message);
        });
    }

    public itemscom readJSON() throws FileNotFoundException {

        Gson gson = new GsonBuilder().create();
        playerinfo aB=new playerinfo();

        int pl = aB.getPlayers();
        String fileName = (pl >= 1 && pl <= 6) ? "player" + pl + ".json" : "player1.json";

        try (BufferedReader bufferedReader = new BufferedReader(new FileReader(AppFiles.file(fileName)))) {
            return gson.fromJson(bufferedReader, itemscom.class);
        } catch (FileNotFoundException e) {
            throw e;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

    }

}
