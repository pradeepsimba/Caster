package PS.remotecontrolpc;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.awt.*;
import java.io.BufferedReader;
import java.io.FileNotFoundException;
import java.io.FileReader;

public class whmous {

    private static Robot sharedRobot;

    private static synchronized Robot getRobot() throws AWTException {
        if (sharedRobot == null) {
            sharedRobot = new Robot();
        }
        return sharedRobot;
    }

    public void ans(double a,double b) throws FileNotFoundException, AWTException {
        if (a == 0.0 && b == 0.0) {
            return;
        }
        whmous   su = new whmous();
        Robot robo = getRobot();
        itemscom  ad = su.readJSON();
        if (ad == null) {
            return;
        }
        if (a == 0.0 && b == 0.0) {
          //  System.out.println("done");
        } else {
            boolean cond1 = a > 0;
            boolean cond2 = b > 0;
            boolean cond3 = Math.abs(a) > 2 * Math.abs(b);
            boolean cond4 = Math.abs(b) > 2 * Math.abs(a);
            if (!cond1 && !cond2 && !cond3 && !cond4) {
            //    System.out.println("F");
                Point am = MouseInfo.getPointerInfo().getLocation();
                int x1 = (int) am.getX();
                int y1 = (int) am.getY();

                if(1.0>=ad.getmousese()){

                    double scale = 1;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }
                else if ((2.0>=ad.getmousese())&&(1.0<ad.getmousese())){

                    double scale = 2;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * -1 + y1);
                    robo.mouseMove(xnew, ynew);
                }
                else if((3.0>=ad.getmousese())&&(2.0<ad.getmousese())){

                    double scale = 3;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((4.0>=ad.getmousese())&&(3.0<ad.getmousese())){

                    double scale = 4;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((5.0>=ad.getmousese())&&(4.0<ad.getmousese())){

                    double scale = 5;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((6.0>=ad.getmousese())&&(5.0<ad.getmousese())){

                    double scale = 6;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((7.0>=ad.getmousese())&&(6.0<ad.getmousese())){

                    double scale = 7;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((8.0>=ad.getmousese())&&(7.0<ad.getmousese())){

                    double scale = 8;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((9.0>=ad.getmousese())&&(8.0<ad.getmousese())){

                    double scale = 9;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }else if(10.0==ad.getmousese()){

                    double scale = 10;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }
            } else if ((!cond1 && !cond2 && !cond3 && cond4)||(cond1 && !cond2 && !cond3 && cond4)) {
              //  System.out.println("E");
                Point am = MouseInfo.getPointerInfo().getLocation();
                int x1 = (int) am.getX();
                int y1 = (int) am.getY();

                if(1.0>=ad.getmousese()){

                    double scale = 1;
                    int xnew = (int) (scale * 0 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }
                else if ((2.0>=ad.getmousese())&&(1.0<ad.getmousese())){

                    double scale = 2;
                    int xnew = (int) (scale * 0 + x1);
                    int ynew = (int) (scale * -1 + y1);
                    robo.mouseMove(xnew, ynew);
                }
                else if((3.0>=ad.getmousese())&&(2.0<ad.getmousese())){

                    double scale = 3;
                    int xnew = (int) (scale * 0 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((4.0>=ad.getmousese())&&(3.0<ad.getmousese())){

                    double scale = 4;
                    int xnew = (int) (scale * 0 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((5.0>=ad.getmousese())&&(4.0<ad.getmousese())){

                    double scale = 5;
                    int xnew = (int) (scale * 0 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((6.0>=ad.getmousese())&&(5.0<ad.getmousese())){

                    double scale = 6;
                    int xnew = (int) (scale * 0 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((7.0>=ad.getmousese())&&(6.0<ad.getmousese())){

                    double scale = 7;
                    int xnew = (int) (scale * 0 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((8.0>=ad.getmousese())&&(7.0<ad.getmousese())){

                    double scale = 8;
                    int xnew = (int) (scale * 0 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((9.0>=ad.getmousese())&&(8.0<ad.getmousese())){

                    double scale = 9;
                    int xnew = (int) (scale * 0+ x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }else if(10.0==ad.getmousese()){

                    double scale = 10;
                    int xnew = (int) (scale * 0 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }

            } else if ((!cond1 && !cond2 && cond3 && !cond4)||(!cond1 && cond2 && cond3 && !cond4)) {
                // System.out.println("G");
                Point am = MouseInfo.getPointerInfo().getLocation();
                int x1 = (int) am.getX();
                int y1 = (int) am.getY();

                if(1.0>=ad.getmousese()){

                    double scale = 1;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * 0 + y1);

                    robo.mouseMove(xnew, ynew);
                }
                else if ((2.0>=ad.getmousese())&&(1.0<ad.getmousese())){

                    double scale = 2;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * 0 + y1);
                    robo.mouseMove(xnew, ynew);
                }
                else if((3.0>=ad.getmousese())&&(2.0<ad.getmousese())){

                    double scale = 3;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * 0 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((4.0>=ad.getmousese())&&(3.0<ad.getmousese())){

                    double scale = 4;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * 0 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((5.0>=ad.getmousese())&&(4.0<ad.getmousese())){

                    double scale = 5;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * 0 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((6.0>=ad.getmousese())&&(5.0<ad.getmousese())){

                    double scale = 6;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * 0 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((7.0>=ad.getmousese())&&(6.0<ad.getmousese())){

                    double scale = 7;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * 0 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((8.0>=ad.getmousese())&&(7.0<ad.getmousese())){

                    double scale = 8;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * 0 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((9.0>=ad.getmousese())&&(8.0<ad.getmousese())){

                    double scale = 9;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * 0 + y1);

                    robo.mouseMove(xnew, ynew);
                }else if(10.0==ad.getmousese()){

                    double scale = 10;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * 0 + y1);

                    robo.mouseMove(xnew, ynew);
                }

            } else if (!cond1 && cond2 && !cond3 && !cond4) {
               // System.out.println("H");
                Point am = MouseInfo.getPointerInfo().getLocation();
                int x1 = (int) am.getX();
                int y1 = (int) am.getY();

                if(1.0>=ad.getmousese()){

                    double scale = 1;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }
                else if ((2.0>=ad.getmousese())&&(1.0<ad.getmousese())){

                    double scale = 2;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * 1 + y1);
                    robo.mouseMove(xnew, ynew);
                }
                else if((3.0>=ad.getmousese())&&(2.0<ad.getmousese())){

                    double scale = 3;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((4.0>=ad.getmousese())&&(3.0<ad.getmousese())){

                    double scale = 4;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((5.0>=ad.getmousese())&&(4.0<ad.getmousese())){

                    double scale = 5;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((6.0>=ad.getmousese())&&(5.0<ad.getmousese())){

                    double scale = 6;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((7.0>=ad.getmousese())&&(6.0<ad.getmousese())){

                    double scale = 7;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((8.0>=ad.getmousese())&&(7.0<ad.getmousese())){

                    double scale = 8;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((9.0>=ad.getmousese())&&(8.0<ad.getmousese())){

                    double scale = 9;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }else if(10.0==ad.getmousese()){

                    double scale = 10;
                    int xnew = (int) (scale * -1 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }

            } else if ((!cond1 && cond2 && !cond3 && cond4)||(cond1 && cond2 && !cond3 && cond4)) {
              //  System.out.println("A");
                Point am = MouseInfo.getPointerInfo().getLocation();
                int x1 = (int) am.getX();
                int y1 = (int) am.getY();

                if(1.0>=ad.getmousese()){

                    double scale = 1;
                    int xnew = (int) (scale * 0 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }
                else if ((2.0>=ad.getmousese())&&(1.0<ad.getmousese())){

                    double scale = 2;
                    int xnew = (int) (scale * 0 + x1);
                    int ynew = (int) (scale * 1 + y1);
                    robo.mouseMove(xnew, ynew);
                }
                else if((3.0>=ad.getmousese())&&(2.0<ad.getmousese())){

                    double scale = 3;
                    int xnew = (int) (scale * 0 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((4.0>=ad.getmousese())&&(3.0<ad.getmousese())){

                    double scale = 4;
                    int xnew = (int) (scale * 0 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((5.0>=ad.getmousese())&&(4.0<ad.getmousese())){

                    double scale = 5;
                    int xnew = (int) (scale * 0 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((6.0>=ad.getmousese())&&(5.0<ad.getmousese())){

                    double scale = 6;
                    int xnew = (int) (scale * 0 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((7.0>=ad.getmousese())&&(6.0<ad.getmousese())){

                    double scale = 7;
                    int xnew = (int) (scale * 0 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((8.0>=ad.getmousese())&&(7.0<ad.getmousese())){

                    double scale = 8;
                    int xnew = (int) (scale * 0 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((9.0>=ad.getmousese())&&(8.0<ad.getmousese())){

                    double scale = 9;
                    int xnew = (int) (scale * 0 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }else if(10.0==ad.getmousese()){

                    double scale = 10;
                    int xnew = (int) (scale * 0 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }

            }  else if (cond1 && !cond2 && !cond3 && !cond4) {
              //  System.out.println("D");
                Point am = MouseInfo.getPointerInfo().getLocation();
                int x1 = (int) am.getX();
                int y1 = (int) am.getY();

                if(1.0>=ad.getmousese()){

                    double scale = 1;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }
                else if ((2.0>=ad.getmousese())&&(1.0<ad.getmousese())){

                    double scale = 2;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * -1 + y1);
                    robo.mouseMove(xnew, ynew);
                }
                else if((3.0>=ad.getmousese())&&(2.0<ad.getmousese())){

                    double scale = 3;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((4.0>=ad.getmousese())&&(3.0<ad.getmousese())){

                    double scale = 4;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((5.0>=ad.getmousese())&&(4.0<ad.getmousese())){

                    double scale = 5;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((6.0>=ad.getmousese())&&(5.0<ad.getmousese())){

                    double scale = 6;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((7.0>=ad.getmousese())&&(6.0<ad.getmousese())){

                    double scale = 7;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((8.0>=ad.getmousese())&&(7.0<ad.getmousese())){

                    double scale = 8;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((9.0>=ad.getmousese())&&(8.0<ad.getmousese())){

                    double scale = 9;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }else if(10.0==ad.getmousese()){

                    double scale = 10;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * -1 + y1);

                    robo.mouseMove(xnew, ynew);
                }

            }  else if ((cond1 && !cond2 && cond3 && !cond4)||(cond1 && cond2 && cond3 && !cond4)) {
               // System.out.println("C");
                Point am = MouseInfo.getPointerInfo().getLocation();
                int x1 = (int) am.getX();
                int y1 = (int) am.getY();

                if(1.0>=ad.getmousese()){

                    double scale = 1;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * 0 + y1);

                    robo.mouseMove(xnew, ynew);
                }
                else if ((2.0>=ad.getmousese())&&(1.0<ad.getmousese())){

                    double scale = 2;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * 0 + y1);
                    robo.mouseMove(xnew, ynew);
                }
                else if((3.0>=ad.getmousese())&&(2.0<ad.getmousese())){

                    double scale = 3;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * 0 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((4.0>=ad.getmousese())&&(3.0<ad.getmousese())){

                    double scale = 4;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * 0 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((5.0>=ad.getmousese())&&(4.0<ad.getmousese())){

                    double scale = 5;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * 0 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((6.0>=ad.getmousese())&&(5.0<ad.getmousese())){

                    double scale = 6;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * 0 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((7.0>=ad.getmousese())&&(6.0<ad.getmousese())){

                    double scale = 7;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * 0 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((8.0>=ad.getmousese())&&(7.0<ad.getmousese())){

                    double scale = 8;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * 0 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((9.0>=ad.getmousese())&&(8.0<ad.getmousese())){

                    double scale = 9;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * 0 + y1);

                    robo.mouseMove(xnew, ynew);
                }else if(10.0==ad.getmousese()){

                    double scale = 10;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * 0 + y1);

                    robo.mouseMove(xnew, ynew);
                }

            } else if (cond1 && cond2 && !cond3 && !cond4) {
               // System.out.println("B");
                Point am = MouseInfo.getPointerInfo().getLocation();
                int x1 = (int) am.getX();
                int y1 = (int) am.getY();

                if(1.0>=ad.getmousese()){

                    double scale = 1;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }
                else if ((2.0>=ad.getmousese())&&(1.0<ad.getmousese())){

                    double scale = 2;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * 1 + y1);
                    robo.mouseMove(xnew, ynew);
                }
                else if((3.0>=ad.getmousese())&&(2.0<ad.getmousese())){

                    double scale = 3;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((4.0>=ad.getmousese())&&(3.0<ad.getmousese())){

                    double scale = 4;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((5.0>=ad.getmousese())&&(4.0<ad.getmousese())){

                    double scale = 5;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((6.0>=ad.getmousese())&&(5.0<ad.getmousese())){

                    double scale = 6;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((7.0>=ad.getmousese())&&(6.0<ad.getmousese())){

                    double scale = 7;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((8.0>=ad.getmousese())&&(7.0<ad.getmousese())){

                    double scale = 8;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }  else if((9.0>=ad.getmousese())&&(8.0<ad.getmousese())){

                    double scale = 9;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }else if(10.0==ad.getmousese()){

                    double scale = 10;
                    int xnew = (int) (scale * 1 + x1);
                    int ynew = (int) (scale * 1 + y1);

                    robo.mouseMove(xnew, ynew);
                }

            }
        }
    }


    public itemscom readJSON() throws FileNotFoundException {

        Gson gson = new GsonBuilder().create();
        playerinfo aB=new playerinfo();

        int pl = aB.getPlayers();
        String fileName = (pl >= 1 && pl <= 6) ? "player" + pl + ".json" : "player1.json";

        try (BufferedReader bufferedReader = new BufferedReader(new FileReader(fileName))) {
            return gson.fromJson(bufferedReader, itemscom.class);
        } catch (FileNotFoundException e) {
            throw e;
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }

    }

}
