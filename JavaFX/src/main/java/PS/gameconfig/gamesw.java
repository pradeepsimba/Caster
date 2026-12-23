package PS.gameconfig;

import javax.swing.*;
import java.awt.*;
import java.awt.event.InputEvent;

public class gamesw {

    Robot robot;
    public gamesw() {
        try {
            robot = new Robot();

        }
        catch(Exception e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(null, "please restart");
        }
    }

     public void games(String a){
        switch (a){
            case "backspacep":
                robot.keyPress(8);
                break;
            case  "backspacer":
                robot.keyRelease(8);
                break;
            case "tabp":
                robot.keyPress(9);
                break;
            case  "tabr":
                robot.keyRelease(9);
                break;
            case  "enterp":
                robot.keyPress(13);
                break;
            case "enterr":
                robot.keyRelease(13);
                break;
            case  "shiftp":
                robot.keyPress(16);
                break;
            case "shiftr":
                robot.keyRelease(16);
                break;
            case  "ctrlp":
                robot.keyPress(17);
                break;
            case  "ctrlr":
                robot.keyRelease(17);
               break;
            case  "altp":
                robot.keyPress(18);
                break;
            case  "altr":
                robot.keyRelease(18);
                break;
            case  "pausebreakp":
                robot.keyPress(19);
                break;
            case  "pausebreakr":
                robot.keyRelease(19);
                break;
            case  "capslockp":
                robot.keyPress(20);
                break;
            case  "capslockr":
                robot.keyRelease(20);
                break;
            case  "escapep":
                robot.keyPress(27);
                break;
            case  "escaper":
                robot.keyRelease(27);
                break;
            case  "pageupp":
                robot.keyPress(33);
                break;
            case  "pageupr":
                robot.keyRelease(33);
                break;
            case  "pagedownp":
                robot.keyPress(34);
                break;
            case  "pagedownr":
                robot.keyRelease(34);
                break;
            case  "endp":
                robot.keyPress(35);
                break;
            case  "endr":
                robot.keyRelease(35);
                break;
            case  "homep":
                robot.keyPress(36);
                break;
            case  "homer":
                robot.keyRelease(36);
                break;
            case  "leftarrowp":
                robot.keyPress(37);
                break;
            case  "leftarrowr":
                robot.keyRelease(37);
                break;
            case  "uparrowp":
                robot.keyPress(38);
                break;
            case  "uparrowr":
                robot.keyRelease(38);
                break;
            case "rightarrowp":
                robot.keyPress(39);
                break;
            case  "rightarrowr":
                robot.keyRelease(39);
                break;
            case  "downarrowp":
                robot.keyPress(40);
                break;
            case  "downarrowr":
                robot.keyRelease(40);
                break;
            case  "insertp":
                robot.keyPress(45);
                break;
            case  "insertr":
                robot.keyRelease(45);
                break;
            case  "deletep":
                robot.keyPress(46);
                break;
            case  "deleter":
                robot.keyRelease(46);
                break;
            case  "zerop":
                robot.keyPress(48);
                break;
            case  "zeror":
                robot.keyRelease(48);
                break;
            case  "onep":
                robot.keyPress(49);
                break;
            case  "oner":
                robot.keyRelease(49);
                break;
            case  "twop":
                robot.keyPress(50);
                break;
            case  "twor":
                robot.keyRelease(50);
                break;
            case  "threep":
                robot.keyPress(51);
                break;
            case  "threer":
                robot.keyRelease(51);
                break;
            case  "fourp":
                robot.keyPress(52);
                break;
            case  "fourr":
                robot.keyRelease(52);
                break;
            case  "fivep":
                robot.keyPress(53);
                break;
            case  "fiver":
                robot.keyRelease(53);
                break;
            case  "sixp":
                robot.keyPress(54);
                break;
            case  "sixr":
                robot.keyRelease(54);
                break;
            case "sevenp":
                robot.keyPress(55);
                break;
            case  "sevenr":
                robot.keyRelease(55);
                break;
            case  "eightp":
                robot.keyPress(56);
                break;
            case  "eightr":
                robot.keyRelease(56);
                break;
            case  "ninep":
                robot.keyPress(57);
                 break;
            case  "niner":
                robot.keyRelease(57);
                break;
            case  "lap":
                robot.keyPress(65);
                break;
            case  "lar":
                robot.keyRelease(65);
                break;
            case  "lbp":
                robot.keyPress(66);
                break;
            case  "lbr":
                robot.keyRelease(66);
                break;
            case  "lcp":
                robot.keyPress(67);
                break;
            case  "lcr":
                robot.keyRelease(67);
                break;
            case  "ldp":
                robot.keyPress(68);
                break;
            case  "ldr":
                robot.keyRelease(68);
                break;
            case  "lep":
                robot.keyPress(69);
                break;
            case  "ler":
                robot.keyRelease(69);
                break;
            case  "lfp":
                robot.keyPress(70);
                break;
            case  "lfr":
                robot.keyRelease(70);
                break;
            case  "lgp":
                robot.keyPress(71);
                break;
            case  "lgr":
                robot.keyRelease(71);
                break;
            case  "lhp":
                robot.keyPress(72);
                break;
            case "lhr":
                robot.keyRelease(72);
                break;
            case  "lip":
                robot.keyPress(73);
                break;
            case  "lir":
                robot.keyRelease(73);
                break;
            case  "ljp":
                robot.keyPress(74);
                break;
            case  "ljr":
                robot.keyRelease(74);
                break;
            case  "lkp":
                robot.keyPress(75);
                break;
            case  "lkr":
                robot.keyRelease(75);
                break;
            case  "llp":
                robot.keyPress(76);
                break;
            case  "llr":
                robot.keyRelease(76);
                break;
            case  "lmp":
                robot.keyPress(77);
                break;
            case  "lmr":
                robot.keyRelease(77);
                break;
            case  "lnp":
                robot.keyPress(78);
                break;
            case  "lnr":
                robot.keyRelease(78);
                break;
            case  "lop":
                robot.keyPress(79);
                break;
            case  "lor":
                robot.keyRelease(79);
                break;
            case  "lpp":
                robot.keyPress(80);
                break;
            case  "lpr":
                robot.keyRelease(80);
                break;
            case  "lqp":
                robot.keyPress(81);
                break;
            case  "lqr":
                robot.keyRelease(81);
                break;
            case  "lrp":
                robot.keyPress(82);
                break;
            case  "lrr":
                robot.keyRelease(82);
                break;
            case  "lsp":
                robot.keyPress(83);
                break;
            case  "lsr":
                robot.keyRelease(83);
                break;
            case  "ltp":
                robot.keyPress(84);
                break;
            case  "ltr":
                robot.keyRelease(84);
                break;
            case "lup":
                robot.keyPress(85);
                break;
            case  "lur":
                robot.keyRelease(85);
                break;
            case  "lvp":
                robot.keyPress(86);
                break;
            case  "lvr":
                robot.keyRelease(86);
                break;
            case  "lwp":
                robot.keyPress(87);
               break;
            case  "lwr":
                robot.keyRelease(87);
                break;
            case  "lxp":
                robot.keyPress(88);
                break;
            case  "lxr":
                robot.keyRelease(88);
                break;
            case  "lyp":
                robot.keyPress(89);
                break;
            case  "lyr":
                robot.keyRelease(89);
                break;
            case  "lzp":
                robot.keyPress(90);
                break;
            case  "lzr":
                robot.keyRelease(90);
                break;
            case  "leftwindowkeyp":
                robot.keyPress(524);
                break;
            case  "leftwindowkeyr":
                robot.keyRelease(524);
                break;
            case  "rightwindowkeyp":
                robot.keyPress(524);
                break;
            case  "rightwindowkeyr":
                robot.keyRelease(524);
                break;
            case  "selectkeyp":
                robot.keyPress(525);
                break;
            case  "selectkeyr":
                robot.keyRelease(525);
                break;
            case  "numpadzerop":
                robot.keyPress(96);
                break;
            case  "numpadzeror":
                robot.keyRelease(96);
                break;
            case  "numpadonep":
                robot.keyPress(97);
                break;
            case  "numpadoner":
                robot.keyRelease(97);
                break;
            case   "numpadtwop":
                robot.keyPress(98);
                break;
            case  "numpadtwor":
                robot.keyRelease(98);
                break;
            case  "numpadthreep":
                robot.keyPress(99);
                break;
            case  "numpadthreer":
                robot.keyRelease(99);
                break;
            case  "numpadfourp":
                robot.keyPress(100);
                break;
            case  "numpadfourr":
                robot.keyRelease(100);
                break;
            case  "numpadfivep":
                robot.keyPress(101);
                break;
            case  "numpadfiver":
                robot.keyRelease(101);
                break;
            case  "numpadsixp":
                robot.keyPress(102);
                break;
            case  "numpadsixr":
                robot.keyRelease(102);
                break;
            case  "numpadsevenp":
                robot.keyPress(103);
                break;
            case  "numpadsevenr":
                robot.keyRelease(103);
                break;
            case  "numpadeightp":
                robot.keyPress(104);
                break;
            case  "numpadeightr":
                robot.keyRelease(104);
                break;
            case  "numpadninep":
                robot.keyPress(105);
                break;
            case  "numpadniner":
                robot.keyRelease(105);
                break;
            case  "multiplyp":
                robot.keyPress(106);
                break;
            case  "multiplyr":
                robot.keyRelease(106);
                break;
            case  "addp":
                robot.keyPress(107);
                break;
            case  "addr":
                robot.keyRelease(107);
                break;
            case  "subtractp":
                robot.keyPress(109);
                break;
            case  "subtractr":
                robot.keyRelease(109);
                break;
            case "decimalpointp" :
                robot.keyPress(110);
                break;
            case "decimalpointr" :
                robot.keyRelease(110);
                break;

            case  "dividep":
                robot.keyPress(111);
                break;
            case  "divider":
                robot.keyRelease(111);
                break;
            case  "fonep":
                robot.keyPress(112);
                break;
            case  "foner":
                robot.keyRelease(112);
                break;
            case  "ftwop":
                robot.keyPress(113);
                break;
            case  "ftwor":
                robot.keyRelease(113);
                break;
            case  "fthreep":
                robot.keyPress(114);
                break;
            case  "fthreer":
                robot.keyRelease(114);
                break;
            case  "ffourp":
                robot.keyPress(115);
                break;
            case  "ffourr":
                robot.keyRelease(115);
                break;
            case  "ffivep":
                robot.keyPress(116);
                break;
            case  "ffiver":
                robot.keyRelease(116);
                break;
            case  "fsixp":
                robot.keyPress(117);
                break;
            case  "fsixr":
                robot.keyRelease(117);
                break;
            case  "fsevenp":
                robot.keyPress(118);
                break;
            case  "fsevenr":
                robot.keyRelease(118);
                break;
            case  "feightp":
                robot.keyPress(119);
                break;
            case  "feightr":
                robot.keyRelease(119);
                break;
            case  "fninep":
                robot.keyPress(120);
                break;
            case  "fniner":
                robot.keyRelease(120);
                break;
            case  "ftenp":
                robot.keyPress(121);
                break;
            case  "ftenr":
                robot.keyRelease(121);
                break;
            case  "felevenp":
                robot.keyPress(122);
                break;
            case  "felevenr":
                robot.keyRelease(122);
                break;
            case  "ftwelvep":
                robot.keyPress(123);
                break;
            case  "ftwelver":
                robot.keyRelease(123);
                break;
            case  "numlockp":
                robot.keyPress(144);
                break;
            case  "numlockr":
                robot.keyRelease(144);
                break;
            case  "scrolllockp":
                robot.keyPress(145);
                break;
            case  "scrolllockr":
                robot.keyRelease(145);
                break;
            case  "semicolonp":
                robot.keyPress(59);
                break;
            case  "semicolonr":
                robot.keyRelease(59);
                break;
            case  "equalsignp":
                robot.keyPress(61);
                break;
            case  "equalsignr":
                robot.keyRelease(61);
                break;
            case  "commap":
                robot.keyPress(44);
                break;
            case  "commar":
                robot.keyRelease(44);
                break;
            case  "dashp":
                robot.keyPress(45);
                break;
            case  "dashr":
                robot.keyRelease(45);
                break;
            case  "periodp":
                robot.keyPress(46);
                break;
            case  "periodr":
                robot.keyRelease(46);
                break;
            case  "forwardslashp":
                robot.keyPress(47);
                break;
            case  "forwardslashr":
                robot.keyRelease(47);
                break;
            case  "graveaccentp":
                robot.keyPress(192);
                break;
            case  "graveaccentr":
                robot.keyRelease(192);
                break;
            case  "openbracketp":
                robot.keyPress(91);
                break;
            case  "openbracketr":
                robot.keyRelease(91);
                break;
            case  "backslashp":
                robot.keyPress(92);
                break;
            case  "backslashr":
                robot.keyRelease(92);
                break;
            case  "closebraketp":
                robot.keyPress(93);
                break;
            case  "closebraketr":
                robot.keyRelease(93);
                break;
            case  "singlequotep":
                robot.keyPress(222);
                break;
            case  "singlequoter":
                robot.keyRelease(222);
                break;
            case  "leftClickp":
                robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
                break;
            case  "leftClickr":
                robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
                break;
            case  "rightClickp":
                robot.mousePress(InputEvent.BUTTON3_DOWN_MASK);
                break;
            case  "rightClickr":
                robot.mouseRelease(InputEvent.BUTTON3_DOWN_MASK);
                break;
            case  "spacep":
                robot.keyPress(32);
                break;
            case  "spacer":
                robot.keyRelease(32);
                break;
            case  "commandp":
                robot.keyPress(157);
                break;
            case  "commandr":
                robot.keyRelease(157);
                break;
            default:
                System.out.println("not done");
                break;
        }
    }
}