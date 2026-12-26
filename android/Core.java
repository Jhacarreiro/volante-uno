package pt.volante.uno;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

final class Core {
    // Match the W9 report from wheel.c. Recover even across bad or split USB packets.
    final byte[] b = new byte[20];
    int n, count, mask, errors, bad;
    final int[] adc = new int[4];
    int word(int i) { return (b[i]&255) | ((b[i+1]&255)<<8); }
    boolean push(byte value) {
        b[n++] = value;
        if(n < b.length) return false;
        int crc=65535;
        for(int i=0;i<18;i++) {
            crc ^= b[i]&255;
            for(int bit=0;bit<8;bit++) crc = (crc>>>1) ^ ((crc&1)!=0 ? 0xa001:0);
        }
        if(b[0]!=87 || b[1]!=57 || (b[3]&240)!=0 || b[17]!=0 || crc!=word(18)
                || ((word(8)|word(10)|word(12)|word(14)) & ~1023)!=0) {
            bad++;
            int offset=1;
            while(offset<20 && b[offset]!=87) offset++;
            n=20-offset;
            System.arraycopy(b,offset,b,0,n);
            return false;
        }
        n=0;
        count=word(4) | (word(6)<<16);
        mask=b[3]&15;
        for(int i=0;i<4;i++) adc[i]=word(8+i*2);
        errors=b[16]&255;
        return true;
    }

    static int clip(int v, int lo, int hi) {return Math.max(lo,Math.min(v,hi));}
    static int trigger(int v,int idle,int full) {
        if(Math.abs(full-idle)<20) return 0;
        return clip(Math.round(((v-idle)/(float)(full-idle)-.035f)*255/.93f),0,255);
    }
    static int stick(int raw, int mid) {
        int d = raw-mid;
        return Integer.signum(d) * clip((Math.abs(d)-48)*32767 / Math.max(1,(d>0 ? 1023-mid:mid)-48),0,32767);
    }

    static final int SIZE=13;
    final ByteBuffer out=ByteBuffer.allocate(SIZE).order(ByteOrder.LITTLE_ENDIAN);
    byte[] report(int centre,int[] cal,boolean reverse,boolean menu,Steering steering) {
        int key = ((mask&3) | ((mask&12)<<1));
        if(mask==3) key=1<<11;  // Start
        if(mask==12) key=1<<10; // Back
        int turn=steering.axis(count-centre, reverse);
        int sx=stick(adc[2],cal[2]), sy=stick(adc[3],cal[3]);
        int hat=8;
        if(menu) {
            int dx=Math.abs(sx)>16000?Integer.signum(sx):0,dy=Math.abs(sy)>16000?Integer.signum(sy):0;
            hat=new int[]{7,0,1,6,8,2,5,4,3}[(dy+1)*3+dx+1];
            sx=sy=0;
        }
        out.clear();
        out.putShort((short)key).putShort((short)turn).putShort((short)0)
           .putShort((short)sx).putShort((short)sy)
           .put((byte)trigger(adc[1],cal[1],cal[5])).put((byte)trigger(adc[0],cal[0],cal[4]))
           .put((byte)hat);
        return out.array();
    }
}
