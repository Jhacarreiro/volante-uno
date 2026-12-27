package pt.volante.uno;
import java.nio.*;
class Checks {
    static boolean feed(Core c, String frame) {
        boolean valid=false;
        for(int i=0;i<frame.length();i+=2)
            valid|=c.push((byte)Integer.parseInt(frame.substring(i,i+2),16));
        return valid;
    }
    private static void autoCenter() {
        for(int sign:new int[]{-1,1}) for(int mode=0;mode<=2;mode++){
            Steering p=new Steering(360,10,1,mode);
            Steering.Tracker t=new Steering.Tracker();
            t.move(0,p,0);
            for(int ms=10;ms<=1010;ms+=10)
                assert t.move(sign*600,p,ms)==sign*600;
            int pos=t.move(sign*600,p,1110);
            if(mode==Steering.ALWAYS){
                assert Math.abs(pos)<600;
                assert t.move(sign*620,p,1120)==pos+sign*20;
                assert (t.flags & Steering.Tracker.CANCEL)!=0;
            }else assert pos==sign*600;
            t.center();
            t.move(0,p,1200);
            t.move(sign*350,p,1210);
            for(int ms=1220;ms<=2220;ms+=10) t.move(sign*300,p,ms);
            for(int ms=2320;ms<=3020;ms+=100){
                pos=t.move(sign*(ms==2420?309:300),p,ms);
                if(mode!=0 && ms==2420) assert pos==sign*75;
            }
            assert pos==(mode==0?sign*300:0);
            assert t.move(sign*320,p,3030)==sign*(mode==0?320:20);
            t.center();
            t.move(0,p,3100);
            t.move(sign*350,p,3110);
            t.move(sign*250,p,3120);
            for(int ms=3130;ms<=4330;ms+=10) pos=t.move(sign*300,p,ms);
            if(mode==Steering.UNWIND) assert pos==sign*300;
            t.center();
            t.move(0,p,4340);
            t.move(sign*1200,p,4350);
            t.move(sign*1250,p,4360);
            for(int ms=4370;ms<=5480;ms+=10) pos=t.move(sign*1200,p,ms);
            if(mode==Steering.UNWIND) assert Math.abs(pos)<1150;
            t.center();
            assert t.move(11,p,5490)==0;
        }
    }

    public static void main(String[] args) {
        autoCenter();
        Core c=new Core();
        Steering low=new Steering(360,5,0);
        Steering tuned=new Steering(360,10,1);
        assert tuned.axis(0,false)==0;
        assert tuned.axis(1,false)>0 && tuned.axis(1,false)<1000;
        assert tuned.axis(20,false)>3277;
        assert Steering.migrate(10)==5 && Steering.migrate(20)==10 && Steering.migrate(30)==20;
        double[] halfway={.55,.465625,.38125};
        for(int mode=0;mode<3;mode++){
            Steering s=new Steering(360,10,mode);
            assert Math.abs(s.axis(600,false)/32767.0-halfway[mode])<.00002;
        }
        int[] stops={900,1200,1800};
        int row=0;
        for(int degrees:new int[]{270,360,540}) {
            for(int offset:new int[]{5,10,20}) for(int mode=0;mode<3;mode++){
                Steering profile=new Steering(degrees,offset,mode);
                int stop=stops[row];
                Steering.Tracker tr=new Steering.Tracker();
                assert tr.move(400,profile)==0;
                assert tr.move(24400,profile)==stop;
                assert tr.move(24399,profile)==stop-1;
                assert tr.move(24400-stop,profile)==0;
                assert tr.move(-24400,profile)==-stop;
                assert tr.move(-24399,profile)==1-stop;
                tr.center();
                assert tr.move(Integer.MAX_VALUE,profile)==0;
                assert tr.move(Integer.MIN_VALUE,profile)==1;
                int last=0;
                for(int t=1;t<=stop;t++){
                    int current=profile.axis(t,false);
                    assert current>last;
                    assert current==-profile.axis(-t,false);
                    assert current==profile.axis(-t,true);
                    last=current;
                }
                assert last==32767 && profile.axis(stop+100,false)==32767;
            }
            row++;
        }
        assert tuned.axis(Integer.MIN_VALUE,false)==-32767;
        System.out.println("OK - 27 steering profiles, both directions, neutral, ramp, full lock");
        Core.Travel travel=new Core.Travel(new int[]{224,890,500,500});
        travel.observe(new int[]{463,889});
        assert !travel.valid();
        travel.observe(new int[]{224,1023});
        travel.observe(new int[]{224,890});
        assert travel.valid() && Core.trigger(453,224,travel.values[4])==255;
        assert Core.trigger(895,890,travel.values[5])==0 && Core.trigger(1020,890,travel.values[5])==255;
        int[] cal={200,680,510,509,800,120};
        String x="57390204dc05000020039001fe01fd01000003e2";
        assert !feed(c,"ffff5739"+x.substring(0,38)+"00");
        assert !feed(c,x.substring(0,10));
        assert feed(c,x.substring(10));
        ByteBuffer b=ByteBuffer.wrap(c.report(600,cal,false,false,low)).order(ByteOrder.LITTLE_ENDIAN);
        assert b.getShort(0)==8 && b.getShort(2)==17203;
        assert (b.get(10)&255)==128 && (b.get(11)&255)==255 && b.get(12)==8;
        byte[] stationary = b.array().clone();
        c.report(c.count,cal,false,false,tuned);
        assert b.getShort(2)>17203;
        for(int i=0;i<Core.SIZE;i++) if(i!=2 && i!=3) assert b.get(i)==stationary[i];
        assert feed(c,"5739020348f4ffff5e0178000000fe010000ba0c");
        c.report(c.count,cal,true,true,low);
        assert b.getShort(0)==2048 && b.getShort(2)==32767 && b.get(12)==0;
        assert (b.get(10)&255)==255;
        assert feed(c,"5739020830110000c8007003ff03f40100001596");
        c.report(c.count,cal,false,false,low);
        assert b.getShort(2)==32767 && b.getShort(8)==32767;
        assert b.get(10)==0 && b.get(11)==0;
        System.out.println("OK - damaged and split frames, direction, end stops, reversed brake, ABXY, Menu, joystick and hat");
    }
}
