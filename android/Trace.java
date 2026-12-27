package pt.volante.uno;

import java.io.*;

/** Last 30 minutes at 100 Hz. No files, per-frame allocations or game data. */
final class Trace {
    private static final int CAP=180000, WIDTH=10;
    private static final int[] rows=new int[CAP*WIDTH];
    private static long count;

    static synchronized void add(long now,int raw,int pos,int flags,Steering p,int axis,
                                 int gas,int brake,int errors,boolean sent) {
        int i=(int)(count++%CAP)*WIDTH;
        rows[i++]=(int)now;
        rows[i++]=raw;
        rows[i++]=pos;
        rows[i++]=flags;
        rows[i++]=p.range;
        rows[i++]=p.auto*10000+p.type*100+p.compensation;
        rows[i++]=axis;
        rows[i++]=gas*256+brake;
        rows[i++]=errors;
        rows[i]=sent?1:0;
    }

    static void write(OutputStream stream) throws IOException {
        long end;
        synchronized(Trace.class){end=count;}
        long wall=System.currentTimeMillis();
        int elapsed=(int)android.os.SystemClock.elapsedRealtime();
        BufferedWriter out=new BufferedWriter(new OutputStreamWriter(stream,"UTF-8"));
        out.write("unix_ms,raw_ticks,virtual_ticks,flags,range,auto,type,reduction,axis,gas,brake,errors,sent\n");
        int[] row=new int[WIDTH];
        for(long n=Math.max(0,end-CAP);n<end;n++){
            synchronized(Trace.class){
                if(n<count-CAP) continue;
                System.arraycopy(rows,(int)(n%CAP)*WIDTH,row,0,WIDTH);
            }
            int p=row[5];
            out.write((wall+(row[0]-elapsed))+","+row[1]+","+row[2]+","+row[3]+","+row[4]+","+
                      p/10000+","+(p/100)%100+","+p%100+","+row[6]+","+row[7]/256+","+
                      row[7]%256+","+row[8]+","+row[9]+"\n");
        }
        out.flush();
    }
}
