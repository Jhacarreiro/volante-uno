package pt.volante.uno;
import java.nio.*;
class Checks {
    static boolean feed(Core c, String frame) {
        boolean valid=false;
        for(int i=0;i<frame.length();i+=2)
            valid|=c.push((byte)Integer.parseInt(frame.substring(i,i+2),16));
        return valid;
    }
    public static void main(String[] args) {
        Core c=new Core();
        Steering low=new Steering(360,10,0);
        Steering high=new Steering(360,30,0);
        assert low.axis(600,false)==18022 && high.axis(600,false)==21299;
        assert new Steering(360,0,0).axis(600,false)==19660;
        Steering tuned=new Steering(360,20,0);
        assert tuned.axis(0,false)==0;
        assert tuned.axis(1,false)>0 && tuned.axis(1,false)<1000;
        assert tuned.axis(20,false)>6553; // A game rejecting 20% can see a 3 degree turn.
        assert Math.abs(tuned.axis(600,false)/32767.0-0.60)<0.001;
        assert Math.abs(new Steering(360,20,-10).axis(600,false)/32767.0-.56)<.001;
        assert Math.abs(new Steering(360,20,10).axis(600,false)/32767.0-.64)<.001;
        int[][] stops={{1000,900,818},{1333,1200,1091},{2000,1800,1636}};
        int row=0;
        for(int degrees:new int[]{270,360,540}) {
            for(int offset:new int[]{10,20,30}) for(int trim:new int[]{-10,0,10}){
                Steering profile=new Steering(degrees,offset,trim);
                int stop=stops[row][1+trim/10];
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
        assert b.getShort(0)==8 && b.getShort(2)==18022;
        assert (b.get(10)&255)==128 && (b.get(11)&255)==255 && b.get(12)==8;
        byte[] stationary = b.array().clone();
        c.report(c.count,cal,false,false,tuned);
        assert b.getShort(2)>18022;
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
