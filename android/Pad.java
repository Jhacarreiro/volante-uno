package pt.volante.uno;

import android.system.Os;
import android.system.OsConstants;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;

// ADB-side helper for one specific Android application UID. The fixed Android content
// reader accepts only the wheel provider and the fixed gamepad report below.
public final class Pad {
    private static final String NAME="Volante UNO";
    // Game Pad, 16 buttons, 4 signed sticks, 2 unsigned triggers and a POV.
    private static final String DESC=
        "05010905a10105091901291015002501750195108102"+
        "0501093009310933093416018026ff7f751095048102"+
        "09320935150026ff00750895028102"+
        "0939150025073500463b0165147504950181426500750495018103c0";
    static ByteBuffer packet(int type,int size) {
        ByteBuffer b=ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(type);
        return b;
    }
    static void send(FileDescriptor fd,byte[] buf) throws Exception {
        if(Os.write(fd,buf,0,buf.length)!=buf.length) throw new IOException("Short UHID write");
    }
    static FileDescriptor open() throws Exception {
        FileDescriptor fd=Os.open("/dev/uhid",OsConstants.O_RDWR|OsConstants.O_CLOEXEC|OsConstants.O_NONBLOCK,0);
        try {
            int length=DESC.length()/2;
            ByteBuffer b=packet(11,280+length);
            b.put(NAME.getBytes(StandardCharsets.US_ASCII));
            b.position(260);
            // Use the Android Xbox 360 key layout for X/Y, Rx/Ry, Z/Rz and ABXY.
            b.putShort((short)length).putShort((short)3).putInt(0x045e).putInt(0x028e).putInt(1).putInt(0);
            for(int i=0;i<length;i++) b.put((byte)Integer.parseInt(DESC.substring(i*2,i*2+2),16));
            send(fd,b.array());
            return fd;
        } catch(Exception e) {Os.close(fd);throw e;}
    }
    static void session(DataInputStream input) throws Exception {
        FileDescriptor fd=null;
        try {
            byte[] buf=packet(12,6+Core.SIZE).putShort((short)Core.SIZE).array();
            while(true) {
                int type=input.readUnsignedByte();
                input.readFully(buf,6,Core.SIZE);
                if(type==0) {
                    if(fd!=null){Os.close(fd);fd=null;}
                    continue;
                }
                if(type!=1 || (buf[6]&~27)!=0 || (buf[7]&~12)!=0 || (buf[18]&255)>8)
                    throw new IOException("Invalid gamepad report");
                if(fd==null){fd=open();System.out.println("Controller connected");}
                send(fd,buf);
            }
        } finally {if(fd!=null)Os.close(fd);}
    }
    public static void main(String[] args) throws Exception {
        if(args.length!=1) throw new IllegalArgumentException("Expected Android application UID");
        if(args[0].equals("probe")) {
            FileDescriptor fd=open();
            try {
                byte[] neutral=packet(12,6+Core.SIZE).putShort((short)Core.SIZE).array();
                neutral[18]=8;
                for(int i=0;i<40;i++){send(fd,neutral);Thread.sleep(100);}
            } finally {Os.close(fd);}
            return;
        }
        int uid=Integer.parseInt(args[0]);
        if(uid<10000) throw new IllegalArgumentException("Invalid UID");
        String expected="package:pt.volante.uno uid:"+uid;
        Process check=new ProcessBuilder("/system/bin/cmd","package","list","packages","-U","pt.volante.uno").start();
        try(BufferedReader lines=new BufferedReader(new InputStreamReader(check.getInputStream()))) {
            boolean found=false;
            String line;
            while((line=lines.readLine())!=null) if(expected.equals(line.trim())) found=true;
            if(check.waitFor()!=0 || !found) throw new IOException("Unexpected wheel package UID");
        }
        String apk=System.getenv("CLASSPATH");
        if(apk==null || !new File(apk).isFile()) throw new IOException("Wheel package unavailable");
        System.out.println("Ready for Volante UNO");
        while(new File(apk).isFile()){
            Process p=new ProcessBuilder("/system/bin/content","read","--uri",Reports.URI)
                .redirectError(ProcessBuilder.Redirect.INHERIT).start();
            try(DataInputStream input=new DataInputStream(new BufferedInputStream(p.getInputStream()))){
                session(input);
            } catch(EOFException end){
                System.out.println("Report stream closed");
            } catch(Exception e){System.err.println(e.toString());}
            finally{p.destroy();}
            Thread.sleep(2500);
        }
    }
}
