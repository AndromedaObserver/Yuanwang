package cn.yuanwang.eye;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.*;

public class ApkProvider extends ContentProvider {
    static final Uri URI=Uri.parse("content://cn.yuanwang.eye.update/Yuanwang.apk");
    static File apk(Context c){return new File(c.getCacheDir(),"ready.apk");}
    public boolean onCreate(){return true;}
    public String getType(Uri uri){return "application/vnd.android.package-archive";}
    public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(!URI.equals(uri)||!"r".equals(mode))throw new FileNotFoundException();
        return ParcelFileDescriptor.open(apk(getContext()),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    public Cursor query(Uri uri,String[] cols,String sel,String[] args,String order){
        if(!URI.equals(uri))return null;
        if(cols==null)cols=new String[]{"_display_name","_size"};
        MatrixCursor m=new MatrixCursor(cols);
        MatrixCursor.RowBuilder row=m.newRow();
        for(String col:cols){
            if("_display_name".equals(col))row.add("Yuanwang.apk");
            else if("_size".equals(col))row.add(apk(getContext()).length());
            else row.add(null);
        }
        return m;
    }
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
