package dev.oryx.map;

import java.util.*;
import static dev.oryx.map.PointerEngine.*;
import static dev.oryx.map.ControlMap.*;

public final class EngineChecks {
    static int tests;
    static void check(boolean ok) { tests++; if(!ok) throw new AssertionError("check "+tests); }
    static boolean close(float a,float b){ return Math.abs(a-b)<.05f; }
    static final class Capture implements Receiver {
        int action=-1, frames, active;
        final ArrayList<Integer> sequence=new ArrayList<>();
        final float[] x=new float[SLOTS],y=new float[SLOTS];
        final ArrayList<Integer> live=new ArrayList<>();
        public void accept(int a,int count,int[] ids,float[] xs,float[] ys,long stamp) {
            frames++;
            action=a&255;
            int index=a>>8;
            if(frames<50) sequence.add(action);
            if(action==PRESS || action==JOIN) {
                check(!live.contains(ids[index]));
                check(index==live.size());
                check((action==PRESS)==live.isEmpty());
                live.add(ids[index]);
            }
            check(live.size()==count);
            for(int i=0;i<count;i++) {
                int id=ids[i]; check(live.get(i)==id);
                check(xs[i]>=100 && xs[i]<2100 && ys[i]>=60 && ys[i]<1060);
                x[id]=xs[i]; y[id]=ys[i];
            }
            if(action==RELEASE || action==LEAVE) {
                check((action==RELEASE)==(count==1)); live.remove(index);
            }
            if(action==CANCEL) live.clear();
            active=live.size();
        }
    }
    static PointerEngine engine(ControlMap m,Capture c){return new PointerEngine(m,100,60,2000,1000,c);}
    static void simultaneous() {
        ControlMap m=new ControlMap(); Capture c=new Capture(); PointerEngine p=engine(m,c);
        p.key(51,true,1);
        check(c.sequence.equals(Arrays.asList(PRESS,MOTION)));
        check(close(c.x[MOVE],410)&&close(c.y[MOVE],664));
        p.key(51,true,2); check(c.frames==2);
        p.key(32,true,3); check(close(c.x[MOVE],410+112*.70710678f));
        p.mouse(1500,560,1,4);
        check(c.active==2 && close(c.x[ATTACK],1951));
        p.mouse(1100,60,1,5); check(close(c.y[ATTACK],640));
        p.mouse(1100,60,0,6); check(c.live.equals(Arrays.asList(MOVE)));
        p.mouse(900,560,2,7); p.key(45,true,8); p.key(33,true,9);
        check(c.live.equals(Arrays.asList(MOVE,SPECIAL,ACCESSORY,CHARGE)));
        p.key(51,false,10); p.key(32,false,11);
        check(c.live.equals(Arrays.asList(SPECIAL,ACCESSORY,CHARGE)));
        p.key(45,false,12); p.mouse(900,560,0,13);
        check(c.live.equals(Arrays.asList(CHARGE)));
        p.key(33,false,14); check(c.active==0);
    }
    static void recovery() {
        ControlMap m=new ControlMap(); Capture c=new Capture();
        m.assign(4,45); check(m.keys[GADGET]==-1 && m.keys[FIRE]==45);
        m.drag=true; m.x[ATTACK]=.99f; m.y[ATTACK]=.99f;
        PointerEngine p=engine(m,c);
        p.key(29,true,1); p.key(32,true,2); check(c.active==0);
        p.key(29,false,3); check(c.active==1);
        p.mouse(500,560,0,4); p.key(45,true,5); check(close(c.x[ATTACK],2080));
        p.mouse(1000,1060,1,6); check(close(c.x[ATTACK],2099) && close(c.y[ATTACK],1059));
        p.cancel(7); check(p.contacts()==0 && c.action==CANCEL);
        p.key(32,false,8); p.key(45,false,9); int n=c.frames;
        p.key(90,true,10); p.mouse(Float.NaN,5,1,11);
        check(n==c.frames);
        p.mouse(300,30,1,12); check(c.active==1 && c.live.contains(ACCESSORY));
    }
    static void random() {
        Random r=new Random(12);
        ControlMap m=new ControlMap(); Capture c=new Capture(); PointerEngine p=engine(m,c);
        for(int i=0;i<50000;i++) {
            int v=r.nextInt(100);
            if(v<2) p.cancel(i);
            else if(v<62) p.mouse(r.nextInt(2600),r.nextInt(1300),r.nextInt(4),i);
            else p.key(m.keys[new int[]{0,1,2,3,6,7}[r.nextInt(6)]],r.nextBoolean(),i);
            check(c.active==p.contacts());
        }
        p.cancel(60000);check(c.active==0);
    }
    static void advanced(){
        ControlMap m=new ControlMap(); Capture c=new Capture();
        int extra=m.add(-1);m.assign(extra+3,1051);m.kind[extra]=TOGGLE;
        check(m.resolve(51,1000)==1051 && m.resolve(51,2000)==51);
        int clone=m.add(extra);check(m.keys[clone+3]!=m.keys[extra+3]);m.remove(clone);
        PointerEngine p=engine(m,c);
        p.key(51,true,1);p.key(45,true,2);
        float x=c.x[ACCESSORY],y=c.y[ACCESSORY];
        p.relative(-40,30,0,3);check(close(c.x[ACCESSORY],x-40)&&close(c.y[ACCESSORY],y+30));
        p.key(45,false,4);check(c.active==1);
        p.key(62,true,5);check(c.active==1 && close(c.x[QUICK],1846));p.key(62,false,6);
        p.key(1051,true,7);p.key(1051,false,8);check(c.active==2);
        p.key(1051,true,9);p.key(1051,false,10);check(c.active==1);p.cancel(11);
        m.assign(extra+3,WHEEL_UP);m.kind[extra]=HOLD;
        m.fps=true;m.invert=true;m.vertical=.5f;m.horizontal=2;
        p=engine(m,c);p.wheel(1,12);check(c.active==0 && close(c.x[extra],720));
        p.relative(10,30,1,13);check(c.active==2&&close(c.y[CAMERA],445)&&close(c.x[CAMERA],1460));
        for(int i=0;i<100;i++)p.relative(60,20,1,14+i);
        p.liftCamera(114);check(c.active==1);p.relative(0,0,0,115);check(c.active==0);
        while(m.add(-1)>0){} check(m.add(-1)==-1);
        p=engine(m,c); for(int i=QUICK+1;i<CAMERA;i++)p.key(m.keys[i+3],true,116);
        check(c.active==LIMIT);p.cancel(117);check(c.active==0);
        m.fps=false;m.link();m.dead=.05f;
        p=engine(m,c);p.relative(2,2,1,118);check(close(c.x[ATTACK],1846));p.cancel(119);
    }
    static void metrics() {
        Latency stats=new Latency(); for(int i=1;i<=300;i++) stats.add(42,42+i);
        check(Arrays.equals(stats.snapshot(),new long[]{256,172,288}));
        stats.reset(); stats.add(23,20);check(stats.snapshot()[0]==0);
    }
    public static void main(String[] args) {
        simultaneous(); recovery(); random(); advanced(); metrics();
        System.out.println(tests+" verificações OK");
    }
}
