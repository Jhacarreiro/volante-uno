package pt.volante.uno;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.ParcelFileDescriptor;
import java.io.*;

// Independent shell-only streams for the gamepad and a diagnostic snapshot.
// There are no filesystem paths or arbitrary types of input in this channel.
public final class Reports extends ContentProvider {
    static final String URI="content://pt.volante.uno.reports/wheel";
    private static OutputStream sink;
    private static boolean live;
    private static final byte[] frame=new byte[1+Core.SIZE];
    @Override public boolean onCreate(){return true;}
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode) throws FileNotFoundException {
        if(Binder.getCallingUid()!=2000 || !mode.equals("r"))
            throw new FileNotFoundException("Only a local wheel reader can open the report stream");
        if("content://pt.volante.uno.reports/trace".equals(uri.toString()))
            return openPipeHelper(uri,"text/csv",null,null,(fd,u,m,o,a)->{
                try(OutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(fd)){
                    Trace.write(out);
                }catch(IOException ignored){}
            });
        if(!URI.equals(uri.toString())) throw new FileNotFoundException();
        synchronized(Reports.class) {
            clear();
            try {
                ParcelFileDescriptor[] ends=ParcelFileDescriptor.createPipe();
                sink=new ParcelFileDescriptor.AutoCloseOutputStream(ends[1]);
                return ends[0];
            } catch(IOException ex){throw new FileNotFoundException("Wheel pipe unavailable");}
        }
    }
    private static void clear(){
        live=false;
        if(sink!=null)try{sink.close();}catch(IOException ignored){}
        sink=null;
    }
    static synchronized boolean update(byte[] packet){
        if(sink==null)return false;
        if(packet==null && !live)return true;
        try{
            frame[0]=(byte)(packet==null?0:1);
            if(packet!=null)System.arraycopy(packet,0,frame,1,Core.SIZE);
            sink.write(frame);
            live=packet!=null;
            return true;
        }catch(IOException ex){clear();return false;}
    }
    @Override public String getType(Uri uri){return null;}
    @Override public Cursor query(Uri uri,String[] a,String b,String[] c,String d){return null;}
    @Override public Uri insert(Uri uri,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int delete(Uri uri,String a,String[] b){throw new UnsupportedOperationException();}
    @Override public int update(Uri uri,ContentValues v,String a,String[] b){throw new UnsupportedOperationException();}
}
