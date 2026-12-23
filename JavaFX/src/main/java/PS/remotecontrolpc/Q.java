package PS.remotecontrolpc;

import java.awt.*;
import java.io.FileNotFoundException;

class Q
{

    private static double a;
    private static double b;

    boolean valueset = false;

    public synchronized   void put(double f, double g){

        while (valueset)
        {
            try {
                wait();
            }catch (Exception e){

            }
        }

        this.a = f;
        this.b = g;
        valueset=true;
        notify();
    }

    public synchronized void get() throws FileNotFoundException, AWTException {
        while (!valueset)
        {
            try {
                wait();
            }catch (Exception e){

            }
        }
        whmous ans = new whmous();
        ans.ans(a,b);
        valueset=false;
        notify();
    }

}

class Producer implements Runnable
{
    Q q;

    public Producer(Q q){
        this.q=q;

        Thread t = new Thread(this,"Producer");
        t.setDaemon(true);
        t.start();
    }

    public void run(){

        while (true){
            mousestk d = new mousestk();
            double pa = d.getdba();
            double pb = d.getdbb();
            q.put(pa,pb);
            try {
                Thread.sleep((pa == 0.0 && pb == 0.0) ? 5 : 0);
            }
            catch (Exception e){

            }
        }
    }

}

class Consumer implements Runnable
{
    Q q;
    public Consumer(Q q){
        this.q=q;
        Thread t = new Thread(this,"Consumer");
        t.setDaemon(true);
        t.start();
    }

    public void run(){
        while (true){

            try {
                q.get();
            } catch (FileNotFoundException | AWTException e) {
                e.printStackTrace();
            }
            try {
                Thread.sleep(0);
            }
            catch (Exception e){

            }

        }
    }

}