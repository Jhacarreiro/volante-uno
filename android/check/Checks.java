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
        Steering legacy=new Steering(900,0,0);
        Steering tuned=new Steering(360,20,0);
        assert tuned.axis(0,false)==0;
        assert tuned.axis(1,false)>0 && tuned.axis(1,false)<1000;
        assert tuned.axis(20,false)>6553; // A game rejecting 20% can see a 3 degree turn.
        assert Math.abs(tuned.axis(600,false)/32767.0-0.60)<0.001;
        assert new Steering(360,20,-2).axis(600,false)<tuned.axis(600,false);
        assert new Steering(360,20,2).axis(600,false)>tuned.axis(600,false);
        for(int degrees:new int[]{180,270,360,540,900}) {
            int stop=degrees*10/3;
            for(int offset:new int[]{0,20,30}) for(int curve=-2;curve<=2;curve++){
                Steering profile=new Steering(degrees,offset,curve);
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
        }
        assert tuned.axis(Integer.MIN_VALUE,false)==-32767;
        System.out.println("OK - 75 steering profiles, both directions, neutral, ramp, full lock");
        int[] cal={200,680,510,509,800,120};
        String x="57390204dc05000020039001fe01fd01000003e2";
        assert !feed(c,"ffff5739"+x.substring(0,38)+"00");
        assert !feed(c,x.substring(0,10));
        assert feed(c,x.substring(10));
        ByteBuffer b=ByteBuffer.wrap(c.report(0,cal,false,false,legacy)).order(ByteOrder.LITTLE_ENDIAN);
        assert b.getShort(0)==8 && b.getShort(2)==16384;
        assert (b.get(10)&255)==128 && (b.get(11)&255)==255 && b.get(12)==8;
        byte[] stationary = b.array().clone();
        c.report(0,cal,false,false,tuned);
        assert b.getShort(2)>16384;
        for(int i=0;i<Core.SIZE;i++) if(i!=2 && i!=3) assert b.get(i)==stationary[i];
        assert feed(c,"5739020348f4ffff5e0178000000fe010000ba0c");
        c.report(0,cal,true,true,legacy);
        assert b.getShort(0)==2048 && b.getShort(2)==32767 && b.get(12)==6;
        assert (b.get(10)&255)==255;
        assert feed(c,"5739020830110000c8007003ff03f40100001596");
        c.report(0,cal,false,false,legacy);
        assert b.getShort(2)==32767 && b.getShort(6)==32767;
        assert b.get(10)==0 && b.get(11)==0;
        System.out.println("OK - damaged and split frames, direction, 900-degree clamp, reversed brake, ABXY, Menu, joystick and hat");
    }
}
