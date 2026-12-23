package PS.remotecontrolpc;

import PS.platform.AppFiles;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.jfoenix.controls.JFXComboBox;
import com.jfoenix.controls.JFXSlider;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.Cursor;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ScrollPane;
import javafx.stage.Stage;

import java.io.*;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.ResourceBundle;

public class gamefx  implements Initializable {

    ObservableList<String> key = FXCollections.observableArrayList("None","backspace +","tab +","enter +","shift +","ctrl +","alt +","pause/break +","caps lock +","escape +","page up +","page down +","end +","home +","left arrow +","up arrow +","right arrow +","down arrow +","insert +","delete +","0 +","1 +","2 +","3 +","4 +","5 +","6 +","7 +","8 +","9 +","a +","b +","c +","d +","e +","f +","g +","h +","i +","j +","k +","l +","m +","n +","o +","p +","q +","r +","s +","t +","u +","v +","w +","x +","y +","z +","left window key +","right window key +","select key +","numpad 0 +","numpad 1 +","numpad 2 +","numpad 3 +","numpad 4 +","numpad 5 +","numpad 6 +","numpad 7 +","numpad 8 +","numpad 9 +","multiply +","add +","subtract +","decimal point +","divide +","f1 +","f2 +","f3 +","f4 +","f5 +","f6 +","f7 +","f8 +","f9 +","f10 +","f11 +","f12 +","num lock +","scroll lock +","semi-colon +","equal sign +","comma +","dash +","period +","forward slash +","grave accent +","open bracket +","back slash +","close braket +","single quote +","Mouse left button +","Mouse right button +","space +","command +");
    ObservableList<String> player = FXCollections.observableArrayList("Player 1","Player 2","Player 3","Player 4","Player 5","Player 6");
    ObservableList<String> accelero = FXCollections.observableArrayList("OFF","Keys","Mouse");

    @FXML
    private ScrollPane scroll;

    @FXML
    private JFXSlider mousese;

    @FXML
    private JFXSlider sensorse;

    @FXML
    private JFXComboBox<String> accelerometer;

    @FXML
    private JFXComboBox<String> select1;

    @FXML
    private JFXComboBox<String> select2;

    @FXML
    private JFXComboBox<String> select3;

    @FXML
    private JFXComboBox<String> select4;

    @FXML
    private JFXComboBox<String> select5;

    @FXML
    private JFXComboBox<String> start1;

    @FXML
    private JFXComboBox<String> start2;

    @FXML
    private JFXComboBox<String> start3;

    @FXML
    private JFXComboBox<String> start4;

    @FXML
    private JFXComboBox<String> start5;

    @FXML
    private JFXComboBox<String> lu1;

    @FXML
    private JFXComboBox<String> lu2;

    @FXML
    private JFXComboBox<String> lu3;

    @FXML
    private JFXComboBox<String> lu4;

    @FXML
    private JFXComboBox<String> lu5;

    @FXML
    private JFXComboBox<String> ld1;

    @FXML
    private JFXComboBox<String> ld2;

    @FXML
    private JFXComboBox<String> ld3;

    @FXML
    private JFXComboBox<String> ld4;

    @FXML
    private JFXComboBox<String> ld5;

    @FXML
    private JFXComboBox<String> ll1;

    @FXML
    private JFXComboBox<String> ll2;

    @FXML
    private JFXComboBox<String> ll3;

    @FXML
    private JFXComboBox<String> ll4;

    @FXML
    private JFXComboBox<String> ll5;

    @FXML
    private JFXComboBox<String> lr1;

    @FXML
    private JFXComboBox<String> lr2;

    @FXML
    private JFXComboBox<String> lr3;

    @FXML
    private JFXComboBox<String> lr4;

    @FXML
    private JFXComboBox<String> lr5;

    @FXML
    private JFXComboBox<String> ru1;

    @FXML
    private JFXComboBox<String> ru2;

    @FXML
    private JFXComboBox<String> ru3;

    @FXML
    private JFXComboBox<String> ru4;

    @FXML
    private JFXComboBox<String> ru5;

    @FXML
    private JFXComboBox<String> rd1;

    @FXML
    private JFXComboBox<String> rd2;

    @FXML
    private JFXComboBox<String> rd3;

    @FXML
    private JFXComboBox<String> rd4;

    @FXML
    private JFXComboBox<String> rd5;

    @FXML
    private JFXComboBox<String> rl1;

    @FXML
    private JFXComboBox<String> rl2;

    @FXML
    private JFXComboBox<String> rl3;

    @FXML
    private JFXComboBox<String> rl4;

    @FXML
    private JFXComboBox<String> rl5;

    @FXML
    private JFXComboBox<String> rr1;

    @FXML
    private JFXComboBox<String> rr2;

    @FXML
    private JFXComboBox<String> rr3;

    @FXML
    private JFXComboBox<String> rr4;

    @FXML
    private JFXComboBox<String> rr5;

    @FXML
    private JFXComboBox<String> a1;

    @FXML
    private JFXComboBox<String> a2;

    @FXML
    private JFXComboBox<String> a3;

    @FXML
    private JFXComboBox<String> a4;

    @FXML
    private JFXComboBox<String> a5;

    @FXML
    private JFXComboBox<String> b1;

    @FXML
    private JFXComboBox<String> b2;

    @FXML
    private JFXComboBox<String> b3;

    @FXML
    private JFXComboBox<String> b4;

    @FXML
    private JFXComboBox<String> b5;

    @FXML
    private JFXComboBox<String> c1;

    @FXML
    private JFXComboBox<String> c2;

    @FXML
    private JFXComboBox<String> c3;

    @FXML
    private JFXComboBox<String> c4;

    @FXML
    private JFXComboBox<String> c5;

    @FXML
    private JFXComboBox<String> d1;

    @FXML
    private JFXComboBox<String> d2;

    @FXML
    private JFXComboBox<String> d3;

    @FXML
    private JFXComboBox<String> d4;

    @FXML
    private JFXComboBox<String> d5;

    @FXML
    private JFXComboBox<String> e1;

    @FXML
    private JFXComboBox<String> e2;

    @FXML
    private JFXComboBox<String> e3;

    @FXML
    private JFXComboBox<String> e4;

    @FXML
    private JFXComboBox<String> e5;

    @FXML
    private JFXComboBox<String> f1;

    @FXML
    private JFXComboBox<String> f2;

    @FXML
    private JFXComboBox<String> f3;

    @FXML
    private JFXComboBox<String> f4;

    @FXML
    private JFXComboBox<String> f5;

    @FXML
    private JFXComboBox<String> g1;

    @FXML
    private JFXComboBox<String> g2;

    @FXML
    private JFXComboBox<String> g3;

    @FXML
    private JFXComboBox<String> g4;

    @FXML
    private JFXComboBox<String> g5;

    @FXML
    private JFXComboBox<String> h1;

    @FXML
    private JFXComboBox<String> h2;

    @FXML
    private JFXComboBox<String> h3;

    @FXML
    private JFXComboBox<String> h4;

    @FXML
    private JFXComboBox<String> h5;

    @FXML
    private JFXComboBox<String> i1;

    @FXML
    private JFXComboBox<String> i2;

    @FXML
    private JFXComboBox<String> i3;

    @FXML
    private JFXComboBox<String> i4;

    @FXML
    private JFXComboBox<String> i5;

    @FXML
    private JFXComboBox<String> j1;

    @FXML
    private JFXComboBox<String> j2;

    @FXML
    private JFXComboBox<String> j3;

    @FXML
    private JFXComboBox<String> j4;

    @FXML
    private JFXComboBox<String> j5;

    @FXML
    private JFXComboBox<String> k1;

    @FXML
    private JFXComboBox<String> k2;

    @FXML
    private JFXComboBox<String> k3;

    @FXML
    private JFXComboBox<String> k4;

    @FXML
    private JFXComboBox<String> k5;

    @FXML
    private JFXComboBox<String> l1;

    @FXML
    private JFXComboBox<String> l2;

    @FXML
    private JFXComboBox<String> l3;

    @FXML
    private JFXComboBox<String> l4;

    @FXML
    private JFXComboBox<String> l5;

    @FXML
    private JFXComboBox<String> m1;

    @FXML
    private JFXComboBox<String> m2;

    @FXML
    private JFXComboBox<String> m3;

    @FXML
    private JFXComboBox<String> m4;

    @FXML
    private JFXComboBox<String> m5;

    @FXML
    private JFXComboBox<String> n1;

    @FXML
    private JFXComboBox<String> n2;

    @FXML
    private JFXComboBox<String> n3;

    @FXML
    private JFXComboBox<String> n4;

    @FXML
    private JFXComboBox<String> n5;

    @FXML
    private JFXComboBox<String> o1;

    @FXML
    private JFXComboBox<String> o2;

    @FXML
    private JFXComboBox<String> o3;

    @FXML
    private JFXComboBox<String> o4;

    @FXML
    private JFXComboBox<String> o5;

    @FXML
    private JFXComboBox<String> p1;

    @FXML
    private JFXComboBox<String> p2;

    @FXML
    private JFXComboBox<String> p3;

    @FXML
    private JFXComboBox<String> p4;

    @FXML
    private JFXComboBox<String> p5;

    @FXML
    private JFXComboBox<String> q1;

    @FXML
    private JFXComboBox<String> q2;

    @FXML
    private JFXComboBox<String> q3;

    @FXML
    private JFXComboBox<String> q4;

    @FXML
    private JFXComboBox<String> q5;

    @FXML
    private JFXComboBox<String> r1;

    @FXML
    private JFXComboBox<String> r2;

    @FXML
    private JFXComboBox<String> r3;

    @FXML
    private JFXComboBox<String> r4;

    @FXML
    private JFXComboBox<String> r5;

    @FXML
    private JFXComboBox<String> s1;

    @FXML
    private JFXComboBox<String> s2;

    @FXML
    private JFXComboBox<String> s3;

    @FXML
    private JFXComboBox<String> s4;

    @FXML
    private JFXComboBox<String> s5;

    @FXML
    private JFXComboBox<String> t1;

    @FXML
    private JFXComboBox<String> t2;

    @FXML
    private JFXComboBox<String> t3;

    @FXML
    private JFXComboBox<String> t4;

    @FXML
    private JFXComboBox<String> t5;

    @FXML
    private JFXComboBox<String> u1;

    @FXML
    private JFXComboBox<String> u2;

    @FXML
    private JFXComboBox<String> u3;

    @FXML
    private JFXComboBox<String> u4;

    @FXML
    private JFXComboBox<String> u5;

    @FXML
    private JFXComboBox<String> v1;

    @FXML
    private JFXComboBox<String> v2;

    @FXML
    private JFXComboBox<String> v3;

    @FXML
    private JFXComboBox<String> v4;

    @FXML
    private JFXComboBox<String> v5;

    @FXML
    private JFXComboBox<String> w1;

    @FXML
    private JFXComboBox<String> w2;

    @FXML
    private JFXComboBox<String> w3;

    @FXML
    private JFXComboBox<String> w4;

    @FXML
    private JFXComboBox<String> w5;

    @FXML
    private JFXComboBox<String> x1;

    @FXML
    private JFXComboBox<String> x2;

    @FXML
    private JFXComboBox<String> x3;

    @FXML
    private JFXComboBox<String> x4;

    @FXML
    private JFXComboBox<String> x5;

    @FXML
    private JFXComboBox<String> y1;

    @FXML
    private JFXComboBox<String> y2;

    @FXML
    private JFXComboBox<String> y3;

    @FXML
    private JFXComboBox<String> y4;

    @FXML
    private JFXComboBox<String> y5;

    @FXML
    private JFXComboBox<String> z1;

    @FXML
    private JFXComboBox<String> z2;

    @FXML
    private JFXComboBox<String> z3;

    @FXML
    private JFXComboBox<String> z4;

    @FXML
    private JFXComboBox<String> z5;

    @FXML
    private JFXComboBox<String> aup1;

    @FXML
    private JFXComboBox<String> aup2;

    @FXML
    private JFXComboBox<String> aup3;

    @FXML
    private JFXComboBox<String> aup4;

    @FXML
    private JFXComboBox<String> aup5;

    @FXML
    private JFXComboBox<String> adp1;

    @FXML
    private JFXComboBox<String> adp2;

    @FXML
    private JFXComboBox<String> adp3;

    @FXML
    private JFXComboBox<String> adp4;

    @FXML
    private JFXComboBox<String> adp5;

    @FXML
    private JFXComboBox<String> arp1;

    @FXML
    private JFXComboBox<String> arp2;

    @FXML
    private JFXComboBox<String> arp3;

    @FXML
    private JFXComboBox<String> arp4;

    @FXML
    private JFXComboBox<String> arp5;

    @FXML
    private JFXComboBox<String> alp1;

    @FXML
    private JFXComboBox<String> alp2;

    @FXML
    private JFXComboBox<String> alp3;

    @FXML
    private JFXComboBox<String> alp4;

    @FXML
    private JFXComboBox<String> alp5;

    @FXML
    private ComboBox<String> players;



    @Override
    public void initialize(URL arg0, ResourceBundle arg1) {
        scroll.setFitToWidth(true);
        scroll.setCursor(Cursor.DEFAULT);
        players.setItems(player);
        players.setValue("Player 1");
        File tmpDir = AppFiles.file("player1.json");
        boolean exists = tmpDir.exists();
        System.out.println(exists);
        player ids =new player();
        ids.setPlayers(1);
        if(exists) {
            gamefx su = new gamefx();
            itemscom ad = new itemscom();
            try{
                itemscom  a = su.readJSON();

                accelerometer.setItems(accelero);
                accelerometer.setValue(a.getaccelerometer());

                mousese.setValue(a.getmousese());
                sensorse.setValue(a.getsensorse());

                aup1.setItems(key);
                aup1.setValue(a.getaup1());

                aup2.setItems(key);
                aup2.setValue(a.getaup2());

                aup3.setItems(key);
                aup3.setValue(a.getaup3());

                aup4.setItems(key);
                aup4.setValue(a.getaup4());

                aup5.setItems(key);
                aup5.setValue(a.getaup5());

                adp1.setItems(key);
                adp1.setValue(a.getadp1());

                adp2.setItems(key);
                adp2.setValue(a.getadp2());

                adp3.setItems(key);
                adp3.setValue(a.getadp3());

                adp4.setItems(key);
                adp4.setValue(a.getadp4());

                adp5.setItems(key);
                adp5.setValue(a.getadp5());

                arp1.setItems(key);
                arp1.setValue(a.getarp1());

                arp2.setItems(key);
                arp2.setValue(a.getarp2());

                arp3.setItems(key);
                arp3.setValue(a.getarp3());

                arp4.setItems(key);
                arp4.setValue(a.getarp4());

                arp5.setItems(key);
                arp5.setValue(a.getarp5());

                alp1.setItems(key);
                alp1.setValue(a.getalp1());

                alp2.setItems(key);
                alp2.setValue(a.getalp2());

                alp3.setItems(key);
                alp3.setValue(a.getalp3());

                alp4.setItems(key);
                alp4.setValue(a.getalp4());

                alp5.setItems(key);
                alp5.setValue(a.getalp5());

                select1.setItems(key);
                select1.setValue(a.getselect1());

                select2.setItems(key);
                select2.setValue(a.getselect2());

                select3.setItems(key);
                select3.setValue(a.getselect3());

                select4.setItems(key);
                select4.setValue(a.getselect4());

                select5.setItems(key);
                select5.setValue(a.getselect5());

                start1.setItems(key);
                start1.setValue(a.getstart1());

                start2.setItems(key);
                start2.setValue(a.getstart2());

                start3.setItems(key);
                start3.setValue(a.getstart3());

                start4.setItems(key);
                start4.setValue(a.getstart4());

                start5.setItems(key);
                start5.setValue(a.getstart5());

                lu1.setItems(key);
                lu1.setValue(a.getlsu1());

                lu2.setItems(key);
                lu2.setValue(a.getlsu2());

                lu3.setItems(key);
                lu3.setValue(a.getlsu3());

                lu4.setItems(key);
                lu4.setValue(a.getlsu4());

                lu5.setItems(key);
                lu5.setValue(a.getlsu5());

                ld1.setItems(key);
                ld1.setValue(a.getlsd1());

                ld2.setItems(key);
                ld2.setValue(a.getlsd2());

                ld3.setItems(key);
                ld3.setValue(a.getlsd3());

                ld4.setItems(key);
                ld4.setValue(a.getlsd4());

                ld5.setItems(key);
                ld5.setValue(a.getlsd5());

                ll1.setItems(key);
                ll1.setValue(a.getlsl1());

                ll2.setItems(key);
                ll2.setValue(a.getlsl2());

                ll3.setItems(key);
                ll3.setValue(a.getlsl3());

                ll4.setItems(key);
                ll4.setValue(a.getlsl4());

                ll5.setItems(key);
                ll5.setValue(a.getlsl5());

                lr1.setItems(key);
                lr1.setValue(a.getlsr1());

                lr2.setItems(key);
                lr2.setValue(a.getlsr2());

                lr3.setItems(key);
                lr3.setValue(a.getlsr3());

                lr4.setItems(key);
                lr4.setValue(a.getlsr4());

                lr5.setItems(key);
                lr5.setValue(a.getlsr5());

                ru1.setItems(key);
                ru1.setValue(a.getrsu1());

                ru2.setItems(key);
                ru2.setValue(a.getrsu2());

                ru3.setItems(key);
                ru3.setValue(a.getrsu3());

                ru4.setItems(key);
                ru4.setValue(a.getrsu4());

                ru5.setItems(key);
                ru5.setValue(a.getrsu5());

                rd1.setItems(key);
                rd1.setValue(a.getrsd1());

                rd2.setItems(key);
                rd2.setValue(a.getrsd2());

                rd3.setItems(key);
                rd3.setValue(a.getrsd3());

                rd4.setItems(key);
                rd4.setValue(a.getrsd4());

                rd5.setItems(key);
                rd5.setValue(a.getrsd5());

                rl1.setItems(key);
                rl1.setValue(a.getrsl1());

                rl2.setItems(key);
                rl2.setValue(a.getrsl2());


                rl3.setItems(key);
                rl3.setValue(a.getrsl3());


                rl4.setItems(key);
                rl4.setValue(a.getrsl4());


                rl5.setItems(key);
                rl5.setValue(a.getrsl5());

                rr1.setItems(key);
                rr1.setValue(a.getrsr1());

                rr2.setItems(key);
                rr2.setValue(a.getrsr2());

                rr3.setItems(key);
                rr3.setValue(a.getrsr3());

                rr4.setItems(key);
                rr4.setValue(a.getrsr4());

                rr5.setItems(key);
                rr5.setValue(a.getrsr5());

                a1.setItems(key);
                a1.setValue(a.geta1());

                a2.setItems(key);
                a2.setValue(a.geta2());

                a3.setItems(key);
                a3.setValue(a.geta3());

                a4.setItems(key);
                a4.setValue(a.geta4());

                a5.setItems(key);
                a5.setValue(a.geta5());

                b1.setItems(key);
                b1.setValue(a.getb1());

                b2.setItems(key);
                b2.setValue(a.getb2());

                b3.setItems(key);
                b3.setValue(a.getb3());

                b4.setItems(key);
                b4.setValue(a.getb4());

                b5.setItems(key);
                b5.setValue(a.getb5());

                c1.setItems(key);
                c1.setValue(a.getc1());

                c2.setItems(key);
                c2.setValue(a.getc2());

                c3.setItems(key);
                c3.setValue(a.getc3());

                c4.setItems(key);
                c4.setValue(a.getc4());

                c5.setItems(key);
                c5.setValue(a.getc5());

                d1.setItems(key);
                d1.setValue(a.getd1());

                d2.setItems(key);
                d2.setValue(a.getd2());

                d3.setItems(key);
                d3.setValue(a.getd3());

                d4.setItems(key);
                d4.setValue(a.getd4());

                d5.setItems(key);
                d5.setValue(a.getd5());

                e1.setItems(key);
                e1.setValue(a.gete1());

                e2.setItems(key);
                e2.setValue(a.gete2());

                e3.setItems(key);
                e3.setValue(a.gete3());

                e4.setItems(key);
                e4.setValue(a.gete4());

                e5.setItems(key);
                e5.setValue(a.gete5());

                f1.setItems(key);
                f1.setValue(a.getf1());

                f2.setItems(key);
                f2.setValue(a.getf2());

                f3.setItems(key);
                f3.setValue(a.getf3());

                f4.setItems(key);
                f4.setValue(a.getf4());

                f5.setItems(key);
                f5.setValue(a.getf5());

                g1.setItems(key);
                g1.setValue(a.getg1());

                g2.setItems(key);
                g2.setValue(a.getg2());

                g3.setItems(key);
                g3.setValue(a.getg3());

                g4.setItems(key);
                g4.setValue(a.getg4());

                g5.setItems(key);
                g5.setValue(a.getg5());

                h1.setItems(key);
                h1.setValue(a.geth1());

                h2.setItems(key);
                h2.setValue(a.geth2());

                h3.setItems(key);
                h3.setValue(a.geth3());

                h4.setItems(key);
                h4.setValue(a.geth4());

                h5.setItems(key);
                h5.setValue(a.geth5());

                i1.setItems(key);
                i1.setValue(a.geti1());

                i2.setItems(key);
                i2.setValue(a.geti2());

                i3.setItems(key);
                i3.setValue(a.geti3());

                i4.setItems(key);
                i4.setValue(a.geti4());

                i5.setItems(key);
                i5.setValue(a.geti5());

                j1.setItems(key);
                j1.setValue(a.getj1());

                j2.setItems(key);
                j2.setValue(a.getj2());

                j3.setItems(key);
                j3.setValue(a.getj3());

                j4.setItems(key);
                j4.setValue(a.getj4());

                j5.setItems(key);
                j5.setValue(a.getj5());

                k1.setItems(key);
                k1.setValue(a.getk1());

                k2.setItems(key);
                k2.setValue(a.getk2());

                k3.setItems(key);
                k3.setValue(a.getk3());

                k4.setItems(key);
                k4.setValue(a.getk4());

                k5.setItems(key);
                k5.setValue(a.getk5());

                l1.setItems(key);
                l1.setValue(a.getl1());


                l2.setItems(key);
                l2.setValue(a.getl2());

                l3.setItems(key);
                l3.setValue(a.getl3());

                l4.setItems(key);
                l4.setValue(a.getl4());

                l5.setItems(key);
                l5.setValue(a.getl5());

                m1.setItems(key);
                m1.setValue(a.getm1());

                m2.setItems(key);
                m2.setValue(a.getm2());

                m3.setItems(key);
                m3.setValue(a.getm3());

                m4.setItems(key);
                m4.setValue(a.getm4());

                m5.setItems(key);
                m5.setValue(a.getm5());

                n1.setItems(key);
                n1.setValue(a.getn1());

                n2.setItems(key);
                n2.setValue(a.getn2());

                n3.setItems(key);
                n3.setValue(a.getn3());

                n4.setItems(key);
                n4.setValue(a.getn4());

                n5.setItems(key);
                n5.setValue(a.getn5());

                o1.setItems(key);
                o1.setValue(a.geto1());

                o2.setItems(key);
                o2.setValue(a.geto2());

                o3.setItems(key);
                o3.setValue(a.geto3());

                o4.setItems(key);
                o4.setValue(a.geto4());

                o5.setItems(key);
                o5.setValue(a.geto5());

                p1.setItems(key);
                p1.setValue(a.getp1());

                p2.setItems(key);
                p2.setValue(a.getp2());

                p3.setItems(key);
                p3.setValue(a.getp3());

                p4.setItems(key);
                p4.setValue(a.getp4());

                p5.setItems(key);
                p5.setValue(a.getp5());

                q1.setItems(key);
                q1.setValue(a.getq1());

                q2.setItems(key);
                q2.setValue(a.getq2());

                q3.setItems(key);
                q3.setValue(a.getq3());

                q4.setItems(key);
                q4.setValue(a.getq4());

                q5.setItems(key);
                q5.setValue(a.getq5());

                r1.setItems(key);
                r1.setValue(a.getr1());

                r2.setItems(key);
                r2.setValue(a.getr2());

                r3.setItems(key);
                r3.setValue(a.getr3());

                r4.setItems(key);
                r4.setValue(a.getr4());

                r5.setItems(key);
                r5.setValue(a.getr5());

                s1.setItems(key);
                s1.setValue(a.gets1());

                s2.setItems(key);
                s2.setValue(a.gets2());

                s3.setItems(key);
                s3.setValue(a.gets3());

                s4.setItems(key);
                s4.setValue(a.gets4());

                s5.setItems(key);
                s5.setValue(a.gets5());

                t1.setItems(key);
                t1.setValue(a.gett1());

                t2.setItems(key);
                t2.setValue(a.gett2());

                t3.setItems(key);
                t3.setValue(a.gett3());

                t4.setItems(key);
                t4.setValue(a.gett4());

                t5.setItems(key);
                t5.setValue(a.gett5());

                u1.setItems(key);
                u1.setValue(a.getu1());

                u2.setItems(key);
                u2.setValue(a.getu2());

                u3.setItems(key);
                u3.setValue(a.getu3());

                u4.setItems(key);
                u4.setValue(a.getu4());

                u5.setItems(key);
                u5.setValue(a.getu5());

                v1.setItems(key);
                v1.setValue(a.getv1());

                v2.setItems(key);
                v2.setValue(a.getv2());

                v3.setItems(key);
                v3.setValue(a.getv3());

                v4.setItems(key);
                v4.setValue(a.getv4());

                v5.setItems(key);
                v5.setValue(a.getv5());

                w1.setItems(key);
                w1.setValue(a.getw1());

                w2.setItems(key);
                w2.setValue(a.getw2());

                w3.setItems(key);
                w3.setValue(a.getw3());

                w4.setItems(key);
                w4.setValue(a.getw4());

                w5.setItems(key);
                w5.setValue(a.getw5());

                x1.setItems(key);
                x1.setValue(a.getx1());

                x2.setItems(key);
                x2.setValue(a.getx2());

                x3.setItems(key);
                x3.setValue(a.getx3());

                x4.setItems(key);
                x4.setValue(a.getx4());

                x5.setItems(key);
                x5.setValue(a.getx5());

                y1.setItems(key);
                y1.setValue(a.gety1());

                y2.setItems(key);
                y2.setValue(a.gety2());

                y3.setItems(key);
                y3.setValue(a.gety3());

                y4.setItems(key);
                y4.setValue(a.gety4());

                y5.setItems(key);
                y5.setValue(a.gety5());

                z1.setItems(key);
                z1.setValue(a.getz1());

                z2.setItems(key);
                z2.setValue(a.getz2());

                z3.setItems(key);
                z3.setValue(a.getz3());

                z4.setItems(key);
                z4.setValue(a.getz4());

                z5.setItems(key);
                z5.setValue(a.getz5());

            } catch (Exception e) {
                e.printStackTrace();
            }

        }
        else {

            accelerometer.setItems(accelero);
            accelerometer.setValue("OFF");

            mousese.setValue(1);
            sensorse.setValue(1);

            aup1.setItems(key);
            aup1.setValue("None");

            aup2.setItems(key);
            aup2.setValue("None");

            aup3.setItems(key);
            aup3.setValue("None");

            aup4.setItems(key);
            aup4.setValue("None");

            aup5.setItems(key);
            aup5.setValue("None");

            adp1.setItems(key);
            adp1.setValue("None");

            adp2.setItems(key);
            adp2.setValue("None");

            adp3.setItems(key);
            adp3.setValue("None");

            adp4.setItems(key);
            adp4.setValue("None");

            adp5.setItems(key);
            adp5.setValue("None");

            arp1.setItems(key);
            arp1.setValue("None");

            arp2.setItems(key);
            arp2.setValue("None");

            arp3.setItems(key);
            arp3.setValue("None");

            arp4.setItems(key);
            arp4.setValue("None");

            arp5.setItems(key);
            arp5.setValue("None");

            alp1.setItems(key);
            alp1.setValue("None");

            alp2.setItems(key);
            alp2.setValue("None");

            alp3.setItems(key);
            alp3.setValue("None");

            alp4.setItems(key);
            alp4.setValue("None");

            alp5.setItems(key);
            alp5.setValue("None");

            select1.setItems(key);
            select1.setValue("None");

            select2.setItems(key);
            select2.setValue("None");

            select3.setItems(key);
            select3.setValue("None");

            select4.setItems(key);
            select4.setValue("None");

            select5.setItems(key);
            select5.setValue("None");

            start1.setItems(key);
            start1.setValue("None");

            start2.setItems(key);
            start2.setValue("None");

            start3.setItems(key);
            start3.setValue("None");

            start4.setItems(key);
            start4.setValue("None");

            start5.setItems(key);
            start5.setValue("None");

            lu1.setItems(key);
            lu1.setValue("None");

            lu2.setItems(key);
            lu2.setValue("None");

            lu3.setItems(key);
            lu3.setValue("None");

            lu4.setItems(key);
            lu4.setValue("None");

            lu5.setItems(key);
            lu5.setValue("None");

            ld1.setItems(key);
            ld1.setValue("None");

            ld2.setItems(key);
            ld2.setValue("None");

            ld3.setItems(key);
            ld3.setValue("None");

            ld4.setItems(key);
            ld4.setValue("None");

            ld5.setItems(key);
            ld5.setValue("None");

            ll1.setItems(key);
            ll1.setValue("None");

            ll2.setItems(key);
            ll2.setValue("None");

            ll3.setItems(key);
            ll3.setValue("None");

            ll4.setItems(key);
            ll4.setValue("None");

            ll5.setItems(key);
            ll5.setValue("None");

            lr1.setItems(key);
            lr1.setValue("None");

            lr2.setItems(key);
            lr2.setValue("None");

            lr3.setItems(key);
            lr3.setValue("None");

            lr4.setItems(key);
            lr4.setValue("None");

            lr5.setItems(key);
            lr5.setValue("None");

            ru1.setItems(key);
            ru1.setValue("None");

            ru2.setItems(key);
            ru2.setValue("None");

            ru3.setItems(key);
            ru3.setValue("None");

            ru4.setItems(key);
            ru4.setValue("None");

            ru5.setItems(key);
            ru5.setValue("None");

            rd1.setItems(key);
            rd1.setValue("None");

            rd2.setItems(key);
            rd2.setValue("None");

            rd3.setItems(key);
            rd3.setValue("None");

            rd4.setItems(key);
            rd4.setValue("None");

            rd5.setItems(key);
            rd5.setValue("None");

            rl1.setItems(key);
            rl1.setValue("None");

            rl2.setItems(key);
            rl2.setValue("None");


            rl3.setItems(key);
            rl3.setValue("None");


            rl4.setItems(key);
            rl4.setValue("None");


            rl5.setItems(key);
            rl5.setValue("None");

            rr1.setItems(key);
            rr1.setValue("None");

            rr2.setItems(key);
            rr2.setValue("None");

            rr3.setItems(key);
            rr3.setValue("None");

            rr4.setItems(key);
            rr4.setValue("None");

            rr5.setItems(key);
            rr5.setValue("None");

            a1.setItems(key);
            a1.setValue("None");

            a2.setItems(key);
            a2.setValue("None");

            a3.setItems(key);
            a3.setValue("None");

            a4.setItems(key);
            a4.setValue("None");

            a5.setItems(key);
            a5.setValue("None");

            b1.setItems(key);
            b1.setValue("None");

            b2.setItems(key);
            b2.setValue("None");

            b3.setItems(key);
            b3.setValue("None");

            b4.setItems(key);
            b4.setValue("None");

            b5.setItems(key);
            b5.setValue("None");

            c1.setItems(key);
            c1.setValue("None");

            c2.setItems(key);
            c2.setValue("None");

            c3.setItems(key);
            c3.setValue("None");

            c4.setItems(key);
            c4.setValue("None");

            c5.setItems(key);
            c5.setValue("None");

            d1.setItems(key);
            d1.setValue("None");

            d2.setItems(key);
            d2.setValue("None");

            d3.setItems(key);
            d3.setValue("None");

            d4.setItems(key);
            d4.setValue("None");

            d5.setItems(key);
            d5.setValue("None");

            e1.setItems(key);
            e1.setValue("None");

            e2.setItems(key);
            e2.setValue("None");

            e3.setItems(key);
            e3.setValue("None");

            e4.setItems(key);
            e4.setValue("None");

            e5.setItems(key);
            e5.setValue("None");

            f1.setItems(key);
            f1.setValue("None");

            f2.setItems(key);
            f2.setValue("None");

            f3.setItems(key);
            f3.setValue("None");

            f4.setItems(key);
            f4.setValue("None");

            f5.setItems(key);
            f5.setValue("None");

            g1.setItems(key);
            g1.setValue("None");

            g2.setItems(key);
            g2.setValue("None");

            g3.setItems(key);
            g3.setValue("None");

            g4.setItems(key);
            g4.setValue("None");

            g5.setItems(key);
            g5.setValue("None");

            h1.setItems(key);
            h1.setValue("None");

            h2.setItems(key);
            h2.setValue("None");

            h3.setItems(key);
            h3.setValue("None");

            h4.setItems(key);
            h4.setValue("None");

            h5.setItems(key);
            h5.setValue("None");

            i1.setItems(key);
            i1.setValue("None");

            i2.setItems(key);
            i2.setValue("None");

            i3.setItems(key);
            i3.setValue("None");

            i4.setItems(key);
            i4.setValue("None");

            i5.setItems(key);
            i5.setValue("None");

            j1.setItems(key);
            j1.setValue("None");

            j2.setItems(key);
            j2.setValue("None");

            j3.setItems(key);
            j3.setValue("None");

            j4.setItems(key);
            j4.setValue("None");

            j5.setItems(key);
            j5.setValue("None");

            k1.setItems(key);
            k1.setValue("None");

            k2.setItems(key);
            k2.setValue("None");

            k3.setItems(key);
            k3.setValue("None");

            k4.setItems(key);
            k4.setValue("None");

            k5.setItems(key);
            k5.setValue("None");

            l1.setItems(key);
            l1.setValue("None");


            l2.setItems(key);
            l2.setValue("None");

            l3.setItems(key);
            l3.setValue("None");

            l4.setItems(key);
            l4.setValue("None");

            l5.setItems(key);
            l5.setValue("None");

            m1.setItems(key);
            m1.setValue("None");

            m2.setItems(key);
            m2.setValue("None");

            m3.setItems(key);
            m3.setValue("None");

            m4.setItems(key);
            m4.setValue("None");

            m5.setItems(key);
            m5.setValue("None");

            n1.setItems(key);
            n1.setValue("None");

            n2.setItems(key);
            n2.setValue("None");

            n3.setItems(key);
            n3.setValue("None");

            n4.setItems(key);
            n4.setValue("None");

            n5.setItems(key);
            n5.setValue("None");

            o1.setItems(key);
            o1.setValue("None");

            o2.setItems(key);
            o2.setValue("None");

            o3.setItems(key);
            o3.setValue("None");

            o4.setItems(key);
            o4.setValue("None");

            o5.setItems(key);
            o5.setValue("None");

            p1.setItems(key);
            p1.setValue("None");

            p2.setItems(key);
            p2.setValue("None");

            p3.setItems(key);
            p3.setValue("None");

            p4.setItems(key);
            p4.setValue("None");

            p5.setItems(key);
            p5.setValue("None");

            q1.setItems(key);
            q1.setValue("None");

            q2.setItems(key);
            q2.setValue("None");

            q3.setItems(key);
            q3.setValue("None");

            q4.setItems(key);
            q4.setValue("None");

            q5.setItems(key);
            q5.setValue("None");

            r1.setItems(key);
            r1.setValue("None");

            r2.setItems(key);
            r2.setValue("None");

            r3.setItems(key);
            r3.setValue("None");

            r4.setItems(key);
            r4.setValue("None");

            r5.setItems(key);
            r5.setValue("None");

            s1.setItems(key);
            s1.setValue("None");

            s2.setItems(key);
            s2.setValue("None");

            s3.setItems(key);
            s3.setValue("None");

            s4.setItems(key);
            s4.setValue("None");

            s5.setItems(key);
            s5.setValue("None");

            t1.setItems(key);
            t1.setValue("None");

            t2.setItems(key);
            t2.setValue("None");

            t3.setItems(key);
            t3.setValue("None");

            t4.setItems(key);
            t4.setValue("None");

            t5.setItems(key);
            t5.setValue("None");

            u1.setItems(key);
            u1.setValue("None");

            u2.setItems(key);
            u2.setValue("None");

            u3.setItems(key);
            u3.setValue("None");

            u4.setItems(key);
            u4.setValue("None");

            u5.setItems(key);
            u5.setValue("None");

            v1.setItems(key);
            v1.setValue("None");

            v2.setItems(key);
            v2.setValue("None");

            v3.setItems(key);
            v3.setValue("None");

            v4.setItems(key);
            v4.setValue("None");

            v5.setItems(key);
            v5.setValue("None");

            w1.setItems(key);
            w1.setValue("None");

            w2.setItems(key);
            w2.setValue("None");

            w3.setItems(key);
            w3.setValue("None");

            w4.setItems(key);
            w4.setValue("None");

            w5.setItems(key);
            w5.setValue("None");

            x1.setItems(key);
            x1.setValue("None");

            x2.setItems(key);
            x2.setValue("None");

            x3.setItems(key);
            x3.setValue("None");

            x4.setItems(key);
            x4.setValue("None");

            x5.setItems(key);
            x5.setValue("None");

            y1.setItems(key);
            y1.setValue("None");

            y2.setItems(key);
            y2.setValue("None");

            y3.setItems(key);
            y3.setValue("None");

            y4.setItems(key);
            y4.setValue("None");

            y5.setItems(key);
            y5.setValue("None");

            z1.setItems(key);
            z1.setValue("None");

            z2.setItems(key);
            z2.setValue("None");

            z3.setItems(key);
            z3.setValue("None");

            z4.setItems(key);
            z4.setValue("None");

            z5.setItems(key);
            z5.setValue("None");

        }


    }

    public void playerscom(javafx.event.ActionEvent event) {
        String s = players.getSelectionModel().getSelectedItem().toString();
       player  id = new player();

        switch (s){

            case "Player 1":
                 id.setPlayers(1);
                File tmpDir = AppFiles.file("player1.json");
                boolean exists = tmpDir.exists();
                System.out.println(exists);
                if(exists) {
                    gamefx su = new gamefx();
                    itemscom ad = new itemscom();
                    try{
                        itemscom  a = su.readJSON();

                        accelerometer.setItems(accelero);
                        accelerometer.setValue(a.getaccelerometer());

                        mousese.setValue(a.getmousese());
                        sensorse.setValue(a.getsensorse());

                        aup1.setItems(key);
                        aup1.setValue(a.getaup1());

                        aup2.setItems(key);
                        aup2.setValue(a.getaup2());

                        aup3.setItems(key);
                        aup3.setValue(a.getaup3());

                        aup4.setItems(key);
                        aup4.setValue(a.getaup4());

                        aup5.setItems(key);
                        aup5.setValue(a.getaup5());

                        adp1.setItems(key);
                        adp1.setValue(a.getadp1());

                        adp2.setItems(key);
                        adp2.setValue(a.getadp2());

                        adp3.setItems(key);
                        adp3.setValue(a.getadp3());

                        adp4.setItems(key);
                        adp4.setValue(a.getadp4());

                        adp5.setItems(key);
                        adp5.setValue(a.getadp5());

                        arp1.setItems(key);
                        arp1.setValue(a.getarp1());

                        arp2.setItems(key);
                        arp2.setValue(a.getarp2());

                        arp3.setItems(key);
                        arp3.setValue(a.getarp3());

                        arp4.setItems(key);
                        arp4.setValue(a.getarp4());

                        arp5.setItems(key);
                        arp5.setValue(a.getarp5());

                        alp1.setItems(key);
                        alp1.setValue(a.getalp1());

                        alp2.setItems(key);
                        alp2.setValue(a.getalp2());

                        alp3.setItems(key);
                        alp3.setValue(a.getalp3());

                        alp4.setItems(key);
                        alp4.setValue(a.getalp4());

                        alp5.setItems(key);
                        alp5.setValue(a.getalp5());

                        select1.setItems(key);
                        select1.setValue(a.getselect1());

                        select2.setItems(key);
                        select2.setValue(a.getselect2());

                        select3.setItems(key);
                        select3.setValue(a.getselect3());

                        select4.setItems(key);
                        select4.setValue(a.getselect4());

                        select5.setItems(key);
                        select5.setValue(a.getselect5());

                        start1.setItems(key);
                        start1.setValue(a.getstart1());

                        start2.setItems(key);
                        start2.setValue(a.getstart2());

                        start3.setItems(key);
                        start3.setValue(a.getstart3());

                        start4.setItems(key);
                        start4.setValue(a.getstart4());

                        start5.setItems(key);
                        start5.setValue(a.getstart5());

                        lu1.setItems(key);
                        lu1.setValue(a.getlsu1());

                        lu2.setItems(key);
                        lu2.setValue(a.getlsu2());

                        lu3.setItems(key);
                        lu3.setValue(a.getlsu3());

                        lu4.setItems(key);
                        lu4.setValue(a.getlsu4());

                        lu5.setItems(key);
                        lu5.setValue(a.getlsu5());

                        ld1.setItems(key);
                        ld1.setValue(a.getlsd1());

                        ld2.setItems(key);
                        ld2.setValue(a.getlsd2());

                        ld3.setItems(key);
                        ld3.setValue(a.getlsd3());

                        ld4.setItems(key);
                        ld4.setValue(a.getlsd4());

                        ld5.setItems(key);
                        ld5.setValue(a.getlsd5());

                        ll1.setItems(key);
                        ll1.setValue(a.getlsl1());

                        ll2.setItems(key);
                        ll2.setValue(a.getlsl2());

                        ll3.setItems(key);
                        ll3.setValue(a.getlsl3());

                        ll4.setItems(key);
                        ll4.setValue(a.getlsl4());

                        ll5.setItems(key);
                        ll5.setValue(a.getlsl5());

                        lr1.setItems(key);
                        lr1.setValue(a.getlsr1());

                        lr2.setItems(key);
                        lr2.setValue(a.getlsr2());

                        lr3.setItems(key);
                        lr3.setValue(a.getlsr3());

                        lr4.setItems(key);
                        lr4.setValue(a.getlsr4());

                        lr5.setItems(key);
                        lr5.setValue(a.getlsr5());

                        ru1.setItems(key);
                        ru1.setValue(a.getrsu1());

                        ru2.setItems(key);
                        ru2.setValue(a.getrsu2());

                        ru3.setItems(key);
                        ru3.setValue(a.getrsu3());

                        ru4.setItems(key);
                        ru4.setValue(a.getrsu4());

                        ru5.setItems(key);
                        ru5.setValue(a.getrsu5());

                        rd1.setItems(key);
                        rd1.setValue(a.getrsd1());

                        rd2.setItems(key);
                        rd2.setValue(a.getrsd2());

                        rd3.setItems(key);
                        rd3.setValue(a.getrsd3());

                        rd4.setItems(key);
                        rd4.setValue(a.getrsd4());

                        rd5.setItems(key);
                        rd5.setValue(a.getrsd5());

                        rl1.setItems(key);
                        rl1.setValue(a.getrsl1());

                        rl2.setItems(key);
                        rl2.setValue(a.getrsl2());


                        rl3.setItems(key);
                        rl3.setValue(a.getrsl3());


                        rl4.setItems(key);
                        rl4.setValue(a.getrsl4());


                        rl5.setItems(key);
                        rl5.setValue(a.getrsl5());

                        rr1.setItems(key);
                        rr1.setValue(a.getrsr1());

                        rr2.setItems(key);
                        rr2.setValue(a.getrsr2());

                        rr3.setItems(key);
                        rr3.setValue(a.getrsr3());

                        rr4.setItems(key);
                        rr4.setValue(a.getrsr4());

                        rr5.setItems(key);
                        rr5.setValue(a.getrsr5());

                        a1.setItems(key);
                        a1.setValue(a.geta1());

                        a2.setItems(key);
                        a2.setValue(a.geta2());

                        a3.setItems(key);
                        a3.setValue(a.geta3());

                        a4.setItems(key);
                        a4.setValue(a.geta4());

                        a5.setItems(key);
                        a5.setValue(a.geta5());

                        b1.setItems(key);
                        b1.setValue(a.getb1());

                        b2.setItems(key);
                        b2.setValue(a.getb2());

                        b3.setItems(key);
                        b3.setValue(a.getb3());

                        b4.setItems(key);
                        b4.setValue(a.getb4());

                        b5.setItems(key);
                        b5.setValue(a.getb5());

                        c1.setItems(key);
                        c1.setValue(a.getc1());

                        c2.setItems(key);
                        c2.setValue(a.getc2());

                        c3.setItems(key);
                        c3.setValue(a.getc3());

                        c4.setItems(key);
                        c4.setValue(a.getc4());

                        c5.setItems(key);
                        c5.setValue(a.getc5());

                        d1.setItems(key);
                        d1.setValue(a.getd1());

                        d2.setItems(key);
                        d2.setValue(a.getd2());

                        d3.setItems(key);
                        d3.setValue(a.getd3());

                        d4.setItems(key);
                        d4.setValue(a.getd4());

                        d5.setItems(key);
                        d5.setValue(a.getd5());

                        e1.setItems(key);
                        e1.setValue(a.gete1());

                        e2.setItems(key);
                        e2.setValue(a.gete2());

                        e3.setItems(key);
                        e3.setValue(a.gete3());

                        e4.setItems(key);
                        e4.setValue(a.gete4());

                        e5.setItems(key);
                        e5.setValue(a.gete5());

                        f1.setItems(key);
                        f1.setValue(a.getf1());

                        f2.setItems(key);
                        f2.setValue(a.getf2());

                        f3.setItems(key);
                        f3.setValue(a.getf3());

                        f4.setItems(key);
                        f4.setValue(a.getf4());

                        f5.setItems(key);
                        f5.setValue(a.getf5());

                        g1.setItems(key);
                        g1.setValue(a.getg1());

                        g2.setItems(key);
                        g2.setValue(a.getg2());

                        g3.setItems(key);
                        g3.setValue(a.getg3());

                        g4.setItems(key);
                        g4.setValue(a.getg4());

                        g5.setItems(key);
                        g5.setValue(a.getg5());

                        h1.setItems(key);
                        h1.setValue(a.geth1());

                        h2.setItems(key);
                        h2.setValue(a.geth2());

                        h3.setItems(key);
                        h3.setValue(a.geth3());

                        h4.setItems(key);
                        h4.setValue(a.geth4());

                        h5.setItems(key);
                        h5.setValue(a.geth5());

                        i1.setItems(key);
                        i1.setValue(a.geti1());

                        i2.setItems(key);
                        i2.setValue(a.geti2());

                        i3.setItems(key);
                        i3.setValue(a.geti3());

                        i4.setItems(key);
                        i4.setValue(a.geti4());

                        i5.setItems(key);
                        i5.setValue(a.geti5());

                        j1.setItems(key);
                        j1.setValue(a.getj1());

                        j2.setItems(key);
                        j2.setValue(a.getj2());

                        j3.setItems(key);
                        j3.setValue(a.getj3());

                        j4.setItems(key);
                        j4.setValue(a.getj4());

                        j5.setItems(key);
                        j5.setValue(a.getj5());

                        k1.setItems(key);
                        k1.setValue(a.getk1());

                        k2.setItems(key);
                        k2.setValue(a.getk2());

                        k3.setItems(key);
                        k3.setValue(a.getk3());

                        k4.setItems(key);
                        k4.setValue(a.getk4());

                        k5.setItems(key);
                        k5.setValue(a.getk5());

                        l1.setItems(key);
                        l1.setValue(a.getl1());


                        l2.setItems(key);
                        l2.setValue(a.getl2());

                        l3.setItems(key);
                        l3.setValue(a.getl3());

                        l4.setItems(key);
                        l4.setValue(a.getl4());

                        l5.setItems(key);
                        l5.setValue(a.getl5());

                        m1.setItems(key);
                        m1.setValue(a.getm1());

                        m2.setItems(key);
                        m2.setValue(a.getm2());

                        m3.setItems(key);
                        m3.setValue(a.getm3());

                        m4.setItems(key);
                        m4.setValue(a.getm4());

                        m5.setItems(key);
                        m5.setValue(a.getm5());

                        n1.setItems(key);
                        n1.setValue(a.getn1());

                        n2.setItems(key);
                        n2.setValue(a.getn2());

                        n3.setItems(key);
                        n3.setValue(a.getn3());

                        n4.setItems(key);
                        n4.setValue(a.getn4());

                        n5.setItems(key);
                        n5.setValue(a.getn5());

                        o1.setItems(key);
                        o1.setValue(a.geto1());

                        o2.setItems(key);
                        o2.setValue(a.geto2());

                        o3.setItems(key);
                        o3.setValue(a.geto3());

                        o4.setItems(key);
                        o4.setValue(a.geto4());

                        o5.setItems(key);
                        o5.setValue(a.geto5());

                        p1.setItems(key);
                        p1.setValue(a.getp1());

                        p2.setItems(key);
                        p2.setValue(a.getp2());

                        p3.setItems(key);
                        p3.setValue(a.getp3());

                        p4.setItems(key);
                        p4.setValue(a.getp4());

                        p5.setItems(key);
                        p5.setValue(a.getp5());

                        q1.setItems(key);
                        q1.setValue(a.getq1());

                        q2.setItems(key);
                        q2.setValue(a.getq2());

                        q3.setItems(key);
                        q3.setValue(a.getq3());

                        q4.setItems(key);
                        q4.setValue(a.getq4());

                        q5.setItems(key);
                        q5.setValue(a.getq5());

                        r1.setItems(key);
                        r1.setValue(a.getr1());

                        r2.setItems(key);
                        r2.setValue(a.getr2());

                        r3.setItems(key);
                        r3.setValue(a.getr3());

                        r4.setItems(key);
                        r4.setValue(a.getr4());

                        r5.setItems(key);
                        r5.setValue(a.getr5());

                        s1.setItems(key);
                        s1.setValue(a.gets1());

                        s2.setItems(key);
                        s2.setValue(a.gets2());

                        s3.setItems(key);
                        s3.setValue(a.gets3());

                        s4.setItems(key);
                        s4.setValue(a.gets4());

                        s5.setItems(key);
                        s5.setValue(a.gets5());

                        t1.setItems(key);
                        t1.setValue(a.gett1());

                        t2.setItems(key);
                        t2.setValue(a.gett2());

                        t3.setItems(key);
                        t3.setValue(a.gett3());

                        t4.setItems(key);
                        t4.setValue(a.gett4());

                        t5.setItems(key);
                        t5.setValue(a.gett5());

                        u1.setItems(key);
                        u1.setValue(a.getu1());

                        u2.setItems(key);
                        u2.setValue(a.getu2());

                        u3.setItems(key);
                        u3.setValue(a.getu3());

                        u4.setItems(key);
                        u4.setValue(a.getu4());

                        u5.setItems(key);
                        u5.setValue(a.getu5());

                        v1.setItems(key);
                        v1.setValue(a.getv1());

                        v2.setItems(key);
                        v2.setValue(a.getv2());

                        v3.setItems(key);
                        v3.setValue(a.getv3());

                        v4.setItems(key);
                        v4.setValue(a.getv4());

                        v5.setItems(key);
                        v5.setValue(a.getv5());

                        w1.setItems(key);
                        w1.setValue(a.getw1());

                        w2.setItems(key);
                        w2.setValue(a.getw2());

                        w3.setItems(key);
                        w3.setValue(a.getw3());

                        w4.setItems(key);
                        w4.setValue(a.getw4());

                        w5.setItems(key);
                        w5.setValue(a.getw5());

                        x1.setItems(key);
                        x1.setValue(a.getx1());

                        x2.setItems(key);
                        x2.setValue(a.getx2());

                        x3.setItems(key);
                        x3.setValue(a.getx3());

                        x4.setItems(key);
                        x4.setValue(a.getx4());

                        x5.setItems(key);
                        x5.setValue(a.getx5());

                        y1.setItems(key);
                        y1.setValue(a.gety1());

                        y2.setItems(key);
                        y2.setValue(a.gety2());

                        y3.setItems(key);
                        y3.setValue(a.gety3());

                        y4.setItems(key);
                        y4.setValue(a.gety4());

                        y5.setItems(key);
                        y5.setValue(a.gety5());

                        z1.setItems(key);
                        z1.setValue(a.getz1());

                        z2.setItems(key);
                        z2.setValue(a.getz2());

                        z3.setItems(key);
                        z3.setValue(a.getz3());

                        z4.setItems(key);
                        z4.setValue(a.getz4());

                        z5.setItems(key);
                        z5.setValue(a.getz5());

                    } catch (Exception e) {
                        e.printStackTrace();
                    }

                }
                else {

                    accelerometer.setItems(accelero);
                    accelerometer.setValue("OFF");

                    mousese.setValue(1);
                    sensorse.setValue(1);

                    aup1.setItems(key);
                    aup1.setValue("None");

                    aup2.setItems(key);
                    aup2.setValue("None");

                    aup3.setItems(key);
                    aup3.setValue("None");

                    aup4.setItems(key);
                    aup4.setValue("None");

                    aup5.setItems(key);
                    aup5.setValue("None");

                    adp1.setItems(key);
                    adp1.setValue("None");

                    adp2.setItems(key);
                    adp2.setValue("None");

                    adp3.setItems(key);
                    adp3.setValue("None");

                    adp4.setItems(key);
                    adp4.setValue("None");

                    adp5.setItems(key);
                    adp5.setValue("None");

                    arp1.setItems(key);
                    arp1.setValue("None");

                    arp2.setItems(key);
                    arp2.setValue("None");

                    arp3.setItems(key);
                    arp3.setValue("None");

                    arp4.setItems(key);
                    arp4.setValue("None");

                    arp5.setItems(key);
                    arp5.setValue("None");

                    alp1.setItems(key);
                    alp1.setValue("None");

                    alp2.setItems(key);
                    alp2.setValue("None");

                    alp3.setItems(key);
                    alp3.setValue("None");

                    alp4.setItems(key);
                    alp4.setValue("None");

                    alp5.setItems(key);
                    alp5.setValue("None");

                    select1.setItems(key);
                    select1.setValue("None");

                    select2.setItems(key);
                    select2.setValue("None");

                    select3.setItems(key);
                    select3.setValue("None");

                    select4.setItems(key);
                    select4.setValue("None");

                    select5.setItems(key);
                    select5.setValue("None");

                    start1.setItems(key);
                    start1.setValue("None");

                    start2.setItems(key);
                    start2.setValue("None");

                    start3.setItems(key);
                    start3.setValue("None");

                    start4.setItems(key);
                    start4.setValue("None");

                    start5.setItems(key);
                    start5.setValue("None");

                    lu1.setItems(key);
                    lu1.setValue("None");

                    lu2.setItems(key);
                    lu2.setValue("None");

                    lu3.setItems(key);
                    lu3.setValue("None");

                    lu4.setItems(key);
                    lu4.setValue("None");

                    lu5.setItems(key);
                    lu5.setValue("None");

                    ld1.setItems(key);
                    ld1.setValue("None");

                    ld2.setItems(key);
                    ld2.setValue("None");

                    ld3.setItems(key);
                    ld3.setValue("None");

                    ld4.setItems(key);
                    ld4.setValue("None");

                    ld5.setItems(key);
                    ld5.setValue("None");

                    ll1.setItems(key);
                    ll1.setValue("None");

                    ll2.setItems(key);
                    ll2.setValue("None");

                    ll3.setItems(key);
                    ll3.setValue("None");

                    ll4.setItems(key);
                    ll4.setValue("None");

                    ll5.setItems(key);
                    ll5.setValue("None");

                    lr1.setItems(key);
                    lr1.setValue("None");

                    lr2.setItems(key);
                    lr2.setValue("None");

                    lr3.setItems(key);
                    lr3.setValue("None");

                    lr4.setItems(key);
                    lr4.setValue("None");

                    lr5.setItems(key);
                    lr5.setValue("None");

                    ru1.setItems(key);
                    ru1.setValue("None");

                    ru2.setItems(key);
                    ru2.setValue("None");

                    ru3.setItems(key);
                    ru3.setValue("None");

                    ru4.setItems(key);
                    ru4.setValue("None");

                    ru5.setItems(key);
                    ru5.setValue("None");

                    rd1.setItems(key);
                    rd1.setValue("None");

                    rd2.setItems(key);
                    rd2.setValue("None");

                    rd3.setItems(key);
                    rd3.setValue("None");

                    rd4.setItems(key);
                    rd4.setValue("None");

                    rd5.setItems(key);
                    rd5.setValue("None");

                    rl1.setItems(key);
                    rl1.setValue("None");

                    rl2.setItems(key);
                    rl2.setValue("None");


                    rl3.setItems(key);
                    rl3.setValue("None");


                    rl4.setItems(key);
                    rl4.setValue("None");


                    rl5.setItems(key);
                    rl5.setValue("None");

                    rr1.setItems(key);
                    rr1.setValue("None");

                    rr2.setItems(key);
                    rr2.setValue("None");

                    rr3.setItems(key);
                    rr3.setValue("None");

                    rr4.setItems(key);
                    rr4.setValue("None");

                    rr5.setItems(key);
                    rr5.setValue("None");

                    a1.setItems(key);
                    a1.setValue("None");

                    a2.setItems(key);
                    a2.setValue("None");

                    a3.setItems(key);
                    a3.setValue("None");

                    a4.setItems(key);
                    a4.setValue("None");

                    a5.setItems(key);
                    a5.setValue("None");

                    b1.setItems(key);
                    b1.setValue("None");

                    b2.setItems(key);
                    b2.setValue("None");

                    b3.setItems(key);
                    b3.setValue("None");

                    b4.setItems(key);
                    b4.setValue("None");

                    b5.setItems(key);
                    b5.setValue("None");

                    c1.setItems(key);
                    c1.setValue("None");

                    c2.setItems(key);
                    c2.setValue("None");

                    c3.setItems(key);
                    c3.setValue("None");

                    c4.setItems(key);
                    c4.setValue("None");

                    c5.setItems(key);
                    c5.setValue("None");

                    d1.setItems(key);
                    d1.setValue("None");

                    d2.setItems(key);
                    d2.setValue("None");

                    d3.setItems(key);
                    d3.setValue("None");

                    d4.setItems(key);
                    d4.setValue("None");

                    d5.setItems(key);
                    d5.setValue("None");

                    e1.setItems(key);
                    e1.setValue("None");

                    e2.setItems(key);
                    e2.setValue("None");

                    e3.setItems(key);
                    e3.setValue("None");

                    e4.setItems(key);
                    e4.setValue("None");

                    e5.setItems(key);
                    e5.setValue("None");

                    f1.setItems(key);
                    f1.setValue("None");

                    f2.setItems(key);
                    f2.setValue("None");

                    f3.setItems(key);
                    f3.setValue("None");

                    f4.setItems(key);
                    f4.setValue("None");

                    f5.setItems(key);
                    f5.setValue("None");

                    g1.setItems(key);
                    g1.setValue("None");

                    g2.setItems(key);
                    g2.setValue("None");

                    g3.setItems(key);
                    g3.setValue("None");

                    g4.setItems(key);
                    g4.setValue("None");

                    g5.setItems(key);
                    g5.setValue("None");

                    h1.setItems(key);
                    h1.setValue("None");

                    h2.setItems(key);
                    h2.setValue("None");

                    h3.setItems(key);
                    h3.setValue("None");

                    h4.setItems(key);
                    h4.setValue("None");

                    h5.setItems(key);
                    h5.setValue("None");

                    i1.setItems(key);
                    i1.setValue("None");

                    i2.setItems(key);
                    i2.setValue("None");

                    i3.setItems(key);
                    i3.setValue("None");

                    i4.setItems(key);
                    i4.setValue("None");

                    i5.setItems(key);
                    i5.setValue("None");

                    j1.setItems(key);
                    j1.setValue("None");

                    j2.setItems(key);
                    j2.setValue("None");

                    j3.setItems(key);
                    j3.setValue("None");

                    j4.setItems(key);
                    j4.setValue("None");

                    j5.setItems(key);
                    j5.setValue("None");

                    k1.setItems(key);
                    k1.setValue("None");

                    k2.setItems(key);
                    k2.setValue("None");

                    k3.setItems(key);
                    k3.setValue("None");

                    k4.setItems(key);
                    k4.setValue("None");

                    k5.setItems(key);
                    k5.setValue("None");

                    l1.setItems(key);
                    l1.setValue("None");


                    l2.setItems(key);
                    l2.setValue("None");

                    l3.setItems(key);
                    l3.setValue("None");

                    l4.setItems(key);
                    l4.setValue("None");

                    l5.setItems(key);
                    l5.setValue("None");

                    m1.setItems(key);
                    m1.setValue("None");

                    m2.setItems(key);
                    m2.setValue("None");

                    m3.setItems(key);
                    m3.setValue("None");

                    m4.setItems(key);
                    m4.setValue("None");

                    m5.setItems(key);
                    m5.setValue("None");

                    n1.setItems(key);
                    n1.setValue("None");

                    n2.setItems(key);
                    n2.setValue("None");

                    n3.setItems(key);
                    n3.setValue("None");

                    n4.setItems(key);
                    n4.setValue("None");

                    n5.setItems(key);
                    n5.setValue("None");

                    o1.setItems(key);
                    o1.setValue("None");

                    o2.setItems(key);
                    o2.setValue("None");

                    o3.setItems(key);
                    o3.setValue("None");

                    o4.setItems(key);
                    o4.setValue("None");

                    o5.setItems(key);
                    o5.setValue("None");

                    p1.setItems(key);
                    p1.setValue("None");

                    p2.setItems(key);
                    p2.setValue("None");

                    p3.setItems(key);
                    p3.setValue("None");

                    p4.setItems(key);
                    p4.setValue("None");

                    p5.setItems(key);
                    p5.setValue("None");

                    q1.setItems(key);
                    q1.setValue("None");

                    q2.setItems(key);
                    q2.setValue("None");

                    q3.setItems(key);
                    q3.setValue("None");

                    q4.setItems(key);
                    q4.setValue("None");

                    q5.setItems(key);
                    q5.setValue("None");

                    r1.setItems(key);
                    r1.setValue("None");

                    r2.setItems(key);
                    r2.setValue("None");

                    r3.setItems(key);
                    r3.setValue("None");

                    r4.setItems(key);
                    r4.setValue("None");

                    r5.setItems(key);
                    r5.setValue("None");

                    s1.setItems(key);
                    s1.setValue("None");

                    s2.setItems(key);
                    s2.setValue("None");

                    s3.setItems(key);
                    s3.setValue("None");

                    s4.setItems(key);
                    s4.setValue("None");

                    s5.setItems(key);
                    s5.setValue("None");

                    t1.setItems(key);
                    t1.setValue("None");

                    t2.setItems(key);
                    t2.setValue("None");

                    t3.setItems(key);
                    t3.setValue("None");

                    t4.setItems(key);
                    t4.setValue("None");

                    t5.setItems(key);
                    t5.setValue("None");

                    u1.setItems(key);
                    u1.setValue("None");

                    u2.setItems(key);
                    u2.setValue("None");

                    u3.setItems(key);
                    u3.setValue("None");

                    u4.setItems(key);
                    u4.setValue("None");

                    u5.setItems(key);
                    u5.setValue("None");

                    v1.setItems(key);
                    v1.setValue("None");

                    v2.setItems(key);
                    v2.setValue("None");

                    v3.setItems(key);
                    v3.setValue("None");

                    v4.setItems(key);
                    v4.setValue("None");

                    v5.setItems(key);
                    v5.setValue("None");

                    w1.setItems(key);
                    w1.setValue("None");

                    w2.setItems(key);
                    w2.setValue("None");

                    w3.setItems(key);
                    w3.setValue("None");

                    w4.setItems(key);
                    w4.setValue("None");

                    w5.setItems(key);
                    w5.setValue("None");

                    x1.setItems(key);
                    x1.setValue("None");

                    x2.setItems(key);
                    x2.setValue("None");

                    x3.setItems(key);
                    x3.setValue("None");

                    x4.setItems(key);
                    x4.setValue("None");

                    x5.setItems(key);
                    x5.setValue("None");

                    y1.setItems(key);
                    y1.setValue("None");

                    y2.setItems(key);
                    y2.setValue("None");

                    y3.setItems(key);
                    y3.setValue("None");

                    y4.setItems(key);
                    y4.setValue("None");

                    y5.setItems(key);
                    y5.setValue("None");

                    z1.setItems(key);
                    z1.setValue("None");

                    z2.setItems(key);
                    z2.setValue("None");

                    z3.setItems(key);
                    z3.setValue("None");

                    z4.setItems(key);
                    z4.setValue("None");

                    z5.setItems(key);
                    z5.setValue("None");

                }
                break;
            case "Player 2":
                id.setPlayers(2);
                File tmpDir2 = AppFiles.file("player2.json");
                boolean exists2 = tmpDir2.exists();
                System.out.println(exists2);
                if(exists2) {
                    gamefx su = new gamefx();
                    itemscom ad = new itemscom();
                    try{
                        itemscom  a = su.readJSON();

                        accelerometer.setItems(accelero);
                        accelerometer.setValue(a.getaccelerometer());

                        mousese.setValue(a.getmousese());
                        sensorse.setValue(a.getsensorse());

                        aup1.setItems(key);
                        aup1.setValue(a.getaup1());

                        aup2.setItems(key);
                        aup2.setValue(a.getaup2());

                        aup3.setItems(key);
                        aup3.setValue(a.getaup3());

                        aup4.setItems(key);
                        aup4.setValue(a.getaup4());

                        aup5.setItems(key);
                        aup5.setValue(a.getaup5());

                        adp1.setItems(key);
                        adp1.setValue(a.getadp1());

                        adp2.setItems(key);
                        adp2.setValue(a.getadp2());

                        adp3.setItems(key);
                        adp3.setValue(a.getadp3());

                        adp4.setItems(key);
                        adp4.setValue(a.getadp4());

                        adp5.setItems(key);
                        adp5.setValue(a.getadp5());

                        arp1.setItems(key);
                        arp1.setValue(a.getarp1());

                        arp2.setItems(key);
                        arp2.setValue(a.getarp2());

                        arp3.setItems(key);
                        arp3.setValue(a.getarp3());

                        arp4.setItems(key);
                        arp4.setValue(a.getarp4());

                        arp5.setItems(key);
                        arp5.setValue(a.getarp5());

                        alp1.setItems(key);
                        alp1.setValue(a.getalp1());

                        alp2.setItems(key);
                        alp2.setValue(a.getalp2());

                        alp3.setItems(key);
                        alp3.setValue(a.getalp3());

                        alp4.setItems(key);
                        alp4.setValue(a.getalp4());

                        alp5.setItems(key);
                        alp5.setValue(a.getalp5());

                        select1.setItems(key);
                        select1.setValue(a.getselect1());

                        select2.setItems(key);
                        select2.setValue(a.getselect2());

                        select3.setItems(key);
                        select3.setValue(a.getselect3());

                        select4.setItems(key);
                        select4.setValue(a.getselect4());

                        select5.setItems(key);
                        select5.setValue(a.getselect5());

                        start1.setItems(key);
                        start1.setValue(a.getstart1());

                        start2.setItems(key);
                        start2.setValue(a.getstart2());

                        start3.setItems(key);
                        start3.setValue(a.getstart3());

                        start4.setItems(key);
                        start4.setValue(a.getstart4());

                        start5.setItems(key);
                        start5.setValue(a.getstart5());

                        lu1.setItems(key);
                        lu1.setValue(a.getlsu1());

                        lu2.setItems(key);
                        lu2.setValue(a.getlsu2());

                        lu3.setItems(key);
                        lu3.setValue(a.getlsu3());

                        lu4.setItems(key);
                        lu4.setValue(a.getlsu4());

                        lu5.setItems(key);
                        lu5.setValue(a.getlsu5());

                        ld1.setItems(key);
                        ld1.setValue(a.getlsd1());

                        ld2.setItems(key);
                        ld2.setValue(a.getlsd2());

                        ld3.setItems(key);
                        ld3.setValue(a.getlsd3());

                        ld4.setItems(key);
                        ld4.setValue(a.getlsd4());

                        ld5.setItems(key);
                        ld5.setValue(a.getlsd5());

                        ll1.setItems(key);
                        ll1.setValue(a.getlsl1());

                        ll2.setItems(key);
                        ll2.setValue(a.getlsl2());

                        ll3.setItems(key);
                        ll3.setValue(a.getlsl3());

                        ll4.setItems(key);
                        ll4.setValue(a.getlsl4());

                        ll5.setItems(key);
                        ll5.setValue(a.getlsl5());

                        lr1.setItems(key);
                        lr1.setValue(a.getlsr1());

                        lr2.setItems(key);
                        lr2.setValue(a.getlsr2());

                        lr3.setItems(key);
                        lr3.setValue(a.getlsr3());

                        lr4.setItems(key);
                        lr4.setValue(a.getlsr4());

                        lr5.setItems(key);
                        lr5.setValue(a.getlsr5());

                        ru1.setItems(key);
                        ru1.setValue(a.getrsu1());

                        ru2.setItems(key);
                        ru2.setValue(a.getrsu2());

                        ru3.setItems(key);
                        ru3.setValue(a.getrsu3());

                        ru4.setItems(key);
                        ru4.setValue(a.getrsu4());

                        ru5.setItems(key);
                        ru5.setValue(a.getrsu5());

                        rd1.setItems(key);
                        rd1.setValue(a.getrsd1());

                        rd2.setItems(key);
                        rd2.setValue(a.getrsd2());

                        rd3.setItems(key);
                        rd3.setValue(a.getrsd3());

                        rd4.setItems(key);
                        rd4.setValue(a.getrsd4());

                        rd5.setItems(key);
                        rd5.setValue(a.getrsd5());

                        rl1.setItems(key);
                        rl1.setValue(a.getrsl1());

                        rl2.setItems(key);
                        rl2.setValue(a.getrsl2());


                        rl3.setItems(key);
                        rl3.setValue(a.getrsl3());


                        rl4.setItems(key);
                        rl4.setValue(a.getrsl4());


                        rl5.setItems(key);
                        rl5.setValue(a.getrsl5());

                        rr1.setItems(key);
                        rr1.setValue(a.getrsr1());

                        rr2.setItems(key);
                        rr2.setValue(a.getrsr2());

                        rr3.setItems(key);
                        rr3.setValue(a.getrsr3());

                        rr4.setItems(key);
                        rr4.setValue(a.getrsr4());

                        rr5.setItems(key);
                        rr5.setValue(a.getrsr5());

                        a1.setItems(key);
                        a1.setValue(a.geta1());

                        a2.setItems(key);
                        a2.setValue(a.geta2());

                        a3.setItems(key);
                        a3.setValue(a.geta3());

                        a4.setItems(key);
                        a4.setValue(a.geta4());

                        a5.setItems(key);
                        a5.setValue(a.geta5());

                        b1.setItems(key);
                        b1.setValue(a.getb1());

                        b2.setItems(key);
                        b2.setValue(a.getb2());

                        b3.setItems(key);
                        b3.setValue(a.getb3());

                        b4.setItems(key);
                        b4.setValue(a.getb4());

                        b5.setItems(key);
                        b5.setValue(a.getb5());

                        c1.setItems(key);
                        c1.setValue(a.getc1());

                        c2.setItems(key);
                        c2.setValue(a.getc2());

                        c3.setItems(key);
                        c3.setValue(a.getc3());

                        c4.setItems(key);
                        c4.setValue(a.getc4());

                        c5.setItems(key);
                        c5.setValue(a.getc5());

                        d1.setItems(key);
                        d1.setValue(a.getd1());

                        d2.setItems(key);
                        d2.setValue(a.getd2());

                        d3.setItems(key);
                        d3.setValue(a.getd3());

                        d4.setItems(key);
                        d4.setValue(a.getd4());

                        d5.setItems(key);
                        d5.setValue(a.getd5());

                        e1.setItems(key);
                        e1.setValue(a.gete1());

                        e2.setItems(key);
                        e2.setValue(a.gete2());

                        e3.setItems(key);
                        e3.setValue(a.gete3());

                        e4.setItems(key);
                        e4.setValue(a.gete4());

                        e5.setItems(key);
                        e5.setValue(a.gete5());

                        f1.setItems(key);
                        f1.setValue(a.getf1());

                        f2.setItems(key);
                        f2.setValue(a.getf2());

                        f3.setItems(key);
                        f3.setValue(a.getf3());

                        f4.setItems(key);
                        f4.setValue(a.getf4());

                        f5.setItems(key);
                        f5.setValue(a.getf5());

                        g1.setItems(key);
                        g1.setValue(a.getg1());

                        g2.setItems(key);
                        g2.setValue(a.getg2());

                        g3.setItems(key);
                        g3.setValue(a.getg3());

                        g4.setItems(key);
                        g4.setValue(a.getg4());

                        g5.setItems(key);
                        g5.setValue(a.getg5());

                        h1.setItems(key);
                        h1.setValue(a.geth1());

                        h2.setItems(key);
                        h2.setValue(a.geth2());

                        h3.setItems(key);
                        h3.setValue(a.geth3());

                        h4.setItems(key);
                        h4.setValue(a.geth4());

                        h5.setItems(key);
                        h5.setValue(a.geth5());

                        i1.setItems(key);
                        i1.setValue(a.geti1());

                        i2.setItems(key);
                        i2.setValue(a.geti2());

                        i3.setItems(key);
                        i3.setValue(a.geti3());

                        i4.setItems(key);
                        i4.setValue(a.geti4());

                        i5.setItems(key);
                        i5.setValue(a.geti5());

                        j1.setItems(key);
                        j1.setValue(a.getj1());

                        j2.setItems(key);
                        j2.setValue(a.getj2());

                        j3.setItems(key);
                        j3.setValue(a.getj3());

                        j4.setItems(key);
                        j4.setValue(a.getj4());

                        j5.setItems(key);
                        j5.setValue(a.getj5());

                        k1.setItems(key);
                        k1.setValue(a.getk1());

                        k2.setItems(key);
                        k2.setValue(a.getk2());

                        k3.setItems(key);
                        k3.setValue(a.getk3());

                        k4.setItems(key);
                        k4.setValue(a.getk4());

                        k5.setItems(key);
                        k5.setValue(a.getk5());

                        l1.setItems(key);
                        l1.setValue(a.getl1());


                        l2.setItems(key);
                        l2.setValue(a.getl2());

                        l3.setItems(key);
                        l3.setValue(a.getl3());

                        l4.setItems(key);
                        l4.setValue(a.getl4());

                        l5.setItems(key);
                        l5.setValue(a.getl5());

                        m1.setItems(key);
                        m1.setValue(a.getm1());

                        m2.setItems(key);
                        m2.setValue(a.getm2());

                        m3.setItems(key);
                        m3.setValue(a.getm3());

                        m4.setItems(key);
                        m4.setValue(a.getm4());

                        m5.setItems(key);
                        m5.setValue(a.getm5());

                        n1.setItems(key);
                        n1.setValue(a.getn1());

                        n2.setItems(key);
                        n2.setValue(a.getn2());

                        n3.setItems(key);
                        n3.setValue(a.getn3());

                        n4.setItems(key);
                        n4.setValue(a.getn4());

                        n5.setItems(key);
                        n5.setValue(a.getn5());

                        o1.setItems(key);
                        o1.setValue(a.geto1());

                        o2.setItems(key);
                        o2.setValue(a.geto2());

                        o3.setItems(key);
                        o3.setValue(a.geto3());

                        o4.setItems(key);
                        o4.setValue(a.geto4());

                        o5.setItems(key);
                        o5.setValue(a.geto5());

                        p1.setItems(key);
                        p1.setValue(a.getp1());

                        p2.setItems(key);
                        p2.setValue(a.getp2());

                        p3.setItems(key);
                        p3.setValue(a.getp3());

                        p4.setItems(key);
                        p4.setValue(a.getp4());

                        p5.setItems(key);
                        p5.setValue(a.getp5());

                        q1.setItems(key);
                        q1.setValue(a.getq1());

                        q2.setItems(key);
                        q2.setValue(a.getq2());

                        q3.setItems(key);
                        q3.setValue(a.getq3());

                        q4.setItems(key);
                        q4.setValue(a.getq4());

                        q5.setItems(key);
                        q5.setValue(a.getq5());

                        r1.setItems(key);
                        r1.setValue(a.getr1());

                        r2.setItems(key);
                        r2.setValue(a.getr2());

                        r3.setItems(key);
                        r3.setValue(a.getr3());

                        r4.setItems(key);
                        r4.setValue(a.getr4());

                        r5.setItems(key);
                        r5.setValue(a.getr5());

                        s1.setItems(key);
                        s1.setValue(a.gets1());

                        s2.setItems(key);
                        s2.setValue(a.gets2());

                        s3.setItems(key);
                        s3.setValue(a.gets3());

                        s4.setItems(key);
                        s4.setValue(a.gets4());

                        s5.setItems(key);
                        s5.setValue(a.gets5());

                        t1.setItems(key);
                        t1.setValue(a.gett1());

                        t2.setItems(key);
                        t2.setValue(a.gett2());

                        t3.setItems(key);
                        t3.setValue(a.gett3());

                        t4.setItems(key);
                        t4.setValue(a.gett4());

                        t5.setItems(key);
                        t5.setValue(a.gett5());

                        u1.setItems(key);
                        u1.setValue(a.getu1());

                        u2.setItems(key);
                        u2.setValue(a.getu2());

                        u3.setItems(key);
                        u3.setValue(a.getu3());

                        u4.setItems(key);
                        u4.setValue(a.getu4());

                        u5.setItems(key);
                        u5.setValue(a.getu5());

                        v1.setItems(key);
                        v1.setValue(a.getv1());

                        v2.setItems(key);
                        v2.setValue(a.getv2());

                        v3.setItems(key);
                        v3.setValue(a.getv3());

                        v4.setItems(key);
                        v4.setValue(a.getv4());

                        v5.setItems(key);
                        v5.setValue(a.getv5());

                        w1.setItems(key);
                        w1.setValue(a.getw1());

                        w2.setItems(key);
                        w2.setValue(a.getw2());

                        w3.setItems(key);
                        w3.setValue(a.getw3());

                        w4.setItems(key);
                        w4.setValue(a.getw4());

                        w5.setItems(key);
                        w5.setValue(a.getw5());

                        x1.setItems(key);
                        x1.setValue(a.getx1());

                        x2.setItems(key);
                        x2.setValue(a.getx2());

                        x3.setItems(key);
                        x3.setValue(a.getx3());

                        x4.setItems(key);
                        x4.setValue(a.getx4());

                        x5.setItems(key);
                        x5.setValue(a.getx5());

                        y1.setItems(key);
                        y1.setValue(a.gety1());

                        y2.setItems(key);
                        y2.setValue(a.gety2());

                        y3.setItems(key);
                        y3.setValue(a.gety3());

                        y4.setItems(key);
                        y4.setValue(a.gety4());

                        y5.setItems(key);
                        y5.setValue(a.gety5());

                        z1.setItems(key);
                        z1.setValue(a.getz1());

                        z2.setItems(key);
                        z2.setValue(a.getz2());

                        z3.setItems(key);
                        z3.setValue(a.getz3());

                        z4.setItems(key);
                        z4.setValue(a.getz4());

                        z5.setItems(key);
                        z5.setValue(a.getz5());

                    } catch (Exception e) {
                        e.printStackTrace();
                    }

                }
                else {

                    accelerometer.setItems(accelero);
                    accelerometer.setValue("OFF");

                    mousese.setValue(1);
                    sensorse.setValue(1);

                    aup1.setItems(key);
                    aup1.setValue("None");

                    aup2.setItems(key);
                    aup2.setValue("None");

                    aup3.setItems(key);
                    aup3.setValue("None");

                    aup4.setItems(key);
                    aup4.setValue("None");

                    aup5.setItems(key);
                    aup5.setValue("None");

                    adp1.setItems(key);
                    adp1.setValue("None");

                    adp2.setItems(key);
                    adp2.setValue("None");

                    adp3.setItems(key);
                    adp3.setValue("None");

                    adp4.setItems(key);
                    adp4.setValue("None");

                    adp5.setItems(key);
                    adp5.setValue("None");

                    arp1.setItems(key);
                    arp1.setValue("None");

                    arp2.setItems(key);
                    arp2.setValue("None");

                    arp3.setItems(key);
                    arp3.setValue("None");

                    arp4.setItems(key);
                    arp4.setValue("None");

                    arp5.setItems(key);
                    arp5.setValue("None");

                    alp1.setItems(key);
                    alp1.setValue("None");

                    alp2.setItems(key);
                    alp2.setValue("None");

                    alp3.setItems(key);
                    alp3.setValue("None");

                    alp4.setItems(key);
                    alp4.setValue("None");

                    alp5.setItems(key);
                    alp5.setValue("None");

                    select1.setItems(key);
                    select1.setValue("None");

                    select2.setItems(key);
                    select2.setValue("None");

                    select3.setItems(key);
                    select3.setValue("None");

                    select4.setItems(key);
                    select4.setValue("None");

                    select5.setItems(key);
                    select5.setValue("None");

                    start1.setItems(key);
                    start1.setValue("None");

                    start2.setItems(key);
                    start2.setValue("None");

                    start3.setItems(key);
                    start3.setValue("None");

                    start4.setItems(key);
                    start4.setValue("None");

                    start5.setItems(key);
                    start5.setValue("None");

                    lu1.setItems(key);
                    lu1.setValue("None");

                    lu2.setItems(key);
                    lu2.setValue("None");

                    lu3.setItems(key);
                    lu3.setValue("None");

                    lu4.setItems(key);
                    lu4.setValue("None");

                    lu5.setItems(key);
                    lu5.setValue("None");

                    ld1.setItems(key);
                    ld1.setValue("None");

                    ld2.setItems(key);
                    ld2.setValue("None");

                    ld3.setItems(key);
                    ld3.setValue("None");

                    ld4.setItems(key);
                    ld4.setValue("None");

                    ld5.setItems(key);
                    ld5.setValue("None");

                    ll1.setItems(key);
                    ll1.setValue("None");

                    ll2.setItems(key);
                    ll2.setValue("None");

                    ll3.setItems(key);
                    ll3.setValue("None");

                    ll4.setItems(key);
                    ll4.setValue("None");

                    ll5.setItems(key);
                    ll5.setValue("None");

                    lr1.setItems(key);
                    lr1.setValue("None");

                    lr2.setItems(key);
                    lr2.setValue("None");

                    lr3.setItems(key);
                    lr3.setValue("None");

                    lr4.setItems(key);
                    lr4.setValue("None");

                    lr5.setItems(key);
                    lr5.setValue("None");

                    ru1.setItems(key);
                    ru1.setValue("None");

                    ru2.setItems(key);
                    ru2.setValue("None");

                    ru3.setItems(key);
                    ru3.setValue("None");

                    ru4.setItems(key);
                    ru4.setValue("None");

                    ru5.setItems(key);
                    ru5.setValue("None");

                    rd1.setItems(key);
                    rd1.setValue("None");

                    rd2.setItems(key);
                    rd2.setValue("None");

                    rd3.setItems(key);
                    rd3.setValue("None");

                    rd4.setItems(key);
                    rd4.setValue("None");

                    rd5.setItems(key);
                    rd5.setValue("None");

                    rl1.setItems(key);
                    rl1.setValue("None");

                    rl2.setItems(key);
                    rl2.setValue("None");


                    rl3.setItems(key);
                    rl3.setValue("None");


                    rl4.setItems(key);
                    rl4.setValue("None");


                    rl5.setItems(key);
                    rl5.setValue("None");

                    rr1.setItems(key);
                    rr1.setValue("None");

                    rr2.setItems(key);
                    rr2.setValue("None");

                    rr3.setItems(key);
                    rr3.setValue("None");

                    rr4.setItems(key);
                    rr4.setValue("None");

                    rr5.setItems(key);
                    rr5.setValue("None");

                    a1.setItems(key);
                    a1.setValue("None");

                    a2.setItems(key);
                    a2.setValue("None");

                    a3.setItems(key);
                    a3.setValue("None");

                    a4.setItems(key);
                    a4.setValue("None");

                    a5.setItems(key);
                    a5.setValue("None");

                    b1.setItems(key);
                    b1.setValue("None");

                    b2.setItems(key);
                    b2.setValue("None");

                    b3.setItems(key);
                    b3.setValue("None");

                    b4.setItems(key);
                    b4.setValue("None");

                    b5.setItems(key);
                    b5.setValue("None");

                    c1.setItems(key);
                    c1.setValue("None");

                    c2.setItems(key);
                    c2.setValue("None");

                    c3.setItems(key);
                    c3.setValue("None");

                    c4.setItems(key);
                    c4.setValue("None");

                    c5.setItems(key);
                    c5.setValue("None");

                    d1.setItems(key);
                    d1.setValue("None");

                    d2.setItems(key);
                    d2.setValue("None");

                    d3.setItems(key);
                    d3.setValue("None");

                    d4.setItems(key);
                    d4.setValue("None");

                    d5.setItems(key);
                    d5.setValue("None");

                    e1.setItems(key);
                    e1.setValue("None");

                    e2.setItems(key);
                    e2.setValue("None");

                    e3.setItems(key);
                    e3.setValue("None");

                    e4.setItems(key);
                    e4.setValue("None");

                    e5.setItems(key);
                    e5.setValue("None");

                    f1.setItems(key);
                    f1.setValue("None");

                    f2.setItems(key);
                    f2.setValue("None");

                    f3.setItems(key);
                    f3.setValue("None");

                    f4.setItems(key);
                    f4.setValue("None");

                    f5.setItems(key);
                    f5.setValue("None");

                    g1.setItems(key);
                    g1.setValue("None");

                    g2.setItems(key);
                    g2.setValue("None");

                    g3.setItems(key);
                    g3.setValue("None");

                    g4.setItems(key);
                    g4.setValue("None");

                    g5.setItems(key);
                    g5.setValue("None");

                    h1.setItems(key);
                    h1.setValue("None");

                    h2.setItems(key);
                    h2.setValue("None");

                    h3.setItems(key);
                    h3.setValue("None");

                    h4.setItems(key);
                    h4.setValue("None");

                    h5.setItems(key);
                    h5.setValue("None");

                    i1.setItems(key);
                    i1.setValue("None");

                    i2.setItems(key);
                    i2.setValue("None");

                    i3.setItems(key);
                    i3.setValue("None");

                    i4.setItems(key);
                    i4.setValue("None");

                    i5.setItems(key);
                    i5.setValue("None");

                    j1.setItems(key);
                    j1.setValue("None");

                    j2.setItems(key);
                    j2.setValue("None");

                    j3.setItems(key);
                    j3.setValue("None");

                    j4.setItems(key);
                    j4.setValue("None");

                    j5.setItems(key);
                    j5.setValue("None");

                    k1.setItems(key);
                    k1.setValue("None");

                    k2.setItems(key);
                    k2.setValue("None");

                    k3.setItems(key);
                    k3.setValue("None");

                    k4.setItems(key);
                    k4.setValue("None");

                    k5.setItems(key);
                    k5.setValue("None");

                    l1.setItems(key);
                    l1.setValue("None");


                    l2.setItems(key);
                    l2.setValue("None");

                    l3.setItems(key);
                    l3.setValue("None");

                    l4.setItems(key);
                    l4.setValue("None");

                    l5.setItems(key);
                    l5.setValue("None");

                    m1.setItems(key);
                    m1.setValue("None");

                    m2.setItems(key);
                    m2.setValue("None");

                    m3.setItems(key);
                    m3.setValue("None");

                    m4.setItems(key);
                    m4.setValue("None");

                    m5.setItems(key);
                    m5.setValue("None");

                    n1.setItems(key);
                    n1.setValue("None");

                    n2.setItems(key);
                    n2.setValue("None");

                    n3.setItems(key);
                    n3.setValue("None");

                    n4.setItems(key);
                    n4.setValue("None");

                    n5.setItems(key);
                    n5.setValue("None");

                    o1.setItems(key);
                    o1.setValue("None");

                    o2.setItems(key);
                    o2.setValue("None");

                    o3.setItems(key);
                    o3.setValue("None");

                    o4.setItems(key);
                    o4.setValue("None");

                    o5.setItems(key);
                    o5.setValue("None");

                    p1.setItems(key);
                    p1.setValue("None");

                    p2.setItems(key);
                    p2.setValue("None");

                    p3.setItems(key);
                    p3.setValue("None");

                    p4.setItems(key);
                    p4.setValue("None");

                    p5.setItems(key);
                    p5.setValue("None");

                    q1.setItems(key);
                    q1.setValue("None");

                    q2.setItems(key);
                    q2.setValue("None");

                    q3.setItems(key);
                    q3.setValue("None");

                    q4.setItems(key);
                    q4.setValue("None");

                    q5.setItems(key);
                    q5.setValue("None");

                    r1.setItems(key);
                    r1.setValue("None");

                    r2.setItems(key);
                    r2.setValue("None");

                    r3.setItems(key);
                    r3.setValue("None");

                    r4.setItems(key);
                    r4.setValue("None");

                    r5.setItems(key);
                    r5.setValue("None");

                    s1.setItems(key);
                    s1.setValue("None");

                    s2.setItems(key);
                    s2.setValue("None");

                    s3.setItems(key);
                    s3.setValue("None");

                    s4.setItems(key);
                    s4.setValue("None");

                    s5.setItems(key);
                    s5.setValue("None");

                    t1.setItems(key);
                    t1.setValue("None");

                    t2.setItems(key);
                    t2.setValue("None");

                    t3.setItems(key);
                    t3.setValue("None");

                    t4.setItems(key);
                    t4.setValue("None");

                    t5.setItems(key);
                    t5.setValue("None");

                    u1.setItems(key);
                    u1.setValue("None");

                    u2.setItems(key);
                    u2.setValue("None");

                    u3.setItems(key);
                    u3.setValue("None");

                    u4.setItems(key);
                    u4.setValue("None");

                    u5.setItems(key);
                    u5.setValue("None");

                    v1.setItems(key);
                    v1.setValue("None");

                    v2.setItems(key);
                    v2.setValue("None");

                    v3.setItems(key);
                    v3.setValue("None");

                    v4.setItems(key);
                    v4.setValue("None");

                    v5.setItems(key);
                    v5.setValue("None");

                    w1.setItems(key);
                    w1.setValue("None");

                    w2.setItems(key);
                    w2.setValue("None");

                    w3.setItems(key);
                    w3.setValue("None");

                    w4.setItems(key);
                    w4.setValue("None");

                    w5.setItems(key);
                    w5.setValue("None");

                    x1.setItems(key);
                    x1.setValue("None");

                    x2.setItems(key);
                    x2.setValue("None");

                    x3.setItems(key);
                    x3.setValue("None");

                    x4.setItems(key);
                    x4.setValue("None");

                    x5.setItems(key);
                    x5.setValue("None");

                    y1.setItems(key);
                    y1.setValue("None");

                    y2.setItems(key);
                    y2.setValue("None");

                    y3.setItems(key);
                    y3.setValue("None");

                    y4.setItems(key);
                    y4.setValue("None");

                    y5.setItems(key);
                    y5.setValue("None");

                    z1.setItems(key);
                    z1.setValue("None");

                    z2.setItems(key);
                    z2.setValue("None");

                    z3.setItems(key);
                    z3.setValue("None");

                    z4.setItems(key);
                    z4.setValue("None");

                    z5.setItems(key);
                    z5.setValue("None");

                }
                break;
            case "Player 3":
                id.setPlayers(3);
                File tmpDir3 = AppFiles.file("player3.json");
                boolean exists3 = tmpDir3.exists();
                System.out.println(exists3);
                if(exists3) {
                    gamefx su = new gamefx();
                    itemscom ad = new itemscom();
                    try{
                        itemscom  a = su.readJSON();

                        accelerometer.setItems(accelero);
                        accelerometer.setValue(a.getaccelerometer());

                        mousese.setValue(a.getmousese());
                        sensorse.setValue(a.getsensorse());

                        aup1.setItems(key);
                        aup1.setValue(a.getaup1());

                        aup2.setItems(key);
                        aup2.setValue(a.getaup2());

                        aup3.setItems(key);
                        aup3.setValue(a.getaup3());

                        aup4.setItems(key);
                        aup4.setValue(a.getaup4());

                        aup5.setItems(key);
                        aup5.setValue(a.getaup5());

                        adp1.setItems(key);
                        adp1.setValue(a.getadp1());

                        adp2.setItems(key);
                        adp2.setValue(a.getadp2());

                        adp3.setItems(key);
                        adp3.setValue(a.getadp3());

                        adp4.setItems(key);
                        adp4.setValue(a.getadp4());

                        adp5.setItems(key);
                        adp5.setValue(a.getadp5());

                        arp1.setItems(key);
                        arp1.setValue(a.getarp1());

                        arp2.setItems(key);
                        arp2.setValue(a.getarp2());

                        arp3.setItems(key);
                        arp3.setValue(a.getarp3());

                        arp4.setItems(key);
                        arp4.setValue(a.getarp4());

                        arp5.setItems(key);
                        arp5.setValue(a.getarp5());

                        alp1.setItems(key);
                        alp1.setValue(a.getalp1());

                        alp2.setItems(key);
                        alp2.setValue(a.getalp2());

                        alp3.setItems(key);
                        alp3.setValue(a.getalp3());

                        alp4.setItems(key);
                        alp4.setValue(a.getalp4());

                        alp5.setItems(key);
                        alp5.setValue(a.getalp5());

                        select1.setItems(key);
                        select1.setValue(a.getselect1());

                        select2.setItems(key);
                        select2.setValue(a.getselect2());

                        select3.setItems(key);
                        select3.setValue(a.getselect3());

                        select4.setItems(key);
                        select4.setValue(a.getselect4());

                        select5.setItems(key);
                        select5.setValue(a.getselect5());

                        start1.setItems(key);
                        start1.setValue(a.getstart1());

                        start2.setItems(key);
                        start2.setValue(a.getstart2());

                        start3.setItems(key);
                        start3.setValue(a.getstart3());

                        start4.setItems(key);
                        start4.setValue(a.getstart4());

                        start5.setItems(key);
                        start5.setValue(a.getstart5());

                        lu1.setItems(key);
                        lu1.setValue(a.getlsu1());

                        lu2.setItems(key);
                        lu2.setValue(a.getlsu2());

                        lu3.setItems(key);
                        lu3.setValue(a.getlsu3());

                        lu4.setItems(key);
                        lu4.setValue(a.getlsu4());

                        lu5.setItems(key);
                        lu5.setValue(a.getlsu5());

                        ld1.setItems(key);
                        ld1.setValue(a.getlsd1());

                        ld2.setItems(key);
                        ld2.setValue(a.getlsd2());

                        ld3.setItems(key);
                        ld3.setValue(a.getlsd3());

                        ld4.setItems(key);
                        ld4.setValue(a.getlsd4());

                        ld5.setItems(key);
                        ld5.setValue(a.getlsd5());

                        ll1.setItems(key);
                        ll1.setValue(a.getlsl1());

                        ll2.setItems(key);
                        ll2.setValue(a.getlsl2());

                        ll3.setItems(key);
                        ll3.setValue(a.getlsl3());

                        ll4.setItems(key);
                        ll4.setValue(a.getlsl4());

                        ll5.setItems(key);
                        ll5.setValue(a.getlsl5());

                        lr1.setItems(key);
                        lr1.setValue(a.getlsr1());

                        lr2.setItems(key);
                        lr2.setValue(a.getlsr2());

                        lr3.setItems(key);
                        lr3.setValue(a.getlsr3());

                        lr4.setItems(key);
                        lr4.setValue(a.getlsr4());

                        lr5.setItems(key);
                        lr5.setValue(a.getlsr5());

                        ru1.setItems(key);
                        ru1.setValue(a.getrsu1());

                        ru2.setItems(key);
                        ru2.setValue(a.getrsu2());

                        ru3.setItems(key);
                        ru3.setValue(a.getrsu3());

                        ru4.setItems(key);
                        ru4.setValue(a.getrsu4());

                        ru5.setItems(key);
                        ru5.setValue(a.getrsu5());

                        rd1.setItems(key);
                        rd1.setValue(a.getrsd1());

                        rd2.setItems(key);
                        rd2.setValue(a.getrsd2());

                        rd3.setItems(key);
                        rd3.setValue(a.getrsd3());

                        rd4.setItems(key);
                        rd4.setValue(a.getrsd4());

                        rd5.setItems(key);
                        rd5.setValue(a.getrsd5());

                        rl1.setItems(key);
                        rl1.setValue(a.getrsl1());

                        rl2.setItems(key);
                        rl2.setValue(a.getrsl2());


                        rl3.setItems(key);
                        rl3.setValue(a.getrsl3());


                        rl4.setItems(key);
                        rl4.setValue(a.getrsl4());


                        rl5.setItems(key);
                        rl5.setValue(a.getrsl5());

                        rr1.setItems(key);
                        rr1.setValue(a.getrsr1());

                        rr2.setItems(key);
                        rr2.setValue(a.getrsr2());

                        rr3.setItems(key);
                        rr3.setValue(a.getrsr3());

                        rr4.setItems(key);
                        rr4.setValue(a.getrsr4());

                        rr5.setItems(key);
                        rr5.setValue(a.getrsr5());

                        a1.setItems(key);
                        a1.setValue(a.geta1());

                        a2.setItems(key);
                        a2.setValue(a.geta2());

                        a3.setItems(key);
                        a3.setValue(a.geta3());

                        a4.setItems(key);
                        a4.setValue(a.geta4());

                        a5.setItems(key);
                        a5.setValue(a.geta5());

                        b1.setItems(key);
                        b1.setValue(a.getb1());

                        b2.setItems(key);
                        b2.setValue(a.getb2());

                        b3.setItems(key);
                        b3.setValue(a.getb3());

                        b4.setItems(key);
                        b4.setValue(a.getb4());

                        b5.setItems(key);
                        b5.setValue(a.getb5());

                        c1.setItems(key);
                        c1.setValue(a.getc1());

                        c2.setItems(key);
                        c2.setValue(a.getc2());

                        c3.setItems(key);
                        c3.setValue(a.getc3());

                        c4.setItems(key);
                        c4.setValue(a.getc4());

                        c5.setItems(key);
                        c5.setValue(a.getc5());

                        d1.setItems(key);
                        d1.setValue(a.getd1());

                        d2.setItems(key);
                        d2.setValue(a.getd2());

                        d3.setItems(key);
                        d3.setValue(a.getd3());

                        d4.setItems(key);
                        d4.setValue(a.getd4());

                        d5.setItems(key);
                        d5.setValue(a.getd5());

                        e1.setItems(key);
                        e1.setValue(a.gete1());

                        e2.setItems(key);
                        e2.setValue(a.gete2());

                        e3.setItems(key);
                        e3.setValue(a.gete3());

                        e4.setItems(key);
                        e4.setValue(a.gete4());

                        e5.setItems(key);
                        e5.setValue(a.gete5());

                        f1.setItems(key);
                        f1.setValue(a.getf1());

                        f2.setItems(key);
                        f2.setValue(a.getf2());

                        f3.setItems(key);
                        f3.setValue(a.getf3());

                        f4.setItems(key);
                        f4.setValue(a.getf4());

                        f5.setItems(key);
                        f5.setValue(a.getf5());

                        g1.setItems(key);
                        g1.setValue(a.getg1());

                        g2.setItems(key);
                        g2.setValue(a.getg2());

                        g3.setItems(key);
                        g3.setValue(a.getg3());

                        g4.setItems(key);
                        g4.setValue(a.getg4());

                        g5.setItems(key);
                        g5.setValue(a.getg5());

                        h1.setItems(key);
                        h1.setValue(a.geth1());

                        h2.setItems(key);
                        h2.setValue(a.geth2());

                        h3.setItems(key);
                        h3.setValue(a.geth3());

                        h4.setItems(key);
                        h4.setValue(a.geth4());

                        h5.setItems(key);
                        h5.setValue(a.geth5());

                        i1.setItems(key);
                        i1.setValue(a.geti1());

                        i2.setItems(key);
                        i2.setValue(a.geti2());

                        i3.setItems(key);
                        i3.setValue(a.geti3());

                        i4.setItems(key);
                        i4.setValue(a.geti4());

                        i5.setItems(key);
                        i5.setValue(a.geti5());

                        j1.setItems(key);
                        j1.setValue(a.getj1());

                        j2.setItems(key);
                        j2.setValue(a.getj2());

                        j3.setItems(key);
                        j3.setValue(a.getj3());

                        j4.setItems(key);
                        j4.setValue(a.getj4());

                        j5.setItems(key);
                        j5.setValue(a.getj5());

                        k1.setItems(key);
                        k1.setValue(a.getk1());

                        k2.setItems(key);
                        k2.setValue(a.getk2());

                        k3.setItems(key);
                        k3.setValue(a.getk3());

                        k4.setItems(key);
                        k4.setValue(a.getk4());

                        k5.setItems(key);
                        k5.setValue(a.getk5());

                        l1.setItems(key);
                        l1.setValue(a.getl1());


                        l2.setItems(key);
                        l2.setValue(a.getl2());

                        l3.setItems(key);
                        l3.setValue(a.getl3());

                        l4.setItems(key);
                        l4.setValue(a.getl4());

                        l5.setItems(key);
                        l5.setValue(a.getl5());

                        m1.setItems(key);
                        m1.setValue(a.getm1());

                        m2.setItems(key);
                        m2.setValue(a.getm2());

                        m3.setItems(key);
                        m3.setValue(a.getm3());

                        m4.setItems(key);
                        m4.setValue(a.getm4());

                        m5.setItems(key);
                        m5.setValue(a.getm5());

                        n1.setItems(key);
                        n1.setValue(a.getn1());

                        n2.setItems(key);
                        n2.setValue(a.getn2());

                        n3.setItems(key);
                        n3.setValue(a.getn3());

                        n4.setItems(key);
                        n4.setValue(a.getn4());

                        n5.setItems(key);
                        n5.setValue(a.getn5());

                        o1.setItems(key);
                        o1.setValue(a.geto1());

                        o2.setItems(key);
                        o2.setValue(a.geto2());

                        o3.setItems(key);
                        o3.setValue(a.geto3());

                        o4.setItems(key);
                        o4.setValue(a.geto4());

                        o5.setItems(key);
                        o5.setValue(a.geto5());

                        p1.setItems(key);
                        p1.setValue(a.getp1());

                        p2.setItems(key);
                        p2.setValue(a.getp2());

                        p3.setItems(key);
                        p3.setValue(a.getp3());

                        p4.setItems(key);
                        p4.setValue(a.getp4());

                        p5.setItems(key);
                        p5.setValue(a.getp5());

                        q1.setItems(key);
                        q1.setValue(a.getq1());

                        q2.setItems(key);
                        q2.setValue(a.getq2());

                        q3.setItems(key);
                        q3.setValue(a.getq3());

                        q4.setItems(key);
                        q4.setValue(a.getq4());

                        q5.setItems(key);
                        q5.setValue(a.getq5());

                        r1.setItems(key);
                        r1.setValue(a.getr1());

                        r2.setItems(key);
                        r2.setValue(a.getr2());

                        r3.setItems(key);
                        r3.setValue(a.getr3());

                        r4.setItems(key);
                        r4.setValue(a.getr4());

                        r5.setItems(key);
                        r5.setValue(a.getr5());

                        s1.setItems(key);
                        s1.setValue(a.gets1());

                        s2.setItems(key);
                        s2.setValue(a.gets2());

                        s3.setItems(key);
                        s3.setValue(a.gets3());

                        s4.setItems(key);
                        s4.setValue(a.gets4());

                        s5.setItems(key);
                        s5.setValue(a.gets5());

                        t1.setItems(key);
                        t1.setValue(a.gett1());

                        t2.setItems(key);
                        t2.setValue(a.gett2());

                        t3.setItems(key);
                        t3.setValue(a.gett3());

                        t4.setItems(key);
                        t4.setValue(a.gett4());

                        t5.setItems(key);
                        t5.setValue(a.gett5());

                        u1.setItems(key);
                        u1.setValue(a.getu1());

                        u2.setItems(key);
                        u2.setValue(a.getu2());

                        u3.setItems(key);
                        u3.setValue(a.getu3());

                        u4.setItems(key);
                        u4.setValue(a.getu4());

                        u5.setItems(key);
                        u5.setValue(a.getu5());

                        v1.setItems(key);
                        v1.setValue(a.getv1());

                        v2.setItems(key);
                        v2.setValue(a.getv2());

                        v3.setItems(key);
                        v3.setValue(a.getv3());

                        v4.setItems(key);
                        v4.setValue(a.getv4());

                        v5.setItems(key);
                        v5.setValue(a.getv5());

                        w1.setItems(key);
                        w1.setValue(a.getw1());

                        w2.setItems(key);
                        w2.setValue(a.getw2());

                        w3.setItems(key);
                        w3.setValue(a.getw3());

                        w4.setItems(key);
                        w4.setValue(a.getw4());

                        w5.setItems(key);
                        w5.setValue(a.getw5());

                        x1.setItems(key);
                        x1.setValue(a.getx1());

                        x2.setItems(key);
                        x2.setValue(a.getx2());

                        x3.setItems(key);
                        x3.setValue(a.getx3());

                        x4.setItems(key);
                        x4.setValue(a.getx4());

                        x5.setItems(key);
                        x5.setValue(a.getx5());

                        y1.setItems(key);
                        y1.setValue(a.gety1());

                        y2.setItems(key);
                        y2.setValue(a.gety2());

                        y3.setItems(key);
                        y3.setValue(a.gety3());

                        y4.setItems(key);
                        y4.setValue(a.gety4());

                        y5.setItems(key);
                        y5.setValue(a.gety5());

                        z1.setItems(key);
                        z1.setValue(a.getz1());

                        z2.setItems(key);
                        z2.setValue(a.getz2());

                        z3.setItems(key);
                        z3.setValue(a.getz3());

                        z4.setItems(key);
                        z4.setValue(a.getz4());

                        z5.setItems(key);
                        z5.setValue(a.getz5());

                    } catch (FileNotFoundException e) {
                        e.printStackTrace();
                    }

                }
                else {

                    accelerometer.setItems(accelero);
                    accelerometer.setValue("OFF");

                    mousese.setValue(1);
                    sensorse.setValue(1);

                    aup1.setItems(key);
                    aup1.setValue("None");

                    aup2.setItems(key);
                    aup2.setValue("None");

                    aup3.setItems(key);
                    aup3.setValue("None");

                    aup4.setItems(key);
                    aup4.setValue("None");

                    aup5.setItems(key);
                    aup5.setValue("None");

                    adp1.setItems(key);
                    adp1.setValue("None");

                    adp2.setItems(key);
                    adp2.setValue("None");

                    adp3.setItems(key);
                    adp3.setValue("None");

                    adp4.setItems(key);
                    adp4.setValue("None");

                    adp5.setItems(key);
                    adp5.setValue("None");

                    arp1.setItems(key);
                    arp1.setValue("None");

                    arp2.setItems(key);
                    arp2.setValue("None");

                    arp3.setItems(key);
                    arp3.setValue("None");

                    arp4.setItems(key);
                    arp4.setValue("None");

                    arp5.setItems(key);
                    arp5.setValue("None");

                    alp1.setItems(key);
                    alp1.setValue("None");

                    alp2.setItems(key);
                    alp2.setValue("None");

                    alp3.setItems(key);
                    alp3.setValue("None");

                    alp4.setItems(key);
                    alp4.setValue("None");

                    alp5.setItems(key);
                    alp5.setValue("None");

                    select1.setItems(key);
                    select1.setValue("None");

                    select2.setItems(key);
                    select2.setValue("None");

                    select3.setItems(key);
                    select3.setValue("None");

                    select4.setItems(key);
                    select4.setValue("None");

                    select5.setItems(key);
                    select5.setValue("None");

                    start1.setItems(key);
                    start1.setValue("None");

                    start2.setItems(key);
                    start2.setValue("None");

                    start3.setItems(key);
                    start3.setValue("None");

                    start4.setItems(key);
                    start4.setValue("None");

                    start5.setItems(key);
                    start5.setValue("None");

                    lu1.setItems(key);
                    lu1.setValue("None");

                    lu2.setItems(key);
                    lu2.setValue("None");

                    lu3.setItems(key);
                    lu3.setValue("None");

                    lu4.setItems(key);
                    lu4.setValue("None");

                    lu5.setItems(key);
                    lu5.setValue("None");

                    ld1.setItems(key);
                    ld1.setValue("None");

                    ld2.setItems(key);
                    ld2.setValue("None");

                    ld3.setItems(key);
                    ld3.setValue("None");

                    ld4.setItems(key);
                    ld4.setValue("None");

                    ld5.setItems(key);
                    ld5.setValue("None");

                    ll1.setItems(key);
                    ll1.setValue("None");

                    ll2.setItems(key);
                    ll2.setValue("None");

                    ll3.setItems(key);
                    ll3.setValue("None");

                    ll4.setItems(key);
                    ll4.setValue("None");

                    ll5.setItems(key);
                    ll5.setValue("None");

                    lr1.setItems(key);
                    lr1.setValue("None");

                    lr2.setItems(key);
                    lr2.setValue("None");

                    lr3.setItems(key);
                    lr3.setValue("None");

                    lr4.setItems(key);
                    lr4.setValue("None");

                    lr5.setItems(key);
                    lr5.setValue("None");

                    ru1.setItems(key);
                    ru1.setValue("None");

                    ru2.setItems(key);
                    ru2.setValue("None");

                    ru3.setItems(key);
                    ru3.setValue("None");

                    ru4.setItems(key);
                    ru4.setValue("None");

                    ru5.setItems(key);
                    ru5.setValue("None");

                    rd1.setItems(key);
                    rd1.setValue("None");

                    rd2.setItems(key);
                    rd2.setValue("None");

                    rd3.setItems(key);
                    rd3.setValue("None");

                    rd4.setItems(key);
                    rd4.setValue("None");

                    rd5.setItems(key);
                    rd5.setValue("None");

                    rl1.setItems(key);
                    rl1.setValue("None");

                    rl2.setItems(key);
                    rl2.setValue("None");


                    rl3.setItems(key);
                    rl3.setValue("None");


                    rl4.setItems(key);
                    rl4.setValue("None");


                    rl5.setItems(key);
                    rl5.setValue("None");

                    rr1.setItems(key);
                    rr1.setValue("None");

                    rr2.setItems(key);
                    rr2.setValue("None");

                    rr3.setItems(key);
                    rr3.setValue("None");

                    rr4.setItems(key);
                    rr4.setValue("None");

                    rr5.setItems(key);
                    rr5.setValue("None");

                    a1.setItems(key);
                    a1.setValue("None");

                    a2.setItems(key);
                    a2.setValue("None");

                    a3.setItems(key);
                    a3.setValue("None");

                    a4.setItems(key);
                    a4.setValue("None");

                    a5.setItems(key);
                    a5.setValue("None");

                    b1.setItems(key);
                    b1.setValue("None");

                    b2.setItems(key);
                    b2.setValue("None");

                    b3.setItems(key);
                    b3.setValue("None");

                    b4.setItems(key);
                    b4.setValue("None");

                    b5.setItems(key);
                    b5.setValue("None");

                    c1.setItems(key);
                    c1.setValue("None");

                    c2.setItems(key);
                    c2.setValue("None");

                    c3.setItems(key);
                    c3.setValue("None");

                    c4.setItems(key);
                    c4.setValue("None");

                    c5.setItems(key);
                    c5.setValue("None");

                    d1.setItems(key);
                    d1.setValue("None");

                    d2.setItems(key);
                    d2.setValue("None");

                    d3.setItems(key);
                    d3.setValue("None");

                    d4.setItems(key);
                    d4.setValue("None");

                    d5.setItems(key);
                    d5.setValue("None");

                    e1.setItems(key);
                    e1.setValue("None");

                    e2.setItems(key);
                    e2.setValue("None");

                    e3.setItems(key);
                    e3.setValue("None");

                    e4.setItems(key);
                    e4.setValue("None");

                    e5.setItems(key);
                    e5.setValue("None");

                    f1.setItems(key);
                    f1.setValue("None");

                    f2.setItems(key);
                    f2.setValue("None");

                    f3.setItems(key);
                    f3.setValue("None");

                    f4.setItems(key);
                    f4.setValue("None");

                    f5.setItems(key);
                    f5.setValue("None");

                    g1.setItems(key);
                    g1.setValue("None");

                    g2.setItems(key);
                    g2.setValue("None");

                    g3.setItems(key);
                    g3.setValue("None");

                    g4.setItems(key);
                    g4.setValue("None");

                    g5.setItems(key);
                    g5.setValue("None");

                    h1.setItems(key);
                    h1.setValue("None");

                    h2.setItems(key);
                    h2.setValue("None");

                    h3.setItems(key);
                    h3.setValue("None");

                    h4.setItems(key);
                    h4.setValue("None");

                    h5.setItems(key);
                    h5.setValue("None");

                    i1.setItems(key);
                    i1.setValue("None");

                    i2.setItems(key);
                    i2.setValue("None");

                    i3.setItems(key);
                    i3.setValue("None");

                    i4.setItems(key);
                    i4.setValue("None");

                    i5.setItems(key);
                    i5.setValue("None");

                    j1.setItems(key);
                    j1.setValue("None");

                    j2.setItems(key);
                    j2.setValue("None");

                    j3.setItems(key);
                    j3.setValue("None");

                    j4.setItems(key);
                    j4.setValue("None");

                    j5.setItems(key);
                    j5.setValue("None");

                    k1.setItems(key);
                    k1.setValue("None");

                    k2.setItems(key);
                    k2.setValue("None");

                    k3.setItems(key);
                    k3.setValue("None");

                    k4.setItems(key);
                    k4.setValue("None");

                    k5.setItems(key);
                    k5.setValue("None");

                    l1.setItems(key);
                    l1.setValue("None");


                    l2.setItems(key);
                    l2.setValue("None");

                    l3.setItems(key);
                    l3.setValue("None");

                    l4.setItems(key);
                    l4.setValue("None");

                    l5.setItems(key);
                    l5.setValue("None");

                    m1.setItems(key);
                    m1.setValue("None");

                    m2.setItems(key);
                    m2.setValue("None");

                    m3.setItems(key);
                    m3.setValue("None");

                    m4.setItems(key);
                    m4.setValue("None");

                    m5.setItems(key);
                    m5.setValue("None");

                    n1.setItems(key);
                    n1.setValue("None");

                    n2.setItems(key);
                    n2.setValue("None");

                    n3.setItems(key);
                    n3.setValue("None");

                    n4.setItems(key);
                    n4.setValue("None");

                    n5.setItems(key);
                    n5.setValue("None");

                    o1.setItems(key);
                    o1.setValue("None");

                    o2.setItems(key);
                    o2.setValue("None");

                    o3.setItems(key);
                    o3.setValue("None");

                    o4.setItems(key);
                    o4.setValue("None");

                    o5.setItems(key);
                    o5.setValue("None");

                    p1.setItems(key);
                    p1.setValue("None");

                    p2.setItems(key);
                    p2.setValue("None");

                    p3.setItems(key);
                    p3.setValue("None");

                    p4.setItems(key);
                    p4.setValue("None");

                    p5.setItems(key);
                    p5.setValue("None");

                    q1.setItems(key);
                    q1.setValue("None");

                    q2.setItems(key);
                    q2.setValue("None");

                    q3.setItems(key);
                    q3.setValue("None");

                    q4.setItems(key);
                    q4.setValue("None");

                    q5.setItems(key);
                    q5.setValue("None");

                    r1.setItems(key);
                    r1.setValue("None");

                    r2.setItems(key);
                    r2.setValue("None");

                    r3.setItems(key);
                    r3.setValue("None");

                    r4.setItems(key);
                    r4.setValue("None");

                    r5.setItems(key);
                    r5.setValue("None");

                    s1.setItems(key);
                    s1.setValue("None");

                    s2.setItems(key);
                    s2.setValue("None");

                    s3.setItems(key);
                    s3.setValue("None");

                    s4.setItems(key);
                    s4.setValue("None");

                    s5.setItems(key);
                    s5.setValue("None");

                    t1.setItems(key);
                    t1.setValue("None");

                    t2.setItems(key);
                    t2.setValue("None");

                    t3.setItems(key);
                    t3.setValue("None");

                    t4.setItems(key);
                    t4.setValue("None");

                    t5.setItems(key);
                    t5.setValue("None");

                    u1.setItems(key);
                    u1.setValue("None");

                    u2.setItems(key);
                    u2.setValue("None");

                    u3.setItems(key);
                    u3.setValue("None");

                    u4.setItems(key);
                    u4.setValue("None");

                    u5.setItems(key);
                    u5.setValue("None");

                    v1.setItems(key);
                    v1.setValue("None");

                    v2.setItems(key);
                    v2.setValue("None");

                    v3.setItems(key);
                    v3.setValue("None");

                    v4.setItems(key);
                    v4.setValue("None");

                    v5.setItems(key);
                    v5.setValue("None");

                    w1.setItems(key);
                    w1.setValue("None");

                    w2.setItems(key);
                    w2.setValue("None");

                    w3.setItems(key);
                    w3.setValue("None");

                    w4.setItems(key);
                    w4.setValue("None");

                    w5.setItems(key);
                    w5.setValue("None");

                    x1.setItems(key);
                    x1.setValue("None");

                    x2.setItems(key);
                    x2.setValue("None");

                    x3.setItems(key);
                    x3.setValue("None");

                    x4.setItems(key);
                    x4.setValue("None");

                    x5.setItems(key);
                    x5.setValue("None");

                    y1.setItems(key);
                    y1.setValue("None");

                    y2.setItems(key);
                    y2.setValue("None");

                    y3.setItems(key);
                    y3.setValue("None");

                    y4.setItems(key);
                    y4.setValue("None");

                    y5.setItems(key);
                    y5.setValue("None");

                    z1.setItems(key);
                    z1.setValue("None");

                    z2.setItems(key);
                    z2.setValue("None");

                    z3.setItems(key);
                    z3.setValue("None");

                    z4.setItems(key);
                    z4.setValue("None");

                    z5.setItems(key);
                    z5.setValue("None");

                }
                break;
            case "Player 4":
                id.setPlayers(4);
                File tmpDir4 = AppFiles.file("player4.json");
                boolean exists4 = tmpDir4.exists();
                System.out.println(exists4);
                if(exists4) {
                    gamefx su = new gamefx();
                    itemscom ad = new itemscom();
                    try{
                        itemscom  a = su.readJSON();

                        accelerometer.setItems(accelero);
                        accelerometer.setValue(a.getaccelerometer());

                        mousese.setValue(a.getmousese());
                        sensorse.setValue(a.getsensorse());

                        aup1.setItems(key);
                        aup1.setValue(a.getaup1());

                        aup2.setItems(key);
                        aup2.setValue(a.getaup2());

                        aup3.setItems(key);
                        aup3.setValue(a.getaup3());

                        aup4.setItems(key);
                        aup4.setValue(a.getaup4());

                        aup5.setItems(key);
                        aup5.setValue(a.getaup5());

                        adp1.setItems(key);
                        adp1.setValue(a.getadp1());

                        adp2.setItems(key);
                        adp2.setValue(a.getadp2());

                        adp3.setItems(key);
                        adp3.setValue(a.getadp3());

                        adp4.setItems(key);
                        adp4.setValue(a.getadp4());

                        adp5.setItems(key);
                        adp5.setValue(a.getadp5());

                        arp1.setItems(key);
                        arp1.setValue(a.getarp1());

                        arp2.setItems(key);
                        arp2.setValue(a.getarp2());

                        arp3.setItems(key);
                        arp3.setValue(a.getarp3());

                        arp4.setItems(key);
                        arp4.setValue(a.getarp4());

                        arp5.setItems(key);
                        arp5.setValue(a.getarp5());

                        alp1.setItems(key);
                        alp1.setValue(a.getalp1());

                        alp2.setItems(key);
                        alp2.setValue(a.getalp2());

                        alp3.setItems(key);
                        alp3.setValue(a.getalp3());

                        alp4.setItems(key);
                        alp4.setValue(a.getalp4());

                        alp5.setItems(key);
                        alp5.setValue(a.getalp5());

                        select1.setItems(key);
                        select1.setValue(a.getselect1());

                        select2.setItems(key);
                        select2.setValue(a.getselect2());

                        select3.setItems(key);
                        select3.setValue(a.getselect3());

                        select4.setItems(key);
                        select4.setValue(a.getselect4());

                        select5.setItems(key);
                        select5.setValue(a.getselect5());

                        start1.setItems(key);
                        start1.setValue(a.getstart1());

                        start2.setItems(key);
                        start2.setValue(a.getstart2());

                        start3.setItems(key);
                        start3.setValue(a.getstart3());

                        start4.setItems(key);
                        start4.setValue(a.getstart4());

                        start5.setItems(key);
                        start5.setValue(a.getstart5());

                        lu1.setItems(key);
                        lu1.setValue(a.getlsu1());

                        lu2.setItems(key);
                        lu2.setValue(a.getlsu2());

                        lu3.setItems(key);
                        lu3.setValue(a.getlsu3());

                        lu4.setItems(key);
                        lu4.setValue(a.getlsu4());

                        lu5.setItems(key);
                        lu5.setValue(a.getlsu5());

                        ld1.setItems(key);
                        ld1.setValue(a.getlsd1());

                        ld2.setItems(key);
                        ld2.setValue(a.getlsd2());

                        ld3.setItems(key);
                        ld3.setValue(a.getlsd3());

                        ld4.setItems(key);
                        ld4.setValue(a.getlsd4());

                        ld5.setItems(key);
                        ld5.setValue(a.getlsd5());

                        ll1.setItems(key);
                        ll1.setValue(a.getlsl1());

                        ll2.setItems(key);
                        ll2.setValue(a.getlsl2());

                        ll3.setItems(key);
                        ll3.setValue(a.getlsl3());

                        ll4.setItems(key);
                        ll4.setValue(a.getlsl4());

                        ll5.setItems(key);
                        ll5.setValue(a.getlsl5());

                        lr1.setItems(key);
                        lr1.setValue(a.getlsr1());

                        lr2.setItems(key);
                        lr2.setValue(a.getlsr2());

                        lr3.setItems(key);
                        lr3.setValue(a.getlsr3());

                        lr4.setItems(key);
                        lr4.setValue(a.getlsr4());

                        lr5.setItems(key);
                        lr5.setValue(a.getlsr5());

                        ru1.setItems(key);
                        ru1.setValue(a.getrsu1());

                        ru2.setItems(key);
                        ru2.setValue(a.getrsu2());

                        ru3.setItems(key);
                        ru3.setValue(a.getrsu3());

                        ru4.setItems(key);
                        ru4.setValue(a.getrsu4());

                        ru5.setItems(key);
                        ru5.setValue(a.getrsu5());

                        rd1.setItems(key);
                        rd1.setValue(a.getrsd1());

                        rd2.setItems(key);
                        rd2.setValue(a.getrsd2());

                        rd3.setItems(key);
                        rd3.setValue(a.getrsd3());

                        rd4.setItems(key);
                        rd4.setValue(a.getrsd4());

                        rd5.setItems(key);
                        rd5.setValue(a.getrsd5());

                        rl1.setItems(key);
                        rl1.setValue(a.getrsl1());

                        rl2.setItems(key);
                        rl2.setValue(a.getrsl2());


                        rl3.setItems(key);
                        rl3.setValue(a.getrsl3());


                        rl4.setItems(key);
                        rl4.setValue(a.getrsl4());


                        rl5.setItems(key);
                        rl5.setValue(a.getrsl5());

                        rr1.setItems(key);
                        rr1.setValue(a.getrsr1());

                        rr2.setItems(key);
                        rr2.setValue(a.getrsr2());

                        rr3.setItems(key);
                        rr3.setValue(a.getrsr3());

                        rr4.setItems(key);
                        rr4.setValue(a.getrsr4());

                        rr5.setItems(key);
                        rr5.setValue(a.getrsr5());

                        a1.setItems(key);
                        a1.setValue(a.geta1());

                        a2.setItems(key);
                        a2.setValue(a.geta2());

                        a3.setItems(key);
                        a3.setValue(a.geta3());

                        a4.setItems(key);
                        a4.setValue(a.geta4());

                        a5.setItems(key);
                        a5.setValue(a.geta5());

                        b1.setItems(key);
                        b1.setValue(a.getb1());

                        b2.setItems(key);
                        b2.setValue(a.getb2());

                        b3.setItems(key);
                        b3.setValue(a.getb3());

                        b4.setItems(key);
                        b4.setValue(a.getb4());

                        b5.setItems(key);
                        b5.setValue(a.getb5());

                        c1.setItems(key);
                        c1.setValue(a.getc1());

                        c2.setItems(key);
                        c2.setValue(a.getc2());

                        c3.setItems(key);
                        c3.setValue(a.getc3());

                        c4.setItems(key);
                        c4.setValue(a.getc4());

                        c5.setItems(key);
                        c5.setValue(a.getc5());

                        d1.setItems(key);
                        d1.setValue(a.getd1());

                        d2.setItems(key);
                        d2.setValue(a.getd2());

                        d3.setItems(key);
                        d3.setValue(a.getd3());

                        d4.setItems(key);
                        d4.setValue(a.getd4());

                        d5.setItems(key);
                        d5.setValue(a.getd5());

                        e1.setItems(key);
                        e1.setValue(a.gete1());

                        e2.setItems(key);
                        e2.setValue(a.gete2());

                        e3.setItems(key);
                        e3.setValue(a.gete3());

                        e4.setItems(key);
                        e4.setValue(a.gete4());

                        e5.setItems(key);
                        e5.setValue(a.gete5());

                        f1.setItems(key);
                        f1.setValue(a.getf1());

                        f2.setItems(key);
                        f2.setValue(a.getf2());

                        f3.setItems(key);
                        f3.setValue(a.getf3());

                        f4.setItems(key);
                        f4.setValue(a.getf4());

                        f5.setItems(key);
                        f5.setValue(a.getf5());

                        g1.setItems(key);
                        g1.setValue(a.getg1());

                        g2.setItems(key);
                        g2.setValue(a.getg2());

                        g3.setItems(key);
                        g3.setValue(a.getg3());

                        g4.setItems(key);
                        g4.setValue(a.getg4());

                        g5.setItems(key);
                        g5.setValue(a.getg5());

                        h1.setItems(key);
                        h1.setValue(a.geth1());

                        h2.setItems(key);
                        h2.setValue(a.geth2());

                        h3.setItems(key);
                        h3.setValue(a.geth3());

                        h4.setItems(key);
                        h4.setValue(a.geth4());

                        h5.setItems(key);
                        h5.setValue(a.geth5());

                        i1.setItems(key);
                        i1.setValue(a.geti1());

                        i2.setItems(key);
                        i2.setValue(a.geti2());

                        i3.setItems(key);
                        i3.setValue(a.geti3());

                        i4.setItems(key);
                        i4.setValue(a.geti4());

                        i5.setItems(key);
                        i5.setValue(a.geti5());

                        j1.setItems(key);
                        j1.setValue(a.getj1());

                        j2.setItems(key);
                        j2.setValue(a.getj2());

                        j3.setItems(key);
                        j3.setValue(a.getj3());

                        j4.setItems(key);
                        j4.setValue(a.getj4());

                        j5.setItems(key);
                        j5.setValue(a.getj5());

                        k1.setItems(key);
                        k1.setValue(a.getk1());

                        k2.setItems(key);
                        k2.setValue(a.getk2());

                        k3.setItems(key);
                        k3.setValue(a.getk3());

                        k4.setItems(key);
                        k4.setValue(a.getk4());

                        k5.setItems(key);
                        k5.setValue(a.getk5());

                        l1.setItems(key);
                        l1.setValue(a.getl1());


                        l2.setItems(key);
                        l2.setValue(a.getl2());

                        l3.setItems(key);
                        l3.setValue(a.getl3());

                        l4.setItems(key);
                        l4.setValue(a.getl4());

                        l5.setItems(key);
                        l5.setValue(a.getl5());

                        m1.setItems(key);
                        m1.setValue(a.getm1());

                        m2.setItems(key);
                        m2.setValue(a.getm2());

                        m3.setItems(key);
                        m3.setValue(a.getm3());

                        m4.setItems(key);
                        m4.setValue(a.getm4());

                        m5.setItems(key);
                        m5.setValue(a.getm5());

                        n1.setItems(key);
                        n1.setValue(a.getn1());

                        n2.setItems(key);
                        n2.setValue(a.getn2());

                        n3.setItems(key);
                        n3.setValue(a.getn3());

                        n4.setItems(key);
                        n4.setValue(a.getn4());

                        n5.setItems(key);
                        n5.setValue(a.getn5());

                        o1.setItems(key);
                        o1.setValue(a.geto1());

                        o2.setItems(key);
                        o2.setValue(a.geto2());

                        o3.setItems(key);
                        o3.setValue(a.geto3());

                        o4.setItems(key);
                        o4.setValue(a.geto4());

                        o5.setItems(key);
                        o5.setValue(a.geto5());

                        p1.setItems(key);
                        p1.setValue(a.getp1());

                        p2.setItems(key);
                        p2.setValue(a.getp2());

                        p3.setItems(key);
                        p3.setValue(a.getp3());

                        p4.setItems(key);
                        p4.setValue(a.getp4());

                        p5.setItems(key);
                        p5.setValue(a.getp5());

                        q1.setItems(key);
                        q1.setValue(a.getq1());

                        q2.setItems(key);
                        q2.setValue(a.getq2());

                        q3.setItems(key);
                        q3.setValue(a.getq3());

                        q4.setItems(key);
                        q4.setValue(a.getq4());

                        q5.setItems(key);
                        q5.setValue(a.getq5());

                        r1.setItems(key);
                        r1.setValue(a.getr1());

                        r2.setItems(key);
                        r2.setValue(a.getr2());

                        r3.setItems(key);
                        r3.setValue(a.getr3());

                        r4.setItems(key);
                        r4.setValue(a.getr4());

                        r5.setItems(key);
                        r5.setValue(a.getr5());

                        s1.setItems(key);
                        s1.setValue(a.gets1());

                        s2.setItems(key);
                        s2.setValue(a.gets2());

                        s3.setItems(key);
                        s3.setValue(a.gets3());

                        s4.setItems(key);
                        s4.setValue(a.gets4());

                        s5.setItems(key);
                        s5.setValue(a.gets5());

                        t1.setItems(key);
                        t1.setValue(a.gett1());

                        t2.setItems(key);
                        t2.setValue(a.gett2());

                        t3.setItems(key);
                        t3.setValue(a.gett3());

                        t4.setItems(key);
                        t4.setValue(a.gett4());

                        t5.setItems(key);
                        t5.setValue(a.gett5());

                        u1.setItems(key);
                        u1.setValue(a.getu1());

                        u2.setItems(key);
                        u2.setValue(a.getu2());

                        u3.setItems(key);
                        u3.setValue(a.getu3());

                        u4.setItems(key);
                        u4.setValue(a.getu4());

                        u5.setItems(key);
                        u5.setValue(a.getu5());

                        v1.setItems(key);
                        v1.setValue(a.getv1());

                        v2.setItems(key);
                        v2.setValue(a.getv2());

                        v3.setItems(key);
                        v3.setValue(a.getv3());

                        v4.setItems(key);
                        v4.setValue(a.getv4());

                        v5.setItems(key);
                        v5.setValue(a.getv5());

                        w1.setItems(key);
                        w1.setValue(a.getw1());

                        w2.setItems(key);
                        w2.setValue(a.getw2());

                        w3.setItems(key);
                        w3.setValue(a.getw3());

                        w4.setItems(key);
                        w4.setValue(a.getw4());

                        w5.setItems(key);
                        w5.setValue(a.getw5());

                        x1.setItems(key);
                        x1.setValue(a.getx1());

                        x2.setItems(key);
                        x2.setValue(a.getx2());

                        x3.setItems(key);
                        x3.setValue(a.getx3());

                        x4.setItems(key);
                        x4.setValue(a.getx4());

                        x5.setItems(key);
                        x5.setValue(a.getx5());

                        y1.setItems(key);
                        y1.setValue(a.gety1());

                        y2.setItems(key);
                        y2.setValue(a.gety2());

                        y3.setItems(key);
                        y3.setValue(a.gety3());

                        y4.setItems(key);
                        y4.setValue(a.gety4());

                        y5.setItems(key);
                        y5.setValue(a.gety5());

                        z1.setItems(key);
                        z1.setValue(a.getz1());

                        z2.setItems(key);
                        z2.setValue(a.getz2());

                        z3.setItems(key);
                        z3.setValue(a.getz3());

                        z4.setItems(key);
                        z4.setValue(a.getz4());

                        z5.setItems(key);
                        z5.setValue(a.getz5());

                    } catch (FileNotFoundException e) {
                        e.printStackTrace();
                    }

                }
                else {

                    accelerometer.setItems(accelero);
                    accelerometer.setValue("OFF" );

                    mousese.setValue(1);
                    sensorse.setValue(1);

                    aup1.setItems(key);
                    aup1.setValue("None");

                    aup2.setItems(key);
                    aup2.setValue("None");

                    aup3.setItems(key);
                    aup3.setValue("None");

                    aup4.setItems(key);
                    aup4.setValue("None");

                    aup5.setItems(key);
                    aup5.setValue("None");

                    adp1.setItems(key);
                    adp1.setValue("None");

                    adp2.setItems(key);
                    adp2.setValue("None");

                    adp3.setItems(key);
                    adp3.setValue("None");

                    adp4.setItems(key);
                    adp4.setValue("None");

                    adp5.setItems(key);
                    adp5.setValue("None");

                    arp1.setItems(key);
                    arp1.setValue("None");

                    arp2.setItems(key);
                    arp2.setValue("None");

                    arp3.setItems(key);
                    arp3.setValue("None");

                    arp4.setItems(key);
                    arp4.setValue("None");

                    arp5.setItems(key);
                    arp5.setValue("None");

                    alp1.setItems(key);
                    alp1.setValue("None");

                    alp2.setItems(key);
                    alp2.setValue("None");

                    alp3.setItems(key);
                    alp3.setValue("None");

                    alp4.setItems(key);
                    alp4.setValue("None");

                    alp5.setItems(key);
                    alp5.setValue("None");


                    select1.setItems(key);
                    select1.setValue("None");

                    select2.setItems(key);
                    select2.setValue("None");

                    select3.setItems(key);
                    select3.setValue("None");

                    select4.setItems(key);
                    select4.setValue("None");

                    select5.setItems(key);
                    select5.setValue("None");

                    start1.setItems(key);
                    start1.setValue("None");

                    start2.setItems(key);
                    start2.setValue("None");

                    start3.setItems(key);
                    start3.setValue("None");

                    start4.setItems(key);
                    start4.setValue("None");

                    start5.setItems(key);
                    start5.setValue("None");

                    lu1.setItems(key);
                    lu1.setValue("None");

                    lu2.setItems(key);
                    lu2.setValue("None");

                    lu3.setItems(key);
                    lu3.setValue("None");

                    lu4.setItems(key);
                    lu4.setValue("None");

                    lu5.setItems(key);
                    lu5.setValue("None");

                    ld1.setItems(key);
                    ld1.setValue("None");

                    ld2.setItems(key);
                    ld2.setValue("None");

                    ld3.setItems(key);
                    ld3.setValue("None");

                    ld4.setItems(key);
                    ld4.setValue("None");

                    ld5.setItems(key);
                    ld5.setValue("None");

                    ll1.setItems(key);
                    ll1.setValue("None");

                    ll2.setItems(key);
                    ll2.setValue("None");

                    ll3.setItems(key);
                    ll3.setValue("None");

                    ll4.setItems(key);
                    ll4.setValue("None");

                    ll5.setItems(key);
                    ll5.setValue("None");

                    lr1.setItems(key);
                    lr1.setValue("None");

                    lr2.setItems(key);
                    lr2.setValue("None");

                    lr3.setItems(key);
                    lr3.setValue("None");

                    lr4.setItems(key);
                    lr4.setValue("None");

                    lr5.setItems(key);
                    lr5.setValue("None");

                    ru1.setItems(key);
                    ru1.setValue("None");

                    ru2.setItems(key);
                    ru2.setValue("None");

                    ru3.setItems(key);
                    ru3.setValue("None");

                    ru4.setItems(key);
                    ru4.setValue("None");

                    ru5.setItems(key);
                    ru5.setValue("None");

                    rd1.setItems(key);
                    rd1.setValue("None");

                    rd2.setItems(key);
                    rd2.setValue("None");

                    rd3.setItems(key);
                    rd3.setValue("None");

                    rd4.setItems(key);
                    rd4.setValue("None");

                    rd5.setItems(key);
                    rd5.setValue("None");

                    rl1.setItems(key);
                    rl1.setValue("None");

                    rl2.setItems(key);
                    rl2.setValue("None");


                    rl3.setItems(key);
                    rl3.setValue("None");


                    rl4.setItems(key);
                    rl4.setValue("None");


                    rl5.setItems(key);
                    rl5.setValue("None");

                    rr1.setItems(key);
                    rr1.setValue("None");

                    rr2.setItems(key);
                    rr2.setValue("None");

                    rr3.setItems(key);
                    rr3.setValue("None");

                    rr4.setItems(key);
                    rr4.setValue("None");

                    rr5.setItems(key);
                    rr5.setValue("None");

                    a1.setItems(key);
                    a1.setValue("None");

                    a2.setItems(key);
                    a2.setValue("None");

                    a3.setItems(key);
                    a3.setValue("None");

                    a4.setItems(key);
                    a4.setValue("None");

                    a5.setItems(key);
                    a5.setValue("None");

                    b1.setItems(key);
                    b1.setValue("None");

                    b2.setItems(key);
                    b2.setValue("None");

                    b3.setItems(key);
                    b3.setValue("None");

                    b4.setItems(key);
                    b4.setValue("None");

                    b5.setItems(key);
                    b5.setValue("None");

                    c1.setItems(key);
                    c1.setValue("None");

                    c2.setItems(key);
                    c2.setValue("None");

                    c3.setItems(key);
                    c3.setValue("None");

                    c4.setItems(key);
                    c4.setValue("None");

                    c5.setItems(key);
                    c5.setValue("None");

                    d1.setItems(key);
                    d1.setValue("None");

                    d2.setItems(key);
                    d2.setValue("None");

                    d3.setItems(key);
                    d3.setValue("None");

                    d4.setItems(key);
                    d4.setValue("None");

                    d5.setItems(key);
                    d5.setValue("None");

                    e1.setItems(key);
                    e1.setValue("None");

                    e2.setItems(key);
                    e2.setValue("None");

                    e3.setItems(key);
                    e3.setValue("None");

                    e4.setItems(key);
                    e4.setValue("None");

                    e5.setItems(key);
                    e5.setValue("None");

                    f1.setItems(key);
                    f1.setValue("None");

                    f2.setItems(key);
                    f2.setValue("None");

                    f3.setItems(key);
                    f3.setValue("None");

                    f4.setItems(key);
                    f4.setValue("None");

                    f5.setItems(key);
                    f5.setValue("None");

                    g1.setItems(key);
                    g1.setValue("None");

                    g2.setItems(key);
                    g2.setValue("None");

                    g3.setItems(key);
                    g3.setValue("None");

                    g4.setItems(key);
                    g4.setValue("None");

                    g5.setItems(key);
                    g5.setValue("None");

                    h1.setItems(key);
                    h1.setValue("None");

                    h2.setItems(key);
                    h2.setValue("None");

                    h3.setItems(key);
                    h3.setValue("None");

                    h4.setItems(key);
                    h4.setValue("None");

                    h5.setItems(key);
                    h5.setValue("None");

                    i1.setItems(key);
                    i1.setValue("None");

                    i2.setItems(key);
                    i2.setValue("None");

                    i3.setItems(key);
                    i3.setValue("None");

                    i4.setItems(key);
                    i4.setValue("None");

                    i5.setItems(key);
                    i5.setValue("None");

                    j1.setItems(key);
                    j1.setValue("None");

                    j2.setItems(key);
                    j2.setValue("None");

                    j3.setItems(key);
                    j3.setValue("None");

                    j4.setItems(key);
                    j4.setValue("None");

                    j5.setItems(key);
                    j5.setValue("None");

                    k1.setItems(key);
                    k1.setValue("None");

                    k2.setItems(key);
                    k2.setValue("None");

                    k3.setItems(key);
                    k3.setValue("None");

                    k4.setItems(key);
                    k4.setValue("None");

                    k5.setItems(key);
                    k5.setValue("None");

                    l1.setItems(key);
                    l1.setValue("None");


                    l2.setItems(key);
                    l2.setValue("None");

                    l3.setItems(key);
                    l3.setValue("None");

                    l4.setItems(key);
                    l4.setValue("None");

                    l5.setItems(key);
                    l5.setValue("None");

                    m1.setItems(key);
                    m1.setValue("None");

                    m2.setItems(key);
                    m2.setValue("None");

                    m3.setItems(key);
                    m3.setValue("None");

                    m4.setItems(key);
                    m4.setValue("None");

                    m5.setItems(key);
                    m5.setValue("None");

                    n1.setItems(key);
                    n1.setValue("None");

                    n2.setItems(key);
                    n2.setValue("None");

                    n3.setItems(key);
                    n3.setValue("None");

                    n4.setItems(key);
                    n4.setValue("None");

                    n5.setItems(key);
                    n5.setValue("None");

                    o1.setItems(key);
                    o1.setValue("None");

                    o2.setItems(key);
                    o2.setValue("None");

                    o3.setItems(key);
                    o3.setValue("None");

                    o4.setItems(key);
                    o4.setValue("None");

                    o5.setItems(key);
                    o5.setValue("None");

                    p1.setItems(key);
                    p1.setValue("None");

                    p2.setItems(key);
                    p2.setValue("None");

                    p3.setItems(key);
                    p3.setValue("None");

                    p4.setItems(key);
                    p4.setValue("None");

                    p5.setItems(key);
                    p5.setValue("None");

                    q1.setItems(key);
                    q1.setValue("None");

                    q2.setItems(key);
                    q2.setValue("None");

                    q3.setItems(key);
                    q3.setValue("None");

                    q4.setItems(key);
                    q4.setValue("None");

                    q5.setItems(key);
                    q5.setValue("None");

                    r1.setItems(key);
                    r1.setValue("None");

                    r2.setItems(key);
                    r2.setValue("None");

                    r3.setItems(key);
                    r3.setValue("None");

                    r4.setItems(key);
                    r4.setValue("None");

                    r5.setItems(key);
                    r5.setValue("None");

                    s1.setItems(key);
                    s1.setValue("None");

                    s2.setItems(key);
                    s2.setValue("None");

                    s3.setItems(key);
                    s3.setValue("None");

                    s4.setItems(key);
                    s4.setValue("None");

                    s5.setItems(key);
                    s5.setValue("None");

                    t1.setItems(key);
                    t1.setValue("None");

                    t2.setItems(key);
                    t2.setValue("None");

                    t3.setItems(key);
                    t3.setValue("None");

                    t4.setItems(key);
                    t4.setValue("None");

                    t5.setItems(key);
                    t5.setValue("None");

                    u1.setItems(key);
                    u1.setValue("None");

                    u2.setItems(key);
                    u2.setValue("None");

                    u3.setItems(key);
                    u3.setValue("None");

                    u4.setItems(key);
                    u4.setValue("None");

                    u5.setItems(key);
                    u5.setValue("None");

                    v1.setItems(key);
                    v1.setValue("None");

                    v2.setItems(key);
                    v2.setValue("None");

                    v3.setItems(key);
                    v3.setValue("None");

                    v4.setItems(key);
                    v4.setValue("None");

                    v5.setItems(key);
                    v5.setValue("None");

                    w1.setItems(key);
                    w1.setValue("None");

                    w2.setItems(key);
                    w2.setValue("None");

                    w3.setItems(key);
                    w3.setValue("None");

                    w4.setItems(key);
                    w4.setValue("None");

                    w5.setItems(key);
                    w5.setValue("None");

                    x1.setItems(key);
                    x1.setValue("None");

                    x2.setItems(key);
                    x2.setValue("None");

                    x3.setItems(key);
                    x3.setValue("None");

                    x4.setItems(key);
                    x4.setValue("None");

                    x5.setItems(key);
                    x5.setValue("None");

                    y1.setItems(key);
                    y1.setValue("None");

                    y2.setItems(key);
                    y2.setValue("None");

                    y3.setItems(key);
                    y3.setValue("None");

                    y4.setItems(key);
                    y4.setValue("None");

                    y5.setItems(key);
                    y5.setValue("None");

                    z1.setItems(key);
                    z1.setValue("None");

                    z2.setItems(key);
                    z2.setValue("None");

                    z3.setItems(key);
                    z3.setValue("None");

                    z4.setItems(key);
                    z4.setValue("None");

                    z5.setItems(key);
                    z5.setValue("None");

                }
                break;
            case "Player 5":
                id.setPlayers(5);
                File tmpDir5 = AppFiles.file("player5.json");
                boolean exists5 = tmpDir5.exists();
                System.out.println(exists5);
                if(exists5) {
                    gamefx su = new gamefx();
                    itemscom ad = new itemscom();
                    try{
                        itemscom  a = su.readJSON();

                        accelerometer.setItems(accelero);
                        accelerometer.setValue(a.getaccelerometer());

                        mousese.setValue(a.getmousese());
                        sensorse.setValue(a.getsensorse());

                        aup1.setItems(key);
                        aup1.setValue(a.getaup1());

                        aup2.setItems(key);
                        aup2.setValue(a.getaup2());

                        aup3.setItems(key);
                        aup3.setValue(a.getaup3());

                        aup4.setItems(key);
                        aup4.setValue(a.getaup4());

                        aup5.setItems(key);
                        aup5.setValue(a.getaup5());

                        adp1.setItems(key);
                        adp1.setValue(a.getadp1());

                        adp2.setItems(key);
                        adp2.setValue(a.getadp2());

                        adp3.setItems(key);
                        adp3.setValue(a.getadp3());

                        adp4.setItems(key);
                        adp4.setValue(a.getadp4());

                        adp5.setItems(key);
                        adp5.setValue(a.getadp5());

                        arp1.setItems(key);
                        arp1.setValue(a.getarp1());

                        arp2.setItems(key);
                        arp2.setValue(a.getarp2());

                        arp3.setItems(key);
                        arp3.setValue(a.getarp3());

                        arp4.setItems(key);
                        arp4.setValue(a.getarp4());

                        arp5.setItems(key);
                        arp5.setValue(a.getarp5());

                        alp1.setItems(key);
                        alp1.setValue(a.getalp1());

                        alp2.setItems(key);
                        alp2.setValue(a.getalp2());

                        alp3.setItems(key);
                        alp3.setValue(a.getalp3());

                        alp4.setItems(key);
                        alp4.setValue(a.getalp4());

                        alp5.setItems(key);
                        alp5.setValue(a.getalp5());

                        select1.setItems(key);
                        select1.setValue(a.getselect1());

                        select2.setItems(key);
                        select2.setValue(a.getselect2());

                        select3.setItems(key);
                        select3.setValue(a.getselect3());

                        select4.setItems(key);
                        select4.setValue(a.getselect4());

                        select5.setItems(key);
                        select5.setValue(a.getselect5());

                        start1.setItems(key);
                        start1.setValue(a.getstart1());

                        start2.setItems(key);
                        start2.setValue(a.getstart2());

                        start3.setItems(key);
                        start3.setValue(a.getstart3());

                        start4.setItems(key);
                        start4.setValue(a.getstart4());

                        start5.setItems(key);
                        start5.setValue(a.getstart5());

                        lu1.setItems(key);
                        lu1.setValue(a.getlsu1());

                        lu2.setItems(key);
                        lu2.setValue(a.getlsu2());

                        lu3.setItems(key);
                        lu3.setValue(a.getlsu3());

                        lu4.setItems(key);
                        lu4.setValue(a.getlsu4());

                        lu5.setItems(key);
                        lu5.setValue(a.getlsu5());

                        ld1.setItems(key);
                        ld1.setValue(a.getlsd1());

                        ld2.setItems(key);
                        ld2.setValue(a.getlsd2());

                        ld3.setItems(key);
                        ld3.setValue(a.getlsd3());

                        ld4.setItems(key);
                        ld4.setValue(a.getlsd4());

                        ld5.setItems(key);
                        ld5.setValue(a.getlsd5());

                        ll1.setItems(key);
                        ll1.setValue(a.getlsl1());

                        ll2.setItems(key);
                        ll2.setValue(a.getlsl2());

                        ll3.setItems(key);
                        ll3.setValue(a.getlsl3());

                        ll4.setItems(key);
                        ll4.setValue(a.getlsl4());

                        ll5.setItems(key);
                        ll5.setValue(a.getlsl5());

                        lr1.setItems(key);
                        lr1.setValue(a.getlsr1());

                        lr2.setItems(key);
                        lr2.setValue(a.getlsr2());

                        lr3.setItems(key);
                        lr3.setValue(a.getlsr3());

                        lr4.setItems(key);
                        lr4.setValue(a.getlsr4());

                        lr5.setItems(key);
                        lr5.setValue(a.getlsr5());

                        ru1.setItems(key);
                        ru1.setValue(a.getrsu1());

                        ru2.setItems(key);
                        ru2.setValue(a.getrsu2());

                        ru3.setItems(key);
                        ru3.setValue(a.getrsu3());

                        ru4.setItems(key);
                        ru4.setValue(a.getrsu4());

                        ru5.setItems(key);
                        ru5.setValue(a.getrsu5());

                        rd1.setItems(key);
                        rd1.setValue(a.getrsd1());

                        rd2.setItems(key);
                        rd2.setValue(a.getrsd2());

                        rd3.setItems(key);
                        rd3.setValue(a.getrsd3());

                        rd4.setItems(key);
                        rd4.setValue(a.getrsd4());

                        rd5.setItems(key);
                        rd5.setValue(a.getrsd5());

                        rl1.setItems(key);
                        rl1.setValue(a.getrsl1());

                        rl2.setItems(key);
                        rl2.setValue(a.getrsl2());


                        rl3.setItems(key);
                        rl3.setValue(a.getrsl3());


                        rl4.setItems(key);
                        rl4.setValue(a.getrsl4());


                        rl5.setItems(key);
                        rl5.setValue(a.getrsl5());

                        rr1.setItems(key);
                        rr1.setValue(a.getrsr1());

                        rr2.setItems(key);
                        rr2.setValue(a.getrsr2());

                        rr3.setItems(key);
                        rr3.setValue(a.getrsr3());

                        rr4.setItems(key);
                        rr4.setValue(a.getrsr4());

                        rr5.setItems(key);
                        rr5.setValue(a.getrsr5());

                        a1.setItems(key);
                        a1.setValue(a.geta1());

                        a2.setItems(key);
                        a2.setValue(a.geta2());

                        a3.setItems(key);
                        a3.setValue(a.geta3());

                        a4.setItems(key);
                        a4.setValue(a.geta4());

                        a5.setItems(key);
                        a5.setValue(a.geta5());

                        b1.setItems(key);
                        b1.setValue(a.getb1());

                        b2.setItems(key);
                        b2.setValue(a.getb2());

                        b3.setItems(key);
                        b3.setValue(a.getb3());

                        b4.setItems(key);
                        b4.setValue(a.getb4());

                        b5.setItems(key);
                        b5.setValue(a.getb5());

                        c1.setItems(key);
                        c1.setValue(a.getc1());

                        c2.setItems(key);
                        c2.setValue(a.getc2());

                        c3.setItems(key);
                        c3.setValue(a.getc3());

                        c4.setItems(key);
                        c4.setValue(a.getc4());

                        c5.setItems(key);
                        c5.setValue(a.getc5());

                        d1.setItems(key);
                        d1.setValue(a.getd1());

                        d2.setItems(key);
                        d2.setValue(a.getd2());

                        d3.setItems(key);
                        d3.setValue(a.getd3());

                        d4.setItems(key);
                        d4.setValue(a.getd4());

                        d5.setItems(key);
                        d5.setValue(a.getd5());

                        e1.setItems(key);
                        e1.setValue(a.gete1());

                        e2.setItems(key);
                        e2.setValue(a.gete2());

                        e3.setItems(key);
                        e3.setValue(a.gete3());

                        e4.setItems(key);
                        e4.setValue(a.gete4());

                        e5.setItems(key);
                        e5.setValue(a.gete5());

                        f1.setItems(key);
                        f1.setValue(a.getf1());

                        f2.setItems(key);
                        f2.setValue(a.getf2());

                        f3.setItems(key);
                        f3.setValue(a.getf3());

                        f4.setItems(key);
                        f4.setValue(a.getf4());

                        f5.setItems(key);
                        f5.setValue(a.getf5());

                        g1.setItems(key);
                        g1.setValue(a.getg1());

                        g2.setItems(key);
                        g2.setValue(a.getg2());

                        g3.setItems(key);
                        g3.setValue(a.getg3());

                        g4.setItems(key);
                        g4.setValue(a.getg4());

                        g5.setItems(key);
                        g5.setValue(a.getg5());

                        h1.setItems(key);
                        h1.setValue(a.geth1());

                        h2.setItems(key);
                        h2.setValue(a.geth2());

                        h3.setItems(key);
                        h3.setValue(a.geth3());

                        h4.setItems(key);
                        h4.setValue(a.geth4());

                        h5.setItems(key);
                        h5.setValue(a.geth5());

                        i1.setItems(key);
                        i1.setValue(a.geti1());

                        i2.setItems(key);
                        i2.setValue(a.geti2());

                        i3.setItems(key);
                        i3.setValue(a.geti3());

                        i4.setItems(key);
                        i4.setValue(a.geti4());

                        i5.setItems(key);
                        i5.setValue(a.geti5());

                        j1.setItems(key);
                        j1.setValue(a.getj1());

                        j2.setItems(key);
                        j2.setValue(a.getj2());

                        j3.setItems(key);
                        j3.setValue(a.getj3());

                        j4.setItems(key);
                        j4.setValue(a.getj4());

                        j5.setItems(key);
                        j5.setValue(a.getj5());

                        k1.setItems(key);
                        k1.setValue(a.getk1());

                        k2.setItems(key);
                        k2.setValue(a.getk2());

                        k3.setItems(key);
                        k3.setValue(a.getk3());

                        k4.setItems(key);
                        k4.setValue(a.getk4());

                        k5.setItems(key);
                        k5.setValue(a.getk5());

                        l1.setItems(key);
                        l1.setValue(a.getl1());


                        l2.setItems(key);
                        l2.setValue(a.getl2());

                        l3.setItems(key);
                        l3.setValue(a.getl3());

                        l4.setItems(key);
                        l4.setValue(a.getl4());

                        l5.setItems(key);
                        l5.setValue(a.getl5());

                        m1.setItems(key);
                        m1.setValue(a.getm1());

                        m2.setItems(key);
                        m2.setValue(a.getm2());

                        m3.setItems(key);
                        m3.setValue(a.getm3());

                        m4.setItems(key);
                        m4.setValue(a.getm4());

                        m5.setItems(key);
                        m5.setValue(a.getm5());

                        n1.setItems(key);
                        n1.setValue(a.getn1());

                        n2.setItems(key);
                        n2.setValue(a.getn2());

                        n3.setItems(key);
                        n3.setValue(a.getn3());

                        n4.setItems(key);
                        n4.setValue(a.getn4());

                        n5.setItems(key);
                        n5.setValue(a.getn5());

                        o1.setItems(key);
                        o1.setValue(a.geto1());

                        o2.setItems(key);
                        o2.setValue(a.geto2());

                        o3.setItems(key);
                        o3.setValue(a.geto3());

                        o4.setItems(key);
                        o4.setValue(a.geto4());

                        o5.setItems(key);
                        o5.setValue(a.geto5());

                        p1.setItems(key);
                        p1.setValue(a.getp1());

                        p2.setItems(key);
                        p2.setValue(a.getp2());

                        p3.setItems(key);
                        p3.setValue(a.getp3());

                        p4.setItems(key);
                        p4.setValue(a.getp4());

                        p5.setItems(key);
                        p5.setValue(a.getp5());

                        q1.setItems(key);
                        q1.setValue(a.getq1());

                        q2.setItems(key);
                        q2.setValue(a.getq2());

                        q3.setItems(key);
                        q3.setValue(a.getq3());

                        q4.setItems(key);
                        q4.setValue(a.getq4());

                        q5.setItems(key);
                        q5.setValue(a.getq5());

                        r1.setItems(key);
                        r1.setValue(a.getr1());

                        r2.setItems(key);
                        r2.setValue(a.getr2());

                        r3.setItems(key);
                        r3.setValue(a.getr3());

                        r4.setItems(key);
                        r4.setValue(a.getr4());

                        r5.setItems(key);
                        r5.setValue(a.getr5());

                        s1.setItems(key);
                        s1.setValue(a.gets1());

                        s2.setItems(key);
                        s2.setValue(a.gets2());

                        s3.setItems(key);
                        s3.setValue(a.gets3());

                        s4.setItems(key);
                        s4.setValue(a.gets4());

                        s5.setItems(key);
                        s5.setValue(a.gets5());

                        t1.setItems(key);
                        t1.setValue(a.gett1());

                        t2.setItems(key);
                        t2.setValue(a.gett2());

                        t3.setItems(key);
                        t3.setValue(a.gett3());

                        t4.setItems(key);
                        t4.setValue(a.gett4());

                        t5.setItems(key);
                        t5.setValue(a.gett5());

                        u1.setItems(key);
                        u1.setValue(a.getu1());

                        u2.setItems(key);
                        u2.setValue(a.getu2());

                        u3.setItems(key);
                        u3.setValue(a.getu3());

                        u4.setItems(key);
                        u4.setValue(a.getu4());

                        u5.setItems(key);
                        u5.setValue(a.getu5());

                        v1.setItems(key);
                        v1.setValue(a.getv1());

                        v2.setItems(key);
                        v2.setValue(a.getv2());

                        v3.setItems(key);
                        v3.setValue(a.getv3());

                        v4.setItems(key);
                        v4.setValue(a.getv4());

                        v5.setItems(key);
                        v5.setValue(a.getv5());

                        w1.setItems(key);
                        w1.setValue(a.getw1());

                        w2.setItems(key);
                        w2.setValue(a.getw2());

                        w3.setItems(key);
                        w3.setValue(a.getw3());

                        w4.setItems(key);
                        w4.setValue(a.getw4());

                        w5.setItems(key);
                        w5.setValue(a.getw5());

                        x1.setItems(key);
                        x1.setValue(a.getx1());

                        x2.setItems(key);
                        x2.setValue(a.getx2());

                        x3.setItems(key);
                        x3.setValue(a.getx3());

                        x4.setItems(key);
                        x4.setValue(a.getx4());

                        x5.setItems(key);
                        x5.setValue(a.getx5());

                        y1.setItems(key);
                        y1.setValue(a.gety1());

                        y2.setItems(key);
                        y2.setValue(a.gety2());

                        y3.setItems(key);
                        y3.setValue(a.gety3());

                        y4.setItems(key);
                        y4.setValue(a.gety4());

                        y5.setItems(key);
                        y5.setValue(a.gety5());

                        z1.setItems(key);
                        z1.setValue(a.getz1());

                        z2.setItems(key);
                        z2.setValue(a.getz2());

                        z3.setItems(key);
                        z3.setValue(a.getz3());

                        z4.setItems(key);
                        z4.setValue(a.getz4());

                        z5.setItems(key);
                        z5.setValue(a.getz5());

                    } catch (FileNotFoundException e) {
                        e.printStackTrace();
                    }

                }
                else {

                    accelerometer.setItems(accelero);
                    accelerometer.setValue("OFF");

                    mousese.setValue(1);
                    sensorse.setValue(1);

                    aup1.setItems(key);
                    aup1.setValue("None");

                    aup2.setItems(key);
                    aup2.setValue("None");

                    aup3.setItems(key);
                    aup3.setValue("None");

                    aup4.setItems(key);
                    aup4.setValue("None");

                    aup5.setItems(key);
                    aup5.setValue("None");

                    adp1.setItems(key);
                    adp1.setValue("None");

                    adp2.setItems(key);
                    adp2.setValue("None");

                    adp3.setItems(key);
                    adp3.setValue("None");

                    adp4.setItems(key);
                    adp4.setValue("None");

                    adp5.setItems(key);
                    adp5.setValue("None");

                    arp1.setItems(key);
                    arp1.setValue("None");

                    arp2.setItems(key);
                    arp2.setValue("None");

                    arp3.setItems(key);
                    arp3.setValue("None");

                    arp4.setItems(key);
                    arp4.setValue("None");

                    arp5.setItems(key);
                    arp5.setValue("None");

                    alp1.setItems(key);
                    alp1.setValue("None");

                    alp2.setItems(key);
                    alp2.setValue("None");

                    alp3.setItems(key);
                    alp3.setValue("None");

                    alp4.setItems(key);
                    alp4.setValue("None");

                    alp5.setItems(key);
                    alp5.setValue("None");

                    select1.setItems(key);
                    select1.setValue("None");

                    select2.setItems(key);
                    select2.setValue("None");

                    select3.setItems(key);
                    select3.setValue("None");

                    select4.setItems(key);
                    select4.setValue("None");

                    select5.setItems(key);
                    select5.setValue("None");

                    start1.setItems(key);
                    start1.setValue("None");

                    start2.setItems(key);
                    start2.setValue("None");

                    start3.setItems(key);
                    start3.setValue("None");

                    start4.setItems(key);
                    start4.setValue("None");

                    start5.setItems(key);
                    start5.setValue("None");

                    lu1.setItems(key);
                    lu1.setValue("None");

                    lu2.setItems(key);
                    lu2.setValue("None");

                    lu3.setItems(key);
                    lu3.setValue("None");

                    lu4.setItems(key);
                    lu4.setValue("None");

                    lu5.setItems(key);
                    lu5.setValue("None");

                    ld1.setItems(key);
                    ld1.setValue("None");

                    ld2.setItems(key);
                    ld2.setValue("None");

                    ld3.setItems(key);
                    ld3.setValue("None");

                    ld4.setItems(key);
                    ld4.setValue("None");

                    ld5.setItems(key);
                    ld5.setValue("None");

                    ll1.setItems(key);
                    ll1.setValue("None");

                    ll2.setItems(key);
                    ll2.setValue("None");

                    ll3.setItems(key);
                    ll3.setValue("None");

                    ll4.setItems(key);
                    ll4.setValue("None");

                    ll5.setItems(key);
                    ll5.setValue("None");

                    lr1.setItems(key);
                    lr1.setValue("None");

                    lr2.setItems(key);
                    lr2.setValue("None");

                    lr3.setItems(key);
                    lr3.setValue("None");

                    lr4.setItems(key);
                    lr4.setValue("None");

                    lr5.setItems(key);
                    lr5.setValue("None");

                    ru1.setItems(key);
                    ru1.setValue("None");

                    ru2.setItems(key);
                    ru2.setValue("None");

                    ru3.setItems(key);
                    ru3.setValue("None");

                    ru4.setItems(key);
                    ru4.setValue("None");

                    ru5.setItems(key);
                    ru5.setValue("None");

                    rd1.setItems(key);
                    rd1.setValue("None");

                    rd2.setItems(key);
                    rd2.setValue("None");

                    rd3.setItems(key);
                    rd3.setValue("None");

                    rd4.setItems(key);
                    rd4.setValue("None");

                    rd5.setItems(key);
                    rd5.setValue("None");

                    rl1.setItems(key);
                    rl1.setValue("None");

                    rl2.setItems(key);
                    rl2.setValue("None");


                    rl3.setItems(key);
                    rl3.setValue("None");


                    rl4.setItems(key);
                    rl4.setValue("None");


                    rl5.setItems(key);
                    rl5.setValue("None");

                    rr1.setItems(key);
                    rr1.setValue("None");

                    rr2.setItems(key);
                    rr2.setValue("None");

                    rr3.setItems(key);
                    rr3.setValue("None");

                    rr4.setItems(key);
                    rr4.setValue("None");

                    rr5.setItems(key);
                    rr5.setValue("None");

                    a1.setItems(key);
                    a1.setValue("None");

                    a2.setItems(key);
                    a2.setValue("None");

                    a3.setItems(key);
                    a3.setValue("None");

                    a4.setItems(key);
                    a4.setValue("None");

                    a5.setItems(key);
                    a5.setValue("None");

                    b1.setItems(key);
                    b1.setValue("None");

                    b2.setItems(key);
                    b2.setValue("None");

                    b3.setItems(key);
                    b3.setValue("None");

                    b4.setItems(key);
                    b4.setValue("None");

                    b5.setItems(key);
                    b5.setValue("None");

                    c1.setItems(key);
                    c1.setValue("None");

                    c2.setItems(key);
                    c2.setValue("None");

                    c3.setItems(key);
                    c3.setValue("None");

                    c4.setItems(key);
                    c4.setValue("None");

                    c5.setItems(key);
                    c5.setValue("None");

                    d1.setItems(key);
                    d1.setValue("None");

                    d2.setItems(key);
                    d2.setValue("None");

                    d3.setItems(key);
                    d3.setValue("None");

                    d4.setItems(key);
                    d4.setValue("None");

                    d5.setItems(key);
                    d5.setValue("None");

                    e1.setItems(key);
                    e1.setValue("None");

                    e2.setItems(key);
                    e2.setValue("None");

                    e3.setItems(key);
                    e3.setValue("None");

                    e4.setItems(key);
                    e4.setValue("None");

                    e5.setItems(key);
                    e5.setValue("None");

                    f1.setItems(key);
                    f1.setValue("None");

                    f2.setItems(key);
                    f2.setValue("None");

                    f3.setItems(key);
                    f3.setValue("None");

                    f4.setItems(key);
                    f4.setValue("None");

                    f5.setItems(key);
                    f5.setValue("None");

                    g1.setItems(key);
                    g1.setValue("None");

                    g2.setItems(key);
                    g2.setValue("None");

                    g3.setItems(key);
                    g3.setValue("None");

                    g4.setItems(key);
                    g4.setValue("None");

                    g5.setItems(key);
                    g5.setValue("None");

                    h1.setItems(key);
                    h1.setValue("None");

                    h2.setItems(key);
                    h2.setValue("None");

                    h3.setItems(key);
                    h3.setValue("None");

                    h4.setItems(key);
                    h4.setValue("None");

                    h5.setItems(key);
                    h5.setValue("None");

                    i1.setItems(key);
                    i1.setValue("None");

                    i2.setItems(key);
                    i2.setValue("None");

                    i3.setItems(key);
                    i3.setValue("None");

                    i4.setItems(key);
                    i4.setValue("None");

                    i5.setItems(key);
                    i5.setValue("None");

                    j1.setItems(key);
                    j1.setValue("None");

                    j2.setItems(key);
                    j2.setValue("None");

                    j3.setItems(key);
                    j3.setValue("None");

                    j4.setItems(key);
                    j4.setValue("None");

                    j5.setItems(key);
                    j5.setValue("None");

                    k1.setItems(key);
                    k1.setValue("None");

                    k2.setItems(key);
                    k2.setValue("None");

                    k3.setItems(key);
                    k3.setValue("None");

                    k4.setItems(key);
                    k4.setValue("None");

                    k5.setItems(key);
                    k5.setValue("None");

                    l1.setItems(key);
                    l1.setValue("None");


                    l2.setItems(key);
                    l2.setValue("None");

                    l3.setItems(key);
                    l3.setValue("None");

                    l4.setItems(key);
                    l4.setValue("None");

                    l5.setItems(key);
                    l5.setValue("None");

                    m1.setItems(key);
                    m1.setValue("None");

                    m2.setItems(key);
                    m2.setValue("None");

                    m3.setItems(key);
                    m3.setValue("None");

                    m4.setItems(key);
                    m4.setValue("None");

                    m5.setItems(key);
                    m5.setValue("None");

                    n1.setItems(key);
                    n1.setValue("None");

                    n2.setItems(key);
                    n2.setValue("None");

                    n3.setItems(key);
                    n3.setValue("None");

                    n4.setItems(key);
                    n4.setValue("None");

                    n5.setItems(key);
                    n5.setValue("None");

                    o1.setItems(key);
                    o1.setValue("None");

                    o2.setItems(key);
                    o2.setValue("None");

                    o3.setItems(key);
                    o3.setValue("None");

                    o4.setItems(key);
                    o4.setValue("None");

                    o5.setItems(key);
                    o5.setValue("None");

                    p1.setItems(key);
                    p1.setValue("None");

                    p2.setItems(key);
                    p2.setValue("None");

                    p3.setItems(key);
                    p3.setValue("None");

                    p4.setItems(key);
                    p4.setValue("None");

                    p5.setItems(key);
                    p5.setValue("None");

                    q1.setItems(key);
                    q1.setValue("None");

                    q2.setItems(key);
                    q2.setValue("None");

                    q3.setItems(key);
                    q3.setValue("None");

                    q4.setItems(key);
                    q4.setValue("None");

                    q5.setItems(key);
                    q5.setValue("None");

                    r1.setItems(key);
                    r1.setValue("None");

                    r2.setItems(key);
                    r2.setValue("None");

                    r3.setItems(key);
                    r3.setValue("None");

                    r4.setItems(key);
                    r4.setValue("None");

                    r5.setItems(key);
                    r5.setValue("None");

                    s1.setItems(key);
                    s1.setValue("None");

                    s2.setItems(key);
                    s2.setValue("None");

                    s3.setItems(key);
                    s3.setValue("None");

                    s4.setItems(key);
                    s4.setValue("None");

                    s5.setItems(key);
                    s5.setValue("None");

                    t1.setItems(key);
                    t1.setValue("None");

                    t2.setItems(key);
                    t2.setValue("None");

                    t3.setItems(key);
                    t3.setValue("None");

                    t4.setItems(key);
                    t4.setValue("None");

                    t5.setItems(key);
                    t5.setValue("None");

                    u1.setItems(key);
                    u1.setValue("None");

                    u2.setItems(key);
                    u2.setValue("None");

                    u3.setItems(key);
                    u3.setValue("None");

                    u4.setItems(key);
                    u4.setValue("None");

                    u5.setItems(key);
                    u5.setValue("None");

                    v1.setItems(key);
                    v1.setValue("None");

                    v2.setItems(key);
                    v2.setValue("None");

                    v3.setItems(key);
                    v3.setValue("None");

                    v4.setItems(key);
                    v4.setValue("None");

                    v5.setItems(key);
                    v5.setValue("None");

                    w1.setItems(key);
                    w1.setValue("None");

                    w2.setItems(key);
                    w2.setValue("None");

                    w3.setItems(key);
                    w3.setValue("None");

                    w4.setItems(key);
                    w4.setValue("None");

                    w5.setItems(key);
                    w5.setValue("None");

                    x1.setItems(key);
                    x1.setValue("None");

                    x2.setItems(key);
                    x2.setValue("None");

                    x3.setItems(key);
                    x3.setValue("None");

                    x4.setItems(key);
                    x4.setValue("None");

                    x5.setItems(key);
                    x5.setValue("None");

                    y1.setItems(key);
                    y1.setValue("None");

                    y2.setItems(key);
                    y2.setValue("None");

                    y3.setItems(key);
                    y3.setValue("None");

                    y4.setItems(key);
                    y4.setValue("None");

                    y5.setItems(key);
                    y5.setValue("None");

                    z1.setItems(key);
                    z1.setValue("None");

                    z2.setItems(key);
                    z2.setValue("None");

                    z3.setItems(key);
                    z3.setValue("None");

                    z4.setItems(key);
                    z4.setValue("None");

                    z5.setItems(key);
                    z5.setValue("None");

                }
                break;
            case "Player 6":
                id.setPlayers(6);
                File tmpDir6 = AppFiles.file("player6.json");
                boolean exists6 = tmpDir6.exists();
                System.out.println(exists6);
                if(exists6) {
                    gamefx su = new gamefx();
                    itemscom ad = new itemscom();
                    try{
                        itemscom  a = su.readJSON();

                        accelerometer.setItems(accelero);
                        accelerometer.setValue(a.getaccelerometer());

                        mousese.setValue(a.getmousese());
                        sensorse.setValue(a.getsensorse());

                        aup1.setItems(key);
                        aup1.setValue(a.getaup1());

                        aup2.setItems(key);
                        aup2.setValue(a.getaup2());

                        aup3.setItems(key);
                        aup3.setValue(a.getaup3());

                        aup4.setItems(key);
                        aup4.setValue(a.getaup4());

                        aup5.setItems(key);
                        aup5.setValue(a.getaup5());

                        adp1.setItems(key);
                        adp1.setValue(a.getadp1());

                        adp2.setItems(key);
                        adp2.setValue(a.getadp2());

                        adp3.setItems(key);
                        adp3.setValue(a.getadp3());

                        adp4.setItems(key);
                        adp4.setValue(a.getadp4());

                        adp5.setItems(key);
                        adp5.setValue(a.getadp5());

                        arp1.setItems(key);
                        arp1.setValue(a.getarp1());

                        arp2.setItems(key);
                        arp2.setValue(a.getarp2());

                        arp3.setItems(key);
                        arp3.setValue(a.getarp3());

                        arp4.setItems(key);
                        arp4.setValue(a.getarp4());

                        arp5.setItems(key);
                        arp5.setValue(a.getarp5());

                        alp1.setItems(key);
                        alp1.setValue(a.getalp1());

                        alp2.setItems(key);
                        alp2.setValue(a.getalp2());

                        alp3.setItems(key);
                        alp3.setValue(a.getalp3());

                        alp4.setItems(key);
                        alp4.setValue(a.getalp4());

                        alp5.setItems(key);
                        alp5.setValue(a.getalp5());

                        select1.setItems(key);
                        select1.setValue(a.getselect1());

                        select2.setItems(key);
                        select2.setValue(a.getselect2());

                        select3.setItems(key);
                        select3.setValue(a.getselect3());

                        select4.setItems(key);
                        select4.setValue(a.getselect4());

                        select5.setItems(key);
                        select5.setValue(a.getselect5());

                        start1.setItems(key);
                        start1.setValue(a.getstart1());

                        start2.setItems(key);
                        start2.setValue(a.getstart2());

                        start3.setItems(key);
                        start3.setValue(a.getstart3());

                        start4.setItems(key);
                        start4.setValue(a.getstart4());

                        start5.setItems(key);
                        start5.setValue(a.getstart5());

                        lu1.setItems(key);
                        lu1.setValue(a.getlsu1());

                        lu2.setItems(key);
                        lu2.setValue(a.getlsu2());

                        lu3.setItems(key);
                        lu3.setValue(a.getlsu3());

                        lu4.setItems(key);
                        lu4.setValue(a.getlsu4());

                        lu5.setItems(key);
                        lu5.setValue(a.getlsu5());

                        ld1.setItems(key);
                        ld1.setValue(a.getlsd1());

                        ld2.setItems(key);
                        ld2.setValue(a.getlsd2());

                        ld3.setItems(key);
                        ld3.setValue(a.getlsd3());

                        ld4.setItems(key);
                        ld4.setValue(a.getlsd4());

                        ld5.setItems(key);
                        ld5.setValue(a.getlsd5());

                        ll1.setItems(key);
                        ll1.setValue(a.getlsl1());

                        ll2.setItems(key);
                        ll2.setValue(a.getlsl2());

                        ll3.setItems(key);
                        ll3.setValue(a.getlsl3());

                        ll4.setItems(key);
                        ll4.setValue(a.getlsl4());

                        ll5.setItems(key);
                        ll5.setValue(a.getlsl5());

                        lr1.setItems(key);
                        lr1.setValue(a.getlsr1());

                        lr2.setItems(key);
                        lr2.setValue(a.getlsr2());

                        lr3.setItems(key);
                        lr3.setValue(a.getlsr3());

                        lr4.setItems(key);
                        lr4.setValue(a.getlsr4());

                        lr5.setItems(key);
                        lr5.setValue(a.getlsr5());

                        ru1.setItems(key);
                        ru1.setValue(a.getrsu1());

                        ru2.setItems(key);
                        ru2.setValue(a.getrsu2());

                        ru3.setItems(key);
                        ru3.setValue(a.getrsu3());

                        ru4.setItems(key);
                        ru4.setValue(a.getrsu4());

                        ru5.setItems(key);
                        ru5.setValue(a.getrsu5());

                        rd1.setItems(key);
                        rd1.setValue(a.getrsd1());

                        rd2.setItems(key);
                        rd2.setValue(a.getrsd2());

                        rd3.setItems(key);
                        rd3.setValue(a.getrsd3());

                        rd4.setItems(key);
                        rd4.setValue(a.getrsd4());

                        rd5.setItems(key);
                        rd5.setValue(a.getrsd5());

                        rl1.setItems(key);
                        rl1.setValue(a.getrsl1());

                        rl2.setItems(key);
                        rl2.setValue(a.getrsl2());


                        rl3.setItems(key);
                        rl3.setValue(a.getrsl3());


                        rl4.setItems(key);
                        rl4.setValue(a.getrsl4());


                        rl5.setItems(key);
                        rl5.setValue(a.getrsl5());

                        rr1.setItems(key);
                        rr1.setValue(a.getrsr1());

                        rr2.setItems(key);
                        rr2.setValue(a.getrsr2());

                        rr3.setItems(key);
                        rr3.setValue(a.getrsr3());

                        rr4.setItems(key);
                        rr4.setValue(a.getrsr4());

                        rr5.setItems(key);
                        rr5.setValue(a.getrsr5());

                        a1.setItems(key);
                        a1.setValue(a.geta1());

                        a2.setItems(key);
                        a2.setValue(a.geta2());

                        a3.setItems(key);
                        a3.setValue(a.geta3());

                        a4.setItems(key);
                        a4.setValue(a.geta4());

                        a5.setItems(key);
                        a5.setValue(a.geta5());

                        b1.setItems(key);
                        b1.setValue(a.getb1());

                        b2.setItems(key);
                        b2.setValue(a.getb2());

                        b3.setItems(key);
                        b3.setValue(a.getb3());

                        b4.setItems(key);
                        b4.setValue(a.getb4());

                        b5.setItems(key);
                        b5.setValue(a.getb5());

                        c1.setItems(key);
                        c1.setValue(a.getc1());

                        c2.setItems(key);
                        c2.setValue(a.getc2());

                        c3.setItems(key);
                        c3.setValue(a.getc3());

                        c4.setItems(key);
                        c4.setValue(a.getc4());

                        c5.setItems(key);
                        c5.setValue(a.getc5());

                        d1.setItems(key);
                        d1.setValue(a.getd1());

                        d2.setItems(key);
                        d2.setValue(a.getd2());

                        d3.setItems(key);
                        d3.setValue(a.getd3());

                        d4.setItems(key);
                        d4.setValue(a.getd4());

                        d5.setItems(key);
                        d5.setValue(a.getd5());

                        e1.setItems(key);
                        e1.setValue(a.gete1());

                        e2.setItems(key);
                        e2.setValue(a.gete2());

                        e3.setItems(key);
                        e3.setValue(a.gete3());

                        e4.setItems(key);
                        e4.setValue(a.gete4());

                        e5.setItems(key);
                        e5.setValue(a.gete5());

                        f1.setItems(key);
                        f1.setValue(a.getf1());

                        f2.setItems(key);
                        f2.setValue(a.getf2());

                        f3.setItems(key);
                        f3.setValue(a.getf3());

                        f4.setItems(key);
                        f4.setValue(a.getf4());

                        f5.setItems(key);
                        f5.setValue(a.getf5());

                        g1.setItems(key);
                        g1.setValue(a.getg1());

                        g2.setItems(key);
                        g2.setValue(a.getg2());

                        g3.setItems(key);
                        g3.setValue(a.getg3());

                        g4.setItems(key);
                        g4.setValue(a.getg4());

                        g5.setItems(key);
                        g5.setValue(a.getg5());

                        h1.setItems(key);
                        h1.setValue(a.geth1());

                        h2.setItems(key);
                        h2.setValue(a.geth2());

                        h3.setItems(key);
                        h3.setValue(a.geth3());

                        h4.setItems(key);
                        h4.setValue(a.geth4());

                        h5.setItems(key);
                        h5.setValue(a.geth5());

                        i1.setItems(key);
                        i1.setValue(a.geti1());

                        i2.setItems(key);
                        i2.setValue(a.geti2());

                        i3.setItems(key);
                        i3.setValue(a.geti3());

                        i4.setItems(key);
                        i4.setValue(a.geti4());

                        i5.setItems(key);
                        i5.setValue(a.geti5());

                        j1.setItems(key);
                        j1.setValue(a.getj1());

                        j2.setItems(key);
                        j2.setValue(a.getj2());

                        j3.setItems(key);
                        j3.setValue(a.getj3());

                        j4.setItems(key);
                        j4.setValue(a.getj4());

                        j5.setItems(key);
                        j5.setValue(a.getj5());

                        k1.setItems(key);
                        k1.setValue(a.getk1());

                        k2.setItems(key);
                        k2.setValue(a.getk2());

                        k3.setItems(key);
                        k3.setValue(a.getk3());

                        k4.setItems(key);
                        k4.setValue(a.getk4());

                        k5.setItems(key);
                        k5.setValue(a.getk5());

                        l1.setItems(key);
                        l1.setValue(a.getl1());


                        l2.setItems(key);
                        l2.setValue(a.getl2());

                        l3.setItems(key);
                        l3.setValue(a.getl3());

                        l4.setItems(key);
                        l4.setValue(a.getl4());

                        l5.setItems(key);
                        l5.setValue(a.getl5());

                        m1.setItems(key);
                        m1.setValue(a.getm1());

                        m2.setItems(key);
                        m2.setValue(a.getm2());

                        m3.setItems(key);
                        m3.setValue(a.getm3());

                        m4.setItems(key);
                        m4.setValue(a.getm4());

                        m5.setItems(key);
                        m5.setValue(a.getm5());

                        n1.setItems(key);
                        n1.setValue(a.getn1());

                        n2.setItems(key);
                        n2.setValue(a.getn2());

                        n3.setItems(key);
                        n3.setValue(a.getn3());

                        n4.setItems(key);
                        n4.setValue(a.getn4());

                        n5.setItems(key);
                        n5.setValue(a.getn5());

                        o1.setItems(key);
                        o1.setValue(a.geto1());

                        o2.setItems(key);
                        o2.setValue(a.geto2());

                        o3.setItems(key);
                        o3.setValue(a.geto3());

                        o4.setItems(key);
                        o4.setValue(a.geto4());

                        o5.setItems(key);
                        o5.setValue(a.geto5());

                        p1.setItems(key);
                        p1.setValue(a.getp1());

                        p2.setItems(key);
                        p2.setValue(a.getp2());

                        p3.setItems(key);
                        p3.setValue(a.getp3());

                        p4.setItems(key);
                        p4.setValue(a.getp4());

                        p5.setItems(key);
                        p5.setValue(a.getp5());

                        q1.setItems(key);
                        q1.setValue(a.getq1());

                        q2.setItems(key);
                        q2.setValue(a.getq2());

                        q3.setItems(key);
                        q3.setValue(a.getq3());

                        q4.setItems(key);
                        q4.setValue(a.getq4());

                        q5.setItems(key);
                        q5.setValue(a.getq5());

                        r1.setItems(key);
                        r1.setValue(a.getr1());

                        r2.setItems(key);
                        r2.setValue(a.getr2());

                        r3.setItems(key);
                        r3.setValue(a.getr3());

                        r4.setItems(key);
                        r4.setValue(a.getr4());

                        r5.setItems(key);
                        r5.setValue(a.getr5());

                        s1.setItems(key);
                        s1.setValue(a.gets1());

                        s2.setItems(key);
                        s2.setValue(a.gets2());

                        s3.setItems(key);
                        s3.setValue(a.gets3());

                        s4.setItems(key);
                        s4.setValue(a.gets4());

                        s5.setItems(key);
                        s5.setValue(a.gets5());

                        t1.setItems(key);
                        t1.setValue(a.gett1());

                        t2.setItems(key);
                        t2.setValue(a.gett2());

                        t3.setItems(key);
                        t3.setValue(a.gett3());

                        t4.setItems(key);
                        t4.setValue(a.gett4());

                        t5.setItems(key);
                        t5.setValue(a.gett5());

                        u1.setItems(key);
                        u1.setValue(a.getu1());

                        u2.setItems(key);
                        u2.setValue(a.getu2());

                        u3.setItems(key);
                        u3.setValue(a.getu3());

                        u4.setItems(key);
                        u4.setValue(a.getu4());

                        u5.setItems(key);
                        u5.setValue(a.getu5());

                        v1.setItems(key);
                        v1.setValue(a.getv1());

                        v2.setItems(key);
                        v2.setValue(a.getv2());

                        v3.setItems(key);
                        v3.setValue(a.getv3());

                        v4.setItems(key);
                        v4.setValue(a.getv4());

                        v5.setItems(key);
                        v5.setValue(a.getv5());

                        w1.setItems(key);
                        w1.setValue(a.getw1());

                        w2.setItems(key);
                        w2.setValue(a.getw2());

                        w3.setItems(key);
                        w3.setValue(a.getw3());

                        w4.setItems(key);
                        w4.setValue(a.getw4());

                        w5.setItems(key);
                        w5.setValue(a.getw5());

                        x1.setItems(key);
                        x1.setValue(a.getx1());

                        x2.setItems(key);
                        x2.setValue(a.getx2());

                        x3.setItems(key);
                        x3.setValue(a.getx3());

                        x4.setItems(key);
                        x4.setValue(a.getx4());

                        x5.setItems(key);
                        x5.setValue(a.getx5());

                        y1.setItems(key);
                        y1.setValue(a.gety1());

                        y2.setItems(key);
                        y2.setValue(a.gety2());

                        y3.setItems(key);
                        y3.setValue(a.gety3());

                        y4.setItems(key);
                        y4.setValue(a.gety4());

                        y5.setItems(key);
                        y5.setValue(a.gety5());

                        z1.setItems(key);
                        z1.setValue(a.getz1());

                        z2.setItems(key);
                        z2.setValue(a.getz2());

                        z3.setItems(key);
                        z3.setValue(a.getz3());

                        z4.setItems(key);
                        z4.setValue(a.getz4());

                        z5.setItems(key);
                        z5.setValue(a.getz5());

                    } catch (FileNotFoundException e) {
                        e.printStackTrace();
                    }

                }
                else {

                    accelerometer.setItems(accelero);
                    accelerometer.setValue("OFF");

                    mousese.setValue(1);
                    sensorse.setValue(1);

                    aup1.setItems(key);
                    aup1.setValue("None");

                    aup2.setItems(key);
                    aup2.setValue("None");

                    aup3.setItems(key);
                    aup3.setValue("None");

                    aup4.setItems(key);
                    aup4.setValue("None");

                    aup5.setItems(key);
                    aup5.setValue("None");

                    adp1.setItems(key);
                    adp1.setValue("None");

                    adp2.setItems(key);
                    adp2.setValue("None");

                    adp3.setItems(key);
                    adp3.setValue("None");

                    adp4.setItems(key);
                    adp4.setValue("None");

                    adp5.setItems(key);
                    adp5.setValue("None");

                    arp1.setItems(key);
                    arp1.setValue("None");

                    arp2.setItems(key);
                    arp2.setValue("None");

                    arp3.setItems(key);
                    arp3.setValue("None");

                    arp4.setItems(key);
                    arp4.setValue("None");

                    arp5.setItems(key);
                    arp5.setValue("None");

                    alp1.setItems(key);
                    alp1.setValue("None");

                    alp2.setItems(key);
                    alp2.setValue("None");

                    alp3.setItems(key);
                    alp3.setValue("None");

                    alp4.setItems(key);
                    alp4.setValue("None");

                    alp5.setItems(key);
                    alp5.setValue("None");


                    select1.setItems(key);
                    select1.setValue("None");

                    select2.setItems(key);
                    select2.setValue("None");

                    select3.setItems(key);
                    select3.setValue("None");

                    select4.setItems(key);
                    select4.setValue("None");

                    select5.setItems(key);
                    select5.setValue("None");

                    start1.setItems(key);
                    start1.setValue("None");

                    start2.setItems(key);
                    start2.setValue("None");

                    start3.setItems(key);
                    start3.setValue("None");

                    start4.setItems(key);
                    start4.setValue("None");

                    start5.setItems(key);
                    start5.setValue("None");

                    lu1.setItems(key);
                    lu1.setValue("None");

                    lu2.setItems(key);
                    lu2.setValue("None");

                    lu3.setItems(key);
                    lu3.setValue("None");

                    lu4.setItems(key);
                    lu4.setValue("None");

                    lu5.setItems(key);
                    lu5.setValue("None");

                    ld1.setItems(key);
                    ld1.setValue("None");

                    ld2.setItems(key);
                    ld2.setValue("None");

                    ld3.setItems(key);
                    ld3.setValue("None");

                    ld4.setItems(key);
                    ld4.setValue("None");

                    ld5.setItems(key);
                    ld5.setValue("None");

                    ll1.setItems(key);
                    ll1.setValue("None");

                    ll2.setItems(key);
                    ll2.setValue("None");

                    ll3.setItems(key);
                    ll3.setValue("None");

                    ll4.setItems(key);
                    ll4.setValue("None");

                    ll5.setItems(key);
                    ll5.setValue("None");

                    lr1.setItems(key);
                    lr1.setValue("None");

                    lr2.setItems(key);
                    lr2.setValue("None");

                    lr3.setItems(key);
                    lr3.setValue("None");

                    lr4.setItems(key);
                    lr4.setValue("None");

                    lr5.setItems(key);
                    lr5.setValue("None");

                    ru1.setItems(key);
                    ru1.setValue("None");

                    ru2.setItems(key);
                    ru2.setValue("None");

                    ru3.setItems(key);
                    ru3.setValue("None");

                    ru4.setItems(key);
                    ru4.setValue("None");

                    ru5.setItems(key);
                    ru5.setValue("None");

                    rd1.setItems(key);
                    rd1.setValue("None");

                    rd2.setItems(key);
                    rd2.setValue("None");

                    rd3.setItems(key);
                    rd3.setValue("None");

                    rd4.setItems(key);
                    rd4.setValue("None");

                    rd5.setItems(key);
                    rd5.setValue("None");

                    rl1.setItems(key);
                    rl1.setValue("None");

                    rl2.setItems(key);
                    rl2.setValue("None");


                    rl3.setItems(key);
                    rl3.setValue("None");


                    rl4.setItems(key);
                    rl4.setValue("None");


                    rl5.setItems(key);
                    rl5.setValue("None");

                    rr1.setItems(key);
                    rr1.setValue("None");

                    rr2.setItems(key);
                    rr2.setValue("None");

                    rr3.setItems(key);
                    rr3.setValue("None");

                    rr4.setItems(key);
                    rr4.setValue("None");

                    rr5.setItems(key);
                    rr5.setValue("None");

                    a1.setItems(key);
                    a1.setValue("None");

                    a2.setItems(key);
                    a2.setValue("None");

                    a3.setItems(key);
                    a3.setValue("None");

                    a4.setItems(key);
                    a4.setValue("None");

                    a5.setItems(key);
                    a5.setValue("None");

                    b1.setItems(key);
                    b1.setValue("None");

                    b2.setItems(key);
                    b2.setValue("None");

                    b3.setItems(key);
                    b3.setValue("None");

                    b4.setItems(key);
                    b4.setValue("None");

                    b5.setItems(key);
                    b5.setValue("None");

                    c1.setItems(key);
                    c1.setValue("None");

                    c2.setItems(key);
                    c2.setValue("None");

                    c3.setItems(key);
                    c3.setValue("None");

                    c4.setItems(key);
                    c4.setValue("None");

                    c5.setItems(key);
                    c5.setValue("None");

                    d1.setItems(key);
                    d1.setValue("None");

                    d2.setItems(key);
                    d2.setValue("None");

                    d3.setItems(key);
                    d3.setValue("None");

                    d4.setItems(key);
                    d4.setValue("None");

                    d5.setItems(key);
                    d5.setValue("None");

                    e1.setItems(key);
                    e1.setValue("None");

                    e2.setItems(key);
                    e2.setValue("None");

                    e3.setItems(key);
                    e3.setValue("None");

                    e4.setItems(key);
                    e4.setValue("None");

                    e5.setItems(key);
                    e5.setValue("None");

                    f1.setItems(key);
                    f1.setValue("None");

                    f2.setItems(key);
                    f2.setValue("None");

                    f3.setItems(key);
                    f3.setValue("None");

                    f4.setItems(key);
                    f4.setValue("None");

                    f5.setItems(key);
                    f5.setValue("None");

                    g1.setItems(key);
                    g1.setValue("None");

                    g2.setItems(key);
                    g2.setValue("None");

                    g3.setItems(key);
                    g3.setValue("None");

                    g4.setItems(key);
                    g4.setValue("None");

                    g5.setItems(key);
                    g5.setValue("None");

                    h1.setItems(key);
                    h1.setValue("None");

                    h2.setItems(key);
                    h2.setValue("None");

                    h3.setItems(key);
                    h3.setValue("None");

                    h4.setItems(key);
                    h4.setValue("None");

                    h5.setItems(key);
                    h5.setValue("None");

                    i1.setItems(key);
                    i1.setValue("None");

                    i2.setItems(key);
                    i2.setValue("None");

                    i3.setItems(key);
                    i3.setValue("None");

                    i4.setItems(key);
                    i4.setValue("None");

                    i5.setItems(key);
                    i5.setValue("None");

                    j1.setItems(key);
                    j1.setValue("None");

                    j2.setItems(key);
                    j2.setValue("None");

                    j3.setItems(key);
                    j3.setValue("None");

                    j4.setItems(key);
                    j4.setValue("None");

                    j5.setItems(key);
                    j5.setValue("None");

                    k1.setItems(key);
                    k1.setValue("None");

                    k2.setItems(key);
                    k2.setValue("None");

                    k3.setItems(key);
                    k3.setValue("None");

                    k4.setItems(key);
                    k4.setValue("None");

                    k5.setItems(key);
                    k5.setValue("None");

                    l1.setItems(key);
                    l1.setValue("None");


                    l2.setItems(key);
                    l2.setValue("None");

                    l3.setItems(key);
                    l3.setValue("None");

                    l4.setItems(key);
                    l4.setValue("None");

                    l5.setItems(key);
                    l5.setValue("None");

                    m1.setItems(key);
                    m1.setValue("None");

                    m2.setItems(key);
                    m2.setValue("None");

                    m3.setItems(key);
                    m3.setValue("None");

                    m4.setItems(key);
                    m4.setValue("None");

                    m5.setItems(key);
                    m5.setValue("None");

                    n1.setItems(key);
                    n1.setValue("None");

                    n2.setItems(key);
                    n2.setValue("None");

                    n3.setItems(key);
                    n3.setValue("None");

                    n4.setItems(key);
                    n4.setValue("None");

                    n5.setItems(key);
                    n5.setValue("None");

                    o1.setItems(key);
                    o1.setValue("None");

                    o2.setItems(key);
                    o2.setValue("None");

                    o3.setItems(key);
                    o3.setValue("None");

                    o4.setItems(key);
                    o4.setValue("None");

                    o5.setItems(key);
                    o5.setValue("None");

                    p1.setItems(key);
                    p1.setValue("None");

                    p2.setItems(key);
                    p2.setValue("None");

                    p3.setItems(key);
                    p3.setValue("None");

                    p4.setItems(key);
                    p4.setValue("None");

                    p5.setItems(key);
                    p5.setValue("None");

                    q1.setItems(key);
                    q1.setValue("None");

                    q2.setItems(key);
                    q2.setValue("None");

                    q3.setItems(key);
                    q3.setValue("None");

                    q4.setItems(key);
                    q4.setValue("None");

                    q5.setItems(key);
                    q5.setValue("None");

                    r1.setItems(key);
                    r1.setValue("None");

                    r2.setItems(key);
                    r2.setValue("None");

                    r3.setItems(key);
                    r3.setValue("None");

                    r4.setItems(key);
                    r4.setValue("None");

                    r5.setItems(key);
                    r5.setValue("None");

                    s1.setItems(key);
                    s1.setValue("None");

                    s2.setItems(key);
                    s2.setValue("None");

                    s3.setItems(key);
                    s3.setValue("None");

                    s4.setItems(key);
                    s4.setValue("None");

                    s5.setItems(key);
                    s5.setValue("None");

                    t1.setItems(key);
                    t1.setValue("None");

                    t2.setItems(key);
                    t2.setValue("None");

                    t3.setItems(key);
                    t3.setValue("None");

                    t4.setItems(key);
                    t4.setValue("None");

                    t5.setItems(key);
                    t5.setValue("None");

                    u1.setItems(key);
                    u1.setValue("None");

                    u2.setItems(key);
                    u2.setValue("None");

                    u3.setItems(key);
                    u3.setValue("None");

                    u4.setItems(key);
                    u4.setValue("None");

                    u5.setItems(key);
                    u5.setValue("None");

                    v1.setItems(key);
                    v1.setValue("None");

                    v2.setItems(key);
                    v2.setValue("None");

                    v3.setItems(key);
                    v3.setValue("None");

                    v4.setItems(key);
                    v4.setValue("None");

                    v5.setItems(key);
                    v5.setValue("None");

                    w1.setItems(key);
                    w1.setValue("None");

                    w2.setItems(key);
                    w2.setValue("None");

                    w3.setItems(key);
                    w3.setValue("None");

                    w4.setItems(key);
                    w4.setValue("None");

                    w5.setItems(key);
                    w5.setValue("None");

                    x1.setItems(key);
                    x1.setValue("None");

                    x2.setItems(key);
                    x2.setValue("None");

                    x3.setItems(key);
                    x3.setValue("None");

                    x4.setItems(key);
                    x4.setValue("None");

                    x5.setItems(key);
                    x5.setValue("None");

                    y1.setItems(key);
                    y1.setValue("None");

                    y2.setItems(key);
                    y2.setValue("None");

                    y3.setItems(key);
                    y3.setValue("None");

                    y4.setItems(key);
                    y4.setValue("None");

                    y5.setItems(key);
                    y5.setValue("None");

                    z1.setItems(key);
                    z1.setValue("None");

                    z2.setItems(key);
                    z2.setValue("None");

                    z3.setItems(key);
                    z3.setValue("None");

                    z4.setItems(key);
                    z4.setValue("None");

                    z5.setItems(key);
                    z5.setValue("None");

                }
                break;
        }
    }


    public void writeJSON(itemscom student) throws IOException {
        GsonBuilder builder = new GsonBuilder();
        Gson gson = builder.create();
        player aB=new player();

        int n = aB.getPlayers();
        if (n < 1 || n > 6) {
            n = 1;
        }
        try (FileWriter writer = new FileWriter(AppFiles.file("player" + n + ".json"))) {
            writer.write(gson.toJson(student));
        }
    }

    public itemscom readJSON() throws FileNotFoundException {

        GsonBuilder builder = new GsonBuilder();
        Gson gson = builder.create();
        player aB=new player();

        int n = aB.getPlayers();
        if (n < 1 || n > 6) {
            n = 1;
        }
        try (BufferedReader bufferedReader = new BufferedReader(
                new FileReader(AppFiles.file("player" + n + ".json")))) {
            return gson.fromJson(bufferedReader, itemscom.class);
        } catch (FileNotFoundException e) {
            throw e;
        } catch (IOException e) {
            throw new FileNotFoundException(e.getMessage());
        }

    }

    public void savebtn(ActionEvent event) {

        String s = players.getSelectionModel().getSelectedItem().toString();
        playerinfo aB=new playerinfo();
        switch (s){

            case "Player 1":
                aB.setPlayers(1);
                break;
            case "Player 2":
                aB.setPlayers(2);
                break;
            case "Player 3":
                aB.setPlayers(3);
                break;
            case "Player 4":
                aB.setPlayers(4);
                break;
            case "Player 5":
                aB.setPlayers(5);
                break;
            case "Player 6":
                aB.setPlayers(6);

        }

        double sensorse1 = sensorse.getValue();
        double mousese1 = mousese.getValue();
        String accelerometer1 = accelerometer.getSelectionModel().getSelectedItem().toString();
        String aup11 = aup1.getSelectionModel().getSelectedItem().toString();
        String aup12 = aup2.getSelectionModel().getSelectedItem().toString();
        String aup13 = aup3.getSelectionModel().getSelectedItem().toString();
        String aup14 = aup4.getSelectionModel().getSelectedItem().toString();
        String aup15 = aup5.getSelectionModel().getSelectedItem().toString();
        String adp11 = adp1.getSelectionModel().getSelectedItem().toString();
        String adp12 = adp2.getSelectionModel().getSelectedItem().toString();
        String adp13 = adp3.getSelectionModel().getSelectedItem().toString();
        String adp14 = adp4.getSelectionModel().getSelectedItem().toString();
        String adp15 = adp5.getSelectionModel().getSelectedItem().toString();
        String arp11 = arp1.getSelectionModel().getSelectedItem().toString();
        String arp12 = arp2.getSelectionModel().getSelectedItem().toString();
        String arp13 = arp3.getSelectionModel().getSelectedItem().toString();
        String arp14 = arp4.getSelectionModel().getSelectedItem().toString();
        String arp15 = arp5.getSelectionModel().getSelectedItem().toString();
        String alp11 = alp1.getSelectionModel().getSelectedItem().toString();
        String alp12 = alp2.getSelectionModel().getSelectedItem().toString();
        String alp13 = alp3.getSelectionModel().getSelectedItem().toString();
        String alp14 = alp4.getSelectionModel().getSelectedItem().toString();
        String alp15 = alp5.getSelectionModel().getSelectedItem().toString();
        String a22 = a2.getSelectionModel().getSelectedItem().toString();
        String a33 = a3.getSelectionModel().getSelectedItem().toString();
        String a44 = a4.getSelectionModel().getSelectedItem().toString();
        String a55 = a5.getSelectionModel().getSelectedItem().toString();
        String b11 = b1.getSelectionModel().getSelectedItem().toString();
        String b22 = b2.getSelectionModel().getSelectedItem().toString();
        String b33 = b3.getSelectionModel().getSelectedItem().toString();
        String b44 = b4.getSelectionModel().getSelectedItem().toString();
        String b55 = b5.getSelectionModel().getSelectedItem().toString();
        String c11 = c1.getSelectionModel().getSelectedItem().toString();
        String c22 = c2.getSelectionModel().getSelectedItem().toString();
        String c33 = c3.getSelectionModel().getSelectedItem().toString();
        String c44 = c4.getSelectionModel().getSelectedItem().toString();
        String c55 = c5.getSelectionModel().getSelectedItem().toString();
        String d11 = d1.getSelectionModel().getSelectedItem().toString();
        String d22 = d2.getSelectionModel().getSelectedItem().toString();
        String d33 = d3.getSelectionModel().getSelectedItem().toString();
        String d44 = d4.getSelectionModel().getSelectedItem().toString();
        String d55 = d5.getSelectionModel().getSelectedItem().toString();
        String e11 = e1.getSelectionModel().getSelectedItem().toString();
        String e22 = e2.getSelectionModel().getSelectedItem().toString();
        String e33 = e3.getSelectionModel().getSelectedItem().toString();
        String e44 = e4.getSelectionModel().getSelectedItem().toString();
        String e55 = e5.getSelectionModel().getSelectedItem().toString();
        String f11 = f1.getSelectionModel().getSelectedItem().toString();
        String f22 = f2.getSelectionModel().getSelectedItem().toString();
        String f33 = f3.getSelectionModel().getSelectedItem().toString();
        String f44 = f4.getSelectionModel().getSelectedItem().toString();
        String f55 = f5.getSelectionModel().getSelectedItem().toString();
        String g11 = g1.getSelectionModel().getSelectedItem().toString();
        String g22 = g2.getSelectionModel().getSelectedItem().toString();
        String g33 = g3.getSelectionModel().getSelectedItem().toString();
        String g44 = g4.getSelectionModel().getSelectedItem().toString();
        String g55 = g5.getSelectionModel().getSelectedItem().toString();
        String h11 = h1.getSelectionModel().getSelectedItem().toString();
        String h22 = h2.getSelectionModel().getSelectedItem().toString();
        String h33 = h3.getSelectionModel().getSelectedItem().toString();
        String h44 = h4.getSelectionModel().getSelectedItem().toString();
        String h55 = h5.getSelectionModel().getSelectedItem().toString();
        String i11 = i1.getSelectionModel().getSelectedItem().toString();
        String i22 = i2.getSelectionModel().getSelectedItem().toString();
        String i33 = i3.getSelectionModel().getSelectedItem().toString();
        String i44 = i4.getSelectionModel().getSelectedItem().toString();
        String i55 = i5.getSelectionModel().getSelectedItem().toString();
        String j11 = j1.getSelectionModel().getSelectedItem().toString();
        String j22 = j2.getSelectionModel().getSelectedItem().toString();
        String j33 = j3.getSelectionModel().getSelectedItem().toString();
        String j44 = j4.getSelectionModel().getSelectedItem().toString();
        String j55 = j5.getSelectionModel().getSelectedItem().toString();
        String k11 = k1.getSelectionModel().getSelectedItem().toString();
        String k22 = k2.getSelectionModel().getSelectedItem().toString();
        String k33 = k3.getSelectionModel().getSelectedItem().toString();
        String k44 = k4.getSelectionModel().getSelectedItem().toString();
        String k55 = k5.getSelectionModel().getSelectedItem().toString();
        String l11 = l1.getSelectionModel().getSelectedItem().toString();
        String l22 = l2.getSelectionModel().getSelectedItem().toString();
        String l33 = l3.getSelectionModel().getSelectedItem().toString();
        String l44 = l4.getSelectionModel().getSelectedItem().toString();
        String l55 = l5.getSelectionModel().getSelectedItem().toString();
        String m11 = m1.getSelectionModel().getSelectedItem().toString();
        String m22 = m2.getSelectionModel().getSelectedItem().toString();
        String m33 = m3.getSelectionModel().getSelectedItem().toString();
        String m44 = m4.getSelectionModel().getSelectedItem().toString();
        String m55 = m5.getSelectionModel().getSelectedItem().toString();
        String n11 = n1.getSelectionModel().getSelectedItem().toString();
        String n22 = n2.getSelectionModel().getSelectedItem().toString();
        String n33 = n3.getSelectionModel().getSelectedItem().toString();
        String n44 = n4.getSelectionModel().getSelectedItem().toString();
        String n55 = n5.getSelectionModel().getSelectedItem().toString();
        String o11 = o1.getSelectionModel().getSelectedItem().toString();
        String o22 = o2.getSelectionModel().getSelectedItem().toString();
        String o33 = o3.getSelectionModel().getSelectedItem().toString();
        String o44 = o4.getSelectionModel().getSelectedItem().toString();
        String o55 = o5.getSelectionModel().getSelectedItem().toString();
        String p11 = p1.getSelectionModel().getSelectedItem().toString();
        String p22 = p2.getSelectionModel().getSelectedItem().toString();
        String p33 = p3.getSelectionModel().getSelectedItem().toString();
        String p44 = p4.getSelectionModel().getSelectedItem().toString();
        String p55 = p5.getSelectionModel().getSelectedItem().toString();
        String q11 = q1.getSelectionModel().getSelectedItem().toString();
        String q22 = q2.getSelectionModel().getSelectedItem().toString();
        String q33 = q3.getSelectionModel().getSelectedItem().toString();
        String q44 = q4.getSelectionModel().getSelectedItem().toString();
        String q55 = q5.getSelectionModel().getSelectedItem().toString();
        String r11 = r1.getSelectionModel().getSelectedItem().toString();
        String r22 = r2.getSelectionModel().getSelectedItem().toString();
        String r33 = r3.getSelectionModel().getSelectedItem().toString();
        String r44 = r4.getSelectionModel().getSelectedItem().toString();
        String r55 = r5.getSelectionModel().getSelectedItem().toString();
        String s11 = s1.getSelectionModel().getSelectedItem().toString();
        String s22 = s2.getSelectionModel().getSelectedItem().toString();
        String s33 = s3.getSelectionModel().getSelectedItem().toString();
        String s44 = s4.getSelectionModel().getSelectedItem().toString();
        String s55 = s5.getSelectionModel().getSelectedItem().toString();
        String t11 = t1.getSelectionModel().getSelectedItem().toString();
        String t22 = t2.getSelectionModel().getSelectedItem().toString();
        String t33 = t3.getSelectionModel().getSelectedItem().toString();
        String t44 = t4.getSelectionModel().getSelectedItem().toString();
        String t55 = t5.getSelectionModel().getSelectedItem().toString();
        String u11 = u1.getSelectionModel().getSelectedItem().toString();
        String u22 = u2.getSelectionModel().getSelectedItem().toString();
        String u33 = u3.getSelectionModel().getSelectedItem().toString();
        String u44 = u4.getSelectionModel().getSelectedItem().toString();
        String u55 = u5.getSelectionModel().getSelectedItem().toString();
        String v11 = v1.getSelectionModel().getSelectedItem().toString();
        String v22 = v2.getSelectionModel().getSelectedItem().toString();
        String v33 = v3.getSelectionModel().getSelectedItem().toString();
        String v44 = v4.getSelectionModel().getSelectedItem().toString();
        String v55 = v5.getSelectionModel().getSelectedItem().toString();
        String w11 = w1.getSelectionModel().getSelectedItem().toString();
        String w22 = w2.getSelectionModel().getSelectedItem().toString();
        String w33 = w3.getSelectionModel().getSelectedItem().toString();
        String w44 = w4.getSelectionModel().getSelectedItem().toString();
        String w55 = w5.getSelectionModel().getSelectedItem().toString();
        String x11 = x1.getSelectionModel().getSelectedItem().toString();
        String x22 = x2.getSelectionModel().getSelectedItem().toString();
        String x33 = x3.getSelectionModel().getSelectedItem().toString();
        String x44 = x4.getSelectionModel().getSelectedItem().toString();
        String x55 = x5.getSelectionModel().getSelectedItem().toString();
        String y11 = y1.getSelectionModel().getSelectedItem().toString();
        String y22 = y2.getSelectionModel().getSelectedItem().toString();
        String y33 = y3.getSelectionModel().getSelectedItem().toString();
        String y44 = y4.getSelectionModel().getSelectedItem().toString();
        String y55 = y5.getSelectionModel().getSelectedItem().toString();
        String z11 = z1.getSelectionModel().getSelectedItem().toString();
        String z22 = z2.getSelectionModel().getSelectedItem().toString();
        String z33 = z3.getSelectionModel().getSelectedItem().toString();
        String z44 = z4.getSelectionModel().getSelectedItem().toString();
        String z55 = z5.getSelectionModel().getSelectedItem().toString();
        String a11 = a1.getSelectionModel().getSelectedItem().toString();
        String rr55 = rr5.getSelectionModel().getSelectedItem().toString();
        String rr44 = rr4.getSelectionModel().getSelectedItem().toString();
        String rr33 = rr3.getSelectionModel().getSelectedItem().toString();
        String rr22 = rr2.getSelectionModel().getSelectedItem().toString();
        String rr11 = rr1.getSelectionModel().getSelectedItem().toString();
        String rl55 = rl5.getSelectionModel().getSelectedItem().toString();
        String rl44 = rl4.getSelectionModel().getSelectedItem().toString();
        String rl33 = rl3.getSelectionModel().getSelectedItem().toString();
        String rl22 = rl2.getSelectionModel().getSelectedItem().toString();
        String rl11 = rl1.getSelectionModel().getSelectedItem().toString();
        String rd55 = rd5.getSelectionModel().getSelectedItem().toString();
        String rd44 = rd4.getSelectionModel().getSelectedItem().toString();
        String rd33 = rd3.getSelectionModel().getSelectedItem().toString();
        String rd22 = rd2.getSelectionModel().getSelectedItem().toString();
        String rd11 = rd1.getSelectionModel().getSelectedItem().toString();
        String ru55 = ru5.getSelectionModel().getSelectedItem().toString();
        String ru44 = ru4.getSelectionModel().getSelectedItem().toString();
        String ru33 = ru3.getSelectionModel().getSelectedItem().toString();
        String ru22 = ru2.getSelectionModel().getSelectedItem().toString();
        String ru11 = ru1.getSelectionModel().getSelectedItem().toString();
        String lr55 = lr5.getSelectionModel().getSelectedItem().toString();
        String lr44 = lr4.getSelectionModel().getSelectedItem().toString();
        String lr33 = lr3.getSelectionModel().getSelectedItem().toString();
        String lr22 = lr2.getSelectionModel().getSelectedItem().toString();
        String lr11 = lr1.getSelectionModel().getSelectedItem().toString();
        String ll55 = ll5.getSelectionModel().getSelectedItem().toString();
        String ll44 = ll4.getSelectionModel().getSelectedItem().toString();
        String ll33 = ll3.getSelectionModel().getSelectedItem().toString();
        String ll22 = ll2.getSelectionModel().getSelectedItem().toString();
        String ll11 = ll1.getSelectionModel().getSelectedItem().toString();
        String ld55 = ld5.getSelectionModel().getSelectedItem().toString();
        String ld44 = ld4.getSelectionModel().getSelectedItem().toString();
        String ld33 = ld3.getSelectionModel().getSelectedItem().toString();
        String ld22 = ld2.getSelectionModel().getSelectedItem().toString();
        String ld11 = ld1.getSelectionModel().getSelectedItem().toString();
        String lu55 = lu5.getSelectionModel().getSelectedItem().toString();
        String lu44 = lu4.getSelectionModel().getSelectedItem().toString();
        String lu33 = lu3.getSelectionModel().getSelectedItem().toString();
        String lu22 = lu2.getSelectionModel().getSelectedItem().toString();
        String lu11 = lu1.getSelectionModel().getSelectedItem().toString();
        String st55 = start5.getSelectionModel().getSelectedItem().toString();
        String st44 = start4.getSelectionModel().getSelectedItem().toString();
        String st33 = start3.getSelectionModel().getSelectedItem().toString();
        String st22 = start2.getSelectionModel().getSelectedItem().toString();
        String st11 = start1.getSelectionModel().getSelectedItem().toString();
        String se55 = select5.getSelectionModel().getSelectedItem().toString();
        String se44 = select4.getSelectionModel().getSelectedItem().toString();
        String se33 = select3.getSelectionModel().getSelectedItem().toString();
        String se22 = select2.getSelectionModel().getSelectedItem().toString();
        String se11 = select1.getSelectionModel().getSelectedItem().toString();

        gamefx tester = new gamefx();
        try {
            itemscom student = new itemscom();
            student.setsensorse(sensorse1);
            student.setmousese(mousese1);
            student.setaccelerometer(accelerometer1);
            student.setaup1(aup11);
            student.setaup2(aup12);
            student.setaup3(aup13);
            student.setaup4(aup14);
            student.setaup5(aup15);
            student.setadp1(adp11);
            student.setadp2(adp12);
            student.setadp3(adp13);
            student.setadp4(adp14);
            student.setadp5(adp15);
            student.setarp1(arp11);
            student.setarp2(arp12);
            student.setarp3(arp13);
            student.setarp4(arp14);
            student.setarp5(arp15);
            student.setalp1(alp11);
            student.setalp2(alp12);
            student.setalp3(alp13);
            student.setalp4(alp14);
            student.setalp5(alp15);
            student.seta2(a22);
            student.seta3(a33);
            student.seta4(a44);
            student.seta5(a55);
            student.setb1(b11);
            student.setb2(b22);
            student.setb3(b33);
            student.setb4(b44);
            student.setb5(b55);
            student.setc1(c11);
            student.setc2(c22);
            student.setc3(c33);
            student.setc4(c44);
            student.setc5(c55);
            student.setd1(d11);
            student.setd2(d22);
            student.setd3(d33);
            student.setd4(d44);
            student.setd5(d55);
            student.sete1(e11);
            student.sete2(e22);
            student.sete3(e33);
            student.sete4(e44);
            student.sete5(e55);
            student.setf1(f11);
            student.setf2(f22);
            student.setf3(f33);
            student.setf4(f44);
            student.setf5(f55);
            student.setg1(g11);
            student.setg2(g22);
            student.setg3(g33);
            student.setg4(g44);
            student.setg5(g55);
            student.seth1(h11);
            student.seth2(h22);
            student.seth3(h33);
            student.seth4(h44);
            student.seth5(h55);
            student.seti1(i11);
            student.seti2(i22);
            student.seti3(i33);
            student.seti4(i44);
            student.seti5(i55);
            student.setj1(j11);
            student.setj2(j22);
            student.setj3(j33);
            student.setj4(j44);
            student.setj5(j55);
            student.setk1(k11);
            student.setk2(k22);
            student.setk3(k33);
            student.setk4(k44);
            student.setk5(k55);
            student.setl1(l11);
            student.setl2(l22);
            student.setl3(l33);
            student.setl4(l44);
            student.setl5(l55);
            student.setm1(m11);
            student.setm2(m22);
            student.setm3(m33);
            student.setm4(m44);
            student.setm5(m55);
            student.setn1(n11);
            student.setn2(n22);
            student.setn3(n33);
            student.setn4(n44);
            student.setn5(n55);
            student.seto1(o11);
            student.seto2(o22);
            student.seto3(o33);
            student.seto4(o44);
            student.seto5(o55);
            student.setp1(p11);
            student.setp2(p22);
            student.setp3(p33);
            student.setp4(p44);
            student.setp5(p55);
            student.setq1(q11);
            student.setq2(q22);
            student.setq3(q33);
            student.setq4(q44);
            student.setq5(q55);
            student.setr1(r11);
            student.setr2(r22);
            student.setr3(r33);
            student.setr4(r44);
            student.setr5(r55);
            student.sets1(s11);
            student.sets2(s22);
            student.sets3(s33);
            student.sets4(s44);
            student.sets5(s55);
            student.sett1(t11);
            student.sett2(t22);
            student.sett3(t33);
            student.sett4(t44);
            student.sett5(t55);
            student.setu1(u11);
            student.setu2(u22);
            student.setu3(u33);
            student.setu4(u44);
            student.setu5(u55);
            student.setv1(v11);
            student.setv2(v22);
            student.setv3(v33);
            student.setv4(v44);
            student.setv5(v55);
            student.setw1(w11);
            student.setw2(w22);
            student.setw3(w33);
            student.setw4(w44);
            student.setw5(w55);
            student.setx1(x11);
            student.setx2(x22);
            student.setx3(x33);
            student.setx4(x44);
            student.setx5(x55);
            student.sety1(y11);
            student.sety2(y22);
            student.sety3(y33);
            student.sety4(y44);
            student.sety5(y55);
            student.setz1(z11);
            student.setz2(z22);
            student.setz3(z33);
            student.setz4(z44);
            student.setz5(z55);
            student.seta1(a11);
            student.setrsr5(rr55);
            student.setrsr4(rr44);
            student.setrsr3(rr33);
            student.setrsr2(rr22);
            student.setrsr1(rr11);
            student.setrsl5(rl55);
            student.setrsl4(rl44);
            student.setrsl3(rl33);
            student.setrsl2(rl22);
            student.setrsl1(rl11);
            student.setrsd5(rd55);
            student.setrsd4(rd44);
            student.setrsd3(rd33);
            student.setrsd2(rd22);
            student.setrsd1(rd11);
            student.setrsu5(ru55);
            student.setrsu4(ru44);
            student.setrsu3(ru33);
            student.setrsu2(ru22);
            student.setrsu1(ru11);
            student.setlsr5(lr55);
            student.setlsr4(lr44);
            student.setlsr3(lr33);
            student.setlsr2(lr22);
            student.setlsr1(lr11);
            student.setlsl5(ll55);
            student.setlsl4(ll44);
            student.setlsl3(ll33);
            student.setlsl2(ll22);
            student.setlsl1(ll11);
            student.setlsd5(ld55);
            student.setlsd4(ld44);
            student.setlsd3(ld33);
            student.setlsd2(ld22);
            student.setlsd1(ld11);
            student.setlsu5(lu55);
            student.setlsu4(lu44);
            student.setlsu3(lu33);
            student.setlsu2(lu22);
            student.setlsu1(lu11);
            student.setstart5(st55);
            student.setstart4(st44);
            student.setstart3(st33);
            student.setstart2(st22);
            student.setstart1(st11);
            student.setselect5(se55);
            student.setselect4(se44);
            student.setselect3(se33);
            student.setselect2(se22);
            student.setselect1(se11);
            tester.writeJSON(student);
        } catch (FileNotFoundException e) {
            e.printStackTrace();
        } catch (IOException e) {
            e.printStackTrace();
        }

    }

    public void info(ActionEvent event) throws IOException, URISyntaxException {

        Stage stage=null;

        multinfo fg=new  multinfo();
        fg.start(stage);

    }
}