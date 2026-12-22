package dev.oryx.map;

import java.util.Random;
import static dev.oryx.map.ControlMap.*;
import static dev.oryx.map.EngineChecks.*;
import static dev.oryx.map.PointerEngine.*;

public final class ClickChecks {
    static void run(){
        ButtonState buttons=new ButtonState();
        check(buttons.update(0,0,0)==1);
        check(buttons.update(11,1,1)==1);
        check(buttons.update(2,0,0)==1);
        check(buttons.update(11,2,2)==3);
        check(buttons.update(12,2,2)==1);
        check(buttons.update(1,0,0)==0);
        check(buttons.update(11,0,2)==2);
        check(buttons.update(3,2,2)==0);
        ControlMap m=new ControlMap();
        m.xboxPreset();
        check(m.keys[FIRE]==-1 && m.keys[SUPER]==-2 && m.xbox && m.fps);
        check(m.cursorShortcut());
        check(m.binding(62)==9 && m.alternate(54)==4 && m.alternate(50)==5);
        check(close(m.x[1]*1536,1462)&&close(m.y[1]*725,267));
        check(close(m.x[2]*1536,166)&&close(m.y[2]*725,266));
        for(int i=0;i<m.keys.length;i++)if(m.present(i))check(m.binding(m.keys[i])==i);
        m.cursorStyle=2;m.cursorSpeed=1.45f;
        ControlMap other=m.copy();
        check(other.cursorStyle==2&&other.xbox&&close(other.cursorSpeed,1.45f));
        other.assign(9,54);check(other.alternate(54)==-1&&other.binding(54)==9);
        other.assign(9,1140);check(!other.cursorShortcut());
        Capture c=new Capture();
        PointerEngine engine=engine(m,c);
        engine.relative(0,0,1,100);
        check(c.live.contains(ATTACK));float x=c.x[ATTACK],y=c.y[ATTACK];
        engine.relative(0,0,0,104);
        check(c.active==1 && engine.deadline()==142);
        engine.finishDue(141);check(c.active==1);
        engine.finishDue(142);check(c.active==0);
        engine.key(51,true,150);
        engine.relative(15,8,3,160);check(c.active==4);
        engine.relative(5000,5000,3,180);
        check(close(x,c.x[ATTACK])&&close(y,c.y[ATTACK]));
        check(Math.hypot(c.x[23]-100-m.x[23]*2000,c.y[23]-60-m.y[23]*1000)<=82.05f);
        engine.liftCamera(191);check(c.active==3);
        engine.key(54,true,200);
        engine.relative(0,0,2,205);check(c.active==3);
        engine.key(54,false,208);check(!c.live.contains(ATTACK)&&c.live.contains(SPECIAL));
        engine.relative(0,0,0,214);check(c.active==1);
        engine.cancel(215);check(c.active==0);
        engine.direct(1300,570,1,300);check(c.active==1 && close(c.x[1],1300));
        engine.direct(1460,610,1,310);check(close(c.x[1],1460)&&close(c.y[1],610));
        engine.direct(1460,610,0,311);check(engine.deadline()==342);
        engine.direct(5000,-99,1,317);check(c.active==1 && close(c.x[1],2099)&&close(c.y[1],60));
        engine.direct(5000,-99,0,319);
        engine.cancel(320);engine.finishDue(400);check(c.active==0 && engine.deadline()==Long.MAX_VALUE);
        engine.relative(0,0,1,401);engine.relative(0,0,0,402);
        engine.relative(0,0,1,408);engine.relative(0,0,0,412);
        engine.finishDue(443);check(c.active==1);
        engine.finishDue(450);check(c.active==0);
        Random r=new Random(2027);
        for(int t=500;t<20500;t++){
            engine.finishDue(t);
            int action=r.nextInt(10);
            if(action==0)engine.cancel(t);
            else if(action<4)engine.key(r.nextBoolean()?54:50,r.nextBoolean(),t);
            else if(action==4)engine.liftCamera(t);
            else engine.relative(r.nextFloat()*60-30,r.nextFloat()*60-30,r.nextInt(4),t);
            check(c.active==engine.contacts());
        }
        engine.cancel(20500);check(c.active==0);
    }
    public static void main(String[] args){run();System.out.println(tests+" verificações de clique OK");}
}
